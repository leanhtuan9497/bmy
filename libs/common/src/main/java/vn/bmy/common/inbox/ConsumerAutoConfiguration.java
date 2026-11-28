package vn.bmy.common.inbox;

import org.aopalliance.intercept.MethodInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.listener.ListenerExecutionFailedException;
import org.springframework.amqp.rabbit.annotation.RabbitListenerConfigurer;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.rabbitmq.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.db.CommonMigrationAutoConfiguration;

/**
 * Tự cấu hình bên nhận: {@link IdempotentConsumer}, {@link InboxCleanup} và factory
 * {@value #LISTENER_CONTAINER_FACTORY} cho mọi {@code @RabbitListener}.
 *
 * <p>Factory thử mỗi tin tối đa 3 lần ngay trên luồng nhận (chờ {@code bmy.consumer.retry-initial}, rồi gấp 5), sau
 * đó ghi log lỗi và từ chối tin không đưa lại hàng đợi; RabbitMQ chuyển tin sang hàng đợi lỗi đã khai bằng
 * {@link ConsumerQueues}. Factory này cũng là factory mặc định: {@code @RabbitListener} không ghi
 * {@code containerFactory} vẫn dùng nó.
 */
@AutoConfiguration(after = {CommonMigrationAutoConfiguration.class, JdbcTemplateAutoConfiguration.class,
        RabbitAutoConfiguration.class, TransactionAutoConfiguration.class})
@ConditionalOnBean({JdbcTemplate.class, TransactionTemplate.class, SimpleRabbitListenerContainerFactoryConfigurer.class})
@EnableConfigurationProperties(ConsumerProperties.class)
@EnableScheduling
public class ConsumerAutoConfiguration {

    /** Tên bean của factory dùng cho mọi {@code @RabbitListener}. */
    public static final String LISTENER_CONTAINER_FACTORY = "bmyListenerContainerFactory";

    /** Tổng số lần gọi bên nhận cho một tin, kể cả lần đầu. */
    static final int MAX_ATTEMPTS = 3;

    /** Hệ số nhân khoảng chờ giữa hai lần thử. */
    static final double BACKOFF_MULTIPLIER = 5.0;

    private static final Logger log = LoggerFactory.getLogger(ConsumerAutoConfiguration.class);

    @Bean
    IdempotentConsumer idempotentConsumer(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate) {
        return new IdempotentConsumer(jdbcTemplate, transactionTemplate);
    }

    @Bean
    InboxCleanup inboxCleanup(JdbcTemplate jdbcTemplate) {
        return new InboxCleanup(jdbcTemplate);
    }

    @Bean(LISTENER_CONTAINER_FACTORY)
    SimpleRabbitListenerContainerFactory bmyListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer, ConnectionFactory connectionFactory,
            ConsumerProperties properties) {
        var factory = new SimpleRabbitListenerContainerFactory();
        // Nhận các cài đặt spring.rabbitmq.listener.simple.* của Spring Boot, rồi đè phần thử lại và từ chối.
        configurer.configure(factory, connectionFactory);
        factory.setAdviceChain(retryInterceptor(properties));
        // Lỗi nằm ngoài vòng thử lại (ví dụ tin không đọc được) cũng không được đưa lại hàng đợi mãi.
        factory.setDefaultRequeueRejected(false);
        return factory;
    }

    /** Làm {@value #LISTENER_CONTAINER_FACTORY} thành factory mặc định của {@code @RabbitListener}. */
    @Bean
    RabbitListenerConfigurer bmyDefaultListenerContainerFactory() {
        return registrar -> registrar.setContainerFactoryBeanName(LISTENER_CONTAINER_FACTORY);
    }

    static MethodInterceptor retryInterceptor(ConsumerProperties properties) {
        long initial = properties.retryInitial().toMillis();
        long max = (long) (initial * BACKOFF_MULTIPLIER * BACKOFF_MULTIPLIER);
        return RetryInterceptorBuilder.stateless()
                .maxRetries(MAX_ATTEMPTS - 1)
                .backOffOptions(initial, BACKOFF_MULTIPLIER, max)
                .recoverer(rejectAndLog())
                .build();
    }

    /**
     * Hết lượt thử: ghi log lỗi (hàng đợi, mã tin, routing key, nguyên nhân) rồi từ chối không đưa lại hàng đợi.
     * Lời từ chối không mang được nguyên nhân sang hàng đợi lỗi, nên người vận hành tìm nguyên nhân trong log theo
     * mã tin.
     */
    private static MessageRecoverer rejectAndLog() {
        return (Message message, Throwable cause) -> {
            var props = message.getMessageProperties();
            log.error("Bỏ tin sang hàng đợi lỗi sau {} lần thử: hàng đợi={}, messageId={}, routingKey={}",
                    MAX_ATTEMPTS, props.getConsumerQueue(), props.getMessageId(), props.getReceivedRoutingKey(), cause);
            throw new ListenerExecutionFailedException("Hết lượt thử lại", new AmqpRejectAndDontRequeueException(cause),
                    message);
        };
    }
}
