package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.finance.InvoiceUpserted;
import vn.bmy.leasing.EventSender;

/**
 * Chốt quyết toán (kế hoạch 2d, việc 7; 8.5 bước 4, Q-29, Q-30, Q-36; phán quyết R3, R6, R7). Hôm nay 04/12/2026
 * ({@link ActivationApiTest.FixedClock}). P.201 như {@link SettlementPreviewApiTest}: ra 30/11, quyết toán 1.498.000.
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class SettlementCloseApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EventSender sender;
    @Autowired vn.bmy.leasing.repository.OneOffChargeRepository oneOffs;

    PeriodTestData data;
    UUID property;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        property = data.property("Apartment", true);
        data.sampleTariff(property);
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    // ---- Dựng dữ liệu ----

    record Room(UUID unit, UUID contract, UUID electricity, UUID water, UUID p10, UUID r10, String handover) {
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            String role, String body) throws Exception {
        return mvc.perform(request.with(TestJwt.withRoles(role)).contentType(APPLICATION_JSON).content(body));
    }

    private void notice(UUID contract, String moveOut) throws Exception {
        send(post("/v1/contracts/" + contract + "/notice"), "STAFF",
                "{\"moveOutDate\":\"" + moveOut + "\",\"version\":" + contractVersion(contract) + "}")
           .andExpect(status().isOk());
    }

    private String checkOut(UUID contract, String performedOn) throws Exception {
        String json = send(post("/v1/contracts/" + contract + "/handovers"), "STAFF",
                "{\"kind\":\"CHECK_OUT\",\"performedOn\":\"" + performedOn + "\"}")
           .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private long handoverVersion(String id) {
        return jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class, id);
    }

    private void moveOutReadings(String handover, UUID electricity, long elec, UUID water, long wat) throws Exception {
        send(put("/v1/handovers/" + handover + "/readings"), "STAFF",
                "{\"readings\":[{\"meterId\":\"" + electricity + "\",\"value\":" + elec + "},{\"meterId\":\""
                        + water + "\",\"value\":" + wat + "}],\"version\":" + handoverVersion(handover) + "}")
           .andExpect(status().isOk());
    }

    private void lock(String handover) throws Exception {
        send(post("/v1/handovers/" + handover + "/lock"), "STAFF",
                "{\"lockNote\":\"Khách không ký\",\"version\":" + handoverVersion(handover) + "}")
           .andExpect(status().isOk());
    }

    /** Hợp đồng 01/03/2026–{@code end}, 6.000.000, kích hoạt hôm nay, hóa đơn đầu đã phát hành. */
    private UUID active(UUID unit, String code, String end) throws Exception {
        UUID tenant = data.tenant("Bùi Gia Huy", "09030002" + code.substring(code.length() - 2));
        UUID contract = data.draft(unit, tenant, "2026-03-01", end, 6_000_000);
        data.activate(contract);
        data.markIssued(data.firstReceivableOf(contract));
        return contract;
    }

    /**
     * P.201 (du-lieu-mau mục 7): báo trả, ra 30/11; kỳ 10 đã chốt, đã lên hóa đơn (T = 30/11, phí đến 10/2026,
     * {@code r10Issued}); kỳ 11 đã chốt và bỏ qua hợp đồng; biên bản trả phòng 30/11 (chỉ số 5.475, 416 khi
     * {@code readings}; khóa khi {@code locked}).
     */
    private Room p201(boolean r10Issued, boolean readings, boolean locked) throws Exception {
        UUID unit = data.unit(property, "P.201");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID water = data.meter(unit, "WATER");
        UUID contract = active(unit, "P.201", "2027-02-28");
        notice(contract, "2026-11-30");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.periodReading(p10, electricity, contract, 5_210, null, "2026-10-25");
        data.periodReading(p10, water, contract, 402, null, "2026-10-25");
        UUID r10 = data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", 6_000_000, "2026-10-26",
                "2026-11-05");
        if (r10Issued) {
            data.markIssued(r10);
        }
        data.feesChargedThrough(contract, "2026-10");
        UUID p11 = data.closedPeriod(property, "2026-11", "2026-11-25");
        data.periodReading(p11, electricity, contract, 5_440, 230L, "2026-11-25");
        data.periodReading(p11, water, contract, 414, 12L, "2026-11-25");
        String handover = checkOut(contract, "2026-11-30");
        if (readings) {
            moveOutReadings(handover, electricity, 5_475, water, 416);
        }
        if (locked) {
            lock(handover);
        }
        return new Room(unit, contract, electricity, water, p10, r10, handover);
    }

    private Room p201() throws Exception {
        return p201(true, true, true);
    }

    private ResultActions close(UUID contract, String role, long version) throws Exception {
        return send(post("/v1/contracts/" + contract + "/settlement/close"), role, "{\"version\":" + version + "}");
    }

    private ResultActions close(UUID contract) throws Exception {
        return close(contract, "STAFF", contractVersion(contract));
    }

    private ResultActions addLine(UUID contract, String role, String body) throws Exception {
        return send(post("/v1/contracts/" + contract + "/settlement/lines"), role, body);
    }

    private void damage(UUID contract) throws Exception {
        addLine(contract, "STAFF", """
                {"type":"DAMAGE","description":"Rèm cửa rách, theo biên bản trả phòng","amountVnd":350000}""")
           .andExpect(status().isCreated());
    }

    private String during(UUID contract) {
        return jdbc.queryForObject("select during::text from occupancy where source_id = ?", String.class, contract);
    }

    private String contractStatus(UUID contract) {
        return jdbc.queryForObject("select status from contract where id = ?", String.class, contract);
    }

    private long settlements(UUID contract) {
        return data.count("select count(*) from receivable where contract_id = ? and kind = 'SETTLEMENT'", contract);
    }

    private List<Map<String, Object>> events() {
        return jdbc.queryForList("""
                select routing_key, payload ->> 'aggregateVersion' as version,
                       payload -> 'payload' ->> 'status' as status, payload -> 'payload' ->> 'moveOutDate' as move_out,
                       payload -> 'payload' ->> 'kind' as kind, payload -> 'payload' ->> 'voided' as voided,
                       payload -> 'payload' ->> 'reason' as reason,
                       jsonb_array_length(payload -> 'payload' -> 'lines') as lines
                  from outbox_event order by seq""");
    }

    private static void expect(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status))
              .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
              .andExpect(jsonPath("$.code").value(code));
    }

    /** 409 {@code SETTLEMENT_NOT_READY}, không ghi gì: trạng thái, dòng lịch, bản tính, sự kiện giữ nguyên. */
    private void expectNotReady(UUID contract, String... codes) throws Exception {
        long version = contractVersion(contract);
        String during = during(contract);
        jdbc.update("delete from outbox_event");
        close(contract)
           .andExpect(status().isConflict())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("SETTLEMENT_NOT_READY"))
           .andExpect(jsonPath("$.errors[*].code").value(contains(codes)));
        assertThat(contractStatus(contract)).isEqualTo("NOTICE_GIVEN");
        assertThat(contractVersion(contract)).isEqualTo(version);
        assertThat(during(contract)).isEqualTo(during);
        assertThat(settlements(contract)).isZero();
        assertThat(data.count("select count(*) from outbox_event")).isZero();
    }

    // ---- Chốt ----

    @Test void closeP201() throws Exception {
        Room p201 = p201();
        damage(p201.contract());
        // Trước khi chốt, dòng lịch còn phủ tới hết hợp đồng: hợp đồng mới từ 01/12 chồng lịch.
        UUID next = data.draft(p201.unit(), data.tenant("Lý Thu Hà", "0903000299"), "2026-12-01", "2027-11-30",
                6_500_000);
        expect(send(post("/v1/contracts/" + next + "/activate"), "STAFF", "{\"version\":0}"), 409,
                "OCCUPANCY_OVERLAP");
        assertThat(during(p201.contract())).isEqualTo("[2026-03-01,2027-03-01)");
        jdbc.update("delete from outbox_event");
        long version = contractVersion(p201.contract());

        String json = close(p201.contract(), "STAFF", version)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value(p201.contract().toString()))
           .andExpect(jsonPath("$.status").value("DEPOSIT_PENDING"))
           .andExpect(jsonPath("$.moveOutDate").value("2026-11-30"))
           .andExpect(jsonPath("$.version").value(version + 1))
           .andExpect(jsonPath("$.settlement.totalVnd").value(1_498_000))
           .andExpect(jsonPath("$.settlement.calcNo").value(1))
           .andExpect(jsonPath("$.settlement.issueDate").value("2026-12-04"))
           .andExpect(jsonPath("$.settlement.dueDate").value("2026-12-04"))
           .andExpect(jsonPath("$.settlement.lines.length()").value(8))
           .andExpect(jsonPath("$.settlement.lines[7].type").value("DAMAGE"))
           .andReturn().getResponse().getContentAsString();
        UUID receivable = UUID.fromString(JsonPath.read(json, "$.settlement.receivableId"));

        // Bản tính SETTLEMENT: không kỳ, phát hành ngay, ngày phát hành = hạn đóng = hôm nay, hai con trỏ trước.
        Map<String, Object> row = jdbc.queryForMap("""
                select kind, period_id, calc_no, issue_immediately, voided, issue_date::text as issue,
                       due_date::text as due, total_vnd, rent_through_before::text as rent_before,
                       fees_through_before as fees_before, periods_billed_through_before as billed_before
                  from receivable where id = ?""", receivable);
        assertThat(row).containsEntry("kind", "SETTLEMENT").containsEntry("calc_no", 1)
                .containsEntry("issue_immediately", true).containsEntry("voided", false)
                .containsEntry("issue", "2026-12-04").containsEntry("due", "2026-12-04")
                .containsEntry("total_vnd", 1_498_000L).containsEntry("rent_before", "2026-11-30")
                .containsEntry("fees_before", "2026-10").containsEntry("billed_before", "2026-10");
        assertThat(row.get("period_id")).isNull();
        assertThat(data.count("select count(*) from receivable_line where receivable_id = ?", receivable))
                .isEqualTo(8);

        // Hai sự kiện, đúng thứ tự: hợp đồng (DEPOSIT_PENDING, ngày ra) rồi bản tính (SETTLEMENT, calcNo 1).
        List<Map<String, Object>> events = events();
        assertThat(events).hasSize(2);
        assertThat(events.get(0)).containsEntry("routing_key", RoutingKeys.CONTRACT_UPSERTED)
                .containsEntry("status", "DEPOSIT_PENDING").containsEntry("move_out", "2026-11-30")
                .containsEntry("version", String.valueOf(version + 1));
        assertThat(events.get(1)).containsEntry("routing_key", RoutingKeys.RECEIVABLE_CALCULATED)
                .containsEntry("kind", "SETTLEMENT").containsEntry("version", "1").containsEntry("lines", 8);

        // Con trỏ phí đến tháng chứa ngày ra; dòng lịch thu về [01/03, 30/11]: phòng trống từ 01/12.
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, p201.contract())).isEqualTo("2026-11");
        assertThat(during(p201.contract())).isEqualTo("[2026-03-01,2026-12-01)");
        send(post("/v1/contracts/" + next + "/activate"), "STAFF", "{\"version\":0}").andExpect(status().isOk());

        // Xem: trả bản đã lưu.
        mvc.perform(get("/v1/contracts/" + p201.contract() + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.closed").value(true))
           .andExpect(jsonPath("$.receivableId").value(receivable.toString()))
           .andExpect(jsonPath("$.totalVnd").value(1_498_000));
    }

    /** Q-25: hợp đồng đã qua ngày kết thúc (30/11) không chặn kích hoạt hợp đồng mới sau quyết toán. */
    @Test void settledContractPastItsEndDateDoesNotBlockTheRoom() throws Exception {
        UUID unit = data.unit(property, "P.202");
        // Kích hoạt không nhận hợp đồng đã hết hạn: kích hoạt với hạn 28/02/2027 rồi đặt hạn 30/11 bằng SQL.
        UUID contract = active(unit, "P.202", "2027-02-28");
        jdbc.update("update contract set end_date = '2026-11-30' where id = ?", contract);
        jdbc.update("update occupancy set during = '[2026-03-01,2026-12-01)' where source_id = ?", contract);
        notice(contract, "2026-11-30");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.markIssued(data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", 6_000_000, "2026-10-26",
                "2026-11-05"));
        data.feesChargedThrough(contract, "2026-11");
        lock(checkOut(contract, "2026-11-30"));
        close(contract).andExpect(status().isOk());

        UUID next = data.draft(unit, data.tenant("Lý Thu Hà", "0903000298"), "2026-12-01", "2027-11-30", 6_000_000);
        send(post("/v1/contracts/" + next + "/activate"), "STAFF", "{\"version\":0}").andExpect(status().isOk());
        // Ngày ra vẫn thuộc hợp đồng cũ: hợp đồng bắt đầu 30/11 chồng lịch.
        UUID overlapping = data.draft(unit, data.tenant("Lê Hoàng", "0903000297"), "2026-11-30", "2027-11-30",
                6_000_000);
        expect(send(post("/v1/contracts/" + overlapping + "/activate"), "STAFF", "{\"version\":0}"), 409,
                "OCCUPANCY_OVERLAP");
    }

    @Test void emptySettlementStillCreatesReceivable() throws Exception {
        // Tiền thuê và phí đã thu tới hết 11, phòng không có đồng hồ, không dòng nhập tay: tổng 0, vẫn có bản tính.
        UUID unit = data.unit(property, "P.203");
        UUID contract = active(unit, "P.203", "2027-02-28");
        notice(contract, "2026-11-30");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.markIssued(data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", 6_000_000, "2026-10-26",
                "2026-11-05"));
        data.feesChargedThrough(contract, "2026-11");
        lock(checkOut(contract, "2026-11-30"));
        jdbc.update("delete from outbox_event");

        close(contract)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.settlement.totalVnd").value(0))
           .andExpect(jsonPath("$.settlement.lines.length()").value(0));
        assertThat(settlements(contract)).isEqualTo(1);
        assertThat(data.count("select count(*) from receivable where kind = 'SETTLEMENT' and voided")).isZero();
        List<Map<String, Object>> events = events();
        assertThat(events).hasSize(2);
        assertThat(events.get(1)).containsEntry("kind", "SETTLEMENT").containsEntry("voided", "false")
                .containsEntry("lines", 0);
    }

    @Test void negativeTotalIsAllowed() throws Exception {
        Room p201 = p201();
        addLine(p201.contract(), "STAFF", """
                {"type":"REFUND","description":"Hoàn tiền thuê","amountVnd":-2000000,"reason":"Chủ nhà đồng ý"}""")
           .andExpect(status().isCreated());
        close(p201.contract()).andExpect(status().isOk())
           .andExpect(jsonPath("$.settlement.totalVnd").value(1_148_000 - 2_000_000));
    }

    @Test void closingTwiceIs409() throws Exception {
        Room p201 = p201();
        long version = contractVersion(p201.contract());
        close(p201.contract(), "STAFF", version).andExpect(status().isOk());
        jdbc.update("delete from outbox_event");

        expect(close(p201.contract(), "STAFF", version), 409, "CONCURRENT_UPDATE");
        expect(close(p201.contract()), 409, "SETTLEMENT_CLOSED");
        assertThat(settlements(p201.contract())).isEqualTo(1);
        assertThat(data.count("select count(*) from outbox_event")).isZero();
    }

    @Test void closeChecksExistenceVersionAndStatus() throws Exception {
        expect(close(UUID.randomUUID(), "STAFF", 0), 404, "CONTRACT_NOT_FOUND");
        UUID contract = active(data.unit(property, "P.204"), "P.204", "2027-02-28");
        expect(close(contract), 409, "CONTRACT_NOT_NOTICE_GIVEN");
        send(post("/v1/contracts/" + contract + "/settlement/close"), "STAFF", "{}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        close(contract, "TENANT", contractVersion(contract)).andExpect(status().isForbidden());
    }

    // ---- Điều kiện chặn (mỗi ca: 409, không ghi gì) ----

    @Test void closeBlockedByUnlockedHandover() throws Exception {
        Room p201 = p201(true, true, false);
        expectNotReady(p201.contract(), "HANDOVER_NOT_LOCKED");
    }

    @Test void closeBlockedByMissingMoveOutReading() throws Exception {
        Room p201 = p201(true, false, false);
        expectNotReady(p201.contract(), "HANDOVER_NOT_LOCKED", "MOVE_OUT_READING_MISSING");
    }

    @Test void closeBlockedByUnissuedPeriodReceivable() throws Exception {
        Room p201 = p201(false, true, true);
        expectNotReady(p201.contract(), "PERIOD_RECEIVABLE_NOT_ISSUED");

        // Tài chính báo hóa đơn kỳ 10 đã phát hành: chốt được.
        UUID invoice = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.INVOICE_UPSERTED, invoice, 1,
                new InvoiceUpserted(invoice, p201.r10(), 1, "ISSUED")));
        long deadline = System.currentTimeMillis() + 15_000;
        while (data.count("select count(*) from receivable where id = ? and invoice_status = 'ISSUED'", p201.r10()) == 0
                && System.currentTimeMillis() < deadline) {
            Thread.sleep(100);
        }
        close(p201.contract()).andExpect(status().isOk()).andExpect(jsonPath("$.settlement.totalVnd").value(1_148_000));
    }

    @Test void closeBlockedByReadingInOpenPeriod() throws Exception {
        Room p201 = p201();
        UUID p12 = openPeriod("2026-12", "2026-12-25");
        data.periodReading(p12, p201.electricity(), p201.contract(), 5_470, 30L, "2026-11-30");
        expectNotReady(p201.contract(), "OPEN_PERIOD_HAS_READING");
    }

    /**
     * R6: chuỗi chỉ số đứt: kỳ 12 đã chốt có lần đọc điện không lượng dùng (không lên dòng) nhưng là mốc của đoạn cuối;
     * kỳ 11 kết thúc ở 5.440, đoạn cuối bắt đầu từ 5.450. 409, không phải 500.
     */
    @Test void closeBlockedByBrokenReadingChain() throws Exception {
        Room p201 = p201();
        UUID p12 = data.closedPeriod(property, "2026-12", "2026-11-29");
        data.periodReading(p12, p201.electricity(), p201.contract(), 5_450, null, "2026-11-29");
        expectNotReady(p201.contract(), "READING_CHAIN_BROKEN");
    }

    @Test void closeBlockedByMoveOutBelowLatestReading() throws Exception {
        Room p201 = p201();
        jdbc.update("update meter_reading set value = 5400 where meter_id = ? and kind = 'MOVE_OUT'",
                p201.electricity());
        expectNotReady(p201.contract(), "READING_ORDER_INVALID");
    }

    @Test void closeBlockedByMissingRateAtMoveOut() throws Exception {
        Room p201 = p201();
        // Khoản điện ngừng từ 28/11: lượng dùng 26–30/11 không có giá tại ngày ra.
        jdbc.update("update fee_item set ended_on = '2026-11-28' where property_id = ? and meter_type = 'ELECTRICITY'",
                property);
        expectNotReady(p201.contract(), "RATE_MISSING_AT_MOVE_OUT");
    }

    // ---- Sau khi chốt ----

    @Test void periodCloseAfterSettlementSkipsContract() throws Exception {
        Room p201 = p201();
        close(p201.contract()).andExpect(status().isOk());
        UUID p12 = openPeriod("2026-12", "2026-12-25");
        data.close(p12, 0).andExpect(status().isOk())
           .andExpect(jsonPath("$.receivables.length()").value(0))
           .andExpect(jsonPath("$.skipped.length()").value(0));
        assertThat(data.count("select count(*) from receivable where contract_id = ? and period_id = ?",
                p201.contract(), p12)).isZero();
    }

    @Test void changesAfterSettlementAre409() throws Exception {
        Room p201 = p201();
        close(p201.contract()).andExpect(status().isOk());
        UUID c = p201.contract();
        long v = contractVersion(c);
        jdbc.update("delete from outbox_event");

        expect(send(put("/v1/contracts/" + c + "/notice"), "STAFF",
                "{\"moveOutDate\":\"2026-12-15\",\"version\":" + v + "}"), 409, "SETTLEMENT_CLOSED");
        expect(send(post("/v1/contracts/" + c + "/notice/cancel"), "STAFF", "{\"version\":" + v + "}"), 409,
                "SETTLEMENT_CLOSED");
        expect(send(post("/v1/contracts/" + c + "/extend"), "STAFF",
                "{\"newEndDate\":\"2027-12-31\",\"version\":" + v + "}"), 409, "CONTRACT_NOT_ACTIVE");
        expect(send(put("/v1/contracts/" + c + "/occupants"), "STAFF",
                "{\"occupants\":[{\"fullName\":\"Trần Văn Bình\"}],\"version\":" + v + "}"), 409,
                "CONTRACT_NOT_ACTIVE");
        expect(send(put("/v1/contracts/" + c + "/move-in-readings"), "STAFF",
                "{\"readings\":[],\"version\":" + v + "}"), 409, "CONTRACT_NOT_ACTIVE");
        expect(send(post("/v1/contracts/" + c + "/handovers"), "STAFF",
                "{\"kind\":\"CHECK_OUT\",\"performedOn\":\"2026-12-01\"}"), 409, "CONTRACT_NOT_ACTIVE");
        // Dòng nhập tay sau khi chốt: nhân viên 403 (chỉ quản trị, rồi tính lại quyết toán).
        addLine(c, "STAFF", """
                {"type":"DAMAGE","description":"Thêm","amountVnd":1000}""").andExpect(status().isForbidden());
        expect(close(c), 409, "SETTLEMENT_CLOSED");
        assertThat(contractVersion(c)).isEqualTo(v);
        assertThat(data.count("select count(*) from outbox_event")).isZero();
    }

    // ---- Khoản phát sinh: lên đúng một bản tính ----

    @Test void oneOffOfOpenPeriodIsBilledOnceBySettlement() throws Exception {
        UUID unit = data.unit(property, "P.205");
        UUID contract = active(unit, "P.205", "2027-02-28");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.markIssued(data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", 6_000_000, "2026-10-26",
                "2026-11-05"));
        data.feesChargedThrough(contract, "2026-11");
        // Khoản của kỳ 10 (đã lên hóa đơn kỳ 10): quyết toán không thu lại.
        jdbc.update("""
                insert into one_off_charge (id, contract_id, period_id, kind, description, amount_vnd, version,
                                            created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'ONE_OFF', 'Khoản đã thu kỳ 10', 70000, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), contract, p10);
        UUID p11 = openPeriod("2026-11", "2026-11-25");
        String charge = send(post("/v1/contracts/" + contract + "/one-off-charges"), "STAFF",
                "{\"kind\":\"ONE_OFF\",\"description\":\"Thay bóng đèn\",\"amountVnd\":50000}")
           .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String chargeId = JsonPath.read(charge, "$.id");
        notice(contract, "2026-11-30");
        lock(checkOut(contract, "2026-11-30"));

        String json = close(contract).andExpect(status().isOk())
           .andExpect(jsonPath("$.settlement.totalVnd").value(50_000))
           .andExpect(jsonPath("$.settlement.lines[*].description").value(contains("Thay bóng đèn")))
           .andReturn().getResponse().getContentAsString();
        String receivable = JsonPath.read(json, "$.settlement.receivableId");
        assertThat(jdbc.queryForObject("select settlement_receivable_id::text from one_off_charge where id = ?::uuid",
                String.class, chargeId)).isEqualTo(receivable);

        // Chỗ dựa cuối: câu chọn khoản phát sinh của bản tính kỳ không còn trả khoản đã lên quyết toán.
        assertThat(oneOffs.findBetween(contract, "0000-00", "9999-12")).extracting(o -> o.getId().toString())
                .doesNotContain(chargeId);
        // Chốt kỳ 11 sau đó: hợp đồng không còn được xét, khoản không lên lần hai.
        data.close(p11, 0).andExpect(status().isOk());
        assertThat(data.count("""
                select count(*) from receivable_line where contract_id = ? and description = 'Thay bóng đèn'""",
                contract)).isEqualTo(1);
        // Khoản đã lên quyết toán không sửa, không xóa được nữa.
        expect(send(put("/v1/one-off-charges/" + chargeId), "STAFF",
                "{\"kind\":\"ONE_OFF\",\"description\":\"Thay bóng đèn\",\"amountVnd\":60000,\"version\":1}"),
                409, "SETTLEMENT_CLOSED");
        expect(mvc.perform(delete("/v1/one-off-charges/" + chargeId).param("version", "1")
                .with(TestJwt.withRoles("STAFF"))), 409, "SETTLEMENT_CLOSED");
    }

    // ---- R7: hủy báo trả xóa dòng nhập tay ----

    @Test void cancellingNoticeDeletesManualLines() throws Exception {
        // Biên bản trả phòng còn nháp: biên bản đã khóa thì không hủy được báo trả (R10).
        Room p201 = p201(true, true, false);
        damage(p201.contract());
        addLine(p201.contract(), "STAFF", """
                {"type":"REFUND","description":"Hoàn 5 ngày","amountVnd":-967742,"reason":"Ra sớm"}""")
           .andExpect(status().isCreated());
        send(post("/v1/contracts/" + p201.contract() + "/notice/cancel"), "STAFF",
                "{\"version\":" + contractVersion(p201.contract()) + "}").andExpect(status().isOk());
        assertThat(data.count("select count(*) from settlement_line where contract_id = ?", p201.contract()))
                .isZero();

        // Báo trả lại: quyết toán không còn dòng cũ; đường đọc chỉ số trả phòng của biên bản cũ đã bị chặn khi hủy.
        notice(p201.contract(), "2026-12-15");
        mvc.perform(get("/v1/contracts/" + p201.contract() + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.manualLines.length()").value(0))
           .andExpect(jsonPath("$.lines[*].type").value(org.hamcrest.Matchers.not(hasItem("REFUND"))));
    }

    @Test void checkOutReadingsAfterNoticeCancelAre409() throws Exception {
        Room p201 = p201(true, true, false);
        send(post("/v1/contracts/" + p201.contract() + "/notice/cancel"), "STAFF",
                "{\"version\":" + contractVersion(p201.contract()) + "}").andExpect(status().isOk());
        expect(send(put("/v1/handovers/" + p201.handover() + "/readings"), "STAFF",
                "{\"readings\":[{\"meterId\":\"" + p201.electricity() + "\",\"value\":5480},{\"meterId\":\""
                        + p201.water() + "\",\"value\":416}],\"version\":" + handoverVersion(p201.handover()) + "}"),
                409, "CONTRACT_NOT_NOTICE_GIVEN");
        // Phán quyết R10: hủy báo trả đã bỏ các lần đọc trả phòng; PUT bị chặn không ghi lại gì.
        assertThat(data.count("select count(*) from meter_reading where contract_id = ? and kind = 'MOVE_OUT'",
                p201.contract())).isZero();
    }

    // ---- Phán quyết R10: hủy báo trả và biên bản trả phòng ----

    private ResultActions cancelNotice(UUID contract) throws Exception {
        return send(post("/v1/contracts/" + contract + "/notice/cancel"), "STAFF",
                "{\"version\":" + contractVersion(contract) + "}");
    }

    /**
     * Báo trả, biên bản trả phòng nháp có chỉ số 5.475, 416, hủy báo trả: các lần đọc trả phòng bị bỏ (ảnh của chúng:
     * {@code HandoverFilesApiTest}), biên bản giữ nháp. Kỳ 12 chốt sau đó với chỉ số cao hơn (5.500, 420). Báo trả lại,
     * ra 04/12: trước khi nhập lại thì thiếu chỉ số (không phải chỉ số cũ thấp hơn mốc); nhập lại trên biên bản cũ (đổi
     * ngày lập), khóa, xem trước không còn gì chặn và đoạn cuối đi từ chỉ số kỳ 12.
     */
    @Test void cancelNoticeClearsMoveOutReadingsAndReNoticeStartsClean() throws Exception {
        Room p201 = p201(true, true, false);

        cancelNotice(p201.contract()).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(data.count("select count(*) from meter_reading where contract_id = ? and kind = 'MOVE_OUT'",
                p201.contract())).isZero();
        assertThat(jdbc.queryForObject("select status from handover where id = ?::uuid", String.class,
                p201.handover())).isEqualTo("DRAFT");

        UUID p12 = data.closedPeriod(property, "2026-12", "2026-12-03");
        data.periodReading(p12, p201.electricity(), p201.contract(), 5_500, 60L, "2026-12-03");
        data.periodReading(p12, p201.water(), p201.contract(), 420, 6L, "2026-12-03");
        notice(p201.contract(), "2026-12-04");
        mvc.perform(get("/v1/contracts/" + p201.contract() + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers[*].code").value(contains("HANDOVER_NOT_LOCKED",
                   "MOVE_OUT_READING_MISSING")));

        send(put("/v1/handovers/" + p201.handover()), "STAFF",
                "{\"performedOn\":\"2026-12-04\",\"items\":[],\"version\":" + handoverVersion(p201.handover()) + "}")
           .andExpect(status().isOk());
        moveOutReadings(p201.handover(), p201.electricity(), 5_520, p201.water(), 421);
        lock(p201.handover());

        String json = mvc.perform(get("/v1/contracts/" + p201.contract() + "/settlement")
                .with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers.length()").value(0))
           .andReturn().getResponse().getContentAsString();
        List<Map<String, Object>> lines = JsonPath.read(json, "$.lines[?(@.periodTo == '2026-12-04')]");
        List<Map<String, Object>> finalSegments = lines.stream().filter(l -> l.get("readingTo") != null).toList();
        assertThat(finalSegments).extracting(l -> ((Number) l.get("readingFrom")).longValue() + "→"
                + ((Number) l.get("readingTo")).longValue()).containsExactly("5500→5520", "420→421");
        close(p201.contract()).andExpect(status().isOk());
    }

    @Test void cancelNoticeWithLockedCheckOutHandoverIs409() throws Exception {
        Room p201 = p201();
        long version = contractVersion(p201.contract());
        jdbc.update("delete from outbox_event");

        expect(cancelNotice(p201.contract()), 409, "NOTICE_HAS_LOCKED_HANDOVER");
        assertThat(contractStatus(p201.contract())).isEqualTo("NOTICE_GIVEN");
        assertThat(contractVersion(p201.contract())).isEqualTo(version);
        assertThat(data.count("select count(*) from meter_reading where contract_id = ? and kind = 'MOVE_OUT'",
                p201.contract())).isEqualTo(2);
        assertThat(data.count("select count(*) from outbox_event")).isZero();
    }

    /** R10(b): khóa biên bản trả phòng chính đòi hợp đồng còn "đã báo trả"; nhận phòng khóa như cũ. */
    @Test void lockingCheckOutHandoverRequiresNoticeGiven() throws Exception {
        Room p201 = p201(true, false, false);
        String checkIn = JsonPath.read(send(post("/v1/contracts/" + p201.contract() + "/handovers"), "STAFF",
                "{\"kind\":\"CHECK_IN\",\"performedOn\":\"2026-03-01\"}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        cancelNotice(p201.contract()).andExpect(status().isOk());

        expect(send(post("/v1/handovers/" + p201.handover() + "/lock"), "STAFF",
                "{\"lockNote\":\"Khách không ký\",\"version\":" + handoverVersion(p201.handover()) + "}"),
                409, "CONTRACT_NOT_NOTICE_GIVEN");
        assertThat(jdbc.queryForObject("select status from handover where id = ?::uuid", String.class,
                p201.handover())).isEqualTo("DRAFT");
        // Biên bản nhận phòng của hợp đồng đang chạy vẫn khóa được.
        lock(checkIn);
        assertThat(jdbc.queryForObject("select status from handover where id = ?::uuid", String.class, checkIn))
                .isEqualTo("LOCKED");
    }

    /**
     * R10(b), thứ tự khóa: khóa biên bản trả phòng giữ dòng biên bản rồi chờ dòng hợp đồng. Một kết nối riêng giữ dòng
     * hợp đồng (như hủy báo trả đang chạy) và đưa hợp đồng về {@code ACTIVE}; nhả ra thì khóa biên bản thấy trạng thái
     * mới: 409, biên bản vẫn nháp. Không có khóa dòng hợp đồng thì khóa biên bản đã xong khi hợp đồng còn "đã báo trả".
     */
    @Test void lockingCheckOutWaitsForContractRowAndSeesCancelledNotice() throws Exception {
        Room p201 = p201(true, true, false);
        long version = handoverVersion(p201.handover());
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (java.sql.Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var st = holder.createStatement()) {
                st.execute("select id from contract where id = '" + p201.contract() + "' for update");
                st.execute("update contract set status = 'ACTIVE', move_out_date = null, notice_given_on = null "
                        + "where id = '" + p201.contract() + "'");
            }
            java.util.concurrent.Future<org.springframework.mock.web.MockHttpServletResponse> running = pool.submit(
                    () -> send(post("/v1/handovers/" + p201.handover() + "/lock"), "STAFF",
                            "{\"lockNote\":\"Khách không ký\",\"version\":" + version + "}").andReturn().getResponse());
            try {
                running.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
                throw new AssertionError("Khóa biên bản trả phòng phải chờ dòng hợp đồng, nhưng đã xong");
            } catch (java.util.concurrent.TimeoutException waiting) {
                // đúng: đang chờ dòng hợp đồng
            }
            holder.commit();
            var response = running.get(30, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(409);
            assertThat((String) JsonPath.read(response.getContentAsString(), "$.code"))
                    .isEqualTo("CONTRACT_NOT_NOTICE_GIVEN");
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select status from handover where id = ?::uuid", String.class,
                p201.handover())).isEqualTo("DRAFT");
    }

    // ---- I3: mọi lần đọc của hợp đồng ở kỳ đang mở chặn chốt ----

    /**
     * Kỳ 11 còn mở và có lần đọc ngày 25/11 (5.440, 414) của hợp đồng ra 10/11: chặn (trước đây lần đọc sau ngày ra lọt
     * qua, rồi khi kỳ 11 chốt thì tính lại quyết toán đếm nó lần nữa). Kỳ 11 chốt (bỏ qua hợp đồng): chốt quyết toán
     * được, và quản trị tính lại ngay thì giống hệt (Q-30: {@code calcNo} giữ 1).
     */
    @Test void openPeriodReadingAfterMoveOutBlocksUntilThePeriodCloses() throws Exception {
        UUID unit = data.unit(property, "P.206");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID water = data.meter(unit, "WATER");
        UUID contract = active(unit, "P.206", "2027-02-28");
        notice(contract, "2026-11-10");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.periodReading(p10, electricity, contract, 5_210, null, "2026-10-25");
        data.periodReading(p10, water, contract, 402, null, "2026-10-25");
        data.markIssued(data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", 6_000_000, "2026-10-26",
                "2026-11-05"));
        data.feesChargedThrough(contract, "2026-10");
        UUID p11 = openPeriod("2026-11", "2026-11-25");
        data.periodReading(p11, electricity, contract, 5_440, 230L, "2026-11-25");
        data.periodReading(p11, water, contract, 414, 12L, "2026-11-25");
        String handover = checkOut(contract, "2026-11-10");
        moveOutReadings(handover, electricity, 5_475, water, 416);
        lock(handover);

        mvc.perform(get("/v1/contracts/" + contract + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers[*].code").value(contains("OPEN_PERIOD_HAS_READING")))
           .andExpect(jsonPath("$.blockers[0].message").value(org.hamcrest.Matchers.containsString("11/2026")));
        expectNotReady(contract, "OPEN_PERIOD_HAS_READING");

        data.close(p11, 0).andExpect(status().isOk())
           .andExpect(jsonPath("$.skipped[0].reason").value("MOVE_OUT_SETTLEMENT"));
        String closed = close(contract).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long total = ((Number) JsonPath.read(closed, "$.settlement.totalVnd")).longValue();
        UUID settlement = settlementOf(contract);
        jdbc.update("delete from outbox_event");

        send(post("/v1/receivables/" + settlement + "/recalculate"), "ADMIN",
                "{\"reason\":\"Kiểm lại sau khi chốt kỳ 11\"}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(1))
           .andExpect(jsonPath("$.totalVnd").value(total));
        assertThat(data.count("select calc_no from receivable where id = ?", settlement)).isEqualTo(1);
        assertThat(data.count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    // ---- Vòng sửa 1, Important 1: dữ liệu quyết toán đã dùng được sửa sau khi chốt ----

    private UUID settlementOf(UUID contract) {
        return jdbc.queryForObject("select id from receivable where contract_id = ? and kind = 'SETTLEMENT'",
                UUID.class, contract);
    }

    private boolean needsRecalc(UUID receivable) {
        return jdbc.queryForObject("select needs_recalc from receivable where id = ?", Boolean.class, receivable);
    }

    private ResultActions correctReading(UUID period, UUID meter, long value, String date, String role)
            throws Exception {
        long version = jdbc.queryForObject("select version from meter_reading where period_id = ? and meter_id = ?",
                Long.class, period, meter);
        return send(put("/v1/periods/" + period + "/readings/" + meter), role,
                "{\"value\":" + value + ",\"readingDate\":\"" + date + "\",\"version\":" + version + "}");
    }

    private UUID p11Of(UUID contract) {
        return jdbc.queryForObject("""
                select p.id from billing_period p where p.property_id = ? and p.period_month = '2026-11'""",
                UUID.class, property);
    }

    /** Kỳ 11 bị bỏ qua (dồn vào quyết toán); quyết toán đã phát hành: nhân viên sửa chỉ số kỳ 11 bị 403. */
    @Test void staffCannotCorrectReadingOfIssuedSettlement() throws Exception {
        Room p201 = p201();
        close(p201.contract()).andExpect(status().isOk());
        UUID settlement = settlementOf(p201.contract());
        data.markIssued(settlement);
        jdbc.update("delete from outbox_event");

        expect(correctReading(p11Of(p201.contract()), p201.electricity(), 5_445, "2026-11-25", "STAFF"), 403,
                "FORBIDDEN");
        assertThat(jdbc.queryForObject("select value from meter_reading where meter_id = ? and kind = 'PERIOD' "
                + "and period_id = ?", Long.class, p201.electricity(), p11Of(p201.contract()))).isEqualTo(5_440L);
        assertThat(needsRecalc(settlement)).isFalse();

        // Quản trị sửa được: quyết toán chỉ bị đánh dấu cần tính lại, không tính, không sự kiện.
        correctReading(p11Of(p201.contract()), p201.electricity(), 5_445, "2026-11-25", "ADMIN")
           .andExpect(status().isOk());
        assertThat(needsRecalc(settlement)).isTrue();
        assertThat(data.count("select calc_no from receivable where id = ?", settlement)).isEqualTo(1);
        assertThat(data.count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    @Test void staffCorrectionUnderUnissuedSettlementFlagsIt() throws Exception {
        Room p201 = p201();
        close(p201.contract()).andExpect(status().isOk());
        UUID settlement = settlementOf(p201.contract());
        jdbc.update("delete from outbox_event");

        mvc.perform(get("/v1/contracts/" + p201.contract() + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.closed").value(true)).andExpect(jsonPath("$.needsRecalc").value(false));
        correctReading(p11Of(p201.contract()), p201.water(), 415, "2026-11-25", "STAFF").andExpect(status().isOk());
        assertThat(needsRecalc(settlement)).isTrue();
        // Màn quyết toán đã chốt biết phải nhắc tính lại.
        mvc.perform(get("/v1/contracts/" + p201.contract() + "/settlement").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.closed").value(true)).andExpect(jsonPath("$.needsRecalc").value(true));
        assertThat(data.count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    /**
     * Lần đọc kỳ đã lên hóa đơn kỳ mà vẫn là mốc của đoạn cuối (kỳ 11 không có chỉ số của hợp đồng): sửa nó đánh dấu cả
     * quyết toán.
     */
    @Test void correctingFinalSegmentBaselineFlagsSettlement() throws Exception {
        Room p201 = p201(true, false, false);
        jdbc.update("delete from meter_reading where kind = 'PERIOD' and period_id = ?", p11Of(p201.contract()));
        moveOutReadings(p201.handover(), p201.electricity(), 5_260, p201.water(), 405);
        lock(p201.handover());
        close(p201.contract()).andExpect(status().isOk());
        UUID settlement = settlementOf(p201.contract());
        data.markIssued(settlement);

        correctReading(p201.p10(), p201.electricity(), 5_215, "2026-10-25", "ADMIN").andExpect(status().isOk());
        assertThat(needsRecalc(settlement)).isTrue();
    }

    // ---- Vòng sửa 1, Important 2: ghi vào kỳ đang mở chạy cùng lúc với chốt ----

    /**
     * Một kết nối riêng giữ khóa chia sẻ dòng kỳ 12 đang mở (như nhập chỉ số kỳ mở) và ghi một lần đọc của hợp đồng
     * ngày 30/11 trong cùng giao dịch. Chốt phải chờ dòng kỳ; nhả ra thì chốt thấy lần đọc đã xác nhận và chặn.
     */
    @Test void closeWaitsForOpenPeriodWriterAndSeesItsReading() throws Exception {
        Room p201 = p201();
        UUID p12 = openPeriod("2026-12", "2026-12-25");
        long version = contractVersion(p201.contract());
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (java.sql.Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var st = holder.createStatement()) {
                st.execute("select id from billing_period where id = '" + p12 + "' for share");
                st.execute("""
                        insert into meter_reading (id, meter_id, kind, contract_id, period_id, reading_date, value,
                                                   usage, version, created_at, created_by, updated_at, updated_by)
                        values ('%s', '%s', 'PERIOD', '%s', '%s', date '2026-11-30', 5470, 30, 0, now(), 't',
                                now(), 't')""".formatted(UUID.randomUUID(), p201.electricity(), p201.contract(),
                        p12));
            }
            java.util.concurrent.Future<String> running = pool.submit(() -> close(p201.contract(), "STAFF", version)
                    .andReturn().getResponse().getContentAsString());
            try {
                running.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
                throw new AssertionError("Chốt phải chờ khóa của kỳ đang mở, nhưng đã xong");
            } catch (java.util.concurrent.TimeoutException waiting) {
                // đúng: đang chờ dòng kỳ
            }
            holder.commit();
            String body = running.get(30, java.util.concurrent.TimeUnit.SECONDS);
            assertThat((String) JsonPath.read(body, "$.code")).isEqualTo("SETTLEMENT_NOT_READY");
            assertThat((List<String>) JsonPath.read(body, "$.errors[*].code")).containsExactly(
                    "OPEN_PERIOD_HAS_READING");
        } finally {
            pool.shutdownNow();
        }
        assertThat(settlements(p201.contract())).isZero();
        assertThat(contractStatus(p201.contract())).isEqualTo("NOTICE_GIVEN");
    }

    /** Như trên với khoản phát sinh của kỳ đang mở được sửa cùng lúc: chốt chờ, rồi thu đúng số đã sửa. */
    @Test void closeWaitsForOpenPeriodOneOffEditAndBillsTheCommittedAmount() throws Exception {
        Room p201 = p201();
        UUID p12 = openPeriod("2026-12", "2026-12-25");
        UUID charge = UUID.randomUUID();
        jdbc.update("""
                insert into one_off_charge (id, contract_id, period_id, kind, description, amount_vnd, version,
                                            created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'ONE_OFF', 'Thay bóng đèn', 50000, 0, now(), 't', now(), 't')""",
                charge, p201.contract(), p12);
        long version = contractVersion(p201.contract());
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (java.sql.Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var st = holder.createStatement()) {
                st.execute("select id from billing_period where id = '" + p12 + "' for share");
                st.execute("update one_off_charge set amount_vnd = 70000, version = 1 where id = '" + charge + "'");
            }
            java.util.concurrent.Future<org.springframework.mock.web.MockHttpServletResponse> running = pool.submit(
                    () -> close(p201.contract(), "STAFF", version).andReturn().getResponse());
            try {
                running.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
                throw new AssertionError("Chốt phải chờ khóa của kỳ đang mở, nhưng đã xong");
            } catch (java.util.concurrent.TimeoutException waiting) {
                // đúng: đang chờ dòng kỳ
            }
            holder.commit();
            var response = running.get(30, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(response.getStatus()).as(response.getContentAsString()).isEqualTo(200);
            assertThat((Integer) JsonPath.read(response.getContentAsString(), "$.settlement.totalVnd"))
                    .isEqualTo(1_148_000 + 70_000);
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select settlement_receivable_id from one_off_charge where id = ?", UUID.class,
                charge)).isEqualTo(settlementOf(p201.contract()));
    }

    private UUID openPeriod(String month, String readingDate) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, version,
                                            created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, cast(? as date), 'OPEN', 0, now(), 't', now(), 't')""", id, property, month,
                readingDate);
        return id;
    }
}
