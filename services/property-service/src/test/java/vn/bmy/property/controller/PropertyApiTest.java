package vn.bmy.property.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;

@AutoConfigureMockMvc
class PropertyApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;
    @Autowired JdbcTemplate jdbc;

    static final String ADDRESS = "12 Đường Hoàng Diệu, Phường 13, Quận 4, TP. Hồ Chí Minh";

    @BeforeEach void clean() {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
    }

    private UUID createOwner(String name) throws Exception {
        String json = mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"" + name + "\",\"kind\":\"SELF\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private static String propertyBody(UUID ownerId, String name, String kind, String address) {
        return "{\"ownerId\":\"" + ownerId + "\",\"name\":\"" + name + "\",\"kind\":\"" + kind + "\""
                + (address == null ? "" : ",\"address\":\"" + address + "\"") + "}";
    }

    private UUID createProperty(UUID ownerId, String name, String kind) throws Exception {
        String json = mvc.perform(post("/v1/properties").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(propertyBody(ownerId, name, kind, ADDRESS)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private UUID createUnit(UUID propertyId, String code) throws Exception {
        String json = mvc.perform(post("/v1/properties/" + propertyId + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"code\":\"" + code + "\",\"name\":\"Phòng " + code + "\",\"kind\":\"ROOM\","
                        + "\"listedRentVnd\":5000000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /** Đẩy bảng chờ gửi rồi đọc hết các tin đang có, theo thứ tự đến. */
    private List<JsonNode> drain() {
        relay.relayOnce();
        List<JsonNode> events = new ArrayList<>();
        TestQueue.ReceivedMessage msg;
        while ((msg = queue.receive(Duration.ofMillis(500))) != null) {
            JsonNode envelope = EventJson.mapper().readTree(msg.body());
            assertThat(envelope.get("type").asString()).isEqualTo(msg.routingKey());
            events.add(envelope);
        }
        return events;
    }

    private long versionOf(String table, UUID id) {
        return jdbc.queryForObject("select version from " + table + " where id = ?", Long.class, id);
    }

    @Test void createUnderInactiveOwnerIs409() throws Exception {
        UUID owner = createOwner("Chủ đã ngừng");
        mvc.perform(post("/v1/owners/" + owner + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk());
        mvc.perform(post("/v1/properties").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(propertyBody(owner, "Tòa A", "APARTMENT_BUILDING", null)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("OWNER_INACTIVE"));
        assertThat(jdbc.queryForObject("select count(*) from property", Long.class)).isZero();
    }
    @Test void createPublishesPropertyUpserted() throws Exception {
        UUID owner = createOwner("Chủ A");
        drain();
        UUID property = createProperty(owner, "Tòa A", "APARTMENT_BUILDING");
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.routingKey()).isEqualTo("property.property.upserted.v1");
        JsonNode envelope = EventJson.mapper().readTree(msg.body());
        assertThat(envelope.get("payload").get("ownerId").asString()).isEqualTo(owner.toString());
        assertThat(envelope.get("payload").get("propertyId").asString()).isEqualTo(property.toString());
        assertThat(envelope.get("payload").get("kind").asString()).isEqualTo("APARTMENT_BUILDING");
        assertThat(envelope.get("aggregateId").asString()).isEqualTo(property.toString());
        assertThat(envelope.get("aggregateVersion").asLong()).isZero();
    }
    @Test void deactivateOwnerWithActivePropertyIs409() throws Exception {
        UUID owner = createOwner("Chủ A");
        createProperty(owner, "Tòa A", "APARTMENT_BUILDING");
        mvc.perform(post("/v1/owners/" + owner + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("HAS_ACTIVE_CHILDREN"));
        mvc.perform(get("/v1/owners/" + owner).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }
    @Test void deactivatePropertyWithActiveUnitIs409() throws Exception {
        UUID owner = createOwner("Chủ A");
        UUID property = createProperty(owner, "Tòa A", "APARTMENT_BUILDING");
        createUnit(property, "P.101");
        mvc.perform(post("/v1/properties/" + property + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("HAS_ACTIVE_CHILDREN"));
        mvc.perform(get("/v1/properties/" + property).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
    }
    @Test void changingOwnerRepublishesAllUnits() throws Exception {
        UUID ownerA = createOwner("Chủ A");
        UUID ownerB = createOwner("Chủ B");
        UUID property = createProperty(ownerA, "Tòa A", "APARTMENT_BUILDING");
        List<UUID> units = List.of(createUnit(property, "P.101"), createUnit(property, "P.102"),
                createUnit(property, "P.103"));
        // Một phòng đã ngừng dùng cũng phải được phát lại với chủ mới.
        mvc.perform(post("/v1/units/" + units.get(2) + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk());
        Map<UUID, Long> before = new HashMap<>();
        units.forEach(u -> before.put(u, versionOf("unit", u)));
        long propertyBefore = versionOf("property", property);
        drain();

        mvc.perform(put("/v1/properties/" + property).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(propertyBody(ownerB, "Tòa A", "APARTMENT_BUILDING", ADDRESS)))
           .andExpect(status().isOk()).andExpect(jsonPath("$.ownerId").value(ownerB.toString()));

        List<JsonNode> events = drain();
        List<JsonNode> propertyEvents = events.stream()
                .filter(e -> e.get("type").asString().equals("property.property.upserted.v1")).toList();
        List<JsonNode> unitEvents = events.stream()
                .filter(e -> e.get("type").asString().equals("property.unit.upserted.v1")).toList();
        assertThat(events).hasSize(4);
        assertThat(propertyEvents).hasSize(1);
        assertThat(propertyEvents.get(0).get("payload").get("ownerId").asString()).isEqualTo(ownerB.toString());
        assertThat(propertyEvents.get(0).get("aggregateVersion").asLong()).isEqualTo(propertyBefore + 1);
        assertThat(unitEvents).hasSize(3);
        for (JsonNode e : unitEvents) {
            UUID unit = UUID.fromString(e.get("aggregateId").asString());
            assertThat(e.get("payload").get("ownerId").asString()).isEqualTo(ownerB.toString());
            assertThat(e.get("aggregateVersion").asLong()).isGreaterThan(before.get(unit));
            // Tăng đúng 1 và khớp số đang lưu.
            assertThat(e.get("aggregateVersion").asLong()).isEqualTo(before.get(unit) + 1);
            assertThat(versionOf("unit", unit)).isEqualTo(before.get(unit) + 1);
        }
        assertThat(unitEvents).extracting(e -> UUID.fromString(e.get("aggregateId").asString()))
                .containsExactlyInAnyOrderElementsOf(units);
    }
    @Test void createPublishesAddress() throws Exception {
        UUID owner = createOwner("Chủ A");
        drain();
        createProperty(owner, "Villa Thảo Điền", "VILLA");
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        JsonNode payload = EventJson.mapper().readTree(msg.body()).get("payload");
        assertThat(payload.get("address").asString()).isEqualTo(ADDRESS);
        assertThat(payload.get("name").asString()).isEqualTo("Villa Thảo Điền");
    }
    @Test void staffCannotCreateProperty() throws Exception {
        UUID owner = createOwner("Chủ A");
        mvc.perform(post("/v1/properties").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(propertyBody(owner, "Tòa A", "APARTMENT_BUILDING", null)))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    // --- Ngoài brief ---

    @Test void createUnderUnknownOwnerIs404() throws Exception {
        mvc.perform(post("/v1/properties").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content(propertyBody(UUID.randomUUID(), "Tòa A", "APARTMENT_BUILDING", null)))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("OWNER_NOT_FOUND"));
    }
    @Test void unknownPropertyIs404() throws Exception {
        mvc.perform(get("/v1/properties/" + UUID.randomUUID()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
    }
    @Test void ownerCanBeDeactivatedOnceItsPropertiesAreInactive() throws Exception {
        UUID owner = createOwner("Chủ A");
        UUID property = createProperty(owner, "Tòa A", "APARTMENT_BUILDING");
        mvc.perform(post("/v1/properties/" + property + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        mvc.perform(post("/v1/owners/" + owner + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
    }
    @Test void deactivateIsIdempotentAndUpdateWithoutChangePublishesNothing() throws Exception {
        UUID owner = createOwner("Chủ A");
        UUID property = createProperty(owner, "Tòa A", "APARTMENT_BUILDING");
        drain();
        mvc.perform(put("/v1/properties/" + property).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(propertyBody(owner, "Tòa A", "APARTMENT_BUILDING", ADDRESS)))
           .andExpect(status().isOk());
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/v1/properties/" + property + "/deactivate").with(TestJwt.withRoles("ADMIN")))
               .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        }
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("payload").get("active").asBoolean()).isFalse();
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(1L);
        assertThat(versionOf("property", property)).isEqualTo(1L);
    }
    @Test void changingKindIsRefusedWhenUnitsDoNotFit() throws Exception {
        UUID owner = createOwner("Chủ A");
        UUID property = createProperty(owner, "Tòa A", "APARTMENT_BUILDING");
        createUnit(property, "P.101");
        mvc.perform(put("/v1/properties/" + property).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(propertyBody(owner, "Tòa A", "VILLA", ADDRESS)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_KIND_MISMATCH"));
    }
    @Test void changingOwnerToInactiveOwnerIs409() throws Exception {
        UUID ownerA = createOwner("Chủ A");
        UUID ownerB = createOwner("Chủ B");
        mvc.perform(post("/v1/owners/" + ownerB + "/deactivate").with(TestJwt.withRoles("ADMIN")));
        UUID property = createProperty(ownerA, "Tòa A", "APARTMENT_BUILDING");
        mvc.perform(put("/v1/properties/" + property).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(propertyBody(ownerB, "Tòa A", "APARTMENT_BUILDING", ADDRESS)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("OWNER_INACTIVE"));
    }
    @Test void staffCanReadButNotChange() throws Exception {
        UUID owner = createOwner("Chủ A");
        UUID property = createProperty(owner, "Tòa A", "APARTMENT_BUILDING");
        mvc.perform(get("/v1/properties/" + property).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.address").value(ADDRESS));
        mvc.perform(put("/v1/properties/" + property).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(propertyBody(owner, "Tòa B", "APARTMENT_BUILDING", null)))
           .andExpect(status().isForbidden());
        mvc.perform(post("/v1/properties/" + property + "/deactivate").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden());
    }
    @Test void listFiltersByOwnerAndActiveAndOrdersByName() throws Exception {
        UUID ownerA = createOwner("Chủ A");
        UUID ownerB = createOwner("Chủ B");
        createProperty(ownerA, "Tòa B", "APARTMENT_BUILDING");
        UUID a2 = createProperty(ownerA, "Tòa A", "APARTMENT_BUILDING");
        createProperty(ownerB, "Villa C", "VILLA");
        mvc.perform(post("/v1/properties/" + a2 + "/deactivate").with(TestJwt.withRoles("ADMIN")));
        mvc.perform(get("/v1/properties").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
           .andExpect(jsonPath("$[0].name").value("Tòa A")).andExpect(jsonPath("$[1].name").value("Tòa B"));
        mvc.perform(get("/v1/properties?ownerId=" + ownerA).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/v1/properties?ownerId=" + ownerA + "&active=true").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].name").value("Tòa B"));
        mvc.perform(get("/v1/properties?active=false").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].name").value("Tòa A"));
    }
    @Test void blankNameIs400() throws Exception {
        UUID owner = createOwner("Chủ A");
        mvc.perform(post("/v1/properties").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(propertyBody(owner, " ", "VILLA", null)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.errors[0].field").value("name"))
           .andExpect(jsonPath("$.errors[0].message").value("Tên không được để trống"));
    }
}
