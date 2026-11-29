package vn.bmy.common.inbox;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.db.CommonMigrationAutoConfiguration;

/**
 * Tự cấu hình phần database của bên nhận: {@link IdempotentConsumer} và {@link InboxCleanup}.
 *
 * <p>Chỉ cần {@code JdbcTemplate} và {@code TransactionTemplate}, không phụ thuộc gì của RabbitMQ. Factory nhận tin
 * và số đo hàng đợi lỗi nằm ở {@link ListenerContainerAutoConfiguration}.
 */
@AutoConfiguration(after = {CommonMigrationAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
        TransactionAutoConfiguration.class})
@ConditionalOnBean({JdbcTemplate.class, TransactionTemplate.class})
@EnableConfigurationProperties(ConsumerProperties.class)
@EnableScheduling
public class ConsumerAutoConfiguration {

    /** Tên bean của factory dùng cho mọi {@code @RabbitListener}. */
    public static final String LISTENER_CONTAINER_FACTORY = "bmyListenerContainerFactory";

    @Bean
    IdempotentConsumer idempotentConsumer(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate) {
        return new IdempotentConsumer(jdbcTemplate, transactionTemplate);
    }

    @Bean
    InboxCleanup inboxCleanup(JdbcTemplate jdbcTemplate) {
        return new InboxCleanup(jdbcTemplate);
    }
}
