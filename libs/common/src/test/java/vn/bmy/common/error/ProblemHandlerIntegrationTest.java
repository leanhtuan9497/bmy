package vn.bmy.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

/** Định dạng lỗi {@code application/problem+json} của {@link ProblemHandler}, trên ứng dụng thử. */
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ProblemHandlerIntegrationTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;

    @Test
    void invalidBodyIsValidationFailedWithFieldErrors() throws Exception {
        mvc.perform(post("/v1/echo").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON).content("{\"name\":\" \"}"))
           .andExpect(status().isBadRequest())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.status").value(400))
           .andExpect(jsonPath("$.instance").value("/v1/echo"))
           .andExpect(jsonPath("$.errors", hasSize(1)))
           .andExpect(jsonPath("$.errors[0].field").value("name"))
           .andExpect(jsonPath("$.errors[0].message").isNotEmpty());
    }

    @Test
    void validBodyPassesAndVietnameseSurvives() throws Exception {
        mvc.perform(post("/v1/echo").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON).content("{\"name\":\"Lê Anh Tuấn\"}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.name").value("Lê Anh Tuấn"));
    }

    @Test
    void invalidRequestParamIsValidationFailed() throws Exception {
        mvc.perform(get("/v1/echo").param("size", "0").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.errors[0].field").value("size"));
    }

    @Test
    void malformedJsonIsMalformedRequest() throws Exception {
        mvc.perform(post("/v1/echo").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON).content("{\"name\":"))
           .andExpect(status().isBadRequest())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void typeMismatchIsMalformedRequest() throws Exception {
        mvc.perform(get("/v1/echo").param("size", "abc").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isBadRequest())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
    }

    @Test
    void unknownPathIsNotFound() throws Exception {
        mvc.perform(get("/v1/khong-co").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    void wrongMethodIsMethodNotAllowed() throws Exception {
        mvc.perform(post("/v1/ping").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isMethodNotAllowed())
           .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unexpectedErrorIs500WithoutInternalDetail() throws Exception {
        mvc.perform(get("/v1/crash").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isInternalServerError())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
           .andExpect(jsonPath("$.instance").value("/v1/crash"))
           .andExpect(content().string(not(containsString("bí mật"))))
           .andExpect(content().string(not(containsString("IllegalStateException"))))
           .andExpect(content().string(not(containsString("at vn.bmy"))));
    }

    @Test
    void unexpectedErrorLogsClassAndStackTraceButNotMessage(CapturedOutput output) throws Exception {
        // Thông điệp ngoại lệ có thể chép dữ liệu (dòng database vi phạm ràng buộc): log chỉ giữ tên lớp và vết gọi.
        mvc.perform(get("/v1/crash").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isInternalServerError());
        assertThat(output.getAll())
                .contains("Lỗi không mong muốn khi xử lý GET /v1/crash: java.lang.IllegalStateException")
                .contains("at vn.bmy.common.TestApplication$TestEndpoints.crash")
                .doesNotContain("chi tiết bí mật của máy chủ");
    }
}
