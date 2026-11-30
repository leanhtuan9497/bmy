package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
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
import vn.bmy.leasing.controller.PeriodTestData;

/**
 * Tự tính lại trong cùng giao dịch với thay đổi (8.2 "Sửa sai"; Q-20, Q-21, Q-30, Q-39): bản tính chưa phát hành được
 * tính lại, bản đã phát hành không bị đụng mà được trả trong {@code affectedReceivables} và đánh dấu "cần tính lại";
 * sửa chỉ số kỳ đã chốt đánh dấu bản tính kỳ sau. Hôm nay là 25/11/2026. Dữ liệu: P.203 dựng qua API
 * ({@link PeriodTestData#p203History}); hóa đơn đầu và bản tính kỳ 10 đã phát hành, bản tính kỳ 11 chưa.
 */
@AutoConfigureMockMvc
@Import(PeriodCloseSampleDataTest.FixedClock.class)
class AutoRecalculationTest extends IntegrationTestBase {

    static final String PER_HEAD = """
            {"name":"Vệ sinh","kind":"PER_HEAD","rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":20000}}""";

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

    private PeriodTestData.P203 history() throws Exception {
        return data.p203History(List.of(), contract -> { });
    }

    private long events(String routingKey) {
        return data.count("select count(*) from outbox_event where routing_key = ?", routingKey);
    }

    private int calcNo(UUID receivable) {
        return jdbc.queryForObject("select calc_no from receivable where id = ?", Integer.class, receivable);
    }

    private long total(UUID receivable) {
        return data.count("select total_vnd from receivable where id = ?", receivable);
    }

    private boolean needsRecalc(UUID receivable) {
        return jdbc.queryForObject("select needs_recalc from receivable where id = ?", Boolean.class, receivable);
    }

    private long contractVersion(UUID contract) {
        return data.count("select version from contract where id = ?", contract);
    }

    private long amountOf(UUID receivable, String type) {
        return data.count("select coalesce(sum(amount_vnd), 0) from receivable_line where receivable_id = ? "
                + "and type = ?", receivable, type);
    }

    private ResultActions putReading(UUID period, UUID meter, long value, long version, String role)
            throws Exception {
        return mvc.perform(put("/v1/periods/" + period + "/readings/" + meter).with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON)
                .content("{\"value\":" + value + ",\"readingDate\":\"2026-11-25\",\"version\":" + version + "}"));
    }

    private long readingVersion(UUID period, UUID meter) {
        return data.count("select version from meter_reading where period_id = ? and meter_id = ?", period, meter);
    }

    private ResultActions addRentPeriod(UUID contract, String from, long rent) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/rent-periods").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"effectiveFrom\":\"" + from + "\",\"rentVnd\":" + rent
                        + ",\"version\":" + contractVersion(contract) + "}"));
    }

    private ResultActions putOccupants(UUID contract, String occupants) throws Exception {
        return mvc.perform(put("/v1/contracts/" + contract + "/occupants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"occupants\":" + occupants + ",\"version\":" + contractVersion(contract) + "}"));
    }

    @Test void correctingReadingRecalculatesUnissuedAndFlagsNextPeriod() throws Exception {
        PeriodTestData.P203 h = history();
        assertThat(amountOf(h.r11(), "ELECTRICITY")).isEqualTo(312_500);
        // Kỳ 12 đã chốt và đã có bản tính (chèn thẳng: ngày đọc 25/12 chưa tới với đồng hồ của test).
        UUID p12 = data.closedPeriod(h.propertyId(), "2026-12", "2026-12-25");
        UUID p12Reading = data.periodReading(p12, h.electricity(), h.contractId(), 4400, 73L, "2026-12-25");
        UUID r12 = data.periodReceivable(h.contractId(), p12, "2027-01-01", "2027-01-31", 6_000_000, "2026-12-26",
                "2027-01-05");
        jdbc.update("update receivable set rent_through_before = '2026-12-31', fees_through_before = '2026-11' "
                + "where id = ?", r12);
        jdbc.update("delete from outbox_event");

        // Sửa chỉ số kỳ 11 của P.203 từ 4.327 xuống 4.317 (kỳ đã chốt, bản tính kỳ 11 chưa phát hành).
        putReading(h.p11(), h.electricity(), 4317, readingVersion(h.p11(), h.electricity()), "STAFF")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.value").value(4317))
           .andExpect(jsonPath("$.reading.usage").value(135));

        // Bản tính kỳ 11: điện 135 kWh = 100 × 2.000 + 35 × 2.500 = 287.500; lần tính 2; một sự kiện.
        assertThat(amountOf(h.r11(), "ELECTRICITY")).isEqualTo(287_500);
        assertThat(calcNo(h.r11())).isEqualTo(2);
        assertThat(total(h.r11())).isEqualTo(6_799_500 - 25_000);
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'receivableId' from outbox_event "
                + "where routing_key = ?", String.class, RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(h.r11().toString());
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isZero();

        // Kỳ 12: lượng dùng tính lại theo mốc mới (4.400 − 4.317 = 83); bản tính chỉ được đánh dấu, không sự kiện.
        assertThat(data.count("select usage from meter_reading where id = ?", p12Reading)).isEqualTo(83);
        assertThat(needsRecalc(r12)).isTrue();
        assertThat(calcNo(r12)).isEqualTo(1);
        assertThat(needsRecalc(h.r11())).isFalse();
        mvc.perform(get("/v1/periods/" + p12 + "/receivables").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].receivableId").value(r12.toString()))
           .andExpect(jsonPath("$[0].needsRecalc").value(true))
           .andExpect(jsonPath("$[0].calcNo").value(1));

        // Tính lại bản tính kỳ 12: cờ tắt.
        mvc.perform(post("/v1/receivables/" + r12 + "/recalculate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.needsRecalc").value(false))
           .andExpect(jsonPath("$.calcNo").value(2));
        assertThat(needsRecalc(r12)).isFalse();
    }

    @Test void staffCannotCorrectReadingUnderIssuedReceivable() throws Exception {
        PeriodTestData.P203 h = history();
        data.markIssued(h.r11());
        long total = total(h.r11());
        jdbc.update("delete from outbox_event");
        long version = readingVersion(h.p11(), h.electricity());

        putReading(h.p11(), h.electricity(), 4317, version, "STAFF")
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(data.count("select value from meter_reading where period_id = ? and meter_id = ?", h.p11(),
                h.electricity())).isEqualTo(4327);

        // Quản trị sửa được; bản tính đã phát hành không bị đụng, chỉ bị đánh dấu cần tính lại.
        putReading(h.p11(), h.electricity(), 4317, version, "ADMIN").andExpect(status().isOk());
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(total(h.r11())).isEqualTo(total);
        assertThat(needsRecalc(h.r11())).isTrue();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();

        // Kỳ đã chốt chỉ sửa được chỉ số đã có, không nhập mới.
        jdbc.update("delete from meter_reading where period_id = ? and meter_id = ?", h.p11(), h.water());
        mvc.perform(put("/v1/periods/" + h.p11() + "/readings/" + h.water()).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"value\":329,\"readingDate\":\"2026-11-25\"}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_CLOSED"));
    }

    @Test void moveInCorrectionFollowsIssuedRule() throws Exception {
        PeriodTestData.P203 h = history();
        jdbc.update("delete from outbox_event");
        String body = "{\"readings\":[{\"meterId\":\"" + h.electricity() + "\",\"value\":3990,\"readingDate\":"
                + "\"2026-05-01\"},{\"meterId\":\"" + h.water() + "\",\"value\":300,\"readingDate\":\"2026-05-01\"}],"
                + "\"version\":" + contractVersion(h.contractId()) + "}";

        // Lần đọc nhận phòng là mốc của kỳ 10, mà bản tính kỳ 10 đã phát hành: nhân viên không sửa được.
        mvc.perform(put("/v1/contracts/" + h.contractId() + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(put("/v1/contracts/" + h.contractId() + "/move-in-readings").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body))
           .andExpect(status().isOk());
        assertThat(data.count("select usage from meter_reading where period_id = ? and meter_id = ?", h.p10(),
                h.electricity())).isEqualTo(192);
        assertThat(needsRecalc(h.r10())).isTrue();
        assertThat(calcNo(h.r10())).isEqualTo(1);
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(needsRecalc(h.r11())).isFalse();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    @Test void retroactiveRentPeriodRecalculatesUnissuedReceivables() throws Exception {
        PeriodTestData.P203 h = history();
        long r10Total = total(h.r10());
        jdbc.update("delete from outbox_event");

        // Giá mới từ 01/11: tháng 11 nằm trong bản tính kỳ 10 (đã phát hành), tháng 12 trong bản tính kỳ 11 (chưa).
        addRentPeriod(h.contractId(), "2026-11-01", 6_500_000)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.affectedReceivables.length()").value(1))
           .andExpect(jsonPath("$.affectedReceivables[0].receivableId").value(h.r10().toString()))
           .andExpect(jsonPath("$.affectedReceivables[0].kind").value("PERIOD"));

        assertThat(calcNo(h.r11())).isEqualTo(2);
        assertThat(amountOf(h.r11(), "RENT")).isEqualTo(6_500_000);
        assertThat(total(h.r11())).isEqualTo(6_799_500 + 500_000);
        assertThat(calcNo(h.r10())).isEqualTo(1);
        assertThat(total(h.r10())).isEqualTo(r10Total);
        assertThat(needsRecalc(h.r10())).isTrue();
        assertThat(calcNo(h.first())).isEqualTo(1);
        assertThat(needsRecalc(h.first())).isFalse();
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(1);
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(1);
    }

    @Test void issuedReceivableIsNotTouchedByAutoRecalc() throws Exception {
        PeriodTestData.P203 h = history();
        data.markIssued(h.r11());
        long total = total(h.r11());
        List<String> lines = jdbc.queryForList("select id::text from receivable_line where receivable_id = ? "
                + "order by position", String.class, h.r11());
        jdbc.update("delete from outbox_event");

        addRentPeriod(h.contractId(), "2026-12-01", 6_500_000)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.affectedReceivables.length()").value(1))
           .andExpect(jsonPath("$.affectedReceivables[0].receivableId").value(h.r11().toString()))
           .andExpect(jsonPath("$.affectedReceivables[0].calcNo").value(1))
           .andExpect(jsonPath("$.affectedReceivables[0].totalVnd").value(total));
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(total(h.r11())).isEqualTo(total);
        assertThat(jdbc.queryForList("select id::text from receivable_line where receivable_id = ? order by position",
                String.class, h.r11())).isEqualTo(lines);
        assertThat(needsRecalc(h.r11())).isTrue();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(1);
    }

    @Test void oneOffEditedInClosedPeriodRecalculates() throws Exception {
        String[] charge = new String[1];
        PeriodTestData.P203 h = data.p203History(List.of(), contract -> charge[0] = JsonPath.read(mvc.perform(
                post("/v1/contracts/" + contract + "/one-off-charges").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"kind\":\"ONE_OFF\",\"description\":\"Thay bản lề tủ, lỗi do khách\","
                                + "\"amountVnd\":120000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id"));
        assertThat(amountOf(h.r11(), "ONE_OFF")).isEqualTo(120_000);
        jdbc.update("delete from outbox_event");

        // Kỳ 11 đã chốt: sửa khoản phát sinh của nó được (bản tính chưa phát hành) và bản tính tự tính lại.
        mvc.perform(put("/v1/one-off-charges/" + charge[0]).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"ONE_OFF\",\"description\":\"Thay bản lề tủ, lỗi do khách\",\"amountVnd\":150000,"
                        + "\"version\":0}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.amountVnd").value(150_000));
        assertThat(calcNo(h.r11())).isEqualTo(2);
        assertThat(amountOf(h.r11(), "ONE_OFF")).isEqualTo(150_000);
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(1);

        mvc.perform(delete("/v1/one-off-charges/" + charge[0]).with(TestJwt.withRoles("STAFF")).param("version", "1"))
           .andExpect(status().isNoContent());
        assertThat(calcNo(h.r11())).isEqualTo(3);
        assertThat(amountOf(h.r11(), "ONE_OFF")).isZero();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(2);

        // Thêm mới vẫn vào kỳ đang mở; cơ sở không còn kỳ mở thì 409 như trước.
        mvc.perform(post("/v1/contracts/" + h.contractId() + "/one-off-charges").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"ONE_OFF\",\"description\":\"Thay khóa\",\"amountVnd\":90000}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("NO_OPEN_PERIOD"));
    }

    @Test void occupantChangeRecalculatesPerHeadFee() throws Exception {
        PeriodTestData.P203 h = data.p203History(List.of(PER_HEAD), contract -> { });
        assertThat(amountOf(h.r11(), "PER_HEAD_FEE")).isEqualTo(20_000);
        long total = total(h.r11());
        jdbc.update("delete from outbox_event");

        putOccupants(h.contractId(), "[{\"fullName\":\"Hoàng Văn Nam\"}]")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.occupants.length()").value(1))
           .andExpect(jsonPath("$.affectedReceivables.length()").value(1))
           .andExpect(jsonPath("$.affectedReceivables[0].receivableId").value(h.r10().toString()));
        assertThat(calcNo(h.r11())).isEqualTo(2);
        assertThat(amountOf(h.r11(), "PER_HEAD_FEE")).isEqualTo(40_000);
        assertThat(total(h.r11())).isEqualTo(total + 20_000);
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(1);
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(1);
    }

    @Test void changeThatDoesNotAffectAmountsPublishesNoReceivableEvent() throws Exception {
        PeriodTestData.P203 h = history();
        jdbc.update("delete from outbox_event");

        mvc.perform(post("/v1/contracts/" + h.contractId() + "/extend").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"newEndDate\":\"2027-10-31\",\"version\":" + contractVersion(h.contractId()) + "}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.endDate").value("2027-10-31"))
           .andExpect(jsonPath("$.affectedReceivables.length()").value(0));
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(calcNo(h.first())).isEqualTo(1);
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(1);
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    /** Hợp đồng không đồng hồ, không phí, kết thúc giữa tháng; kỳ 11 đã chốt. */
    record ShortContract(UUID propertyId, UUID contractId, UUID p11, UUID r11) {
    }

    /**
     * Villa: hợp đồng 01/11/2026–15/12/2026, 6.200.000, kích hoạt hôm nay (hóa đơn đầu: cọc, tháng 11); kỳ 11 mở và chốt:
     * bản tính kỳ 11 thu 01/12–15/12 = 6.200.000 × 15 ÷ 31 = 3.000.000.
     */
    private ShortContract shortContract() throws Exception {
        UUID propertyId = data.property("Villa", true);
        UUID unit = data.unit(propertyId, "VILLA");
        UUID tenant = data.tenant("Gia đình ông Park", "0903000999");
        UUID contract = data.draft(unit, tenant, "2026-11-01", "2026-12-15", 6_200_000);
        data.activate(contract);
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        data.close(p11, 0).andExpect(status().isOk());
        return new ShortContract(propertyId, contract, p11, data.periodReceivableOf(contract, p11));
    }

    private List<String> rentLines(UUID receivable) {
        return jdbc.queryForList("select concat(period_from, ' ', period_to, ' ', amount_vnd) from receivable_line "
                + "where receivable_id = ? and type = 'RENT' order by position", String.class, receivable);
    }

    @Test void periodRecalcKeepsStoredRentRangeAfterExtension() throws Exception {
        ShortContract s = shortContract();
        assertThat(rentLines(s.r11())).containsExactly("2026-12-01 2026-12-15 3000000");
        data.markIssued(s.r11());

        // Gia hạn: bản tính kỳ 11 đã phát hành giữ khoảng ngày đã lưu nên không khác đi.
        mvc.perform(post("/v1/contracts/" + s.contractId() + "/extend").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"newEndDate\":\"2027-06-30\",\"version\":" + contractVersion(s.contractId()) + "}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.affectedReceivables.length()").value(0));
        // Kỳ 12 (chốt sớm, Q-10): thu tiếp từ T = 15/12: 16/12–31/12 và tháng 1.
        UUID p12 = data.openPeriod(s.propertyId(), "2026-12");
        data.close(p12, 0).andExpect(status().isOk());
        UUID r12 = data.periodReceivableOf(s.contractId(), p12);
        assertThat(rentLines(r12)).containsExactly("2026-12-16 2026-12-31 3200000", "2027-01-01 2027-01-31 6200000");

        // Quản trị tính lại kỳ 11 (có khoản phát sinh mới chèn thẳng): khoảng ngày giữ nguyên, không chồng kỳ 12.
        jdbc.update("""
                insert into one_off_charge (id, contract_id, period_id, kind, description, amount_vnd, version,
                                            created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'ONE_OFF', 'Dọn vệ sinh thêm', 120000, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), s.contractId(), s.p11());
        mvc.perform(post("/v1/receivables/" + s.r11() + "/recalculate").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"reason\":\"Quên khoản phát sinh\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(2))
           .andExpect(jsonPath("$.totalVnd").value(3_120_000));
        assertThat(rentLines(s.r11())).containsExactly("2026-12-01 2026-12-15 3000000");
        assertThat(rentLines(r12)).containsExactly("2026-12-16 2026-12-31 3200000", "2027-01-01 2027-01-31 6200000");
        assertThat(calcNo(r12)).isEqualTo(1);
    }

    @Test void retroactiveRentPeriodRepricesStoredRanges() throws Exception {
        ShortContract s = shortContract();
        data.markIssued(s.r11());
        mvc.perform(post("/v1/contracts/" + s.contractId() + "/extend").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"newEndDate\":\"2027-06-30\",\"version\":" + contractVersion(s.contractId()) + "}"))
           .andExpect(status().isOk());
        UUID p12 = data.openPeriod(s.propertyId(), "2026-12");
        data.close(p12, 0).andExpect(status().isOk());
        UUID r12 = data.periodReceivableOf(s.contractId(), p12);

        // Giá 6.820.000 từ 01/12: kỳ 12 (chưa phát hành) giữ hai khoảng ngày, tính lại giá: 16/31 và trọn tháng.
        addRentPeriod(s.contractId(), "2026-12-01", 6_820_000)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.affectedReceivables.length()").value(1))
           .andExpect(jsonPath("$.affectedReceivables[0].receivableId").value(s.r11().toString()));
        assertThat(calcNo(r12)).isEqualTo(2);
        assertThat(rentLines(r12)).containsExactly("2026-12-16 2026-12-31 3520000", "2027-01-01 2027-01-31 6820000");
        assertThat(rentLines(s.r11())).containsExactly("2026-12-01 2026-12-15 3000000");
        assertThat(needsRecalc(s.r11())).isTrue();
    }

    @Test void confirmAnomalyInClosedPeriodFollowsIssuedRule() throws Exception {
        PeriodTestData.P203 h = history();
        jdbc.update("update meter_reading set anomaly = true where period_id = ?", h.p11());
        UUID water = jdbc.queryForObject("select id from meter_reading where period_id = ? and meter_id = ?",
                UUID.class, h.p11(), h.water());
        UUID electricity = jdbc.queryForObject("select id from meter_reading where period_id = ? and meter_id = ?",
                UUID.class, h.p11(), h.electricity());

        // Bản tính kỳ 11 chưa phát hành: nhân viên xác nhận được.
        confirm(water, "STAFF").andExpect(status().isOk()).andExpect(jsonPath("$.reading.anomalyConfirmed").value(true));
        // Đã phát hành: chỉ quản trị.
        data.markIssued(h.r11());
        confirm(electricity, "STAFF").andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(jdbc.queryForObject("select anomaly_confirmed_by from meter_reading where id = ?", String.class,
                electricity)).isNull();
        confirm(electricity, "ADMIN").andExpect(status().isOk());
        assertThat(calcNo(h.r11())).isEqualTo(1);
    }

    private ResultActions confirm(UUID reading, String role) throws Exception {
        return mvc.perform(post("/v1/meter-readings/" + reading + "/confirm-anomaly").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content("{\"version\":0}"));
    }

    private ResultActions addOneOff(UUID contract, UUID period, String role) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/one-off-charges").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"ONE_OFF\",\"description\":\"Thay bản lề tủ, lỗi do khách\",\"amountVnd\":120000"
                        + ",\"periodId\":\"" + period + "\"}"));
    }

    @Test void oneOffAddedToClosedPeriodRecalculates() throws Exception {
        PeriodTestData.P203 h = history();
        long total = total(h.r11());
        jdbc.update("delete from outbox_event");

        // Q-21: muốn đưa vào kỳ đã chốt thì gửi kỳ đó; bản tính kỳ đó tự tính lại.
        addOneOff(h.contractId(), h.p11(), "STAFF")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.periodId").value(h.p11().toString()));
        assertThat(calcNo(h.r11())).isEqualTo(2);
        assertThat(total(h.r11())).isEqualTo(total + 120_000);
        assertThat(amountOf(h.r11(), "ONE_OFF")).isEqualTo(120_000);
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(1);
    }

    @Test void oneOffAddedToClosedPeriodFollowsIssuedRule() throws Exception {
        PeriodTestData.P203 h = history();
        data.markIssued(h.r11());
        jdbc.update("delete from outbox_event");

        addOneOff(h.contractId(), h.p11(), "STAFF")
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(data.count("select count(*) from one_off_charge")).isZero();
        addOneOff(h.contractId(), h.p11(), "ADMIN").andExpect(status().isCreated());
        assertThat(data.count("select count(*) from one_off_charge where period_id = ?", h.p11())).isEqualTo(1);
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(needsRecalc(h.r11())).isTrue();
        assertThat(events(RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    @Test void oneOffAddedToPeriodOfAnotherPropertyOrSkippedPeriodIsRejected() throws Exception {
        PeriodTestData.P203 h = history();
        UUID other = data.property("Villa", true);
        UUID otherPeriod = data.closedPeriod(other, "2026-11", "2026-11-25");
        addOneOff(h.contractId(), otherPeriod, "ADMIN")
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        addOneOff(h.contractId(), UUID.randomUUID(), "ADMIN")
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));

        // Kỳ đã chốt mà hợp đồng không có bản tính ở kỳ đó: không có gì để tính lại, đưa vào kỳ đang mở.
        UUID p9 = data.closedPeriod(h.propertyId(), "2026-09", "2026-09-25");
        addOneOff(h.contractId(), p9, "ADMIN")
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_CLOSED"));
        assertThat(data.count("select count(*) from one_off_charge")).isZero();
    }

    @Test void needsRecalcClearedWhenIssuedReceivableIsIdenticalAgain() throws Exception {
        PeriodTestData.P203 h = history();
        data.markIssued(h.r11());
        putReading(h.p11(), h.electricity(), 4317, readingVersion(h.p11(), h.electricity()), "ADMIN")
           .andExpect(status().isOk());
        assertThat(needsRecalc(h.r11())).isTrue();
        putReading(h.p11(), h.electricity(), 4327, readingVersion(h.p11(), h.electricity()), "ADMIN")
           .andExpect(status().isOk());
        assertThat(needsRecalc(h.r11())).isFalse();
        assertThat(calcNo(h.r11())).isEqualTo(1);
    }

    @Test void contractEventAndReceivableEventAreBothInOutboxOrNeither() throws Exception {
        PeriodTestData.P203 h = data.p203History(List.of(PER_HEAD), contract -> { });
        // Ép lỗi ở bước tính lại: lần đọc kỳ 11 có lượng dùng mà không có mốc (đồng hồ cũ không có lần đọc trước).
        UUID oldMeter = UUID.randomUUID();
        jdbc.update("""
                insert into meter (id, unit_id, type, label, active, version, created_at, created_by, updated_at,
                                   updated_by)
                values (?, ?, 'ELECTRICITY', 'Đồng hồ cũ', false, 0, now(), 't', now(), 't')""", oldMeter, h.unitId());
        data.periodReading(h.p11(), oldMeter, h.contractId(), 100, 10L, "2026-11-25");
        long version = contractVersion(h.contractId());
        jdbc.update("delete from outbox_event");

        putOccupants(h.contractId(), "[{\"fullName\":\"Hoàng Văn Nam\"}]").andExpect(status().is5xxServerError());

        assertThat(contractVersion(h.contractId())).isEqualTo(version);
        assertThat(data.count("select count(*) from contract_occupant where contract_id = ?", h.contractId())).isZero();
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(data.count("select count(*) from outbox_event")).isZero();
    }
}
