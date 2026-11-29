package vn.bmy.property;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.leasing.ContractUpserted;

/** Bean test: gửi sự kiện thật lên exchange {@code bmy.events}, như leasing-service sau khi đẩy outbox. */
@Component
public class EventSender {

    /** Tên khách thuê trong mọi sự kiện thử: không được xuất hiện trong log hay bản sao. */
    public static final String TENANT_NAME = "Nguyễn Văn Khách";

    private final RabbitTemplate rabbit;

    public EventSender(RabbitTemplate rabbit) {
        this.rabbit = rabbit;
    }

    /** Phong bì {@code ContractUpserted} mới (eventId mới) cho hợp đồng {@code contractId} ở trạng thái cho trước. */
    public EventEnvelope<ContractUpserted> contract(UUID contractId, UUID unitId, UUID propertyId, String status,
                                                    long version) {
        var payload = new ContractUpserted(contractId, unitId, propertyId, UUID.randomUUID(), status,
                LocalDate.of(2026, 12, 1), LocalDate.of(2027, 11, 30), null,
                new ContractUpserted.Tenant(UUID.randomUUID(), TENANT_NAME, "0900000000", "khach@example.com"),
                1, new ContractUpserted.Residence("NOT_REGISTERED", null));
        return new EventEnvelope<>(UUID.randomUUID(), RoutingKeys.CONTRACT_UPSERTED, 1, Instant.now(), contractId,
                version, payload);
    }

    /** Gửi với routing key = {@code type}, {@code messageId} = {@code eventId}. */
    public void send(EventEnvelope<?> envelope) {
        sendMessage(envelope.type(), envelope.eventId().toString(), EventJson.mapper().writeValueAsString(envelope));
    }

    /** Gửi thân tùy ý (tin hỏng). @return {@code messageId} đã đặt cho tin */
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
