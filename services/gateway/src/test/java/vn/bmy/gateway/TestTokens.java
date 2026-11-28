package vn.bmy.gateway;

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

import org.springframework.test.context.DynamicPropertyRegistry;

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

/**
 * Mã đăng nhập thử cho test của gateway: JWT ký RS256 bằng khóa RSA thử, giống mã của Keycloak.
 *
 * <p>Bộ khóa công khai (JWK set) phục vụ từ một máy chủ HTTP của JDK trên cổng ngẫu nhiên, dùng chung cho cả JVM chạy
 * test. Issuer là một chuỗi cố định không bao giờ được gọi, chỉ để so với claim {@code iss}.
 */
final class TestTokens {

    static final String ISSUER = "http://issuer.invalid/realms/bmy";

    private static final RSAKey SIGNING_KEY = generateKey();
    private static final RSAKey OTHER_KEY = generateKey();
    private static final HttpServer JWK_SERVER = startJwkServer();
    /** Cùng một chuỗi mỗi lần gọi, để test so được tiêu đề {@code Authorization} mà dịch vụ phía sau nhận. */
    private static final String VALID_TOKEN = token(SIGNING_KEY, ISSUER, 3600);

    private TestTokens() {
    }

    /** Đặt {@code BMY_ISSUER_URI} và {@code BMY_JWK_SET_URI} trỏ tới issuer thử và máy chủ khóa thử. */
    static void register(DynamicPropertyRegistry registry) {
        registry.add("BMY_ISSUER_URI", () -> ISSUER);
        registry.add("BMY_JWK_SET_URI", () -> "http://127.0.0.1:" + JWK_SERVER.getAddress().getPort() + "/certs");
    }

    static String validToken() {
        return VALID_TOKEN;
    }

    /** Hết hạn 10 phút trước: vượt khoảng lệch đồng hồ 60 giây mặc định của Spring. */
    static String expiredToken() {
        return token(SIGNING_KEY, ISSUER, -600);
    }

    static String tokenFromOtherKey() {
        return token(OTHER_KEY, ISSUER, 3600);
    }

    static String tokenWithIssuer(String issuer) {
        return token(SIGNING_KEY, issuer, 3600);
    }

    private static String token(RSAKey key, String issuer, long expiresInSeconds) {
        Instant now = Instant.now();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .subject("user-42")
                .claim("preferred_username", "lan")
                .claim("realm_access", Map.of("roles", List.of("STAFF")))
                .issueTime(Date.from(now.minusSeconds(Math.max(0, -expiresInSeconds) + 60)))
                .expirationTime(Date.from(now.plusSeconds(expiresInSeconds)))
                .jwtID(UUID.randomUUID().toString())
                .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
        try {
            jwt.sign(new RSASSASigner(key));
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
        return jwt.serialize();
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Chỉ phục vụ khóa công khai của {@link #SIGNING_KEY}. Dừng khi JVM kết thúc. */
    private static HttpServer startJwkServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
            byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/certs", exchange -> {
                exchange.getResponseHeaders().add("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
            return server;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
