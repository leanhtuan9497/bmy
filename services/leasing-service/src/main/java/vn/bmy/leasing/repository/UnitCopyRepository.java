package vn.bmy.leasing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import tools.jackson.core.type.TypeReference;
import vn.bmy.common.security.CurrentUser;
import vn.bmy.events.EventJson;
import vn.bmy.events.property.UnitUpserted;
import vn.bmy.leasing.dto.UnitCopyResponse;

@Repository
public class UnitCopyRepository {

    private static final TypeReference<List<UnitCopyResponse.Item>> ITEMS = new TypeReference<>() { };

    private final JdbcTemplate jdbc;

    public UnitCopyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Như {@link OwnerCopyRepository#upsert}. So với {@code unit_copy.version}, không với số của đồ đạc: quy tắc theo
     * cặp (đối tượng, loại sự kiện).
     *
     * @return {@code true} nếu đã ghi; {@code false} nếu tin cũ hơn bản đang giữ
     */
    public boolean upsert(UnitUpserted unit, long version) {
        return jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, now(), ?, now(), ?)
                on conflict (id) do update set property_id = excluded.property_id, owner_id = excluded.owner_id,
                    code = excluded.code, name = excluded.name, kind = excluded.kind,
                    listed_rent_vnd = excluded.listed_rent_vnd, active = excluded.active,
                    version = excluded.version, updated_at = now(), updated_by = excluded.updated_by
                where unit_copy.version <= excluded.version""",
                unit.unitId(), unit.propertyId(), unit.ownerId(), unit.code(), unit.name(), unit.kind(),
                unit.listedRentVnd(), unit.active(), version, CurrentUser.SYSTEM, CurrentUser.SYSTEM) > 0;
    }

    /**
     * Nối trái bản sao cơ sở, chủ nhà và đồ đạc: cha chưa về thì tên là null, đồ đạc chưa về thì {@code items} rỗng.
     * Chưa có bản sao phòng thì rỗng, kể cả khi đồ đạc đã về.
     */
    public Optional<UnitCopyResponse> findById(UUID id) {
        return jdbc.query("""
                select u.id, u.property_id, p.name as property_name, u.owner_id, o.name as owner_name,
                       u.code, u.name, u.kind, u.listed_rent_vnd, u.active, i.items::text as items
                from unit_copy u
                left join property_copy p on p.id = u.property_id
                left join owner_copy o on o.id = u.owner_id
                left join unit_items_copy i on i.unit_id = u.id
                where u.id = ?""",
                (rs, n) -> new UnitCopyResponse(rs.getObject("id", UUID.class),
                        rs.getObject("property_id", UUID.class), rs.getString("property_name"),
                        rs.getObject("owner_id", UUID.class), rs.getString("owner_name"), rs.getString("code"),
                        rs.getString("name"), rs.getString("kind"), rs.getLong("listed_rent_vnd"),
                        rs.getBoolean("active"), items(rs.getString("items"))), id)
                .stream().findFirst();
    }

    private static List<UnitCopyResponse.Item> items(String json) {
        return json == null ? List.of() : EventJson.mapper().readValue(json, ITEMS);
    }
}
