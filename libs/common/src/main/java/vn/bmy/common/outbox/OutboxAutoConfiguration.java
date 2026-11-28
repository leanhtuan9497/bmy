package vn.bmy.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory.ConfirmType;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.SchedulingConfigurer;
import org.springframework.transaction.support.TransactionTemplate;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.binder.MeterBinder;
import vn.bmy.common.db.CommonMigrationAutoConfiguration;
import vn.bmy.events.RoutingKeys;

/**
 * Tự cấu hình bảng chờ gửi: {@link OutboxPublisher}, {@link OutboxRelay} chạy theo lịch, {@link OutboxCleanup},
 * exchange {@code bmy.events} và hai số đo {@code bmy.outbox.pending}, {@code bmy.outbox.oldest.pending.seconds}.
 */
@AutoConfiguration(after = {CommonMigrationAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
        RabbitAutoConfiguration.class, TransactionAutoConfiguration.class})
@ConditionalOnBean({JdbcTemplate.class, RabbitTemplate.class, TransactionTemplate.class})
@EnableConfigurationProperties(OutboxProperties.class)
@EnableScheduling
public class OutboxAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OutboxAutoConfiguration.class);

    /**
     * Tiến trình đẩy cần publisher confirm kiểu CORRELATED. Nếu dịch vụ chưa bật confirm (mặc định), bật nó
     * trên ConnectionFactory của Spring Boot, để dịch vụ không phải khai báo thêm.
     */
    @Bean
    static BeanPostProcessor bmyOutboxPublisherConfirms() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof CachingConnectionFactory factory
                        && !factory.isPublisherConfirms() && !factory.isSimplePublisherConfirms()) {
                    factory.setPublisherConfirmType(ConfirmType.CORRELATED);
                }
                return bean;
            }
        };
    }

    @Bean
    TopicExchange bmyEventsExchange() {
        return new TopicExchange(RoutingKeys.EXCHANGE, true, false);
    }

    @Bean
    OutboxPublisher outboxPublisher(JdbcTemplate jdbcTemplate) {
        return new OutboxPublisher(jdbcTemplate);
    }

    @Bean
    OutboxRelay outboxRelay(JdbcTemplate jdbcTemplate, RabbitTemplate rabbitTemplate, TransactionTemplate transactionTemplate) {
        return new OutboxRelay(jdbcTemplate, rabbitTemplate, transactionTemplate);
    }

    @Bean
    OutboxCleanup outboxCleanup(JdbcTemplate jdbcTemplate) {
        return new OutboxCleanup(jdbcTemplate);
    }

    /** Lịch đẩy: một lượt {@code relayOnce()} sau mỗi {@code bmy.outbox.relay-interval}; lỗi chỉ ghi log. */
    @Bean
    @ConditionalOnProperty(name = "bmy.outbox.relay-enabled", havingValue = "true", matchIfMissing = true)
    SchedulingConfigurer bmyOutboxRelaySchedule(OutboxRelay outboxRelay, OutboxProperties properties) {
        return registrar -> registrar.addFixedDelayTask(() -> {
            try {
                outboxRelay.relayOnce();
            } catch (RuntimeException e) {
                log.warn("Lượt đẩy sự kiện lỗi, sẽ thử lại ở lượt sau", e);
            }
        }, properties.relayInterval());
    }

    /**
     * Số đo để đặt cảnh báo: số dòng chưa gửi và tuổi (giây) của dòng chưa gửi lâu nhất (0 khi không có dòng nào).
     * Khi không đọc được database, số đo là NaN.
     */
    @Bean
    MeterBinder bmyOutboxMetrics(JdbcTemplate jdbcTemplate) {
        return registry -> {
            Gauge.builder("bmy.outbox.pending", jdbcTemplate,
                            jdbc -> query(jdbc, "select count(*) from outbox_event where sent_at is null"))
                    .description("Số sự kiện trong outbox_event chưa gửi lên RabbitMQ")
                    .strongReference(true)
                    .register(registry);
            Gauge.builder("bmy.outbox.oldest.pending.seconds", jdbcTemplate,
                            jdbc -> query(jdbc, """
                                    select coalesce(extract(epoch from now() - min(occurred_at)), 0)
                                    from outbox_event where sent_at is null"""))
                    .description("Tuổi (giây) của sự kiện chưa gửi lâu nhất trong outbox_event")
                    .baseUnit("seconds")
                    .strongReference(true)
                    .register(registry);
        };
    }

    private static double query(JdbcTemplate jdbcTemplate, String sql) {
        try {
            Number value = jdbcTemplate.queryForObject(sql, Number.class);
            return value == null ? Double.NaN : value.doubleValue();
        } catch (RuntimeException e) {
            log.warn("Không đọc được số đo của outbox_event: {}", e.getMessage());
            return Double.NaN;
        }
    }
}
