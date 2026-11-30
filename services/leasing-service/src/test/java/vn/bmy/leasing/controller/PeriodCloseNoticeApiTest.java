package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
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

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.leasing.service.PeriodCloseSampleDataTest;

/**
 * Chốt kỳ với hợp đồng đã báo trả phòng (kế hoạch 2d, việc 2; Q-22, Q-23, Q-25, Q-27). Hôm nay 25/11/2026
 * ({@link PeriodCloseSampleDataTest.FixedClock}); kỳ 11 đọc 25/11, lịch mặc định phát hành 26/11. Hợp đồng sang "đã báo
 * trả" qua API thật ({@code POST /v1/contracts/{id}/notice}). P.201 theo {@code du-lieu-mau.md} mục 4, 5, 7:
 * 01/03/2026–30/11/2026, 6.000.000; chỉ số 25/10 điện 5.210, nước 402; 25/11 điện 5.440, nước 414.
 */
@AutoConfigureMockMvc
@Import(PeriodCloseSampleDataTest.FixedClock.class)
class PeriodCloseNoticeApiTest extends IntegrationTestBase {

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

    /** P.201 trong cơ sở {@code propertyId} (đã có kỳ 10 đã chốt và bảng giá mẫu). */
    record P201(UUID contract, UUID electricity, UUID water) {
    }

    /**
     * P.201 kích hoạt hôm nay, lịch sử bằng SQL: chỉ số 25/10 của kỳ 10, bản tính kỳ 10 thu tiền thuê
     * [{@code rentFrom}, {@code rentTo}] (đặt T), phí đã tính hết tháng 10.
     */
    private P201 p201(UUID propertyId, String end, String scheduleJson, String rentFrom, String rentTo)
            throws Exception {
        UUID unit = data.unit(propertyId, "P.201");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID water = data.meter(unit, "WATER");
        UUID tenant = data.tenant("Bùi Gia Huy", "0903000201");
        UUID contract = data.draftWith(unit, tenant, "2026-03-01", end, 6_000_000, scheduleJson);
        data.activate(contract);
        UUID p10 = jdbc.queryForObject("select id from billing_period where property_id = ? and period_month = ?",
                UUID.class, propertyId, "2026-10");
        data.periodReading(p10, electricity, contract, 5_210, null, "2026-10-25");
        data.periodReading(p10, water, contract, 402, null, "2026-10-25");
        data.periodReceivable(contract, p10, rentFrom, rentTo, 6_000_000, "2026-10-26", "2026-11-05");
        data.feesChargedThrough(contract, "2026-10");
        // Hóa đơn đầu và hóa đơn kỳ 10 đã phát hành (26/10): báo trả không tự tính lại chúng (Q-30), nên tiền thuê còn
        // thiếu đến ngày ra thuộc về lần chốt kỳ 11 chứ không bị nối vào bản tính kỳ 10 (phán quyết R6).
        jdbc.update("update receivable set invoice_status = 'ISSUED', issued_calc_no = calc_no, invoice_version = 1 "
                + "where contract_id = ?", contract);
        return new P201(contract, electricity, water);
    }

    /** Cơ sở mới có bảng giá mẫu và kỳ 10 đã chốt. */
    private UUID apartment() throws Exception {
        UUID propertyId = data.property("Apartment", true);
        data.sampleTariff(propertyId);
        data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        return propertyId;
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    /** Báo trả qua API; trả thân phản hồi (hợp đồng và {@code affectedReceivables}). */
    private String notice(UUID contract, String moveOut) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"" + moveOut + "\",\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NOTICE_GIVEN"))
           .andReturn().getResponse().getContentAsString();
    }

    private void cancelNotice(UUID contract) throws Exception {
        mvc.perform(post("/v1/contracts/" + contract + "/notice/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    /** Số {@code ReceivableCalculated} của bản tính {@code receivableId} trong bảng chờ gửi. */
    private long calculatedEvents(UUID receivableId) {
        return data.count("select count(*) from outbox_event where routing_key = 'leasing.receivable.calculated.v1'"
                + " and payload -> 'payload' ->> 'receivableId' = ?", receivableId.toString());
    }

    /** P.201 đến 28/02/2027, kỳ 11 đã chốt (tháng 12, điện nước kỳ 11, phí tháng 11 trọn), bản tính chưa phát hành. */
    private UUID closedPeriod11(P201 p201, UUID propertyId) throws Exception {
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        enterPeriod11(p11, p201);
        data.close(p11, 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables[0].totalVnd")
                .value(6_000_000 + 540_000 + 204_000 + 300_000));
        return p11;
    }

    private void enterPeriod11(UUID period, P201 p201) throws Exception {
        data.enter(period, p201.electricity(), 5_440, "2026-11-25");
        data.enter(period, p201.water(), 414, "2026-11-25");
    }

    private List<Map<String, Object>> lines(UUID contract, UUID period) {
        return jdbc.queryForList("""
                select l.type, l.description, l.amount_vnd, l.period_from, l.period_to from receivable_line l
                join receivable r on r.id = l.receivable_id
                where r.contract_id = ? and r.period_id = ? order by l.position""", contract, period);
    }

    private static List<Long> amounts(List<Map<String, Object>> lines) {
        return lines.stream().map(l -> ((Number) l.get("amount_vnd")).longValue()).toList();
    }

    private LocalDate rentThrough(UUID contract) {
        return jdbc.queryForObject("select max(period_to) from receivable_line where contract_id = ? and type = 'RENT'",
                LocalDate.class, contract);
    }

    private String feesThrough(UUID contract) {
        return jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, contract);
    }

    @Test void noticeGivenWithRentPaidThroughMoveOutIsSkipped() throws Exception {
        // Q-22 ví dụ: kỳ 11 Apartment có 11 phòng phải đọc (10 phòng của mục 5 và P.201), 10 bản tính; P.201 ra 30/11,
        // T = 30/11 nên không có bản tính kỳ 11 (Q-23), mọi khoản còn lại dồn vào quyết toán.
        SamplePeriod11 sample = SamplePeriod11.prepare(data, mvc, jdbc);
        P201 p201 = p201(sample.propertyId, "2026-11-30", null, "2026-11-01", "2026-11-30");
        notice(p201.contract(), "2026-11-30");

        // P.201 vẫn phải có chỉ số 25/11.
        mvc.perform(get("/v1/periods/" + sample.periodId).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.units.length()").value(11))
           .andExpect(jsonPath("$.units[?(@.unitCode == 'P.201')].contractId").value(p201.contract().toString()))
           .andExpect(jsonPath("$.missingReadings").value(2));
        data.close(sample.periodId, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_READY"))
           .andExpect(jsonPath("$.errors[0].field").value("P.201"));

        enterPeriod11(sample.periodId, p201);
        String json = data.close(sample.periodId, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.period.receivableCount").value(10))
           .andExpect(jsonPath("$.receivables.length()").value(10))
           .andExpect(jsonPath("$.skipped.length()").value(1))
           .andExpect(jsonPath("$.skipped[0].contractId").value(p201.contract().toString()))
           .andExpect(jsonPath("$.skipped[0].unitCode").value("P.201"))
           .andExpect(jsonPath("$.skipped[0].reason").value("MOVE_OUT_SETTLEMENT"))
           .andReturn().getResponse().getContentAsString();

        List<Integer> totals = JsonPath.read(json, "$.receivables[*].totalVnd");
        assertThat(totals.stream().mapToLong(Integer::longValue).sum()).isEqualTo(67_004_500L);
        assertThat(data.count("select count(*) from receivable where contract_id = ? and period_id = ?",
                p201.contract(), sample.periodId)).isZero();
        // Con trỏ không đổi; chỉ số kỳ 11 vẫn thuộc P.201 (cho quyết toán).
        assertThat(rentThrough(p201.contract())).isEqualTo("2026-11-30");
        assertThat(feesThrough(p201.contract())).isEqualTo("2026-10");
        assertThat(data.count("select count(*) from meter_reading where contract_id = ? and period_id = ?",
                p201.contract(), sample.periodId)).isEqualTo(2);
    }

    @Test void noticeGivenMovingOutAfterIssueDateIsBilled() throws Exception {
        // Q-23 ví dụ: P.201 ra 10/12 (sau ngày kết thúc 30/11, Q-26): kỳ 11 thu 01/12–10/12 = 1.935.484, điện nước kỳ
        // 11, phí tháng 11.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2026-11-30", null, "2026-11-01", "2026-11-30");
        notice(p201.contract(), "2026-12-10");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        enterPeriod11(p11, p201);

        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.receivables.length()").value(1))
           .andExpect(jsonPath("$.receivables[0].totalVnd").value(2_979_484))
           .andExpect(jsonPath("$.receivables[0].issueDate").value("2026-11-26"))
           .andExpect(jsonPath("$.skipped.length()").value(0));

        List<Map<String, Object>> lines = lines(p201.contract(), p11);
        assertThat(lines).extracting(l -> l.get("description")).containsExactly(
                "Tiền thuê 01/12/2026–10/12/2026 (10/31 ngày)", "Điện kỳ 11/2026 bậc 1 (0–100)",
                "Điện kỳ 11/2026 bậc 2 (101–200)", "Điện kỳ 11/2026 bậc 3 (trên 200)", "Nước kỳ 11/2026",
                "Phí dịch vụ tháng 11/2026");
        assertThat(amounts(lines)).containsExactly(1_935_484L, 200_000L, 250_000L, 90_000L, 204_000L, 300_000L);
        assertThat(rentThrough(p201.contract())).isEqualTo("2026-12-10");
        assertThat(feesThrough(p201.contract())).isEqualTo("2026-11");
    }

    @Test void postpaidNoticeGivenIsBilledForTheMonthEnded() throws Exception {
        // Q-23 ví dụ: trả sau, ra 30/11: X sau ngày phát hành 26/11 và T = 31/10 < X, nên kỳ 11 thu tiền thuê tháng
        // 11 (cùng điện nước kỳ 11, phí tháng 11); quyết toán còn điện nước 26/11–30/11.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28",
                "{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"POSTPAID\",\"issueDay\":26}", "2026-10-01",
                "2026-10-31");
        notice(p201.contract(), "2026-11-30");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        enterPeriod11(p11, p201);

        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.receivables.length()").value(1))
           .andExpect(jsonPath("$.receivables[0].totalVnd").value(7_044_000))
           .andExpect(jsonPath("$.receivables[0].dueDate").value("2026-12-05"));

        List<Map<String, Object>> lines = lines(p201.contract(), p11);
        assertThat(lines.get(0).get("description")).isEqualTo("Tiền thuê 01/11/2026–30/11/2026");
        assertThat(amounts(lines)).containsExactly(6_000_000L, 200_000L, 250_000L, 90_000L, 204_000L, 300_000L);
        assertThat(rentThrough(p201.contract())).isEqualTo("2026-11-30");
    }

    @Test void contractMovedOutBeforeReadingDateNeedsNoReading() throws Exception {
        // Q-22: hợp đồng đã ra trước ngày đọc không đòi chỉ số kỳ; Q-23: X trước ngày phát hành → bỏ qua.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28", null, "2026-11-01", "2026-11-30");
        notice(p201.contract(), "2026-11-20");
        UUID p11 = data.openPeriod(propertyId, "2026-11");

        mvc.perform(get("/v1/periods/" + p11).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.units.length()").value(0))
           .andExpect(jsonPath("$.missingReadings").value(0));
        mvc.perform(put("/v1/periods/" + p11 + "/readings/" + p201.water()).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"value\":414,\"readingDate\":\"2026-11-25\"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_NOT_REQUIRED"));
        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.receivables.length()").value(0))
           .andExpect(jsonPath("$.skipped[0].reason").value("MOVE_OUT_SETTLEMENT"));
        assertThat(feesThrough(p201.contract())).isEqualTo("2026-10");
    }

    @Test void noticeGivenPastEndDateIsNotExpiredUnhandled() throws Exception {
        // Kết thúc 20/11 (trước ngày đọc), đã báo trả ra 10/12: không phải "đã hết hạn, chưa xử lý" (Q-25 chỉ với hợp
        // đồng có hiệu lực); kỳ 11 thu đến ngày ra.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2026-12-31", null, "2026-11-01", "2026-11-20");
        // Kích hoạt hợp đồng đã qua ngày kết thúc bị chặn: lùi ngày kết thúc và dòng lịch bằng SQL.
        jdbc.update("update contract set end_date = date '2026-11-20' where id = ?", p201.contract());
        jdbc.update("update occupancy set during = daterange(lower(during), date '2026-11-20', '[]') "
                + "where source_id = ?", p201.contract());
        notice(p201.contract(), "2026-12-10");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        enterPeriod11(p11, p201);

        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.skipped.length()").value(0))
           .andExpect(jsonPath("$.receivables.length()").value(1));
        List<Map<String, Object>> lines = lines(p201.contract(), p11);
        // 21/11–30/11 (10/30 ngày) = 2.000.000; 01/12–10/12 = 1.935.484.
        assertThat(lines).extracting(l -> l.get("description")).startsWith(
                "Tiền thuê 21/11/2026–30/11/2026 (10/30 ngày)", "Tiền thuê 01/12/2026–10/12/2026 (10/31 ngày)");
        assertThat(amounts(lines)).containsExactly(2_000_000L, 1_935_484L, 200_000L, 250_000L, 90_000L, 204_000L,
                300_000L);
    }

    @Test void cancelNoticeThenNextPeriodCatchesUp() throws Exception {
        // Q-27: báo trả ra 30/11, kỳ 11 bỏ qua (T = 30/11); hủy báo trả; kỳ 12 thu bù nhờ con trỏ: tiền thuê tháng 12
        // và tháng 1 hai dòng, điện nước kỳ 11 và 12 hai nhóm (Q-16), phí tháng 11 và 12.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28", null, "2026-11-01", "2026-11-30");
        notice(p201.contract(), "2026-11-30");
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        enterPeriod11(p11, p201);
        data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.skipped[0].reason").value("MOVE_OUT_SETTLEMENT"));

        mvc.perform(post("/v1/contracts/" + p201.contract() + "/notice/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + contractVersion(p201.contract()) + "}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));

        // Kỳ 12 đọc 25/12, sau hôm nay: chỉ số chèn thẳng (35 kWh, 2 m³).
        UUID p12 = data.openPeriod(propertyId, "2026-12");
        data.periodReading(p12, p201.electricity(), p201.contract(), 5_475, 35L, "2026-12-25");
        data.periodReading(p12, p201.water(), p201.contract(), 416, 2L, "2026-12-25");
        data.close(p12, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.receivables.length()").value(1))
           .andExpect(jsonPath("$.receivables[0].totalVnd").value(13_448_000))
           .andExpect(jsonPath("$.receivables[0].issueDate").value("2026-12-26"))
           .andExpect(jsonPath("$.receivables[0].dueDate").value("2027-01-05"));

        List<Map<String, Object>> lines = lines(p201.contract(), p12);
        assertThat(lines).extracting(l -> l.get("description")).containsExactly(
                "Tiền thuê 01/12/2026–31/12/2026", "Tiền thuê 01/01/2027–31/01/2027",
                "Điện kỳ 11/2026 bậc 1 (0–100)", "Điện kỳ 11/2026 bậc 2 (101–200)", "Điện kỳ 11/2026 bậc 3 (trên 200)",
                "Nước kỳ 11/2026", "Điện kỳ 12/2026 bậc 1 (0–100)", "Nước kỳ 12/2026",
                "Phí dịch vụ tháng 11/2026", "Phí dịch vụ tháng 12/2026");
        assertThat(amounts(lines)).containsExactly(6_000_000L, 6_000_000L, 200_000L, 250_000L, 90_000L, 204_000L,
                70_000L, 34_000L, 300_000L, 300_000L);
        assertThat(rentThrough(p201.contract())).isEqualTo("2027-01-31");
        assertThat(feesThrough(p201.contract())).isEqualTo("2026-12");
    }

    @Test void noticeAfterCloseRecalculatesUnissuedWithMoveOutAsEnd() throws Exception {
        // Ngày kết thúc hiệu dụng cũng áp khi tính lại (Q-30; phán quyết R3 của việc 2, vòng sửa 2): kỳ 11 đã chốt
        // (tháng 12, phí tháng 11 trọn), chưa phát hành; báo trả ra 20/11: bản tính tự tính lại, dòng tiền thuê tháng
        // 12 đã lưu GIỮ NGUYÊN (tiền thuê đã tính không bao giờ bị thu hẹp; quyết toán hiện gợi ý hoàn, Q-24), điện nước
        // giữ, phí tháng 11 chia đến ngày ra 300.000 × 20 ÷ 30 = 200.000; calcNo 2, một sự kiện. Hủy báo trả: phí trọn
        // trở lại, calcNo 3, thêm một sự kiện. T luôn là 31/12.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28", null, "2026-11-01", "2026-11-30");
        UUID p11 = closedPeriod11(p201, propertyId);
        UUID receivable = data.periodReceivableOf(p201.contract(), p11);
        jdbc.update("delete from outbox_event");

        notice(p201.contract(), "2026-11-20");
        assertThat(data.count("select calc_no from receivable where id = ?", receivable)).isEqualTo(2);
        assertThat(calculatedEvents(receivable)).isEqualTo(1);
        List<Map<String, Object>> lines = lines(p201.contract(), p11);
        assertThat(lines.get(0).get("description")).isEqualTo("Tiền thuê 01/12/2026–31/12/2026");
        assertThat(lines.get(lines.size() - 1).get("description")).isEqualTo("Phí dịch vụ tháng 11/2026 (20/30 ngày)");
        assertThat(amounts(lines)).containsExactly(6_000_000L, 200_000L, 250_000L, 90_000L, 204_000L, 200_000L);
        assertThat(rentThrough(p201.contract())).isEqualTo("2026-12-31");

        // Hủy báo trả (Q-27): phí tháng 11 trọn trở lại.
        cancelNotice(p201.contract());
        lines = lines(p201.contract(), p11);
        assertThat(lines.get(0).get("description")).isEqualTo("Tiền thuê 01/12/2026–31/12/2026");
        assertThat(amounts(lines)).containsExactly(6_000_000L, 200_000L, 250_000L, 90_000L, 204_000L, 300_000L);
        assertThat(data.count("select calc_no from receivable where id = ?", receivable)).isEqualTo(3);
        assertThat(calculatedEvents(receivable)).isEqualTo(2);
        assertThat(rentThrough(p201.contract())).isEqualTo("2026-12-31");
    }

    @Test void noticeAfterCloseOnlyFlagsIssuedPeriodReceivable() throws Exception {
        // Cùng ca nhưng bản tính kỳ 11 đã phát hành: không bị đụng, chỉ đánh dấu cần tính lại và nêu trong
        // affectedReceivables (Q-30).
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28", null, "2026-11-01", "2026-11-30");
        UUID p11 = closedPeriod11(p201, propertyId);
        UUID receivable = data.periodReceivableOf(p201.contract(), p11);
        data.markIssued(receivable);
        jdbc.update("delete from outbox_event");

        String json = notice(p201.contract(), "2026-11-20");
        List<String> affected = JsonPath.read(json, "$.affectedReceivables[*].receivableId");
        assertThat(affected).contains(receivable.toString());
        assertThat(data.count("select calc_no from receivable where id = ?", receivable)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select needs_recalc from receivable where id = ?", Boolean.class, receivable))
                .isTrue();
        assertThat(calculatedEvents(receivable)).isZero();
        assertThat(amounts(lines(p201.contract(), p11)))
                .containsExactly(6_000_000L, 200_000L, 250_000L, 90_000L, 204_000L, 300_000L);
    }

    /**
     * Phán quyết R11: hóa đơn kỳ 11 đã phát hành với phí tháng 11 trọn (300.000); báo trả ra 28/11 thì phí đúng là
     * 280.000 và bản tính kỳ 11 bị đánh dấu cần tính lại. Xem trước quyết toán nêu điều đó ở {@code warnings} (không
     * chặn): quyết toán không tự sửa bản tính kỳ đã phát hành.
     */
    @Test void settlementPreviewWarnsAboutPeriodReceivableNeedingRecalc() throws Exception {
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28", null, "2026-11-01", "2026-11-30");
        UUID p11 = closedPeriod11(p201, propertyId);
        data.markIssued(data.periodReceivableOf(p201.contract(), p11));

        notice(p201.contract(), "2026-11-28");
        mvc.perform(get("/v1/contracts/" + p201.contract() + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.warnings.length()").value(1))
           .andExpect(jsonPath("$.warnings[0].code").value("PERIOD_RECEIVABLE_NEEDS_RECALC"))
           .andExpect(jsonPath("$.warnings[0].message").value(org.hamcrest.Matchers.containsString("11/2026")))
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.not(
                   org.hamcrest.Matchers.hasItem("PERIOD_RECEIVABLE_NEEDS_RECALC"))));
    }

    @Test void storedRentSpanningMoveOutIsNotTruncated() throws Exception {
        // Phán quyết R3: báo trả ra 10/12 sau khi kỳ 11 đã chốt: dòng 01/12–31/12 đã lưu giữ nguyên trọn giá (quyết
        // toán hiện gợi ý hoàn 21 ngày, Q-24). Phí tháng 11 vẫn trọn (ngày ra sau tháng 11): bản tính không đổi.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28", null, "2026-11-01", "2026-11-30");
        UUID p11 = closedPeriod11(p201, propertyId);
        UUID receivable = data.periodReceivableOf(p201.contract(), p11);

        notice(p201.contract(), "2026-12-10");
        List<Map<String, Object>> lines = lines(p201.contract(), p11);
        assertThat(lines.get(0).get("description")).isEqualTo("Tiền thuê 01/12/2026–31/12/2026");
        assertThat(lines.get(0).get("period_to").toString()).isEqualTo("2026-12-31");
        assertThat(amounts(lines)).containsExactly(6_000_000L, 200_000L, 250_000L, 90_000L, 204_000L, 300_000L);
        assertThat(data.count("select calc_no from receivable where id = ?", receivable)).isEqualTo(1);
        assertThat(rentThrough(p201.contract())).isEqualTo("2026-12-31");
    }

    /** Dòng tiền thuê của hợp đồng từ {@code from}, theo ngày: mỗi dòng {@code [period_from, period_to]}. */
    private List<Map<String, Object>> rentRanges(UUID contract, String from) {
        return jdbc.queryForList("""
                select period_from, period_to from receivable_line
                where contract_id = ? and type = 'RENT' and period_from >= cast(? as date)
                order by period_from""", contract, from);
    }

    /** Các dòng tiền thuê từ 01/11 nối liền, không chồng, không hở, đến {@code through}. */
    private void assertRentContiguousFromNovemberTo(UUID contract, String through) {
        LocalDate expected = LocalDate.parse("2026-11-01");
        for (Map<String, Object> r : rentRanges(contract, "2026-11-01")) {
            assertThat(r.get("period_from").toString()).isEqualTo(expected.toString());
            expected = LocalDate.parse(r.get("period_to").toString()).plusDays(1);
        }
        assertThat(expected.minusDays(1).toString()).isEqualTo(through);
        assertThat(rentThrough(contract)).isEqualTo(through);
    }

    @Test void cancelNoticeLeavesNoRentGapWhenLaterReceivableIsIssued() throws Exception {
        // Hồi quy (rà soát vòng sửa 1): bản tính kỳ 11 (tháng 12) chưa phát hành, bản tính kỳ 12 (tháng 1) đã phát hành;
        // báo trả ra 20/12 rồi hủy: mọi ngày từ 01/11 (lịch sử của fixture) đến 31/01 vẫn nằm trong đúng một dòng tiền
        // thuê, T = 31/01 ở mỗi bước. Với phép cắt của R2, 21/12–31/12 mất hẳn.
        UUID propertyId = apartment();
        P201 p201 = p201(propertyId, "2027-02-28", null, "2026-11-01", "2026-11-30");
        closedPeriod11(p201, propertyId);
        UUID p12 = data.openPeriod(propertyId, "2026-12");
        data.periodReading(p12, p201.electricity(), p201.contract(), 5_475, 35L, "2026-12-25");
        data.periodReading(p12, p201.water(), p201.contract(), 416, 2L, "2026-12-25");
        data.close(p12, 0).andExpect(status().isOk()).andExpect(jsonPath("$.receivables.length()").value(1));
        data.markIssued(data.periodReceivableOf(p201.contract(), p12));
        assertRentContiguousFromNovemberTo(p201.contract(), "2027-01-31");

        notice(p201.contract(), "2026-12-20");
        assertRentContiguousFromNovemberTo(p201.contract(), "2027-01-31");

        cancelNotice(p201.contract());
        assertRentContiguousFromNovemberTo(p201.contract(), "2027-01-31");
    }

    @Test void firstInvoiceIsNotClampedByMoveOut() throws Exception {
        // Q-28: hủy hợp đồng khi khách chưa vào đi qua báo trả với ngày ra = ngày bắt đầu; hóa đơn đầu không bị cắt
        // (quyết toán và Tài chính xử lý).
        UUID propertyId = apartment();
        UUID unit = data.unit(propertyId, "P.401");
        UUID tenant = data.tenant("Mai Khánh Linh", "0903000401");
        UUID contract = data.draft(unit, tenant, "2026-12-10", "2027-12-09", 7_000_000);
        data.activate(contract);
        UUID first = data.firstReceivableOf(contract);
        long total = data.count("select total_vnd from receivable where id = ?", first);
        assertThat(total).isEqualTo(7_000_000L + 4_967_742L);

        notice(contract, "2026-12-10");
        assertThat(data.count("select calc_no from receivable where id = ?", first)).isEqualTo(1);
        assertThat(data.count("select total_vnd from receivable where id = ?", first)).isEqualTo(total);
        assertThat(rentThrough(contract)).isEqualTo("2026-12-31");
    }
}
