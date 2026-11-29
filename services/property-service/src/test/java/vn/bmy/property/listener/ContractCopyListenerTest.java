package vn.bmy.property.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.property.EventSender;

/** Bản sao hợp đồng từ {@code leasing.contract.upserted.v1} (Q-47). */
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ContractCopyListenerTest extends IntegrationTestBase {

    private static final String QUEUE = "property.contract-copy";
    private static final String DLQ = QUEUE + ".dlq";
    private static final String COUNTER = "bmy.property.contract.on.inactive.unit";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired EventSender sender;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AmqpAdmin amqpAdmin;
    @Autowired MeterRegistry meters;

    @BeforeEach
    void clean() {
        jdbc.update("delete from contract_copy");
        amqpAdmin.purgeQueue(QUEUE, false);
        amqpAdmin.purgeQueue(DLQ, false);
    }

    @Test
    void activeContractIsCopied() {
        UUID contract = UUID.randomUUID(), unit = UUID.randomUUID(), property = UUID.randomUUID();
        sender.send(sender.contract(contract, unit, property, "ACTIVE", 3));
        await().atMost(WAIT).until(() -> exists(contract));
        Map<String, Object> row = jdbc.queryForMap("select * from contract_copy where contract_id = ?", contract);
        assertThat(row).containsEntry("unit_id", unit).containsEntry("property_id", property)
                .containsEntry("status", "ACTIVE").containsEntry("version", 3L)
                .containsEntry("created_by", "system").containsEntry("updated_by", "system");
        assertThat(row.get("created_at")).isNotNull();
        assertThat(row.get("updated_at")).isNotNull();
        // Chỉ giữ năm cột nghiệp vụ và bốn cột kiểm toán: không chép dữ liệu khách thuê.
        assertThat(row).containsOnlyKeys("contract_id", "unit_id", "property_id", "status", "version",
                "created_at", "created_by", "updated_at", "updated_by");
    }

    @Test
    void olderVersionIsIgnored() {
        UUID contract = UUID.randomUUID(), unit = UUID.randomUUID(), property = UUID.randomUUID();
        sender.send(sender.contract(contract, unit, property, "ENDED", 5));
        sender.send(sender.contract(contract, unit, property, "ACTIVE", 4));
        awaitDrained();
        assertThat(storedStatus(contract)).isEqualTo("ENDED");
        assertThat(version(contract)).isEqualTo(5);
    }

    @Test
    void sameVersionOverwrites() {
        UUID contract = UUID.randomUUID(), unit = UUID.randomUUID(), property = UUID.randomUUID();
        sender.send(sender.contract(contract, unit, property, "ACTIVE", 2));
        // Chờ bản đầu được ghi rồi mới gửi bản sau: không dựa vào thứ tự giao của hai tin cùng phiên bản.
        await().atMost(WAIT).until(() -> "ACTIVE".equals(storedStatus(contract)));
        sender.send(sender.contract(contract, unit, property, "NOTICE_GIVEN", 2));
        await().atMost(WAIT).until(() -> "NOTICE_GIVEN".equals(storedStatus(contract)));
        assertThat(version(contract)).isEqualTo(2);
    }

    @Test
    void duplicateEventIdRunsOnce() {
        UUID contract = UUID.randomUUID(), unit = UUID.randomUUID(), property = UUID.randomUUID();
        var first = sender.contract(contract, unit, property, "ACTIVE", 1);
        sender.send(first);
        await().atMost(WAIT).until(() -> exists(contract));
        // Sửa tay để phân biệt "xử lý lại" với "không làm gì".
        jdbc.update("update contract_copy set status = 'SỬA TAY' where contract_id = ?", contract);
        sender.send(first); // cùng eventId
        awaitDrained();
        assertThat(storedStatus(contract)).isEqualTo("SỬA TAY");
        assertThat(jdbc.queryForObject("select count(*) from processed_event where event_id = ? and consumer = ?",
                Long.class, first.eventId(), QUEUE)).isEqualTo(1L);
    }

    @Test
    void contractForUnknownUnitIsStillCopied() {
        UUID contract = UUID.randomUUID(), unit = UUID.randomUUID(), property = UUID.randomUUID();
        assertThat(jdbc.queryForObject("select count(*) from unit where id = ?", Long.class, unit)).isZero();
        sender.send(sender.contract(contract, unit, property, "ACTIVE", 0));
        await().atMost(WAIT).until(() -> exists(contract));
        assertThat(storedStatus(contract)).isEqualTo("ACTIVE");
    }

    @Test
    void activeContractOnInactiveUnitWarnsAndCounts(CapturedOutput output) throws Exception {
        UUID property = createProperty();
        UUID unit = createUnit(property);
        call("/v1/units/" + unit + "/deactivate", null, 200);
        double before = counter();

        UUID contract = UUID.randomUUID();
        sender.send(sender.contract(contract, unit, property, "ACTIVE", 1));
        await().atMost(WAIT).until(() -> exists(contract));

        assertThat(counter()).isEqualTo(before + 1);
        // Ghi bản sao, không tự đảo việc ngừng dùng.
        assertThat(storedStatus(contract)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select active from unit where id = ?", Boolean.class, unit)).isFalse();
        List<String> lines = output.getAll().lines().filter(line -> line.contains(contract.toString())).toList();
        assertThat(lines).singleElement().satisfies(line -> assertThat(line).contains("WARN")
                .contains(unit.toString()).doesNotContain(EventSender.TENANT_NAME).doesNotContain("0900000000"));

        // Hợp đồng không ở trạng thái có hiệu lực trên phòng đã ngừng: không cảnh báo, không đếm.
        UUID draft = UUID.randomUUID();
        sender.send(sender.contract(draft, unit, property, "DRAFT", 0));
        await().atMost(WAIT).until(() -> exists(draft));
        assertThat(counter()).isEqualTo(before + 1);
        assertThat(output.getAll()).doesNotContain(draft.toString());
    }

    @Test
    void brokenMessageGoesToDlq(CapturedOutput output) {
        String messageId = sender.sendRaw(RoutingKeys.CONTRACT_UPSERTED, "đây không phải JSON {");
        UUID contract = UUID.randomUUID();
        sender.send(sender.contract(contract, UUID.randomUUID(), UUID.randomUUID(), "ACTIVE", 0));
        await().atMost(WAIT).until(() -> exists(contract));
        await().atMost(WAIT).until(() -> messageCount(DLQ) == 1);
        assertThat(messageCount(QUEUE)).isZero();
        List<String> lines = output.getAll().lines()
                .filter(line -> line.contains("Không đọc được tin trên property.contract-copy (messageId=" + messageId))
                .toList();
        assertThat(lines).hasSize(3);
        assertThat(output.getAll()).doesNotContain("'đây'").doesNotContain("đây không phải");
    }

    // --- hỗ trợ ---

    private String call(String path, String body, int expected) throws Exception {
        var request = post(path).with(TestJwt.withRoles("ADMIN"));
        if (body != null) {
            request = request.contentType(APPLICATION_JSON).content(body);
        }
        return mvc.perform(request).andExpect(status().is(expected)).andReturn().getResponse().getContentAsString();
    }

    private UUID createProperty() throws Exception {
        UUID owner = UUID.fromString(JsonPath.read(
                call("/v1/owners", "{\"name\":\"Chủ A\",\"kind\":\"SELF\"}", 201), "$.id"));
        return UUID.fromString(JsonPath.read(call("/v1/properties", "{\"ownerId\":\"" + owner
                + "\",\"name\":\"Tòa Bình Minh\",\"kind\":\"APARTMENT_BUILDING\"}", 201), "$.id"));
    }

    private UUID createUnit(UUID property) throws Exception {
        return UUID.fromString(JsonPath.read(call("/v1/properties/" + property + "/units",
                "{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\",\"listedRentVnd\":5000000}", 201),
                "$.id"));
    }

    /** Gửi một hợp đồng chốt rồi chờ nó được ghi: luồng nhận chạy tuần tự nên mọi tin gửi trước đã xong. */
    private void awaitDrained() {
        UUID sentinel = UUID.randomUUID();
        sender.send(sender.contract(sentinel, UUID.randomUUID(), UUID.randomUUID(), "DRAFT", 0));
        await().atMost(WAIT).until(() -> exists(sentinel));
    }

    private double counter() {
        Counter counter = meters.find(COUNTER).counter();
        return counter == null ? 0 : counter.count();
    }

    private boolean exists(UUID contract) {
        return jdbc.queryForObject("select count(*) from contract_copy where contract_id = ?", Long.class, contract) > 0;
    }

    private String storedStatus(UUID contract) {
        var values = jdbc.queryForList("select status from contract_copy where contract_id = ?", String.class, contract);
        return values.isEmpty() ? null : values.get(0);
    }

    private long version(UUID contract) {
        var values = jdbc.queryForList("select version from contract_copy where contract_id = ?", Long.class, contract);
        return values.isEmpty() ? -1 : values.get(0);
    }

    private long messageCount(String queueName) {
        QueueInformation info = amqpAdmin.getQueueInfo(queueName);
        return info == null ? -1 : info.getMessageCount();
    }
}
