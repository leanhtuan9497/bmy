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
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.leasing.service.PeriodCloseSampleDataTest;

/**
 * Tính lại bằng tay (8.2 "Sửa sai"; Q-08, Q-30, Q-39, Q-51): {@code POST /v1/receivables/{id}/recalculate} và
 * {@code GET /v1/periods/{id}/receivables}. Hôm nay là 25/11/2026 (cùng đồng hồ, cùng Spring context với chốt kỳ).
 */
@AutoConfigureMockMvc
@Import(PeriodCloseSampleDataTest.FixedClock.class)
class RecalculationApiTest extends IntegrationTestBase {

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

    private ResultActions recalculate(UUID receivable, String role, String body) throws Exception {
        return mvc.perform(post("/v1/receivables/" + receivable + "/recalculate").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content(body));
    }

    private int calcNo(UUID receivable) {
        return jdbc.queryForObject("select calc_no from receivable where id = ?", Integer.class, receivable);
    }

    private long receivableEvents() {
        return data.count("select count(*) from outbox_event where routing_key = ?", RoutingKeys.RECEIVABLE_CALCULATED);
    }

    private String eventField(String field) {
        return jdbc.queryForObject("select payload -> 'payload' ->> '" + field + "' from outbox_event "
                + "where routing_key = ?", String.class, RoutingKeys.RECEIVABLE_CALCULATED);
    }

    /** Thêm thẳng một khoản phát sinh vào kỳ đã chốt (dữ liệu đổi mà chưa ai tính lại). */
    private void insertOneOff(UUID contract, UUID period, long amount) {
        jdbc.update("""
                insert into one_off_charge (id, contract_id, period_id, kind, description, amount_vnd, version,
                                            created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'ONE_OFF', 'Thay bản lề tủ, lỗi do khách', ?, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), contract, period, amount);
    }

    private List<String> lineTypes(UUID receivable) {
        return jdbc.queryForList("select type from receivable_line where receivable_id = ? order by position",
                String.class, receivable);
    }

    @Test void manualRecalcWithoutChangesDoesNothing() throws Exception {
        PeriodTestData.P203 h = history();
        long total = data.count("select total_vnd from receivable where id = ?", h.r11());
        jdbc.update("delete from outbox_event");

        recalculate(h.r11(), "STAFF", "{}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.receivableId").value(h.r11().toString()))
           .andExpect(jsonPath("$.calcNo").value(1))
           .andExpect(jsonPath("$.totalVnd").value(total))
           .andExpect(jsonPath("$.lines.length()").value(5));
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(receivableEvents()).isZero();
    }

    @Test void staffRecalculatesUnissued() throws Exception {
        PeriodTestData.P203 h = history();
        long total = data.count("select total_vnd from receivable where id = ?", h.r11());
        insertOneOff(h.contractId(), h.p11(), 120_000);
        jdbc.update("delete from outbox_event");

        recalculate(h.r11(), "STAFF", "{}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(2))
           .andExpect(jsonPath("$.totalVnd").value(total + 120_000))
           .andExpect(jsonPath("$.issued").value(false))
           .andExpect(jsonPath("$.voided").value(false))
           .andExpect(jsonPath("$.lines[5].type").value("ONE_OFF"));
        assertThat(lineTypes(h.r11())).containsExactly("RENT", "ELECTRICITY", "ELECTRICITY", "WATER", "FIXED_FEE",
                "ONE_OFF");
        assertThat(receivableEvents()).isEqualTo(1);
        assertThat(eventField("calcNo")).isEqualTo("2");
        assertThat(eventField("reason")).isNull();
        assertThat(data.count("select (payload ->> 'aggregateVersion')::bigint from outbox_event where routing_key = ?",
                RoutingKeys.RECEIVABLE_CALCULATED)).isEqualTo(2);
    }

    @Test void staffCannotRecalculateIssued() throws Exception {
        PeriodTestData.P203 h = history();
        insertOneOff(h.contractId(), h.p11(), 120_000);
        data.markIssued(h.r11());
        jdbc.update("delete from outbox_event");

        recalculate(h.r11(), "STAFF", "{\"reason\":\"Quên khoản phát sinh\"}")
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(receivableEvents()).isZero();
    }

    @Test void adminRecalculatesIssuedWithReason() throws Exception {
        PeriodTestData.P203 h = history();
        insertOneOff(h.contractId(), h.p11(), 120_000);
        data.markIssued(h.r11());
        jdbc.update("delete from outbox_event");

        recalculate(h.r11(), "ADMIN", "{\"reason\":\"  Quên khoản phát sinh  \"}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(2))
           .andExpect(jsonPath("$.issued").value(false))
           .andExpect(jsonPath("$.lastReason").value("Quên khoản phát sinh"));
        assertThat(calcNo(h.r11())).isEqualTo(2);
        assertThat(jdbc.queryForObject("select last_reason from receivable where id = ?", String.class, h.r11()))
                .isEqualTo("Quên khoản phát sinh");
        assertThat(receivableEvents()).isEqualTo(1);
        assertThat(eventField("reason")).isEqualTo("Quên khoản phát sinh");
        assertThat(eventField("calcNo")).isEqualTo("2");
    }

    @Test void adminWithoutReasonIs400() throws Exception {
        PeriodTestData.P203 h = history();
        insertOneOff(h.contractId(), h.p11(), 120_000);
        data.markIssued(h.r11());
        jdbc.update("delete from outbox_event");

        recalculate(h.r11(), "ADMIN", "{}")
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        recalculate(h.r11(), "ADMIN", "{\"reason\":\"   \"}")
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(calcNo(h.r11())).isEqualTo(1);
        assertThat(receivableEvents()).isZero();
    }

    // ---- Quyết toán (kế hoạch 2d, việc 7) ----

    /**
     * P.203 báo trả, ra 25/11 (hôm nay), biên bản trả phòng 25/11 khóa với chỉ số bằng kỳ 11, một dòng bồi thường
     * 350.000; bản tính kỳ 11 đã phát hành; chốt quyết toán. Trả mã bản tính quyết toán và mã dòng bồi thường.
     */
    private UUID[] settled(PeriodTestData.P203 h) throws Exception {
        data.markIssued(h.r11());
        UUID c = h.contractId();
        send("STAFF", post("/v1/contracts/" + c + "/notice"),
                "{\"moveOutDate\":\"2026-11-25\",\"version\":" + version(c) + "}").andExpect(status().isOk());
        String handover = JsonPath.read(send("STAFF", post("/v1/contracts/" + c + "/handovers"),
                "{\"kind\":\"CHECK_OUT\",\"performedOn\":\"2026-11-25\"}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
        send("STAFF", put("/v1/handovers/" + handover + "/readings"), "{\"readings\":[{\"meterId\":\""
                + h.electricity() + "\",\"value\":4327},{\"meterId\":\"" + h.water() + "\",\"value\":329}],\"version\":"
                + handoverVersion(handover) + "}").andExpect(status().isOk());
        send("STAFF", post("/v1/handovers/" + handover + "/lock"),
                "{\"lockNote\":\"Khách không ký\",\"version\":" + handoverVersion(handover) + "}")
           .andExpect(status().isOk());
        String line = JsonPath.read(send("STAFF", post("/v1/contracts/" + c + "/settlement/lines"),
                "{\"type\":\"DAMAGE\",\"description\":\"Rèm cửa rách\",\"amountVnd\":350000}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String closed = send("STAFF", post("/v1/contracts/" + c + "/settlement/close"),
                "{\"version\":" + version(c) + "}").andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return new UUID[] {UUID.fromString(JsonPath.read(closed, "$.settlement.receivableId")),
                UUID.fromString(line)};
    }

    private ResultActions send(String role,
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String body)
            throws Exception {
        return mvc.perform(request.with(TestJwt.withRoles(role)).contentType(APPLICATION_JSON).content(body));
    }

    private long version(UUID contract) {
        return data.count("select version from contract where id = ?", contract);
    }

    private long handoverVersion(String handover) {
        return data.count("select version from handover where id = ?::uuid", handover);
    }

    private String lines(UUID receivable) {
        return jdbc.queryForObject("select string_agg(type || ':' || description || ':' || amount_vnd, '|' "
                + "order by position) from receivable_line where receivable_id = ?", String.class, receivable);
    }

    @Test void adminRecalculatesSettlementAfterEditingManualLine() throws Exception {
        PeriodTestData.P203 h = history();
        UUID[] s = settled(h);
        UUID settlement = s[0];
        long total = data.count("select total_vnd from receivable where id = ?", settlement);
        String before = lines(settlement);
        assertThat(before).contains("DAMAGE:Rèm cửa rách:350000");
        jdbc.update("delete from outbox_event");

        // Tính lại ngay sau khi chốt, dựng lại từ các con trỏ đã lưu: giống hệt, không ghi, không sự kiện.
        recalculate(settlement, "ADMIN", "{\"reason\":\"Kiểm tra\"}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.kind").value("SETTLEMENT"))
           .andExpect(jsonPath("$.calcNo").value(1))
           .andExpect(jsonPath("$.totalVnd").value(total));
        assertThat(lines(settlement)).isEqualTo(before);
        assertThat(receivableEvents()).isZero();

        // Quản trị sửa dòng bồi thường sau khi chốt: ghi, đánh dấu cần tính lại, chưa phát gì.
        send("ADMIN", put("/v1/settlement-lines/" + s[1]),
                "{\"type\":\"DAMAGE\",\"description\":\"Rèm cửa rách\",\"amountVnd\":400000,\"version\":0}")
           .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select needs_recalc from receivable where id = ?", Boolean.class,
                settlement)).isTrue();
        assertThat(receivableEvents()).isZero();

        recalculate(settlement, "ADMIN", "{\"reason\":\"Sửa tiền bồi thường theo hóa đơn thợ\"}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(2))
           .andExpect(jsonPath("$.totalVnd").value(total + 50_000))
           .andExpect(jsonPath("$.needsRecalc").value(false))
           .andExpect(jsonPath("$.lastReason").value("Sửa tiền bồi thường theo hóa đơn thợ"));
        assertThat(lines(settlement)).isEqualTo(before.replace("DAMAGE:Rèm cửa rách:350000",
                "DAMAGE:Rèm cửa rách:400000"));
        assertThat(receivableEvents()).isEqualTo(1);
        assertThat(eventField("reason")).isEqualTo("Sửa tiền bồi thường theo hóa đơn thợ");
        assertThat(eventField("kind")).isEqualTo("SETTLEMENT");
        assertThat(eventField("voided")).isEqualTo("false");
    }

    @Test void staffCannotEditLinesOrRecalculateClosedSettlement() throws Exception {
        PeriodTestData.P203 h = history();
        UUID[] s = settled(h);
        jdbc.update("delete from outbox_event");

        send("STAFF", put("/v1/settlement-lines/" + s[1]),
                "{\"type\":\"DAMAGE\",\"description\":\"Rèm\",\"amountVnd\":1000,\"version\":0}")
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        send("STAFF", post("/v1/contracts/" + h.contractId() + "/settlement/lines"),
                "{\"type\":\"DAMAGE\",\"description\":\"Rèm\",\"amountVnd\":1000}")
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .delete("/v1/settlement-lines/" + s[1]).param("version", "0").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        recalculate(s[0], "STAFF", "{\"reason\":\"x\"}")
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        recalculate(s[0], "ADMIN", "{}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(calcNo(s[0])).isEqualTo(1);
        assertThat(data.count("select count(*) from settlement_line where contract_id = ?", h.contractId()))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select needs_recalc from receivable where id = ?", Boolean.class, s[0]))
                .isFalse();
        assertThat(receivableEvents()).isZero();
    }

    /** Phán quyết R8: hợp đồng đã kết thúc (cọc đã xử lý xong) thì quyết toán không tính lại được nữa, như dòng nhập tay. */
    @Test void settlementOfEndedContractIsNotRecalculated() throws Exception {
        PeriodTestData.P203 h = history();
        UUID[] s = settled(h);
        jdbc.update("update contract set status = 'ENDED', ended_on = '2026-11-25' where id = ?", h.contractId());
        jdbc.update("delete from outbox_event");

        recalculate(s[0], "ADMIN", "{\"reason\":\"Sửa sau khi kết thúc\"}")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SETTLEMENT_CLOSED"));
        send("ADMIN", put("/v1/settlement-lines/" + s[1]),
                "{\"type\":\"DAMAGE\",\"description\":\"Rèm\",\"amountVnd\":1000,\"version\":0}")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("SETTLEMENT_CLOSED"));
        assertThat(calcNo(s[0])).isEqualTo(1);
        assertThat(receivableEvents()).isZero();
    }

    @Test void automaticRecalculationSkipsSettlement() throws Exception {
        PeriodTestData.P203 h = history();
        UUID settlement = UUID.randomUUID();
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, voided, schedule_kind, due_day, rent_timing, issue_day,
                                        total_vnd, created_at, created_by, updated_at, updated_by)
                values (?, ?, 'SETTLEMENT', null, 1, '2026-11-25', '2026-11-25', true, false, 'FIXED_DAY', 5,
                        'PREPAID', 26, 0, now(), 't', now(), 't')""", settlement, h.contractId());
        jdbc.update("delete from outbox_event");

        // Đường tự tính lại bỏ qua bản tính quyết toán, không lỗi.
        mvc.perform(post("/v1/contracts/" + h.contractId() + "/extend").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"newEndDate\":\"2027-10-31\",\"version\":"
                        + data.count("select version from contract where id = ?", h.contractId()) + "}"))
           .andExpect(status().isOk());
        assertThat(calcNo(settlement)).isEqualTo(1);
        assertThat(receivableEvents()).isZero();
    }

    @Test void unknownReceivableIs404AndViewerIsForbidden() throws Exception {
        recalculate(UUID.randomUUID(), "ADMIN", "{\"reason\":\"x\"}")
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("RECEIVABLE_NOT_FOUND"));
        recalculate(UUID.randomUUID(), "OWNER_VIEWER", "{}").andExpect(status().isForbidden());
        mvc.perform(get("/v1/periods/" + UUID.randomUUID() + "/receivables").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
    }

    @Test void recalcKeepsStoredScheduleAndDateRanges() throws Exception {
        PeriodTestData.P203 h = history();
        // Đổi lịch hợp đồng sang theo ngày bắt đầu, trả sau: bản tính đã có giữ lịch đã lưu (Q-08, Q-30).
        long version = data.count("select version from contract where id = ?", h.contractId());
        mvc.perform(put("/v1/contracts/" + h.contractId() + "/payment-schedule").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"schedule\":{\"kind\":\"START_DAY\",\"timing\":\"POSTPAID\"},\"version\":" + version + "}"))
           .andExpect(status().isOk());
        insertOneOff(h.contractId(), h.p11(), 120_000);

        recalculate(h.r11(), "STAFF", "{}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(2))
           .andExpect(jsonPath("$.issueDate").value("2026-11-26"))
           .andExpect(jsonPath("$.dueDate").value("2026-12-05"))
           .andExpect(jsonPath("$.lines[0].type").value("RENT"))
           .andExpect(jsonPath("$.lines[0].periodFrom").value("2026-12-01"))
           .andExpect(jsonPath("$.lines[0].periodTo").value("2026-12-31"))
           .andExpect(jsonPath("$.lines[0].amountVnd").value(6_000_000));
        assertThat(jdbc.queryForMap("select schedule_kind, due_day, rent_timing, issue_day from receivable "
                + "where id = ?", h.r11()))
                .containsEntry("schedule_kind", "FIXED_DAY").containsEntry("due_day", 5)
                .containsEntry("rent_timing", "PREPAID").containsEntry("issue_day", 26);
        // Điện nước giữ khoảng ngày của chỉ số; T không đổi.
        Map<String, Object> electricity = jdbc.queryForMap("select period_from, period_to from receivable_line "
                + "where receivable_id = ? and type = 'ELECTRICITY' order by position limit 1", h.r11());
        assertThat(electricity.get("period_from").toString()).isEqualTo("2026-10-26");
        assertThat(electricity.get("period_to").toString()).isEqualTo("2026-11-25");
        assertThat(jdbc.queryForObject("select max(period_to) from receivable_line where contract_id = ? "
                + "and type = 'RENT'", LocalDate.class, h.contractId())).isEqualTo("2026-12-31");
    }

    @Test void recalcThatEmptiesReceivableSendsVoided() throws Exception {
        // Hợp đồng ngắn không đồng hồ, không phí: bản tính kỳ 11 chỉ có khoản phát sinh.
        UUID propertyId = data.property("Villa", true);
        UUID unit = data.unit(propertyId, "VILLA");
        UUID tenant = data.tenant("Gia đình ông Park", "0903000999");
        UUID contract = data.draft(unit, tenant, "2026-11-16", "2026-11-30", 45_000_000);
        data.activate(contract);
        UUID p11 = data.openPeriod(propertyId, "2026-11");
        mvc.perform(post("/v1/contracts/" + contract + "/one-off-charges").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"ONE_OFF\",\"description\":\"Dọn vệ sinh thêm\",\"amountVnd\":500000}"))
           .andExpect(status().isCreated());
        data.close(p11, 0).andExpect(status().isOk());
        UUID receivable = data.periodReceivableOf(contract, p11);
        assertThat(lineTypes(receivable)).containsExactly("ONE_OFF");

        jdbc.update("delete from one_off_charge");
        jdbc.update("delete from outbox_event");
        recalculate(receivable, "STAFF", "{}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(2))
           .andExpect(jsonPath("$.voided").value(true))
           .andExpect(jsonPath("$.totalVnd").value(0))
           .andExpect(jsonPath("$.lines.length()").value(0));
        assertThat(lineTypes(receivable)).isEmpty();
        assertThat(jdbc.queryForObject("select voided from receivable where id = ?", Boolean.class, receivable))
                .isTrue();
        assertThat(receivableEvents()).isEqualTo(1);
        assertThat(eventField("voided")).isEqualTo("true");
        assertThat(data.count("select jsonb_array_length(payload -> 'payload' -> 'lines') from outbox_event "
                + "where routing_key = ?", RoutingKeys.RECEIVABLE_CALCULATED)).isZero();

        // Tính lại lần nữa mà vẫn rỗng: không đổi gì. Có dòng trở lại: hết hủy.
        recalculate(receivable, "STAFF", "{}").andExpect(status().isOk()).andExpect(jsonPath("$.calcNo").value(2));
        insertOneOff(contract, p11, 300_000);
        recalculate(receivable, "STAFF", "{}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.calcNo").value(3))
           .andExpect(jsonPath("$.voided").value(false))
           .andExpect(jsonPath("$.totalVnd").value(300_000));
        assertThat(receivableEvents()).isEqualTo(2);

        mvc.perform(get("/v1/periods/" + p11 + "/receivables").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].receivableId").value(receivable.toString()))
           .andExpect(jsonPath("$[0].unitCode").value("VILLA"))
           .andExpect(jsonPath("$[0].tenantName").value("Gia đình ông Park"))
           .andExpect(jsonPath("$[0].calcNo").value(3))
           .andExpect(jsonPath("$[0].voided").value(false))
           .andExpect(jsonPath("$[0].issued").value(false))
           .andExpect(jsonPath("$[0].needsRecalc").value(false));
    }
}
