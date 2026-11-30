package vn.bmy.leasing.controller;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.TestJwt;

/**
 * Dựng dữ liệu cho các test kỳ và chỉ số (kế hoạch 2c, việc 5): cơ sở, phòng, khách, hợp đồng đã kích hoạt qua API,
 * đồng hồ, lần đọc nhận phòng; và chèn thẳng kỳ đã chốt cùng lần đọc của kỳ đó (lịch sử trước kỳ đang mở).
 */
public final class PeriodTestData {

    private final MockMvc mvc;
    private final JdbcTemplate jdbc;

    public PeriodTestData(MockMvc mvc, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.jdbc = jdbc;
    }

    /** Xóa theo thứ tự khóa ngoại mọi bảng các test này ghi. */
    public void cleanUp() {
        jdbc.update("delete from one_off_charge");
        jdbc.update("delete from meter_reading");
        jdbc.update("delete from meter");
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract_billing_state");
        jdbc.update("delete from contract");
        jdbc.update("delete from billing_period");
        jdbc.update("delete from property_settings");
        jdbc.update("delete from fee_rate");
        jdbc.update("delete from fee_item");
    }

    public UUID property(String name, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'APARTMENT_BUILDING', null, ?, 0, now(), 't', now(), 't')""",
                id, UUID.randomUUID(), name, active);
        return id;
    }

    public void deactivateProperty(UUID propertyId) {
        jdbc.update("update property_copy set active = false where id = ?", propertyId);
    }

    public UUID unit(UUID propertyId, String code) {
        UUID id = UUID.randomUUID();
        UUID ownerId = jdbc.queryForObject("select owner_id from property_copy where id = ?", UUID.class, propertyId);
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 6000000, true, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, code, "Phòng " + code);
        return id;
    }

    public UUID tenant(String fullName, String phone) throws Exception {
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"" + fullName + "\",\"phone\":\"" + phone + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /** Hợp đồng nháp rồi kích hoạt (hôm nay theo đồng hồ của test). */
    public UUID activeContract(UUID unitId, UUID tenantId, String start) throws Exception {
        UUID id = draft(unitId, tenantId, start);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        return id;
    }

    public UUID draft(UUID unitId, UUID tenantId, String start) throws Exception {
        String body = "{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start
                + "\",\"rentVnd\":6000000}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    public UUID meter(UUID unitId, String type) throws Exception {
        String json = mvc.perform(post("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"type\":\"" + type + "\",\"label\":\"" + type + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    public void moveIn(UUID contractId, UUID meterId, long value, String date) throws Exception {
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contractId);
        mvc.perform(put("/v1/contracts/" + contractId + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + meterId + "\",\"value\":" + value + ",\"readingDate\":\""
                        + date + "\"}],\"version\":" + version + "}"))
                .andExpect(status().isOk());
    }

    /** Chèn thẳng một kỳ đã chốt (lịch sử). */
    public UUID closedPeriod(UUID propertyId, String month, String readingDate) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, closed_at,
                                            receivable_count, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, cast(? as date), 'CLOSED', now(), 0, 1, now(), 't', now(), 't')""",
                id, propertyId, month, readingDate);
        return id;
    }

    /** Chèn thẳng một lần đọc của kỳ (lịch sử); {@code usage} có thể null. */
    public UUID periodReading(UUID periodId, UUID meterId, UUID contractId, long value, Long usage, String date) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into meter_reading (id, meter_id, kind, contract_id, period_id, reading_date, value, usage,
                                           version, created_at, created_by, updated_at, updated_by)
                values (?, ?, 'PERIOD', ?, ?, cast(? as date), ?, ?, 0, now(), 't', now(), 't')""",
                id, meterId, contractId, periodId, date, value, usage);
        return id;
    }

    /** Mở kỳ qua API; trả mã kỳ. */
    public UUID openPeriod(UUID propertyId, String month) throws Exception {
        String json = mvc.perform(post("/v1/properties/" + propertyId + "/periods").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"periodMonth\":\"" + month + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    public long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    /** Hợp đồng nháp có ngày kết thúc ({@code end} có thể null) và giá thuê; lịch mặc định của cơ sở. */
    public UUID draft(UUID unitId, UUID tenantId, String start, String end, long rentVnd) throws Exception {
        return draftWith(unitId, tenantId, start, end, rentVnd, null);
    }

    /** Như {@link #draft(UUID, UUID, String, String, long)}, kèm khối lịch đóng tiền dạng JSON ({@code null}: mặc định). */
    public UUID draftWith(UUID unitId, UUID tenantId, String start, String end, long rentVnd, String scheduleJson)
            throws Exception {
        String body = "{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start
                + "\"" + (end == null ? "" : ",\"endDate\":\"" + end + "\"") + ",\"rentVnd\":" + rentVnd
                + (scheduleJson == null ? "" : ",\"schedule\":" + scheduleJson) + "}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /** Kích hoạt hợp đồng nháp (phiên bản 0) qua API. */
    public void activate(UUID contractId) throws Exception {
        mvc.perform(post("/v1/contracts/" + contractId + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
    }

    /** Thêm khoản phí của cơ sở qua API ({@code json} là thân {@code POST /v1/properties/{id}/fees}). */
    public UUID fee(UUID propertyId, String json) throws Exception {
        String response = mvc.perform(post("/v1/properties/" + propertyId + "/fees").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(json))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(response, "$.id"));
    }

    /** Bảng giá mẫu của Apartment (du-lieu-mau mục 3): điện bậc thang, nước một giá, phí dịch vụ, gửi xe số lượng 0. */
    public void sampleTariff(UUID propertyId) throws Exception {
        fee(propertyId, """
                {"name":"Điện","kind":"METERED_TIERED","meterType":"ELECTRICITY","rate":{"effectiveFrom":"2026-01-01",
                 "tiers":[{"upTo":100,"priceVnd":2000},{"upTo":200,"priceVnd":2500},{"upTo":null,"priceVnd":3000}]}}""");
        fee(propertyId, """
                {"name":"Nước","kind":"METERED_FLAT","meterType":"WATER",
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":17000}}""");
        fee(propertyId, """
                {"name":"Phí dịch vụ","kind":"FIXED","defaultQuantity":1,
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":300000}}""");
        fee(propertyId, """
                {"name":"Gửi xe","kind":"FIXED","defaultQuantity":0,
                 "rate":{"effectiveFrom":"2026-01-01","unitPriceVnd":100000}}""");
    }

    /**
     * Chèn thẳng bản tính kỳ đã có của hợp đồng (lịch sử): một dòng {@code RENT} [{@code rentFrom}, {@code rentTo}],
     * lịch mặc định. Đặt T của hợp đồng và đánh dấu điện nước, phát sinh của các kỳ đến kỳ đó là đã lên hóa đơn.
     */
    public UUID periodReceivable(UUID contractId, UUID periodId, String rentFrom, String rentTo, long rentVnd,
            String issueDate, String dueDate) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, voided, schedule_kind, due_day, rent_timing, issue_day,
                                        total_vnd, created_at, created_by, updated_at, updated_by)
                values (?, ?, 'PERIOD', ?, 1, cast(? as date), cast(? as date), false, false, 'FIXED_DAY', 5,
                        'PREPAID', 26, ?, now(), 't', now(), 't')""",
                id, contractId, periodId, issueDate, dueDate, rentVnd);
        jdbc.update("""
                insert into receivable_line (id, receivable_id, contract_id, position, type, description, quantity,
                                             unit_price_vnd, amount_vnd, period_from, period_to,
                                             created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 0, 'RENT', 'Tiền thuê', 1, ?, ?, cast(? as date), cast(? as date),
                        now(), 't', now(), 't')""",
                UUID.randomUUID(), id, contractId, rentVnd, rentVnd, rentFrom, rentTo);
        return id;
    }

    /** Chèn thẳng con trỏ phí tháng của hợp đồng (dạng {@code 2026-10}). */
    public void feesChargedThrough(UUID contractId, String month) {
        jdbc.update("""
                insert into contract_billing_state (contract_id, fees_charged_through, created_at, created_by,
                                                    updated_at, updated_by)
                values (?, ?, now(), 't', now(), 't')""", contractId, month);
    }

    /** Nhập chỉ số kỳ qua API (lần đọc mới); trả JSON của dòng đồng hồ. */
    public String enter(UUID periodId, UUID meterId, long value, String date) throws Exception {
        return mvc.perform(put("/v1/periods/" + periodId + "/readings/" + meterId).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"value\":" + value + ",\"readingDate\":\"" + date + "\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    /** Xác nhận cờ bất thường của lần đọc vừa nhập ({@code enteredJson} là kết quả của {@link #enter}). */
    public void confirmAnomaly(String enteredJson) throws Exception {
        String readingId = JsonPath.read(enteredJson, "$.reading.id");
        int version = JsonPath.read(enteredJson, "$.reading.version");
        mvc.perform(post("/v1/meter-readings/" + readingId + "/confirm-anomaly").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + version + "}"))
                .andExpect(status().isOk());
    }

    /** Gọi chốt kỳ. */
    public ResultActions close(UUID periodId, long version) throws Exception {
        return mvc.perform(post("/v1/periods/" + periodId + "/close").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + version + "}"));
    }
}
