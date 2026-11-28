package vn.bmy.gateway;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/**
 * Thiếu cấu hình bắt buộc thì gateway không khởi động, lỗi nêu tên biến môi trường. Các địa chỉ đều giả và không bao giờ
 * được gọi. Đối số dòng lệnh đè cả biến môi trường thật của máy chạy test.
 */
class GatewayStartupTest {

    private static final String ISSUER = "--BMY_ISSUER_URI=http://issuer.invalid/realms/bmy";
    private static final String JWK = "--BMY_JWK_SET_URI=http://keycloak.invalid/certs";
    private static final String PROPERTY = "--BMY_PROPERTY_URL=http://property.invalid";

    @Test void missingIssuerFailsFast() {
        assertStartupFails("BMY_ISSUER_URI", "--BMY_ISSUER_URI=", JWK, PROPERTY);
    }

    @Test void missingJwkSetUriFailsFast() {
        assertStartupFails("BMY_JWK_SET_URI", ISSUER, "--BMY_JWK_SET_URI=", PROPERTY);
    }

    @Test void missingPropertyUrlFailsFast() {
        assertStartupFails("BMY_PROPERTY_URL", ISSUER, JWK, "--BMY_PROPERTY_URL=");
    }

    @Test void startsWithRequiredSettingsOnly() {
        try (var context = builder().run(ISSUER, JWK, PROPERTY, "--server.port=0")) {
            assertThat(context.isRunning()).isTrue();
        }
    }

    private static void assertStartupFails(String variable, String... args) {
        String[] all = Stream.concat(Arrays.stream(args), Stream.of("--server.port=0"))
                .toArray(String[]::new);
        assertThatThrownBy(() -> builder().run(all).close())
                .rootCause().hasMessageContaining(variable);
    }

    private static SpringApplicationBuilder builder() {
        return new SpringApplicationBuilder(GatewayApplication.class).web(WebApplicationType.REACTIVE).logStartupInfo(false);
    }
}
