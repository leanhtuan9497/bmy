package vn.bmy.common.inbox;

import static vn.bmy.common.inbox.ConsumerAutoConfiguration.LISTENER_CONTAINER_FACTORY;

import java.util.Locale;

import org.aopalliance.intercept.MethodInterceptor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.listener.ListenerExecutionFailedException;
import org.springframework.amqp.rabbit.annotation.RabbitListenerConfigurer;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration;
import org.springframework.boot.rabbitmq.autoconfigure.RabbitProperties;
import org.springframework.boot.rabbitmq.autoconfigure.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;

/**
 * Tự cấu hình phần RabbitMQ của bên nhận: factory {@value ConsumerAutoConfiguration#LISTENER_CONTAINER_FACTORY} cho
 * mọi {@code @RabbitListener} và số đo {@link DeadLetterMetrics}.
 *
 * <p>Factory thử mỗi tin tối đa 3 lần ngay trên luồng nhận (chờ {@code bmy.consumer.retry-initial}, rồi gấp 5), sau
 * đó ghi log lỗi và từ chối tin không đưa lại hàng đợi; RabbitMQ chuyển tin sang hàng đợi lỗi đã khai bằng
 * {@link ConsumerQueues}. Factory này cũng là factory mặc định: {@code @RabbitListener} không ghi
 * {@code containerFactory} vẫn dùng nó.
 *
 * <p>Chỉ hỗ trợ {@code spring.rabbitmq.listener.type=simple} (mặc định). Đặt kiểu khác thì ứng dụng không khởi động,
 * thay vì lặng lẽ mất thử lại và hàng đợi lỗi.
 */
@AutoConfiguration(after = RabbitAutoConfiguration.class)
@ConditionalOnBean(ConnectionFactory.class)
@EnableConfigurationProperties(ConsumerProperties.class)
public class ListenerContainerAutoConfiguration {

    /** Tổng số lần gọi bên nhận cho một tin, kể cả lần đầu. */
    static final int MAX_ATTEMPTS = 3;

    /** Hệ số nhân khoảng chờ giữa hai lần thử. */
    static final double BACKOFF_MULTIPLIER = 5.0;

    private static final Logger log = LoggerFactory.getLogger(ListenerContainerAutoConfiguration.class);

    @Bean(LISTENER_CONTAINER_FACTORY)
    SimpleRabbitListenerContainerFactory bmyListenerContainerFactory(
            ObjectProvider<SimpleRabbitListenerContainerFactoryConfigurer> configurerProvider,
            ConnectionFactory connectionFactory, ConsumerProperties properties, RabbitProperties rabbitProperties) {
        // Spring Boot 4.2 dựng SimpleRabbitListenerContainerFactoryConfigurer với mọi kiểu listener (chỉ factory của
        // Boot phụ thuộc kiểu), nên phải đọc chính thuộc tính kiểu; thiếu configurer cũng coi là lỗi cấu hình.
        RabbitProperties.ContainerType listenerType = rabbitProperties.getListener().getType();
        SimpleRabbitListenerContainerFactoryConfigurer configurer = configurerProvider.getIfAvailable();
        if (listenerType != RabbitProperties.ContainerType.SIMPLE || configurer == null) {
            String type = String.valueOf(listenerType).toLowerCase(Locale.ROOT);
            throw new IllegalStateException("bmy-common chỉ hỗ trợ spring.rabbitmq.listener.type=simple (đang đặt "
                    + type + "): factory thử lại và hàng đợi lỗi dựng trên SimpleRabbitListenerContainerFactory.");
        }
        var factory = new SimpleRabbitListenerContainerFactory();
        // Nhận các cài đặt spring.rabbitmq.listener.simple.* của Spring Boot, rồi đè phần thử lại và từ chối.
        configurer.configure(factory, connectionFactory);
        factory.setAdviceChain(retryInterceptor(properties));
        // Lỗi nằm ngoài vòng thử lại (ví dụ tin không đọc được) cũng không được đưa lại hàng đợi mãi.
        factory.setDefaultRequeueRejected(false);
        return factory;
    }

    /** Làm {@value ConsumerAutoConfiguration#LISTENER_CONTAINER_FACTORY} thành factory mặc định của {@code @RabbitListener}. */
    @Bean
    RabbitListenerConfigurer bmyDefaultListenerContainerFactory() {
        return registrar -> registrar.setContainerFactoryBeanName(LISTENER_CONTAINER_FACTORY);
    }

    @Bean
    DeadLetterMetrics bmyDeadLetterMetrics(ObjectProvider<Declarables> declarables, AmqpAdmin amqpAdmin) {
        return new DeadLetterMetrics(declarables, amqpAdmin);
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
