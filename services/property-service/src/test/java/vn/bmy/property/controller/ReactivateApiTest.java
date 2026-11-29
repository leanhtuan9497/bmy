package vn.bmy.property.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;

/** Dùng lại chủ nhà, cơ sở, phòng đã ngừng (Q-46). */
@AutoConfigureMockMvc
class ReactivateApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach void clean() {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
    }

    private String call(String path, String body, int expected) throws Exception {
        MockHttpServletRequestBuilder request = post(path).with(TestJwt.withRoles("ADMIN"));
        if (body != null) {
            request = request.contentType(APPLICATION_JSON).content(body);
        }
        return mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    private UUID createOwner() throws Exception {
        return UUID.fromString(JsonPath.read(
                call("/v1/owners", "{\"name\":\"Chủ A\",\"kind\":\"SELF\"}", 201), "$.id"));
    }

    private UUID createProperty(UUID owner, String kind) throws Exception {
        return UUID.fromString(JsonPath.read(call("/v1/properties", "{\"ownerId\":\"" + owner
                + "\",\"name\":\"Cơ sở\",\"kind\":\"" + kind + "\"}", 201), "$.id"));
    }

    private UUID createUnit(UUID property, String code, String kind) throws Exception {
        return UUID.fromString(JsonPath.read(call("/v1/properties/" + property + "/units",
                "{\"code\":\"" + code + "\",\"name\":\"Đơn vị " + code + "\",\"kind\":\"" + kind
                        + "\",\"listedRentVnd\":5000000}", 201), "$.id"));
    }

    private void deactivate(String collection, UUID id) throws Exception {
        call("/v1/" + collection + "/" + id + "/deactivate", null, 200);
    }

    private List<JsonNode> drain() {
        relay.relayOnce();
        List<JsonNode> events = new ArrayList<>();
        TestQueue.ReceivedMessage msg;
        while ((msg = queue.receive(Duration.ofMillis(500))) != null) {
            events.add(EventJson.mapper().readTree(msg.body()));
        }
        return events;
    }

    private long versionOf(String table, UUID id) {
        return jdbc.queryForObject("select version from " + table + " where id = ?", Long.class, id);
    }

    private boolean activeOf(String table, UUID id) {
        return jdbc.queryForObject("select active from " + table + " where id = ?", Boolean.class, id);
    }

    @Test void reactivateOwnerPublishesActiveTrueAndBumpsVersion() throws Exception {
        UUID owner = createOwner();
        deactivate("owners", owner);
        drain();
        mvc.perform(post("/v1/owners/" + owner + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("type").asString()).isEqualTo("property.owner.upserted.v1");
        assertThat(events.get(0).get("payload").get("active").asBoolean()).isTrue();
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(2);
    }

    @Test void reactivateActiveOwnerIs200WithoutEvent() throws Exception {
        UUID owner = createOwner();
        drain();
        mvc.perform(post("/v1/owners/" + owner + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        assertThat(versionOf("owner", owner)).isZero();
        assertThat(drain()).isEmpty();
    }

    @Test void reactivateActivePropertyIs200WithoutEvent() throws Exception {
        UUID property = createProperty(createOwner(), "APARTMENT_BUILDING");
        drain();
        mvc.perform(post("/v1/properties/" + property + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        assertThat(versionOf("property", property)).isZero();
        assertThat(drain()).isEmpty();
    }

    @Test void reactivateActiveUnitIs200WithoutEvent() throws Exception {
        UUID unit = createUnit(createProperty(createOwner(), "APARTMENT_BUILDING"), "P.101", "ROOM");
        drain();
        mvc.perform(post("/v1/units/" + unit + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        assertThat(versionOf("unit", unit)).isZero();
        assertThat(drain()).isEmpty();
    }

    @Test void reactivatePropertyUnderInactiveOwnerIs409() throws Exception {
        UUID owner = createOwner();
        UUID property = createProperty(owner, "APARTMENT_BUILDING");
        deactivate("properties", property);
        deactivate("owners", owner);
        drain();
        mvc.perform(post("/v1/properties/" + property + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PARENT_INACTIVE"))
           .andExpect(jsonPath("$.detail").value("Chủ nhà của cơ sở đang ngừng dùng"));
        assertThat(activeOf("property", property)).isFalse();
        assertThat(drain()).isEmpty();
    }

    @Test void reactivatePropertyPublishesAndDoesNotCascade() throws Exception {
        UUID owner = createOwner();
        UUID property = createProperty(owner, "APARTMENT_BUILDING");
        UUID unit = createUnit(property, "P.101", "ROOM");
        deactivate("units", unit);
        deactivate("properties", property);
        drain();
        mvc.perform(post("/v1/properties/" + property + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        assertThat(activeOf("unit", unit)).isFalse();
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("type").asString()).isEqualTo("property.property.upserted.v1");
        assertThat(events.get(0).get("payload").get("active").asBoolean()).isTrue();
    }

    @Test void reactivateUnitUnderInactivePropertyIs409() throws Exception {
        UUID owner = createOwner();
        UUID property = createProperty(owner, "APARTMENT_BUILDING");
        UUID unit = createUnit(property, "P.101", "ROOM");
        deactivate("units", unit);
        deactivate("properties", property);
        drain();
        mvc.perform(post("/v1/units/" + unit + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PARENT_INACTIVE"))
           .andExpect(jsonPath("$.detail").value("Cơ sở của phòng đang ngừng dùng"));
        assertThat(activeOf("unit", unit)).isFalse();
        assertThat(drain()).isEmpty();
    }

    @Test void reactivateUnitPublishesUnitUpsertedWithOwner() throws Exception {
        UUID owner = createOwner();
        UUID property = createProperty(owner, "APARTMENT_BUILDING");
        UUID unit = createUnit(property, "P.101", "ROOM");
        deactivate("units", unit);
        drain();
        mvc.perform(post("/v1/units/" + unit + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("type").asString()).isEqualTo("property.unit.upserted.v1");
        assertThat(events.get(0).get("payload").get("active").asBoolean()).isTrue();
        assertThat(events.get(0).get("payload").get("ownerId").asString()).isEqualTo(owner.toString());
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(2);
    }

    @Test void reactivateVillaUnitWhileAnotherIsActiveIs409() throws Exception {
        UUID owner = createOwner();
        UUID villa = createProperty(owner, "VILLA");
        UUID a = createUnit(villa, "V1", "WHOLE_VILLA");
        deactivate("units", a);
        createUnit(villa, "V2", "WHOLE_VILLA");
        drain();
        mvc.perform(post("/v1/units/" + a + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("VILLA_ALREADY_HAS_UNIT"));
        assertThat(activeOf("unit", a)).isFalse();
        assertThat(drain()).isEmpty();
    }

    @Test void staffCannotReactivate() throws Exception {
        UUID id = UUID.randomUUID();
        for (String path : List.of("owners", "properties", "units")) {
            mvc.perform(post("/v1/" + path + "/" + id + "/reactivate").with(TestJwt.withRoles("STAFF")))
               .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }

    @Test void unknownIdsAre404() throws Exception {
        UUID id = UUID.randomUUID();
        mvc.perform(post("/v1/owners/" + id + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("OWNER_NOT_FOUND"));
        mvc.perform(post("/v1/properties/" + id + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
        mvc.perform(post("/v1/units/" + id + "/reactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"));
    }
}
