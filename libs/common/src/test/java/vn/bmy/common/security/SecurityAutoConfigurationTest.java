package vn.bmy.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.OAuth2ResourceServerAutoConfiguration;
import org.springframework.boot.security.oauth2.server.resource.autoconfigure.web.OAuth2ResourceServerWebSecurityAutoConfiguration;
import org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration;
import org.springframework.boot.test.context.runner.ReactiveWebApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.security.web.SecurityFilterChain;

/** Kiểm điều kiện bật của {@link SecurityAutoConfiguration}, không cần container. */
class SecurityAutoConfigurationTest {

    private static final AutoConfigurations SECURITY = AutoConfigurations.of(
            SecurityAutoConfiguration.class,
            org.springframework.boot.security.autoconfigure.SecurityAutoConfiguration.class,
            ServletWebSecurityAutoConfiguration.class,
            OAuth2ResourceServerAutoConfiguration.class,
            OAuth2ResourceServerWebSecurityAutoConfiguration.class);

    @Test
    void startsWithBothAddressesWithoutCallingThem() {
        new WebApplicationContextRunner()
                .withConfiguration(SECURITY)
                .withPropertyValues(
                        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.invalid/realms/bmy",
                        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://issuer.invalid/certs")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(SecurityFilterChain.class);
                    assertThat(context).hasBean("bmySecurityFilterChain");
                });
    }

    @Test
    void missingIssuerUriFailsFast() {
        new WebApplicationContextRunner()
                .withConfiguration(SECURITY)
                .withPropertyValues("spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://issuer.invalid/certs")
                .run(context -> assertThat(context).getFailure()
                        .rootCause().hasMessageContaining("BMY_ISSUER_URI"));
    }

    @Test
    void missingJwkSetUriFailsFast() {
        new WebApplicationContextRunner()
                .withConfiguration(SECURITY)
                .withPropertyValues("spring.security.oauth2.resourceserver.jwt.issuer-uri=http://issuer.invalid/realms/bmy")
                .run(context -> assertThat(context).getFailure()
                        .rootCause().hasMessageContaining("BMY_JWK_SET_URI"));
    }

    @Test
    void doesNotActivateInReactiveApplication() {
        new ReactiveWebApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(SecurityAutoConfiguration.class))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(SecurityFilterChain.class);
                });
    }
}
