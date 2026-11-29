package vn.bmy.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import vn.bmy.common.test.IntegrationTestBase;

/**
 * Không tới được nơi cấp khóa ký (Keycloak chết, mạng đứt): mã hợp lệ cũng không kiểm được, trả 503
 * {@code AUTH_UNAVAILABLE} dạng problem+json, không phải 500 hay 401. Lỗi xác thực của chính mã vẫn là 401.
 *
 * <p>{@code jwk-set-uri} trỏ tới một cổng trên máy vừa mở rồi đóng: kết nối bị từ chối ngay.
 */
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class AuthUnavailableIntegrationTest extends IntegrationTestBase {

    private static final int CLOSED_PORT = closedPort();

    @DynamicPropertySource
    static void securityProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> SignedTestTokens.ISSUER);
        registry.add("spring.security.oauth2.resourceserver.jwt.jwk-set-uri",
                () -> "http://127.0.0.1:" + CLOSED_PORT + "/certs");
    }

    @Autowired MockMvc mvc;

    @Test void unreachableKeycloakIs503ProblemJson() throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization", "Bearer " + SignedTestTokens.token(List.of("ADMIN"))))
           .andExpect(status().isServiceUnavailable())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"))
           .andExpect(jsonPath("$.instance").value("/v1/ping"));
    }

    @Test void missingTokenIsStill401() throws Exception {
        mvc.perform(get("/v1/ping"))
           .andExpect(status().isUnauthorized())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test void malformedTokenIsStill401() throws Exception {
        // Mã sai dạng bị từ chối trước khi cần khóa: vẫn 401, không bị coi là Keycloak chết.
        mvc.perform(get("/v1/ping").header("Authorization", "Bearer khong-phai-jwt"))
           .andExpect(status().isUnauthorized())
           .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }

    @Test void unreachableKeycloakLogsOneLineWithRootCauseClass(CapturedOutput output) throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization", "Bearer " + SignedTestTokens.token(List.of("ADMIN"))))
           .andExpect(status().isServiceUnavailable());
        List<String> lines = output.getAll().lines().toList();
        int index = -1;
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains("Không kiểm tra được mã đăng nhập cho GET /v1/ping")) {
                index = i;
            }
        }
        assertThat(index).as("dòng WARN của lần gọi này").isNotNegative();
        assertThat(lines.get(index)).matches(".*nguyên nhân gốc=java\\.net\\.\\w+Exception$");
        // Không có stack trace: dòng sau không phải tên ngoại lệ hay "at ...". Mỗi yêu cầu chỉ một dòng.
        if (index + 1 < lines.size()) {
            assertThat(lines.get(index + 1)).doesNotStartWith("org.springframework").doesNotStartWith("\tat ");
        }
    }

    /** Một cổng trên 127.0.0.1 vừa được cấp rồi đóng ngay: không ai nghe. */
    private static int closedPort() {
        try (ServerSocket socket = new ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))) {
            return socket.getLocalPort();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
