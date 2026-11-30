package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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
import vn.bmy.events.RoutingKeys;
import vn.bmy.leasing.controller.ActivationApiTest;
import vn.bmy.leasing.controller.PeriodTestData;

/**
 * Việc định kỳ mở kỳ (kế hoạch 2c, việc 5; Q-10). {@code runOnce} nhận ngày "hôm nay" từ test. Cùng Spring context
 * với các test API dùng {@link ActivationApiTest.FixedClock} (hôm nay 04/12/2026 cho kích hoạt hợp đồng).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class PeriodOpenerTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired PeriodOpener opener;

    PeriodTestData data;
    UUID tenantId;
    UUID withContract;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        tenantId = data.tenant("Nguyễn Hoài An", "0903000101");
        withContract = data.property("Tòa Bình Minh", true);
        data.activeContract(data.unit(withContract, "P.101"), tenantId, "2026-07-01");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private long periods(UUID property) {
        return data.count("select count(*) from billing_period where property_id = ?", property);
    }

    private long periodEvents() {
        return data.count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.BILLING_PERIOD_UPSERTED);
    }

    @Test void opensOnReadingDayOnceForPropertiesWithActiveContracts() throws Exception {
        UUID draftOnly = data.property("Chỉ có nháp", true);
        data.draft(data.unit(draftOnly, "A.1"), tenantId, "2026-07-01");
        UUID inactive = data.property("Ngừng dùng", true);
        data.activeContract(data.unit(inactive, "B.1"), tenantId, "2026-07-01");
        data.deactivateProperty(inactive);
        UUID readsOn20 = data.property("Đọc ngày 20", true);
        data.activeContract(data.unit(readsOn20, "C.1"), tenantId, "2026-07-01");
        mvc.perform(put("/v1/properties/" + readsOn20 + "/settings").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(
                        "{\"readingDay\":20,\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"PREPAID\","
                                + "\"issueDay\":26}}"))
           .andExpect(status().isOk());

        assertThat(opener.runOnce(LocalDate.of(2026, 11, 25))).isEqualTo(2);

        assertThat(jdbc.queryForObject("""
                select period_month || ' ' || reading_date || ' ' || status from billing_period
                where property_id = ?""", String.class, withContract)).isEqualTo("2026-11 2026-11-25 OPEN");
        assertThat(jdbc.queryForObject("select reading_date::text from billing_period where property_id = ?",
                String.class, readsOn20)).isEqualTo("2026-11-20");
        assertThat(periods(draftOnly)).isZero();
        assertThat(periods(inactive)).isZero();
        assertThat(periodEvents()).isEqualTo(2);
    }

    @Test void opensForPropertyWhoseOnlyContractHasGivenNotice() throws Exception {
        // Q-10, Q-23: hợp đồng đã báo trả vẫn được đọc đồng hồ và chốt kỳ (ra sau ngày phát hành thì còn hóa đơn kỳ).
        UUID villa = data.property("Villa", true);
        UUID contract = data.activeContract(data.unit(villa, "VILLA"), tenantId, "2026-09-01");
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"moveOutDate\":\"2027-01-31\",\"version\":" + version + "}"))
           .andExpect(status().isOk());

        assertThat(opener.runOnce(LocalDate.of(2026, 11, 25))).isEqualTo(2);
        assertThat(periods(villa)).isEqualTo(1);
    }

    @Test void doesNotOpenBeforeReadingDay() {
        assertThat(opener.runOnce(LocalDate.of(2026, 11, 24))).isZero();
        assertThat(periods(withContract)).isZero();
        assertThat(periodEvents()).isZero();
    }

    @Test void doesNotOpenWhenPreviousMonthMissing() {
        data.closedPeriod(withContract, "2026-09", "2026-09-25");
        assertThat(opener.runOnce(LocalDate.of(2026, 11, 26))).isZero();
        assertThat(periods(withContract)).isEqualTo(1);

        data.closedPeriod(withContract, "2026-10", "2026-10-25");
        assertThat(opener.runOnce(LocalDate.of(2026, 11, 26))).isEqualTo(1);
        assertThat(data.count("select count(*) from billing_period where property_id = ? and period_month = '2026-11'",
                withContract)).isEqualTo(1);
    }

    @Test void runningTwiceOpensOnce() {
        assertThat(opener.runOnce(LocalDate.of(2026, 11, 25))).isEqualTo(1);
        assertThat(opener.runOnce(LocalDate.of(2026, 11, 30))).isZero();
        assertThat(periods(withContract)).isEqualTo(1);
        assertThat(periodEvents()).isEqualTo(1);
    }
}
