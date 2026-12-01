package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bmy.leasing.controller.PeriodTestData.openingReading;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.finance.DepositSettled;
import vn.bmy.leasing.EventSender;
import vn.bmy.leasing.config.MutableTestClock;

/**
 * Hợp đồng nhập trong chu kỳ hằng tháng và khi trả phòng (kế hoạch 2e, việc 3; Q-31, Q-33; nghiep-vu/02 mục "Kiểm thử
 * cần có"). T của hợp đồng nhập là mốc "tiền thuê đã trả đến" cho tới khi có dòng tiền thuê xa hơn; phí kỳ đầu từ
 * tháng sau con trỏ phí đã gieo; điện nước kỳ đầu từ chỉ số mở đầu. Hôm nay dời được ({@link MutableTestClock}): nhập
 * ngày 20/09/2026 (dữ liệu mẫu mục 4), nhập chỉ số và chốt kỳ 9 ngày 26/09. Bảng giá mẫu (du-lieu-mau mục 3).
 */
@AutoConfigureMockMvc
@Import(MutableTestClock.Config.class)
class ImportedContractBillingApiTest extends IntegrationTestBase {

    private static final String FINANCE_QUEUE = "leasing.finance-invoice";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired MutableTestClock clock;
    @Autowired EventSender sender;
    @Autowired AmqpAdmin amqpAdmin;

    PeriodTestData data;
    UUID property;
    UUID unit;
    UUID electricity;
    UUID water;
    UUID tenant;

    @BeforeEach void setUp() throws Exception {
        clock.set("2026-09-20");
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        property = data.property("Apartment", true);
        data.sampleTariff(property);
        unit = data.unit(property, "P.202");
        electricity = data.meter(unit, "ELECTRICITY");
        water = data.meter(unit, "WATER");
        tenant = data.tenant("Phạm Quốc Bảo", "0903000202");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
        clock.set("2026-09-20");
    }

    // ---- Dựng dữ liệu ----

    private String p202Readings() {
        return "[" + openingReading(electricity, 3906, "2026-08-25") + "," + openingReading(water, 287, "2026-08-25")
                + "]";
    }

    /** P.202 (du-lieu-mau mục 4): 01/06/2026–31/05/2027, 6.000.000, chỉ số 25/08, lịch {@code schedule}. */
    private UUID importP202(String paidThrough, String schedule) throws Exception {
        return data.importContract(unit, tenant, "2026-06-01", "2027-05-31", 6_000_000, paidThrough, schedule,
                p202Readings(), null);
    }

    /** Mở kỳ {@code month}, sang ngày sau ngày đọc, nhập điện nước, chốt; trả mã kỳ. */
    private UUID closePeriod(String month, String readingDate, long kwh, long m3) throws Exception {
        UUID period = data.openPeriod(property, month);
        clock.set(LocalDate.parse(readingDate).plusDays(1));
        data.enter(period, electricity, kwh, readingDate);
        data.enter(period, water, m3, readingDate);
        data.close(period, 0).andExpect(status().isOk());
        return period;
    }

    private List<Map<String, Object>> rentLines(UUID contract) {
        return jdbc.queryForList("""
                select period_from::text as "from", period_to::text as "to", amount_vnd as amount
                  from receivable_line where contract_id = ? and type = 'RENT' order by period_from""", contract);
    }

    private List<Map<String, Object>> linesOf(UUID receivable) {
        return jdbc.queryForList("""
                select type, amount_vnd as amount, quantity, reading_from, reading_to, description
                  from receivable_line where receivable_id = ? order by position""", receivable);
    }

    private long total(UUID receivable) {
        return jdbc.queryForObject("select total_vnd from receivable where id = ?", Long.class, receivable);
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private String contractStatus(UUID id) {
        return jdbc.queryForObject("select status from contract where id = ?", String.class, id);
    }

    private void notice(UUID contract, String moveOut) throws Exception {
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"" + moveOut + "\",\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk());
    }

    // ---- Kỳ đầu sau khi nhập ----

    @Test void p202FirstPeriodBillsOctoberRentSeptemberFeeAndUsageFromOpeningReadings() throws Exception {
        UUID contract = importP202("2026-09-30", null);
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, contract)).isEqualTo("2026-08");

        UUID p9 = closePeriod("2026-09", "2026-09-25", 4039, 297);

        UUID receivable = data.periodReceivableOf(contract, p9);
        List<Map<String, Object>> lines = linesOf(receivable);
        assertThat(lines).extracting(l -> l.get("type") + " " + l.get("amount")).containsExactly(
                "RENT 6000000", "ELECTRICITY 200000", "ELECTRICITY 82500", "WATER 170000", "FIXED_FEE 300000");
        assertThat(rentLines(contract)).containsExactly(Map.of("from", "2026-10-01", "to", "2026-10-31",
                "amount", 6_000_000L));
        // Điện 133 kWh = 100 × 2.000 + 33 × 2.500 = 282.500, từ chỉ số mở đầu 3.906; nước 10 m³ × 17.000.
        assertThat(lines.get(1)).containsEntry("reading_from", 3906L).containsEntry("reading_to", 4039L);
        assertThat(lines.get(3)).containsEntry("quantity", 10L).containsEntry("reading_from", 287L);
        assertThat((String) lines.get(4).get("description")).contains("tháng 09/2026");
        assertThat(total(receivable)).isEqualTo(6_752_500);
        assertThat(jdbc.queryForObject("select rent_through_before::text from receivable where id = ?", String.class,
                receivable)).isEqualTo("2026-09-30");
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, contract)).isEqualTo("2026-09");
        // Kỳ đếm cả hợp đồng nhập (kiểm lệch số bản tính và số hóa đơn nháp).
        assertThat(jdbc.queryForObject("""
                select payload -> 'payload' ->> 'receivableCount' from outbox_event
                 where routing_key = ? and payload -> 'payload' ->> 'status' = 'CLOSED'""", String.class,
                RoutingKeys.BILLING_PERIOD_UPSERTED)).isEqualTo("1");
    }

    @Test void postpaidImportPaidThroughLastMonthBillsCurrentMonth() throws Exception {
        UUID contract = importP202("2026-08-31",
                "{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"POSTPAID\",\"issueDay\":26}");

        closePeriod("2026-09", "2026-09-25", 4039, 297);

        assertThat(rentLines(contract)).containsExactly(Map.of("from", "2026-09-01", "to", "2026-09-30",
                "amount", 6_000_000L));
    }

    @Test void startDayScheduleImportBillsNextRentMonthOnce() throws Exception {
        // Đóng theo ngày bắt đầu 16, trả trước, đã trả đến hết 15/10: kỳ 9 thu 16/10–15/11, kỳ 10 thu 16/11–15/12.
        UUID contract = data.importContract(unit, tenant, "2026-06-16", "2027-06-15", 6_000_000, "2026-10-15",
                "{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"}", p202Readings(), null);

        closePeriod("2026-09", "2026-09-25", 4039, 297);
        assertThat(rentLines(contract)).containsExactly(Map.of("from", "2026-10-16", "to", "2026-11-15",
                "amount", 6_000_000L));

        closePeriod("2026-10", "2026-10-25", 4169, 307);
        assertThat(rentLines(contract)).containsExactly(
                Map.of("from", "2026-10-16", "to", "2026-11-15", "amount", 6_000_000L),
                Map.of("from", "2026-11-16", "to", "2026-12-15", "amount", 6_000_000L));
    }

    @ParameterizedTest
    @CsvSource({
            "FIXED_DAY, 5, PREPAID, 2026-06-01, 2026-09-30, 2026-10-31",
            "FIXED_DAY, 5, POSTPAID, 2026-06-01, 2026-08-31, 2026-09-30",
            "START_DAY, , PREPAID, 2026-06-16, 2026-10-15, 2026-11-15",
            "START_DAY, , POSTPAID, 2026-06-16, 2026-09-15, 2026-10-15"})
    void firstPeriodBillsRentFromDayAfterPaidThroughForAllFourSchedules(String kind, Integer dueDay, String timing,
            String start, String paidThrough, String lastTo) throws Exception {
        String schedule = "{\"kind\":\"" + kind + "\"" + (dueDay == null ? "" : ",\"dueDay\":" + dueDay)
                + ",\"timing\":\"" + timing + "\"" + (dueDay == null ? "" : ",\"issueDay\":26") + "}";
        UUID contract = data.importContract(unit, tenant, start, null, 6_000_000, paidThrough, schedule,
                p202Readings(), null);

        closePeriod("2026-09", "2026-09-25", 4039, 297);

        List<Map<String, Object>> rent = rentLines(contract);
        LocalDate t = LocalDate.parse(paidThrough);
        assertThat(rent).isNotEmpty();
        // Không ngày nào ≤ T có dòng tiền thuê; dòng đầu bắt đầu đúng T + 1; các dòng nối liền, không hở ngày nào.
        assertThat(LocalDate.parse((String) rent.get(0).get("from"))).isEqualTo(t.plusDays(1));
        for (int i = 1; i < rent.size(); i++) {
            assertThat(LocalDate.parse((String) rent.get(i).get("from")))
                    .isEqualTo(LocalDate.parse((String) rent.get(i - 1).get("to")).plusDays(1));
        }
        // Kỳ đầu thu đúng một tháng tiền thuê trọn, giá đủ: không thừa tháng nào (rà soát việc 3, m2).
        assertThat(rent).hasSize(1);
        assertThat(rent.get(rent.size() - 1).get("to")).isEqualTo(lastTo);
        assertThat(rent).allSatisfy(l -> assertThat(l.get("amount")).isEqualTo(6_000_000L));
    }

    @Test void partlyPaidMonthRecipeBillsOnlyFromNextRentMonth() throws Exception {
        // Phán quyết R8 (sửa ví dụ của Q-31): khách mới trả đến 15/09. Mốc là cuối tháng tiền thuê đang dở (30/09),
        // nợ mở đầu chỉ là phần chưa trả của tháng đó (16–30/09 = 6.000.000 × 15 ÷ 30 = 3.000.000). Kỳ 9 thu tiền thuê
        // tháng 10, không thu lại tháng 9: tổng đòi cho tháng 9 đúng 3.000.000.
        String body = "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenant + "\",\"startDate\":\"2026-06-01\""
                + ",\"endDate\":\"2027-05-31\",\"rentPeriods\":[{\"effectiveFrom\":\"2026-06-01\",\"rentVnd\":6000000}]"
                + ",\"openingBalance\":{\"depositHeldVnd\":6000000,\"openingDebtVnd\":3000000,"
                + "\"debtDescription\":\"Tiền thuê 16/09–30/09 chưa trả\",\"rentPaidThrough\":\"2026-09-30\"}"
                + ",\"openingReadings\":" + p202Readings() + "}";
        UUID contract = UUID.fromString(JsonPath.read(mvc.perform(post("/v1/contracts/import")
                .with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id"));
        assertThat(jdbc.queryForObject("""
                select payload -> 'payload' ->> 'openingDebtVnd' from outbox_event
                 where routing_key = ? and payload ->> 'aggregateId' = ?""", String.class,
                RoutingKeys.OPENING_BALANCE_UPSERTED, contract.toString())).isEqualTo("3000000");

        closePeriod("2026-09", "2026-09-25", 4039, 297);

        assertThat(rentLines(contract)).containsExactly(Map.of("from", "2026-10-01", "to", "2026-10-31",
                "amount", 6_000_000L));
    }

    @Test void noticeAfterPaidThroughBeforeNextPeriodBillsRemainderInSettlement() throws Exception {
        // Rà soát việc 3 (m3): đã trả đến 30/09, ra 10/10, chưa có kỳ nào chốt: quyết toán thu 01/10–10/10 =
        // 6.000.000 × 10 ÷ 31 = 1.935.484, không có gợi ý hoàn.
        UUID contract = importP202("2026-09-30", null);
        notice(contract, "2026-10-10");

        mvc.perform(get("/v1/contracts/" + contract + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.refundHint").doesNotExist())
           .andExpect(jsonPath("$.lines[?(@.type == 'RENT')].periodFrom").value(org.hamcrest.Matchers.contains(
                   "2026-10-01")))
           .andExpect(jsonPath("$.lines[?(@.type == 'RENT')].periodTo").value(org.hamcrest.Matchers.contains(
                   "2026-10-10")))
           .andExpect(jsonPath("$.lines[?(@.type == 'RENT')].amountVnd").value(org.hamcrest.Matchers.contains(
                   1_935_484)));
    }

    @Test void openingReadingCannotBeRedatedAfterClosedReadingThatUsesIt() throws Exception {
        // Rà soát việc 3 (m1): sau khi kỳ 9 chốt (đọc 25/09), lần đọc kỳ của hợp đồng dùng chỉ số mở đầu làm mốc. Dời
        // ngày chỉ số mở đầu sang sau 25/09 (dù không còn kỳ mở nào) thì 400 OPENING_READING_AFTER_PERIOD.
        UUID contract = importP202("2026-09-30", null);
        closePeriod("2026-09", "2026-09-25", 4039, 297);
        clock.set("2026-09-28");
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[" + openingReading(electricity, 3906, "2026-09-26") + ","
                        + openingReading(water, 287, "2026-09-26") + "],\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("OPENING_READING_AFTER_PERIOD"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("25/09/2026")));
        // Ngày không sau 25/09 vẫn được.
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[" + openingReading(electricity, 3906, "2026-08-26") + ","
                        + openingReading(water, 287, "2026-08-26") + "],\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk());
    }

    @Test void paidFarAheadImportGetsNoRentLineUntilCaughtUp() throws Exception {
        UUID contract = importP202("2026-12-31", null);

        UUID p9 = closePeriod("2026-09", "2026-09-25", 4039, 297);
        UUID p10 = closePeriod("2026-10", "2026-10-25", 4169, 307);

        assertThat(rentLines(contract)).isEmpty();
        assertThat(linesOf(data.periodReceivableOf(contract, p9))).extracting(l -> l.get("type"))
                .containsExactly("ELECTRICITY", "ELECTRICITY", "WATER", "FIXED_FEE");
        assertThat(linesOf(data.periodReceivableOf(contract, p10))).extracting(l -> l.get("type"))
                .doesNotContain("RENT");

        // Q-51: phòng không đồng hồ ở cơ sở không thu phí nào, đã trả đến 31/12: bản tính rỗng thì không tạo.
        UUID villa = data.property("Villa", true);
        UUID villaUnit = data.unit(villa, "VILLA");
        UUID villaContract = data.importContract(villaUnit, data.tenant("Đặng Minh Khoa", "0903000999"),
                "2026-06-01", null, 30_000_000, "2026-12-31", null, null, null);
        UUID villaP10 = data.openPeriod(villa, "2026-10");
        String json = data.close(villaP10, 0).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat((List<?>) JsonPath.read(json, "$.receivables")).isEmpty();
        assertThat((String) JsonPath.read(json, "$.skipped[0].reason")).isEqualTo("NOTHING_TO_CHARGE");
        assertThat(data.count("select count(*) from receivable where contract_id = ?", villaContract)).isZero();
    }

    @Test void recalculationOfFirstPeriodKeepsOpeningBaseline() throws Exception {
        UUID contract = importP202("2026-09-30", null);
        UUID p9 = closePeriod("2026-09", "2026-09-25", 4039, 297);
        UUID receivable = data.periodReceivableOf(contract, p9);

        mvc.perform(post("/v1/receivables/" + receivable + "/recalculate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{}"))
           .andExpect(status().isOk());

        assertThat(rentLines(contract)).containsExactly(Map.of("from", "2026-10-01", "to", "2026-10-31",
                "amount", 6_000_000L));
        assertThat(linesOf(receivable).get(1)).containsEntry("reading_from", 3906L);
        assertThat(total(receivable)).isEqualTo(6_752_500);

        // Hợp đồng chưa có dòng tiền thuê nào (đã trả xa): tính lại không thu lùi từ ngày bắt đầu.
        data.cleanUp();
        setUp();
        UUID ahead = importP202("2026-12-31", null);
        UUID aheadP9 = closePeriod("2026-09", "2026-09-25", 4039, 297);
        UUID aheadReceivable = data.periodReceivableOf(ahead, aheadP9);
        mvc.perform(post("/v1/receivables/" + aheadReceivable + "/recalculate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{}"))
           .andExpect(status().isOk());
        assertThat(rentLines(ahead)).isEmpty();
        assertThat(linesOf(aheadReceivable).get(0)).containsEntry("reading_from", 3906L);
        assertThat(data.count("select calc_no from receivable where id = ?", aheadReceivable)).isEqualTo(1);
    }

    @Test void scheduleChangeAfterImportBillsFromDayAfterPaidThroughWithOneProratedLine() throws Exception {
        // Bắt đầu 16/06, lịch cố định, đã trả đến 30/09; đổi sang lịch theo ngày bắt đầu (tháng 16–15): 30/09 không còn
        // là cuối tháng tiền thuê. Kỳ 9 thu 01/10–15/10 chia ngày (15/30 × 6.000.000 = 3.000.000) rồi 16/10–15/11.
        UUID contract = data.importContract(unit, tenant, "2026-06-16", null, 6_000_000, "2026-09-30", null,
                p202Readings(), null);
        mvc.perform(put("/v1/contracts/" + contract + "/payment-schedule").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"schedule\":{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"},\"version\":"
                        + contractVersion(contract) + "}"))
           .andExpect(status().isOk());

        closePeriod("2026-09", "2026-09-25", 4039, 297);

        assertThat(rentLines(contract)).containsExactly(
                Map.of("from", "2026-10-01", "to", "2026-10-15", "amount", 3_000_000L),
                Map.of("from", "2026-10-16", "to", "2026-11-15", "amount", 6_000_000L));
    }

    @Test void noticeWithMoveOutBeforePaidThroughGoesToSettlement() throws Exception {
        // Ra 28/09, đã trả đến 30/09 (T ≥ X): kỳ 9 bỏ qua hợp đồng, mọi khoản dồn vào quyết toán (Q-23).
        UUID contract = importP202("2026-09-30", null);
        notice(contract, "2026-09-28");

        UUID period = data.openPeriod(property, "2026-09");
        clock.set("2026-09-26");
        data.enter(period, electricity, 4039, "2026-09-25");
        data.enter(period, water, 297, "2026-09-25");
        String json = data.close(period, 0).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat((List<?>) JsonPath.read(json, "$.receivables")).isEmpty();
        assertThat((String) JsonPath.read(json, "$.skipped[0].reason")).isEqualTo("MOVE_OUT_SETTLEMENT");
        assertThat(data.count("select count(*) from receivable where contract_id = ?", contract)).isZero();
    }

    @Test void shorteningBeforePaidThroughIsRejected() throws Exception {
        // Như hợp đồng thường rút ngắn trước T: đã trả đến 31/12 thì không kết thúc trước 31/12.
        UUID contract = importP202("2026-12-31", null);
        mvc.perform(post("/v1/contracts/" + contract + "/shorten").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"newEndDate\":\"2026-11-30\",\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("END_DATE_TOO_EARLY"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("31/12/2026")));
        mvc.perform(post("/v1/contracts/" + contract + "/shorten").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"newEndDate\":\"2026-12-31\",\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk());
    }

    // ---- Trả phòng ----

    @Test void importedContractMoveOutBeforePaidThroughShowsRefundHint() throws Exception {
        // Đã trả đến 31/10, ra 20/10: 11 ngày đã trả ngoài hệ thống mà không ở, không có dòng tiền thuê nào đã lưu:
        // gợi ý 6.000.000 × 11 ÷ 31 = 2.129.032 theo giá của hợp đồng; quyết toán không có dòng tiền thuê.
        UUID contract = importP202("2026-10-31", null);
        notice(contract, "2026-10-20");

        mvc.perform(get("/v1/contracts/" + contract + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.refundHint.paidThrough").value("2026-10-31"))
           .andExpect(jsonPath("$.refundHint.unusedDays").value(11))
           .andExpect(jsonPath("$.refundHint.suggestedRefundVnd").value(2_129_032))
           .andExpect(jsonPath("$.lines[?(@.type == 'RENT')]").isEmpty());
    }

    @Test void importedContractFullMoveOutFlowEndsContract() throws Exception {
        amqpAdmin.purgeQueue(FINANCE_QUEUE, false);
        UUID contract = importP202("2026-09-30", null);
        notice(contract, "2026-09-25");

        clock.set("2026-09-25");
        // Không có biên bản nhận phòng: biên bản trả phòng chép hạng mục từ bản sao đồ đạc, so sánh vẫn trả được.
        String handover = JsonPath.read(mvc.perform(post("/v1/contracts/" + contract + "/handovers")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"kind\":\"CHECK_OUT\",\"performedOn\":\"2026-09-25\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        long handoverVersion = jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class,
                handover);
        String readings = JsonPath.read(mvc.perform(put("/v1/handovers/" + handover + "/readings")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + electricity + "\",\"value\":4000},{\"meterId\":\"" + water
                        + "\",\"value\":290}],\"version\":" + handoverVersion + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.version").toString();
        mvc.perform(post("/v1/handovers/" + handover + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"lockNote\":\"Khách không ký\",\"version\":" + readings + "}"))
           .andExpect(status().isOk());
        mvc.perform(get("/v1/contracts/" + contract + "/handovers/compare").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.checkInId").doesNotExist())
           .andExpect(jsonPath("$.checkOutId").value(handover));

        // Ra 25/09, đã trả đến 30/09: không dòng tiền thuê, gợi ý hoàn 6.000.000 × 5 ÷ 30 = 1.000.000. Điện 94 kWh từ
        // chỉ số mở đầu = 188.000; nước 3 m³ = 51.000; phí tháng 9 từ con trỏ đã gieo (8/2026), 25/30 ngày = 250.000.
        mvc.perform(get("/v1/contracts/" + contract + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers").isEmpty())
           .andExpect(jsonPath("$.refundHint.unusedDays").value(5))
           .andExpect(jsonPath("$.refundHint.suggestedRefundVnd").value(1_000_000))
           .andExpect(jsonPath("$.totalVnd").value(489_000));
        String closed = mvc.perform(post("/v1/contracts/" + contract + "/settlement/close")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"version\":" + contractVersion(contract) + "}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(((Number) JsonPath.read(closed, "$.settlement.totalVnd")).longValue()).isEqualTo(489_000);
        assertThat(rentLines(contract)).isEmpty();
        assertThat(contractStatus(contract)).isEqualTo("DEPOSIT_PENDING");
        assertThat(jdbc.queryForObject("select rent_through_before::text from receivable where contract_id = ?"
                + " and kind = 'SETTLEMENT'", String.class, contract)).isEqualTo("2026-09-30");

        sender.send(sender.envelope(RoutingKeys.DEPOSIT_SETTLED, contract, 3,
                new DepositSettled(contract, LocalDate.parse("2026-09-25"))));
        await().atMost(WAIT).until(() -> "ENDED".equals(contractStatus(contract)));
    }
}
