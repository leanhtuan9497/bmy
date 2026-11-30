package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.leasing.controller.ActivationApiTest;
import vn.bmy.leasing.controller.PeriodTestData;

/**
 * Chốt quyết toán chạy song song với thao tác khác (luồng thật, database thật; kế hoạch 2d, việc 7). Hôm nay
 * 04/12/2026 ({@link ActivationApiTest.FixedClock}). Hợp đồng 01/03/2026–28/02/2027, 6.000.000, phòng không đồng hồ;
 * kỳ 10 đã chốt với bản tính đã phát hành thu tháng 10 (T = 31/10, phí đến 10/2026); kỳ 11 đang mở (đọc 25/11) có một
 * khoản phát sinh 50.000; báo trả, ra 30/11 (không trước ngày phát hành 26/11 nên chốt kỳ 11 thu hợp đồng); biên bản
 * trả phòng đã khóa.
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class SettlementRaceTest extends IntegrationTestBase {

    static final int ROUNDS = 20;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        tenantId = data.tenant("Đặng Minh Quân", "0903000501");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private record Ready(UUID property, UUID contract, UUID p11) {
    }

    private Ready ready(int round) throws Exception {
        UUID property = data.property("Tòa quyết toán " + round, true);
        data.sampleTariff(property);
        UUID unit = data.unit(property, "P.501");
        UUID contract = data.draft(unit, tenantId, "2026-03-01", "2027-02-28", 6_000_000);
        data.activate(contract);
        data.markIssued(data.firstReceivableOf(contract));
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.markIssued(data.periodReceivable(contract, p10, "2026-10-01", "2026-10-31", 6_000_000, "2026-10-26",
                "2026-11-05"));
        data.feesChargedThrough(contract, "2026-10");
        UUID p11 = UUID.randomUUID();
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, version,
                                            created_at, created_by, updated_at, updated_by)
                values (?, ?, '2026-11', date '2026-11-25', 'OPEN', 0, now(), 't', now(), 't')""", p11, property);
        call("/v1/contracts/" + contract + "/one-off-charges",
                "{\"kind\":\"ONE_OFF\",\"description\":\"Thay bóng đèn\",\"amountVnd\":50000}");
        assertThat(call("/v1/contracts/" + contract + "/notice",
                "{\"moveOutDate\":\"2026-11-30\",\"version\":" + version(contract) + "}").getStatus()).isEqualTo(200);
        String handover = JsonPath.read(call("/v1/contracts/" + contract + "/handovers",
                "{\"kind\":\"CHECK_OUT\",\"performedOn\":\"2026-11-30\"}").getContentAsString(), "$.id");
        long hv = jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class, handover);
        assertThat(call("/v1/handovers/" + handover + "/lock", "{\"lockNote\":\"Khách không ký\",\"version\":" + hv
                + "}").getStatus()).isEqualTo(200);
        return new Ready(property, contract, p11);
    }

    private long version(UUID contract) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
    }

    private MockHttpServletResponse call(String path, String body) {
        try {
            return mvc.perform(post(path).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                    .content(body)).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Chạy hai lời gọi cùng lúc (sau cùng một hiệu lệnh), trả hai phản hồi theo thứ tự. */
    private List<MockHttpServletResponse> race(Supplier<MockHttpServletResponse> a,
            Supplier<MockHttpServletResponse> b) throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<MockHttpServletResponse>> calls = List.of(a, b).stream()
                .map(task -> CompletableFuture.supplyAsync(() -> {
                    try {
                        assertThat(start.await(30, TimeUnit.SECONDS)).isTrue();
                    } catch (InterruptedException e) {
                        throw new IllegalStateException(e);
                    }
                    return task.get();
                })).toList();
        start.countDown();
        return List.of(calls.get(0).get(60, TimeUnit.SECONDS), calls.get(1).get(60, TimeUnit.SECONDS));
    }

    private static String code(MockHttpServletResponse response) throws Exception {
        return JsonPath.read(response.getContentAsString(), "$.code");
    }

    private long events(String routingKey, UUID aggregateId) {
        return data.count("select count(*) from outbox_event where routing_key = ? and payload ->> 'aggregateId' = ?",
                routingKey, aggregateId.toString());
    }

    /**
     * Quyết toán đua với chốt kỳ 11 của cùng cơ sở. Thắng trước là chốt kỳ: bản tính kỳ 11 thu tiền thuê 01–30/11, phí
     * tháng 11 và khoản phát sinh; quyết toán thấy bản tính kỳ chưa phát hành, 409 {@code SETTLEMENT_NOT_READY}. Thắng
     * trước là quyết toán: nó thu đúng các khoản đó; chốt kỳ không còn xét hợp đồng. Không bao giờ cả hai, không bao giờ
     * không bên nào.
     */
    @Test void settlementRacingPeriodCloseBillsEachAmountOnce() throws Exception {
        int settlementFirst = 0;
        int periodFirst = 0;
        for (int round = 1; round <= ROUNDS; round++) {
            Ready r = ready(round);
            long v = version(r.contract());
            // Lượt lẻ cho chốt kỳ đi trước một chút, lượt chẵn cho quyết toán: hai yêu cầu vẫn chồng nhau (mỗi yêu
            // cầu lâu hơn độ trễ nhiều lần), nhưng cả hai thứ tự đều xảy ra qua các lượt.
            long settlementDelay = round % 2 == 1 ? HEAD_START_MS : 0;
            long periodDelay = round % 2 == 1 ? 0 : HEAD_START_MS;
            List<MockHttpServletResponse> responses = race(
                    () -> after(settlementDelay, () -> call("/v1/contracts/" + r.contract() + "/settlement/close",
                            "{\"version\":" + v + "}")),
                    () -> after(periodDelay, () -> call("/v1/periods/" + r.p11() + "/close", "{\"version\":0}")));
            MockHttpServletResponse settlement = responses.get(0);
            MockHttpServletResponse period = responses.get(1);
            String context = "lượt " + round + ": " + settlement.getContentAsString() + " | "
                    + period.getContentAsString();
            assertThat(settlement.getStatus()).as(context).isLessThan(500);
            assertThat(period.getStatus()).as(context).isEqualTo(200);

            // Mỗi ngày tiền thuê của tháng 11, phí tháng 11 và khoản phát sinh nằm trong đúng một bản tính.
            for (String day : List.of("2026-11-01", "2026-11-15", "2026-11-30")) {
                assertThat(data.count("""
                        select count(*) from receivable_line where contract_id = ? and type = 'RENT'
                           and period_from <= cast(? as date) and period_to >= cast(? as date)""",
                        r.contract(), day, day)).as(context + " " + day).isEqualTo(1);
            }
            assertThat(data.count("""
                    select count(*) from receivable_line where contract_id = ? and type = 'FIXED_FEE'
                       and description like '%11/2026%'""", r.contract())).as(context).isEqualTo(1);
            assertThat(data.count("select count(*) from receivable_line where contract_id = ? and type = 'ONE_OFF'",
                    r.contract())).as(context).isEqualTo(1);
            long settlements = data.count(
                    "select count(*) from receivable where contract_id = ? and kind = 'SETTLEMENT'", r.contract());
            long periodReceivables = data.count(
                    "select count(*) from receivable where contract_id = ? and period_id = ?", r.contract(), r.p11());
            if (settlement.getStatus() == 200) {
                assertThat(settlements).as(context).isEqualTo(1);
                assertThat(periodReceivables).as(context).isZero();
                settlementFirst++;
            } else {
                assertThat(settlement.getStatus()).as(context).isEqualTo(409);
                assertThat(code(settlement)).as(context).isEqualTo("SETTLEMENT_NOT_READY");
                assertThat(settlements).as(context).isZero();
                assertThat(periodReceivables).as(context).isEqualTo(1);
                periodFirst++;
            }
        }
        assertThat(settlementFirst + periodFirst).isEqualTo(ROUNDS);
        LOG.info("Quyết toán đua chốt kỳ: quyết toán thắng {} lượt, chốt kỳ thắng {} lượt", settlementFirst,
                periodFirst);
        // Cả hai thứ tự phải thật sự xảy ra, không thì test không kiểm được gì.
        assertThat(settlementFirst).as("số lượt quyết toán thắng").isPositive();
        assertThat(periodFirst).as("số lượt chốt kỳ thắng").isPositive();
    }

    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(SettlementRaceTest.class);

    /** Độ trễ cho bên đi sau trong một lượt (mili giây). */
    static final long HEAD_START_MS = 15;

    private static MockHttpServletResponse after(long delayMs, Supplier<MockHttpServletResponse> call) {
        if (delayMs > 0) {
            try {
                Thread.sleep(delayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
        return call.get();
    }

    /** Hai lần chốt cùng lúc với cùng phiên bản: một 200, một 409; một bản tính, một bộ sự kiện. */
    @Test void closeRacingCloseCreatesOneSettlement() throws Exception {
        for (int round = 1; round <= 5; round++) {
            Ready r = ready(round);
            long v = version(r.contract());
            jdbc.update("delete from outbox_event");
            Supplier<MockHttpServletResponse> close =
                    () -> call("/v1/contracts/" + r.contract() + "/settlement/close", "{\"version\":" + v + "}");
            List<MockHttpServletResponse> responses = race(close, close);
            String context = "lượt " + round + ": " + responses.get(0).getContentAsString() + " | "
                    + responses.get(1).getContentAsString();
            assertThat(responses).extracting(MockHttpServletResponse::getStatus).as(context)
                    .containsExactlyInAnyOrder(200, 409);
            MockHttpServletResponse loser = responses.get(0).getStatus() == 409 ? responses.get(0) : responses.get(1);
            assertThat(code(loser)).as(context).isEqualTo("CONCURRENT_UPDATE");
            assertThat(data.count("select count(*) from receivable where contract_id = ? and kind = 'SETTLEMENT'",
                    r.contract())).as(context).isEqualTo(1);
            assertThat(events(RoutingKeys.CONTRACT_UPSERTED, r.contract())).as(context).isEqualTo(1);
            assertThat(data.count("select count(*) from outbox_event where routing_key = ?",
                    RoutingKeys.RECEIVABLE_CALCULATED)).as(context).isEqualTo(1);
        }
    }

    /** Chốt đua với hủy báo trả (cùng phiên bản): đúng một bên thắng, bên kia 409; trạng thái nhất quán. */
    @Test void closeRacingNoticeCancelLeavesOneOutcome() throws Exception {
        for (int round = 1; round <= 5; round++) {
            Ready r = ready(round);
            long v = version(r.contract());
            jdbc.update("delete from outbox_event");
            List<MockHttpServletResponse> responses = race(
                    () -> call("/v1/contracts/" + r.contract() + "/settlement/close", "{\"version\":" + v + "}"),
                    () -> call("/v1/contracts/" + r.contract() + "/notice/cancel", "{\"version\":" + v + "}"));
            String context = "lượt " + round + ": " + responses.get(0).getContentAsString() + " | "
                    + responses.get(1).getContentAsString();
            assertThat(responses).extracting(MockHttpServletResponse::getStatus).as(context)
                    .containsExactlyInAnyOrder(200, 409);
            String status = jdbc.queryForObject("select status from contract where id = ?", String.class,
                    r.contract());
            long settlements = data.count(
                    "select count(*) from receivable where contract_id = ? and kind = 'SETTLEMENT'", r.contract());
            if (responses.get(0).getStatus() == 200) {
                assertThat(status).as(context).isEqualTo("DEPOSIT_PENDING");
                assertThat(settlements).as(context).isEqualTo(1);
            } else {
                assertThat(status).as(context).isEqualTo("ACTIVE");
                assertThat(settlements).as(context).isZero();
            }
            assertThat(events(RoutingKeys.CONTRACT_UPSERTED, r.contract())).as(context).isEqualTo(1);
        }
    }
}
