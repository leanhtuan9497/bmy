package vn.bmy.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.RoutingKeys;

class DeadLetterIntegrationTest extends IntegrationTestBase {
    // TestApplication khai báo ConsumerQueues.declare("test.copy", "test.#") và một @RabbitListener trên "test.copy":
    // thân "boom" thì ném lỗi, thân khác thì ghi vào danh sách `seen`. bmy.consumer.retry-initial = 10ms.

    @Autowired TestCopyListener listener;
    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired AmqpAdmin amqpAdmin;

    List<String> seen;

    @BeforeEach
    void resetListenerAndQueues() {
        amqpAdmin.purgeQueue("test.copy", false);
        amqpAdmin.purgeQueue("test.copy.dlq", false);
        listener.reset();
        seen = listener.seen();
    }

    @Test void poisonMessageGoesToDlqAndNextMessageIsProcessed() {
        send("test.a", "boom");
        send("test.a", "ok");
        await().atMost(Duration.ofSeconds(10)).until(() -> seen.contains("ok"));
        await().atMost(Duration.ofSeconds(10)).until(() -> messageCount("test.copy.dlq") == 1);
        assertThat(messageCount("test.copy")).isZero();
        assertThat(attemptsFor("boom")).isEqualTo(3);
    }

    private void send(String routingKey, String body) {
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_TEXT_PLAIN);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        rabbitTemplate.send(RoutingKeys.EXCHANGE, routingKey, new Message(body.getBytes(StandardCharsets.UTF_8), properties));
    }

    private long messageCount(String queueName) {
        QueueInformation info = amqpAdmin.getQueueInfo(queueName);
        return info == null ? -1 : info.getMessageCount();
    }

    private int attemptsFor(String body) {
        return listener.attemptsFor(body);
    }
}
