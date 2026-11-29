package vn.bmy.common.outbox;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory.ConfirmType;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.transaction.support.TransactionTemplate;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.binder.MeterBinder;
import vn.bmy.common.db.CommonMigrationAutoConfiguration;
import vn.bmy.events.RoutingKeys;

/**
 * Tự cấu hình bảng chờ gửi: {@link OutboxPublisher}, {@link OutboxRelay} chạy theo lịch trên bộ lập lịch riêng,
 * {@link OutboxCleanup}, exchange {@code bmy.events} và ba số đo {@code bmy.outbox.pending},
 * {@code bmy.outbox.oldest.pending.seconds}, {@code bmy.outbox.max.attempts} (số đo {@code bmy.outbox.returned}
 * do {@link OutboxRelay} ghi).
 */
@AutoConfiguration(after = {CommonMigrationAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
        RabbitAutoConfiguration.class, TransactionAutoConfiguration.class})
@ConditionalOnBean({JdbcTemplate.class, RabbitTemplate.class, TransactionTemplate.class})
@EnableConfigurationProperties(OutboxProperties.class)
@EnableScheduling
public class OutboxAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(OutboxAutoConfiguration.class);

    /**
     * Tiến trình đẩy cần publisher confirm kiểu CORRELATED và publisher returns. Nếu dịch vụ chưa bật (mặc định),
     * bật chúng trên ConnectionFactory của Spring Boot, để dịch vụ không phải khai báo thêm. {@code RabbitTemplate}
     * dùng chung của Boot không đổi: cờ {@code mandatory} chỉ bật trên template riêng của tiến trình đẩy.
     */
    @Bean
    static BeanPostProcessor bmyOutboxPublisherConfirmsAndReturns() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessBeforeInitialization(Object bean, String beanName) {
                if (bean instanceof CachingConnectionFactory factory
                        && !factory.isPublisherConfirms() && !factory.isSimplePublisherConfirms()) {
                    factory.setPublisherConfirmType(ConfirmType.CORRELATED);
                }
                if (bean instanceof CachingConnectionFactory factory && !factory.isPublisherReturns()) {
                    factory.setPublisherReturns(true);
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

    /** Tiến trình đẩy dùng {@code RabbitTemplate} riêng dựng từ ConnectionFactory (nó bật {@code mandatory} trên đó). */
    @Bean
    OutboxRelay outboxRelay(JdbcTemplate jdbcTemplate, ConnectionFactory connectionFactory,
            TransactionTemplate transactionTemplate, MeterRegistry meterRegistry) {
        return new OutboxRelay(jdbcTemplate, new RabbitTemplate(connectionFactory), transactionTemplate, meterRegistry);
    }

    @Bean
    OutboxCleanup outboxCleanup(JdbcTemplate jdbcTemplate) {
        return new OutboxCleanup(jdbcTemplate);
    }

    /** Lịch đẩy: một lượt {@code relayOnce()} sau mỗi {@code bmy.outbox.relay-interval}, trên luồng riêng. */
    @Bean
    @ConditionalOnProperty(name = "bmy.outbox.relay-enabled", havingValue = "true", matchIfMissing = true)
    OutboxRelaySchedule bmyOutboxRelaySchedule(OutboxRelay outboxRelay, OutboxProperties properties) {
        return new OutboxRelaySchedule(outboxRelay, properties.relayInterval());
    }

    /**
     * Chạy {@link OutboxRelay#relayOnce()} trên một {@link ThreadPoolTaskScheduler} riêng một luồng (tiền tố tên
     * luồng {@code bmy-outbox-relay-}), để việc định kỳ khác chiếm bộ lập lịch mặc định của Spring Boot không chặn
     * việc đẩy sự kiện. Bộ lập lịch này không phải bean {@code TaskScheduler}, nên không thay bộ lập lịch mặc định của
     * ứng dụng. Bắt đầu khi ngữ cảnh đã dựng xong; dừng khi ngữ cảnh đóng (pha cuối, nên trước khi kết nối RabbitMQ
     * và database đóng), chờ lượt đang chạy xong tối đa 15 giây (lâu hơn 10 giây chờ xác nhận). Lỗi bất ngờ của
     * một lượt chỉ ghi log; lượt sau vẫn chạy.
     */
    static class OutboxRelaySchedule implements SmartLifecycle {

        static final String THREAD_NAME_PREFIX = "bmy-outbox-relay-";

        private final OutboxRelay relay;
        private final Duration interval;
        private ThreadPoolTaskScheduler scheduler;

        OutboxRelaySchedule(OutboxRelay relay, Duration interval) {
            this.relay = relay;
            this.interval = interval;
        }

        @Override
        public synchronized void start() {
            if (scheduler != null) {
                return;
            }
            var taskScheduler = new ThreadPoolTaskScheduler();
            taskScheduler.setPoolSize(1);
            taskScheduler.setThreadNamePrefix(THREAD_NAME_PREFIX);
            taskScheduler.setWaitForTasksToCompleteOnShutdown(true);
            taskScheduler.setAwaitTerminationSeconds(15);
            taskScheduler.initialize();
            taskScheduler.scheduleWithFixedDelay(this::relayOnce, interval);
            scheduler = taskScheduler;
        }

        private void relayOnce() {
            try {
                relay.relayOnce();
            } catch (RuntimeException e) {
                log.warn("Lượt đẩy sự kiện lỗi, sẽ thử lại ở lượt sau", e);
            }
        }

        @Override
        public synchronized void stop() {
            if (scheduler != null) {
                scheduler.shutdown();
                scheduler = null;
            }
        }

        @Override
        public synchronized boolean isRunning() {
            return scheduler != null;
        }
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
            Gauge.builder("bmy.outbox.max.attempts", jdbcTemplate,
                            jdbc -> query(jdbc, "select coalesce(max(attempts), 0) from outbox_event where sent_at is null"))
                    .description("Số lần gửi thất bại lớn nhất của một sự kiện chưa gửi trong outbox_event")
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
