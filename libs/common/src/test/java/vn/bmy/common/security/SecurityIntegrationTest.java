package vn.bmy.common.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

@AutoConfigureMockMvc
class SecurityIntegrationTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;   // ứng dụng thử có GET /v1/ping (mọi người đã đăng nhập),
                              // POST /v1/config (@PreAuthorize hasRole ADMIN), GET /public/hello

    @Test void noTokenIs401() throws Exception {
        mvc.perform(get("/v1/ping")).andExpect(status().isUnauthorized());
    }
    @Test void staffCanRead() throws Exception {
        mvc.perform(get("/v1/ping").with(TestJwt.withRoles("STAFF"))).andExpect(status().isOk());
    }
    @Test void staffCannotChangeConfig() throws Exception {
        mvc.perform(post("/v1/config").with(TestJwt.withRoles("STAFF"))).andExpect(status().isForbidden());
    }
    @Test void adminCanChangeConfig() throws Exception {
        mvc.perform(post("/v1/config").with(TestJwt.withRoles("ADMIN"))).andExpect(status().isOk());
    }
    @Test void publicPathNeedsNoToken() throws Exception {
        mvc.perform(get("/public/hello")).andExpect(status().isOk());
    }
    @Test void healthNeedsNoToken() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
    @Test void domainExceptionBecomesProblemJson() throws Exception {
        mvc.perform(get("/v1/boom").with(TestJwt.withRoles("ADMIN")))   // ném DomainException(CONFLICT, "X_CODE", "lý do")
           .andExpect(status().isConflict())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("X_CODE"))
           .andExpect(jsonPath("$.detail").value("lý do"));
    }

    // Các test dưới đây thêm ngoài brief: thân lỗi 401/403 cũng là problem+json, và các chi tiết khác.

    @Test void noTokenBodyIsProblemJson() throws Exception {
        mvc.perform(get("/v1/ping"))
           .andExpect(status().isUnauthorized())
           .andExpect(header().string("WWW-Authenticate", org.hamcrest.Matchers.startsWith("Bearer")))
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.status").value(401))
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"))
           .andExpect(jsonPath("$.instance").value("/v1/ping"));
    }
    @Test void malformedTokenIs401ProblemJson() throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization", "Bearer khong-phai-jwt"))
           .andExpect(status().isUnauthorized())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
    @Test void forbiddenBodyIsProblemJson() throws Exception {
        mvc.perform(post("/v1/config").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.status").value(403))
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void methodSecurityWithoutTokenIs401() throws Exception {
        // Đường dẫn /public/** mở, nhưng phương thức đòi ADMIN: khách chưa đăng nhập nhận 401, không phải 403.
        mvc.perform(get("/public/guarded"))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
    @Test void currentUserComesFromToken() throws Exception {
        mvc.perform(get("/v1/me").with(TestJwt.withSubjectAndRoles("user-1", "STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value("user-1"))
           .andExpect(jsonPath("$.name").value("user-1"));
    }
    @Test void withRolesUsesTestUserSubject() throws Exception {
        mvc.perform(get("/v1/me").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.id").value("test-user"));
    }
    @Test void otherActuatorEndpointsNeedToken() throws Exception {
        mvc.perform(get("/actuator/info")).andExpect(status().isUnauthorized());
    }
}
