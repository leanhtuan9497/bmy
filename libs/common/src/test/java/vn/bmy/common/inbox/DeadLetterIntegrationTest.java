package vn.bmy.common.inbox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.events.RoutingKeys;

@ExtendWith(OutputCaptureExtension.class)
class DeadLetterIntegrationTest extends IntegrationTestBase {
    // TestApplication khai báo ConsumerQueues.declare("test.copy", "test.#") và một @RabbitListener trên "test.copy":
    // thân "boom" thì ném lỗi, thân "pii:..." thì lệnh ghi database lỗi với dòng chứa thân tin, thân khác thì ghi vào
    // danh sách `seen`. bmy.consumer.retry-initial = 10ms.

    @Autowired TestCopyListener listener;
    @Autowired RabbitTemplate rabbitTemplate;
    @Autowired AmqpAdmin amqpAdmin;

    List<String> seen;

    @BeforeEach
    void resetListenerAndQueues() {
        amqpAdmin.purgeQueue("test.copy", false);
        amqpAdmin.purgeQueue("test.copy.dlq", false);
        listener.reset();
        seen = listener.seen();
    }

    @Test void poisonMessageGoesToDlqAndNextMessageIsProcessed() {
        send("test.a", "boom", null);
        send("test.a", "ok", null);
        await().atMost(Duration.ofSeconds(10)).until(() -> seen.contains("ok"));
        await().atMost(Duration.ofSeconds(10)).until(() -> messageCount("test.copy.dlq") == 1);
        assertThat(messageCount("test.copy")).isZero();
        assertThat(attemptsFor("boom")).isEqualTo(3);
    }

    @Test void failingListenerLogsNoMessageContentButStaysDiagnosable(CapturedOutput output) {
        // Chuỗi đánh dấu có trong thân tin và trong dòng dữ liệu PostgreSQL chép vào thông báo lỗi. Ngắn và đứng đầu:
        // PostgreSQL cắt mỗi giá trị dài trong "Failing row contains (...)" và thêm "...".
        String marker = "DD" + UUID.randomUUID().toString().substring(0, 8);
        String body = TestCopyListener.PII_PREFIX + marker + " Nguyễn Văn Bí Mật";
        String messageId = UUID.randomUUID().toString();
        send("test.pii", body, messageId);
        send("test.a", "ok", null);
        await().atMost(Duration.ofSeconds(10)).until(() -> seen.contains("ok"));
        await().atMost(Duration.ofSeconds(10)).until(() -> messageCount("test.copy.dlq") == 1);
        assertThat(attemptsFor(body)).isEqualTo(3);

        List<String> lines = output.getAll().lines().toList();
        assertThat(lines).noneMatch(line -> line.contains(marker));
        // Vẫn tìm được nguyên nhân theo mã tin: hàng đợi, routing key, chuỗi lớp ngoại lệ, SQLState.
        List<String> about = lines.stream().filter(line -> line.contains("messageId=" + messageId)).toList();
        assertThat(about).isNotEmpty();
        assertThat(about).anySatisfy(line -> assertThat(line)
                .contains("hàng đợi=test.copy")
                .contains("routingKey=test.pii")
                .contains("org.springframework.dao.DataIntegrityViolationException")
                .contains("org.postgresql.util.PSQLException[SQLState=23502"));
    }

    private void send(String routingKey, String body, String messageId) {
        var properties = new MessageProperties();
        properties.setContentType(MessageProperties.CONTENT_TYPE_TEXT_PLAIN);
        properties.setContentEncoding(StandardCharsets.UTF_8.name());
        properties.setMessageId(messageId);
        rabbitTemplate.send(RoutingKeys.EXCHANGE, routingKey, new Message(body.getBytes(StandardCharsets.UTF_8), properties));
    }

    private long messageCount(String queueName) {
        QueueInformation info = amqpAdmin.getQueueInfo(queueName);
        return info == null ? -1 : info.getMessageCount();
    }

    private int attemptsFor(String body) {
        return listener.attemptsFor(body);
    }
}
