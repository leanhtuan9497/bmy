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
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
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
 *
 * <p>Tin gửi với cờ {@code mandatory}: tin không có hàng đợi nào nhận bị RabbitMQ trả về. Tin đó được ghi log,
 * đếm vào {@code bmy.outbox.returned} và vẫn được đánh dấu đã gửi: không có ai nghe là trạng thái hợp lệ (dịch vụ
 * ra đời sau nạp dữ liệu bằng phát lại toàn bộ), còn giữ dòng lại thì nó chặn mọi dòng sau mãi mãi.
 */
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    /** Số dòng tối đa mỗi lượt. */
    static final int BATCH_SIZE = 100;

    /** Thời gian chờ xác nhận của RabbitMQ cho một tin. */
    private static final long CONFIRM_TIMEOUT_SECONDS = 10;

    /** Độ dài tối đa của {@code last_error}. */
    static final int MAX_ERROR_LENGTH = 1000;

    private static final String SELECT_PENDING = """
            select id, routing_key, payload::text as payload, attempts
            from outbox_event
            where sent_at is null
            order by seq
            limit %d
            for update skip locked""".formatted(BATCH_SIZE);

    private final JdbcTemplate jdbcTemplate;
    private final RabbitTemplate rabbitTemplate;
    private final TransactionTemplate transactionTemplate;
    private final MeterRegistry meterRegistry;

    /**
     * @param rabbitTemplate template dành riêng cho tiến trình đẩy: hàm dựng bật {@code mandatory} trên nó. Không
     *                       truyền {@code RabbitTemplate} dùng chung của ứng dụng.
     * @throws IllegalStateException khi {@code ConnectionFactory} của template chưa bật publisher confirm kiểu
     *                               CORRELATED hoặc publisher returns
     */
    public OutboxRelay(JdbcTemplate jdbcTemplate, RabbitTemplate rabbitTemplate, TransactionTemplate transactionTemplate,
            MeterRegistry meterRegistry) {
        ConnectionFactory connectionFactory = rabbitTemplate.getConnectionFactory();
        if (!connectionFactory.isPublisherConfirms()) {
            throw new IllegalStateException(
                    "Tiến trình đẩy sự kiện cần publisher confirm kiểu CORRELATED trên ConnectionFactory của RabbitMQ"
                            + " (spring.rabbitmq.publisher-confirm-type=correlated).");
        }
        if (!connectionFactory.isPublisherReturns()) {
            throw new IllegalStateException(
                    "Tiến trình đẩy sự kiện cần publisher returns trên ConnectionFactory của RabbitMQ"
                            + " (spring.rabbitmq.publisher-returns=true).");
        }
        rabbitTemplate.setMandatory(true);
        // Tin bị trả về được xử lý qua CorrelationData trong send(); hàm rỗng này chỉ để RabbitTemplate không ghi thêm
        // cảnh báo "Returned message but no callback available" cho cùng một tin.
        rabbitTemplate.setReturnsCallback(returned -> { });
        this.jdbcTemplate = jdbcTemplate;
        this.rabbitTemplate = rabbitTemplate;
        this.transactionTemplate = transactionTemplate;
        this.meterRegistry = meterRegistry;
    }

    /**
     * Đẩy tối đa {@value #BATCH_SIZE} dòng chưa gửi đã xác nhận, theo thứ tự {@code seq} (xem giới hạn ở đầu lớp).
     *
     * <p>Dừng ở tin đầu tiên gửi không được, để các dòng sau nó trong lô không vượt lên trước; dòng đó được tăng
     * {@code attempts} và ghi {@code last_error} trong cùng giao dịch, lượt sau thử lại từ nó. Lỗi kết nối RabbitMQ
     * không ném ra ngoài. Các dòng đang bị một bản chạy khác giữ khóa thì bỏ qua ({@code FOR UPDATE SKIP LOCKED}).
     *
     * @return số tin đã đẩy và được xác nhận (kể cả tin bị trả về vì không có hàng đợi nào nhận)
     */
    public int relayOnce() {
        Integer sent = transactionTemplate.execute(status -> {
            List<PendingEvent> pending = jdbcTemplate.query(SELECT_PENDING, (rs, rowNum) -> new PendingEvent(
                    rs.getObject("id", UUID.class), rs.getString("routing_key"), rs.getString("payload"),
                    rs.getInt("attempts")));
            int count = 0;
            for (PendingEvent event : pending) {
                String failure = send(event);
                if (failure != null) {
                    recordFailure(event, failure);
                    break;
                }
                jdbcTemplate.update("update outbox_event set sent_at = now() where id = ?", event.id());
                count++;
            }
            return count;
        });
        return sent == null ? 0 : sent;
    }

    /** Gửi một tin và chờ xác nhận; trả {@code null} khi RabbitMQ đã nhận, hoặc lý do khi không gửi được. */
    private String send(PendingEvent event) {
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
                return "RabbitMQ từ chối tin: " + confirm.reason();
            }
            // Spring AMQP gắn tin bị trả về vào CorrelationData trước khi hoàn thành xác nhận.
            ReturnedMessage returned = correlation.getReturned();
            if (returned != null) {
                log.warn("Không có hàng đợi nào nhận sự kiện {} ({}): RabbitMQ trả về {} {}; vẫn đánh dấu đã gửi",
                        event.id(), event.routingKey(), returned.getReplyCode(), returned.getReplyText());
                Counter.builder("bmy.outbox.returned")
                        .description("Số sự kiện bị RabbitMQ trả về vì không có hàng đợi nào nhận")
                        .tag("routing_key", event.routingKey())
                        .register(meterRegistry)
                        .increment();
            }
            return null;
        } catch (AmqpException e) {
            return "Không gửi được lên RabbitMQ: " + e;
        } catch (TimeoutException e) {
            return "Không nhận được xác nhận của RabbitMQ sau " + CONFIRM_TIMEOUT_SECONDS + " giây";
        } catch (ExecutionException e) {
            return "Lỗi khi chờ xác nhận của RabbitMQ: " + e.getCause();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "Luồng đẩy bị ngắt khi chờ xác nhận của RabbitMQ";
        }
    }

    /** Tăng số lần thử và ghi lý do, trong giao dịch của lượt; lượt sau thử lại từ dòng này. */
    private void recordFailure(PendingEvent event, String reason) {
        String error = truncateError(reason);
        int attempts = event.attempts() + 1;
        jdbcTemplate.update("update outbox_event set attempts = attempts + 1, last_error = ? where id = ?",
                error, event.id());
        log.error("Gửi sự kiện {} ({}) thất bại lần thứ {}, sẽ thử lại ở lượt sau: {}",
                event.id(), event.routingKey(), attempts, error);
    }

    /** Cắt lý do lỗi còn tối đa {@value #MAX_ERROR_LENGTH} ký tự cho cột {@code last_error}. */
    static String truncateError(String reason) {
        return reason.length() > MAX_ERROR_LENGTH ? reason.substring(0, MAX_ERROR_LENGTH) : reason;
    }

    private record PendingEvent(UUID id, String routingKey, String payload, int attempts) {
    }
}
