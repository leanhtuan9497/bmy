package vn.bmy.common.inbox;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * Bên nhận thử của {@code TestApplication} trên hàng đợi {@code test.copy}: thân "boom" thì ném lỗi, thân khác thì
 * ghi vào {@link #seen()}. Đếm số lần phương thức được gọi theo từng thân tin.
 *
 * <p>Không ghi {@code containerFactory}: kiểm luôn rằng {@code bmyListenerContainerFactory} là factory mặc định.
 */
@Component
public class TestCopyListener {

    private final List<String> seen = new CopyOnWriteArrayList<>();
    private final Map<String, AtomicInteger> attempts = new ConcurrentHashMap<>();

    @RabbitListener(queues = "test.copy")
    void onMessage(Message message) {
        String body = new String(message.getBody(), StandardCharsets.UTF_8);
        attempts.computeIfAbsent(body, b -> new AtomicInteger()).incrementAndGet();
        if ("boom".equals(body)) {
            throw new IllegalStateException("Lỗi thử: không xử lý được tin \"boom\"");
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
