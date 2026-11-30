package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.RoutingKeys;
import vn.bmy.leasing.exception.Constraints;

/**
 * Chốt kỳ (kế hoạch 2c, việc 8; 8.2 bước 2–4, Q-05, Q-06, Q-10, Q-22, Q-25, Q-51, Q-55): điều kiện chặn, hợp đồng
 * bị bỏ qua, lịch riêng, hai kỳ liên tiếp. Hôm nay 04/12/2026 ({@link ActivationApiTest.FixedClock}, cùng Spring
 * context với {@code PeriodReadingApiTest}); chốt sớm hay muộn so với ngày đọc đều được (Q-10).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class PeriodCloseApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID propertyId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        propertyId = data.property("Tòa Bình Minh", true);
        tenantId = data.tenant("Hoàng Mai Chi", "0903000203");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private long events(String routingKey) {
        return data.count("select count(*) from outbox_event where routing_key = ?", routingKey);
    }

    private void assertNothingWritten(UUID periodId) {
        assertThat(jdbc.queryForObject("select status from billing_period where id = ?", String.class, periodId))
                .isEqualTo("OPEN");
        assertThat(data.count("select version from billing_period where id = ?", periodId)).isZero();
        assertThat(data.count("select count(*) from receivable where kind = 'PERIOD'")).isZero();
        assertThat(data.count("select count(*) from contract_billing_state")).isZero();
        assertThat(events(RoutingKeys.BILLING_PERIOD_UPSERTED)).isZero();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    /** Phòng có đồng hồ điện, hợp đồng đang chạy từ 01/05/2026 với T = 30/11 (bản tính kỳ 10 chèn thẳng). */
    private UUID[] roomWithElectricity(String code) throws Exception {
        UUID unit = data.unit(propertyId, code);
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.draft(unit, tenantId, "2026-05-01", "2027-04-30", 6_000_000);
        data.activate(contract);
        return new UUID[] {contract, meter};
    }

    @Test void closeRequiresPreviousPeriodClosed() throws Exception {
        data.openPeriod(propertyId, "2026-10");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        jdbc.update("delete from outbox_event");

        data.close(p11, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PREVIOUS_PERIOD_OPEN"));
        assertNothingWritten(p11);
    }

    @Test void closeBlockedByMissingReadingNamesTheUnit() throws Exception {
        UUID[] p203 = roomWithElectricity("P.203");
        UUID[] p101 = roomWithElectricity("P.101");
        data.moveIn(p203[0], p203[1], 4182, "2026-05-01");
        data.moveIn(p101[0], p101[1], 3000, "2026-05-01");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.enter(p11, p101[1], 3112, "2026-11-25");
        jdbc.update("delete from outbox_event");

        String json = data.close(p11, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_READY"))
           .andExpect(jsonPath("$.errors.length()").value(1))
           .andExpect(jsonPath("$.errors[0].field").value("P.203"))
           .andReturn().getResponse().getContentAsString();
        assertThat((String) JsonPath.read(json, "$.detail")).contains("P.203").doesNotContain("P.101");
        assertThat((String) JsonPath.read(json, "$.errors[0].message")).contains("Thiếu chỉ số điện");
        assertNothingWritten(p11);
    }

    @Test void closeBlockedByMissingMoveInReading() throws Exception {
        UUID unit = data.unit(propertyId, "P.304");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.draft(unit, tenantId, "2026-11-16", "2027-11-15", 6_500_000);
        data.activate(contract);
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.enter(p11, meter, 2770, "2026-11-25");
        jdbc.update("delete from outbox_event");

        data.close(p11, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_READY"))
           .andExpect(jsonPath("$.errors[0].field").value("P.304"))
           .andExpect(jsonPath("$.errors[0].message").value(containsString("nhận phòng")));
        assertNothingWritten(p11);

        data.moveIn(contract, meter, 2740, "2026-11-16");
        data.close(p11, 0).andExpect(status().isOk()).andExpect(jsonPath("$.period.receivableCount").value(1));
    }

    @Test void closeBlockedByUnconfirmedAnomaly() throws Exception {
        UUID[] p305 = roomWithElectricity("P.305");
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReading(p10, p305[1], p305[0], 6118, 138L, "2026-10-25");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        String entered = data.enter(p11, p305[1], 6380, "2026-11-25");
        jdbc.update("delete from outbox_event");

        data.close(p11, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_READY"))
           .andExpect(jsonPath("$.errors[0].field").value("P.305"))
           .andExpect(jsonPath("$.errors[0].message").value(containsString("bất thường")));
        assertNothingWritten(p11);

        data.confirmAnomaly(entered);
        data.close(p11, 0).andExpect(status().isOk());
    }

    @Test void closingTwiceIs409() throws Exception {
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.close(p11, 0).andExpect(status().isOk()).andExpect(jsonPath("$.period.version").value(1));
        jdbc.update("delete from outbox_event");

        data.close(p11, 1)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_CLOSED"));
        assertThat(events(RoutingKeys.BILLING_PERIOD_UPSERTED)).isZero();
    }

    @Test void staleVersionIs409() throws Exception {
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        jdbc.update("delete from outbox_event");

        data.close(p11, 3)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        assertNothingWritten(p11);
        data.close(UUID.randomUUID(), 0)
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
    }

    @Test void expiredUnhandledContractIsSkippedButStillNeedsReading() throws Exception {
        UUID[] room = roomWithElectricity("P.102");
        data.moveIn(room[0], room[1], 3000, "2026-05-01");
        // Đã qua ngày kết thúc mà chưa gia hạn, chưa báo trả (Q-25): ghi thẳng, vì kích hoạt không nhận hợp đồng đã hết hạn.
        jdbc.update("update contract set end_date = '2026-10-31' where id = ?", room[0]);
        UUID p11 = data.openPeriod(propertyId, "2026-11");

        data.close(p11, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_READY"))
           .andExpect(jsonPath("$.errors[0].field").value("P.102"));

        data.enter(p11, room[1], 3096, "2026-11-25");
        jdbc.update("delete from outbox_event");
        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.period.receivableCount").value(0))
           .andExpect(jsonPath("$.receivables.length()").value(0))
           .andExpect(jsonPath("$.skipped.length()").value(1))
           .andExpect(jsonPath("$.skipped[0].contractId").value(room[0].toString()))
           .andExpect(jsonPath("$.skipped[0].unitCode").value("P.102"))
           .andExpect(jsonPath("$.skipped[0].reason").value("EXPIRED_UNHANDLED"));
        assertThat(data.count("select count(*) from receivable where kind = 'PERIOD'")).isZero();
        assertThat(data.count("select count(*) from contract_billing_state")).isZero();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    @Test void contractWithNothingToChargeIsSkippedAndNotCounted() throws Exception {
        // Bắt đầu 01/12, kích hoạt 04/12: hóa đơn đầu thu tháng 12; kỳ 11 không có tiền thuê, phí hay điện nước nào.
        UUID unit = data.unit(propertyId, "VILLA");
        UUID contract = data.draft(unit, tenantId, "2026-12-01", "2027-11-30", 45_000_000);
        data.activate(contract);
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        jdbc.update("delete from outbox_event");

        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.period.status").value("CLOSED"))
           .andExpect(jsonPath("$.period.receivableCount").value(0))
           .andExpect(jsonPath("$.receivables.length()").value(0))
           .andExpect(jsonPath("$.skipped[0].reason").value("NOTHING_TO_CHARGE"));
        assertThat(data.count("select count(*) from receivable where kind = 'PERIOD'")).isZero();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
        assertThat(events(RoutingKeys.BILLING_PERIOD_UPSERTED)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'receivableCount' from outbox_event "
                + "where routing_key = ?", String.class, RoutingKeys.BILLING_PERIOD_UPSERTED)).isEqualTo("0");
    }

    @Test void customScheduleContractGetsItsOwnIssueAndDueDate() throws Exception {
        // Theo ngày bắt đầu 16, trả trước, phát hành ngày 7 (Q-04): kỳ 11 phát hành 07/12, hạn 16/12.
        UUID unit = data.unit(propertyId, "P.202");
        UUID contract = data.draftWith(unit, tenantId, "2026-09-16", "2027-09-15", 6_000_000,
                "{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\",\"issueDay\":7}");
        data.activate(contract);
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        // T = 15/12 (đã thu đến hết tháng tiền thuê 16/11–15/12).
        data.periodReceivable(contract, p10, "2026-10-16", "2026-12-15", 12_000_000, "2026-11-07", "2026-11-16");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        jdbc.update("delete from outbox_event");

        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.receivables[0].issueDate").value("2026-12-07"))
           .andExpect(jsonPath("$.receivables[0].dueDate").value("2026-12-16"));
        assertThat(jdbc.queryForObject("select schedule_kind from receivable where period_id = ?", String.class, p11))
                .isEqualTo("START_DAY");
        assertThat(jdbc.queryForObject("select issue_day from receivable where period_id = ?", Integer.class, p11))
                .isEqualTo(7);
        List<String> rent = jdbc.queryForList("""
                select l.period_from || '/' || l.period_to from receivable_line l
                join receivable r on r.id = l.receivable_id
                where r.period_id = ? and l.type = 'RENT'""", String.class, p11);
        assertThat(rent).containsExactly("2026-12-16/2027-01-15");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'dueDate' from outbox_event "
                + "where routing_key = ?", String.class, RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo("2026-12-16");
    }

    @Test void secondPeriodChargesNextRentMonthOnlyOnce() throws Exception {
        UUID unit = data.unit(propertyId, "VILLA");
        UUID contract = data.draft(unit, tenantId, "2026-11-01", null, 45_000_000);
        data.activate(contract);
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.close(p11, 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables[0].totalVnd")
                .value(45_000_000));
        UUID p12 = data.openPeriod(propertyId, "2026-12");
        data.close(p12, 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables[0].totalVnd")
                .value(45_000_000));

        List<String> rent = jdbc.queryForList("""
                select period_from || '/' || period_to from receivable_line
                where contract_id = ? and type = 'RENT' order by period_from""", String.class, contract);
        assertThat(rent).containsExactly("2026-11-01/2026-11-30", "2026-12-01/2026-12-31", "2027-01-01/2027-01-31");
        assertThat(jdbc.queryForObject("select rent_through_before from receivable where period_id = ?",
                LocalDate.class, p12)).isEqualTo("2026-12-31");
        assertThat(jdbc.queryForObject("select fees_through_before from receivable where period_id = ?",
                String.class, p12)).isEqualTo("2026-11");
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, contract)).isEqualTo("2026-12");
    }

    @Test void rentLineOverlapIsStillRejectedByDatabase() throws Exception {
        UUID unit = data.unit(propertyId, "VILLA");
        UUID contract = data.draft(unit, tenantId, "2026-11-01", null, 45_000_000);
        data.activate(contract);
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.close(p11, 0).andExpect(status().isOk());
        UUID receivable = jdbc.queryForObject("select id from receivable where period_id = ?", UUID.class, p11);

        DataIntegrityViolationException e = catchThrowableOfType(DataIntegrityViolationException.class,
                () -> jdbc.update("""
                        insert into receivable_line (id, receivable_id, contract_id, position, type, description,
                                                     amount_vnd, period_from, period_to,
                                                     created_at, created_by, updated_at, updated_by)
                        values (?, ?, ?, 9, 'RENT', 'Tiền thuê trùng', 1, '2026-12-31', '2027-01-05',
                                now(), 't', now(), 't')""", UUID.randomUUID(), receivable, contract));
        assertThat(Constraints.is(e, "receivable_line_rent_no_overlap")).isTrue();
    }
}
