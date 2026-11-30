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

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.leasing.controller.PeriodTestData;

/**
 * Kích hoạt và chốt kỳ cùng cơ sở chạy song song (luồng thật, database thật; phán quyết R2). Hợp đồng nháp bắt đầu
 * 28/11, hôm nay 25/11 ({@link PeriodCloseSampleDataTest.FixedClock}). Sau khi cả hai xong, tháng 12 của hợp đồng nằm
 * trong đúng một dòng {@code RENT}: ở hóa đơn đầu nếu kích hoạt chạy sau khi chốt đã xác nhận (kỳ 11 khi đó không có
 * bản tính của hợp đồng), ở bản tính kỳ 11 nếu kích hoạt xác nhận trước khi chốt tính; không bao giờ cả hai, không bao
 * giờ không có.
 */
@AutoConfigureMockMvc
@Import(PeriodCloseSampleDataTest.FixedClock.class)
class PeriodCloseRaceTest extends IntegrationTestBase {

    static final int ROUNDS = 20;

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        tenantId = data.tenant("Mai Khánh Linh", "0903000401");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private MockHttpServletResponse call(String path, String body) {
        try {
            return mvc.perform(post(path).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                    .content(body)).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test void activationRacingCloseChargesTheMonthExactlyOnce() throws Exception {
        int inFirstInvoice = 0;
        int inPeriodReceivable = 0;
        for (int round = 1; round <= ROUNDS; round++) {
            UUID propertyId = data.property("Tòa đua " + round, true);
            UUID unit = data.unit(propertyId, "P.401");
            UUID contract = data.draft(unit, tenantId, "2026-11-28", null, 7_000_000);
            UUID period = data.openPeriod(propertyId, "2026-11");

            CountDownLatch start = new CountDownLatch(1);
            List<Supplier<MockHttpServletResponse>> tasks = List.of(
                    () -> call("/v1/contracts/" + contract + "/activate", "{\"version\":0}"),
                    () -> call("/v1/periods/" + period + "/close", "{\"version\":0}"));
            List<CompletableFuture<MockHttpServletResponse>> calls = tasks.stream()
                    .map(task -> CompletableFuture.supplyAsync(() -> {
                        try {
                            assertThat(start.await(30, TimeUnit.SECONDS)).isTrue();
                        } catch (InterruptedException e) {
                            throw new IllegalStateException(e);
                        }
                        return task.get();
                    })).toList();
            start.countDown();
            MockHttpServletResponse activation = calls.get(0).get(60, TimeUnit.SECONDS);
            MockHttpServletResponse close = calls.get(1).get(60, TimeUnit.SECONDS);

            String context = "lượt " + round + ": " + activation.getContentAsString() + " | "
                    + close.getContentAsString();
            assertThat(activation.getStatus()).as(context).isEqualTo(200);
            assertThat(close.getStatus()).as(context).isEqualTo(200);

            long decemberLines = data.count("""
                    select count(*) from receivable_line
                    where contract_id = ? and type = 'RENT' and period_from <= '2026-12-01' and period_to >= '2026-12-01'
                    """, contract);
            assertThat(decemberLines).as(context).isEqualTo(1);
            long inFirst = data.count("""
                    select count(*) from receivable_line l join receivable r on r.id = l.receivable_id
                    where r.contract_id = ? and r.kind = 'FIRST' and l.type = 'RENT' and l.period_from = '2026-12-01'
                    """, contract);
            long periodReceivables = data.count(
                    "select count(*) from receivable where contract_id = ? and period_id = ?", contract, period);
            if (inFirst == 1) {
                // Kích hoạt sau chốt: kỳ 11 đã chốt nên hóa đơn đầu có tháng 12; kỳ 11 không có bản tính của hợp đồng.
                assertThat(periodReceivables).as(context).isZero();
                inFirstInvoice++;
            } else {
                // Kích hoạt trước chốt: hóa đơn đầu chỉ có 28/11–30/11, tháng 12 ở bản tính kỳ 11.
                assertThat(periodReceivables).as(context).isEqualTo(1);
                assertThat(data.count("select receivable_count from billing_period where id = ?", period))
                        .as(context).isEqualTo(1);
                inPeriodReceivable++;
            }
            assertThat(inFirstInvoice + inPeriodReceivable).isEqualTo(round);
        }
    }
}
