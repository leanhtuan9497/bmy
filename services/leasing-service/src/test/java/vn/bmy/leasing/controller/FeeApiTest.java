package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.service.FeeService;

@AutoConfigureMockMvc
@Import(FeeApiTest.FixedClock.class)
class FeeApiTest extends IntegrationTestBase {

    /** Hôm nay là 25/11/2026 giờ Việt Nam. */
    @TestConfiguration
    static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-11-25T03:00:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired FeeService fees;

    UUID propertyId;

    static final String TIERS = """
        [{"upTo":100,"priceVnd":2000},{"upTo":200,"priceVnd":2500},{"upTo":null,"priceVnd":3000}]""";

    @BeforeEach void setUp() {
        jdbc.update("delete from fee_rate");
        jdbc.update("delete from fee_item");
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Apartment', 'APARTMENT', null, true, 0, now(), 't', now(), 't')""",
                propertyId, UUID.randomUUID());
    }

    private String feesUrl() {
        return "/v1/properties/" + propertyId + "/fees";
    }

    private static String electricity(String from, String tiers) {
        return "{\"name\":\"Điện\",\"kind\":\"METERED_TIERED\",\"meterType\":\"ELECTRICITY\","
                + "\"rate\":{\"effectiveFrom\":\"" + from + "\",\"tiers\":" + tiers + "}}";
    }

    private String create(String body) throws Exception {
        return mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private UUID createId(String body) throws Exception {
        return UUID.fromString(JsonPath.read(create(body), "$.id"));
    }

    @Test void createTieredElectricityFromSampleData() throws Exception {
        create(electricity("2026-01-01", TIERS));
        mvc.perform(get(feesUrl()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].name").value("Điện"))
           .andExpect(jsonPath("$[0].kind").value("METERED_TIERED"))
           .andExpect(jsonPath("$[0].meterType").value("ELECTRICITY"))
           .andExpect(jsonPath("$[0].version").value(0))
           .andExpect(jsonPath("$[0].currentRate.effectiveFrom").value("2026-01-01"))
           .andExpect(jsonPath("$[0].currentRate.tiers.length()").value(3))
           .andExpect(jsonPath("$[0].currentRate.tiers[0].upTo").value(100))
           .andExpect(jsonPath("$[0].currentRate.tiers[0].priceVnd").value(2000))
           .andExpect(jsonPath("$[0].currentRate.tiers[1].upTo").value(200))
           .andExpect(jsonPath("$[0].currentRate.tiers[1].priceVnd").value(2500))
           .andExpect(jsonPath("$[0].currentRate.tiers[2].upTo").doesNotExist())
           .andExpect(jsonPath("$[0].currentRate.tiers[2].priceVnd").value(3000))
           .andExpect(jsonPath("$[0].rates.length()").value(1));
    }

    @Test void rateAtPicksLatestNotAfterDate() throws Exception {
        UUID id = createId(electricity("2026-01-01", TIERS));
        mvc.perform(post("/v1/fees/" + id + "/rates").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"effectiveFrom\":\"2026-11-15\",\"tiers\":[{\"upTo\":null,\"priceVnd\":3500}]}"))
           .andExpect(status().isCreated());
        assertThat(firstPriceOn(id, "2026-11-14")).isEqualTo(2000);
        assertThat(firstPriceOn(id, "2026-11-15")).isEqualTo(3500);
        assertThat(firstPriceOn(id, "2026-11-25")).isEqualTo(3500);
        mvc.perform(get(feesUrl()).with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$[0].currentRate.effectiveFrom").value("2026-11-15"))
           .andExpect(jsonPath("$[0].rates.length()").value(2))
           .andExpect(jsonPath("$[0].rates[0].effectiveFrom").value("2026-01-01"));
        mvc.perform(post("/v1/fees/" + id + "/rates").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"effectiveFrom\":\"2026-11-15\",\"tiers\":[{\"upTo\":null,\"priceVnd\":1}]}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_RATE_DATE_DUPLICATE"));
    }

    private long firstPriceOn(UUID id, String date) {
        Optional<FeeRate> rate = fees.rateAt(id, LocalDate.parse(date));
        return rate.orElseThrow().getTiers().get(0).priceVnd();
    }

    @Test void rateBeforeFirstEffectiveDateIsEmpty() throws Exception {
        UUID id = createId(electricity("2026-01-01", TIERS));
        assertThat(fees.rateAt(id, LocalDate.parse("2025-12-31"))).isEmpty();
        createId("{\"name\":\"Nước\",\"kind\":\"METERED_FLAT\",\"meterType\":\"WATER\","
                + "\"rate\":{\"effectiveFrom\":\"2027-01-01\",\"unitPriceVnd\":17000}}");
        mvc.perform(get(feesUrl()).with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$[?(@.name=='Nước')].currentRate", contains(nullValue())))
           .andExpect(jsonPath("$[?(@.name=='Nước')].rates.length()").value(1));
    }

    @Test void tiersMustEndWithOpenTier() throws Exception {
        String[] bad = {
            "[{\"upTo\":100,\"priceVnd\":2000}]",
            "[]",
            "[{\"upTo\":null,\"priceVnd\":2000},{\"upTo\":null,\"priceVnd\":3000}]",
            "[{\"upTo\":200,\"priceVnd\":2000},{\"upTo\":100,\"priceVnd\":2500},{\"upTo\":null,\"priceVnd\":3000}]",
            "[{\"upTo\":100,\"priceVnd\":0},{\"upTo\":null,\"priceVnd\":3000}]",
        };
        for (String tiers : bad) {
            mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                    .content(electricity("2026-01-01", tiers)))
               .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEE_RATE_INVALID"));
        }
        // kiểu một giá không nhận bậc; kiểu bậc thang không nhận một giá
        mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Nước\",\"kind\":\"METERED_FLAT\",\"meterType\":\"WATER\","
                        + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"tiers\":" + TIERS + "}}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEE_RATE_INVALID"));
        mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Điện\",\"kind\":\"METERED_TIERED\",\"meterType\":\"ELECTRICITY\","
                        + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":2000}}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEE_RATE_INVALID"));
        mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Nước\",\"kind\":\"METERED_FLAT\",\"meterType\":\"WATER\","
                        + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":-1}}"))
           .andExpect(status().isBadRequest());
        assertThat(jdbc.queryForObject("select count(*) from fee_item", Long.class)).isZero();
    }

    @Test void meterTypeRequiredOnlyForMeteredKinds() throws Exception {
        mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Nước\",\"kind\":\"METERED_FLAT\","
                        + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":17000}}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEE_KIND_INVALID"));
        mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Phí\",\"kind\":\"FIXED\",\"meterType\":\"WATER\","
                        + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":300000}}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FEE_KIND_INVALID"));
    }

    @Test void duplicateNameIs409ButAllowedAfterEnding() throws Exception {
        UUID id = createId(electricity("2026-01-01", TIERS));
        mvc.perform(post(feesUrl()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(electricity("2026-01-01", TIERS).replace("Điện", "ĐIỆN")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_NAME_DUPLICATE"));
        mvc.perform(post("/v1/fees/" + id + "/end").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"endedOn\":\"2026-12-01\",\"version\":0}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.endedOn").value("2026-12-01"))
           .andExpect(jsonPath("$.version").value(1));
        create(electricity("2026-12-01", TIERS));
    }

    @Test void endedFeeIsHiddenUnlessIncludedAndCannotBeChanged() throws Exception {
        UUID id = createId(electricity("2026-01-01", TIERS));
        mvc.perform(post("/v1/fees/" + id + "/end").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"endedOn\":\"2026-11-24\",\"version\":0}")).andExpect(status().isOk());
        mvc.perform(get(feesUrl()).with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(feesUrl()).param("includeEnded", "true").with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$.length()").value(1));
        mvc.perform(put("/v1/fees/" + id).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Điện lực\",\"defaultQuantity\":1,\"version\":1}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_ENDED"));
        mvc.perform(post("/v1/fees/" + id + "/rates").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"effectiveFrom\":\"2026-12-01\",\"tiers\":[{\"upTo\":null,\"priceVnd\":1}]}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_ENDED"));
        mvc.perform(post("/v1/fees/" + id + "/end").with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"endedOn\":\"2026-12-31\",\"version\":1}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_ENDED"));
    }

    /** R7: hôm nay là 25/11/2026; ngừng từ hôm nay hoặc trước đó thì ẩn, ngừng từ ngày sau thì còn hiện. */
    @Test void feeEndingInTheFutureStaysListedUntilThatDate() throws Exception {
        String[] ends = {"2026-11-24", "2026-11-25", "2026-11-26"};
        String[] names = {"Hôm qua", "Hôm nay", "Ngày mai"};
        for (int i = 0; i < 3; i++) {
            UUID id = createId("{\"name\":\"" + names[i] + "\",\"kind\":\"FIXED\","
                    + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":1000}}");
            mvc.perform(post("/v1/fees/" + id + "/end").with(TestJwt.withRoles("ADMIN"))
                    .contentType(APPLICATION_JSON).content("{\"endedOn\":\"" + ends[i] + "\",\"version\":0}"))
               .andExpect(status().isOk());
        }
        mvc.perform(get(feesUrl()).with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].name").value("Ngày mai"))
           .andExpect(jsonPath("$[0].endedOn").value("2026-11-26"));
        mvc.perform(get(feesUrl()).param("includeEnded", "true").with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$.length()").value(3));
        UUID future = UUID.fromString(JsonPath.read(mvc.perform(get(feesUrl()).with(TestJwt.withRoles("ADMIN")))
                .andReturn().getResponse().getContentAsString(), "$[0].id"));
        mvc.perform(put("/v1/fees/" + future).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Đổi tên\",\"defaultQuantity\":1,\"version\":1}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_ENDED"));
    }

    @Test void fixedFeeKeepsDefaultQuantity() throws Exception {
        String parking = create("{\"name\":\"Gửi xe\",\"kind\":\"FIXED\",\"defaultQuantity\":0,"
                + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":100000}}");
        String service = create("{\"name\":\"Phí dịch vụ\",\"kind\":\"FIXED\","
                + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":300000}}");
        assertThat((Integer) JsonPath.read(parking, "$.defaultQuantity")).isZero();
        assertThat((Integer) JsonPath.read(service, "$.defaultQuantity")).isEqualTo(1);
        UUID id = UUID.fromString(JsonPath.read(parking, "$.id"));
        mvc.perform(put("/v1/fees/" + id).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Gửi xe máy\",\"defaultQuantity\":2,\"version\":0}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Gửi xe máy"))
           .andExpect(jsonPath("$.defaultQuantity").value(2)).andExpect(jsonPath("$.version").value(1));
        mvc.perform(put("/v1/fees/" + id).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Gửi xe máy\",\"defaultQuantity\":2,\"version\":1}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(put("/v1/fees/" + id).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"Gửi xe máy\",\"defaultQuantity\":3,\"version\":0}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        mvc.perform(put("/v1/fees/" + id).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"phí DỊCH VỤ\",\"defaultQuantity\":3,\"version\":1}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("FEE_NAME_DUPLICATE"));
    }

    @Test void staffCannotCreateEditOrEnd() throws Exception {
        UUID id = createId(electricity("2026-01-01", TIERS));
        mvc.perform(post(feesUrl()).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(electricity("2026-01-01", TIERS).replace("Điện", "Nước")))
           .andExpect(status().isForbidden());
        mvc.perform(put("/v1/fees/" + id).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"name\":\"X\",\"defaultQuantity\":1,\"version\":0}"))
           .andExpect(status().isForbidden());
        mvc.perform(post("/v1/fees/" + id + "/end").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"endedOn\":\"2026-12-01\",\"version\":0}"))
           .andExpect(status().isForbidden());
        mvc.perform(post("/v1/fees/" + id + "/rates").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"effectiveFrom\":\"2026-12-01\",\"tiers\":[{\"upTo\":null,\"priceVnd\":1}]}"))
           .andExpect(status().isForbidden());
    }

    @Test void unknownPropertyOrFeeIs404() throws Exception {
        mvc.perform(post("/v1/properties/" + UUID.randomUUID() + "/fees").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(electricity("2026-01-01", TIERS)))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
        mvc.perform(get("/v1/properties/" + UUID.randomUUID() + "/fees").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
        mvc.perform(post("/v1/fees/" + UUID.randomUUID() + "/end").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"endedOn\":\"2026-12-01\",\"version\":0}"))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FEE_NOT_FOUND"));
    }
}
