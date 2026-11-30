package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
 * Khoản phát sinh theo hợp đồng và kỳ (kế hoạch 2c, việc 6; Q-21). P.102 kỳ 11: "Thay bản lề tủ, lỗi do khách"
 * 120.000. Hôm nay là 04/12/2026 ({@link ActivationApiTest.FixedClock}).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class OneOffChargeApiTest extends IntegrationTestBase {

    static final String HINGE = "Thay bản lề tủ, lỗi do khách";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired javax.sql.DataSource dataSource;

    PeriodTestData data;
    UUID propertyId;
    UUID contractId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        propertyId = data.property("Tòa Bình Minh", true);
        UUID unit = data.unit(propertyId, "P.102");
        UUID tenant = data.tenant("Lê Văn Hùng", "0903000102");
        contractId = data.activeContract(unit, tenant, "2026-05-01");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private static String body(String kind, String description, long amount, String reason, Long version) {
        return "{\"kind\":\"" + kind + "\",\"description\":\"" + description + "\",\"amountVnd\":" + amount
                + (reason == null ? "" : ",\"reason\":\"" + reason + "\"")
                + (version == null ? "" : ",\"version\":" + version) + "}";
    }

    private ResultActions add(UUID contract, String body) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/one-off-charges").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions edit(String id, String body) throws Exception {
        return mvc.perform(put("/v1/one-off-charges/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions remove(String id, Long version) throws Exception {
        var request = delete("/v1/one-off-charges/" + id).with(TestJwt.withRoles("STAFF"));
        return mvc.perform(version == null ? request : request.param("version", version.toString()));
    }

    private static String idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }

    private void closePeriod(UUID period) {
        jdbc.update("update billing_period set status = 'CLOSED', closed_at = now(), receivable_count = 0 "
                + "where id = ?", period);
    }

    @Test void addChargeToOpenPeriod() throws Exception {
        UUID period = data.openPeriod(propertyId, "2026-11");

        add(contractId, body("ONE_OFF", HINGE, 120_000, null, null))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.contractId").value(contractId.toString()))
           .andExpect(jsonPath("$.periodId").value(period.toString()))
           .andExpect(jsonPath("$.kind").value("ONE_OFF"))
           .andExpect(jsonPath("$.description").value(HINGE))
           .andExpect(jsonPath("$.amountVnd").value(120_000))
           .andExpect(jsonPath("$.version").value(0));

        assertThat(jdbc.queryForObject("select description from one_off_charge where period_id = ?", String.class,
                period)).isEqualTo(HINGE);

        mvc.perform(get("/v1/periods/" + period + "/one-off-charges").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].unitCode").value("P.102"))
           .andExpect(jsonPath("$[0].tenantName").value("Lê Văn Hùng"))
           .andExpect(jsonPath("$[0].description").value(HINGE))
           .andExpect(jsonPath("$[0].phone").doesNotExist())
           .andExpect(jsonPath("$[0].tenantPhone").doesNotExist())
           .andExpect(jsonPath("$[0].idNumber").doesNotExist());
    }

    @Test void chargeGoesToLatestOpenPeriod() throws Exception {
        data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        UUID period11 = data.openPeriod(propertyId, "2026-11");
        closePeriod(period11);
        UUID period12 = data.openPeriod(propertyId, "2026-12");

        add(contractId, body("ONE_OFF", HINGE, 120_000, null, null))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.periodId").value(period12.toString()));
    }

    @Test void negativeAmountNeedsReason() throws Exception {
        data.openPeriod(propertyId, "2026-11");

        add(contractId, body("ADJUSTMENT", "Giảm trừ do mất nước", -50_000, null, null))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        add(contractId, body("ADJUSTMENT", "Giảm trừ do mất nước", -50_000, "   ", null))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(data.count("select count(*) from one_off_charge")).isZero();

        add(contractId, body("ADJUSTMENT", "Giảm trừ do mất nước", -50_000, "Mất nước hai ngày", null))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.amountVnd").value(-50_000))
           .andExpect(jsonPath("$.reason").value("Mất nước hai ngày"));
        add(contractId, body("ADJUSTMENT", "Điều chỉnh tăng", 30_000, null, null)).andExpect(status().isCreated());
    }

    @Test void depositTopUpMustBePositive() throws Exception {
        data.openPeriod(propertyId, "2026-11");

        add(contractId, body("DEPOSIT_TOPUP", "Cọc bổ sung", -300_000, "Hoàn bớt", null))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        add(contractId, body("DEPOSIT_TOPUP", "Cọc bổ sung theo giá mới", 300_000, null, null))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.kind").value("DEPOSIT_TOPUP"));
    }

    @Test void zeroAmountIs400() throws Exception {
        data.openPeriod(propertyId, "2026-11");

        add(contractId, body("ONE_OFF", HINGE, 0, null, null))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test void descriptionIsRequiredAndBounded() throws Exception {
        data.openPeriod(propertyId, "2026-11");

        add(contractId, body("ONE_OFF", "   ", 10_000, null, null)).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        add(contractId, body("ONE_OFF", "x".repeat(201), 10_000, null, null)).andExpect(status().isBadRequest());
        add(contractId, body("ONE_OFF", "x".repeat(200), 10_000, null, null)).andExpect(status().isCreated());
        add(contractId, "{\"description\":\"Thiếu loại\",\"amountVnd\":10000}").andExpect(status().isBadRequest());
    }

    @Test void noOpenPeriodIs409() throws Exception {
        add(contractId, body("ONE_OFF", HINGE, 120_000, null, null))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("NO_OPEN_PERIOD"));

        data.closedPeriod(propertyId, "2026-11", "2026-11-25");
        add(contractId, body("ONE_OFF", HINGE, 120_000, null, null))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("NO_OPEN_PERIOD"));
    }

    @Test void chargeOnDraftContractIs409() throws Exception {
        data.openPeriod(propertyId, "2026-11");
        UUID unit = data.unit(propertyId, "P.103");
        UUID tenant = data.tenant("Trần Thu Hà", "0903000103");
        UUID draft = data.draft(unit, tenant, "2026-12-10");

        add(draft, body("ONE_OFF", HINGE, 120_000, null, null))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
        add(UUID.randomUUID(), body("ONE_OFF", HINGE, 120_000, null, null))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }

    @Test void editAndDeleteInClosedPeriodFollowIssuedRule() throws Exception {
        UUID period = data.openPeriod(propertyId, "2026-11");
        String id = idOf(add(contractId, body("ONE_OFF", HINGE, 120_000, null, null)));

        edit(id, body("ONE_OFF", HINGE, 150_000, null, 0L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.amountVnd").value(150_000))
           .andExpect(jsonPath("$.version").value(1));

        closePeriod(period);

        // Kỳ đã chốt, hợp đồng chưa có bản tính phát hành phủ kỳ đó (kế hoạch 2c, việc 10): sửa được.
        edit(id, body("ONE_OFF", HINGE, 200_000, null, 1L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.amountVnd").value(200_000));

        // Bản tính kỳ đó đã phát hành: nhân viên 403, quản trị được (bản tính không bị đụng).
        UUID receivable = data.periodReceivable(contractId, period, "2026-12-01", "2026-12-31", 6_000_000,
                "2026-11-26", "2026-12-05");
        data.markIssued(receivable);
        edit(id, body("ONE_OFF", HINGE, 250_000, null, 2L))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        remove(id, 2L)
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(jdbc.queryForObject("select amount_vnd from one_off_charge where id = ?::uuid", Long.class, id))
                .isEqualTo(200_000);
        mvc.perform(delete("/v1/one-off-charges/" + id).with(TestJwt.withRoles("ADMIN")).param("version", "2"))
           .andExpect(status().isNoContent());
        assertThat(data.count("select count(*) from one_off_charge")).isZero();
        assertThat(data.count("select calc_no from receivable where id = ?", receivable)).isEqualTo(1);
    }

    @Test void editChecksVersionAndUnchangedWritesNothing() throws Exception {
        data.openPeriod(propertyId, "2026-11");
        String id = idOf(add(contractId, body("ONE_OFF", HINGE, 120_000, null, null)));

        edit(id, body("ONE_OFF", HINGE, 120_000, null, 5L))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        edit(id, "{\"kind\":\"ONE_OFF\",\"description\":\"" + HINGE + "\",\"amountVnd\":120000}")
           .andExpect(status().isBadRequest());
        edit(id, body("ONE_OFF", HINGE, 120_000, null, 0L))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(0));
        edit(id, body("ONE_OFF", HINGE, -1, null, 0L))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        edit(UUID.randomUUID().toString(), body("ONE_OFF", HINGE, 1, null, 0L))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("ONE_OFF_NOT_FOUND"));
    }

    @Test void deleteChecksVersion() throws Exception {
        data.openPeriod(propertyId, "2026-11");
        String id = idOf(add(contractId, body("ONE_OFF", HINGE, 120_000, null, null)));

        remove(id, null).andExpect(status().isBadRequest());
        remove(id, 3L).andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        remove(id, 0L).andExpect(status().isNoContent());
        assertThat(data.count("select count(*) from one_off_charge")).isZero();
        remove(id, 0L).andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("ONE_OFF_NOT_FOUND"));
    }

    /**
     * Kỳ chốt xen giữa lúc tìm kỳ mở và lúc khóa kỳ: một kết nối giữ khóa ghi dòng kỳ (như việc chốt kỳ), luồng thêm
     * khoản đã tìm xong kỳ và đứng chờ khóa chia sẻ; kết nối kia chốt kỳ rồi nhả khóa. Khoản không được vào kỳ đã chốt.
     */
    @Test void periodClosedBetweenLookupAndLockIsNoOpenPeriod() throws Exception {
        UUID period = data.openPeriod(propertyId, "2026-11");
        try (var closer = dataSource.getConnection()) {
            closer.setAutoCommit(false);
            try (var st = closer.prepareStatement("select id from billing_period where id = ? for update")) {
                st.setObject(1, period);
                st.executeQuery();
            }
            var adding = java.util.concurrent.CompletableFuture.supplyAsync(() -> {
                try {
                    return add(contractId, body("ONE_OFF", HINGE, 120_000, null, null)).andReturn().getResponse();
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            });
            long deadline = System.currentTimeMillis() + 10_000;
            while (data.count("select count(*) from pg_stat_activity where wait_event_type = 'Lock'") == 0) {
                assertThat(System.currentTimeMillis()).isLessThan(deadline);
                Thread.sleep(20);
            }
            try (var st = closer.prepareStatement("update billing_period set status = 'CLOSED', closed_at = now(), "
                    + "receivable_count = 0, version = version + 1 where id = ?")) {
                st.setObject(1, period);
                st.executeUpdate();
            }
            closer.commit();

            var response = adding.get(10, java.util.concurrent.TimeUnit.SECONDS);
            assertThat(response.getStatus()).isEqualTo(409);
            assertThat((String) JsonPath.read(response.getContentAsString(), "$.code")).isEqualTo("NO_OPEN_PERIOD");
        }
        assertThat(data.count("select count(*) from one_off_charge")).isZero();
    }

    @Test void listOfUnknownPeriodIs404AndViewerCannotWrite() throws Exception {
        mvc.perform(get("/v1/periods/" + UUID.randomUUID() + "/one-off-charges").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
        data.openPeriod(propertyId, "2026-11");
        mvc.perform(post("/v1/contracts/" + contractId + "/one-off-charges").with(TestJwt.withRoles("OWNER_VIEWER"))
                .contentType(APPLICATION_JSON).content(body("ONE_OFF", HINGE, 120_000, null, null)))
           .andExpect(status().isForbidden());
    }
}
