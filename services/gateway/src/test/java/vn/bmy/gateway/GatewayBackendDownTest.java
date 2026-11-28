package vn.bmy.gateway;

import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

/**
 * Dịch vụ phía sau không chạy: {@code BMY_PROPERTY_URL} trỏ tới một cổng không có ai nghe (không dừng WireMock dùng
 * chung của {@link GatewayRoutingTest}).
 */
@AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = RANDOM_PORT)
class GatewayBackendDownTest {

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestTokens.register(registry);
        registry.add("BMY_PROPERTY_URL", () -> "http://127.0.0.1:" + freePort());
    }

    @Autowired WebTestClient client;

    @Test void backendDownIs503NotStackTrace() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isEqualTo(503)
              .expectHeader().contentTypeCompatibleWith("application/problem+json")
              .expectBody().jsonPath("$.code").isEqualTo("UPSTREAM_UNAVAILABLE")
                           .jsonPath("$.trace").doesNotExist();
    }

    // Ngoài brief: thân lỗi không lộ địa chỉ nội bộ hay tên lớp.
    @Test void backendDownBodyHasNoInternalDetails() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isEqualTo(503)
              .expectBody(String.class).value(body -> Assertions.assertThat(body)
                      .doesNotContain("127.0.0.1").doesNotContain("Exception").doesNotContain("Connection refused"));
    }

    private static String validToken() {
        return TestTokens.validToken();
    }

    /** Cổng vừa được cấp rồi trả lại: không còn ai nghe. */
    private static int freePort() {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
