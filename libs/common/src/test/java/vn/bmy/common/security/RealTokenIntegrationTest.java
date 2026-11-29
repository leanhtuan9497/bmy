package vn.bmy.common.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bmy.common.security.SignedTestTokens.ISSUER;
import static vn.bmy.common.security.SignedTestTokens.OTHER_KEY;
import static vn.bmy.common.security.SignedTestTokens.SIGNING_KEY;
import static vn.bmy.common.security.SignedTestTokens.token;

import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import vn.bmy.common.test.IntegrationTestBase;

/**
 * Chuỗi xác thực thật, không qua {@code TestJwt}: mã JWT ký bằng khóa RSA thử ({@link SignedTestTokens}), gửi trong
 * tiêu đề {@code Authorization: Bearer}, đi qua bộ lọc, bộ giải mã của Spring Boot, {@code JwtAuthenticationConverter}
 * và luật vai trò của thư viện.
 *
 * <p>Bộ khóa công khai phục vụ từ {@link SignedTestTokens.JwkServer} trên cổng ngẫu nhiên, nối qua {@code jwk-set-uri}.
 * {@code issuer-uri} là một chuỗi cố định không bao giờ được gọi: nó chỉ dùng để so với claim {@code iss}.
 */
@AutoConfigureMockMvc
class RealTokenIntegrationTest extends IntegrationTestBase {

    private static final SignedTestTokens.JwkServer JWK_SERVER = SignedTestTokens.JwkServer.start();

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri", JWK_SERVER::jwkSetUri);
    }

    @Autowired MockMvc mvc;

    @AfterAll
    static void stopJwkServer() {
        JWK_SERVER.close();
    }

    @Test
    void adminTokenCanChangeConfig() throws Exception {
        mvc.perform(post("/v1/config").header("Authorization", bearer(token(SIGNING_KEY, ISSUER, List.of("ADMIN"), 300))))
           .andExpect(status().isOk());
    }

    @Test
    void staffTokenCanReadButNotChangeConfig() throws Exception {
        String staff = bearer(token(SIGNING_KEY, ISSUER, List.of("STAFF"), 300));
        mvc.perform(post("/v1/config").header("Authorization", staff))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/v1/ping").header("Authorization", staff)).andExpect(status().isOk());
    }

    @Test
    void currentUserComesFromRealToken() throws Exception {
        mvc.perform(get("/v1/me").header("Authorization", bearer(token(SIGNING_KEY, ISSUER, List.of("STAFF"), 300))))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value("user-42"))
           .andExpect(jsonPath("$.name").value("lan"));
    }

    @Test
    void otherIssuerIs401() throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization",
                        bearer(token(SIGNING_KEY, "http://khac.invalid/realms/bmy", List.of("ADMIN"), 300))))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void expiredTokenIs401() throws Exception {
        // Hết hạn 10 phút trước: vượt khoảng lệch đồng hồ 60 giây mặc định của Spring.
        mvc.perform(get("/v1/ping").header("Authorization", bearer(token(SIGNING_KEY, ISSUER, List.of("ADMIN"), -600))))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void tokenSignedByAnotherKeyIs401() throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization", bearer(token(OTHER_KEY, ISSUER, List.of("ADMIN"), 300))))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test
    void jwkSetIsFetchedFromLocalEndpoint() throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization", bearer(token(SIGNING_KEY, ISSUER, List.of("STAFF"), 300))))
           .andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(JWK_SERVER.requests()).isPositive();
    }

    // Chặn mặc định theo vai trò (Q-40), với mã thật: chỉ ADMIN, STAFF vào được /v1/**.

    @Test
    void ownerViewerTokenIs403OnV1() throws Exception {
        assertForbiddenOnPing(List.of("OWNER_VIEWER"));
    }

    @Test
    void tenantTokenIs403OnV1() throws Exception {
        assertForbiddenOnPing(List.of("TENANT"));
    }

    @Test
    void tokenWithoutRolesIs403OnV1() throws Exception {
        assertForbiddenOnPing(List.of());
    }

    @Test
    void ownerViewerTokenReachesExplicitlyOpenedPath() throws Exception {
        mvc.perform(get("/v1/owner-view/ping").header("Authorization", bearer(token(List.of("OWNER_VIEWER")))))
           .andExpect(status().isOk());
        mvc.perform(get("/v1/owner-view/ping").header("Authorization", bearer(token(List.of("STAFF")))))
           .andExpect(status().isForbidden())
           .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void pathOutsideV1IsDeniedByDefaultToo() throws Exception {
        for (List<String> roles : List.of(List.of("TENANT"), List.<String>of())) {
            mvc.perform(get("/v2/ping").header("Authorization", bearer(token(roles))))
               .andExpect(status().isForbidden())
               .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
               .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
        mvc.perform(get("/v2/ping").header("Authorization", bearer(token(List.of("STAFF")))))
           .andExpect(status().isOk());
    }

    private void assertForbiddenOnPing(List<String> roles) throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization", bearer(token(roles))))
           .andExpect(status().isForbidden())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.code").value("FORBIDDEN"))
           .andExpect(jsonPath("$.instance").value("/v1/ping"));
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}
