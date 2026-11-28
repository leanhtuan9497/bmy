package vn.bmy.common.outbox;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.events.RoutingKeys;

/**
 * Đẩy các dòng chưa gửi của {@code outbox_event} lên exchange {@code bmy.events}, theo thứ tự {@code seq}
 * trong số các dòng đã được xác nhận (commit) lúc đọc.
 *
 * <p>Không bảo đảm thứ tự toàn cục: {@code seq} cấp lúc chèn, còn dòng chỉ thấy được khi giao dịch ghi nó
 * xác nhận. Hai giao dịch chạy song song có thể xác nhận ngược thứ tự {@code seq}, và dòng của giao dịch
 * xác nhận sau đi ở lượt sau. Bên nhận phải dựa vào {@code aggregateVersion}, không dựa vào thứ tự đến.
 *
 * <p>Mỗi tin được RabbitMQ xác nhận (publisher confirm) rồi mới ghi {@code sent_at}. Bảo đảm "ít nhất một lần":
 * nếu ứng dụng dừng giữa lúc đã gửi và lúc ghi {@code sent_at}, tin được gửi lại ở lượt sau; bên nhận
 * phải chịu được tin trùng.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    /** Số dòng tối đa mỗi lượt. */
    static final int BATCH_SIZE = 100;

    /** Thời gian chờ xác nhận của RabbitMQ cho một tin. */
    private static final long CONFIRM_TIMEOUT_SECONDS = 10;

    private static final String SELECT_PENDING = """
            select id, routing_key, payload::text as payload
            from outbox_event
            where sent_at is null
            order by seq
            limit %d
            for update skip locked""".formatted(BATCH_SIZE);

    private final JdbcTemplate jdbcTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;

    public OutboxRelay(JdbcTemplate jdbcTemplate, RabbitTemplate rabbitTemplate, TransactionTemplate transactionTemplate) {
        if (!rabbitTemplate.getConnectionFactory().isPublisherConfirms()) {
            throw new IllegalStateException(
                    "Tiến trình đẩy sự kiện cần publisher confirm kiểu CORRELATED trên ConnectionFactory của RabbitMQ"
                            + " (spring.rabbitmq.publisher-confirm-type=correlated).");
        }
        this.jdbcTemplate = jdbcTemplate;
        this.rabbitTemplate = rabbitTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Đẩy tối đa {@value #BATCH_SIZE} dòng chưa gửi đã xác nhận, theo thứ tự {@code seq} (xem giới hạn ở đầu lớp).
     *
     * <p>Dừng ở tin đầu tiên gửi không được, để các dòng sau nó trong lô không vượt lên trước; lỗi kết nối RabbitMQ chỉ ghi log mức cảnh báo,
     * không ném ra ngoài. Các dòng đang bị một bản chạy khác giữ khóa thì bỏ qua ({@code FOR UPDATE SKIP LOCKED}).
     *
     * @return số tin đã đẩy và được xác nhận
     */
    public int relayOnce() {
        Integer sent = transactionTemplate.execute(status -> {
            List<PendingEvent> pending = jdbcTemplate.query(SELECT_PENDING, (rs, rowNum) -> new PendingEvent(
                    rs.getObject("id", UUID.class), rs.getString("routing_key"), rs.getString("payload")));
            int count = 0;
            for (PendingEvent event : pending) {
                if (!send(event)) {
                    break;
                }
                jdbcTemplate.update("update outbox_event set sent_at = now() where id = ?", event.id());
                count++;
            }
            return count;
        });
        return sent == null ? 0 : sent;
    }

    /** Gửi một tin và chờ xác nhận; trả {@code false} khi không gửi được hoặc RabbitMQ từ chối. */
    private boolean send(PendingEvent event) {
        var properties = new MessageProperties();
        properties.setMessageId(event.id().toString());
        properties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setDeliveryMode(MessageDeliveryMode.PERSISTENT);
        var message = new Message(event.payload().getBytes(StandardCharsets.UTF_8), properties);
        var correlation = new CorrelationData(event.id().toString());
        try {
            rabbitTemplate.send(RoutingKeys.EXCHANGE, event.routingKey(), message, correlation);
            CorrelationData.Confirm confirm = correlation.getFuture().get(CONFIRM_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            if (!confirm.ack()) {
                log.warn("RabbitMQ không nhận sự kiện {} ({}): {}", event.id(), event.routingKey(), confirm.reason());
                return false;
            }
            return true;
        } catch (AmqpException e) {
            log.warn("Không gửi được sự kiện {} ({}) lên RabbitMQ, sẽ thử lại ở lượt sau: {}",
                    event.id(), event.routingKey(), e.getMessage());
            return false;
        } catch (TimeoutException | ExecutionException e) {
            log.warn("Không nhận được xác nhận của RabbitMQ cho sự kiện {} ({}), sẽ gửi lại ở lượt sau: {}",
                    event.id(), event.routingKey(), e.toString());
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private record PendingEvent(UUID id, String routingKey, String payload) {
    }
}
