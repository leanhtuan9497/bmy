package vn.bmy.common.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.security.autoconfigure.actuate.web.servlet.ManagementWebSecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.web.OAuth2ResourceServerWebSecurityAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.util.StringUtils;

import jakarta.servlet.DispatcherType;
import vn.bmy.common.error.Problems;

/**
 * Tự cấu hình bảo mật cho dịch vụ web servlet: xác thực bằng mã JWT của Keycloak.
 *
 * <ul>
 *   <li>{@code /actuator/health/**} và {@code /public/**} mở, không cần mã.</li>
 *   <li>Mọi đường dẫn khác ({@code /v1/**}, {@code /v2/**}, actuator ngoài health...) chỉ cho vai trò {@code ADMIN}
 *       hoặc {@code STAFF} (chặn mặc định), trừ đường dịch vụ mở rõ bằng bean {@link BmyAuthorizationRules}.</li>
 *   <li>Vai trò lấy từ {@code realm_access.roles} ({@link KeycloakRoleConverter}), thành quyền {@code ROLE_<tên>}.</li>
 *   <li>Bật kiểm tra quyền ở mức phương thức ({@code @PreAuthorize}).</li>
 *   <li>Không phiên (stateless), không CSRF: mỗi yêu cầu mang mã trong tiêu đề {@code Authorization: Bearer}.</li>
 *   <li>401 và 403 trả {@code application/problem+json} với {@code code} {@code UNAUTHENTICATED}, {@code FORBIDDEN}.</li>
 *   <li>Không tải được khóa ký để kiểm mã: 503 {@code AUTH_UNAVAILABLE}, cũng dạng problem+json.</li>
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

    private static final Logger log = LoggerFactory.getLogger(SecurityAutoConfiguration.class);

    /** Chuỗi issuer phải có trong mã (so nguyên văn), đọc từ biến môi trường {@code BMY_ISSUER_URI}. */
    public static final String ISSUER_URI = "spring.security.oauth2.resourceserver.jwt.issuer-uri";

    /** Nơi tải khóa ký của Keycloak, đọc từ biến môi trường {@code BMY_JWK_SET_URI}. */
    public static final String JWK_SET_URI = "spring.security.oauth2.resourceserver.jwt.jwk-set-uri";

    @Bean
    SecurityFilterChain bmySecurityFilterChain(HttpSecurity http, OAuth2ResourceServerProperties properties,
            ObjectProvider<BmyAuthorizationRules> serviceRules) throws Exception {
        requireProperty(properties.getJwt().getIssuerUri(), ISSUER_URI, "BMY_ISSUER_URI", "http://localhost:8081/realms/bmy");
        requireProperty(properties.getJwt().getJwkSetUri(), JWK_SET_URI, "BMY_JWK_SET_URI",
                "http://keycloak:8080/realms/bmy/protocol/openid-connect/certs");

        JwtAuthenticationConverter authenticationConverter = new JwtAuthenticationConverter();
        authenticationConverter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());

        AuthenticationEntryPoint entryPoint = problemEntryPoint();
        AccessDeniedHandler accessDeniedHandler = problemAccessDeniedHandler();
        AuthenticationFailureHandler bearerFailureHandler = bearerFailureHandler(entryPoint);

        // Luật khớp đầu tiên thắng; thứ tự dưới đây là một phần của hợp đồng bảo mật (xem libs-common.md).
        http.authorizeHttpRequests(requests -> {
                    // Lượt chuyển /error của bộ chứa servlet không bị đòi đăng nhập lần nữa (lỗi đã được quyết ở lượt đầu).
                    requests.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers("/actuator/health/**", "/public/**").permitAll();
                    // Đường dịch vụ mở rõ cho vai trò khác, theo @Order của các bean.
                    serviceRules.orderedStream().forEach(rules -> rules.configure(requests));
                    // Chặn mặc định (Q-40) cho mọi đường còn lại, không chỉ /v1/**: chỉ nhân sự vận hành.
                    requests.anyRequest().hasAnyRole("ADMIN", "STAFF");
                })
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(authenticationConverter))
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        // Bộ cấu hình không có chỗ đặt AuthenticationFailureHandler cho bộ lọc mã Bearer: gắn sau khi dựng.
                        .withObjectPostProcessor(new ObjectPostProcessor<BearerTokenAuthenticationFilter>() {
                            @Override
                            public <O extends BearerTokenAuthenticationFilter> O postProcess(O filter) {
                                filter.setAuthenticationFailureHandler(bearerFailureHandler);
                                return filter;
                            }
                        }))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return http.build();
    }

    /**
     * Xử lý mã Bearer không qua được bước xác thực.
     *
     * <p>{@link AuthenticationServiceException} là lỗi của hệ thống xác thực, không phải của mã: bộ giải mã không tải
     * được khóa ký (Keycloak chết, mạng đứt, tên máy không phân giải được, bộ khóa hỏng). Mã có thể hoàn toàn hợp lệ,
     * nên trả 503 {@code AUTH_UNAVAILABLE} để bên gọi thử lại, không bắt đăng nhập lại. Mặc định của Spring ném lại
     * ngoại lệ này (thành 500). Mọi lỗi xác thực khác (mã sai dạng, sai chữ ký, hết hạn, sai issuer) vẫn là 401.
     */
    private static AuthenticationFailureHandler bearerFailureHandler(AuthenticationEntryPoint entryPoint) {
        return (request, response, exception) -> {
            if (exception instanceof AuthenticationServiceException) {
                // Một dòng cho mỗi yêu cầu, không stack trace: khi Keycloak chết, mọi yêu cầu đều đi qua đây.
                log.warn("Không kiểm tra được mã đăng nhập cho {} {}: không tới được nơi cấp khóa ký, nguyên nhân gốc={}",
                        request.getMethod(), request.getRequestURI(),
                        NestedExceptionUtils.getMostSpecificCause(exception).getClass().getName());
                Problems.write(request, response, Problems.authUnavailable());
                return;
            }
            entryPoint.commence(request, response, exception);
        };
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
