package vn.bmy.common.security;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.ManagementWebSecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.web.OAuth2ResourceServerWebSecurityAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.util.StringUtils;

import jakarta.servlet.DispatcherType;
import vn.bmy.common.error.Problems;

/**
 * Tự cấu hình bảo mật cho dịch vụ web servlet: xác thực bằng mã JWT của Keycloak.
 *
 * <ul>
 *   <li>Mọi đường dẫn cần đăng nhập, trừ {@code /actuator/health/**} và {@code /public/**}.</li>
 *   <li>Vai trò lấy từ {@code realm_access.roles} ({@link KeycloakRoleConverter}), thành quyền {@code ROLE_<tên>}.</li>
 *   <li>Bật kiểm tra quyền ở mức phương thức ({@code @PreAuthorize}).</li>
 *   <li>Không phiên (stateless), không CSRF: mỗi yêu cầu mang mã trong tiêu đề {@code Authorization: Bearer}.</li>
 *   <li>401 và 403 trả {@code application/problem+json} với {@code code} {@code UNAUTHENTICATED}, {@code FORBIDDEN}.</li>
 * </ul>
 *
 * <p>Kiểm chữ ký, hạn và issuer của mã do bộ giải mã của Spring Boot đảm nhiệm, dựng từ hai thuộc tính bắt buộc
 * {@value #ISSUER_URI} và {@value #JWK_SET_URI}. Thiếu một trong hai thì ứng dụng không khởi động.
 *
 * <p>Chỉ bật trong ứng dụng servlet; gateway (phản ứng) không dùng thư viện này.
 */
@AutoConfiguration(
        after = OAuth2ResourceServerAutoConfiguration.class,
        before = {ServletWebSecurityAutoConfiguration.class, OAuth2ResourceServerWebSecurityAutoConfiguration.class,
                ManagementWebSecurityAutoConfiguration.class})
@ConditionalOnWebApplication(type = Type.SERVLET)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityAutoConfiguration {

    /** Chuỗi issuer phải có trong mã (so nguyên văn), đọc từ biến môi trường {@code BMY_ISSUER_URI}. */
    public static final String ISSUER_URI = "spring.security.oauth2.resourceserver.jwt.issuer-uri";

    /** Nơi tải khóa ký của Keycloak, đọc từ biến môi trường {@code BMY_JWK_SET_URI}. */
    public static final String JWK_SET_URI = "spring.security.oauth2.resourceserver.jwt.jwk-set-uri";

    @Bean
    SecurityFilterChain bmySecurityFilterChain(HttpSecurity http, OAuth2ResourceServerProperties properties) throws Exception {
        requireProperty(properties.getJwt().getIssuerUri(), ISSUER_URI, "BMY_ISSUER_URI", "http://localhost:8081/realms/bmy");
        requireProperty(properties.getJwt().getJwkSetUri(), JWK_SET_URI, "BMY_JWK_SET_URI",
                "http://keycloak:8080/realms/bmy/protocol/openid-connect/certs");

        JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();
        authenticationConverter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());

        AuthenticationEntryPoint entryPoint = problemEntryPoint();
        AccessDeniedHandler accessDeniedHandler = problemAccessDeniedHandler();

        http.authorizeHttpRequests(requests -> requests
                        // Lượt chuyển /error của bộ chứa servlet không bị đòi đăng nhập lần nữa (lỗi đã được quyết ở lượt đầu).
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/actuator/health/**", "/public/**").permitAll()
                        .anyRequest().authenticated())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(authenticationConverter))
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    /** 401: giữ tiêu đề {@code WWW-Authenticate: Bearer ...} của Spring, thân là problem+json. */
    private static AuthenticationEntryPoint problemEntryPoint() {
        BearerTokenAuthenticationEntryPoint bearer = new BearerTokenAuthenticationEntryPoint();
        return (request, response, exception) -> {
            bearer.commence(request, response, exception);
            Problems.write(request, response, Problems.unauthenticated());
        };
    }

    /** 403: giữ tiêu đề {@code WWW-Authenticate} của Spring, thân là problem+json. */
    private static AccessDeniedHandler problemAccessDeniedHandler() {
        BearerTokenAccessDeniedHandler bearer = new BearerTokenAccessDeniedHandler();
        return (request, response, exception) -> {
            bearer.handle(request, response, exception);
            Problems.write(request, response, Problems.forbidden());
        };
    }

    private static void requireProperty(String value, String property, String variable, String example) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException("Thiếu cấu hình bảo mật " + property + " (đặt qua biến môi trường "
                    + variable + ", ví dụ " + example + "). Dịch vụ không khởi động khi chưa cấu hình xác thực.");
        }
    }
}
