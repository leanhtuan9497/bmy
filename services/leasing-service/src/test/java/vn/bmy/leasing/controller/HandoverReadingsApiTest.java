package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/**
 * Chỉ số đồng hồ của biên bản bàn giao (kế hoạch 2d, việc 4; Q-18, Q-55): biên bản nhận phòng ghi lần đọc nhận phòng
 * qua đúng đường của {@code PUT /v1/contracts/{id}/move-in-readings}; biên bản trả phòng ghi lần đọc {@code MOVE_OUT},
 * và khóa biên bản trả phòng đòi đủ lần đọc cho mọi đồng hồ đang dùng. Hôm nay là 04/12/2026
 * ({@link ActivationApiTest.FixedClock}).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class HandoverReadingsApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID property;

    @BeforeEach void setUp() {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        property = data.property("Tòa Bình Minh", true);
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private UUID tenant() throws Exception {
        return data.tenant("Bùi Gia Huy", "0903123458");
    }

    private String createHandover(UUID contract, String kind, String performedOn) throws Exception {
        String json = mvc.perform(post("/v1/contracts/" + contract + "/handovers").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"kind\":\"" + kind + "\",\"performedOn\":\"" + performedOn
                        + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private long version(String handoverId) {
        return jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class, handoverId);
    }

    private static String item(UUID meter, long value) {
        return "{\"meterId\":\"" + meter + "\",\"value\":" + value + "}";
    }

    private static String replacedItem(UUID meter, long value, long oldFinal, long newStart) {
        return "{\"meterId\":\"" + meter + "\",\"value\":" + value + ",\"replaced\":true,\"oldFinalValue\":" + oldFinal
                + ",\"newStartValue\":" + newStart + "}";
    }

    private ResultActions putReadings(String handoverId, long version, String... items) throws Exception {
        return mvc.perform(put("/v1/handovers/" + handoverId + "/readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[" + String.join(",", items) + "],\"version\":" + version + "}"));
    }

    private ResultActions lock(String handoverId, String note) throws Exception {
        return mvc.perform(post("/v1/handovers/" + handoverId + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"lockNote\":\"" + note + "\",\"version\":" + version(handoverId) + "}"));
    }

    private void giveNotice(UUID contract, String moveOutDate) throws Exception {
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"" + moveOutDate + "\",\"version\":" + version + "}"))
                .andExpect(status().isOk());
    }

    /** P.201 như dữ liệu mẫu mục 7: vào 01/05, kỳ 11 đã chốt (điện 5.440, nước 414), đã báo trả, ngày ra 30/11. */
    private record P201(UUID contract, UUID electricity, UUID water) {
    }

    private P201 p201() throws Exception {
        UUID unit = data.unit(property, "P.201");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID water = data.meter(unit, "WATER");
        UUID contract = data.activeContract(unit, tenant(), "2026-05-01");
        // Một lần PUT cho cả hai đồng hồ (PUT thay cả bộ).
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + electricity + "\",\"value\":3000,\"readingDate\":"
                        + "\"2026-05-01\"},{\"meterId\":\"" + water + "\",\"value\":300,\"readingDate\":\"2026-05-01\"}]"
                        + ",\"version\":" + jdbc.queryForObject("select version from contract where id = ?",
                                Long.class, contract) + "}"))
                .andExpect(status().isOk());
        UUID period = data.closedPeriod(property, "2026-11", "2026-11-25");
        data.periodReading(period, electricity, contract, 5440, 100L, "2026-11-25");
        data.periodReading(period, water, contract, 414, 12L, "2026-11-25");
        giveNotice(contract, "2026-11-30");
        return new P201(contract, electricity, water);
    }

    @Test void checkInReadingsBecomeMoveInReadings() throws Exception {
        UUID unit = data.unit(property, "P.304");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID water = data.meter(unit, "WATER");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-16");
        String handover = createHandover(contract, "CHECK_IN", "2026-11-16");
        long contractVersion = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);

        putReadings(handover, version(handover), item(electricity, 2740), item(water, 198))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.readings.length()").value(2))
           .andExpect(jsonPath("$.readings[?(@.type=='ELECTRICITY')].value").value(2740))
           .andExpect(jsonPath("$.readings[?(@.type=='WATER')].value").value(198));

        mvc.perform(get("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[?(@.type=='ELECTRICITY')].value").value(2740))
           .andExpect(jsonPath("$[?(@.type=='ELECTRICITY')].readingDate").value("2026-11-16"))
           .andExpect(jsonPath("$[?(@.type=='ELECTRICITY')].id").isNotEmpty())
           .andExpect(jsonPath("$[?(@.type=='WATER')].value").value(198));
        assertThat(data.count("select count(*) from meter_reading where kind = 'MOVE_IN' and handover_id = ?::uuid",
                handover)).isEqualTo(2);
        // Hợp đồng không đổi dòng (như PUT move-in-readings).
        assertThat(jdbc.queryForObject("select version from contract where id = ?", Long.class, contract))
                .isEqualTo(contractVersion);

        mvc.perform(get("/v1/handovers/" + handover).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.readings.length()").value(2));

        // Gửi lại đúng như đã lưu: 200, không ghi, phiên bản biên bản giữ nguyên.
        putReadings(handover, version(handover), item(electricity, 2740), item(water, 198))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        // Bỏ nước: bộ thay cả bộ như PUT của hợp đồng.
        putReadings(handover, version(handover), item(electricity, 2745))
           .andExpect(status().isOk()).andExpect(jsonPath("$.readings.length()").value(1));
        assertThat(data.count("select count(*) from meter_reading where contract_id = ?", contract)).isEqualTo(1);
    }

    @Test void checkInReadingsFollowTheContractRules() throws Exception {
        UUID unit = data.unit(property, "P.304");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID otherUnit = data.unit(property, "P.305");
        UUID foreign = data.meter(otherUnit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-16");
        String handover = createHandover(contract, "CHECK_IN", "2026-11-16");

        putReadings(handover, version(handover), item(foreign, 10))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("METER_NOT_IN_UNIT"));
        putReadings(handover, version(handover), item(electricity, 10), item(electricity, 11))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        putReadings(handover, version(handover), replacedItem(electricity, 20, 15, 1))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        putReadings(handover, version(handover) + 5, item(electricity, 10))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        assertThat(data.count("select count(*) from meter_reading")).isZero();
    }

    @Test void checkOutReadingsBecomeMoveOutReadings() throws Exception {
        P201 p = p201();
        String handover = createHandover(p.contract(), "CHECK_OUT", "2026-11-30");

        putReadings(handover, version(handover), item(p.electricity(), 5475), item(p.water(), 416))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.readings.length()").value(2))
           .andExpect(jsonPath("$.readings[?(@.type=='ELECTRICITY')].value").value(5475))
           .andExpect(jsonPath("$.readings[?(@.type=='WATER')].value").value(416));

        assertThat(data.count("""
                select count(*) from meter_reading where kind = 'MOVE_OUT' and contract_id = ? and handover_id = ?::uuid
                  and reading_date = date '2026-11-30' and usage is null and period_id is null""",
                p.contract(), handover)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select value from meter_reading where kind = 'MOVE_OUT' and meter_id = ?",
                Long.class, p.electricity())).isEqualTo(5475L);
        // Lần đọc nhận phòng và kỳ không đổi.
        assertThat(data.count("select count(*) from meter_reading where kind = 'MOVE_IN'")).isEqualTo(2);
        assertThat(data.count("select count(*) from meter_reading where kind = 'PERIOD'")).isEqualTo(2);

        // Gửi lại đúng như đã lưu: không ghi.
        putReadings(handover, version(handover), item(p.electricity(), 5475), item(p.water(), 416))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        // Sửa một chỉ số: ghi đè, vẫn một lần đọc mỗi đồng hồ.
        putReadings(handover, version(handover), item(p.electricity(), 5480), item(p.water(), 416))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertThat(data.count("select count(*) from meter_reading where kind = 'MOVE_OUT'")).isEqualTo(2);
        assertThat(jdbc.queryForObject("select value from meter_reading where kind = 'MOVE_OUT' and meter_id = ?",
                Long.class, p.electricity())).isEqualTo(5480L);

        UUID electricityMoveOut = jdbc.queryForObject(
                "select id from meter_reading where kind = 'MOVE_OUT' and meter_id = ?", UUID.class, p.electricity());
        assertThat(electricityMoveOut).isNotNull();
        // MeterService.moveOutReading dùng lại ở việc quyết toán; ở đây chỉ kiểm qua GET.
        mvc.perform(get("/v1/handovers/" + handover).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.readings[?(@.type=='ELECTRICITY')].id").value(electricityMoveOut.toString()));
    }

    @Test void moveOutBelowLatestReadingIs400() throws Exception {
        P201 p = p201();
        String handover = createHandover(p.contract(), "CHECK_OUT", "2026-11-30");

        putReadings(handover, version(handover), item(p.electricity(), 5439), item(p.water(), 416))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        assertThat(data.count("select count(*) from meter_reading where kind = 'MOVE_OUT'")).isZero();

        // Đúng bằng lần đọc gần nhất thì được. Thay đồng hồ (replaced) thì không xét bằng chỉ số mới.
        putReadings(handover, version(handover), item(p.electricity(), 5440), replacedItem(p.water(), 25, 420, 10))
           .andExpect(status().isOk());
        assertThat(jdbc.queryForObject(
                "select old_final_value from meter_reading where kind = 'MOVE_OUT' and meter_id = ?", Long.class,
                p.water())).isEqualTo(420L);
        // Chỉ số cuối của đồng hồ cũ vẫn không nhỏ hơn lần đọc trước.
        putReadings(handover, version(handover), item(p.electricity(), 5440), replacedItem(p.water(), 25, 413, 10))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
    }

    @Test void moveOutWithoutAnyEarlierPeriodUsesMoveInAsLowerBound() throws Exception {
        UUID unit = data.unit(property, "P.202");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-01");
        data.moveIn(contract, electricity, 1000, "2026-11-01");
        giveNotice(contract, "2026-11-30");
        String handover = createHandover(contract, "CHECK_OUT", "2026-11-30");

        putReadings(handover, version(handover), item(electricity, 999))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        putReadings(handover, version(handover), item(electricity, 1000)).andExpect(status().isOk());
    }

    @Test void lockingCheckOutWithoutAllMeterReadingsIs409() throws Exception {
        P201 p = p201();
        String handover = createHandover(p.contract(), "CHECK_OUT", "2026-11-30");

        lock(handover, "Khách không ký")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HANDOVER_INCOMPLETE"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("ELECTRICITY")))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("WATER")));

        putReadings(handover, version(handover), item(p.electricity(), 5475)).andExpect(status().isOk());
        lock(handover, "Khách không ký")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HANDOVER_INCOMPLETE"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("WATER")))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.not(
                   org.hamcrest.Matchers.containsString("ELECTRICITY"))));
        assertThat(jdbc.queryForObject("select status from handover where id = ?::uuid", String.class, handover))
                .isEqualTo("DRAFT");

        putReadings(handover, version(handover), item(p.electricity(), 5475), item(p.water(), 416))
           .andExpect(status().isOk());
        lock(handover, "Khách không ký").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("LOCKED"));
    }

    @Test void lockingCheckOutOfUnitWithoutActiveMetersNeedsNoReadings() throws Exception {
        UUID unit = data.unit(property, "P.203");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-01");
        giveNotice(contract, "2026-11-30");
        String handover = createHandover(contract, "CHECK_OUT", "2026-11-30");
        lock(handover, "Khách không ký").andExpect(status().isOk());
    }

    @Test void lockingCheckInDoesNotNeedReadings() throws Exception {
        UUID unit = data.unit(property, "P.304");
        data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-16");
        String handover = createHandover(contract, "CHECK_IN", "2026-11-16");
        lock(handover, "Khách không ký").andExpect(status().isOk());
    }

    @Test void readingsOnLockedHandoverAre409() throws Exception {
        UUID unit = data.unit(property, "P.304");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-16");
        String handover = createHandover(contract, "CHECK_IN", "2026-11-16");
        lock(handover, "Khách không ký").andExpect(status().isOk());

        putReadings(handover, version(handover), item(electricity, 2740))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HANDOVER_LOCKED"));
        assertThat(data.count("select count(*) from meter_reading")).isZero();
    }

    @Test void moveOutReadingsOnLockedHandoverAre409() throws Exception {
        UUID unit = data.unit(property, "P.203");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-01");
        giveNotice(contract, "2026-11-30");
        String handover = createHandover(contract, "CHECK_OUT", "2026-11-30");
        lock(handover, "Khách không ký").andExpect(status().isOk());
        putReadings(handover, version(handover))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HANDOVER_LOCKED"));
    }

    /** Phán quyết R4: lần đọc nhận phòng nhập được khi hợp đồng đã báo trả (NOTICE_GIVEN), cả hai đường. */
    @Test void moveInReadingsAreAllowedWhenNoticeGiven() throws Exception {
        UUID unit = data.unit(property, "P.304");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID water = data.meter(unit, "WATER");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-16");
        giveNotice(contract, "2026-12-31");

        long contractVersion = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + electricity + "\",\"value\":2740,\"readingDate\":"
                        + "\"2026-11-16\"}],\"version\":" + contractVersion + "}"))
           .andExpect(status().isOk());

        String handover = createHandover(contract, "CHECK_IN", "2026-11-16");
        putReadings(handover, version(handover), item(electricity, 2740), item(water, 198))
           .andExpect(status().isOk()).andExpect(jsonPath("$.readings.length()").value(2));
        assertThat(data.count("select count(*) from meter_reading where kind = 'MOVE_IN' and handover_id = ?::uuid",
                handover)).isEqualTo(2);
    }

    private ResultActions putContractMoveIn(UUID contract, String... items) throws Exception {
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        return mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[" + String.join(",", items) + "],\"version\":" + version + "}"));
    }

    private static String moveInItem(UUID meter, long value) {
        return "{\"meterId\":\"" + meter + "\",\"value\":" + value + ",\"readingDate\":\"2026-11-01\"}";
    }

    @Test void moveInAboveMoveOutIsRejected() throws Exception {
        UUID unit = data.unit(property, "P.202");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-01");
        data.moveIn(contract, electricity, 1000, "2026-11-01");
        giveNotice(contract, "2026-11-30");
        String checkOut = createHandover(contract, "CHECK_OUT", "2026-11-30");
        putReadings(checkOut, version(checkOut), item(electricity, 1500)).andExpect(status().isOk());
        String checkIn = createHandover(contract, "CHECK_IN", "2026-11-01");

        // Đường hợp đồng và đường biên bản nhận phòng: cùng quy tắc, cùng mã lỗi.
        putContractMoveIn(contract, moveInItem(electricity, 1501))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        putReadings(checkIn, version(checkIn), item(electricity, 1501))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        assertThat(jdbc.queryForObject("select value from meter_reading where kind = 'MOVE_IN'", Long.class))
                .isEqualTo(1000L);
        // Bằng thì được; nhỏ hơn thì được.
        putContractMoveIn(contract, moveInItem(electricity, 1500)).andExpect(status().isOk());
        putReadings(checkIn, version(checkIn), item(electricity, 900)).andExpect(status().isOk());

        // Bỏ lần đọc nhận phòng khi đã có lần đọc trả phòng: từ chối (lần đọc trả phòng mất mốc).
        putContractMoveIn(contract)
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOVE_IN_READING_IN_USE"));
        putReadings(checkIn, version(checkIn))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("MOVE_IN_READING_IN_USE"));
        assertThat(data.count("select count(*) from meter_reading where kind = 'MOVE_IN'")).isEqualTo(1);
    }

    /** Lần đọc trả phòng có thay đồng hồ: so chỉ số cuối của đồng hồ cũ với mốc nhận phòng. */
    @Test void moveInIsComparedWithOldFinalValueOfReplacedMoveOut() throws Exception {
        UUID unit = data.unit(property, "P.202");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-01");
        data.moveIn(contract, electricity, 1000, "2026-11-01");
        giveNotice(contract, "2026-11-30");
        String checkOut = createHandover(contract, "CHECK_OUT", "2026-11-30");
        putReadings(checkOut, version(checkOut), replacedItem(electricity, 20, 1500, 10)).andExpect(status().isOk());

        putContractMoveIn(contract, moveInItem(electricity, 1501))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        putContractMoveIn(contract, moveInItem(electricity, 1500)).andExpect(status().isOk());
    }

    /** Đã có lần đọc kỳ thì quy tắc sẵn có (mốc không vượt lần đọc kỳ đầu) vẫn giữ, cùng mã lỗi. */
    @Test void moveInAbovePeriodReadingStaysRejected() throws Exception {
        P201 p = p201();
        putContractMoveIn(p.contract(), moveInItem(p.electricity(), 5441), moveInItem(p.water(), 300))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
    }

    /** Gửi đúp cùng lúc: không có 5xx, chỉ còn một bộ lần đọc trả phòng. */
    @Test void concurrentCheckOutReadingsNeverFailWith5xx() throws Exception {
        P201 p = p201();
        String handover = createHandover(p.contract(), "CHECK_OUT", "2026-11-30");
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 6; round++) {
                jdbc.update("delete from meter_reading where kind = 'MOVE_OUT'");
                long version = version(handover);
                java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
                java.util.List<java.util.concurrent.Future<Integer>> results = new java.util.ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    long electricity = 5475 + i;
                    results.add(pool.submit(() -> {
                        go.await();
                        return putReadings(handover, version, item(p.electricity(), electricity),
                                item(p.water(), 416)).andReturn().getResponse().getStatus();
                    }));
                }
                go.countDown();
                int ok = 0;
                for (var result : results) {
                    int status = result.get();
                    assertThat(status).as("round " + round).isLessThan(500);
                    if (status == 200) {
                        ok++;
                    } else {
                        assertThat(status).isEqualTo(409);
                    }
                }
                assertThat(ok).isEqualTo(1);
                assertThat(data.count("select count(*) from meter_reading where kind = 'MOVE_OUT'")).isEqualTo(2);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * Kế hoạch 2d, việc 7: đường chỉ số trả phòng khóa dòng hợp đồng sau biên bản (thứ tự H → C), nên không đan xen với
     * đường chỉ số nhận phòng (khóa C). Mốc 1.000, trả phòng 1.500; cùng lúc nhận phòng 1.400 và trả phòng 1.300: không
     * bao giờ cả hai cùng được (sẽ thành mốc cao hơn chỉ số lúc trả).
     */
    @Test void moveInAndMoveOutWritesDoNotSkew() throws Exception {
        UUID unit = data.unit(property, "P.205");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-01");
        data.moveIn(contract, electricity, 1000, "2026-11-01");
        giveNotice(contract, "2026-11-30");
        String checkOut = createHandover(contract, "CHECK_OUT", "2026-11-30");
        putReadings(checkOut, version(checkOut), item(electricity, 1500)).andExpect(status().isOk());
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 10; round++) {
                jdbc.update("update meter_reading set value = 1000 where kind = 'MOVE_IN' and contract_id = ?",
                        contract);
                jdbc.update("update meter_reading set value = 1500 where kind = 'MOVE_OUT' and contract_id = ?",
                        contract);
                long handoverVersion = version(checkOut);
                java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
                java.util.concurrent.Future<Integer> moveIn = pool.submit(() -> {
                    go.await();
                    return putContractMoveIn(contract, moveInItem(electricity, 1400)).andReturn().getResponse()
                            .getStatus();
                });
                java.util.concurrent.Future<Integer> moveOut = pool.submit(() -> {
                    go.await();
                    return putReadings(checkOut, handoverVersion, item(electricity, 1300)).andReturn().getResponse()
                            .getStatus();
                });
                go.countDown();
                int in = moveIn.get();
                int out = moveOut.get();
                String context = "lượt " + round + ": " + in + " / " + out;
                assertThat(in).as(context).isLessThan(500);
                assertThat(out).as(context).isLessThan(500);
                assertThat(in == 200 && out == 200).as(context).isFalse();
                long base = jdbc.queryForObject("select value from meter_reading where kind = 'MOVE_IN' "
                        + "and contract_id = ?", Long.class, contract);
                long end = jdbc.queryForObject("select value from meter_reading where kind = 'MOVE_OUT' "
                        + "and contract_id = ?", Long.class, contract);
                assertThat(base).as(context).isLessThanOrEqualTo(end);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void readingsOnAppendixAre400() throws Exception {
        UUID unit = data.unit(property, "P.304");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenant(), "2026-11-16");
        String handover = createHandover(contract, "CHECK_IN", "2026-11-16");
        lock(handover, "Khách không ký").andExpect(status().isOk());
        String appendix = JsonPath.read(mvc.perform(post("/v1/handovers/" + handover + "/appendices")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        putReadings(appendix, version(appendix), item(electricity, 2740))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
