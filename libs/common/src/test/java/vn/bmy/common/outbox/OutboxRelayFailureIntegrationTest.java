package vn.bmy.common.outbox;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Binding.DestinationType;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory.ConfirmType;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.RoutingKeys;

class OutboxRelayFailureIntegrationTest extends IntegrationTestBase {
    @Autowired OutboxRelay relay;
    @Autowired OutboxPublisher publisher;
    @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;
    @Autowired AmqpAdmin amqpAdmin;
    @Autowired TestQueue queue;
    @Autowired MeterRegistry registry;

    private CachingConnectionFactory deadConnectionFactory;
    private OutboxRelay relayToDeadBroker;

    @BeforeEach
    void createRelayToDeadBroker() throws IOException {
        int deadPort;
        try (var socket = new ServerSocket(0)) {
            deadPort = socket.getLocalPort(); // cổng vừa trống, đóng ngay: không ai nghe
        }
        deadConnectionFactory = new CachingConnectionFactory("localhost", deadPort);
        deadConnectionFactory.setPublisherConfirmType(ConfirmType.CORRELATED);
        deadConnectionFactory.setPublisherReturns(true);
        relayToDeadBroker = new OutboxRelay(jdbc, new RabbitTemplate(deadConnectionFactory), tx, registry);
    }

    @AfterEach
    void closeDeadConnectionFactory() {
        deadConnectionFactory.destroy();
    }

    @Test
    void failedSendCountsAttemptsAndKeepsOrder() {
        UUID first = tx.execute(s -> publisher.publish("test.a.v1", 1, UUID.randomUUID(), 0, Map.of("n", 1)));
        UUID second = tx.execute(s -> publisher.publish("test.a.v1", 1, UUID.randomUUID(), 0, Map.of("n", 2)));
        relayToDeadBroker.relayOnce();
        relayToDeadBroker.relayOnce();
        assertThat(jdbc.queryForObject("select attempts from outbox_event where id = ?", Integer.class, first)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select last_error from outbox_event where id = ?", String.class, first)).isNotBlank();
        assertThat(jdbc.queryForObject("select attempts from outbox_event where id = ?", Integer.class, second)).isZero();
        assertThat(registry.get("bmy.outbox.max.attempts").gauge().value()).isEqualTo(2.0);
        assertThat(relay.relayOnce()).isEqualTo(2);           // broker thật: cả hai đi, đúng thứ tự
        assertThat(queue.receive(Duration.ofSeconds(5)).messageId()).isEqualTo(first.toString());
        assertThat(queue.receive(Duration.ofSeconds(5)).messageId()).isEqualTo(second.toString());
        assertThat(registry.get("bmy.outbox.max.attempts").gauge().value()).isZero();
    }

    @Test
    void unroutableEventIsLoggedCountedAndMarkedSent() {
        // Gỡ liên kết "#" của TestQueue (khôi phục trong finally); test.copy chỉ nhận test.#, nên khóa dưới không ai nhận.
        // TestQueue của ngữ cảnh test khác không còn: Spring Framework 7 tạm dừng ngữ cảnh đang nằm trong bộ nhớ đệm
        // khi chuyển ngữ cảnh, kết nối RabbitMQ của nó đóng, hàng đợi độc quyền của nó bị RabbitMQ xóa (đã kiểm bằng
        // rabbitmqctl list_bindings khi chạy sau ProblemHandlerIntegrationTest).
        Binding catchAll = new Binding(queue.queueName(), DestinationType.QUEUE, RoutingKeys.EXCHANGE, "#", null);
        amqpAdmin.removeBinding(catchAll);
        try {
            UUID id = tx.execute(s -> publisher.publish("khong.ai.nghe.v1", 1, UUID.randomUUID(), 0, Map.of()));
            double before = returnedCount("khong.ai.nghe.v1");
            assertThat(relay.relayOnce()).isEqualTo(1);
            assertThat(jdbc.queryForObject("select sent_at is not null from outbox_event where id = ?", Boolean.class, id)).isTrue();
            assertThat(returnedCount("khong.ai.nghe.v1")).isEqualTo(before + 1);
        } finally {
            amqpAdmin.declareBinding(catchAll);
        }
    }

    private double returnedCount(String routingKey) {
        Counter counter = registry.find("bmy.outbox.returned").tag("routing_key", routingKey).counter();
        return counter == null ? 0 : counter.count();
    }
}
