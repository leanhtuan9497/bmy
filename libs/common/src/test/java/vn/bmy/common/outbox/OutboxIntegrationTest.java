package vn.bmy.common.outbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory;
import org.springframework.amqp.rabbit.connection.CachingConnectionFactory.ConfirmType;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.IllegalTransactionStateException;
import org.springframework.transaction.support.TransactionTemplate;

import io.micrometer.core.instrument.MeterRegistry;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.property.OwnerUpserted;

class OutboxIntegrationTest extends IntegrationTestBase {
    @Autowired OutboxPublisher publisher;
    @Autowired OutboxRelay relay;
    @Autowired TransactionTemplate tx;
    @Autowired TestQueue queue; // hàng đợi thử gắn vào bmy.events với khóa "#"
    @Autowired JdbcTemplate jdbc;
    @Autowired MeterRegistry meterRegistry;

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
        relayToDeadBroker = new OutboxRelay(jdbc, new RabbitTemplate(deadConnectionFactory), tx, meterRegistry);
    }

    @AfterEach
    void closeDeadConnectionFactory() {
        deadConnectionFactory.destroy();
    }

    @Test
    void committedEventIsDelivered() {
        var payload = new OwnerUpserted(UUID.randomUUID(), "Chủ nhà A", "SELF", true);
        UUID id = tx.execute(s -> publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, payload.ownerId(), 1L, payload));
        assertThat(relay.relayOnce()).isEqualTo(1);
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.messageId()).isEqualTo(id.toString());
        assertThat(msg.routingKey()).isEqualTo("property.owner.upserted.v1");
        assertThat(msg.body()).contains("Chủ nhà A");
        assertThat(relay.relayOnce()).isZero();
    }

    @Test
    void rolledBackEventIsNeverDelivered() {
        tx.executeWithoutResult(s -> {
            publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, UUID.randomUUID(), 1L, new OwnerUpserted(UUID.randomUUID(), "B", "SELF", true));
            s.setRollbackOnly();
        });
        assertThat(relay.relayOnce()).isZero();
        assertThat(queue.receive(Duration.ofSeconds(1))).isNull();
    }

    @Test
    void publishOutsideTransactionIsRejected() {
        assertThatThrownBy(() -> publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, UUID.randomUUID(), 1L,
                new OwnerUpserted(UUID.randomUUID(), "C", "SELF", true)))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void brokerDownKeepsEventAndDeliversAfterRecovery() {
        tx.execute(s -> publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, UUID.randomUUID(), 1L,
                new OwnerUpserted(UUID.randomUUID(), "D", "SELF", true)));
        // relayToDeadBroker: một OutboxRelay dựng trong test, dùng RabbitTemplate trỏ tới một cổng không có ai nghe
        assertThat(relayToDeadBroker.relayOnce()).isZero();      // không ném lỗi ra ngoài
        assertThat(pendingGauge()).isEqualTo(1.0);               // số đo bmy.outbox.pending
        assertThat(relay.relayOnce()).isEqualTo(1);              // RabbitMQ thật: sự kiện vẫn còn và được đẩy đi
        assertThat(pendingGauge()).isEqualTo(0.0);
    }

    @Test
    void eventsAreRelayedInInsertOrder() {
        List<String> names = List.of("1", "2", "3", "4", "5");
        for (String name : names) {
            tx.execute(s -> publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, UUID.randomUUID(), 1L,
                    new OwnerUpserted(UUID.randomUUID(), name, "SELF", true)));
        }
        assertThat(relay.relayOnce()).isEqualTo(5);
        List<String> received = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            var msg = queue.receive(Duration.ofSeconds(5));
            assertThat(msg).isNotNull();
            received.add(EventJson.mapper().readTree(msg.body()).path("payload").path("name").asString());
        }
        assertThat(received).containsExactlyElementsOf(names);
    }

    private double pendingGauge() {
        return meterRegistry.get("bmy.outbox.pending").gauge().value();
    }
}
