package vn.bmy.gateway.config;

import java.util.List;

import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.server.resource.web.access.server.BearerTokenServerAccessDeniedHandler;
import org.springframework.security.oauth2.server.resource.web.server.BearerTokenServerAuthenticationEntryPoint;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authorization.ServerAccessDeniedHandler;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.security.web.server.savedrequest.NoOpServerRequestCache;
import org.springframework.security.web.server.util.matcher.ServerWebExchangeMatchers;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsConfigurationSource;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;

import vn.bmy.gateway.exception.ProblemWriter;

/**
 * Bảo mật của gateway.
 *
 * <ul>
 *   <li>{@code /public/**} và {@code /actuator/health/**}: mở, không kiểm mã. Tiêu đề {@code Authorization} nếu có được
 *       chuyển nguyên cho dịch vụ, gateway không đọc.</li>
 *   <li>Mọi đường dẫn khác (gồm {@code /api/**} và các đường actuator khác): cần mã JWT hợp lệ của Keycloak (chữ ký,
 *       hạn, issuer). Kiểm do bộ giải mã của Spring Boot làm, dựng từ hai thuộc tính bắt buộc {@value #ISSUER_URI}
 *       ({@code BMY_ISSUER_URI}) và {@value #JWK_SET_URI} ({@code BMY_JWK_SET_URI}), như ở các dịch vụ.</li>
 *   <li>Gateway không kiểm vai trò, không sửa hay bỏ tiêu đề {@code Authorization}, không thêm tiêu đề danh tính:
 *       từng dịch vụ tự kiểm lại mã và vai trò.</li>
 *   <li>CORS: nguồn lấy từ {@code BMY_WEB_ORIGIN}; yêu cầu thăm dò (preflight) không cần mã.</li>
 *   <li>Không phiên, không CSRF. 401 trả problem+json {@code UNAUTHENTICATED}, giữ tiêu đề {@code WWW-Authenticate}.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
class SecurityConfig {

    static final String ISSUER_URI = "spring.security.oauth2.resourceserver.jwt.issuer-uri";
    static final String JWK_SET_URI = "spring.security.oauth2.resourceserver.jwt.jwk-set-uri";

    /** Đường dẫn mở. Khớp trước chuỗi cần đăng nhập. */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    SecurityWebFilterChain openSecurityFilterChain(ServerHttpSecurity http, CorsConfigurationSource cors) {
        http.securityMatcher(ServerWebExchangeMatchers.pathMatchers("/public/**", "/actuator/health", "/actuator/health/**"))
                .authorizeExchange(exchanges -> exchanges.anyExchange().permitAll());
        return common(http, cors).build();
    }

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 1)
    SecurityWebFilterChain apiSecurityFilterChain(ServerHttpSecurity http, CorsConfigurationSource cors,
            OAuth2ResourceServerProperties properties) {
        requireProperty(properties.getJwt().getIssuerUri(), ISSUER_URI, "BMY_ISSUER_URI", "http://localhost:8081/realms/bmy");
        requireProperty(properties.getJwt().getJwkSetUri(), JWK_SET_URI, "BMY_JWK_SET_URI",
                "http://keycloak:8080/realms/bmy/protocol/openid-connect/certs");

        ServerAuthenticationEntryPoint entryPoint = problemEntryPoint();
        ServerAccessDeniedHandler accessDeniedHandler = problemAccessDeniedHandler();
        http.authorizeExchange(exchanges -> exchanges.anyExchange().authenticated())
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .jwt(Customizer.withDefaults())
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(accessDeniedHandler));
        return common(http, cors).build();
    }

    /**
     * Nguồn từ {@code bmy.gateway.web-origins} ({@code BMY_WEB_ORIGIN}). Danh sách trống thì mọi yêu cầu gọi chéo đều bị
     * từ chối (403), kể cả yêu cầu thăm dò.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(GatewayProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(properties.webOriginList());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static ServerHttpSecurity common(ServerHttpSecurity http, CorsConfigurationSource cors) {
        return http.cors(c -> c.configurationSource(cors))
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .requestCache(cache -> cache.requestCache(NoOpServerRequestCache.getInstance()))
                .securityContextRepository(NoOpServerSecurityContextRepository.getInstance());
    }

    /** 401: tiêu đề {@code WWW-Authenticate: Bearer ...} của Spring, thân problem+json. */
    private static ServerAuthenticationEntryPoint problemEntryPoint() {
        BearerTokenServerAuthenticationEntryPoint bearer = new BearerTokenServerAuthenticationEntryPoint();
        return (exchange, exception) -> bearer.commence(withoutComplete(exchange), exception)
                .then(ProblemWriter.write(exchange, HttpStatus.UNAUTHORIZED, ProblemWriter.UNAUTHENTICATED,
                        "Cần đăng nhập: thiếu mã đăng nhập, hoặc mã không hợp lệ hay đã hết hạn."));
    }

    /** 403: không xảy ra trong luồng thường (gateway không kiểm vai trò); vẫn trả problem+json cho đồng bộ. */
    private static ServerAccessDeniedHandler problemAccessDeniedHandler() {
        BearerTokenServerAccessDeniedHandler bearer = new BearerTokenServerAccessDeniedHandler();
        return (exchange, exception) -> bearer.handle(withoutComplete(exchange), exception)
                .then(ProblemWriter.write(exchange, HttpStatus.FORBIDDEN, ProblemWriter.FORBIDDEN,
                        "Bạn không có quyền thực hiện thao tác này."));
    }

    /**
     * Bộ xử lý của Spring đặt mã HTTP và tiêu đề rồi kết thúc phản hồi. Bỏ bước kết thúc để còn ghi được thân lỗi.
     */
    private static ServerWebExchange withoutComplete(ServerWebExchange exchange) {
        ServerHttpResponseDecorator response = new ServerHttpResponseDecorator(exchange.getResponse()) {
            @Override
            public Mono<Void> setComplete() {
                return Mono.empty();
            }
        };
        return exchange.mutate().response(response).build();
    }

    private static void requireProperty(String value, String property, String variable, String example) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException("Thiếu cấu hình bảo mật " + property + " (đặt qua biến môi trường "
                    + variable + ", ví dụ " + example + "). Gateway không khởi động khi chưa cấu hình xác thực.");
        }
    }
}
