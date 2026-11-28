package vn.bmy.common.outbox;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;

/**
 * Ghi sự kiện vào bảng chờ gửi {@code outbox_event}, trong giao dịch đang mở của bên gọi.
 *
 * <p>Sự kiện chỉ tồn tại khi giao dịch nghiệp vụ được xác nhận; giao dịch bị hủy thì sự kiện cũng mất.
 * Việc gửi lên RabbitMQ do {@link OutboxRelay} làm sau.
 */
public class OutboxPublisher {

    private final JdbcTemplate jdbcTemplate;

    public OutboxPublisher(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Ghi một sự kiện. Phải gọi bên trong giao dịch đang mở, nếu không ném
     * {@link org.springframework.transaction.IllegalTransactionStateException}.
     *
     * @param routingKey       routing key, cũng là {@code type} của phong bì (xem {@code RoutingKeys})
     * @param version          phiên bản định dạng sự kiện
     * @param aggregateId      mã đối tượng sự kiện nói về
     * @param aggregateVersion số phiên bản của đối tượng sau thay đổi
     * @param payload          nội dung sự kiện
     * @return mã sự kiện ({@code eventId}), cũng là {@code messageId} của tin trên RabbitMQ
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public UUID publish(String routingKey, int version, UUID aggregateId, long aggregateVersion, Object payload) {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.now();
        var envelope = new EventEnvelope<>(eventId, routingKey, version, occurredAt, aggregateId, aggregateVersion, payload);
        String json = EventJson.mapper().writeValueAsString(envelope);
        jdbcTemplate.update(
                "insert into outbox_event (id, routing_key, payload, occurred_at) values (?, ?, ?::jsonb, ?)",
                eventId, routingKey, json, OffsetDateTime.ofInstant(occurredAt, ZoneOffset.UTC));
        return eventId;
    }
}
