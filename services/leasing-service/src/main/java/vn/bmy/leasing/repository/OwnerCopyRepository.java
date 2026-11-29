package vn.bmy.leasing.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import vn.bmy.common.security.CurrentUser;
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.leasing.dto.OwnerCopyResponse;

@Repository
public class OwnerCopyRepository {

    private final JdbcTemplate jdbc;

    public OwnerCopyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Ghi bản sao nếu {@code version} không nhỏ hơn số đang giữ (bằng thì ghi đè: phát lại). Một câu lệnh nên hai tin
     * song song không vượt nhau; cùng nghĩa với {@code VersionGuard.isStale}.
     *
     * @return {@code true} nếu đã ghi; {@code false} nếu tin cũ hơn bản đang giữ
     */
    public boolean upsert(OwnerUpserted owner, long version) {
        return jdbc.update("""
                insert into owner_copy (id, name, kind, active, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, now(), ?, now(), ?)
                on conflict (id) do update set name = excluded.name, kind = excluded.kind, active = excluded.active,
                    version = excluded.version, updated_at = now(), updated_by = excluded.updated_by
                where owner_copy.version <= excluded.version""",
                owner.ownerId(), owner.name(), owner.kind(), owner.active(), version,
                CurrentUser.SYSTEM, CurrentUser.SYSTEM) > 0;
    }

    public Optional<OwnerCopyResponse> findById(UUID id) {
        return jdbc.query("select id, name, kind, active from owner_copy where id = ?",
                (rs, n) -> new OwnerCopyResponse(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getString("kind"), rs.getBoolean("active")), id).stream().findFirst();
    }
}
