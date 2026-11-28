package vn.bmy.common.inbox;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Chạy việc xử lý một sự kiện đúng một lần cho mỗi bên nhận.
 *
 * <p>Trong một giao dịch: chèn dấu {@code (eventId, consumerName)} vào {@code processed_event} bằng
 * {@code INSERT ... ON CONFLICT DO NOTHING}; chèn được thì chạy {@code action}, không chèn được (đã có dấu) thì bỏ
 * qua. {@code action} ném lỗi thì cả giao dịch hủy, dấu cũng mất, lần giao lại sau sẽ chạy lại.
 *
 * <p>Hai lần giao cùng một sự kiện chạy song song: lệnh chèn của lần sau chờ giao dịch của lần trước kết thúc. Lần
 * trước xác nhận thì lần sau thấy trùng và trả {@code false}; lần trước hủy thì lần sau chèn được và chạy.
 */
public class IdempotentConsumer {

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;

    public IdempotentConsumer(JdbcTemplate jdbcTemplate, TransactionTemplate transactionTemplate) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = transactionTemplate;
    }

    /**
     * Chạy {@code action} nếu {@code consumerName} chưa xử lý sự kiện {@code eventId}.
     *
     * <p>Tham gia giao dịch đang mở nếu có (khi đó dấu chỉ được xác nhận cùng giao dịch ngoài).
     *
     * @param eventId      {@code eventId} của phong bì (cũng là {@code messageId} của tin)
     * @param consumerName tên bên nhận, nên trùng tên hàng đợi (ví dụ {@code leasing.unit-copy})
     * @return {@code true} nếu đã chạy {@code action}; {@code false} nếu sự kiện đã được xử lý trước đó
     */
    public boolean runOnce(UUID eventId, String consumerName, Runnable action) {
        Boolean ran = transactionTemplate.execute(status -> {
            int inserted = jdbcTemplate.update("""
                    insert into processed_event (event_id, consumer, processed_at) values (?, ?, now())
                    on conflict (event_id, consumer) do nothing""", eventId, consumerName);
            if (inserted == 0) {
                return false;
            }
            action.run();
            return true;
        });
        return Boolean.TRUE.equals(ran);
    }
}
