package vn.bmy.common.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestQueue;

/**
 * Lịch đẩy chạy trên bộ lập lịch riêng: việc định kỳ khác chiếm luồng duy nhất của bộ lập lịch mặc định của
 * Spring Boot mà sự kiện vẫn được đẩy đi.
 *
 * <p>Ngữ cảnh của lớp này bật lịch đẩy, nên được đóng sau lớp ({@code @DirtiesContext}): nếu còn nằm trong bộ nhớ
 * đệm ngữ cảnh, lịch đẩy của nó sẽ tiếp tục đẩy các dòng mà test của lớp khác ghi vào cùng database.
 */
@DirtiesContext
class OutboxRelayScheduleIntegrationTest extends IntegrationTestBase {
    @Autowired OutboxPublisher publisher;
    @Autowired TransactionTemplate tx;
    @Autowired TestQueue queue;
    @Autowired Blocker blocker;

    @DynamicPropertySource
    static void enableRelaySchedule(DynamicPropertyRegistry registry) {
        registry.add("bmy.outbox.relay-enabled", () -> "true");
    }

    @Test
    void relayRunsWhileDefaultSchedulerIsBusy() {
        await().atMost(Duration.ofSeconds(5)).until(blocker::started);
        UUID id = tx.execute(s -> publisher.publish("test.lich.v1", 1, UUID.randomUUID(), 0, Map.of()));
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg).isNotNull();
        assertThat(msg.messageId()).isEqualTo(id.toString());
    }

    /** Việc định kỳ ngủ 30 giây: chiếm luồng duy nhất của bộ lập lịch mặc định. */
    static class Blocker {
        private final AtomicBoolean started = new AtomicBoolean();

        @Scheduled(fixedDelay = 60_000)
        void occupyDefaultScheduler() {
            started.set(true);
            try {
                Thread.sleep(30_000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt(); // ngữ cảnh đóng giữa lúc ngủ
            }
        }

        boolean started() {
            return started.get();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class BlockerConfig {
        @Bean
        Blocker blocker() {
            return new Blocker();
        }
    }
}
