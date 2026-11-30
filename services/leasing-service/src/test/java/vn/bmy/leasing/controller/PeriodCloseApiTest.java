package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import vn.bmy.common.test.TestJwt;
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

    // ---- Gom đầu vào (PeriodInputAssembler): chọn khoản phí, đơn giá, số lượng, số người (Q-14, Q-15, Q-17) ----

    private static final String TIERS = "[{\"upTo\":100,\"priceVnd\":2000},{\"upTo\":200,\"priceVnd\":2500},"
            + "{\"upTo\":null,\"priceVnd\":3000}]";

    private UUID electricityFee() throws Exception {
        return data.fee(propertyId, "{\"name\":\"Điện\",\"kind\":\"METERED_TIERED\",\"meterType\":\"ELECTRICITY\","
                + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"tiers\":" + TIERS + "}}");
    }

    private UUID waterFee() throws Exception {
        return data.fee(propertyId, "{\"name\":\"Nước\",\"kind\":\"METERED_FLAT\",\"meterType\":\"WATER\","
                + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":17000}}");
    }

    private UUID monthlyFee(String name, String kind, Integer quantity, long price) throws Exception {
        return data.fee(propertyId, "{\"name\":\"" + name + "\",\"kind\":\"" + kind + "\""
                + (quantity == null ? "" : ",\"defaultQuantity\":" + quantity)
                + ",\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":" + price + "}}");
    }

    private void endFee(UUID feeId, String endedOn) throws Exception {
        mvc.perform(post("/v1/fees/" + feeId
                        + "/end").with(TestJwt.withRoles("ADMIN"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"endedOn\":\"" + endedOn + "\",\"version\":0}"))
           .andExpect(status().isOk());
    }

    /**
     * Hợp đồng P.101 từ 01/05/2026, 6.000.000, kích hoạt; {@code extraJson} thêm vào thân nháp (ghi đè phí, người ở
     * cùng). Lịch sử bằng SQL: kỳ 10 đã chốt, bản tính kỳ 10 thu 01/06–30/11 (T = 30/11), con trỏ phí
     * {@code feesThrough}; có đồng hồ thì chỉ số 25/10: điện 1.000, nước 100. Mở kỳ 11 và nhập điện 1.050 (50 kWh),
     * nước 105 (5 m³). Trả {hợp đồng, kỳ 11}.
     */
    private UUID[] contractInPeriod11(String extraJson, boolean meters, String feesThrough) throws Exception {
        UUID unit = data.unit(propertyId, "P.101");
        UUID elec = meters ? data.meter(unit, "ELECTRICITY") : null;
        UUID water = meters ? data.meter(unit, "WATER") : null;
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId + "\","
                                + "\"startDate\":\"2026-05-01\",\"endDate\":\"2027-04-30\",\"rentVnd\":6000000"
                                + extraJson + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        UUID contract = UUID.fromString(JsonPath.read(json, "$.id"));
        data.activate(contract);
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReceivable(contract, p10, "2026-06-01", "2026-11-30", 6_000_000, "2026-10-26", "2026-11-05");
        data.feesChargedThrough(contract, feesThrough);
        if (meters) {
            data.periodReading(p10, elec, contract, 1000, null, "2026-10-25");
            data.periodReading(p10, water, contract, 100, null, "2026-10-25");
        }
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        if (meters) {
            data.enter(p11, elec, 1050, "2026-11-25");
            data.enter(p11, water, 105, "2026-11-25");
        }
        return new UUID[] {contract, p11};
    }

    /** Các dòng của bản tính kỳ: "loại|số lượng|đơn giá|số tiền", theo thứ tự. */
    private List<String> lines(UUID periodId) {
        return jdbc.queryForList("""
                select l.type || '|' || coalesce(l.quantity, 0) || '|' || coalesce(l.unit_price_vnd, 0) || '|'
                       || l.amount_vnd
                from receivable_line l join receivable r on r.id = l.receivable_id
                where r.period_id = ? order by l.position""", String.class, periodId);
    }

    @Test void overrideRateAppliesOnlyFromItsEffectiveDate() throws Exception {
        UUID electricity = electricityFee();
        UUID water = waterFee();
        UUID service = monthlyFee("Phí dịch vụ", "FIXED", 1, 300_000);
        // Điện: giá riêng 1.800 từ 01/11 (trước ngày đọc 25/11) thắng bảng của cơ sở. Nước: giá riêng 10.000 từ 26/11
        // (sau ngày đọc) chưa có hiệu lực, dùng 17.000 của cơ sở. Phí dịch vụ: 250.000 từ 31/10, 200.000 từ 26/11.
        UUID[] c = contractInPeriod11(",\"feeOverrides\":["
                + "{\"feeItemId\":\"" + electricity + "\",\"mode\":\"OVERRIDE\",\"rates\":[{\"effectiveFrom\":"
                + "\"2026-11-01\",\"tiers\":[{\"upTo\":null,\"priceVnd\":1800}]}]},"
                + "{\"feeItemId\":\"" + water + "\",\"mode\":\"OVERRIDE\",\"rates\":[{\"effectiveFrom\":"
                + "\"2026-11-26\",\"unitPriceVnd\":10000}]},"
                + "{\"feeItemId\":\"" + service + "\",\"mode\":\"OVERRIDE\",\"rates\":["
                + "{\"effectiveFrom\":\"2026-10-31\",\"unitPriceVnd\":250000},"
                + "{\"effectiveFrom\":\"2026-11-26\",\"unitPriceVnd\":200000}]}]", true, "2026-09");

        data.close(c[1], 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables[0].totalVnd")
                .value(6_675_000));
        // Tháng 10 thu bù lấy giá tại 31/10 (250.000, không phải 300.000 của 25/10); tháng 11 lấy giá tại ngày đọc
        // 25/11 (vẫn 250.000, vì 200.000 từ 26/11).
        assertThat(lines(c[1])).containsExactly(
                "RENT|1|6000000|6000000",
                "ELECTRICITY|50|1800|90000",
                "WATER|5|17000|85000",
                "FIXED_FEE|1|250000|250000",
                "FIXED_FEE|1|250000|250000");
    }

    @Test void excludedFeesGiveNoLines() throws Exception {
        UUID electricity = electricityFee();
        waterFee();
        UUID service = monthlyFee("Phí dịch vụ", "FIXED", 1, 300_000);
        UUID[] c = contractInPeriod11(",\"feeOverrides\":["
                + "{\"feeItemId\":\"" + electricity + "\",\"mode\":\"EXCLUDED\"},"
                + "{\"feeItemId\":\"" + service + "\",\"mode\":\"EXCLUDED\"}]", true, "2026-10");

        data.close(c[1], 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables[0].totalVnd")
                .value(6_085_000));
        assertThat(lines(c[1])).containsExactly("RENT|1|6000000|6000000", "WATER|5|17000|85000");
    }

    @Test void endedFeesStopFromTheirEndDate() throws Exception {
        UUID electricity = electricityFee();
        waterFee();
        UUID service = monthlyFee("Phí dịch vụ", "FIXED", 1, 300_000);
        UUID garbage = monthlyFee("Rác", "FIXED", 1, 50_000);
        // Điện ngừng đúng ngày đọc 25/11; phí dịch vụ ngừng 20/11; rác ngừng 26/11 (sau ngày đọc).
        UUID[] c = contractInPeriod11("", true, "2026-09");
        endFee(electricity, "2026-11-25");
        endFee(service, "2026-11-20");
        endFee(garbage, "2026-11-26");

        data.close(c[1], 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables[0].totalVnd")
                .value(6_485_000));
        // Không dòng điện; tháng 10 (giá tại 31/10, trước ngày ngừng) có cả hai phí; tháng 11 chỉ còn rác.
        assertThat(lines(c[1])).containsExactly(
                "RENT|1|6000000|6000000",
                "WATER|5|17000|85000",
                "FIXED_FEE|1|300000|300000",
                "FIXED_FEE|1|50000|50000",
                "FIXED_FEE|1|50000|50000");
    }

    @Test void fixedQuantityOverrideAndPerHeadFee() throws Exception {
        UUID parking = monthlyFee("Gửi xe", "FIXED", 0, 100_000);
        UUID service = monthlyFee("Phí dịch vụ", "FIXED", 1, 300_000);
        monthlyFee("Rác", "PER_HEAD", null, 20_000);
        // Gửi xe 2 xe; phí dịch vụ số lượng 0 (không dòng); rác theo đầu người: khách + 2 người ở cùng = 3.
        UUID[] c = contractInPeriod11(",\"occupants\":[{\"fullName\":\"Trần Văn Bình\"},{\"fullName\":\"Trần Thị Cúc\"}],"
                + "\"feeOverrides\":["
                + "{\"feeItemId\":\"" + parking + "\",\"mode\":\"OVERRIDE\",\"quantity\":2},"
                + "{\"feeItemId\":\"" + service + "\",\"mode\":\"OVERRIDE\",\"quantity\":0}]", false, "2026-10");

        data.close(c[1], 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables[0].totalVnd")
                .value(6_260_000));
        assertThat(lines(c[1])).containsExactly(
                "RENT|1|6000000|6000000",
                "FIXED_FEE|2|100000|200000",
                "PER_HEAD_FEE|3|20000|60000");
    }

    @Test void failureOnALaterContractRollsBackTheWholeClose() throws Exception {
        UUID a = data.draft(data.unit(propertyId, "P.101"), tenantId, "2026-11-01", null, 6_000_000);
        UUID b = data.draft(data.unit(propertyId, "P.102"), tenantId, "2026-11-01", null, 5_500_000);
        data.activate(a);
        data.activate(b);
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        UUID first = a.compareTo(b) < 0 ? a : b;
        UUID second = first.equals(a) ? b : a;
        data.feesChargedThrough(first, "2026-10");
        // Hợp đồng tính sau (theo mã) đã có sẵn một bản tính kỳ 11 (chèn thẳng, không dòng): lưu bản tính của nó vi
        // phạm receivable_contract_kind_period_uq giữa chừng, sau khi bản tính của hợp đồng đầu đã được tính.
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, voided, schedule_kind, due_day, rent_timing, issue_day,
                                        total_vnd, created_at, created_by, updated_at, updated_by)
                values (?, ?, 'PERIOD', ?, 1, '2026-11-26', '2026-12-05', false, false, 'FIXED_DAY', 5, 'PREPAID', 26,
                        0, now(), 't', now(), 't')""", UUID.randomUUID(), second, p11);
        jdbc.update("delete from outbox_event");

        data.close(p11, 0).andExpect(status().isInternalServerError());

        assertThat(jdbc.queryForObject("select status from billing_period where id = ?", String.class, p11))
                .isEqualTo("OPEN");
        assertThat(data.count("select version from billing_period where id = ?", p11)).isZero();
        assertThat(data.count("select count(*) from receivable where kind = 'PERIOD' and contract_id = ?", first))
                .isZero();
        assertThat(data.count("select count(*) from receivable where kind = 'PERIOD'")).isEqualTo(1);
        assertThat(jdbc.queryForList("select contract_id::text || '|' || fees_charged_through "
                + "from contract_billing_state", String.class)).containsExactly(first + "|2026-10");
        assertThat(data.count("select count(*) from outbox_event")).isZero();
    }

    // ---- Đợt sửa sau rà soát toàn nhánh: khoảng ngày và lượng dùng của dòng điện nước, Q-25 khi tính lại ----

    /** Dòng điện nước của kỳ: "loại|số lượng|từ ngày|đến ngày|chỉ số đầu|chỉ số cuối", theo thứ tự. */
    private List<String> utilityLines(UUID periodId) {
        return jdbc.queryForList("""
                select l.type || '|' || l.quantity || '|' || l.period_from || '|' || l.period_to || '|'
                       || l.reading_from || '|' || l.reading_to
                from receivable_line l join receivable r on r.id = l.receivable_id
                where r.period_id = ? and l.type in ('ELECTRICITY', 'WATER') order by l.position""",
                String.class, periodId);
    }

    /** Phòng P.104 có đồng hồ điện, hợp đồng bắt đầu 25/11/2026 (đúng ngày đọc kỳ 11) đã kích hoạt; trả {hợp đồng, đồng hồ}. */
    private UUID[] contractStartingOnReadingDay() throws Exception {
        electricityFee();
        UUID unit = data.unit(propertyId, "P.104");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.draft(unit, tenantId, "2026-11-25", "2027-11-24", 6_000_000);
        data.activate(contract);
        return new UUID[] {contract, meter};
    }

    @Test void moveInReadOnTheReadingDayGivesAOneDayUtilityLine() throws Exception {
        // Lần đọc nhận phòng và lần đọc kỳ cùng ngày 25/11: dòng điện từ 25/11 đến 25/11 (không phải 26/11–25/11).
        UUID[] c = contractStartingOnReadingDay();
        data.moveIn(c[0], c[1], 1000, "2026-11-25");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.enter(p11, c[1], 1010, "2026-11-25");

        data.close(p11, 0).andExpect(status().isOk()).andExpect(jsonPath("$.period.receivableCount").value(1));
        assertThat(utilityLines(p11)).containsExactly("ELECTRICITY|10|2026-11-25|2026-11-25|1000|1010");
    }

    @Test void baselineDatedAfterTheReadingIsClampedToTheReadingDate() throws Exception {
        // Lần đọc nhận phòng ghi ngày 27/11 (trong cửa sổ), lần đọc kỳ ghi 25/11: khoảng ngày kẹp về 25/11–25/11.
        UUID[] c = contractStartingOnReadingDay();
        data.moveIn(c[0], c[1], 1000, "2026-11-27");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.enter(p11, c[1], 1010, "2026-11-25");

        data.close(p11, 0).andExpect(status().isOk());
        assertThat(utilityLines(p11)).containsExactly("ELECTRICITY|10|2026-11-25|2026-11-25|1000|1010");
    }

    @Test void closeBillsUsageImpliedByReadingsNotTheStoredUsage() throws Exception {
        electricityFee();
        waterFee();
        UUID[] c = contractInPeriod11("", true, "2026-10");
        // Lượng dùng đã lưu bị lệch (đua giữa hai lần nhập): điện lưu 70 thay vì 1.050 − 1.000 = 50. Nước ghi thay đồng
        // hồ: cũ 100 → 103, mới 0 → 4, lượng dùng phải là 3 + 4 = 7, đã lưu 99.
        jdbc.update("update meter_reading set usage = 70 where period_id = ? "
                + "and meter_id in (select id from meter where type = 'ELECTRICITY')", c[1]);
        jdbc.update("update meter_reading set replaced = true, old_final_value = 103, new_start_value = 0, value = 4, "
                + "usage = 99 where period_id = ? and meter_id in (select id from meter where type = 'WATER')", c[1]);

        data.close(c[1], 0).andExpect(status().isOk());
        assertThat(lines(c[1])).containsExactly(
                "RENT|1|6000000|6000000",
                "ELECTRICITY|50|2000|100000",
                "WATER|7|17000|119000");
        assertThat(utilityLines(c[1])).containsExactly(
                "ELECTRICITY|50|2026-10-26|2026-11-25|1000|1050",
                "WATER|7|2026-10-26|2026-11-25|100|4");
    }

    @Test void readingBelowItsBaselineBlocksCloseAndRecalculation() throws Exception {
        electricityFee();
        waterFee();
        UUID[] c = contractInPeriod11("", true, "2026-10");
        String electricityOfP11 = "update meter_reading set value = ? where period_id = ? "
                + "and meter_id in (select id from meter where type = 'ELECTRICITY')";
        // Chỉ số điện kỳ 11 thành 990, nhỏ hơn mốc 1.000 (lượng dùng đã lưu vẫn 50).
        jdbc.update(electricityOfP11, 990, c[1]);

        data.close(c[1], 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_READY"))
           .andExpect(jsonPath("$.errors.length()").value(1))
           .andExpect(jsonPath("$.errors[0].field").value("P.101"))
           .andExpect(jsonPath("$.errors[0].message").value(containsString("nhỏ hơn mốc trước")));
        assertThat(jdbc.queryForObject("select status from billing_period where id = ?", String.class, c[1]))
                .isEqualTo("OPEN");
        assertThat(data.count("select count(*) from receivable where period_id = ?", c[1])).isZero();

        // Chốt được với chỉ số đúng; rồi chỉ số lại hỏng: tính lại từ chối, nêu mã phòng, không đổi gì.
        jdbc.update(electricityOfP11, 1050, c[1]);
        data.close(c[1], 0).andExpect(status().isOk());
        UUID r11 = data.periodReceivableOf(c[0], c[1]);
        jdbc.update(electricityOfP11, 990, c[1]);
        mvc.perform(post("/v1/receivables/" + r11 + "/recalculate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("READING_DECREASED"))
           .andExpect(jsonPath("$.detail").value(containsString("P.101")));
        assertThat(data.count("select calc_no from receivable where id = ?", r11)).isEqualTo(1);
    }

    private List<String> linesOf(UUID receivable) {
        return jdbc.queryForList("""
                select type || '|' || quantity || '|' || unit_price_vnd || '|' || amount_vnd || '|'
                       || coalesce(period_from::text, '') || '|' || coalesce(period_to::text, '')
                from receivable_line where receivable_id = ? order by position""", String.class, receivable);
    }

    @Test void recalculationAfterShorteningBeforeTheReadingDateKeepsUtilitiesAndFees() throws Exception {
        // Trả sau, hạn ngày 28, phát hành ngày 27: tháng 11 thuộc kỳ 12 (hạn 28/12, phát hành 27/12), tháng 12 thuộc kỳ
        // 01. Kỳ 12 chốt sớm (hôm nay 04/12) có tiền thuê tháng 11, điện kỳ 12, phí tháng 12; T = 30/11 nên rút ngắn về
        // 20/12 (trước ngày đọc 25/12) được. Tính lại bản tính kỳ 12 không được bỏ điện và phí (Q-25 chỉ áp lúc chốt).
        electricityFee();
        monthlyFee("Phí dịch vụ", "FIXED", 1, 300_000);
        UUID unit = data.unit(propertyId, "P.101");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.draftWith(unit, tenantId, "2026-11-01", "2027-04-30", 6_000_000,
                "{\"kind\":\"FIXED_DAY\",\"dueDay\":28,\"timing\":\"POSTPAID\",\"issueDay\":27}");
        data.activate(contract);
        data.moveIn(contract, meter, 1000, "2026-11-01");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.enter(p11, meter, 1050, "2026-11-25");
        data.close(p11, 0).andExpect(status().isOk());
        UUID p12 = data.openPeriod(propertyId, "2026-12");
        data.periodReading(p12, meter, contract, 1080, 30L, "2026-12-04");
        data.close(p12, 0).andExpect(status().isOk());
        UUID r12 = data.periodReceivableOf(contract, p12);
        assertThat(linesOf(r12)).containsExactly(
                "RENT|1|6000000|6000000|2026-11-01|2026-11-30",
                "ELECTRICITY|30|2000|60000|2026-11-26|2026-12-04",
                "FIXED_FEE|1|300000|300000|2026-12-01|2026-12-31");

        long version = data.count("select version from contract where id = ?", contract);
        mvc.perform(post("/v1/contracts/" + contract + "/shorten").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"newEndDate\":\"2026-12-20\",\"version\":" + version + "}"))
           .andExpect(status().isOk());

        // Phí tháng 12 chia theo ngày đến ngày kết thúc mới: 300.000 × 20 ÷ 31 = 193.548; điện giữ nguyên.
        assertThat(linesOf(r12)).containsExactly(
                "RENT|1|6000000|6000000|2026-11-01|2026-11-30",
                "ELECTRICITY|30|2000|60000|2026-11-26|2026-12-04",
                "FIXED_FEE|1|300000|193548|2026-12-01|2026-12-20");
        assertThat(data.count("select calc_no from receivable where id = ?", r12)).isEqualTo(2);
        assertThat(data.count("select total_vnd from receivable where id = ?", r12)).isEqualTo(6_253_548);
    }
}
