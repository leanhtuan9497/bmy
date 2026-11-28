package vn.bmy.common.test;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;

import java.util.List;
import java.util.Map;

import org.springframework.test.web.servlet.request.RequestPostProcessor;

import vn.bmy.common.security.KeycloakRoleConverter;

/**
 * Đăng nhập giả cho test MockMvc, thay cho mã thật của Keycloak.
 *
 * <p>Mã giả có {@code sub}, {@code preferred_username} (= {@code sub}) và {@code realm_access.roles}; quyền được tính
 * bằng chính {@link KeycloakRoleConverter} của thư viện, nên {@code withRoles("ADMIN")} cho quyền {@code ROLE_ADMIN}
 * như mã thật. Bỏ qua bước giải mã và kiểm chữ ký: không cần Keycloak, không gọi mạng.
 *
 * <pre>{@code
 * mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN")) ...)
 * }</pre>
 *
 * <p>Cần {@code spring-security-test} trên classpath test của dịch vụ.
 */
public final class TestJwt {

    /** {@code sub} của {@link #withRoles}. */
    public static final String TEST_USER = "test-user";

    private TestJwt() {
    }

    /** Người dùng {@code test-user} có các vai trò realm cho trước (ví dụ {@code "ADMIN"}, không có tiền tố {@code ROLE_}). */
    public static RequestPostProcessor withRoles(String... roles) {
        return withSubjectAndRoles(TEST_USER, roles);
    }

    /** Người dùng có {@code sub} và các vai trò realm cho trước. */
    public static RequestPostProcessor withSubjectAndRoles(String sub, String... roles) {
        return jwt()
                .jwt(token -> token
                        .subject(sub)
                        .claim("preferred_username", sub)
                        .claim("realm_access", Map.of("roles", List.of(roles))))
                .authorities(new KeycloakRoleConverter());
    }
}
