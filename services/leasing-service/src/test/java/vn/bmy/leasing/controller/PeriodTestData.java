package vn.bmy.leasing.controller;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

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
        jdbc.update("delete from contract");
        jdbc.update("delete from billing_period");
        jdbc.update("delete from property_settings");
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
}
