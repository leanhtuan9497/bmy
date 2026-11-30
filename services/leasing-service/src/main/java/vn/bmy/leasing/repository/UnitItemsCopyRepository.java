package vn.bmy.leasing.repository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.security.CurrentUser;
import vn.bmy.events.EventJson;
import vn.bmy.events.property.UnitItemsReplaced;

@Repository
public class UnitItemsCopyRepository {

    private final JdbcTemplate jdbc;

    public UnitItemsCopyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Đồ đạc của phòng theo bản sao đang giữ; rỗng nếu phòng chưa có bản sao đồ đạc. */
    public List<UnitItemsReplaced.Item> find(UUID unitId) {
        List<String> rows = jdbc.queryForList("select items::text from unit_items_copy where unit_id = ?",
                String.class, unitId);
        List<UnitItemsReplaced.Item> items = new ArrayList<>();
        if (rows.isEmpty()) {
            return items;
        }
        for (JsonNode node : EventJson.mapper().readTree(rows.get(0))) {
            JsonNode condition = node.get("condition");
            items.add(new UnitItemsReplaced.Item(node.get("name").asString(), node.get("quantity").asInt(),
                    condition == null || condition.isNull() ? null : condition.asString()));
        }
        return items;
    }

    /**
     * Thay toàn bộ đồ đạc của phòng nếu {@code version} không nhỏ hơn số đang giữ trong {@code unit_items_copy}
     * (bằng thì ghi đè). Chỉ so với số của chính bảng này, không với {@code unit_copy.version}: quy tắc theo cặp
     * (đối tượng, loại sự kiện). Danh sách rỗng được ghi như mọi danh sách khác. Không đòi bản sao phòng đã có.
     *
     * @return {@code true} nếu đã ghi; {@code false} nếu tin cũ hơn bản đang giữ
     */
    public boolean upsert(UnitItemsReplaced items, long version) {
        String json = EventJson.mapper().writeValueAsString(items.items());
        return jdbc.update("""
                insert into unit_items_copy (unit_id, items, version, created_at, created_by, updated_at, updated_by)
                values (?, ?::jsonb, ?, now(), ?, now(), ?)
                on conflict (unit_id) do update set items = excluded.items, version = excluded.version,
                    updated_at = now(), updated_by = excluded.updated_by
                where unit_items_copy.version <= excluded.version""",
                items.unitId(), json, version, CurrentUser.SYSTEM, CurrentUser.SYSTEM) > 0;
    }
}
