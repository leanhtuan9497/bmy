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
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class TenantApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    static final String BODY = """
        {"fullName":"Nguyễn Thị Ánh Tuyết","phone":"0903 123.456","email":"tuyet@example.com",
         "idNumber":"012345678901","dateOfBirth":"1990-05-17","nationality":"Việt Nam"}""";

    @BeforeEach @AfterEach void clean() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
        jdbc.update("delete from tenant");
    }

    private String create(String body) throws Exception {
        return mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private String putBody(long version, String fullName) {
        return "{\"fullName\":\"" + fullName + "\",\"phone\":\"0903123456\",\"version\":" + version + "}";
    }

    @Test void createReturns201AndKeepsVietnamese() throws Exception {
        String json = create(BODY);
        UUID id = UUID.fromString(JsonPath.read(json, "$.id"));
        assertThat((String) JsonPath.read(json, "$.fullName")).isEqualTo("Nguyễn Thị Ánh Tuyết");
        assertThat((String) JsonPath.read(json, "$.phone")).isEqualTo("0903123456");
        assertThat((Integer) JsonPath.read(json, "$.version")).isZero();
        mvc.perform(get("/v1/tenants/" + id).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.fullName").value("Nguyễn Thị Ánh Tuyết"))
           .andExpect(jsonPath("$.nationality").value("Việt Nam"))
           .andExpect(jsonPath("$.dateOfBirth").value("1990-05-17"))
           .andExpect(jsonPath("$.idPhotos").isEmpty());
        assertThat(jdbc.queryForObject("select created_by from tenant where id = ?", String.class, id))
                .isEqualTo("test-user");
        assertThat(jdbc.queryForObject("select full_name from tenant where id = ?", String.class, id))
                .isEqualTo("Nguyễn Thị Ánh Tuyết");
    }

    @Test void searchIgnoresDiacriticsAndCase() throws Exception {
        create(BODY);
        create("{\"fullName\":\"Đặng Văn Bình\",\"phone\":\"0988000111\"}");
        for (String q : new String[] {"nguyen thi anh", "ÁNH", "0903"}) {
            mvc.perform(get("/v1/tenants").param("q", q).with(TestJwt.withRoles("STAFF")))
               .andExpect(status().isOk())
               .andExpect(jsonPath("$.content.length()").value(1))
               .andExpect(jsonPath("$.content[0].fullName").value("Nguyễn Thị Ánh Tuyết"))
               .andExpect(jsonPath("$.content[0].idPhotoCount").value(0));
        }
        mvc.perform(get("/v1/tenants").param("q", "dang van").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.content[0].fullName").value("Đặng Văn Bình"));
        mvc.perform(get("/v1/tenants").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.content.length()").value(2));
        mvc.perform(get("/v1/tenants").param("q", "%").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get("/v1/tenants").param("size", "101").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isBadRequest());
    }

    @Test void updateWithStaleVersionIs409() throws Exception {
        UUID id = UUID.fromString(JsonPath.read(create(BODY), "$.id"));
        mvc.perform(put("/v1/tenants/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(putBody(0, "Tên mới")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mvc.perform(put("/v1/tenants/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(putBody(0, "Tên khác nữa")))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        mvc.perform(put("/v1/tenants/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"fullName\":\"X\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.errors[0].field").value("version"));
    }

    @Test void updateWithoutChangesKeepsVersion() throws Exception {
        UUID id = UUID.fromString(JsonPath.read(create("{\"fullName\":\"Lê Văn A\",\"phone\":\"0903123456\"}"), "$.id"));
        mvc.perform(put("/v1/tenants/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(putBody(0, "Lê Văn A")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(0));
        assertThat(jdbc.queryForObject("select version from tenant where id = ?", Long.class, id)).isZero();
    }

    /** Khách có một hợp đồng ở phòng mới; {@code activate} true thì kích hoạt luôn. */
    private UUID tenantWithContract(boolean activate) throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID propertyId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                propertyId, ownerId);
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'P.401', 'Phòng 401', 'ROOM', 7000000, true, 0, now(), 't', now(), 't')""",
                unitId, propertyId, ownerId);
        UUID id = UUID.fromString(JsonPath.read(create(BODY), "$.id"));
        String contract = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + id
                        + "\",\"startDate\":\"2027-01-01\",\"rentVnd\":7000000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        if (activate) {
            mvc.perform(post("/v1/contracts/" + (String) JsonPath.read(contract, "$.id") + "/activate")
                    .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON).content("{\"version\":0}"))
               .andExpect(status().isOk());
        }
        return id;
    }

    @Test void removingBothContactsOfTenantWithActiveContractIs409() throws Exception {
        UUID id = tenantWithContract(true);
        mvc.perform(put("/v1/tenants/" + id).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"version\":0}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("TENANT_CONTACT_REQUIRED"))
           .andExpect(jsonPath("$.detail")
                   .value("Khách đang đứng tên hợp đồng còn hiệu lực nên phải có số điện thoại hoặc email."));
        // Còn một trong hai thì được.
        mvc.perform(put("/v1/tenants/" + id).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"email\":\"tuyet@example.com\",\"version\":0}"))
           .andExpect(status().isOk());
    }

    @Test void removingBothContactsOfTenantWithOnlyDraftContractIsAllowed() throws Exception {
        UUID id = tenantWithContract(false);
        mvc.perform(put("/v1/tenants/" + id).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"version\":0}"))
           .andExpect(status().isOk());
    }

    @Test void invalidPhoneIs400WithFieldError() throws Exception {
        mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"A\",\"phone\":\"12ab\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.errors[0].field").value("phone"))
           .andExpect(jsonPath("$.errors[0].message").value("Số điện thoại không hợp lệ"));
        mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"  \"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("fullName"));
        mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"A\",\"dateOfBirth\":\"2999-01-01\"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("dateOfBirth"));
    }

    @Test void unknownIdIs404TenantNotFound() throws Exception {
        mvc.perform(get("/v1/tenants/" + UUID.randomUUID()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));
        mvc.perform(put("/v1/tenants/" + UUID.randomUUID()).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(putBody(0, "A")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));
    }

    @Test void tenantRoleIs403() throws Exception {
        mvc.perform(get("/v1/tenants").with(TestJwt.withRoles("TENANT"))).andExpect(status().isForbidden());
        mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("TENANT")).contentType(APPLICATION_JSON)
                .content(BODY)).andExpect(status().isForbidden());
    }

    @Test void noTokenIs401() throws Exception {
        mvc.perform(get("/v1/tenants")).andExpect(status().isUnauthorized());
    }

    @Test void createdTenantIsNotInAnyLogLine(CapturedOutput output) throws Exception {
        create("{\"fullName\":\"Log Test\",\"idNumber\":\"MARK-ID-77\",\"dateOfBirth\":\"1981-02-03\"}");
        // Yêu cầu sai làm 400, và trùng khóa/ràng buộc: thân yêu cầu không được vào log.
        mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Log Test\",\"idNumber\":\"MARK-ID-77\",\"dateOfBirth\":\"1981-02-03\","
                        + "\"phone\":\"bad\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Log Test\",\"idNumber\":\"MARK-ID-77\",\"dateOfBirth\":\"1981-02-03\","))
                .andExpect(status().isBadRequest());
        assertThat(output.getAll()).doesNotContain("MARK-ID-77").doesNotContain("1981-02-03");
    }
}
