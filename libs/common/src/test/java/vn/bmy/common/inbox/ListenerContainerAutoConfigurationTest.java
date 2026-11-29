package vn.bmy.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Kiểm điều kiện bật của {@link ConsumerAutoConfiguration} và {@link ListenerContainerAutoConfiguration}, không cần
 * container: {@code CachingConnectionFactory} không nối tới RabbitMQ khi dựng.
 */
class ListenerContainerAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RabbitAutoConfiguration.class, ConsumerAutoConfiguration.class,
                    ListenerContainerAutoConfiguration.class))
            .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class))
            .withBean(TransactionTemplate.class, () -> mock(TransactionTemplate.class));

    private final ApplicationContextRunner plainRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ConsumerAutoConfiguration.class))
            .withBean(JdbcTemplate.class, () -> mock(JdbcTemplate.class))
            .withBean(TransactionTemplate.class, () -> mock(TransactionTemplate.class));

    @Test void directListenerTypeFailsStartupWithClearMessage() {
        runner.withPropertyValues("spring.rabbitmq.listener.type=direct").run(ctx -> {
            assertThat(ctx).hasFailed();
            assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("spring.rabbitmq.listener.type=simple");
        });
    }

    @Test void defaultTypeHasFactoryAndIdempotentConsumer() {
        runner.run(ctx -> {
            assertThat(ctx).hasBean("bmyListenerContainerFactory");
            assertThat(ctx).hasSingleBean(IdempotentConsumer.class);
        });
    }

    @Test void idempotentConsumerExistsWithoutRabbit() {
        // runner không nạp RabbitAutoConfiguration, ListenerContainerAutoConfiguration
        plainRunner.run(ctx -> {
            assertThat(ctx).hasSingleBean(IdempotentConsumer.class);
            assertThat(ctx).doesNotHaveBean("bmyListenerContainerFactory");
        });
    }
}
