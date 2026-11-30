package vn.bmy.leasing.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.leasing.service.PeriodCloseSampleDataTest;

/**
 * Tóm tắt kỳ cho màn Chốt kỳ (kế hoạch 2c, việc 11, Q-05): tiến độ chỉ số, đối chiếu bản tính, tổng theo loại dòng.
 * Hôm nay là 25/11/2026 ({@link PeriodCloseSampleDataTest.FixedClock}, cùng Spring context với test dữ liệu mẫu).
 */
@AutoConfigureMockMvc
@Import(PeriodCloseSampleDataTest.FixedClock.class)
class PeriodSummaryApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;

    @BeforeEach void setUp() {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    @Test void summaryOfSamplePeriod11() throws Exception {
        SamplePeriod11 sample = SamplePeriod11.prepare(data, mvc, jdbc);
        data.close(sample.periodId, 0).andExpect(status().isOk());
        // Một bản tính đã phát hành đúng lần tính, một bản đã phát hành nhưng bị tính lại sau đó.
        UUID issued = data.periodReceivableOf(sample.contracts.get("P.101"), sample.periodId);
        data.markIssued(issued);
        UUID stale = data.periodReceivableOf(sample.contracts.get("P.102"), sample.periodId);
        data.markIssued(stale);
        jdbc.update("update receivable set needs_recalc = true, calc_no = 2 where id = ?", stale);

        mvc.perform(get("/v1/periods/" + sample.periodId + "/summary").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.period.id").value(sample.periodId.toString()))
           .andExpect(jsonPath("$.period.status").value("CLOSED"))
           .andExpect(jsonPath("$.period.receivableCount").value(10))
           .andExpect(jsonPath("$.readingProgress.required").value(20))
           .andExpect(jsonPath("$.readingProgress.entered").value(20))
           .andExpect(jsonPath("$.readingProgress.anomaliesUnconfirmed").value(0))
           .andExpect(jsonPath("$.receivables.count").value(10))
           .andExpect(jsonPath("$.receivables.totalVnd").value(67_004_500))
           .andExpect(jsonPath("$.receivables.issued").value(1))
           .andExpect(jsonPath("$.receivables.needsRecalc").value(1))
           .andExpect(jsonPath("$.byType.length()").value(5))
           .andExpect(jsonPath("$.byType[0].type").value("RENT"))
           .andExpect(jsonPath("$.byType[0].totalVnd").value(59_600_000))
           .andExpect(jsonPath("$.byType[1].type").value("ELECTRICITY"))
           .andExpect(jsonPath("$.byType[1].totalVnd").value(2_870_500))
           .andExpect(jsonPath("$.byType[2].type").value("WATER"))
           .andExpect(jsonPath("$.byType[2].totalVnd").value(1_564_000))
           .andExpect(jsonPath("$.byType[3].type").value("FIXED_FEE"))
           .andExpect(jsonPath("$.byType[3].totalVnd").value(2_850_000))
           .andExpect(jsonPath("$.byType[4].type").value("ONE_OFF"))
           .andExpect(jsonPath("$.byType[4].totalVnd").value(120_000))
           .andExpect(jsonPath("$.skipped.length()").value(0));
    }

    @Test void summaryOfOpenPeriodShowsReadingProgress() throws Exception {
        UUID propertyId = data.property("Apartment", true);
        UUID unit = data.unit(propertyId, "P.305");
        UUID elec = data.meter(unit, "ELECTRICITY");
        UUID water = data.meter(unit, "WATER");
        UUID tenant = data.tenant("Lý Nhật Nam", "0903000305");
        UUID contract = data.activeContract(unit, tenant, "2026-08-01");
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReading(p10, elec, contract, 6118, 138L, "2026-10-25");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.enter(p11, elec, 6380, "2026-11-25"); // 262 kWh so với 138: bất thường, chưa xác nhận

        mvc.perform(get("/v1/periods/" + p11 + "/summary").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.period.status").value("OPEN"))
           .andExpect(jsonPath("$.readingProgress.required").value(2))
           .andExpect(jsonPath("$.readingProgress.entered").value(1))
           .andExpect(jsonPath("$.readingProgress.anomaliesUnconfirmed").value(1))
           .andExpect(jsonPath("$.receivables.count").value(0))
           .andExpect(jsonPath("$.receivables.totalVnd").value(0))
           .andExpect(jsonPath("$.receivables.issued").value(0))
           .andExpect(jsonPath("$.receivables.needsRecalc").value(0))
           .andExpect(jsonPath("$.byType.length()").value(0))
           .andExpect(jsonPath("$.skipped.length()").value(0));
    }

    @Test void unknownPeriodIs404AndOwnerViewerIs403() throws Exception {
        mvc.perform(get("/v1/periods/" + UUID.randomUUID() + "/summary").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
        mvc.perform(get("/v1/periods/" + UUID.randomUUID() + "/summary").with(TestJwt.withRoles("OWNER_VIEWER")))
           .andExpect(status().isForbidden());
    }
}
