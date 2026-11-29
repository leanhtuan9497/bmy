package vn.bmy.property.listener;

import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import vn.bmy.common.inbox.IdempotentConsumer;
import vn.bmy.common.logging.SafeExceptions;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.leasing.ContractUpserted;
import vn.bmy.property.config.MessagingConfig;
import vn.bmy.property.service.ContractCopyService;

/**
 * Nhận sự kiện hợp đồng của Cho thuê và giữ bản sao tối thiểu (Q-47). Rẽ theo {@code type} trong phong bì, không theo
 * routing key của tin (tin chuyển từ hàng đợi lỗi mang routing key khác), qua bảng {@link #handlers}: mỗi routing key
 * gắn vào hàng đợi phải có một mục ở đây ({@code ContractCopyListenerBindingsTest}). Tin không đọc được thì ném lỗi:
 * factory thử 3 lần rồi đưa sang {@code property.contract-copy.dlq}. Tin có {@code type} lạ thì ghi log và bỏ qua.
 */
@Component
public class ContractCopyListener {

    private static final Logger log = LoggerFactory.getLogger(ContractCopyListener.class);

    private final IdempotentConsumer consumer;
    private final Map<String, Consumer<Message>> handlers;

    public ContractCopyListener(IdempotentConsumer consumer, ContractCopyService service) {
        this.consumer = consumer;
        this.handlers = Map.of(
                RoutingKeys.CONTRACT_UPSERTED,
                handler(new TypeReference<EventEnvelope<ContractUpserted>>() { }, service::applyContract));
    }

    @RabbitListener(queues = MessagingConfig.CONTRACT_COPY_QUEUE)
    void onMessage(Message message) {
        String type = readType(message);
        Consumer<Message> handler = handlers.get(type);
        if (handler == null) {
            log.warn("Bỏ qua tin loại lạ \"{}\" trên {} (messageId={})", type,
                    MessagingConfig.CONTRACT_COPY_QUEUE, message.getMessageProperties().getMessageId());
            return;
        }
        handler.accept(message);
    }

    /** Các {@code type} có nhánh xử lý. */
    Set<String> handledTypes() {
        return handlers.keySet();
    }

    /** Đọc phong bì kiểu {@code type} rồi áp một lần ({@code runOnce}: dấu đã xử lý và lệnh ghi chung giao dịch). */
    private <T> Consumer<Message> handler(TypeReference<EventEnvelope<T>> type, Predicate<EventEnvelope<T>> apply) {
        return message -> {
            EventEnvelope<T> event = read(message, type);
            consumer.runOnce(event.eventId(), MessagingConfig.CONTRACT_COPY_QUEUE, () -> apply.test(event));
        };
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

    /**
     * Chỉ ghi chuỗi tên lớp ngoại lệ ({@link SafeExceptions#describe}), không ghi thông điệp: lỗi phân tích JSON có thể chép một đoạn thân tin (tên, điện
     * thoại của khách thuê) vào thông điệp.
     */
    private static RuntimeException unreadable(Message message, RuntimeException cause) {
        var props = message.getMessageProperties();
        log.warn("Không đọc được tin trên {} (messageId={}, routingKey={}): {}", MessagingConfig.CONTRACT_COPY_QUEUE,
                props.getMessageId(), props.getReceivedRoutingKey(), SafeExceptions.describe(cause));
        return cause;
    }
}
