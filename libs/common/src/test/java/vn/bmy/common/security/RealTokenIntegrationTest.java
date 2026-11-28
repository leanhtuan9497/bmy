package vn.bmy.common.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;

import vn.bmy.common.test.IntegrationTestBase;

/**
 * Chuỗi xác thực thật, không qua {@code TestJwt}: mã JWT ký bằng khóa RSA thử, gửi trong tiêu đề
 * {@code Authorization: Bearer}, đi qua bộ lọc, bộ giải mã của Spring Boot và {@code JwtAuthenticationConverter}
 * của thư viện.
 *
 * <p>Bộ khóa công khai (JWK set) phục vụ từ một máy chủ HTTP của JDK trên cổng ngẫu nhiên, nối qua {@code jwk-set-uri}.
 * {@code issuer-uri} là một chuỗi cố định không bao giờ được gọi: nó chỉ dùng để so với claim {@code iss}.
 */
@AutoConfigureMockMvc
class RealTokenIntegrationTest extends IntegrationTestBase {

    private static final String ISSUER = "http://issuer.invalid/realms/bmy";

    private static final RSAKey SIGNING_KEY = generateKey();
    private static final RSAKey OTHER_KEY = generateKey();
    private static final AtomicInteger JWK_REQUESTS = new AtomicInteger();
    private static final HttpServer JWK_SERVER = startJwkServer();

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> ISSUER);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + JWK_SERVER.getAddress().getPort() + "/certs");
    }

    @Autowired MockMvc mvc;

    @AfterAll
    static void stopJwkServer() {
        JWK_SERVER.stop(0);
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
        org.assertj.core.api.Assertions.assertThat(JWK_REQUESTS.get()).isPositive();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    /** Mã giống mã của Keycloak: {@code sub}, {@code preferred_username}, {@code realm_access.roles}, {@code scope}. */
    private static String token(RSAKey key, String issuer, List<String> roles, long expiresInSeconds) throws JOSEException {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("user-42")
                .claim("preferred_username", "lan")
                .claim("realm_access", Map.of("roles", roles))
                .claim("scope", "openid profile")
                .issueTime(Date.from(now.minusSeconds(Math.max(0, -expiresInSeconds) + 60)))
                .expirationTime(Date.from(now.plusSeconds(expiresInSeconds)))
                .jwtID(UUID.randomUUID().toString())
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
        jwt.sign(new RSASSASigner(key));
        return jwt.serialize();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Chỉ phục vụ khóa công khai của {@link #SIGNING_KEY}. Dừng ở {@link #stopJwkServer()}. */
    private static HttpServer startJwkServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/certs", exchange -> {
                JWK_REQUESTS.incrementAndGet();
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
