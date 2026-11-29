package vn.bmy.common.logging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class QuietSqlLoggingPostProcessorTest {

    private static final String PROPERTY = QuietSqlLoggingPostProcessor.PROPERTY;

    @Test
    void defaultIsOff() {
        var environment = new StandardEnvironment();
        new QuietSqlLoggingPostProcessor().postProcessEnvironment(environment, null);
        assertThat(environment.getProperty(PROPERTY)).isEqualTo("OFF");
    }

    @Test
    void serviceValueWins() {
        var environment = new StandardEnvironment();
        environment.getPropertySources().addFirst(new MapPropertySource("service", Map.of(PROPERTY, "WARN")));
        new QuietSqlLoggingPostProcessor().postProcessEnvironment(environment, null);
        assertThat(environment.getProperty(PROPERTY)).isEqualTo("WARN");
    }
}
