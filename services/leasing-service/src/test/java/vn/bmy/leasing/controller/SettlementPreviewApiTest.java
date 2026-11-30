package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.leasing.exception.Constraints;

/**
 * Dòng nhập tay và xem trước quyết toán (kế hoạch 2d, việc 6; Q-16, Q-24, Q-29; phán quyết R5). Hôm nay 04/12/2026
 * ({@link ActivationApiTest.FixedClock}). P.201 theo {@code du-lieu-mau.md} mục 4, 5, 7: 6.000.000, chỉ số 25/10
 * điện 5.210, nước 402; 25/11 điện 5.440, nước 414; trả phòng 30/11 điện 5.475, nước 416. Ngày kết thúc để 28/02/2027
 * (kích hoạt hôm nay không nhận hợp đồng đã hết hạn); quyết toán không phụ thuộc ngày kết thúc khi ra trước đó.
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class SettlementPreviewApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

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

    private record Room(UUID contract, UUID electricity, UUID water) {
    }

    /**
     * Hợp đồng 01/03/2026–28/02/2027, 6.000.000, kích hoạt hôm nay (hóa đơn đầu: cọc và tháng 3, đánh dấu đã phát
     * hành), có đồng hồ khi {@code meters}; chưa báo trả.
     */
    private Room active(String code, boolean meters) throws Exception {
        UUID unit = data.unit(property, code);
        UUID electricity = meters ? data.meter(unit, "ELECTRICITY") : null;
        UUID water = meters ? data.meter(unit, "WATER") : null;
        UUID tenant = data.tenant("Bùi Gia Huy", "09030002" + code.substring(code.length() - 2));
        UUID contract = data.draft(unit, tenant, "2026-03-01", "2027-02-28", 6_000_000);
        data.activate(contract);
        data.markIssued(data.firstReceivableOf(contract));
        return new Room(contract, electricity, water);
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private void notice(UUID contract, String moveOut) throws Exception {
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"" + moveOut + "\",\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk());
    }

    /** Biên bản trả phòng chính, lập {@code performedOn}; trả mã. */
    private String checkOut(UUID contract, String performedOn) throws Exception {
        String json = mvc.perform(post("/v1/contracts/" + contract + "/handovers").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"CHECK_OUT\",\"performedOn\":\"" + performedOn + "\"}"))
           .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private long handoverVersion(String id) {
        return jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class, id);
    }

    private void moveOutReadings(String handover, UUID electricity, long elec, UUID water, long wat) throws Exception {
        mvc.perform(put("/v1/handovers/" + handover + "/readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + electricity + "\",\"value\":" + elec + "},{\"meterId\":\""
                        + water + "\",\"value\":" + wat + "}],\"version\":" + handoverVersion(handover) + "}"))
           .andExpect(status().isOk());
    }

    private void lock(String handover) throws Exception {
        mvc.perform(post("/v1/handovers/" + handover + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"lockNote\":\"Khách không ký\",\"version\":" + handoverVersion(handover) + "}"))
           .andExpect(status().isOk());
    }

    /**
     * P.201 của dữ liệu mẫu mục 7, đến ngay trước lúc chốt quyết toán: báo trả, ra 30/11; kỳ 10 đã chốt và đã lên hóa
     * đơn (bản tính kỳ 10 thu tháng 11, T = 30/11, đã phát hành; phí đến 10/2026); kỳ 11 đã chốt và bỏ qua hợp đồng
     * (không có bản tính kỳ 11, chỉ số 25/11 chưa lên hóa đơn); biên bản trả phòng 30/11 đã khóa với chỉ số 5.475, 416.
     */
    private Room p201() throws Exception {
        Room room = active("P.201", true);
        notice(room.contract(), "2026-11-30");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.periodReading(p10, room.electricity(), room.contract(), 5_210, null, "2026-10-25");
        data.periodReading(p10, room.water(), room.contract(), 402, null, "2026-10-25");
        data.markIssued(data.periodReceivable(room.contract(), p10, "2026-11-01", "2026-11-30", 6_000_000,
                "2026-10-26", "2026-11-05"));
        data.feesChargedThrough(room.contract(), "2026-10");
        UUID p11 = data.closedPeriod(property, "2026-11", "2026-11-25");
        data.periodReading(p11, room.electricity(), room.contract(), 5_440, 230L, "2026-11-25");
        data.periodReading(p11, room.water(), room.contract(), 414, 12L, "2026-11-25");
        String handover = checkOut(room.contract(), "2026-11-30");
        moveOutReadings(handover, room.electricity(), 5_475, room.water(), 416);
        lock(handover);
        return room;
    }

    private ResultActions preview(UUID contract) throws Exception {
        return mvc.perform(get("/v1/contracts/" + contract + "/settlement").with(TestJwt.withRoles("STAFF")));
    }

    private ResultActions addLine(UUID contract, String body) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/settlement/lines").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions updateLine(String id, String body) throws Exception {
        return mvc.perform(put("/v1/settlement-lines/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions deleteLine(String id, long version) throws Exception {
        return mvc.perform(delete("/v1/settlement-lines/" + id).param("version", String.valueOf(version))
                .with(TestJwt.withRoles("STAFF")));
    }

    private static void expect(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status))
              .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
              .andExpect(jsonPath("$.code").value(code));
    }

    private String damage(UUID contract) throws Exception {
        String json = addLine(contract, """
                {"type":"DAMAGE","description":"Rèm cửa rách, theo biên bản trả phòng","amountVnd":350000}""")
           .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    // ---- Xem trước ----

    @Test void previewOfP201() throws Exception {
        Room p201 = p201();
        damage(p201.contract());

        // du-lieu-mau mục 7: điện kỳ 11 540.000 + đoạn cuối 70.000; nước 204.000 + 34.000; phí T11 300.000;
        // bồi thường rèm 350.000 → 1.498.000. Cọc 6.000.000. Không còn gì chặn.
        preview(p201.contract())
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.contractId").value(p201.contract().toString()))
           .andExpect(jsonPath("$.moveOutDate").value("2026-11-30"))
           .andExpect(jsonPath("$.closed").value(false))
           .andExpect(jsonPath("$.totalVnd").value(1_498_000))
           .andExpect(jsonPath("$.depositVnd").value(6_000_000))
           .andExpect(jsonPath("$.refundHint").isEmpty())
           .andExpect(jsonPath("$.blockers.length()").value(0))
           .andExpect(jsonPath("$.warnings.length()").value(0))
           .andExpect(jsonPath("$.lines.length()").value(8))
           .andExpect(jsonPath("$.lines[0].description").value("Điện kỳ 11/2026 bậc 1 (0–100)"))
           .andExpect(jsonPath("$.lines[3].description").value("Nước kỳ 11/2026"))
           .andExpect(jsonPath("$.lines[3].amountVnd").value(204_000))
           .andExpect(jsonPath("$.lines[4].description").value("Điện đến ngày trả 30/11/2026 bậc 1 (0–100)"))
           .andExpect(jsonPath("$.lines[4].quantity").value(35))
           .andExpect(jsonPath("$.lines[4].readingFrom").value(5_440))
           .andExpect(jsonPath("$.lines[4].readingTo").value(5_475))
           .andExpect(jsonPath("$.lines[4].periodFrom").value("2026-11-26"))
           .andExpect(jsonPath("$.lines[4].periodTo").value("2026-11-30"))
           .andExpect(jsonPath("$.lines[5].description").value("Nước đến ngày trả 30/11/2026"))
           .andExpect(jsonPath("$.lines[5].amountVnd").value(34_000))
           .andExpect(jsonPath("$.lines[6].description").value("Phí dịch vụ tháng 11/2026"))
           .andExpect(jsonPath("$.lines[6].amountVnd").value(300_000))
           .andExpect(jsonPath("$.lines[7].type").value("DAMAGE"))
           .andExpect(jsonPath("$.lines[7].amountVnd").value(350_000))
           .andExpect(jsonPath("$.manualLines.length()").value(1))
           .andExpect(jsonPath("$.manualLines[0].type").value("DAMAGE"))
           .andExpect(jsonPath("$.manualLines[0].description").value("Rèm cửa rách, theo biên bản trả phòng"))
           .andExpect(jsonPath("$.manualLines[0].version").value(0));
    }

    @Test void unbilledPeriodReadingAndMoveOutBillEachKwhOnce() throws Exception {
        // R5(b): lần đọc kỳ 11 chưa lên hóa đơn (kỳ 11 bỏ qua hợp đồng) và lần đọc trả phòng: kỳ 11 5.210 → 5.440
        // (230 kWh, 540.000) rồi đoạn cuối 5.440 → 5.475 (35 kWh, 70.000) = 610.000, không bao giờ 645.000 (đoạn cuối
        // từ 5.210) hay 1.150.000 (kỳ 11 tính hai lần).
        Room p201 = p201();
        String json = preview(p201.contract()).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();

        List<Map<String, Object>> electricity = JsonPath.read(json, "$.lines[?(@.type == 'ELECTRICITY')]");
        assertThat(electricity.stream().mapToLong(l -> ((Number) l.get("amountVnd")).longValue()).sum())
                .isEqualTo(610_000);
        assertThat(electricity).extracting(l -> ((Number) l.get("readingFrom")).longValue() + "→"
                + ((Number) l.get("readingTo")).longValue())
                .containsExactly("5210→5440", "5210→5440", "5210→5440", "5440→5475");
        List<Map<String, Object>> water = JsonPath.read(json, "$.lines[?(@.type == 'WATER')]");
        assertThat(water).extracting(l -> ((Number) l.get("quantity")).longValue()).containsExactly(12L, 2L);
    }

    @Test void unbilledReadingsOfSeveralClosedPeriodsEachCountOnce() throws Exception {
        // Không có bản tính kỳ nào: kỳ 10 (5.000 → 5.210, 210 kWh = 200.000 + 250.000 + 30.000) và kỳ 11 (230 kWh)
        // đều chưa lên hóa đơn; đoạn cuối bắt đầu từ lần đọc kỳ 11, không từ mốc nhận phòng.
        Room room = active("P.202", true);
        // Một lần PUT cho cả hai đồng hồ (PUT thay cả bộ).
        mvc.perform(put("/v1/contracts/" + room.contract() + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + room.electricity() + "\",\"value\":5000,\"readingDate\":"
                        + "\"2026-03-01\"},{\"meterId\":\"" + room.water() + "\",\"value\":390,\"readingDate\":"
                        + "\"2026-03-01\"}],\"version\":" + contractVersion(room.contract()) + "}"))
           .andExpect(status().isOk());
        notice(room.contract(), "2026-11-30");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.periodReading(p10, room.electricity(), room.contract(), 5_210, 210L, "2026-10-25");
        UUID p11 = data.closedPeriod(property, "2026-11", "2026-11-25");
        data.periodReading(p11, room.electricity(), room.contract(), 5_440, 230L, "2026-11-25");
        String handover = checkOut(room.contract(), "2026-11-30");
        moveOutReadings(handover, room.electricity(), 5_475, room.water(), 400);

        String json = preview(room.contract()).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString();
        List<Map<String, Object>> electricity = JsonPath.read(json, "$.lines[?(@.type == 'ELECTRICITY')]");
        assertThat(electricity).extracting(l -> (String) l.get("description")).containsExactly(
                "Điện kỳ 10/2026 bậc 1 (0–100)", "Điện kỳ 10/2026 bậc 2 (101–200)", "Điện kỳ 10/2026 bậc 3 (trên 200)",
                "Điện kỳ 11/2026 bậc 1 (0–100)", "Điện kỳ 11/2026 bậc 2 (101–200)", "Điện kỳ 11/2026 bậc 3 (trên 200)",
                "Điện đến ngày trả 30/11/2026 bậc 1 (0–100)");
        assertThat(electricity.stream().mapToLong(l -> ((Number) l.get("quantity")).longValue()).sum())
                .isEqualTo(5_475 - 5_000);
        assertThat(electricity.stream().mapToLong(l -> ((Number) l.get("amountVnd")).longValue()).sum())
                .isEqualTo(480_000 + 540_000 + 70_000);
        // Nước không có lần đọc kỳ: đoạn cuối từ mốc nhận phòng 390 → 400.
        List<Map<String, Object>> water = JsonPath.read(json, "$.lines[?(@.type == 'WATER')]");
        assertThat(water).extracting(l -> ((Number) l.get("readingFrom")).longValue()).containsExactly(390L);
        assertThat(water).extracting(l -> (String) l.get("periodFrom")).containsExactly("2026-03-02");
    }

    @Test void previewShowsRefundHint() throws Exception {
        // Q-24: đã thu đến 31/12 (bản tính kỳ 11 đã phát hành), ra 10/12: không dòng thuê, chỉ phí T12 10/31 = 96.774;
        // gợi ý 21 ngày theo giá trên dòng đã lưu = 6.000.000 × 21 ÷ 31 = 4.064.516. Phòng không có đồng hồ.
        Room room = active("P.203", false);
        notice(room.contract(), "2026-12-10");
        UUID p11 = data.closedPeriod(property, "2026-11", "2026-11-25");
        data.markIssued(data.periodReceivable(room.contract(), p11, "2026-12-01", "2026-12-31", 6_000_000,
                "2026-11-26", "2026-12-05"));
        data.feesChargedThrough(room.contract(), "2026-11");

        preview(room.contract())
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.lines.length()").value(1))
           .andExpect(jsonPath("$.lines[0].description").value("Phí dịch vụ tháng 12/2026 (10/31 ngày)"))
           .andExpect(jsonPath("$.totalVnd").value(96_774))
           .andExpect(jsonPath("$.refundHint.paidThrough").value("2026-12-31"))
           .andExpect(jsonPath("$.refundHint.unusedDays").value(21))
           .andExpect(jsonPath("$.refundHint.suggestedRefundVnd").value(4_064_516))
           .andExpect(jsonPath("$.blockers.length()").value(1))
           .andExpect(jsonPath("$.blockers[0].code").value("HANDOVER_NOT_LOCKED"));

        // Người vận hành nhận gợi ý: dòng hoàn (âm, có lý do); tổng âm được.
        addLine(room.contract(), """
                {"type":"REFUND","description":"Hoàn 21 ngày chưa ở","amountVnd":-4064516,
                 "reason":"Khách ra sớm, chủ nhà đồng ý hoàn"}""").andExpect(status().isCreated());
        preview(room.contract())
           .andExpect(jsonPath("$.totalVnd").value(96_774 - 4_064_516))
           .andExpect(jsonPath("$.refundHint.suggestedRefundVnd").value(4_064_516));
    }

    @Test void blockersListMissingHandoverReadingAndUnissuedReceivable() throws Exception {
        Room room = active("P.204", true);
        data.moveIn(room.contract(), room.electricity(), 3_000, "2026-03-01");
        notice(room.contract(), "2026-12-10");
        // Kỳ 11 đã chốt, bản tính kỳ 11 chưa phát hành (Q-29).
        UUID p11 = data.closedPeriod(property, "2026-11", "2026-11-25");
        data.periodReading(p11, room.electricity(), room.contract(), 3_100, 100L, "2026-11-25");
        UUID r11 = data.periodReceivable(room.contract(), p11, "2026-12-01", "2026-12-31", 6_000_000,
                "2026-11-26", "2026-12-05");
        // Kỳ 12 đang mở đã có chỉ số của hợp đồng ngày 03/12, không sau ngày ra 10/12.
        UUID p12 = UUID.randomUUID();
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, version,
                                            created_at, created_by, updated_at, updated_by)
                values (?, ?, '2026-12', date '2026-12-25', 'OPEN', 0, now(), 't', now(), 't')""", p12, property);
        data.periodReading(p12, room.electricity(), room.contract(), 3_120, 20L, "2026-12-03");

        preview(room.contract())
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains("HANDOVER_NOT_LOCKED",
                   "MOVE_OUT_READING_MISSING", "PERIOD_RECEIVABLE_NOT_ISSUED", "OPEN_PERIOD_HAS_READING")))
           .andExpect(jsonPath("$.blockers[1].message").value("Thiếu chỉ số trả phòng của đồng hồ: điện ELECTRICITY, "
                   + "nước WATER"))
           .andExpect(jsonPath("$.blockers[3].message").value(org.hamcrest.Matchers.containsString("12/2026")));

        // Biên bản nháp vẫn chặn; phát hành bản tính kỳ 11 thì hết chặn đó.
        checkOut(room.contract(), "2026-12-04");
        data.markIssued(r11);
        preview(room.contract())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains("HANDOVER_NOT_LOCKED",
                   "MOVE_OUT_READING_MISSING", "OPEN_PERIOD_HAS_READING")));
        // Bản tính kỳ đã hủy (rỗng) ở lần tính mới chưa phát hành: không chặn.
        jdbc.update("update receivable set voided = true, calc_no = 2 where id = ?", r11);
        preview(room.contract())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains("HANDOVER_NOT_LOCKED",
                   "MOVE_OUT_READING_MISSING", "OPEN_PERIOD_HAS_READING")));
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

    /**
     * Mọi lần đọc của hợp đồng ở kỳ đang mở chặn, bất kể ngày đọc (đợt sửa sau rà soát toàn nhánh, I3): lần đọc sau
     * ngày ra mà lọt qua thì khi kỳ đó chốt, tính lại quyết toán đếm nó lần nữa.
     */
    @Test void anyOpenPeriodReadingOfTheContractBlocks() throws Exception {
        Room p201 = p201();
        UUID p12 = openPeriod("2026-12", "2026-12-25");
        UUID reading = data.periodReading(p12, p201.electricity(), p201.contract(), 5_480, 40L, "2026-12-01");
        // Đọc ngày X + 1: chặn.
        preview(p201.contract())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains("OPEN_PERIOD_HAS_READING")))
           .andExpect(jsonPath("$.blockers[0].message").value(org.hamcrest.Matchers.containsString("12/2026")));
        // Đọc đúng ngày X: chặn.
        jdbc.update("update meter_reading set reading_date = '2026-11-30' where id = ?", reading);
        preview(p201.contract())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains("OPEN_PERIOD_HAS_READING")));
        // Kỳ mở không có lần đọc nào của hợp đồng: không chặn.
        jdbc.update("delete from meter_reading where id = ?", reading);
        preview(p201.contract()).andExpect(jsonPath("$.blockers.length()").value(0));
    }

    @Test void previewIncludesOneOffOfOpenPeriod() throws Exception {
        Room room = active("P.207", false);
        UUID p11 = openPeriod("2026-11", "2026-11-25");
        addOneOff(room.contract(), "Thay bóng đèn", 50_000);
        notice(room.contract(), "2026-11-30");
        UUID p10 = data.closedPeriod(property, "2026-10", "2026-10-25");
        data.markIssued(data.periodReceivable(room.contract(), p10, "2026-11-01", "2026-11-30", 6_000_000,
                "2026-10-26", "2026-11-05"));
        data.feesChargedThrough(room.contract(), "2026-11");
        assertThat(p11).isNotNull();

        preview(room.contract())
           .andExpect(jsonPath("$.lines.length()").value(1))
           .andExpect(jsonPath("$.lines[0].type").value("ONE_OFF"))
           .andExpect(jsonPath("$.lines[0].description").value("Thay bóng đèn"))
           .andExpect(jsonPath("$.totalVnd").value(50_000));
    }

    private void addOneOff(UUID contract, String description, long amount) throws Exception {
        mvc.perform(post("/v1/contracts/" + contract + "/one-off-charges").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"ONE_OFF\",\"description\":\"" + description + "\",\"amountVnd\":" + amount + "}"))
           .andExpect(status().isCreated());
    }

    @Test void handoverItemOfAnotherContractIs400() throws Exception {
        Room mine = active("P.208", false);
        Room other = active("P.209", false);
        notice(mine.contract(), "2026-12-10");
        notice(other.contract(), "2026-12-10");
        String handover = checkOut(other.contract(), "2026-12-04");
        UUID item = UUID.randomUUID();
        jdbc.update("""
                insert into handover_item (id, handover_id, position, name, quantity, created_at, created_by,
                                           updated_at, updated_by)
                values (?, ?::uuid, 0, 'Rèm cửa', 1, now(), 't', now(), 't')""", item, handover);
        expect(addLine(mine.contract(), """
                {"type":"DAMAGE","description":"Rèm cửa","amountVnd":1000,"handoverItemId":"%s"}"""
                .formatted(item)), 400, "SETTLEMENT_LINE_INVALID");
    }

    @Test void amountIsBounded() throws Exception {
        Room room = active("P.210", false);
        notice(room.contract(), "2026-12-10");
        expect(addLine(room.contract(), """
                {"type":"DAMAGE","description":"Rèm cửa","amountVnd":1000000000001}"""), 400, "VALIDATION_FAILED");
        expect(addLine(room.contract(), """
                {"type":"REFUND","description":"Hoàn","amountVnd":-1000000000001,"reason":"x"}"""),
                400, "VALIDATION_FAILED");
    }

    /** R5(a) qua API: hai dòng tiền thuê đã lưu trong cùng tháng 12 (giá đổi giữa tháng), gợi ý theo giá từng dòng. */
    @Test void refundHintUsesEachStoredRentLine() throws Exception {
        Room room = active("P.211", false);
        notice(room.contract(), "2026-12-20");
        UUID p11 = data.closedPeriod(property, "2026-11", "2026-11-25");
        UUID r11 = data.periodReceivable(room.contract(), p11, "2026-12-01", "2026-12-15", 6_000_000,
                "2026-11-26", "2026-12-05");
        jdbc.update("""
                insert into receivable_line (id, receivable_id, contract_id, position, type, description, quantity,
                                             unit_price_vnd, amount_vnd, period_from, period_to,
                                             created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 1, 'RENT', 'Tiền thuê', 1, 6300000, 3251613, date '2026-12-16', date '2026-12-31',
                        now(), 't', now(), 't')""", UUID.randomUUID(), r11, room.contract());
        data.markIssued(r11);
        data.feesChargedThrough(room.contract(), "2026-12");

        // 21–31/12: 11 ngày theo giá 6.300.000 của dòng thứ hai = 2.235.484.
        preview(room.contract())
           .andExpect(jsonPath("$.refundHint.paidThrough").value("2026-12-31"))
           .andExpect(jsonPath("$.refundHint.unusedDays").value(11))
           .andExpect(jsonPath("$.refundHint.suggestedRefundVnd").value(2_235_484));
    }

    /** R6: chuỗi chỉ số đứt, chỉ số trả phòng thấp hơn mốc, thiếu giá tại ngày ra: điều kiện chặn, không lỗi 4xx/5xx. */
    @Test void readingProblemsAreBlockers() throws Exception {
        Room p201 = p201();
        UUID p12 = data.closedPeriod(property, "2026-12", "2026-11-29");
        UUID odd = data.periodReading(p12, p201.electricity(), p201.contract(), 5_450, null, "2026-11-29");
        preview(p201.contract())
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains("READING_CHAIN_BROKEN")))
           .andExpect(jsonPath("$.lines.length()").value(0))
           .andExpect(jsonPath("$.totalVnd").value(0));
        jdbc.update("delete from meter_reading where id = ?", odd);

        jdbc.update("update meter_reading set value = 5400 where meter_id = ? and kind = 'MOVE_OUT'",
                p201.electricity());
        preview(p201.contract())
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains("READING_ORDER_INVALID")));
        jdbc.update("update meter_reading set value = 5475 where meter_id = ? and kind = 'MOVE_OUT'",
                p201.electricity());

        jdbc.update("update fee_item set ended_on = '2026-11-28' where property_id = ? and meter_type = 'WATER'",
                property);
        preview(p201.contract())
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.blockers[*].code").value(org.hamcrest.Matchers.contains(
                   "RATE_MISSING_AT_MOVE_OUT")));
    }

    @Test void previewWritesNothing() throws Exception {
        Room p201 = p201();
        damage(p201.contract());
        jdbc.update("delete from outbox_event");
        long version = contractVersion(p201.contract());
        String receivables = jdbc.queryForObject("select string_agg(id::text || ':' || calc_no || ':' || total_vnd "
                + "|| ':' || updated_at, ',' order by id) from receivable", String.class);
        String lines = jdbc.queryForObject("select string_agg(id::text || ':' || version || ':' || updated_at, ',' "
                + "order by id) from settlement_line", String.class);
        String state = jdbc.queryForObject("select fees_charged_through from contract_billing_state "
                + "where contract_id = ?", String.class, p201.contract());

        preview(p201.contract()).andExpect(status().isOk());
        preview(p201.contract()).andExpect(status().isOk());

        assertThat(contractVersion(p201.contract())).isEqualTo(version);
        assertThat(jdbc.queryForObject("select string_agg(id::text || ':' || calc_no || ':' || total_vnd || ':' "
                + "|| updated_at, ',' order by id) from receivable", String.class)).isEqualTo(receivables);
        assertThat(jdbc.queryForObject("select string_agg(id::text || ':' || version || ':' || updated_at, ',' "
                + "order by id) from settlement_line", String.class)).isEqualTo(lines);
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state "
                + "where contract_id = ?", String.class, p201.contract())).isEqualTo(state);
        assertThat(data.count("select count(*) from receivable where kind = 'SETTLEMENT'")).isZero();
        assertThat(data.count("select count(*) from outbox_event")).isZero();
    }

    @Test void previewOnActiveContractIs409() throws Exception {
        Room room = active("P.205", false);
        expect(preview(room.contract()), 409, "CONTRACT_NOT_NOTICE_GIVEN");
        expect(addLine(room.contract(), """
                {"type":"DAMAGE","description":"Rèm cửa","amountVnd":350000}"""), 409, "CONTRACT_NOT_NOTICE_GIVEN");
        expect(preview(UUID.randomUUID()), 404, "CONTRACT_NOT_FOUND");
        expect(addLine(UUID.randomUUID(), """
                {"type":"DAMAGE","description":"Rèm cửa","amountVnd":350000}"""), 404, "CONTRACT_NOT_FOUND");
    }

    // ---- Dòng nhập tay ----

    @Test void manualLineRules() throws Exception {
        Room room = active("P.206", false);
        notice(room.contract(), "2026-12-10");
        UUID c = room.contract();
        long version = contractVersion(c);
        jdbc.update("delete from outbox_event");

        // Dấu theo loại, lý do bắt buộc trừ DAMAGE: 400 SETTLEMENT_LINE_INVALID, không ghi gì.
        expect(addLine(c, """
                {"type":"REFUND","description":"Hoàn tiền thuê","amountVnd":100000,"reason":"Ra sớm"}"""),
                400, "SETTLEMENT_LINE_INVALID");
        expect(addLine(c, """
                {"type":"REFUND","description":"Hoàn tiền thuê","amountVnd":-100000}"""), 400, "SETTLEMENT_LINE_INVALID");
        expect(addLine(c, """
                {"type":"PENALTY","description":"Phạt trả sớm","amountVnd":500000,"reason":"  "}"""),
                400, "SETTLEMENT_LINE_INVALID");
        expect(addLine(c, """
                {"type":"PENALTY","description":"Phạt trả sớm","amountVnd":-500000,"reason":"Điều 5"}"""),
                400, "SETTLEMENT_LINE_INVALID");
        expect(addLine(c, """
                {"type":"DAMAGE","description":"Rèm cửa","amountVnd":-350000}"""), 400, "SETTLEMENT_LINE_INVALID");
        expect(addLine(c, """
                {"type":"ADJUSTMENT","description":"Giảm trừ","amountVnd":0,"reason":"Thiện chí"}"""),
                400, "SETTLEMENT_LINE_INVALID");
        expect(addLine(c, """
                {"type":"ONE_OFF","description":"Loại lạ","amountVnd":1000,"reason":"x"}"""),
                400, "SETTLEMENT_LINE_INVALID");
        expect(addLine(c, """
                {"type":"DAMAGE","description":"Rèm cửa","amountVnd":1000,"handoverItemId":"%s"}"""
                .formatted(UUID.randomUUID())), 400, "SETTLEMENT_LINE_INVALID");
        // Thiếu trường: kiểm đầu vào chung.
        expect(addLine(c, """
                {"type":"DAMAGE","description":" ","amountVnd":1000}"""), 400, "VALIDATION_FAILED");
        expect(addLine(c, """
                {"type":"DAMAGE","description":"Rèm cửa"}"""), 400, "VALIDATION_FAILED");
        assertThat(data.count("select count(*) from settlement_line")).isZero();

        // Đúng: giữ thứ tự nhập, cắt khoảng trắng; bồi thường gắn hạng mục của biên bản trả phòng.
        String handover = checkOut(c, "2026-12-04");
        UUID item = UUID.randomUUID();
        jdbc.update("""
                insert into handover_item (id, handover_id, position, name, quantity, created_at, created_by,
                                           updated_at, updated_by)
                values (?, ?::uuid, 0, 'Rèm cửa', 1, now(), 't', now(), 't')""", item, handover);
        String damage = JsonPath.read(addLine(c, """
                {"type":"DAMAGE","description":"  Rèm cửa rách  ","amountVnd":350000,"handoverItemId":"%s"}"""
                .formatted(item)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.description").value("Rèm cửa rách"))
                .andExpect(jsonPath("$.handoverItemId").value(item.toString()))
                .andExpect(jsonPath("$.reason").isEmpty())
                .andExpect(jsonPath("$.version").value(0))
                .andReturn().getResponse().getContentAsString(), "$.id");
        String refund = JsonPath.read(addLine(c, """
                {"type":"REFUND","description":"Hoàn 5 ngày","amountVnd":-967742,"reason":" Ra sớm "}""")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.reason").value("Ra sớm"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        addLine(c, """
                {"type":"ADJUSTMENT","description":"Giảm trừ thiện chí","amountVnd":-20000,"reason":"Khách quen"}""")
           .andExpect(status().isCreated());
        preview(c).andExpect(jsonPath("$.manualLines[*].type").value(org.hamcrest.Matchers.contains("DAMAGE",
                "REFUND", "ADJUSTMENT")));

        // Sửa: phiên bản tăng một; gửi lại như cũ không ghi; phiên bản lệch 409; sai dấu 400.
        updateLine(refund, """
                {"type":"REFUND","description":"Hoàn 4 ngày","amountVnd":-774194,"reason":"Ra sớm","version":0}""")
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.amountVnd").value(-774_194));
        updateLine(refund, """
                {"type":"REFUND","description":"Hoàn 4 ngày","amountVnd":-774194,"reason":"Ra sớm","version":1}""")
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        expect(updateLine(refund, """
                {"type":"REFUND","description":"Hoàn","amountVnd":-1,"reason":"Ra sớm","version":0}"""),
                409, "CONCURRENT_UPDATE");
        expect(updateLine(refund, """
                {"type":"REFUND","description":"Hoàn","amountVnd":1,"reason":"Ra sớm","version":1}"""),
                400, "SETTLEMENT_LINE_INVALID");
        expect(updateLine(refund, """
                {"type":"REFUND","description":"Hoàn","amountVnd":-1,"reason":"Ra sớm"}"""), 400, "VALIDATION_FAILED");
        expect(updateLine(UUID.randomUUID().toString(), """
                {"type":"REFUND","description":"Hoàn","amountVnd":-1,"reason":"Ra sớm","version":0}"""),
                404, "SETTLEMENT_LINE_NOT_FOUND");

        // Xóa: phiên bản lệch 409; đúng thì 204; không có 404.
        expect(deleteLine(damage, 3), 409, "CONCURRENT_UPDATE");
        deleteLine(damage, 0).andExpect(status().isNoContent());
        expect(deleteLine(damage, 0), 404, "SETTLEMENT_LINE_NOT_FOUND");
        preview(c).andExpect(jsonPath("$.manualLines[*].type").value(org.hamcrest.Matchers.contains("REFUND",
                "ADJUSTMENT")));

        // Dòng nhập tay không đổi dòng hợp đồng, không phát sự kiện nào.
        assertThat(contractVersion(c)).isEqualTo(version);
        assertThat(data.count("select count(*) from outbox_event")).isZero();

        // Ràng buộc của bảng lặp lại quy tắc dấu theo loại (chỗ dựa cuối).
        assertThatThrownBy(() -> jdbc.update("""
                insert into settlement_line (id, contract_id, position, type, description, amount_vnd, reason, version,
                                             created_at, created_by, updated_at, updated_by)
                values (?, ?, 99, 'REFUND', 'x', 1000, 'y', 0, now(), 't', now(), 't')""", UUID.randomUUID(), c))
                .isInstanceOf(DataIntegrityViolationException.class)
                .satisfies(e -> assertThat(Constraints.nameOf(e)).isEqualTo(Constraints.SETTLEMENT_LINE_SIGN));

        // Quyền: khách thuê, chủ nhà xem doanh thu không được.
        mvc.perform(get("/v1/contracts/" + c + "/settlement").with(TestJwt.withRoles("TENANT")))
           .andExpect(status().isForbidden());
        mvc.perform(post("/v1/contracts/" + c + "/settlement/lines").with(TestJwt.withRoles("OWNER_VIEWER"))
                .contentType(APPLICATION_JSON).content("{\"type\":\"DAMAGE\",\"description\":\"x\",\"amountVnd\":1}"))
           .andExpect(status().isForbidden());
    }

    @Test void linesCannotChangeAfterClose() throws Exception {
        Room p201 = p201();
        String line = damage(p201.contract());
        // Quyết toán đã chốt (việc 7 sẽ ghi): bản tính SETTLEMENT chèn bằng SQL, một dòng.
        UUID settlement = UUID.randomUUID();
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, schedule_kind, due_day, rent_timing, issue_day, total_vnd,
                                        created_at, created_by, updated_at, updated_by)
                values (?, ?, 'SETTLEMENT', null, 1, '2026-12-04', '2026-12-04', true, 'FIXED_DAY', 5, 'PREPAID', 26,
                        1498000, now(), 't', now(), 't')""", settlement, p201.contract());
        jdbc.update("""
                insert into receivable_line (id, receivable_id, contract_id, position, type, description, quantity,
                                             unit_price_vnd, amount_vnd, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 0, 'DAMAGE', 'Rèm cửa rách', 1, 1498000, 1498000, now(), 't', now(), 't')""",
                UUID.randomUUID(), settlement, p201.contract());

        expect(addLine(p201.contract(), """
                {"type":"DAMAGE","description":"Thêm","amountVnd":1000}"""), 409, "SETTLEMENT_CLOSED");
        expect(updateLine(line, """
                {"type":"DAMAGE","description":"Sửa","amountVnd":1000,"version":0}"""), 409, "SETTLEMENT_CLOSED");
        expect(deleteLine(line, 0), 409, "SETTLEMENT_CLOSED");
        assertThat(data.count("select count(*) from settlement_line")).isEqualTo(1);

        // Xem: trả bản tính đã lưu, không tính lại.
        preview(p201.contract())
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.closed").value(true))
           .andExpect(jsonPath("$.receivableId").value(settlement.toString()))
           .andExpect(jsonPath("$.totalVnd").value(1_498_000))
           .andExpect(jsonPath("$.lines.length()").value(1))
           .andExpect(jsonPath("$.lines[0].description").value("Rèm cửa rách"))
           .andExpect(jsonPath("$.blockers.length()").value(0))
           .andExpect(jsonPath("$.warnings.length()").value(0))
           .andExpect(jsonPath("$.manualLines.length()").value(1));
    }
}
