package vn.bmy.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;

import io.micrometer.core.instrument.MeterRegistry;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.RoutingKeys;

class DeadLetterMetricsIntegrationTest extends IntegrationTestBase {
    // TestApplication đã khai test.copy (+ test.copy.dlq); TestCopyListener ném lỗi khi thân là "boom".

    @Autowired MeterRegistry registry;
    @Autowired TestCopyListener listener;
    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired AmqpAdmin amqpAdmin;

    @BeforeEach
    void resetListenerAndQueues() {
        // làm rỗng test.copy và test.copy.dlq như DeadLetterIntegrationTest
        amqpAdmin.purgeQueue("test.copy", false);
        amqpAdmin.purgeQueue("test.copy.dlq", false);
        listener.reset();
    }

    @Test void dlqDepthGaugeFollowsQueue() {
        assertThat(registry.get("bmy.consumer.dlq.depth").tag("queue", "test.copy.dlq").gauge().value()).isZero();
        send("test.a", "boom");
        await().atMost(Duration.ofSeconds(10)).until(() ->
            registry.get("bmy.consumer.dlq.depth").tag("queue", "test.copy.dlq").gauge().value() == 1.0);
    }

    private void send(String routingKey, String body) {
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_TEXT_PLAIN);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        rabbitTemplate.send(RoutingKeys.EXCHANGE, routingKey, new Message(body.getBytes(StandardCharsets.UTF_8), properties));
    }
}
