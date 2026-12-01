package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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

/** Phát lại toàn bộ của Cho thuê (Q-38): hợp đồng mọi trạng thái và bản tính hiện hành, không tăng phiên bản. */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class) // cùng đồng hồ, nên cùng một Spring context với ActivationApiTest
class RepublishApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;

    UUID ownerId;
    UUID propertyId;
    UUID tenantId;
    UUID draftA;
    UUID draftB;
    UUID active;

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
                .contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"phone\":\"0903123456\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(json, "$.id"));
        draftA = createDraft(insertUnit("P.501"));
        draftB = createDraft(insertUnit("P.502"));
        active = createDraft(insertUnit("P.503"));
        mvc.perform(post("/v1/contracts/" + active + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        drain();
    }

    @AfterEach void cleanUp() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
        jdbc.update("delete from billing_period");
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

    private List<JsonNode> drain() {
        relay.relayOnce();
        List<JsonNode> events = new ArrayList<>();
        TestQueue.ReceivedMessage msg;
        while ((msg = queue.receive(Duration.ofMillis(500))) != null) {
            events.add(EventJson.mapper().readTree(msg.body()));
        }
        return events;
    }

    private List<Map<String, Object>> contractRows() {
        return jdbc.queryForList("select id, version, updated_at, updated_by from contract order by id");
    }

    private List<Map<String, Object>> receivableRows() {
        return jdbc.queryForList("select id, calc_no, updated_at, updated_by from receivable order by id");
    }

    private void republish(int periods) throws Exception {
        mvc.perform(post("/v1/admin/republish").with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.contracts").value(3))
                .andExpect(jsonPath("$.periods").value(periods))
                .andExpect(jsonPath("$.receivables").value(1))
                .andExpect(jsonPath("$.openingBalances").value(0));
    }

    private void republish() throws Exception {
        republish(0);
    }

    @Test void republishIncludesPeriodsBeforeReceivables() throws Exception {
        UUID closed = insertPeriod("2026-10", "CLOSED", 7, 1);
        UUID open = insertPeriod("2026-11", "OPEN", null, 0);
        jdbc.update("update billing_period set version = 5 where id = ?", closed);
        jdbc.update("delete from outbox_event");

        republish(2);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "select seq, routing_key, payload from outbox_event order by seq");
        assertThat(rows).extracting(r -> r.get("routing_key")).containsExactly(
                RoutingKeys.CONTRACT_UPSERTED, RoutingKeys.CONTRACT_UPSERTED, RoutingKeys.CONTRACT_UPSERTED,
                RoutingKeys.BILLING_PERIOD_UPSERTED, RoutingKeys.BILLING_PERIOD_UPSERTED,
                RoutingKeys.RECEIVABLE_CALCULATED);
        List<JsonNode> periodEvents = drain().stream()
                .filter(e -> e.get("type").asString().equals(RoutingKeys.BILLING_PERIOD_UPSERTED)).toList();
        assertThat(periodEvents).extracting(e -> e.get("aggregateId").asString())
                .containsExactlyInAnyOrder(closed.toString(), open.toString());
        for (JsonNode e : periodEvents) {
            boolean isClosed = e.get("aggregateId").asString().equals(closed.toString());
            assertThat(e.get("aggregateVersion").asLong()).isEqualTo(isClosed ? 5 : 0);
            assertThat(e.at("/payload/status").asString()).isEqualTo(isClosed ? "CLOSED" : "OPEN");
            assertThat(e.at("/payload/propertyId").asString()).isEqualTo(propertyId.toString());
        }
        assertThat(jdbc.queryForObject("select version from billing_period where id = ?", Long.class, closed))
                .isEqualTo(5L);
    }

    private UUID insertPeriod(String month, String status, Integer receivableCount, long version) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, closed_at,
                                            receivable_count, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, cast(? as date), ?, case when ? = 'CLOSED' then now() end, ?, ?, now(), 't', now(), 't')""",
                id, propertyId, month, month + "-25", status, status, receivableCount, version);
        return id;
    }

    @Test void republishEmitsEveryContractAndCurrentReceivable() throws Exception {
        UUID receivable = jdbc.queryForObject("select id from receivable", UUID.class);
        jdbc.update("update receivable set calc_no = 3 where id = ?", receivable);
        List<Map<String, Object>> contractsBefore = contractRows();
        List<Map<String, Object>> receivablesBefore = receivableRows();

        republish();

        List<JsonNode> events = drain();
        assertThat(events).hasSize(4);
        List<JsonNode> contractEvents = events.stream()
                .filter(e -> e.get("type").asString().equals(RoutingKeys.CONTRACT_UPSERTED)).toList();
        assertThat(contractEvents).extracting(e -> e.get("aggregateId").asString())
                .containsExactlyInAnyOrder(draftA.toString(), draftB.toString(), active.toString());
        for (JsonNode e : contractEvents) {
            UUID id = UUID.fromString(e.get("aggregateId").asString());
            long stored = jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
            assertThat(e.get("aggregateVersion").asLong()).isEqualTo(stored);
        }
        assertThat(contractEvents).filteredOn(e -> e.at("/payload/status").asString().equals("DRAFT")).hasSize(2);
        assertThat(contractEvents).filteredOn(e -> e.at("/payload/status").asString().equals("ACTIVE")).hasSize(1);
        List<JsonNode> receivableEvents = events.stream()
                .filter(e -> e.get("type").asString().equals(RoutingKeys.RECEIVABLE_CALCULATED)).toList();
        assertThat(receivableEvents).hasSize(1);
        assertThat(receivableEvents.get(0).get("aggregateId").asString()).isEqualTo(receivable.toString());
        assertThat(receivableEvents.get(0).get("aggregateVersion").asLong()).isEqualTo(3);
        assertThat(receivableEvents.get(0).at("/payload/contractId").asString()).isEqualTo(active.toString());
        // Phát lại không đổi gì ở dữ liệu nghiệp vụ: không tăng phiên bản, không đổi updated_at.
        assertThat(contractRows()).isEqualTo(contractsBefore);
        assertThat(receivableRows()).isEqualTo(receivablesBefore);
    }

    @Test void republishTwiceIsHarmlessForVersionRule() throws Exception {
        republish();
        republish();
        List<JsonNode> events = drain();
        assertThat(events).hasSize(8);
        for (JsonNode e : events) {
            String type = e.get("type").asString();
            String id = e.get("aggregateId").asString();
            assertThat(events.stream().filter(o -> o.get("type").asString().equals(type)
                    && o.get("aggregateId").asString().equals(id))
                    .map(o -> o.get("aggregateVersion").asLong()).distinct()).hasSize(1);
        }
    }

    @Test void staffIs403() throws Exception {
        mvc.perform(post("/v1/admin/republish").with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(relay.relayOnce()).isZero();
    }
}
