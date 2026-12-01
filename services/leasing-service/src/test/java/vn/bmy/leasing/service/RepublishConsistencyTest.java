package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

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
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;

/**
 * Hợp đồng đang chạy bị sửa và xác nhận giữa lúc phát lại đang ghi sự kiện: với mỗi hợp đồng, sự kiện có
 * {@code aggregateVersion} lớn nhất phải mang đúng trạng thái cuối trong database, và không có sự kiện nào mang số
 * phiên bản cũ kèm trạng thái mới (hoặc ngược lại).
 */
@AutoConfigureMockMvc
@Import(RepublishConsistencyTest.FixedClock.class)
class RepublishConsistencyTest extends IntegrationTestBase {

    @TestConfiguration
    static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-04T03:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired RepublishService republish;
    @MockitoSpyBean OutboxPublisher publisher;

    @BeforeEach @AfterEach void clean() {
        jdbc.update("delete from outbox_event");
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract_billing_state");
        jdbc.update("delete from opening_balance");
        jdbc.update("delete from contract");
    }

    @Test void openingBalanceEditedMidRepublishKeepsVersionAndStatePaired() throws Exception {
        // Kế hoạch 2e, việc 4 (Q-38): phát lại đọc số dư mở đầu trong cùng ảnh chụp REPEATABLE READ. Lần sửa xen giữa
        // (cọc 7.000.000 → 6.500.000, phiên bản 0 → 1) phát tin của nó; tin phát lại mang phiên bản 0 với cọc cũ.
        UUID owner = UUID.randomUUID();
        UUID property = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                property, owner);
        UUID unit = insertUnit(property, owner, "P.701");
        String tenantJson = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Lê Thị Hồng Nhung\",\"phone\":\"0903123499\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String importJson = mvc.perform(post("/v1/contracts/import").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + JsonPath.read(tenantJson, "$.id")
                        + "\",\"startDate\":\"2026-06-01\",\"rentPeriods\":[{\"effectiveFrom\":\"2026-06-01\","
                        + "\"rentVnd\":7000000}],\"openingBalance\":{\"depositHeldVnd\":7000000,\"openingDebtVnd\":0,"
                        + "\"rentPaidThrough\":\"2026-11-30\"}}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID contract = UUID.fromString(JsonPath.read(importJson, "$.id"));
        jdbc.update("delete from outbox_event");

        AtomicReference<Runnable> midway = new AtomicReference<>(() -> {
            try {
                mvc.perform(put("/v1/contracts/" + contract + "/opening-balance").with(TestJwt.withRoles("ADMIN"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"depositHeldVnd\":6500000,\"openingDebtVnd\":0,\"rentPaidThrough\":\"2026-11-30\","
                                + "\"version\":0}"))
                        .andExpect(status().isOk());
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        });
        OutboxPublisher spy = AopTestUtils.getUltimateTargetObject(publisher);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            Runnable change = midway.getAndSet(null);
            if (change != null) {
                CompletableFuture.runAsync(change).get(30, TimeUnit.SECONDS);
            }
            return result;
        }).when(spy).publish(eq(RoutingKeys.CONTRACT_UPSERTED), anyInt(), any(), anyLong(), any());

        RepublishService.Result result = republish.republishAll();

        assertThat(midway.get()).as("lần sửa giữa chừng đã chạy").isNull();
        assertThat(result.openingBalances()).isEqualTo(1);
        List<Map<String, Object>> events = jdbc.queryForList("""
                select (payload ->> 'aggregateVersion')::bigint as version,
                       (payload -> 'payload' ->> 'depositHeldVnd')::bigint as deposit
                from outbox_event where routing_key = ? and payload ->> 'aggregateId' = ?
                order by version""", RoutingKeys.OPENING_BALANCE_UPSERTED, contract.toString());
        assertThat(events).containsExactly(Map.of("version", 0L, "deposit", 7_000_000L),
                Map.of("version", 1L, "deposit", 6_500_000L));
        assertThat(jdbc.queryForObject("select version from opening_balance where contract_id = ?", Long.class,
                contract)).isEqualTo(1);
    }

    private UUID insertUnit(UUID propertyId, UUID ownerId, String code) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 7000000, true, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, code, "Phòng " + code);
        return id;
    }

    private UUID createDraft(UUID unit, UUID tenant) throws Exception {
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenant
                        + "\",\"startDate\":\"2026-12-10\",\"rentVnd\":7000000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    @Test void contractChangedMidRepublishNeverPairsOldVersionWithNewStateOrViceVersa() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID property = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                property, owner);
        String tenantJson = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"phone\":\"0903123456\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID tenant = UUID.fromString(JsonPath.read(tenantJson, "$.id"));
        List<UUID> contracts = new ArrayList<>();
        for (String code : List.of("P.601", "P.602", "P.603")) {
            UUID contract = createDraft(insertUnit(property, owner, code), tenant);
            mvc.perform(post("/v1/contracts/" + contract + "/activate").with(TestJwt.withRoles("STAFF"))
                    .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
            contracts.add(contract);
        }
        jdbc.update("delete from outbox_event");

        // Ngay sau khi phát lại ghi xong sự kiện hợp đồng đầu tiên, một yêu cầu khác thêm một người ở cùng vào mọi
        // hợp đồng và xác nhận (phiên bản 1 sang 2, số người 1 sang 2). Chỉ chạy một lần.
        // Gài lên đối tượng gốc bên trong proxy giao dịch: gài qua proxy thì proxy đòi giao dịch đang mở (MANDATORY).
        AtomicReference<Runnable> midway = new AtomicReference<>(() -> contracts.forEach(this::addOccupant));
        OutboxPublisher spy = AopTestUtils.getUltimateTargetObject(publisher);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            Runnable change = midway.getAndSet(null);
            if (change != null) {
                CompletableFuture.runAsync(change).get(30, TimeUnit.SECONDS);
            }
            return result;
        }).when(spy).publish(eq(RoutingKeys.CONTRACT_UPSERTED), anyInt(), any(), anyLong(), any());

        republish.republishAll();

        assertThat(midway.get()).as("lần sửa giữa chừng đã chạy").isNull();
        for (UUID id : contracts) {
            List<Map<String, Object>> events = jdbc.queryForList("""
                    select (payload ->> 'aggregateVersion')::bigint as version,
                           (payload -> 'payload' ->> 'occupantCount')::int as occupants
                    from outbox_event where routing_key = ? and payload ->> 'aggregateId' = ?
                    order by version""", RoutingKeys.CONTRACT_UPSERTED, id.toString());
            // Sự kiện của lần sửa (phiên bản 2, hai người) và của phát lại (ảnh chụp phiên bản 1, một người).
            assertThat(events).hasSize(2);
            for (Map<String, Object> e : events) {
                long version = ((Number) e.get("version")).longValue();
                int occupants = ((Number) e.get("occupants")).intValue();
                assertThat(occupants).as("số người đi kèm phiên bản %d của %s", version, id)
                        .isEqualTo(version == 1 ? 1 : 2);
            }
            long stored = jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
            assertThat(((Number) events.get(events.size() - 1).get("version")).longValue()).isEqualTo(stored);
        }
    }

    private void addOccupant(UUID contract) {
        try {
            mvc.perform(put("/v1/contracts/" + contract + "/occupants").with(TestJwt.withRoles("STAFF"))
                    .contentType(APPLICATION_JSON)
                    .content("{\"occupants\":[{\"fullName\":\"Trần Văn Hùng\",\"relation\":\"Chồng\"}],\"version\":1}"))
                    .andExpect(status().isOk());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
