package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

/**
 * Hai kích hoạt chồng ngày trên cùng một phòng chạy song song (luồng thật, database thật): đúng một thắng, bên kia
 * nhận 409 {@code OCCUPANCY_OVERLAP} sạch, không để lại dòng lịch, bản tính hay sự kiện.
 */
@AutoConfigureMockMvc
@Import(ActivationRaceTest.FixedClock.class)
class ActivationRaceTest extends IntegrationTestBase {

    /**
     * Hôm nay cố định là 04/12/2026: các ngày của hợp đồng trong test là hằng số, nên với đồng hồ thật, từ lúc hợp
     * đồng thắng đã qua ngày kết thúc, bên thua sẽ nhận {@code UNIT_HAS_EXPIRED_CONTRACT} thay vì chồng lịch.
     */
    @TestConfiguration
    static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-04T03:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    static final int ROUNDS = 20;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    UUID ownerId;
    UUID propertyId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        cleanUp();
        ownerId = UUID.randomUUID();
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                propertyId, ownerId);
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"phone\":\"0903123456\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(json, "$.id"));
    }

    @AfterEach void cleanUp() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
    }

    private UUID insertUnit(int round) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 7000000, true, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, "R." + round, "Phòng đua " + round);
        return id;
    }

    private UUID createDraft(UUID unit, String start, String end) throws Exception {
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start
                        + "\",\"endDate\":\"" + end + "\",\"rentVnd\":7000000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private MockHttpServletResponse activate(UUID id) {
        try {
            return mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                    .contentType(APPLICATION_JSON).content("{\"version\":0}")).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test void concurrentActivationsOnSameUnitOnlyOneWins() throws Exception {
        for (int round = 1; round <= ROUNDS; round++) {
            UUID unit = insertUnit(round);
            UUID a = createDraft(unit, "2027-01-01", "2027-06-30");
            UUID b = createDraft(unit, "2027-03-01", "2027-12-31");
            long eventsBefore = count(
                    "select count(*) from outbox_event where routing_key = 'leasing.receivable.calculated.v1'");

            CountDownLatch start = new CountDownLatch(1);
            List<CompletableFuture<MockHttpServletResponse>> calls = List.of(a, b).stream()
                    .map(id -> CompletableFuture.supplyAsync(() -> {
                        try {
                            assertThat(start.await(30, TimeUnit.SECONDS)).isTrue();
                        } catch (InterruptedException e) {
                            throw new IllegalStateException(e);
                        }
                        return activate(id);
                    })).toList();
            start.countDown();
            MockHttpServletResponse ra = calls.get(0).get(60, TimeUnit.SECONDS);
            MockHttpServletResponse rb = calls.get(1).get(60, TimeUnit.SECONDS);

            String context = "lượt " + round + ": " + ra.getContentAsString() + " | " + rb.getContentAsString();
            assertThat(List.of(ra.getStatus(), rb.getStatus())).as(context).containsExactlyInAnyOrder(200, 409);
            MockHttpServletResponse loser = ra.getStatus() == 409 ? ra : rb;
            assertThat((String) JsonPath.read(loser.getContentAsString(), "$.code")).as(context)
                    .isEqualTo("OCCUPANCY_OVERLAP");
            assertThat(count("select count(*) from occupancy where unit_id = ?", unit)).as(context).isEqualTo(1);
            assertThat(count("select count(*) from receivable where contract_id in (?, ?)", a, b)).as(context)
                    .isEqualTo(1);
            assertThat(count("select count(*) from contract where id in (?, ?) and status = 'ACTIVE'", a, b))
                    .as(context).isEqualTo(1);
            assertThat(count("select count(*) from outbox_event where routing_key = 'leasing.receivable.calculated.v1'")
                    - eventsBefore).as(context).isEqualTo(1);
        }
    }
}
