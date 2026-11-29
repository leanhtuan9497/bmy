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
import org.springframework.util.ErrorHandler;

import vn.bmy.common.logging.SafeExceptions;

/**
 * Tự cấu hình phần RabbitMQ của bên nhận: factory {@value ConsumerAutoConfiguration#LISTENER_CONTAINER_FACTORY} cho
 * mọi {@code @RabbitListener} và số đo {@link DeadLetterMetrics}.
 *
 * <p>Factory thử mỗi tin tối đa 3 lần ngay trên luồng nhận (chờ {@code bmy.consumer.retry-initial}, rồi gấp 5), sau
 * đó ghi một dòng log lỗi (không có thông điệp ngoại lệ, xem {@link SafeExceptions}) và từ chối tin không đưa lại
 * hàng đợi; RabbitMQ chuyển tin sang hàng đợi lỗi đã khai bằng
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
        // Error handler mặc định (ConditionalRejectingErrorHandler) ghi WARN kèm cả chuỗi ngoại lệ, có thể mang dữ liệu.
        factory.setErrorHandler(quietErrorHandler());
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
     * Hết lượt thử: ghi một dòng log lỗi (hàng đợi, mã tin, routing key, chuỗi tên lớp nguyên nhân theo
     * {@link SafeExceptions#describe}) rồi từ chối không đưa lại hàng đợi. Không ghi thông điệp hay stack trace của
     * nguyên nhân: chúng có thể chép dữ liệu của tin hoặc dòng database (tên, điện thoại). Lời từ chối không mang được
     * nguyên nhân sang hàng đợi lỗi, nên người vận hành tìm nguyên nhân trong log theo mã tin.
     */
    private static MessageRecoverer rejectAndLog() {
        return (Message message, Throwable cause) -> {
            log.error("Bỏ tin sang hàng đợi lỗi sau {} lần thử: {}, nguyên nhân={}", MAX_ATTEMPTS, describe(message),
                    SafeExceptions.describe(cause));
            throw new ListenerExecutionFailedException("Hết lượt thử lại", new RetriesExhaustedException(), message);
        };
    }

    /**
     * Thay error handler mặc định của container. Lỗi đã qua {@link #rejectAndLog()} (đã ghi log) thì im lặng; lỗi khác
     * (hiếm: xảy ra ngoài vòng thử lại) ghi một dòng {@code WARN} cùng dạng, không có thông điệp ngoại lệ. Không ném
     * lại: container vẫn ném tiếp lỗi gốc sau error handler, và tin bị từ chối không đưa lại hàng đợi vì
     * {@code defaultRequeueRejected=false}.
     */
    static ErrorHandler quietErrorHandler() {
        return error -> {
            if (hasCause(error, RetriesExhaustedException.class)) {
                return;
            }
            Message failed = error instanceof ListenerExecutionFailedException listenerError
                    ? listenerError.getFailedMessage() : null;
            log.warn("Bên nhận lỗi ngoài vòng thử lại, tin bị từ chối: {}, nguyên nhân={}",
                    failed == null ? "không rõ tin" : describe(failed), SafeExceptions.describe(error));
        };
    }

    private static String describe(Message message) {
        var props = message.getMessageProperties();
        return "hàng đợi=" + props.getConsumerQueue() + ", messageId=" + props.getMessageId() + ", routingKey="
                + props.getReceivedRoutingKey();
    }

    private static boolean hasCause(Throwable error, Class<? extends Throwable> type) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < 16; depth++) {
            if (type.isInstance(current)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * Dấu "đã hết lượt thử và đã ghi log". Là {@link AmqpRejectAndDontRequeueException} để tin bị từ chối không đưa lại
     * hàng đợi; không mang nguyên nhân để không nơi nào in lại thông điệp của nó.
     */
    static final class RetriesExhaustedException extends AmqpRejectAndDontRequeueException {

        private static final long serialVersionUID = 1L;

        RetriesExhaustedException() {
            super("Hết " + MAX_ATTEMPTS + " lần thử; nguyên nhân đã ghi log theo messageId");
        }
    }
}
