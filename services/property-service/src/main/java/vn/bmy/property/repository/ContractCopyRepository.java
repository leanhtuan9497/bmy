package vn.bmy.property.repository;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import vn.bmy.common.security.CurrentUser;
import vn.bmy.events.leasing.ContractUpserted;

/** Bản sao tối thiểu của hợp đồng (bảng {@code contract_copy}, Q-47). */
@Repository
public class ContractCopyRepository {

    /** Trạng thái tính là "đang có hợp đồng": có hiệu lực, hoặc đã báo kết thúc. */
    private static final String RUNNING = "('ACTIVE', 'NOTICE_GIVEN')";

    private final JdbcTemplate jdbc;

    public ContractCopyRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Ghi hoặc thay bản sao trong một câu lệnh. Cùng số phiên bản thì ghi đè (phát lại); số nhỏ hơn bản đang giữ thì
     * không ghi.
     *
     * @return {@code true} nếu đã ghi; {@code false} nếu tin cũ hơn bản đang giữ
     */
    public boolean upsert(ContractUpserted contract, long version) {
        return jdbc.update("""
                insert into contract_copy (contract_id, unit_id, property_id, status, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, now(), ?, now(), ?)
                on conflict (contract_id) do update set unit_id = excluded.unit_id,
                    property_id = excluded.property_id, status = excluded.status, version = excluded.version,
                    updated_at = now(), updated_by = excluded.updated_by
                where contract_copy.version <= excluded.version""",
                contract.contractId(), contract.unitId(), contract.propertyId(), contract.status(), version,
                CurrentUser.SYSTEM, CurrentUser.SYSTEM) > 0;
    }

    /** Phòng có hợp đồng ở trạng thái có hiệu lực hoặc đã báo kết thúc. */
    public boolean existsRunningOnUnit(UUID unitId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists (select 1 from contract_copy where unit_id = ? and status in " + RUNNING + ")",
                Boolean.class, unitId));
    }

    /** Một phòng bất kỳ của cơ sở (kể cả phòng đã ngừng dùng) có hợp đồng như {@link #existsRunningOnUnit}. */
    public boolean existsRunningOnProperty(UUID propertyId) {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "select exists (select 1 from contract_copy where property_id = ? and status in " + RUNNING + ")",
                Boolean.class, propertyId));
    }
}
