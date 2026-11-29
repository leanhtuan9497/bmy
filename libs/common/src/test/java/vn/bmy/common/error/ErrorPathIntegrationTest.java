package vn.bmy.common.error;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.EventJson;

/**
 * Lỗi đi qua lượt chuyển {@code /error} của bộ chứa servlet ({@code response.sendError}) cũng ra problem+json.
 * Cần máy chủ thật: MockMvc không chuyển sang {@code /error}. Lớp con khai lại {@code @SpringBootTest} nên chép
 * hai thuộc tính bảo mật của {@link IntegrationTestBase}.
 */
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = {
        "bmy.outbox.relay-enabled=false",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://keycloak.invalid/realms/bmy",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://keycloak.invalid/realms/bmy/protocol/openid-connect/certs"})
class ErrorPathIntegrationTest extends IntegrationTestBase {
    @LocalServerPort int port;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> get(String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    @Test
    void sendErrorBecomesProblemJson() throws Exception {
        var r = get("/public/send-error?status=418");
        assertThat(r.statusCode()).isEqualTo(418);
        assertThat(r.headers().firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("application/problem+json"));
        JsonNode body = EventJson.mapper().readTree(r.body());
        assertThat(body.get("code").asText()).isEqualTo("HTTP_418");
        assertThat(body.get("instance").asText()).isEqualTo("/public/send-error");
    }

    /** {@code /error} chỉ mở cho lượt chuyển nội bộ của bộ chứa servlet; gọi thẳng mà không đăng nhập thì 401. */
    @Test
    void directAnonymousErrorPathIs401() throws Exception {
        var r = get("/error");
        assertThat(r.statusCode()).isEqualTo(401);
        assertThat(r.headers().firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("application/problem+json"));
        assertThat(EventJson.mapper().readTree(r.body()).get("code").asText()).isEqualTo("UNAUTHENTICATED");
    }

    @Test
    void serviceUnavailableViaErrorPathHasCode() throws Exception {
        var r = get("/public/send-error?status=503");
        assertThat(r.statusCode()).isEqualTo(503);
        assertThat(r.headers().firstValue("Content-Type"))
                .hasValueSatisfying(v -> assertThat(v).startsWith("application/problem+json"));
        JsonNode body = EventJson.mapper().readTree(r.body());
        assertThat(body.get("code").asText()).isEqualTo("SERVICE_UNAVAILABLE");
        assertThat(body.get("detail").asText()).isNotBlank().contains("không");
        assertThat(body.get("instance").asText()).isEqualTo("/public/send-error");
    }
}
