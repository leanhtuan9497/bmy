package vn.bmy.leasing;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;

/** Bean test: gửi sự kiện thật lên exchange {@code bmy.events}, như property-service sau khi đẩy outbox. */
@Component
public class EventSender {

    private final RabbitTemplate rabbit;

    public EventSender(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    /** Phong bì mới: eventId mới, {@code occurredAt} là bây giờ, phiên bản định dạng 1. */
    public <T> EventEnvelope<T> envelope(String type, UUID aggregateId, long version, T payload) {
        return new EventEnvelope<>(UUID.randomUUID(), type, 1, Instant.now(), aggregateId, version, payload);
    }

    /** Gửi với routing key = {@code type}, {@code messageId} = {@code eventId}. */
    public void send(EventEnvelope<?> envelope) {
        sendMessage(envelope.type(), envelope.eventId().toString(), EventJson.mapper().writeValueAsString(envelope));
    }

    /** Gửi thân tùy ý (tin hỏng, loại lạ). @return {@code messageId} đã đặt cho tin */
    public String sendRaw(String routingKey, String body) {
        String messageId = UUID.randomUUID().toString();
        sendMessage(routingKey, messageId, body);
        return messageId;
    }

    private void sendMessage(String routingKey, String messageId, String body) {
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setMessageId(messageId);
        rabbit.send(RoutingKeys.EXCHANGE, routingKey, new Message(body.getBytes(StandardCharsets.UTF_8), properties));
    }
}
