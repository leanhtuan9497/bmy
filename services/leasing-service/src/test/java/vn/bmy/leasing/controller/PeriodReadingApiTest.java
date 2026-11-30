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
 * Nhập chỉ số của kỳ, mốc trước, thay đồng hồ, cảnh báo bất thường (kế hoạch 2c, việc 5; Q-18, Q-19, Q-55). Số
 * liệu theo {@code du-lieu-mau.md} mục 5. Hôm nay là 04/12/2026 ({@link ActivationApiTest.FixedClock}); kỳ 11 đọc
 * ngày 25/11; kỳ 9, 10 là lịch sử chèn thẳng ở trạng thái đã chốt.
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class PeriodReadingApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID propertyId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        propertyId = data.property("Tòa Bình Minh", true);
        tenantId = data.tenant("Hoàng Mai Chi", "0903000203");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private ResultActions enter(UUID period, UUID meter, String body) throws Exception {
        return mvc.perform(put("/v1/periods/" + period + "/readings/" + meter).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private static String value(long value, String date, Long version) {
        return "{\"value\":" + value + ",\"readingDate\":\"" + date + "\""
                + (version == null ? "" : ",\"version\":" + version) + "}";
    }

    private ResultActions confirm(String readingId, long version) throws Exception {
        return mvc.perform(post("/v1/meter-readings/" + readingId + "/confirm-anomaly")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"version\":" + version + "}"));
    }

    private static String id(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.reading.id");
    }

    /** P.203 với kỳ 9, 10 đã chốt: điện 4.047 → 4.182 (135). Trả {hợp đồng, đồng hồ điện}. */
    private UUID[] p203WithHistory() throws Exception {
        UUID unit = data.unit(propertyId, "P.203");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenantId, "2026-05-01");
        UUID p9 = data.closedPeriod(propertyId, "2026-09", "2026-09-25");
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReading(p9, meter, contract, 4047, null, "2026-09-25");
        data.periodReading(p10, meter, contract, 4182, 135L, "2026-10-25");
        return new UUID[] {contract, meter};
    }

    /** P.305 cùng cơ sở, kỳ 10: điện 6.118 với lượng dùng 138. */
    private UUID p305WithHistory() throws Exception {
        UUID unit = data.unit(propertyId, "P.305");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenantId, "2026-08-01");
        UUID p10 = jdbc.queryForObject(
                "select id from billing_period where property_id = ? and period_month = '2026-10'", UUID.class,
                propertyId);
        data.periodReading(p10, meter, contract, 6118, 138L, "2026-10-25");
        return meter;
    }

    @Test void enterReadingComputesUsageFromPreviousPeriod() throws Exception {
        UUID[] p203 = p203WithHistory();
        UUID period = data.openPeriod(propertyId, "2026-11");

        enter(period, p203[1], value(4327, "2026-11-25", null))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.meterId").value(p203[1].toString()))
           .andExpect(jsonPath("$.previous.value").value(4182))
           .andExpect(jsonPath("$.previous.date").value("2026-10-25"))
           .andExpect(jsonPath("$.reading.value").value(4327))
           .andExpect(jsonPath("$.reading.readingDate").value("2026-11-25"))
           .andExpect(jsonPath("$.reading.usage").value(145))
           .andExpect(jsonPath("$.reading.anomaly").value(false))
           .andExpect(jsonPath("$.reading.replaced").value(false))
           .andExpect(jsonPath("$.reading.hasPhoto").value(false))
           .andExpect(jsonPath("$.reading.version").value(0));

        assertThat(data.count("select usage from meter_reading where period_id = ?", period)).isEqualTo(145);
        assertThat(jdbc.queryForObject("select contract_id from meter_reading where period_id = ?", UUID.class,
                period)).isEqualTo(p203[0]);

        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.units[0].meters[0].reading.usage").value(145))
           .andExpect(jsonPath("$.missingReadings").value(0));

        // Ngày đọc: từ 7 ngày trước ngày đọc của kỳ (18/11) đến hôm nay (04/12).
        for (String date : new String[] {"2026-11-17", "2026-12-05"}) {
            enter(period, p203[1], value(4327, date, 0L))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        // Có phần lẻ: từ chối, không cắt.
        enter(period, p203[1], "{\"value\":4327.5,\"readingDate\":\"2026-11-25\",\"version\":0}")
           .andExpect(status().isBadRequest());
        enter(period, p203[1], value(4327, "2026-11-18", 0L)).andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.version").value(1));
    }

    @Test void firstPeriodUsesMoveInReading() throws Exception {
        UUID unit = data.unit(propertyId, "P.304");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenantId, "2026-11-16");
        data.moveIn(contract, meter, 2740, "2026-11-16");
        UUID period = data.openPeriod(propertyId, "2026-11");

        enter(period, meter, value(2770, "2026-11-25", null))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.previous.value").value(2740))
           .andExpect(jsonPath("$.previous.date").value("2026-11-16"))
           .andExpect(jsonPath("$.reading.usage").value(30))
           .andExpect(jsonPath("$.reading.anomaly").value(false));
    }

    @Test void readingWithoutBaselineIsAcceptedWithoutUsage() throws Exception {
        UUID unit = data.unit(propertyId, "P.304");
        UUID meter = data.meter(unit, "ELECTRICITY");
        data.activeContract(unit, tenantId, "2026-11-16");
        UUID period = data.openPeriod(propertyId, "2026-11");

        enter(period, meter, value(2770, "2026-11-25", null))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.previous").doesNotExist())
           .andExpect(jsonPath("$.reading.usage").doesNotExist())
           .andExpect(jsonPath("$.reading.anomaly").value(false));
    }

    @Test void decreasingReadingIsRejectedUnlessReplacement() throws Exception {
        UUID unit = data.unit(propertyId, "P.102");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenantId, "2026-11-16");
        data.moveIn(contract, meter, 5300, "2026-11-16");
        UUID period = data.openPeriod(propertyId, "2026-11");

        enter(period, meter, value(20, "2026-11-25", null))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        // Thay đồng hồ mà chỉ số cuối của đồng hồ cũ nhỏ hơn mốc trước, hay chỉ số mới nhỏ hơn chỉ số đầu: vẫn từ chối.
        enter(period, meter, "{\"value\":20,\"readingDate\":\"2026-11-25\",\"replaced\":true,"
                + "\"oldFinalValue\":5299,\"newStartValue\":0}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        enter(period, meter, "{\"value\":20,\"readingDate\":\"2026-11-25\",\"replaced\":true,"
                + "\"oldFinalValue\":5350,\"newStartValue\":21}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        // Thay đồng hồ thiếu một trong hai chỉ số, hoặc gửi chỉ số đồng hồ cũ mà không ghi thay: sai yêu cầu.
        enter(period, meter, "{\"value\":20,\"readingDate\":\"2026-11-25\",\"replaced\":true,\"oldFinalValue\":5350}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        enter(period, meter, "{\"value\":5400,\"readingDate\":\"2026-11-25\",\"oldFinalValue\":5350,"
                + "\"newStartValue\":0}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(data.count("select count(*) from meter_reading where period_id = ?", period)).isZero();

        // Q-18: đồng hồ cũ 5.300 → 5.350 (50), đồng hồ mới 0 → 20 (20): 70.
        enter(period, meter, "{\"value\":20,\"readingDate\":\"2026-11-25\",\"replaced\":true,"
                + "\"oldFinalValue\":5350,\"newStartValue\":0}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.replaced").value(true))
           .andExpect(jsonPath("$.reading.oldFinalValue").value(5350))
           .andExpect(jsonPath("$.reading.newStartValue").value(0))
           .andExpect(jsonPath("$.reading.usage").value(70));
    }

    @Test void anomalousReadingIsFlagged() throws Exception {
        UUID[] p203 = p203WithHistory();
        UUID p305 = p305WithHistory();
        UUID period = data.openPeriod(propertyId, "2026-11");

        // P.305: 262 so với 138 (+90%) → đánh dấu. P.203: 145 so với 135 → không.
        enter(period, p305, value(6380, "2026-11-25", null))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.usage").value(262))
           .andExpect(jsonPath("$.reading.anomaly").value(true))
           .andExpect(jsonPath("$.reading.anomalyConfirmed").value(false));
        enter(period, p203[1], value(4327, "2026-11-25", null))
           .andExpect(status().isOk()).andExpect(jsonPath("$.reading.anomaly").value(false));

        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.missingReadings").value(0))
           .andExpect(jsonPath("$.unconfirmedAnomalies").value(1));

        // Lệch xuống quá 50%: 60 < 135 / 2 → đánh dấu; sửa chỉ số thì tính lại cờ.
        enter(period, p203[1], value(4242, "2026-11-25", 0L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.usage").value(60))
           .andExpect(jsonPath("$.reading.anomaly").value(true));
        // Đúng biên 50% (202,5 = 135 × 1,5 → 202 không vượt) không đánh dấu.
        enter(period, p203[1], value(4384, "2026-11-25", 1L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.usage").value(202))
           .andExpect(jsonPath("$.reading.anomaly").value(false));
    }

    @Test void averageUsesUpToThreeEarlierPeriodsOfSameContract() throws Exception {
        UUID unit = data.unit(propertyId, "P.101");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenantId, "2026-05-01");
        // Kỳ 7 (1.000, ngoài ba kỳ gần nhất), kỳ 8, 9, 10 (100, 110, 120): trung bình 110.
        long[] usages = {1000, 100, 110, 120};
        long value = 5000;
        for (int i = 0; i < 4; i++) {
            String month = "2026-" + String.format("%02d", 7 + i);
            value += usages[i];
            data.periodReading(data.closedPeriod(propertyId, month, month + "-25"), meter, contract, value,
                    usages[i], month + "-25");
        }
        UUID period = data.openPeriod(propertyId, "2026-11");
        // 166 > 165 = 110 × 1,5 → đánh dấu; 165 → không.
        enter(period, meter, value(value + 166, "2026-11-25", null))
           .andExpect(status().isOk()).andExpect(jsonPath("$.reading.anomaly").value(true));
        enter(period, meter, value(value + 165, "2026-11-25", 0L))
           .andExpect(status().isOk()).andExpect(jsonPath("$.reading.anomaly").value(false));
    }

    @Test void noHistoryMeansNoAnomaly() throws Exception {
        UUID unit = data.unit(propertyId, "P.304");
        UUID meter = data.meter(unit, "ELECTRICITY");
        // Khách trước trên cùng đồng hồ dùng 500 ở kỳ 10: không phải lịch sử của hợp đồng mới.
        UUID oldContract = data.activeContract(unit, data.tenant("Khách cũ", "0903000111"), "2026-01-01");
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReading(p10, meter, oldContract, 2700, 500L, "2026-10-25");
        jdbc.update("update contract set status = 'ENDED', ended_on = '2026-11-15' where id = ?", oldContract);
        jdbc.update("delete from occupancy where source_id = ?", oldContract);

        UUID contract = data.activeContract(unit, tenantId, "2026-11-16");
        data.moveIn(contract, meter, 2740, "2026-11-16");
        UUID period = data.openPeriod(propertyId, "2026-11");

        enter(period, meter, value(2770, "2026-11-25", null))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.previous.value").value(2740))
           .andExpect(jsonPath("$.reading.usage").value(30))
           .andExpect(jsonPath("$.reading.anomaly").value(false));
    }

    @Test void confirmAnomalyStoresWhoAndWhen() throws Exception {
        p203WithHistory();
        UUID meter = p305WithHistory();
        UUID period = data.openPeriod(propertyId, "2026-11");
        String readingId = id(enter(period, meter, value(6380, "2026-11-25", null)));

        confirm(readingId, 3).andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        confirm(readingId, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.anomaly").value(true))
           .andExpect(jsonPath("$.reading.anomalyConfirmed").value(true))
           .andExpect(jsonPath("$.reading.version").value(1));
        UUID id = UUID.fromString(readingId);
        assertThat(jdbc.queryForObject("select anomaly_confirmed_by from meter_reading where id = ?", String.class,
                id)).isEqualTo(TestJwt.TEST_USER);
        assertThat(jdbc.queryForObject("select anomaly_confirmed_at from meter_reading where id = ?",
                java.sql.Timestamp.class, id).toInstant()).isEqualTo(java.time.Instant.parse("2026-12-04T03:30:00Z"));

        // Xác nhận lại: không đổi gì.
        confirm(readingId, 1).andExpect(status().isOk()).andExpect(jsonPath("$.reading.version").value(1));

        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.unconfirmedAnomalies").value(0));

        // Lần đọc không bất thường: không có gì để xác nhận. Không có lần đọc: 404.
        UUID p203Meter = jdbc.queryForObject("select m.id from meter m join unit_copy u on u.id = m.unit_id "
                + "where u.code = 'P.203' and u.property_id = ?", UUID.class, propertyId);
        String normal = id(enter(period, p203Meter, value(4327, "2026-11-25", null)));
        confirm(normal, 0).andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("READING_NOT_ANOMALOUS"));
        confirm(UUID.randomUUID().toString(), 0).andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("READING_NOT_FOUND"));
    }

    @Test void editingReadingClearsConfirmation() throws Exception {
        p203WithHistory();
        UUID meter = p305WithHistory();
        UUID period = data.openPeriod(propertyId, "2026-11");
        String readingId = id(enter(period, meter, value(6380, "2026-11-25", null)));
        confirm(readingId, 0).andExpect(status().isOk());

        enter(period, meter, value(6381, "2026-11-25", 1L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.usage").value(263))
           .andExpect(jsonPath("$.reading.anomaly").value(true))
           .andExpect(jsonPath("$.reading.anomalyConfirmed").value(false));
        assertThat(jdbc.queryForObject("select anomaly_confirmed_by from meter_reading where id = ?", String.class,
                UUID.fromString(readingId))).isNull();
        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.unconfirmedAnomalies").value(1));
    }

    @Test void readingOnClosedPeriodIs409() throws Exception {
        UUID[] p203 = p203WithHistory();
        UUID period = data.openPeriod(propertyId, "2026-11");
        jdbc.update("update billing_period set status = 'CLOSED', closed_at = now() where id = ?", period);

        enter(period, p203[1], value(4327, "2026-11-25", null))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_CLOSED"));
        enter(UUID.randomUUID(), p203[1], value(4327, "2026-11-25", null))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
        assertThat(data.count("select count(*) from meter_reading where period_id = ?", period)).isZero();
    }

    @Test void meterThatNeedNotBeReadIs400() throws Exception {
        UUID vacant = data.unit(propertyId, "P.201");
        UUID meter = data.meter(vacant, "ELECTRICITY");
        UUID period = data.openPeriod(propertyId, "2026-11");
        enter(period, meter, value(5440, "2026-11-25", null))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_NOT_REQUIRED"));
        enter(period, UUID.randomUUID(), value(5440, "2026-11-25", null))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("METER_NOT_FOUND"));
    }

    @Test void staleVersionIs409() throws Exception {
        UUID[] p203 = p203WithHistory();
        UUID period = data.openPeriod(propertyId, "2026-11");
        enter(period, p203[1], value(4327, "2026-11-25", 4L))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        enter(period, p203[1], value(4327, "2026-11-25", null)).andExpect(status().isOk());

        // Đã có lần đọc: thiếu phiên bản (tưởng là tạo mới) hay phiên bản lệch đều 409.
        enter(period, p203[1], value(4330, "2026-11-25", null))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        enter(period, p203[1], value(4330, "2026-11-25", 3L))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        assertThat(data.count("select value from meter_reading where period_id = ?", period)).isEqualTo(4327);

        // Gửi lại đúng nội dung: 200, không ghi.
        enter(period, p203[1], value(4327, "2026-11-25", 0L))
           .andExpect(status().isOk()).andExpect(jsonPath("$.reading.version").value(0));
    }

    @Test void correctingMoveInReadingRecomputesOpenPeriodUsage() throws Exception {
        UUID unit = data.unit(propertyId, "P.304");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenantId, "2026-11-16");
        data.moveIn(contract, meter, 2740, "2026-11-16");
        UUID period = data.openPeriod(propertyId, "2026-11");
        enter(period, meter, value(2770, "2026-11-25", null)).andExpect(jsonPath("$.reading.usage").value(30));

        data.moveIn(contract, meter, 2750, "2026-11-16");
        assertThat(data.count("select usage from meter_reading where period_id = ?", period)).isEqualTo(20);

        // Mốc mới lớn hơn chỉ số kỳ đã nhập: từ chối, không đổi gì.
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + meter + "\",\"value\":2800,\"readingDate\":\"2026-11-16\"}],"
                        + "\"version\":" + version + "}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        assertThat(data.count("select value from meter_reading where kind = 'MOVE_IN' and contract_id = ?",
                contract)).isEqualTo(2750);

        // Bỏ lần đọc nhận phòng: kỳ mất mốc, lượng dùng về trống.
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"readings\":[],\"version\":" + version + "}"))
           .andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select usage from meter_reading where period_id = ?", Long.class, period))
                .isNull();
    }

    @Test void editingReadingRecomputesLaterOpenPeriod() throws Exception {
        UUID[] p203 = p203WithHistory();
        UUID november = data.openPeriod(propertyId, "2026-11");
        enter(november, p203[1], value(4327, "2026-11-25", null)).andExpect(status().isOk());
        // Kỳ 12 mở cùng lúc (mở kỳ không đòi kỳ trước đã chốt); lần đọc 25/12 chèn thẳng: 4.500 − 4.327 = 173.
        UUID december = data.openPeriod(propertyId, "2026-12");
        UUID decReading = data.periodReading(december, p203[1], p203[0], 4500, 173L, "2026-12-04");

        // Sửa kỳ 11 thành 4.337: kỳ 12 tính lại 163; lịch sử của kỳ 12 (155, 135; tb 145) → không bất thường.
        enter(november, p203[1], value(4337, "2026-11-25", 0L))
           .andExpect(status().isOk()).andExpect(jsonPath("$.reading.usage").value(155));
        assertThat(data.count("select usage from meter_reading where id = ?", decReading)).isEqualTo(163);
        assertThat(jdbc.queryForObject("select anomaly from meter_reading where id = ?", Boolean.class, decReading))
                .isFalse();

        // Sửa kỳ 11 thành 4.480: kỳ 12 dùng 20 so với tb (298 + 135) / 2 = 216,5 → bất thường (lệch xuống).
        enter(november, p203[1], value(4480, "2026-11-25", 1L)).andExpect(status().isOk());
        assertThat(data.count("select usage from meter_reading where id = ?", decReading)).isEqualTo(20);
        assertThat(jdbc.queryForObject("select anomaly from meter_reading where id = ?", Boolean.class, decReading))
                .isTrue();

        // Kỳ 12 sẽ âm: từ chối, không đổi gì.
        enter(november, p203[1], value(4501, "2026-11-25", 2L))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("READING_DECREASED"));
        assertThat(data.count("select value from meter_reading where period_id = ?", november)).isEqualTo(4480);
        assertThat(data.count("select version from meter_reading where period_id = ?", november)).isEqualTo(2);
        assertThat(data.count("select usage from meter_reading where id = ?", decReading)).isEqualTo(20);
    }

    @Test void dateOnlyEditKeepsAnomalyConfirmation() throws Exception {
        p203WithHistory();
        UUID meter = p305WithHistory();
        UUID period = data.openPeriod(propertyId, "2026-11");
        String readingId = id(enter(period, meter, value(6380, "2026-11-25", null)));
        confirm(readingId, 0).andExpect(status().isOk());

        enter(period, meter, value(6380, "2026-11-24", 1L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.reading.readingDate").value("2026-11-24"))
           .andExpect(jsonPath("$.reading.anomaly").value(true))
           .andExpect(jsonPath("$.reading.anomalyConfirmed").value(true))
           .andExpect(jsonPath("$.reading.version").value(2));
        assertThat(jdbc.queryForObject("select anomaly_confirmed_by from meter_reading where id = ?", String.class,
                UUID.fromString(readingId))).isEqualTo(TestJwt.TEST_USER);
    }

    @Test void moveInEditWhoseFirstPeriodIsClosedRecomputesItsReading() throws Exception {
        UUID unit = data.unit(propertyId, "P.304");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, tenantId, "2026-11-16");
        data.moveIn(contract, meter, 2740, "2026-11-16");
        UUID period = data.openPeriod(propertyId, "2026-11");
        enter(period, meter, value(2770, "2026-11-25", null)).andExpect(status().isOk());
        // Kỳ đã chốt nhưng hợp đồng không có bản tính PERIOD phát hành phủ kỳ đó (kế hoạch 2c, việc 10): sửa được, lần
        // đọc của kỳ đã chốt được tính lại lượng dùng (lên bản tính kỳ sau).
        jdbc.update("update billing_period set status = 'CLOSED', closed_at = now() where id = ?", period);

        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + meter + "\",\"value\":2750,\"readingDate\":\"2026-11-16\"}],"
                        + "\"version\":" + version + "}"))
           .andExpect(status().isOk());
        assertThat(data.count("select value from meter_reading where kind = 'MOVE_IN' and contract_id = ?",
                contract)).isEqualTo(2750);
        assertThat(data.count("select usage from meter_reading where period_id = ?", period)).isEqualTo(20);
        assertThat(data.count("select version from meter_reading where period_id = ?", period)).isEqualTo(1);
    }

    /** Báo trả phòng qua API (kế hoạch 2d, việc 1). */
    private void notice(UUID contract, String moveOut) throws Exception {
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"" + moveOut + "\",\"version\":" + version + "}"))
           .andExpect(status().isOk());
    }

    /**
     * Hợp đồng của khách cũ từ 01/03/2026 kết thúc {@code end} (trước hôm nay). Kích hoạt hợp đồng đã qua ngày kết thúc
     * bị chặn (quá khứ không tới được với đồng hồ cố định), nên kích hoạt với ngày kết thúc 31/12 rồi lùi ngày kết thúc
     * và dòng lịch bằng SQL.
     */
    private UUID endedContract(UUID unit, String end) throws Exception {
        UUID contract = data.draft(unit, tenantId, "2026-03-01", "2026-12-31", 6_000_000);
        data.activate(contract);
        jdbc.update("update contract set end_date = cast(? as date) where id = ?", end, contract);
        jdbc.update("update occupancy set during = daterange(lower(during), cast(? as date), '[]') where source_id = ?",
                end, contract);
        return contract;
    }

    @Test void newTenantInSamePeriodStartsFromOwnMoveIn() throws Exception {
        // P.201: khách cũ ra 10/11 (trước ngày đọc 25/11), khách mới vào 15/11. Lần đọc kỳ 11 thuộc hợp đồng đang ở tại
        // ngày đọc; mốc trước là lần đọc nhận phòng của chính nó, không phải chỉ số kỳ 10 của khách cũ.
        UUID unit = data.unit(propertyId, "P.201");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID old = endedContract(unit, "2026-11-10");
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReading(p10, meter, old, 5210, 230L, "2026-10-25");
        notice(old, "2026-11-10");
        UUID newTenant = data.tenant("Ngô Bảo Trân", "0903000304");
        UUID current = data.draft(unit, newTenant, "2026-11-15", "2027-11-14", 6_500_000);
        data.activate(current);
        data.moveIn(current, meter, 5300, "2026-11-15");
        UUID period = data.openPeriod(propertyId, "2026-11");

        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.units.length()").value(1))
           .andExpect(jsonPath("$.units[0].contractId").value(current.toString()))
           .andExpect(jsonPath("$.units[0].tenantName").value("Ngô Bảo Trân"))
           .andExpect(jsonPath("$.units[0].meters[0].previous.value").value(5300))
           .andExpect(jsonPath("$.units[0].meters[0].previous.date").value("2026-11-15"))
           .andExpect(jsonPath("$.units[0].meters[0].reading").doesNotExist())
           .andExpect(jsonPath("$.units[0].meters[0].staleReading").value(false))
           .andExpect(jsonPath("$.missingReadings").value(1));

        enter(period, meter, value(5350, "2026-11-25", null))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.previous.value").value(5300))
           .andExpect(jsonPath("$.reading.usage").value(50))
           .andExpect(jsonPath("$.reading.anomaly").value(false))
           .andExpect(jsonPath("$.staleReading").value(false));
        assertThat(jdbc.queryForObject("select contract_id from meter_reading where period_id = ?", UUID.class,
                period)).isEqualTo(current);
    }

    @Test void readingOfPreviousTenantIsShownAsStaleAndMustBeReentered() throws Exception {
        // Khách cũ hết hạn 24/11 chưa xử lý (vẫn phải đọc, Q-25): chỉ số 25/11 đã nhập cho nó. Sau đó báo trả ra 24/11 và
        // khách mới vào 25/11: hợp đồng đang ở tại ngày đọc là hợp đồng mới, lần đọc đã lưu của khách cũ coi như chưa
        // đọc; nhập lại thì ghi đè (theo phiên bản của dòng đã lưu) và gắn hợp đồng mới, mốc là lần đọc nhận phòng của nó,
        // lịch sử bất thường chỉ của nó (230 kWh của khách cũ không làm 9 kWh thành bất thường).
        UUID unit = data.unit(propertyId, "P.201");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID old = endedContract(unit, "2026-11-24");
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReading(p10, meter, old, 5210, 230L, "2026-10-25");
        UUID period = data.openPeriod(propertyId, "2026-11");
        enter(period, meter, value(5440, "2026-11-25", null))
           .andExpect(status().isOk()).andExpect(jsonPath("$.reading.usage").value(230));

        notice(old, "2026-11-24");
        UUID newTenant = data.tenant("Ngô Bảo Trân", "0903000304");
        UUID current = data.draft(unit, newTenant, "2026-11-25", "2027-11-24", 6_500_000);
        data.activate(current);
        data.moveIn(current, meter, 5441, "2026-11-25");

        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.units[0].contractId").value(current.toString()))
           .andExpect(jsonPath("$.units[0].meters[0].previous.value").value(5441))
           .andExpect(jsonPath("$.units[0].meters[0].reading").doesNotExist())
           .andExpect(jsonPath("$.units[0].meters[0].staleReading").value(true))
           .andExpect(jsonPath("$.missingReadings").value(1));
        data.close(period, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_READY"))
           .andExpect(jsonPath("$.errors[0].field").value("P.201"));

        // Dòng đã có: phải gửi đúng phiên bản của nó.
        enter(period, meter, value(5450, "2026-11-25", null))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        enter(period, meter, value(5450, "2026-11-25", 0L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.previous.value").value(5441))
           .andExpect(jsonPath("$.reading.value").value(5450))
           .andExpect(jsonPath("$.reading.usage").value(9))
           .andExpect(jsonPath("$.reading.anomaly").value(false))
           .andExpect(jsonPath("$.reading.version").value(1))
           .andExpect(jsonPath("$.staleReading").value(false));
        assertThat(jdbc.queryForObject("select contract_id from meter_reading where period_id = ?", UUID.class,
                period)).isEqualTo(current);
        assertThat(data.count("select count(*) from meter_reading where period_id = ?", period)).isEqualTo(1);

        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.units[0].meters[0].reading.value").value(5450))
           .andExpect(jsonPath("$.units[0].meters[0].staleReading").value(false))
           .andExpect(jsonPath("$.missingReadings").value(0));
    }
}
