package vn.bmy.property.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

/** Log không được chứa dữ liệu dòng khi PostgreSQL báo vi phạm ràng buộc. */
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ConstraintLogRedactionTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entityManager;
    @Autowired TransactionTemplate transaction;

    @BeforeEach void clean() {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
    }

    @Test void uniqueViolationLogsNoRowData(CapturedOutput output) throws Exception {
        String owner = JsonPath.read(mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"Chủ O\",\"kind\":\"SELF\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String property = JsonPath.read(mvc.perform(post("/v1/properties").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"ownerId\":\"" + owner + "\",\"name\":\"Cơ sở A\",\"kind\":\"APARTMENT_BUILDING\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String body = "{\"code\":\"P.LOG-7f3a\",\"name\":\"Phòng log\",\"kind\":\"ROOM\",\"floor\":1,"
                + "\"listedRentVnd\":5000000}";
        mvc.perform(post("/v1/properties/" + property + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated());
        mvc.perform(post("/v1/properties/" + property + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("UNIT_CODE_DUPLICATE"));

        assertThat(output.getAll()).doesNotContain("P.LOG-7f3a").doesNotContain("Key (")
                .doesNotContain("Failing row");
    }

    @Test void notNullViolationThroughJpaLogsNoRowData(CapturedOutput output) {
        // Bỏ qua bước kiểm đầu vào: chèn thẳng qua phiên Hibernate một dòng owner có name = null,
        // để PostgreSQL báo "Failing row contains (...)" kèm MARK-51c9.
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> entityManager.createNativeQuery(
                "insert into owner (id, name, kind, phone, active, version, created_at, created_by, updated_at, "
                        + "updated_by) values (:id, null, 'SELF', 'MARK-51c9', true, 0, now(), 'x', now(), 'x')")
                .setParameter("id", UUID.randomUUID()).executeUpdate()))
                .isInstanceOf(Exception.class);

        assertThat(output.getAll()).doesNotContain("MARK-51c9").doesNotContain("Failing row");
    }
}
