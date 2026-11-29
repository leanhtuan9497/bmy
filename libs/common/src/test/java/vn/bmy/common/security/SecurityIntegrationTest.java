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
    @Autowired MockMvc mvc;   // ứng dụng thử có GET /v1/ping (ADMIN, STAFF theo luật mặc định),
                              // POST /v1/config (@PreAuthorize hasRole ADMIN), GET /public/hello,
                              // GET /v1/owner-view/ping (mở riêng cho OWNER_VIEWER)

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

    // Chặn mặc định theo vai trò (Q-40): /v1/** chỉ cho ADMIN, STAFF, trừ đường được mở rõ bằng BmyAuthorizationRules.

    @Test void ownerViewerIs403OnV1() throws Exception {
        mvc.perform(get("/v1/ping").with(TestJwt.withRoles("OWNER_VIEWER")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void tenantIs403OnV1() throws Exception {
        mvc.perform(get("/v1/ping").with(TestJwt.withRoles("TENANT")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void tokenWithoutRolesIs403OnV1() throws Exception {
        mvc.perform(get("/v1/ping").with(TestJwt.withRoles()))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void explicitlyOpenedPathAllowsOwnerViewer() throws Exception {
        // TestApplication mở /v1/owner-view/** chỉ cho OWNER_VIEWER: luật mở thay luật mặc định, STAFF không vào được.
        mvc.perform(get("/v1/owner-view/ping").with(TestJwt.withRoles("OWNER_VIEWER"))).andExpect(status().isOk());
        mvc.perform(get("/v1/owner-view/ping").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void publicAndHealthStayOpen() throws Exception {
        mvc.perform(get("/public/hello")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
    @Test void pathOutsideV1IsDeniedByDefaultToo() throws Exception {
        // Chặn mặc định cho mọi đường, không chỉ /v1/**: /v2/ping và đường actuator ngoài health cũng chỉ cho ADMIN, STAFF.
        for (String path : new String[] {"/v2/ping", "/actuator/info"}) {
            mvc.perform(get(path).with(TestJwt.withRoles("TENANT")))
               .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
            mvc.perform(get(path).with(TestJwt.withRoles()))
               .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        mvc.perform(get("/v2/ping").with(TestJwt.withRoles("STAFF"))).andExpect(status().isOk());
    }
    @Test void v1MatcherEdgesAreDeniedForTenant() throws Exception {
        // Biên của bộ khớp đường dẫn: /v1 (không gạch chéo) và /v1/ping/ (gạch chéo cuối) không lọt qua.
        mvc.perform(get("/v1").with(TestJwt.withRoles("TENANT")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/v1/ping/").with(TestJwt.withRoles("TENANT")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
