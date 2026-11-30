package vn.bmy.leasing.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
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

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.events.property.PropertyUpserted;
import vn.bmy.leasing.EventSender;

@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class OwnerPropertyCopyTest extends IntegrationTestBase {

    private static final String QUEUE = "leasing.property-copy";
    private static final String DLQ = QUEUE + ".dlq";

    @Autowired EventSender sender;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AmqpAdmin amqpAdmin;

    @BeforeEach
    void clearCopies() {
        jdbc.update("delete from unit_items_copy");
        jdbc.update("delete from unit_copy");
        jdbc.update("delete from property_copy");
        jdbc.update("delete from owner_copy");
        amqpAdmin.purgeQueue(QUEUE, false);
        amqpAdmin.purgeQueue(DLQ, false);
    }

    @Test
    void ownerEventCreatesCopyWithVietnameseName() throws Exception {
        UUID id = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.OWNER_UPSERTED, id, 0, new OwnerUpserted(id, "Chủ nhà Ánh Dương", "SELF", true)));
        await().atMost(Duration.ofSeconds(10)).until(() -> exists("owner_copy", id));
        mvc.perform(get("/v1/owners/" + id).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Chủ nhà Ánh Dương"))
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void newerOwnerVersionReplacesCopy() {
        UUID id = UUID.randomUUID();
        sender.send(owner(id, 0, "A"));
        sender.send(owner(id, 1, "B"));
        await().atMost(Duration.ofSeconds(10)).until(() -> ownerVersion(id) == 1);
        assertThat(ownerName(id)).isEqualTo("B");
    }

    @Test
    void olderOwnerVersionIsIgnored() {
        UUID id = UUID.randomUUID();
        sender.send(owner(id, 1, "B"));
        sender.send(owner(id, 0, "A"));
        awaitQueueProcessed();
        assertThat(ownerName(id)).isEqualTo("B");
        assertThat(ownerVersion(id)).isEqualTo(1);
    }

    @Test
    void sameVersionOverwrites() {
        UUID id = UUID.randomUUID();
        sender.send(owner(id, 1, "B"));
        // Chờ bản đầu được ghi rồi mới gửi bản sau: không dựa vào thứ tự giao của hai tin cùng phiên bản.
        await().atMost(Duration.ofSeconds(10)).until(() -> "B".equals(ownerName(id)));
        sender.send(owner(id, 1, "B2"));
        await().atMost(Duration.ofSeconds(10)).until(() -> "B2".equals(ownerName(id)));
        assertThat(ownerVersion(id)).isEqualTo(1);
    }

    @Test
    void duplicateEventIsProcessedOnce() {
        UUID id = UUID.randomUUID();
        var first = owner(id, 1, "B");
        sender.send(first);
        await().atMost(Duration.ofSeconds(10)).until(() -> exists("owner_copy", id));
        // Sửa tay để phân biệt "xử lý lại" với "không làm gì": chỉ một lần xử lý thật thì dòng giữ nguyên.
        jdbc.update("update owner_copy set name = 'đã sửa tay' where id = ?", id);
        sender.send(first); // cùng eventId
        awaitQueueProcessed();
        assertThat(ownerName(id)).isEqualTo("đã sửa tay");
        assertThat(jdbc.queryForObject("select count(*) from processed_event where event_id = ? and consumer = ?",
                Long.class, first.eventId(), QUEUE)).isEqualTo(1L);
    }

    @Test
    void propertyBeforeOwnerIsStoredAndJoinedLater() throws Exception {
        UUID ownerId = UUID.randomUUID();
        UUID propertyId = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.PROPERTY_UPSERTED, propertyId, 0,
                new PropertyUpserted(propertyId, ownerId, "Villa Hoa Sữa", "VILLA", "1 Đường Thử", true)));
        await().atMost(Duration.ofSeconds(10)).until(() -> exists("property_copy", propertyId));
        mvc.perform(get("/v1/properties/" + propertyId).with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(ownerId.toString()))
                .andExpect(jsonPath("$.ownerName").doesNotExist());

        sender.send(owner(ownerId, 0, "Chủ nhà Hoa Sữa"));
        await().atMost(Duration.ofSeconds(10)).until(() -> exists("owner_copy", ownerId));
        mvc.perform(get("/v1/properties/" + propertyId).with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerName").value("Chủ nhà Hoa Sữa"));
    }

    @Test
    void propertyAddressKeepsVietnamese() throws Exception {
        UUID propertyId = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.PROPERTY_UPSERTED, propertyId, 0,
                new PropertyUpserted(propertyId, UUID.randomUUID(), "Tòa Bến Nghé", "APARTMENT_BUILDING",
                        "12 Đường Thử, Phường Bến Nghé", true)));
        await().atMost(Duration.ofSeconds(10)).until(() -> exists("property_copy", propertyId));
        mvc.perform(get("/v1/properties/" + propertyId).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.address").value("12 Đường Thử, Phường Bến Nghé"))
                .andExpect(jsonPath("$.name").value("Tòa Bến Nghé"));
    }

    @Test
    void unknownTypeIsIgnoredNotDeadLettered(CapturedOutput output) {
        UUID id = UUID.randomUUID();
        String body = """
                {"eventId":"%s","type":"property.owner.renamed.v9","version":1,"occurredAt":"2026-11-29T00:00:00Z",
                 "aggregateId":"%s","aggregateVersion":5,"payload":{"ownerId":"%s","name":"Không được ghi","kind":"SELF","active":true}}
                """.formatted(UUID.randomUUID(), id, id);
        sender.sendRaw(RoutingKeys.OWNER_UPSERTED, body);
        awaitQueueProcessed();
        assertThat(exists("owner_copy", id)).isFalse();
        assertThat(messageCount(DLQ)).isZero();
        assertThat(output.getAll()).contains("Bỏ qua tin loại lạ \"property.owner.renamed.v9\"");
    }

    @Test
    void malformedMessageGoesToDlqAfterThreeAttemptsAndDoesNotBlockNext(CapturedOutput output) {
        String messageId = sender.sendRaw(RoutingKeys.OWNER_UPSERTED, "đây không phải JSON {");
        UUID id = UUID.randomUUID();
        sender.send(owner(id, 0, "Đến sau tin hỏng"));
        await().atMost(Duration.ofSeconds(15)).until(() -> exists("owner_copy", id));
        await().atMost(Duration.ofSeconds(15)).until(() -> messageCount(DLQ) == 1);
        assertThat(messageCount(QUEUE)).isZero();
        // Mỗi lần thử một dòng của listener, gắn với đúng tin này.
        List<String> lines = output.getAll().lines()
                .filter(line -> line.contains("Không đọc được tin trên leasing.property-copy (messageId=" + messageId
                        + ", routingKey=" + RoutingKeys.OWNER_UPSERTED + ")"))
                .toList();
        assertThat(lines).hasSize(3);
        // Dòng log chỉ có tên lớp ngoại lệ, không có mẩu nào của thân tin (thân có thể chứa dữ liệu khách thuê).
        assertThat(lines).allSatisfy(line -> assertThat(line).doesNotContain("đây").doesNotContain("JSON {")
                .matches(".*\\): [\\w.$]+Exception"));
        // Không dòng log nào khác (dòng hết lượt thử của thư viện, error handler của container) chép mảnh thân tin;
        // Jackson chép token đầu vào thông điệp: "Unrecognized token 'đây'".
        assertThat(output.getAll()).doesNotContain("'đây'").doesNotContain("đây không phải");
    }

    @Test
    void databaseFailureGoesToDlqWithoutRowDataInLog(CapturedOutput output) {
        // Thiếu tên cơ sở: lệnh ghi vi phạm NOT NULL, PostgreSQL chép cả dòng (kể cả địa chỉ) vào thông báo lỗi.
        String marker = "DD" + UUID.randomUUID().toString().substring(0, 8);
        UUID propertyId = UUID.randomUUID();
        var event = sender.envelope(RoutingKeys.PROPERTY_UPSERTED, propertyId, 0,
                new PropertyUpserted(propertyId, UUID.randomUUID(), null, "VILLA", marker + " Đường Bí Mật", true));
        sender.send(event);
        await().atMost(Duration.ofSeconds(15)).until(() -> messageCount(DLQ) == 1);
        assertThat(exists("property_copy", propertyId)).isFalse();
        assertThat(output.getAll()).doesNotContain(marker);
        assertThat(output.getAll().lines().filter(line -> line.contains("messageId=" + event.eventId())))
                .anySatisfy(line -> assertThat(line).contains("routingKey=" + RoutingKeys.PROPERTY_UPSERTED)
                        .contains("org.postgresql.util.PSQLException[SQLState=23502"));
    }

    @Test
    void envelopeWithWrongPayloadGoesToDlq() {
        UUID id = UUID.randomUUID();
        String body = """
                {"eventId":"%s","type":"%s","version":1,"occurredAt":"2026-11-29T00:00:00Z",
                 "aggregateId":"%s","aggregateVersion":0,"payload":"không phải đối tượng"}
                """.formatted(UUID.randomUUID(), RoutingKeys.OWNER_UPSERTED, id);
        sender.sendRaw(RoutingKeys.OWNER_UPSERTED, body);
        await().atMost(Duration.ofSeconds(15)).until(() -> messageCount(DLQ) == 1);
        assertThat(exists("owner_copy", id)).isFalse();
    }

    @Test
    void missingCopyIs404() throws Exception {
        mvc.perform(get("/v1/owners/" + UUID.randomUUID()).with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("OWNER_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Chưa có chủ nhà này trong dữ liệu Cho thuê"));
        mvc.perform(get("/v1/properties/" + UUID.randomUUID()).with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Chưa có cơ sở này trong dữ liệu Cho thuê"));
    }

    @Test
    void ownerViewerCannotRead() throws Exception {
        mvc.perform(get("/v1/owners/" + UUID.randomUUID()).with(TestJwt.withRoles("OWNER_VIEWER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private vn.bmy.events.EventEnvelope<OwnerUpserted> owner(UUID id, long version, String name) {
        return sender.envelope(RoutingKeys.OWNER_UPSERTED, id, version, new OwnerUpserted(id, name, "SELF", true));
    }

    /** Gửi một sự kiện chốt (chủ nhà khác) rồi chờ nó có mặt: luồng nhận chạy tuần tự nên mọi tin gửi trước đã xong. */
    private void awaitQueueProcessed() {
        UUID sentinel = UUID.randomUUID();
        sender.send(owner(sentinel, 0, "Chốt"));
        await().atMost(Duration.ofSeconds(15)).until(() -> exists("owner_copy", sentinel));
    }

    private boolean exists(String table, UUID id) {
        return jdbc.queryForObject("select count(*) from " + table + " where id = ?", Long.class, id) > 0;
    }

    private String ownerName(UUID id) {
        var names = jdbc.queryForList("select name from owner_copy where id = ?", String.class, id);
        return names.isEmpty() ? null : names.get(0);
    }

    private long ownerVersion(UUID id) {
        var versions = jdbc.queryForList("select version from owner_copy where id = ?", Long.class, id);
        return versions.isEmpty() ? -1 : versions.get(0);
    }

    private long messageCount(String queueName) {
        QueueInformation info = amqpAdmin.getQueueInfo(queueName);
        return info == null ? -1 : info.getMessageCount();
    }
}
