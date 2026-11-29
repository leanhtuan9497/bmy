package vn.bmy.gateway;

import static com.github.tomakehurst.wiremock.client.WireMock.absent;
import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.equalToJson;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.okForContentType;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.io.IOException;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.github.tomakehurst.wiremock.WireMockServer;

/**
 * Định tuyến, kiểm tra đăng nhập, CORS và định dạng lỗi của gateway.
 *
 * <p>{@code backend} giả property-service: máy chủ HTTP thử (WireMock) ghi lại mọi yêu cầu nhận được và trả 200 cho mọi
 * đường dẫn. Mã đăng nhập thử ký bằng khóa thử của {@link TestTokens}; gateway tải khóa công khai từ máy chủ khóa thử.
 */
@AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = RANDOM_PORT)
class GatewayRoutingTest {

    private static final String WEB_ORIGIN = "https://app.bmy.test";
    private static final String OTHER_ORIGIN = "https://evil.example";

    static final WireMockServer backend = startBackend();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestTokens.register(registry);
        registry.add("BMY_PROPERTY_URL", backend::baseUrl);
        // Dịch vụ chưa có: để trống, route không được tạo.
        registry.add("BMY_LEASING_URL", () -> "");
        // Danh sách nhiều nguồn, có khoảng trắng sau dấu phẩy.
        registry.add("BMY_WEB_ORIGIN", () -> "http://localhost:5173, " + WEB_ORIGIN);
    }

    @Autowired WebTestClient client;

    @BeforeEach
    void resetBackend() {
        backend.resetRequests();
    }

    @AfterAll
    static void stopBackend() {
        backend.stop();
    }

    @Test void noTokenIs401AndBackendNotCalled() {
        client.get().uri("/api/property/v1/owners").exchange().expectStatus().isUnauthorized();
        backend.verify(0, anyRequestedFor(anyUrl()));
    }
    @Test void expiredTokenIs401() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(expiredToken()))
              .exchange().expectStatus().isUnauthorized();
    }
    @Test void tokenSignedByOtherKeyIs401() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(tokenFromOtherKey()))
              .exchange().expectStatus().isUnauthorized();
    }
    @Test void validTokenIsForwardedWithPrefixStripped() {
        client.get().uri("/api/property/v1/owners?active=true").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isOk();
        backend.verify(getRequestedFor(urlEqualTo("/v1/owners?active=true"))
               .withHeader("Authorization", equalTo("Bearer " + validToken())));
    }
    @Test void publicPathNeedsNoToken() {
        client.get().uri("/public/property/ping").exchange().expectStatus().isOk();
        backend.verify(getRequestedFor(urlEqualTo("/public/ping")));
    }
    @Test void unknownServiceIs404() {
        client.get().uri("/api/nope/v1/x").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isNotFound();
    }

    // Q-45 mục 8: chỉ /api/<dịch vụ>/v<số>/** được chuyển.

    @Test void actuatorBehindApiPrefixIsNotRouted() {
        client.get().uri("/api/property/actuator/health").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isNotFound()
              .expectBody().jsonPath("$.code").isEqualTo("ROUTE_NOT_FOUND");
        backend.verify(0, anyRequestedFor(anyUrl()));
    }
    @Test void pathWithoutVersionIsNotRouted() {
        client.get().uri("/api/property/owners").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isNotFound()
              .expectBody().jsonPath("$.code").isEqualTo("ROUTE_NOT_FOUND");
        backend.verify(0, anyRequestedFor(anyUrl()));
    }
    @Test void nonNumericVersionIsNotRouted() {
        client.get().uri("/api/property/vx/owners").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isNotFound()
              .expectBody().jsonPath("$.code").isEqualTo("ROUTE_NOT_FOUND");
        backend.verify(0, anyRequestedFor(anyUrl()));
    }
    @Test void otherVersionIsRouted() {
        client.get().uri("/api/property/v2/owners").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isOk();
        backend.verify(getRequestedFor(urlEqualTo("/v2/owners")));
    }
    @Test void apiPathWithoutTokenIs401EvenWhenNotRouted() {
        client.get().uri("/api/property/actuator/health").exchange().expectStatus().isUnauthorized();
        backend.verify(0, anyRequestedFor(anyUrl()));
    }

    /** Mẹo đường dẫn từ route có phiên bản sang actuator của dịch vụ: tường lửa chặn, dịch vụ không bị gọi. */
    @ParameterizedTest
    @ValueSource(strings = {
            "/api/property/v1/../actuator/env",
            "/api/property/v1/%2e%2e/actuator/env",
            "/api/property/v1%2f..%2factuator/env"})
    void pathTrickOnVersionedRouteIsRejectedAndBackendNotCalled(String rawPath) throws IOException {
        Assertions.assertThat(rawGet(rawPath).status()).as("trạng thái cho %s", rawPath).isEqualTo(400);
        backend.verify(0, anyRequestedFor(anyUrl()));
    }

    // Ngoài brief.

    @Test void otherIssuerIs401() {
        client.get().uri("/api/property/v1/owners")
              .headers(h -> h.setBearerAuth(TestTokens.tokenWithIssuer("http://khac.invalid/realms/bmy")))
              .exchange().expectStatus().isUnauthorized();
        backend.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test void unauthenticatedBodyIsProblemJson() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(expiredToken()))
              .exchange().expectStatus().isUnauthorized()
              .expectHeader().contentTypeCompatibleWith("application/problem+json")
              .expectHeader().valueMatches("WWW-Authenticate", "Bearer.*")
              .expectBody().jsonPath("$.code").isEqualTo("UNAUTHENTICATED")
                           .jsonPath("$.status").isEqualTo(401)
                           .jsonPath("$.instance").isEqualTo("/api/property/v1/owners")
                           .jsonPath("$.trace").doesNotExist();
    }

    @Test void unknownRouteBodyIsProblemJson() {
        client.get().uri("/api/nope/v1/x").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isNotFound()
              .expectHeader().contentTypeCompatibleWith("application/problem+json")
              .expectBody().jsonPath("$.code").isEqualTo("ROUTE_NOT_FOUND")
                           .jsonPath("$.status").isEqualTo(404)
                           .jsonPath("$.trace").doesNotExist();
    }

    @Test void serviceWithoutUrlHasNoRoute() {
        client.get().uri("/api/leasing/v1/contracts").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isNotFound()
              .expectBody().jsonPath("$.code").isEqualTo("ROUTE_NOT_FOUND");
        client.get().uri("/public/leasing/ping")
              .exchange().expectStatus().isNotFound()
              .expectBody().jsonPath("$.code").isEqualTo("ROUTE_NOT_FOUND");
        backend.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test void authorizationHeaderOnPublicPathIsPassedThroughUnchecked() {
        client.get().uri("/public/property/ping").header("Authorization", "Bearer khong-phai-jwt")
              .exchange().expectStatus().isOk();
        backend.verify(getRequestedFor(urlEqualTo("/public/ping"))
               .withHeader("Authorization", equalTo("Bearer khong-phai-jwt")));
    }

    @Test void vietnameseTextPassesThroughIntact() {
        client.post().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(validToken()))
              .contentType(MediaType.APPLICATION_JSON).bodyValue("{\"name\":\"Nhà Bình Mỹ, phường Đông Hưng Thuận\"}")
              .exchange().expectStatus().isOk()
              .expectBody().jsonPath("$.name").isEqualTo("Chị Lưu Thị Hằng");
        backend.verify(postRequestedFor(urlEqualTo("/v1/owners"))
               .withRequestBody(equalToJson("{\"name\":\"Nhà Bình Mỹ, phường Đông Hưng Thuận\"}")));
    }

    /** Chưa đặt trusted-proxies: tiêu đề chuyển tiếp của client bị gỡ, gateway không thêm; Host là máy đích. */
    @Test void forwardedHeadersFromClientAreDroppedAndHostIsBackend() {
        client.get().uri("/public/property/ping")
              .header("Forwarded", "for=203.0.113.9;host=evil.example;proto=https")
              .header("X-Forwarded-For", "203.0.113.9")
              .header("X-Forwarded-Host", "evil.example")
              .header("X-Forwarded-Proto", "https")
              .exchange().expectStatus().isOk();
        backend.verify(getRequestedFor(urlEqualTo("/public/ping"))
               .withHeader("Forwarded", absent())
               .withHeader("X-Forwarded-For", absent())
               .withHeader("X-Forwarded-Host", absent())
               .withHeader("X-Forwarded-Proto", absent())
               .withHeader("X-Forwarded-Port", absent())
               .withHeader("X-Forwarded-Prefix", absent())
               .withHeader("Host", equalTo("localhost:" + backend.port())));
    }

    @Test void healthIsOpenOtherActuatorEndpointsNeedToken() {
        client.get().uri("/actuator/health").exchange().expectStatus().isOk()
              .expectBody().jsonPath("$.status").isEqualTo("UP");
        client.get().uri("/actuator/info").exchange().expectStatus().isUnauthorized();
        client.get().uri("/actuator/gateway/routes").exchange().expectStatus().isUnauthorized();
    }

    @Test void preflightFromAllowedOriginNeedsNoToken() {
        client.options().uri("/api/property/v1/owners")
              .header("Origin", WEB_ORIGIN)
              .header("Access-Control-Request-Method", "PUT")
              .header("Access-Control-Request-Headers", "authorization, content-type")
              .exchange().expectStatus().isOk()
              .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN)
              .expectHeader().value("Access-Control-Allow-Methods", methods -> Assertions
                      .assertThat(methods).contains("PUT"));
        backend.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test void preflightFromOtherOriginIsRejected() {
        client.options().uri("/api/property/v1/owners")
              .header("Origin", OTHER_ORIGIN)
              .header("Access-Control-Request-Method", "PUT")
              .exchange().expectStatus().isForbidden()
              .expectHeader().doesNotExist("Access-Control-Allow-Origin");
        backend.verify(0, anyRequestedFor(anyUrl()));
    }

    @Test void crossOriginRequestFromAllowedOriginGetsCorsHeader() {
        client.get().uri("/api/property/v1/owners").header("Origin", WEB_ORIGIN)
              .headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isOk()
              .expectHeader().valueEquals("Access-Control-Allow-Origin", WEB_ORIGIN);
    }

    /**
     * Mẹo đường dẫn trên route công khai không được lọt tới route cần đăng nhập ({@code /v1/owners} của dịch vụ).
     * Gửi bằng socket thô, để từng byte của dòng yêu cầu đến gateway đúng như viết (không client nào chuẩn hóa
     * {@code ..}, gộp {@code //} hay mã hóa lại {@code %2e}, {@code %2f}).
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "/public/property/../v1/owners",
            "/public/property/%2e%2e/v1/owners",
            "/public/property%2f..%2fv1/owners",
            "/public//property/v1/owners"})
    void pathTrickOnPublicRouteIsRejectedAndBackendNotCalled(String rawPath) throws IOException {
        RawResponse response = rawGet(rawPath);
        // 400 là của tường lửa Spring Security (thấy đường dẫn chưa chuẩn hóa), thân rỗng. Nếu đường dẫn bị chuẩn hóa
        // trước khi tới gateway thì kết quả sẽ khác: 404 ROUTE_NOT_FOUND (/public/v1/owners) hoặc 200 kèm gọi backend.
        Assertions.assertThat(response.status()).as("trạng thái cho %s", rawPath).isEqualTo(400);
        Assertions.assertThat(response.body()).as("thân của 400 cho %s", rawPath).isEmpty();
        backend.verify(0, anyRequestedFor(anyUrl()));
    }

    /** Đối chứng cho cách gửi bằng socket thô: đường dẫn công khai bình thường vẫn tới backend. */
    @Test void rawSocketRequestToPublicPathReachesBackend() throws IOException {
        Assertions.assertThat(rawGet("/public/property/ping").status()).isEqualTo(200);
        backend.verify(getRequestedFor(urlEqualTo("/public/ping")));
    }

    @LocalServerPort int port;

    /** GET bằng socket thô, không kèm mã đăng nhập; trả mã trạng thái trong dòng trạng thái. */
    private RawResponse rawGet(String rawPath) throws IOException {
        try (Socket socket = new Socket("localhost", port)) {
            socket.setSoTimeout(10_000);
            OutputStream out = socket.getOutputStream();
            out.write(("GET " + rawPath + " HTTP/1.1\r\nHost: localhost:" + port + "\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.US_ASCII));
            out.flush();
            // Connection: close nên máy chủ đóng kết nối sau phản hồi; đọc hết.
            String response = new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            Assertions.assertThat(response).as("dòng trạng thái cho %s", rawPath).startsWith("HTTP/1.1 ");
            int headerEnd = response.indexOf("\r\n\r\n");
            return new RawResponse(Integer.parseInt(response.split(" ", 3)[1]),
                    headerEnd < 0 ? "" : response.substring(headerEnd + 4));
        }
    }

    private record RawResponse(int status, String body) {
    }

    private static String validToken() {
        return TestTokens.validToken();
    }

    private static String expiredToken() {
        return TestTokens.expiredToken();
    }

    private static String tokenFromOtherKey() {
        return TestTokens.tokenFromOtherKey();
    }

    private static WireMockServer startBackend() {
        WireMockServer server = new WireMockServer(options().dynamicPort());
        server.start();
        server.stubFor(any(anyUrl()).willReturn(okForContentType("application/json; charset=utf-8",
                "{\"name\":\"Chị Lưu Thị Hằng\"}")));
        return server;
    }
}
