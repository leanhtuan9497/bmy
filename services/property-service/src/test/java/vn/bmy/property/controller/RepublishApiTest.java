package vn.bmy.property.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;

@AutoConfigureMockMvc
class RepublishApiTest extends IntegrationTestBase {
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

    private UUID create(String url, String body) throws Exception {
        String json = mvc.perform(post(url).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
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

    private long storedVersion(String type, UUID id) {
        String table = switch (type) {
            case "property.owner.upserted.v1" -> "owner";
            case "property.property.upserted.v1" -> "property";
            default -> "unit"; // UnitUpserted và UnitItemsReplaced mang số phiên bản của phòng
        };
        return jdbc.queryForObject("select version from " + table + " where id = ?", Long.class, id);
    }

    @Test void republishEmitsCurrentStateOfEverything() throws Exception {
        UUID owner = create("/v1/owners", "{\"name\":\"Chủ A\",\"kind\":\"SELF\"}");
        UUID property = create("/v1/properties",
                "{\"ownerId\":\"" + owner + "\",\"name\":\"Tòa Á\",\"kind\":\"APARTMENT_BUILDING\"}");
        UUID inactive = create("/v1/properties/" + property + "/units",
                "{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\",\"listedRentVnd\":5000000}");
        UUID furnished = create("/v1/properties/" + property + "/units",
                "{\"code\":\"P.102\",\"name\":\"Phòng 102\",\"kind\":\"ROOM\",\"listedRentVnd\":5500000}");
        mvc.perform(post("/v1/units/" + inactive + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk());
        mvc.perform(put("/v1/units/" + furnished + "/items").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("[{\"name\":\"Giường\",\"quantity\":1},{\"name\":\"Tủ lạnh\",\"quantity\":1,\"condition\":\"Tốt\"}]"))
           .andExpect(status().isOk());
        drain(); // làm rỗng hàng đợi

        mvc.perform(post("/v1/admin/republish").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isAccepted())
           .andExpect(jsonPath("$.owners").value(1))
           .andExpect(jsonPath("$.properties").value(1))
           .andExpect(jsonPath("$.units").value(2));

        List<JsonNode> events = drain();
        assertThat(events).extracting(e -> e.get("type").asString()).containsExactly(
                "property.owner.upserted.v1",
                "property.property.upserted.v1",
                "property.unit.upserted.v1", "property.unit.upserted.v1",
                "property.unit-items.replaced.v1", "property.unit-items.replaced.v1");
        List<JsonNode> units = events.stream()
                .filter(e -> e.get("type").asString().equals("property.unit.upserted.v1")).toList();
        assertThat(units).filteredOn(e -> !e.get("payload").get("active").asBoolean()).hasSize(1)
                .first().satisfies(e -> assertThat(e.get("aggregateId").asString()).isEqualTo(inactive.toString()));
        assertThat(units).allSatisfy(e ->
                assertThat(e.get("payload").get("ownerId").asString()).isEqualTo(owner.toString()));
        for (JsonNode e : events) {
            UUID id = UUID.fromString(e.get("aggregateId").asString());
            assertThat(e.get("aggregateVersion").asLong()).isEqualTo(storedVersion(e.get("type").asString(), id));
        }
        JsonNode furnishedItems = events.stream()
                .filter(e -> e.get("type").asString().equals("property.unit-items.replaced.v1"))
                .filter(e -> e.get("aggregateId").asString().equals(furnished.toString()))
                .findFirst().orElseThrow().get("payload").get("items");
        assertThat(furnishedItems.size()).isEqualTo(2);
        assertThat(furnishedItems.get(1).get("name").asString()).isEqualTo("Tủ lạnh");
        // Phát lại không tăng số phiên bản.
        assertThat(storedVersion("property.unit.upserted.v1", furnished)).isEqualTo(1L);
        assertThat(storedVersion("property.unit.upserted.v1", inactive)).isEqualTo(1L);
    }
    @Test void staffCannotRepublish() throws Exception {
        mvc.perform(post("/v1/admin/republish").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(relay.relayOnce()).isZero();
    }
}
