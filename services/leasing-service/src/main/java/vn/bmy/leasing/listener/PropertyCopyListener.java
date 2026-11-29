package vn.bmy.leasing.listener;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import vn.bmy.common.inbox.IdempotentConsumer;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.events.property.PropertyUpserted;
import vn.bmy.leasing.config.MessagingConfig;
import vn.bmy.leasing.service.PropertyCopyService;

/**
 * Nhận sự kiện của Tài sản và giữ bản sao. Rẽ theo {@code type} trong phong bì, không theo routing key của tin
 * (tin chuyển từ hàng đợi lỗi mang routing key khác). Tin không đọc được thì ném lỗi: factory thử 3 lần rồi đưa
 * sang {@code leasing.property-copy.dlq}. Tin có {@code type} lạ thì ghi log và bỏ qua.
 */
@Component
public class PropertyCopyListener {

    private static final Logger log = LoggerFactory.getLogger(PropertyCopyListener.class);

    private final IdempotentConsumer consumer;
    private final PropertyCopyService service;

    public PropertyCopyListener(IdempotentConsumer consumer, PropertyCopyService service) {
        this.consumer = consumer;
        this.service = service;
    }

    @RabbitListener(queues = MessagingConfig.PROPERTY_COPY_QUEUE)
    void onMessage(Message message) {
        String type = readType(message);
        switch (type) {
            case RoutingKeys.OWNER_UPSERTED -> {
                EventEnvelope<OwnerUpserted> event = read(message, new TypeReference<>() { });
                consumer.runOnce(event.eventId(), MessagingConfig.PROPERTY_COPY_QUEUE, () -> service.applyOwner(event));
            }
            case RoutingKeys.PROPERTY_UPSERTED -> {
                EventEnvelope<PropertyUpserted> event = read(message, new TypeReference<>() { });
                consumer.runOnce(event.eventId(), MessagingConfig.PROPERTY_COPY_QUEUE, () -> service.applyProperty(event));
            }
            default -> log.warn("Bỏ qua tin loại lạ \"{}\" trên {} (messageId={})", type,
                    MessagingConfig.PROPERTY_COPY_QUEUE, message.getMessageProperties().getMessageId());
        }
    }

    private static String readType(Message message) {
        try {
            JsonNode type = EventJson.mapper().readTree(message.getBody()).path("type");
            if (!type.isString() || type.asString().isBlank()) {
                throw new IllegalArgumentException("Phong bì không có trường type");
            }
            return type.asString();
        } catch (RuntimeException e) {
            throw unreadable(message, e);
        }
    }

    private static <T> EventEnvelope<T> read(Message message, TypeReference<EventEnvelope<T>> type) {
        try {
            EventEnvelope<T> event = EventJson.mapper().readValue(message.getBody(), type);
            if (event.eventId() == null || event.payload() == null) {
                throw new IllegalArgumentException("Phong bì thiếu eventId hoặc payload");
            }
            return event;
        } catch (RuntimeException e) {
            throw unreadable(message, e);
        }
    }

    private static RuntimeException unreadable(Message message, RuntimeException cause) {
        log.warn("Không đọc được tin trên {} (messageId={}): {}", MessagingConfig.PROPERTY_COPY_QUEUE,
                message.getMessageProperties().getMessageId(), cause.toString());
        return cause;
    }
}
