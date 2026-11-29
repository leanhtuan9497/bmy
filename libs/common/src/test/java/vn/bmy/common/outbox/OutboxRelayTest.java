package vn.bmy.common.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OutboxRelayTest {

    @Test
    void lastErrorLongerThan1000CharactersIsCutTo1000() {
        String reason = "Không gửi được lên RabbitMQ: " + "x".repeat(1500);
        String stored = OutboxRelay.truncateError(reason);
        assertThat(stored).hasSize(1000).isEqualTo(reason.substring(0, 1000));
    }

    @Test
    void lastErrorUpTo1000CharactersIsKept() {
        String exactly = "đ".repeat(1000);
        assertThat(OutboxRelay.truncateError(exactly)).isSameAs(exactly);
        assertThat(OutboxRelay.truncateError("ngắn")).isEqualTo("ngắn");
    }
}
