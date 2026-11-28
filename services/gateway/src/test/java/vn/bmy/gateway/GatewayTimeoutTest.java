package vn.bmy.gateway;

import static com.github.tomakehurst.wiremock.client.WireMock.any;
import static com.github.tomakehurst.wiremock.client.WireMock.anyUrl;
import static com.github.tomakehurst.wiremock.client.WireMock.ok;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.options;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.RANDOM_PORT;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webtestclient.autoconfigure.AutoConfigureWebTestClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import com.github.tomakehurst.wiremock.WireMockServer;

/** Dịch vụ phía sau trả lời quá chậm: hết giờ chờ phản hồi cũng là 503 {@code UPSTREAM_UNAVAILABLE}. */
@AutoConfigureWebTestClient
@SpringBootTest(webEnvironment = RANDOM_PORT,
        properties = "spring.cloud.gateway.server.webflux.httpclient.response-timeout=300ms")
class GatewayTimeoutTest {

    static final WireMockServer slowBackend = startSlowBackend();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        TestTokens.register(registry);
        registry.add("BMY_PROPERTY_URL", slowBackend::baseUrl);
    }

    @Autowired WebTestClient client;

    @AfterAll
    static void stopBackend() {
        slowBackend.stop();
    }

    @Test void slowBackendIs503() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(TestTokens.validToken()))
              .exchange().expectStatus().isEqualTo(503)
              .expectHeader().contentTypeCompatibleWith("application/problem+json")
              .expectBody().jsonPath("$.code").isEqualTo("UPSTREAM_UNAVAILABLE")
                           .jsonPath("$.trace").doesNotExist();
    }

    private static WireMockServer startSlowBackend() {
        WireMockServer server = new WireMockServer(options().dynamicPort());
        server.start();
        server.stubFor(any(anyUrl()).willReturn(ok().withFixedDelay(2_000)));
        return server;
    }
}
