package vn.bmy.common.security;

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
 * Mã JWT thật cho test chuỗi xác thực, không qua {@code TestJwt}: ký RS256 bằng khóa RSA thử, có các claim như mã
 * của Keycloak ({@code sub}, {@code preferred_username}, {@code realm_access.roles}, {@code scope}).
 *
 * <p>Khóa công khai của {@link #SIGNING_KEY} phục vụ qua {@link JwkServer}, một máy chủ HTTP của JDK trên cổng
 * ngẫu nhiên, nối vào {@code jwk-set-uri}. {@link #ISSUER} chỉ dùng để so với claim {@code iss}, không bao giờ được gọi.
 */
final class SignedTestTokens {

    static final String ISSUER = "http://issuer.invalid/realms/bmy";

    /** Khóa ký mà {@link JwkServer} công bố. */
    static final RSAKey SIGNING_KEY = generateKey();

    /** Khóa không được công bố: mã ký bằng nó phải bị từ chối. */
    static final RSAKey OTHER_KEY = generateKey();

    private SignedTestTokens() {
    }

    /** Mã ký bằng {@link #SIGNING_KEY}, issuer {@link #ISSUER}, còn hạn 5 phút, có các vai trò realm cho trước. */
    static String token(List<String> roles) throws JOSEException {
        return token(SIGNING_KEY, ISSUER, roles, 300);
    }

    /** Mã của người dùng {@code user-42} ({@code preferred_username} {@code lan}); hạn âm là đã hết hạn. */
    static String token(RSAKey key, String issuer, List<String> roles, long expiresInSeconds) throws JOSEException {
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

    /** Máy chủ khóa thử: chỉ phục vụ khóa công khai của {@link #SIGNING_KEY} ở {@code /certs}, đếm số lần được gọi. */
    static final class JwkServer implements AutoCloseable {

        private final HttpServer server;
        private final AtomicInteger requests = new AtomicInteger();

        private JwkServer(HttpServer server) {
            this.server = server;
        }

        static JwkServer start() {
            try {
                HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
                JwkServer jwkServer = new JwkServer(server);
                byte[] body = new JWKSet(SIGNING_KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
                server.createContext("/certs", exchange -> {
                    jwkServer.requests.incrementAndGet();
                    exchange.getResponseHeaders().add("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, body.length);
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(body);
                    }
                });
                server.start();
                return jwkServer;
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        String jwkSetUri() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/certs";
        }

        int requests() {
            return requests.get();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
