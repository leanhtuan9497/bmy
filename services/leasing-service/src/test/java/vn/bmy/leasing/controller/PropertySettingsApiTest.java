package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

@AutoConfigureMockMvc
class PropertySettingsApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    UUID propertyId;

    @BeforeEach void setUp() {
        jdbc.update("delete from property_settings");
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Apartment', 'APARTMENT', null, true, 0, now(), 't', now(), 't')""",
                propertyId, UUID.randomUUID());
    }

    static String body(int readingDay, String kind, String dueDay, String timing, int issueDay, String version) {
        return "{\"readingDay\":" + readingDay + ",\"schedule\":{\"kind\":\"" + kind + "\",\"dueDay\":" + dueDay
                + ",\"timing\":\"" + timing + "\",\"issueDay\":" + issueDay + "}"
                + (version == null ? "" : ",\"version\":" + version) + "}";
    }

    private String url() {
        return "/v1/properties/" + propertyId + "/settings";
    }

    @Test void unknownSettingsReturnDefaultsWithoutWriting() throws Exception {
        mvc.perform(get(url()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.propertyId").value(propertyId.toString()))
           .andExpect(jsonPath("$.isDefault").value(true))
           .andExpect(jsonPath("$.readingDay").value(25))
           .andExpect(jsonPath("$.schedule.kind").value("FIXED_DAY"))
           .andExpect(jsonPath("$.schedule.dueDay").value(5))
           .andExpect(jsonPath("$.schedule.timing").value("PREPAID"))
           .andExpect(jsonPath("$.schedule.issueDay").value(26));
        assertThat(jdbc.queryForObject("select count(*) from property_settings", Long.class)).isZero();
    }

    @Test void adminPutsAndReadsBack() throws Exception {
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(20, "FIXED_DAY", "0", "POSTPAID", 15, null)))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.isDefault").value(false))
           .andExpect(jsonPath("$.version").value(0));
        mvc.perform(get(url()).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.isDefault").value(false))
           .andExpect(jsonPath("$.readingDay").value(20))
           .andExpect(jsonPath("$.schedule.dueDay").value(0))
           .andExpect(jsonPath("$.schedule.timing").value("POSTPAID"))
           .andExpect(jsonPath("$.schedule.issueDay").value(15));
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(10, "START_DAY", "null", "PREPAID", 7, "0")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.schedule.kind").value("START_DAY"))
           .andExpect(jsonPath("$.schedule.dueDay").doesNotExist());
        assertThat(jdbc.queryForObject("select due_day from property_settings where property_id = ?", Integer.class,
                propertyId)).isNull();
        assertThat(jdbc.queryForObject("select created_by from property_settings where property_id = ?", String.class,
                propertyId)).isEqualTo("test-user");
    }

    @Test void putWithoutChangesKeepsVersion() throws Exception {
        String same = body(20, "FIXED_DAY", "5", "PREPAID", 26, null);
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON).content(same))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(20, "FIXED_DAY", "5", "PREPAID", 26, "0")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
    }

    @Test void staffPutIs403() throws Exception {
        mvc.perform(put(url()).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content(body(25, "FIXED_DAY", "5", "PREPAID", 26, null)))
           .andExpect(status().isForbidden());
    }

    @Test void startDayWithDueDayIs400ScheduleInvalid() throws Exception {
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(25, "START_DAY", "5", "PREPAID", 26, null)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("SCHEDULE_INVALID"));
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(25, "FIXED_DAY", "null", "PREPAID", 26, null)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("SCHEDULE_INVALID"));
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(25, "FIXED_DAY", "5", "PREPAID", 29, null)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("SCHEDULE_INVALID"));
        assertThat(jdbc.queryForObject("select count(*) from property_settings", Long.class)).isZero();
    }

    @Test void readingDay29Is400() throws Exception {
        for (int day : new int[] {29, 0}) {
            mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                    .content(body(day, "FIXED_DAY", "5", "PREPAID", 26, null)))
               .andExpect(status().isBadRequest())
               .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
               .andExpect(jsonPath("$.errors[0].field").value("readingDay"));
        }
    }

    @Test void putForUnknownPropertyIs404() throws Exception {
        mvc.perform(put("/v1/properties/" + UUID.randomUUID() + "/settings").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body(25, "FIXED_DAY", "5", "PREPAID", 26, null)))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
        mvc.perform(get("/v1/properties/" + UUID.randomUUID() + "/settings").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
    }

    @Test void staleVersionIs409() throws Exception {
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(20, "FIXED_DAY", "5", "PREPAID", 26, null))).andExpect(status().isOk());
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(21, "FIXED_DAY", "5", "PREPAID", 26, "0"))).andExpect(status().isOk());
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(22, "FIXED_DAY", "5", "PREPAID", 26, "0")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        mvc.perform(put(url()).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body(22, "FIXED_DAY", "5", "PREPAID", 26, null)))
           .andExpect(status().isBadRequest());
    }
}
