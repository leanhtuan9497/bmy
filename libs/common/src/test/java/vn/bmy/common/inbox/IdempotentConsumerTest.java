package vn.bmy.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import vn.bmy.common.test.IntegrationTestBase;

class IdempotentConsumerTest extends IntegrationTestBase {
    @Autowired IdempotentConsumer consumer;

    @Test
    void sameEventRunsOncePerConsumer() {
        UUID id = UUID.randomUUID();
        var count = new AtomicInteger();
        assertThat(consumer.runOnce(id, "leasing.unit-copy", count::incrementAndGet)).isTrue();
        assertThat(consumer.runOnce(id, "leasing.unit-copy", count::incrementAndGet)).isFalse();
        assertThat(consumer.runOnce(id, "finance.unit-copy", count::incrementAndGet)).isTrue();
        assertThat(count).hasValue(2);
    }

    @Test
    void failedActionLeavesNoMarkSoRedeliveryRetries() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> consumer.runOnce(id, "c", () -> { throw new IllegalStateException("x"); }))
            .isInstanceOf(IllegalStateException.class);
        assertThat(consumer.runOnce(id, "c", () -> { })).isTrue();
    }

    @Test
    void concurrentDeliveriesRunActionOnce() throws Exception {
        UUID id = UUID.randomUUID();
        var count = new AtomicInteger();
        var pool = Executors.newFixedThreadPool(8);
        var tasks = IntStream.range(0, 8).<Callable<Boolean>>mapToObj(i ->
                () -> consumer.runOnce(id, "c", count::incrementAndGet)).toList();
        long ran = pool.invokeAll(tasks).stream().filter(f -> {
            try { return f.get(); } catch (Exception e) { return false; }
        }).count();
        assertThat(ran).isEqualTo(1);
        assertThat(count).hasValue(1);
    }
}
