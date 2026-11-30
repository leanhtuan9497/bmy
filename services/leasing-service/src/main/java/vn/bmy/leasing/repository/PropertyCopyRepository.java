package vn.bmy.leasing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import vn.bmy.common.security.CurrentUser;
import vn.bmy.events.property.PropertyUpserted;
import vn.bmy.leasing.dto.PropertyCopyResponse;

@Repository
public class PropertyCopyRepository {

    private final JdbcTemplate jdbc;

    public PropertyCopyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Như {@link OwnerCopyRepository#upsert}: {@code false} nghĩa là tin cũ hơn bản đang giữ. */
    public boolean upsert(PropertyUpserted property, long version) {
        return jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, ?, ?, now(), ?, now(), ?)
                on conflict (id) do update set owner_id = excluded.owner_id, name = excluded.name,
                    kind = excluded.kind, address = excluded.address, active = excluded.active,
                    version = excluded.version, updated_at = now(), updated_by = excluded.updated_by
                where property_copy.version <= excluded.version""",
                property.propertyId(), property.ownerId(), property.name(), property.kind(), property.address(),
                property.active(), version, CurrentUser.SYSTEM, CurrentUser.SYSTEM) > 0;
    }

    public boolean exists(UUID id) {
        return Boolean.TRUE.equals(jdbc.queryForObject("select exists (select 1 from property_copy where id = ?)",
                Boolean.class, id));
    }

    /**
     * Cơ sở đang dùng có ít nhất một hợp đồng {@code ACTIVE} hoặc {@code NOTICE_GIVEN} (đã báo trả vẫn được đọc đồng
     * hồ và chốt kỳ, Q-22, Q-23), theo mã (việc mở kỳ, Q-10).
     */
    public List<UUID> findActiveWithActiveContracts() {
        return jdbc.queryForList("""
                select p.id from property_copy p
                where p.active and exists (select 1 from contract c where c.property_id = p.id
                                             and c.status in ('ACTIVE', 'NOTICE_GIVEN'))
                order by p.id""", UUID.class);
    }

    /** Nối trái bản sao chủ nhà: chủ nhà chưa về thì {@code ownerName} là null. */
    public Optional<PropertyCopyResponse> findById(UUID id) {
        return jdbc.query("""
                select p.id, p.owner_id, o.name as owner_name, p.name, p.kind, p.address, p.active
                from property_copy p left join owner_copy o on o.id = p.owner_id
                where p.id = ?""",
                (rs, n) -> new PropertyCopyResponse(rs.getObject("id", UUID.class),
                        rs.getObject("owner_id", UUID.class), rs.getString("owner_name"), rs.getString("name"),
                        rs.getString("kind"), rs.getString("address"), rs.getBoolean("active")), id)
                .stream().findFirst();
    }
}
