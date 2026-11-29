package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;

/** Sửa khách thuê phát lại {@code ContractUpserted} cho các hợp đồng còn sống của khách (Q-34). */
@AutoConfigureMockMvc
@Import(TenantContractEventsTest.FixedClock.class)
class TenantContractEventsTest extends IntegrationTestBase {

    @TestConfiguration
    static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-04T03:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    /** Thân khách thuê chưa đóng ngoặc: người gọi thêm {@code version} hoặc dấu đóng. */
    static final String TUYET = "{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"phone\":\"0903123456\","
            + "\"email\":\"tuyet@example.com\",\"idNumber\":\"012345678901\",\"dateOfBirth\":\"1990-05-17\","
            + "\"nationality\":\"Việt Nam\"";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;

    UUID ownerId;
    UUID propertyId;
    UUID tenantId;
    UUID draft;
    UUID active;
    UUID cancelled;

    @BeforeEach void setUp() throws Exception {
        cleanUp();
        ownerId = UUID.randomUUID();
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                propertyId, ownerId);
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(TUYET + "}")).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(json, "$.id"));

        draft = createDraft(insertUnit("P.401"));
        active = createDraft(insertUnit("P.402"));
        postOk("/v1/contracts/" + active + "/activate", "{\"version\":0}");
        cancelled = createDraft(insertUnit("P.403"));
        postOk("/v1/contracts/" + cancelled + "/cancel", "{\"version\":0}");
        drain();
    }

    @AfterEach void cleanUp() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
    }

    private UUID insertUnit(String code) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 7000000, true, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, code, "Phòng " + code);
        return id;
    }

    private UUID createDraft(UUID unit) throws Exception {
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId
                        + "\",\"startDate\":\"2026-12-10\",\"rentVnd\":7000000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private void postOk(String path, String body) throws Exception {
        mvc.perform(post(path).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
    }

    private long version(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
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

    @Test void tenantEditRepublishesEveryContract() throws Exception {
        assertThat(version(draft)).isZero();
        assertThat(version(active)).isEqualTo(1);
        assertThat(version(cancelled)).isEqualTo(1);

        mvc.perform(put("/v1/tenants/" + tenantId).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(TUYET.replace("0903123456", "0903 999 888") + ",\"version\":0}"))
                .andExpect(status().isOk());

        List<JsonNode> events = drain();
        assertThat(events).hasSize(2);
        assertThat(events).extracting(e -> e.get("type").asString()).containsOnly(RoutingKeys.CONTRACT_UPSERTED);
        assertThat(events).extracting(e -> e.get("aggregateId").asString())
                .containsExactlyInAnyOrder(draft.toString(), active.toString());
        assertThat(events).extracting(e -> e.at("/payload/tenant/phone").asString()).containsOnly("0903999888");
        for (JsonNode e : events) {
            UUID id = UUID.fromString(e.get("aggregateId").asString());
            assertThat(e.get("aggregateVersion").asLong()).isEqualTo(version(id));
        }
        assertThat(version(draft)).isEqualTo(1);
        assertThat(version(active)).isEqualTo(2);
        assertThat(version(cancelled)).isEqualTo(1);
    }

    @Test void tenantEditOfBirthDateOnlyPublishesNothing() throws Exception {
        mvc.perform(put("/v1/tenants/" + tenantId).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(TUYET.replace("1990-05-17", "1991-06-18") + ",\"version\":0}"))
                .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select version from tenant where id = ?", Long.class, tenantId))
                .isEqualTo(1);
        assertThat(drain()).isEmpty();
        assertThat(version(draft)).isZero();
        assertThat(version(active)).isEqualTo(1);
    }

    @Test void eventsCarryNoIdNumberOrBirthDate() throws Exception {
        mvc.perform(put("/v1/tenants/" + tenantId).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(TUYET.replace("Nguyễn Thị Ánh Tuyết", "Nguyễn Thị Tuyết") + ",\"version\":0}"))
                .andExpect(status().isOk());
        List<JsonNode> events = drain();
        assertThat(events).hasSize(2);
        for (JsonNode e : events) {
            String text = e.toString();
            assertThat(text).contains("Nguyễn Thị Tuyết");
            assertThat(text).doesNotContain("012345678901").doesNotContain("1990-05-17").doesNotContain("Việt Nam");
        }
    }
}
