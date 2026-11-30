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

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;

/**
 * Mở kỳ và danh sách phòng phải đọc (kế hoạch 2c, việc 5; 8.2 bước 1, Q-10, Q-22). Hôm nay là 04/12/2026
 * ({@link ActivationApiTest.FixedClock}, cùng Spring context với {@code OccupancyApiTest}, {@code RepublishApiTest}).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class BillingPeriodApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID propertyId;

    @BeforeEach void setUp() {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        propertyId = data.property("Tòa Bình Minh", true);
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private ResultActions open(UUID property, String month, String role) throws Exception {
        return mvc.perform(post("/v1/properties/" + property + "/periods").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content("{\"periodMonth\":\"" + month + "\"}"));
    }

    private long periodEvents() {
        return data.count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.BILLING_PERIOD_UPSERTED);
    }

    @Test void openFirstPeriodManuallyPublishesEvent() throws Exception {
        // Ngày đọc lấy từ cài đặt của cơ sở (20), không phải 25 mặc định.
        mvc.perform(put("/v1/properties/" + propertyId + "/settings").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(
                        "{\"readingDay\":20,\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"PREPAID\","
                                + "\"issueDay\":26}}"))
           .andExpect(status().isOk());

        String json = open(propertyId, "2026-11", "STAFF")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.propertyId").value(propertyId.toString()))
           .andExpect(jsonPath("$.periodMonth").value("2026-11"))
           .andExpect(jsonPath("$.readingDate").value("2026-11-20"))
           .andExpect(jsonPath("$.status").value("OPEN"))
           .andExpect(jsonPath("$.closedAt").doesNotExist())
           .andExpect(jsonPath("$.version").value(0))
           .andReturn().getResponse().getContentAsString();
        String id = com.jayway.jsonpath.JsonPath.read(json, "$.id");

        assertThat(periodEvents()).isEqualTo(1);
        String where = " from outbox_event where routing_key = '" + RoutingKeys.BILLING_PERIOD_UPSERTED + "'";
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateId'" + where, String.class)).isEqualTo(id);
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + where, String.class)).isEqualTo("0");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'periodId'" + where, String.class))
                .isEqualTo(id);
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'propertyId'" + where, String.class))
                .isEqualTo(propertyId.toString());
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'periodMonth'" + where, String.class))
                .isEqualTo("2026-11");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'readingDate'" + where, String.class))
                .isEqualTo("2026-11-20");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'status'" + where, String.class))
                .isEqualTo("OPEN");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'closedAt'" + where, String.class)).isNull();
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'receivableCount'" + where, String.class))
                .isNull();

        mvc.perform(get("/v1/properties/" + propertyId + "/periods").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(1))
           .andExpect(jsonPath("$.content[0].id").value(id))
           .andExpect(jsonPath("$.page.totalElements").value(1));
    }

    @Test void openingSamePeriodTwiceIs409() throws Exception {
        open(propertyId, "2026-11", "ADMIN").andExpect(status().isCreated());
        open(propertyId, "2026-11", "ADMIN")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_EXISTS"));
        assertThat(data.count("select count(*) from billing_period where property_id = ?", propertyId)).isEqualTo(1);
        assertThat(periodEvents()).isEqualTo(1);
    }

    @Test void skippingAMonthIs409() throws Exception {
        open(propertyId, "2026-10", "STAFF").andExpect(status().isCreated());
        open(propertyId, "2026-12", "STAFF")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_NOT_NEXT"));
        open(propertyId, "2026-09", "STAFF")
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PERIOD_NOT_NEXT"));
        open(propertyId, "2026-11", "STAFF").andExpect(status().isCreated());
        assertThat(periodEvents()).isEqualTo(2);

        // Mới trước.
        mvc.perform(get("/v1/properties/" + propertyId + "/periods?page=0&size=1").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(1))
           .andExpect(jsonPath("$.content[0].periodMonth").value("2026-11"))
           .andExpect(jsonPath("$.page.totalElements").value(2));

        open(UUID.randomUUID(), "2026-11", "STAFF")
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
        for (String bad : new String[] {"2026-13", "2026-1", "x"}) {
            open(propertyId, bad, "STAFF")
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        mvc.perform(get("/v1/periods/" + UUID.randomUUID()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PERIOD_NOT_FOUND"));
    }

    @Test void manualOpenIsLimitedToNextMonth() throws Exception {
        // Hôm nay 04/12/2026: mở tay được tới kỳ 01/2027 (tháng hiện tại + 1); 02/2027 bị từ chối, kể cả khi cơ sở
        // chưa có kỳ nào (gõ nhầm) và khi nó đúng là kỳ kế tiếp.
        UUID other = data.property("Villa", true);
        open(other, "2027-02", "ADMIN")
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("01/2027")));
        assertThat(data.count("select count(*) from billing_period where property_id = ?", other)).isZero();

        open(propertyId, "2027-01", "STAFF").andExpect(status().isCreated());
        open(propertyId, "2027-02", "STAFF")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(periodEvents()).isEqualTo(1);
    }

    @Test void periodListsUnitsThatMustBeRead() throws Exception {
        UUID tenant = data.tenant("Hoàng Mai Chi", "0903000203");
        UUID p203 = data.unit(propertyId, "P.203");
        UUID p304 = data.unit(propertyId, "P.304");
        UUID p401 = data.unit(propertyId, "P.401");
        UUID p201 = data.unit(propertyId, "P.201");
        UUID p105 = data.unit(propertyId, "P.105");

        UUID e203 = data.meter(p203, "ELECTRICITY");
        UUID w203 = data.meter(p203, "WATER");
        UUID e304 = data.meter(p304, "ELECTRICITY");
        data.meter(p401, "ELECTRICITY");
        data.meter(p201, "ELECTRICITY");

        UUID c203 = data.activeContract(p203, tenant, "2026-05-01");
        UUID c304 = data.activeContract(p304, tenant, "2026-11-16");
        data.moveIn(c304, e304, 2740, "2026-11-16");
        data.activeContract(p401, tenant, "2026-12-10"); // bắt đầu sau ngày đọc 25/11: không phải đọc
        data.activeContract(p105, tenant, "2026-06-01"); // không có đồng hồ: không phải đọc
        // P.201 có đồng hồ nhưng trống: không phải đọc.

        UUID period = data.openPeriod(propertyId, "2026-11");
        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value(period.toString()))
           .andExpect(jsonPath("$.periodMonth").value("2026-11"))
           .andExpect(jsonPath("$.readingDate").value("2026-11-25"))
           .andExpect(jsonPath("$.status").value("OPEN"))
           .andExpect(jsonPath("$.units.length()").value(2))
           .andExpect(jsonPath("$.units[0].unitId").value(p203.toString()))
           .andExpect(jsonPath("$.units[0].unitCode").value("P.203"))
           .andExpect(jsonPath("$.units[0].contractId").value(c203.toString()))
           .andExpect(jsonPath("$.units[0].tenantName").value("Hoàng Mai Chi"))
           .andExpect(jsonPath("$.units[0].meters.length()").value(2))
           .andExpect(jsonPath("$.units[0].meters[0].meterId").value(e203.toString()))
           .andExpect(jsonPath("$.units[0].meters[0].type").value("ELECTRICITY"))
           .andExpect(jsonPath("$.units[0].meters[0].previous").doesNotExist())
           .andExpect(jsonPath("$.units[0].meters[0].reading").doesNotExist())
           .andExpect(jsonPath("$.units[0].meters[1].meterId").value(w203.toString()))
           .andExpect(jsonPath("$.units[1].unitCode").value("P.304"))
           .andExpect(jsonPath("$.units[1].contractId").value(c304.toString()))
           .andExpect(jsonPath("$.units[1].meters.length()").value(1))
           .andExpect(jsonPath("$.units[1].meters[0].previous.value").value(2740))
           .andExpect(jsonPath("$.units[1].meters[0].previous.date").value("2026-11-16"))
           .andExpect(jsonPath("$.missingReadings").value(3))
           .andExpect(jsonPath("$.unconfirmedAnomalies").value(0));
    }

    @Test void villaPeriodHasNoUnitsToRead() throws Exception {
        UUID villa = data.property("Villa", true);
        UUID unit = data.unit(villa, "VILLA");
        data.activeContract(unit, data.tenant("Park Ji-hoon", "0903000999"), "2026-09-01");

        UUID period = data.openPeriod(villa, "2026-11");
        mvc.perform(get("/v1/periods/" + period).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.units.length()").value(0))
           .andExpect(jsonPath("$.missingReadings").value(0))
           .andExpect(jsonPath("$.unconfirmedAnomalies").value(0));
    }
}
