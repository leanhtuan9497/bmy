package vn.bmy.leasing.listener;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.amqp.rabbit.core.RabbitAdmin;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import io.micrometer.core.instrument.MeterRegistry;
import tools.jackson.databind.JsonNode;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.events.property.PropertyUpserted;
import vn.bmy.events.property.UnitItemsReplaced;
import vn.bmy.events.property.UnitUpserted;
import vn.bmy.leasing.EventSender;

/**
 * Test đầu cuối của bên nhận bản sao trên broker và database thật: hai bảo đảm của thư viện ("sự kiện gửi lại chỉ
 * xử lý một lần", "sai thứ tự giữ bản mới") kiểm trên {@link PropertyCopyListener}, cùng các lối hỏng: phát lại cũ
 * hơn bản sao, phát lại bằng bản sao, mất hàng đợi lúc dịch vụ dừng, tin hỏng.
 *
 * <p>"Dịch vụ khởi động lại" mô hình bằng cách dừng rồi chạy lại mọi listener container qua
 * {@link RabbitListenerEndpointRegistry}, không dừng container PostgreSQL/RabbitMQ dùng chung của cả lượt test. Mọi
 * trạng thái chống trùng nằm trong database ({@code processed_event}), không trong bộ nhớ, nên lần giao sau khi chạy
 * lại thấy đúng những gì một tiến trình mới thấy. Khi khởi động thật, {@link RabbitAdmin} khai lại mọi hàng đợi và liên
 * kết lúc mở kết nối; test gọi đúng phương thức đó ({@link RabbitAdmin#initialize()}).
 */
@AutoConfigureMockMvc
class CopyEndToEndTest extends IntegrationTestBase {

    private static final String QUEUE = "leasing.property-copy";
    private static final String DLQ = QUEUE + ".dlq";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired EventSender sender;
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired AmqpAdmin amqpAdmin;
    @Autowired RabbitAdmin rabbitAdmin;
    @Autowired MeterRegistry meters;
    @Autowired RabbitListenerEndpointRegistry listeners;

    @BeforeEach
    void clearCopies() {
        jdbc.update("delete from unit_items_copy");
        jdbc.update("delete from unit_copy");
        jdbc.update("delete from property_copy");
        jdbc.update("delete from owner_copy");
        amqpAdmin.purgeQueue(QUEUE, false);
        amqpAdmin.purgeQueue(DLQ, false);
    }

    /**
     * Ngữ cảnh dùng chung với các lớp test khác: test hỏng giữa chừng không được để lại hàng đợi đã xóa hay listener
     * đã dừng.
     */
    @AfterEach
    void restoreQueuesAndListeners() {
        // Khai lại lỗi thì vẫn bật lại listener: context dùng chung cho các lớp test sau.
        try {
            rabbitAdmin.initialize();
        } finally {
            if (!listeners.isRunning()) {
                listeners.start();
            }
        }
    }

    @Test
    void sameEventDeliveredAgainAfterRestartIsIgnored() {
        UUID owner = UUID.randomUUID();
        var event = sender.envelope(RoutingKeys.OWNER_UPSERTED, owner, 0, new OwnerUpserted(owner, "Chủ A", "SELF", true));
        sender.send(event);
        await().atMost(WAIT).until(() -> "Chủ A".equals(ownerName(owner)));
        // Sửa tay để phân biệt "xử lý lại" với "không làm gì".
        jdbc.update("update owner_copy set name = 'đã đánh dấu' where id = ?", owner);
        listeners.stop();
        listeners.start();                             // như dịch vụ khởi động lại
        sender.send(event);                            // cùng eventId: tiến trình đẩy gửi lại sau sự cố
        awaitDrained();
        assertThat(ownerName(owner)).isEqualTo("đã đánh dấu");
        assertThat(jdbc.queryForObject("select count(*) from processed_event where event_id = ?", Long.class,
                event.eventId())).isEqualTo(1);
    }

    @Test
    void outOfOrderUpdatesKeepNewest() {
        UUID owner = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.OWNER_UPSERTED, owner, 2, new OwnerUpserted(owner, "Mới", "SELF", true)));
        sender.send(sender.envelope(RoutingKeys.OWNER_UPSERTED, owner, 1, new OwnerUpserted(owner, "Cũ", "SELF", true)));
        awaitDrained();
        assertThat(ownerName(owner)).isEqualTo("Mới");
        assertThat(version("owner_copy", "id", owner)).isEqualTo(2);
    }

    @Test
    void republishOlderThanCopyKeepsCopy() throws Exception {
        var current = UnitState.create(3, 7_000_000L, List.of(new UnitItemsReplaced.Item("Giường đôi", 1, "Mới")));
        republish(current);
        awaitDrained();
        assertThat(version("unit_copy", "id", current.unit)).isEqualTo(3);
        // Ảnh chụp cũ hơn (v2): phát lại bằng eventId mới, như một lần phát lại đọc trước khi phòng được sửa lần cuối.
        var older = current.withUnit(2, 6_000_000L, List.of(new UnitItemsReplaced.Item("Ghế gỗ", 4, null)));
        republish(older);
        awaitDrained();
        assertThat(jdbc.queryForObject("select listed_rent_vnd from unit_copy where id = ?", Long.class, current.unit))
                .isEqualTo(7_000_000L);
        assertThat(version("unit_copy", "id", current.unit)).isEqualTo(3);
        assertThat(version("unit_items_copy", "unit_id", current.unit)).isEqualTo(3);
        assertThat(storedItems(current.unit).get(0).get("name").asString()).isEqualTo("Giường đôi");
        mvc.perform(get("/v1/units/" + current.unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listedRentVnd").value(7000000))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].name").value("Giường đôi"));
        assertThat(messageCount(DLQ)).isZero();
    }

    @Test
    void republishEqualToCopyIsHarmless() throws Exception {
        var current = UnitState.create(3, 7_000_000L, List.of(
                new UnitItemsReplaced.Item("Giường đôi", 1, "Mới"),
                new UnitItemsReplaced.Item("Ghế gỗ", 2, null)));
        republish(current);
        awaitDrained();
        String before = unitJson(current.unit);
        republish(current);                            // cùng số phiên bản, cùng nội dung, eventId mới
        awaitDrained();
        assertThat(EventJson.mapper().readTree(unitJson(current.unit)))
                .isEqualTo(EventJson.mapper().readTree(before));
        assertThat(version("owner_copy", "id", current.owner)).isEqualTo(current.ownerVersion);
        assertThat(version("property_copy", "id", current.property)).isEqualTo(current.propertyVersion);
        assertThat(version("unit_copy", "id", current.unit)).isEqualTo(3);
        assertThat(version("unit_items_copy", "unit_id", current.unit)).isEqualTo(3);
        assertThat(messageCount(DLQ)).isZero();
        assertThat(messageCount(QUEUE)).isZero();
    }

    @Test
    void queueDeletedWhileDownIsRecoveredByRepublish() throws Exception {
        var x = UnitState.create(0, 5_500_000L, List.of());
        listeners.stop();                              // dịch vụ dừng
        amqpAdmin.deleteQueue(QUEUE);                  // ai đó xóa hàng đợi (hay broker mất dữ liệu) lúc dịch vụ dừng
        assertThat(amqpAdmin.getQueueInfo(QUEUE)).isNull();
        sender.send(unitEvent(x));                     // không hàng đợi nào nhận: tin mất
        rabbitAdmin.initialize();                      // như dịch vụ khởi động lại: khai lại hàng đợi và liên kết
        listeners.start();
        assertThat(amqpAdmin.getQueueInfo(QUEUE)).isNotNull();
        awaitDrained();
        mvc.perform(get("/v1/units/" + x.unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"));
        republish(x);                                  // như POST /v1/admin/republish của property-service
        await().atMost(WAIT).until(() -> exists("unit_copy", x.unit) && exists("unit_items_copy", x.unit, "unit_id"));
        mvc.perform(get("/v1/units/" + x.unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listedRentVnd").value(5500000))
                .andExpect(jsonPath("$.propertyName").value("Tòa Bình Minh"))
                .andExpect(jsonPath("$.ownerName").value("Chủ nhà Ánh Dương"))
                .andExpect(jsonPath("$.items").isEmpty());
        assertThat(messageCount(DLQ)).isZero();
    }

    @Test
    void poisonMessageGoesToDlqAndNextEventIsApplied() {
        assertThat(dlqDepth()).isZero();
        sender.sendRaw(RoutingKeys.OWNER_UPSERTED, "{không phải json");
        UUID owner = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.OWNER_UPSERTED, owner, 0, new OwnerUpserted(owner, "Sau tin hỏng", "SELF", true)));
        await().atMost(WAIT).until(() -> exists("owner_copy", owner));
        assertThat(ownerName(owner)).isEqualTo("Sau tin hỏng");
        await().atMost(WAIT).until(() -> messageCount(DLQ) == 1);
        await().atMost(WAIT).until(() -> dlqDepth() == 1.0);
        assertThat(messageCount(QUEUE)).isZero();
    }

    /** Trạng thái hiện tại của một phòng cùng chủ nhà và cơ sở của nó, như đang lưu ở property-service. */
    private record UnitState(UUID owner, long ownerVersion, UUID property, long propertyVersion, UUID unit,
            long unitVersion, long rent, List<UnitItemsReplaced.Item> items) {

        static UnitState create(long unitVersion, long rent, List<UnitItemsReplaced.Item> items) {
            return new UnitState(UUID.randomUUID(), 1, UUID.randomUUID(), 2, UUID.randomUUID(), unitVersion, rent, items);
        }

        UnitState withUnit(long newVersion, long newRent, List<UnitItemsReplaced.Item> newItems) {
            return new UnitState(owner, ownerVersion, property, propertyVersion, unit, newVersion, newRent, newItems);
        }
    }

    /**
     * Gửi trạng thái hiện tại với số phiên bản đang lưu, mỗi sự kiện một eventId mới, theo đúng thứ tự của
     * {@code RepublishService} của property-service: chủ nhà, cơ sở, phòng, đồ đạc (đồ đạc mang số của phòng).
     */
    private void republish(UnitState s) {
        sender.send(sender.envelope(RoutingKeys.OWNER_UPSERTED, s.owner, s.ownerVersion,
                new OwnerUpserted(s.owner, "Chủ nhà Ánh Dương", "SELF", true)));
        sender.send(sender.envelope(RoutingKeys.PROPERTY_UPSERTED, s.property, s.propertyVersion,
                new PropertyUpserted(s.property, s.owner, "Tòa Bình Minh", "APARTMENT_BUILDING", "12 Đường Thử", true)));
        sender.send(unitEvent(s));
        sender.send(sender.envelope(RoutingKeys.UNIT_ITEMS_REPLACED, s.unit, s.unitVersion,
                new UnitItemsReplaced(s.unit, s.items)));
    }

    private EventEnvelope<UnitUpserted> unitEvent(UnitState s) {
        return sender.envelope(RoutingKeys.UNIT_UPSERTED, s.unit, s.unitVersion,
                new UnitUpserted(s.unit, s.property, s.owner, "P.101", "Phòng 101", "ROOM", s.rent, true));
    }

    /** Gửi sự kiện chốt (chủ nhà khác) rồi chờ nó được ghi: luồng nhận chạy tuần tự nên mọi tin gửi trước đã xong. */
    private void awaitDrained() {
        UUID sentinel = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.OWNER_UPSERTED, sentinel, 0, new OwnerUpserted(sentinel, "Chốt", "SELF", true)));
        await().atMost(WAIT).until(() -> exists("owner_copy", sentinel));
    }

    private String unitJson(UUID unit) throws Exception {
        return mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private boolean exists(String table, UUID id) {
        return exists(table, id, "id");
    }

    private boolean exists(String table, UUID id, String keyColumn) {
        return jdbc.queryForObject("select count(*) from " + table + " where " + keyColumn + " = ?", Long.class, id) > 0;
    }

    private String ownerName(UUID id) {
        var names = jdbc.queryForList("select name from owner_copy where id = ?", String.class, id);
        return names.isEmpty() ? null : names.get(0);
    }

    private long version(String table, String keyColumn, UUID id) {
        var versions = jdbc.queryForList("select version from " + table + " where " + keyColumn + " = ?", Long.class, id);
        return versions.isEmpty() ? -1 : versions.get(0);
    }

    private JsonNode storedItems(UUID unit) {
        String json = jdbc.queryForObject("select items::text from unit_items_copy where unit_id = ?", String.class, unit);
        return EventJson.mapper().readTree(json);
    }

    private long messageCount(String queueName) {
        QueueInformation info = amqpAdmin.getQueueInfo(queueName);
        return info == null ? -1 : info.getMessageCount();
    }

    private double dlqDepth() {
        return meters.get("bmy.consumer.dlq.depth").tag("queue", DLQ).gauge().value();
    }
}
