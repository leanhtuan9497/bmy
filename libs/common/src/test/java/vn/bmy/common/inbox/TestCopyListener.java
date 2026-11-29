package vn.bmy.common.inbox;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Bên nhận thử của {@code TestApplication} trên hàng đợi {@code test.copy}: thân "boom" thì ném lỗi, thân bắt đầu bằng
 * {@value #PII_PREFIX} thì ghi thân tin vào {@code audited_thing} thiếu cột bắt buộc (PostgreSQL báo vi phạm NOT NULL,
 * thông báo lỗi chép cả dòng dữ liệu, kể cả thân tin), thân khác thì ghi vào {@link #seen()}. Đếm số lần phương thức
 * được gọi theo từng thân tin.
 *
 * <p>Không ghi {@code containerFactory}: kiểm luôn rằng {@code bmyListenerContainerFactory} là factory mặc định.
 */
@Component
public class TestCopyListener {

    /** Tiền tố thân tin làm lệnh ghi database thất bại với dòng dữ liệu chứa chính thân tin. */
    public static final String PII_PREFIX = "pii:";

    private final JdbcTemplate jdbc;
    private final List<String> seen = new CopyOnWriteArrayList<>();
    private final Map<String, AtomicInteger> attempts = new ConcurrentHashMap<>();

    public TestCopyListener(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @RabbitListener(queues = "test.copy")
    void onMessage(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        attempts.computeIfAbsent(body, b -> new AtomicInteger()).incrementAndGet();
        if ("boom".equals(body)) {
            throw new IllegalStateException("Lỗi thử: không xử lý được tin \"boom\"");
        }
        if (body.startsWith(PII_PREFIX)) {
            // created_at not null bị bỏ trống: "Failing row contains (<id>, <thân tin>, null, ...)".
            jdbc.update("insert into audited_thing (id, name, created_at, created_by, updated_at, updated_by) "
                    + "values (?, ?, null, ?, now(), ?)", UUID.randomUUID(), body, body, body);
        }
        seen.add(body);
    }

    public List<String> seen() {
        return seen;
    }

    public int attemptsFor(String body) {
        AtomicInteger count = attempts.get(body);
        return count == null ? 0 : count.get();
    }

    public void reset() {
        seen.clear();
        attempts.clear();
    }
}
