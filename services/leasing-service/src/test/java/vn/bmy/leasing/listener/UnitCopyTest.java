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
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.amqp.core.QueueInformation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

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

@AutoConfigureMockMvc
class UnitCopyTest extends IntegrationTestBase {

    private static final String QUEUE = "leasing.property-copy";
    private static final String DLQ = QUEUE + ".dlq";
    private static final Duration WAIT = Duration.ofSeconds(15);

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
    void unitBeforePropertyAndOwnerIsKeptAndJoinedLater() throws Exception {
        UUID owner = UUID.randomUUID(), property = UUID.randomUUID(), unit = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.UNIT_UPSERTED, unit, 0,
                new UnitUpserted(unit, property, owner, "P.101", "Phòng 101", "ROOM", 5_500_000L, true)));
        await().atMost(WAIT).until(() -> exists("unit_copy", unit));
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("P.101"))
                .andExpect(jsonPath("$.propertyName").doesNotExist())   // null
                .andExpect(jsonPath("$.ownerName").doesNotExist())
                .andExpect(jsonPath("$.listedRentVnd").value(5500000));
        sender.send(propertyEvent(property, owner, "Tòa Bình Minh", 0));
        sender.send(ownerEvent(owner, "Chủ nhà Ánh Dương", 0));
        await().atMost(WAIT).until(() -> exists("owner_copy", owner) && exists("property_copy", property));
        // Không gửi lại sự kiện phòng: tên cha có nhờ nối trái lúc đọc.
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.propertyName").value("Tòa Bình Minh"))
                .andExpect(jsonPath("$.ownerName").value("Chủ nhà Ánh Dương"))
                .andExpect(jsonPath("$.propertyId").value(property.toString()))
                .andExpect(jsonPath("$.ownerId").value(owner.toString()))
                .andExpect(jsonPath("$.name").value("Phòng 101"))
                .andExpect(jsonPath("$.kind").value("ROOM"))
                .andExpect(jsonPath("$.active").value(true))
                .andExpect(jsonPath("$.items").isEmpty());
        assertThat(version("unit_copy", "id", unit)).isZero();
    }

    @Test
    void unitUpsertedV2BeforeItemsV1KeepsBoth() throws Exception {
        UUID unit = UUID.randomUUID();
        sender.send(unitEvent(unit, 2, 6_000_000L, true));
        sender.send(itemsEvent(unit, 1, List.of(
                new UnitItemsReplaced.Item("Giường đôi", 1, "Mới"),
                new UnitItemsReplaced.Item("Ghế gỗ", 2, null))));
        awaitDrained();
        assertThat(version("unit_copy", "id", unit)).isEqualTo(2);
        assertThat(version("unit_items_copy", "unit_id", unit)).isEqualTo(1);
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listedRentVnd").value(6000000))
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].name").value("Giường đôi"))
                .andExpect(jsonPath("$.items[0].quantity").value(1))
                .andExpect(jsonPath("$.items[0].condition").value("Mới"))
                .andExpect(jsonPath("$.items[1].name").value("Ghế gỗ"))
                .andExpect(jsonPath("$.items[1].quantity").value(2))
                .andExpect(jsonPath("$.items[1].condition").doesNotExist());
    }

    @Test
    void olderItemsAreIgnored() {
        UUID unit = UUID.randomUUID();
        sender.send(itemsEvent(unit, 3, List.of(new UnitItemsReplaced.Item("Tủ lạnh", 1, "Tốt"))));
        sender.send(itemsEvent(unit, 1, List.of(
                new UnitItemsReplaced.Item("A", 1, null),
                new UnitItemsReplaced.Item("B", 1, null),
                new UnitItemsReplaced.Item("C", 1, null))));
        awaitDrained();
        assertThat(version("unit_items_copy", "unit_id", unit)).isEqualTo(3);
        JsonNode items = storedItems(unit);
        assertThat(items.size()).isEqualTo(1);
        assertThat(items.get(0).get("name").asString()).isEqualTo("Tủ lạnh");
    }

    /** Mỗi loại chỉ so với số của chính nó: số của loại kia lớn hay nhỏ hơn đều không ảnh hưởng. */
    @Test
    void olderEventOfEachTypeIsIgnoredIndependentlyOfTheOtherType() {
        UUID unit = UUID.randomUUID();
        sender.send(unitEvent(unit, 4, 7_000_000L, true));
        sender.send(itemsEvent(unit, 1, List.of(
                new UnitItemsReplaced.Item("Giường đôi", 1, "Mới"),
                new UnitItemsReplaced.Item("Ghế gỗ", 2, null))));            // 1 < 4 của phòng: vẫn ghi
        sender.send(itemsEvent(unit, 0, List.of(new UnitItemsReplaced.Item("Cũ", 9, null)))); // 0 < 1: bỏ
        sender.send(unitEvent(unit, 3, 1_000_000L, false));                 // 3 > 1 của đồ đạc nhưng < 4: bỏ
        awaitDrained();
        assertThat(version("unit_copy", "id", unit)).isEqualTo(4);
        assertThat(jdbc.queryForObject("select listed_rent_vnd from unit_copy where id = ?", Long.class, unit))
                .isEqualTo(7_000_000L);
        assertThat(jdbc.queryForObject("select active from unit_copy where id = ?", Boolean.class, unit)).isTrue();
        assertThat(version("unit_items_copy", "unit_id", unit)).isEqualTo(1);
        JsonNode items = storedItems(unit);
        assertThat(items.size()).isEqualTo(2);
        assertThat(items.get(0).get("name").asString()).isEqualTo("Giường đôi");
    }

    @Test
    void emptyItemsListClearsItems() throws Exception {
        UUID unit = UUID.randomUUID();
        sender.send(unitEvent(unit, 0, 5_000_000L, true));
        sender.send(itemsEvent(unit, 1, List.of(
                new UnitItemsReplaced.Item("Giường đôi", 1, "Mới"),
                new UnitItemsReplaced.Item("Ghế gỗ", 2, null))));
        sender.send(itemsEvent(unit, 2, List.of()));
        awaitDrained();
        // Danh sách rỗng được ghi (không bị bỏ qua): dòng còn, phiên bản 2, items là mảng rỗng.
        assertThat(version("unit_items_copy", "unit_id", unit)).isEqualTo(2);
        JsonNode items = storedItems(unit);
        assertThat(items.isArray()).isTrue();
        assertThat(items.size()).isZero();
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").isArray())
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void itemsBeforeUnitAreKept() throws Exception {
        UUID unit = UUID.randomUUID();
        sender.send(itemsEvent(unit, 1, List.of(
                new UnitItemsReplaced.Item("Giường đôi", 1, "Mới"),
                new UnitItemsReplaced.Item("Ghế gỗ", 2, null))));
        await().atMost(WAIT).until(() -> version("unit_items_copy", "unit_id", unit) == 1);
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"))
                .andExpect(jsonPath("$.detail").value("Chưa có phòng này trong dữ liệu Cho thuê"));
        sender.send(unitEvent(unit, 0, 5_000_000L, true));
        await().atMost(WAIT).until(() -> exists("unit_copy", unit));
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].name").value("Giường đôi"))
                .andExpect(jsonPath("$.items[1].name").value("Ghế gỗ"));
    }

    @Test
    void deactivatedUnitIsStillReadable() throws Exception {
        UUID unit = UUID.randomUUID();
        sender.send(unitEvent(unit, 3, 5_000_000L, false));
        await().atMost(WAIT).until(() -> exists("unit_copy", unit));
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    @Test
    void itemsWithoutListGoToDlq() {
        UUID unit = UUID.randomUUID();
        String body = """
                {"eventId":"%s","type":"%s","version":1,"occurredAt":"2026-11-29T00:00:00Z",
                 "aggregateId":"%s","aggregateVersion":1,"payload":{"unitId":"%s","items":null}}
                """.formatted(UUID.randomUUID(), RoutingKeys.UNIT_ITEMS_REPLACED, unit, unit);
        sender.sendRaw(RoutingKeys.UNIT_ITEMS_REPLACED, body);
        await().atMost(WAIT).until(() -> messageCount(DLQ) == 1);
        assertThat(version("unit_items_copy", "unit_id", unit)).isEqualTo(-1);
    }

    @Test
    void ownerViewerCannotReadUnit() throws Exception {
        mvc.perform(get("/v1/units/" + UUID.randomUUID()).with(TestJwt.withRoles("OWNER_VIEWER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    private EventEnvelope<UnitUpserted> unitEvent(UUID unit, long version, long rent, boolean active) {
        return sender.envelope(RoutingKeys.UNIT_UPSERTED, unit, version,
                new UnitUpserted(unit, UUID.randomUUID(), UUID.randomUUID(), "P.101", "Phòng 101", "ROOM", rent, active));
    }

    private EventEnvelope<UnitItemsReplaced> itemsEvent(UUID unit, long version, List<UnitItemsReplaced.Item> items) {
        return sender.envelope(RoutingKeys.UNIT_ITEMS_REPLACED, unit, version, new UnitItemsReplaced(unit, items));
    }

    private EventEnvelope<PropertyUpserted> propertyEvent(UUID property, UUID owner, String name, long version) {
        return sender.envelope(RoutingKeys.PROPERTY_UPSERTED, property, version,
                new PropertyUpserted(property, owner, name, "APARTMENT_BUILDING", null, true));
    }

    private EventEnvelope<OwnerUpserted> ownerEvent(UUID owner, String name, long version) {
        return sender.envelope(RoutingKeys.OWNER_UPSERTED, owner, version, new OwnerUpserted(owner, name, "SELF", true));
    }

    /** Gửi sự kiện chốt (chủ nhà khác) rồi chờ nó được ghi: luồng nhận chạy tuần tự nên mọi tin gửi trước đã xong. */
    private void awaitDrained() {
        UUID sentinel = UUID.randomUUID();
        sender.send(ownerEvent(sentinel, "Chốt", 0));
        await().atMost(WAIT).until(() -> exists("owner_copy", sentinel));
    }

    private boolean exists(String table, UUID id) {
        return jdbc.queryForObject("select count(*) from " + table + " where id = ?", Long.class, id) > 0;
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
}
