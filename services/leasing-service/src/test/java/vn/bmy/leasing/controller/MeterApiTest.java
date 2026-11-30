package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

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

import vn.bmy.common.test.TestJwt;

/** Đồng hồ và lần đọc nhận phòng (kế hoạch 2c, việc 4; 7.2, Q-18, Q-55). Hôm nay là 04/12/2026 (FixedClock). */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class MeterApiTest extends LeasingFilesTestBase {

    static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    UUID ownerId;
    UUID propertyId;
    UUID unitId;
    UUID otherUnitId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        cleanUp();
        ownerId = UUID.randomUUID();
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                propertyId, ownerId);
        unitId = insertUnit("P.304");
        otherUnitId = insertUnit("P.305");
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Ngô Bảo Trân\",\"phone\":\"0903123457\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(json, "$.id"));
    }

    @AfterEach void cleanUp() {
        jdbc.update("delete from meter_reading");
        jdbc.update("delete from meter");
        jdbc.update("delete from stored_file");
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
        jdbc.update("delete from billing_period");
        jdbc.update("delete from property_settings");
    }

    private UUID insertUnit(String code) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 6500000, true, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, code, "Phòng " + code);
        return id;
    }

    private String create(UUID unit, String type, String label, String role) throws Exception {
        return mvc.perform(post("/v1/units/" + unit + "/meters").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content("{\"type\":\"" + type + "\",\"label\":\"" + label + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private UUID createMeter(UUID unit, String type) throws Exception {
        return UUID.fromString(JsonPath.read(create(unit, type, type.equals("WATER") ? "Nước" : "Điện", "ADMIN"),
                "$.id"));
    }

    /** Hợp đồng P.304 từ 16/11/2026 đã kích hoạt (dữ liệu mẫu: nhận phòng 16/11). */
    private UUID activeContract(UUID unit, String start) throws Exception {
        UUID id = draft(unit, start);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        return id;
    }

    private UUID draft(UUID unit, String start) throws Exception {
        String body = "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start
                + "\",\"rentVnd\":6500000}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private ResultActions putMoveIn(UUID contract, long version, String readingsJson) throws Exception {
        return mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":" + readingsJson + ",\"version\":" + version + "}"));
    }

    private static String reading(UUID meter, String value, String date) {
        return "{\"meterId\":\"" + meter + "\",\"value\":" + value + ",\"readingDate\":\"" + date + "\"}";
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test void adminCreatesElectricityAndWaterMeters() throws Exception {
        String electricity = create(unitId, "ELECTRICITY", "Điện P.304", "ADMIN");
        assertThat((String) JsonPath.read(electricity, "$.type")).isEqualTo("ELECTRICITY");
        assertThat((String) JsonPath.read(electricity, "$.label")).isEqualTo("Điện P.304");
        assertThat((Boolean) JsonPath.read(electricity, "$.active")).isTrue();
        assertThat((Integer) JsonPath.read(electricity, "$.version")).isZero();
        create(unitId, "WATER", "Nước P.304", "ADMIN");

        mvc.perform(get("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[0].latestReading").doesNotExist());

        mvc.perform(post("/v1/units/" + UUID.randomUUID() + "/meters").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"type\":\"WATER\",\"label\":\"x\"}"))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"));
        mvc.perform(post("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"type\":\"GAS\",\"label\":\"x\"}"))
           .andExpect(status().isBadRequest());
    }

    @Test void duplicateActiveMeterOfSameTypeIs409ButAllowedAfterDeactivate() throws Exception {
        String first = create(unitId, "ELECTRICITY", "Điện cũ", "ADMIN");
        mvc.perform(post("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"type\":\"ELECTRICITY\",\"label\":\"Điện mới\"}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("METER_DUPLICATE"));

        String id = JsonPath.read(first, "$.id");
        mvc.perform(post("/v1/meters/" + id + "/deactivate").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"version\":5}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        mvc.perform(post("/v1/meters/" + id + "/deactivate").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false))
           .andExpect(jsonPath("$.version").value(1));
        mvc.perform(post("/v1/meters/" + UUID.randomUUID() + "/deactivate").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}"))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("METER_NOT_FOUND"));

        create(unitId, "ELECTRICITY", "Điện mới", "ADMIN");
        mvc.perform(get("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].label").value("Điện mới"));
    }

    @Test void staffCannotCreateMeter() throws Exception {
        mvc.perform(post("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"type\":\"WATER\",\"label\":\"x\"}"))
           .andExpect(status().isForbidden());
        String id = JsonPath.read(create(unitId, "WATER", "Nước", "ADMIN"), "$.id");
        mvc.perform(post("/v1/meters/" + id + "/deactivate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}"))
           .andExpect(status().isForbidden());
    }

    @Test void moveInReadingsOfP304() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID water = createMeter(unitId, "WATER");
        UUID contract = activeContract(unitId, "2026-11-16");
        long version = contractVersion(contract);
        long outbox = count("select count(*) from outbox_event");

        putMoveIn(contract, version, "[" + reading(electricity, "2740", "2026-11-16") + ","
                + reading(water, "198", "2026-11-16") + "]")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(version))
           .andExpect(jsonPath("$.readings.length()").value(2))
           .andExpect(jsonPath("$.readings[?(@.meterId=='" + electricity + "')].value").value(2740))
           .andExpect(jsonPath("$.readings[?(@.meterId=='" + water + "')].value").value(198))
           .andExpect(jsonPath("$.readings[0].kind").value("MOVE_IN"))
           .andExpect(jsonPath("$.readings[0].photoFileId").doesNotExist());

        assertThat(count("select count(*) from meter_reading where contract_id = ? and kind = 'MOVE_IN'", contract))
                .isEqualTo(2);
        assertThat(contractVersion(contract)).isEqualTo(version);
        assertThat(count("select count(*) from outbox_event")).isEqualTo(outbox);

        // Lặp lại đúng nội dung: 200, không ghi gì.
        long readingVersions = count("select coalesce(sum(version), 0) from meter_reading");
        putMoveIn(contract, version, "[" + reading(electricity, "2740", "2026-11-16") + ","
                + reading(water, "198", "2026-11-16") + "]").andExpect(status().isOk());
        assertThat(count("select coalesce(sum(version), 0) from meter_reading")).isEqualTo(readingVersions);

        mvc.perform(get("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[?(@.type=='ELECTRICITY')].latestReading.value").value(2740))
           .andExpect(jsonPath("$[?(@.type=='WATER')].latestReading.readingDate").value("2026-11-16"));

        putMoveIn(contract, version + 7, "[]").andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
    }

    @Test void moveInReadingForMeterOfAnotherUnitIs400() throws Exception {
        createMeter(unitId, "ELECTRICITY");
        UUID foreign = createMeter(otherUnitId, "ELECTRICITY");
        UUID contract = activeContract(unitId, "2026-11-16");

        putMoveIn(contract, contractVersion(contract), "[" + reading(foreign, "10", "2026-11-16") + "]")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("METER_NOT_IN_UNIT"));
        putMoveIn(contract, contractVersion(contract), "[" + reading(UUID.randomUUID(), "10", "2026-11-16") + "]")
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("METER_NOT_FOUND"));
        assertThat(count("select count(*) from meter_reading")).isZero();
    }

    @Test void moveInReadingOnDraftContractIs409() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID contract = draft(unitId, "2026-11-16");
        putMoveIn(contract, contractVersion(contract), "[" + reading(electricity, "10", "2026-11-16") + "]")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
        putMoveIn(UUID.randomUUID(), 0, "[]")
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }

    @Test void getMoveInReadings() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID water = createMeter(unitId, "WATER");
        UUID contract = activeContract(unitId, "2026-11-16");
        String path = "/v1/contracts/" + contract + "/move-in-readings";

        mvc.perform(get(path).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        putMoveIn(contract, contractVersion(contract), "[" + reading(water, "198", "2026-11-16") + ","
                + reading(electricity, "2740", "2026-11-16") + "]").andExpect(status().isOk());
        // Theo loại đồng hồ: điện trước nước.
        mvc.perform(get(path).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[0].meterId").value(electricity.toString()))
           .andExpect(jsonPath("$[0].type").value("ELECTRICITY"))
           .andExpect(jsonPath("$[0].value").value(2740))
           .andExpect(jsonPath("$[0].readingDate").value("2026-11-16"))
           .andExpect(jsonPath("$[0].hasPhoto").value(false))
           .andExpect(jsonPath("$[0].version").value(0))
           .andExpect(jsonPath("$[1].meterId").value(water.toString()))
           .andExpect(jsonPath("$[1].type").value("WATER"))
           .andExpect(jsonPath("$[1].value").value(198));

        // Hợp đồng đã báo trả vẫn đọc được (biên bản trả phòng so với chỉ số lúc nhận).
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"2027-01-31\",\"version\":" + contractVersion(contract) + "}"))
           .andExpect(status().isOk());
        mvc.perform(get(path).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

        UUID draft = draft(unitId, "2027-03-01");
        mvc.perform(get("/v1/contracts/" + draft + "/move-in-readings").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
        mvc.perform(get("/v1/contracts/" + UUID.randomUUID() + "/move-in-readings").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
        mvc.perform(get(path).with(TestJwt.withRoles("TENANT"))).andExpect(status().isForbidden());
        mvc.perform(get(path).with(TestJwt.withRoles("OWNER_VIEWER"))).andExpect(status().isForbidden());
    }

    @Test void moveInReadingDateOutOfWindowIs400() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID contract = activeContract(unitId, "2026-11-16");
        long version = contractVersion(contract);
        // Cửa sổ: từ 09/11 (7 ngày trước 16/11) đến hôm nay 04/12.
        for (String date : new String[] {"2026-11-08", "2026-12-05"}) {
            putMoveIn(contract, version, "[" + reading(electricity, "10", date) + "]")
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        putMoveIn(contract, version, "[" + reading(electricity, "10", "2026-11-09") + "]").andExpect(status().isOk());
        putMoveIn(contract, version, "[" + reading(electricity, "10", "2026-12-04") + "]").andExpect(status().isOk());
        assertThat(count("select count(*) from meter_reading")).isEqualTo(1);
    }

    @Test void moveInReadingCanBeCorrectedUnlessCoveredByIssuedReceivable() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID water = createMeter(unitId, "WATER");
        UUID contract = activeContract(unitId, "2026-11-16");
        long version = contractVersion(contract);
        putMoveIn(contract, version, "[" + reading(electricity, "2740", "2026-11-16") + ","
                + reading(water, "198", "2026-11-16") + "]").andExpect(status().isOk());

        // Sửa chỉ số điện, bỏ đồng hồ nước khỏi bộ (bộ mới thay cả bộ cũ).
        putMoveIn(contract, version, "[" + reading(electricity, "2704", "2026-11-17") + "]")
           .andExpect(status().isOk()).andExpect(jsonPath("$.readings.length()").value(1))
           .andExpect(jsonPath("$.readings[0].value").value(2704))
           .andExpect(jsonPath("$.readings[0].readingDate").value("2026-11-17"));
        assertThat(count("select count(*) from meter_reading")).isEqualTo(1);

        // Có bản tính PERIOD (kế hoạch 2c, việc 10): vẫn sửa được khi bản tính phủ lần đọc kỳ đầu chưa phát hành;
        // đã phát hành thì chỉ quản trị.
        UUID period = UUID.randomUUID();
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, closed_at,
                                            receivable_count, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, '2026-11', '2026-11-25', 'CLOSED', now(), 1, 0, now(), 't', now(), 't')""",
                period, propertyId);
        UUID receivable = UUID.randomUUID();
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, schedule_kind, due_day, rent_timing, issue_day, total_vnd,
                                        created_at, created_by, updated_at, updated_by)
                values (?, ?, 'PERIOD', ?, 1, '2026-11-26', '2026-12-05', false, 'FIXED_DAY', 5, 'PREPAID', 26, 0,
                        now(), 't', now(), 't')""", receivable, contract, period);
        putMoveIn(contract, version, "[" + reading(electricity, "2705", "2026-11-17") + "]")
           .andExpect(status().isOk());
        assertThat(count("select value from meter_reading where meter_id = ?", electricity)).isEqualTo(2705);

        jdbc.update("""
                insert into meter_reading (id, meter_id, kind, contract_id, period_id, reading_date, value, usage,
                                           version, created_at, created_by, updated_at, updated_by)
                values (?, ?, 'PERIOD', ?, ?, '2026-11-25', 2770, 65, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), electricity, contract, period);
        jdbc.update("update receivable set invoice_status = 'ISSUED', issued_calc_no = 1, invoice_version = 1 "
                + "where id = ?", receivable);
        putMoveIn(contract, version, "[" + reading(electricity, "2706", "2026-11-17") + "]")
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(count("select value from meter_reading where meter_id = ? and kind = 'MOVE_IN'", electricity))
                .isEqualTo(2705);
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[" + reading(electricity, "2706", "2026-11-17") + "],\"version\":" + version
                        + "}"))
           .andExpect(status().isOk());
        assertThat(count("select usage from meter_reading where meter_id = ? and kind = 'PERIOD'", electricity))
                .isEqualTo(64);
        assertThat(jdbc.queryForObject("select needs_recalc from receivable where id = ?", Boolean.class, receivable))
                .isTrue();
        assertThat(count("select calc_no from receivable where id = ?", receivable)).isEqualTo(1);
    }

    @Test void photoRoundTripAndReplacement() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID contract = activeContract(unitId, "2026-11-16");
        String json = putMoveIn(contract, contractVersion(contract), "[" + reading(electricity, "2740", "2026-11-16")
                + "]").andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String readingId = JsonPath.read(json, "$.readings[0].id");

        // Ảnh đầu: xin đường, tải, báo xong; chưa báo xong thì chưa gắn vào lần đọc.
        byte[] first = randomBytes(1024);
        String ticket1 = requestPhoto(readingId, "image/jpeg", first.length);
        String file1 = JsonPath.read(ticket1, "$.fileId");
        assertThat(photoOf(readingId)).isNull();
        assertThat(upload(ticket1, first)).isEqualTo(200);
        complete(file1);
        assertThat(photoOf(readingId)).isEqualTo(file1);
        mvc.perform(get("/v1/units/" + unitId + "/meters").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$[0].latestReading.photoFileId").value(file1));
        mvc.perform(get("/v1/files/" + file1 + "/download-url").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk());
        String key1 = keyOf(file1);

        // Báo xong lại: không đổi gì.
        complete(file1);
        assertThat(photoOf(readingId)).isEqualTo(file1);

        // Sửa chỉ số không làm mất ảnh.
        putMoveIn(contract, contractVersion(contract), "[" + reading(electricity, "2741", "2026-11-16") + "]")
           .andExpect(status().isOk()).andExpect(jsonPath("$.readings[0].photoFileId").value(file1));

        // Ảnh mới thay ảnh cũ: bản ghi và tệp cũ trên kho bị xóa.
        byte[] second = randomBytes(2048);
        String ticket2 = requestPhoto(readingId, "image/png", second.length);
        String file2 = JsonPath.read(ticket2, "$.fileId");
        assertThat(upload(ticket2, second)).isEqualTo(200);
        assertThat(photoOf(readingId)).isEqualTo(file1);
        complete(file2);
        assertThat(photoOf(readingId)).isEqualTo(file2);
        assertThat(count("select count(*) from stored_file where id = ?", UUID.fromString(file1))).isZero();
        assertThat(exists(key1)).isFalse();
        assertThat(count("select count(*) from stored_file where owner_type = 'METER_READING' and owner_id = ?",
                UUID.fromString(readingId))).isEqualTo(1);

        // Xóa ảnh (STAFF được, Q-53): lần đọc về không ảnh.
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete("/v1/files/" + file2)
                .with(TestJwt.withRoles("STAFF"))).andExpect(status().isNoContent());
        assertThat(photoOf(readingId)).isNull();

        // Bỏ lần đọc khỏi bộ thì ảnh đi theo.
        byte[] third = randomBytes(512);
        String ticket3 = requestPhoto(readingId, "image/heic", third.length);
        String file3 = JsonPath.read(ticket3, "$.fileId");
        upload(ticket3, third);
        complete(file3);
        putMoveIn(contract, contractVersion(contract), "[]").andExpect(status().isOk());
        assertThat(count("select count(*) from stored_file where id = ?", UUID.fromString(file3))).isZero();

        // Lần đọc không còn: xin ảnh 404; kiểu không cho phép 400.
        mvc.perform(post("/v1/meter-readings/" + readingId + "/photo").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"contentType\":\"image/jpeg\",\"sizeBytes\":10}"))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("READING_NOT_FOUND"));
    }

    @Test void photoRejectsWrongTypeAndTooLarge() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID contract = activeContract(unitId, "2026-11-16");
        String json = putMoveIn(contract, contractVersion(contract), "[" + reading(electricity, "1", "2026-11-16")
                + "]").andReturn().getResponse().getContentAsString();
        String readingId = JsonPath.read(json, "$.readings[0].id");
        mvc.perform(post("/v1/meter-readings/" + readingId + "/photo").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"contentType\":\"application/pdf\",\"sizeBytes\":10}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
        mvc.perform(post("/v1/meter-readings/" + readingId + "/photo").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"contentType\":\"image/jpeg\",\"sizeBytes\":10485761}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
    }

    @Test void negativeOrFractionalValueIs400() throws Exception {
        UUID electricity = createMeter(unitId, "ELECTRICITY");
        UUID contract = activeContract(unitId, "2026-11-16");
        long version = contractVersion(contract);
        for (String value : new String[] {"-1", "12.5", "2740.5", "1000000000000000"}) {
            putMoveIn(contract, version, "[" + reading(electricity, value, "2026-11-16") + "]")
               .andExpect(status().isBadRequest());
        }
        putMoveIn(contract, version, "[" + reading(electricity, "1", "2026-11-16") + ","
                + reading(electricity, "2", "2026-11-16") + "]")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(count("select count(*) from meter_reading")).isZero();
    }

    private String requestPhoto(String readingId, String contentType, long size) throws Exception {
        return mvc.perform(post("/v1/meter-readings/" + readingId + "/photo").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"contentType\":\"" + contentType + "\",\"sizeBytes\":" + size + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private void complete(String fileId) throws Exception {
        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk());
    }

    private String photoOf(String readingId) {
        return jdbc.queryForObject("select photo_file_id::text from meter_reading where id = ?", String.class,
                UUID.fromString(readingId));
    }

    private String keyOf(String fileId) {
        return jdbc.queryForObject("select object_key from stored_file where id = ?", String.class,
                UUID.fromString(fileId));
    }

    private static boolean exists(String key) {
        try (var s3 = admin()) {
            s3.headObject(b -> b.bucket(BUCKET).key(key));
            return true;
        } catch (software.amazon.awssdk.services.s3.model.NoSuchKeyException e) {
            return false;
        }
    }

    private static byte[] randomBytes(int size) {
        byte[] data = new byte[size];
        ThreadLocalRandom.current().nextBytes(data);
        return data;
    }

    private static int upload(String ticketJson, byte[] data) throws Exception {
        Map<String, String> headers = JsonPath.read(ticketJson, "$.headers");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(JsonPath.read(ticketJson, "$.url")))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach((name, value) -> {
            if (!name.equalsIgnoreCase("content-length")) {
                request.header(name, value);
            }
        });
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
