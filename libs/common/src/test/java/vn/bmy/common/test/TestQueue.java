package vn.bmy.common.test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import vn.bmy.events.RoutingKeys;

/**
 * Hàng đợi thử gắn vào exchange {@code bmy.events} với khóa {@code #}: nhận mọi sự kiện được đẩy đi.
 *
 * <p>Mỗi ngữ cảnh Spring có một hàng đợi riêng (tên ngẫu nhiên, không bền, độc quyền: RabbitMQ xóa khi kết nối đóng).
 * {@link IntegrationTestBase} nạp {@link Config} và làm rỗng hàng đợi trước mỗi test.
 */
public class TestQueue {

    /** Tin nhận được: {@code messageId} là mã sự kiện, {@code body} là JSON của phong bì (UTF-8). */
    public record ReceivedMessage(String messageId, String routingKey, String body) {
    }

    private final RabbitTemplate rabbitTemplate;
    private final AmqpAdmin amqpAdmin;
    private final String queueName;

    public TestQueue(RabbitTemplate rabbitTemplate, AmqpAdmin amqpAdmin, String queueName) {
        this.rabbitTemplate = rabbitTemplate;
        this.amqpAdmin = amqpAdmin;
        this.queueName = queueName;
    }

    /** Chờ tối đa {@code timeout} lấy một tin; trả {@code null} khi hết giờ. */
    public ReceivedMessage receive(Duration timeout) {
        Message message = rabbitTemplate.receive(queueName, timeout.toMillis());
        if (message == null) {
            return null;
        }
        var properties = message.getMessageProperties();
        return new ReceivedMessage(properties.getMessageId(), properties.getReceivedRoutingKey(),
                new String(message.getBody(), StandardCharsets.UTF_8));
    }

    /** Bỏ mọi tin đang nằm trong hàng đợi. */
    public void purge() {
        amqpAdmin.purgeQueue(queueName, false);
    }

    public String queueName() {
        return queueName;
    }

    /** Khai báo hàng đợi, liên kết và bean {@link TestQueue}. */
    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {

        private final String queueName = "bmy.test-queue." + UUID.randomUUID();

        @Bean
        Declarables bmyTestQueueDeclarables() {
            var exchange = new TopicExchange(RoutingKeys.EXCHANGE, true, false);
            // Không bền, độc quyền (mất khi kết nối đóng). Không đặt auto-delete: receive() tạo rồi hủy consumer,
            // auto-delete sẽ xóa hàng đợi ngay sau lần nhận đầu tiên.
            var queue = new Queue(queueName, false, true, false);
            return new Declarables(exchange, queue, BindingBuilder.bind(queue).to(exchange).with("#"));
        }

        @Bean
        TestQueue testQueue(RabbitTemplate rabbitTemplate, AmqpAdmin amqpAdmin) {
            return new TestQueue(rabbitTemplate, amqpAdmin, queueName);
        }
    }
}
