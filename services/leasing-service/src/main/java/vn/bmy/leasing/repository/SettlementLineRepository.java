package vn.bmy.leasing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.SettlementLine;

public interface SettlementLineRepository extends JpaRepository<SettlementLine, UUID> {

    /** Dòng nhập tay của hợp đồng theo thứ tự nhập. */
    List<SettlementLine> findByContractIdOrderByPositionAsc(UUID contractId);

    /** Vị trí lớn nhất đang dùng của hợp đồng; -1 nếu chưa có dòng nào. Gọi dưới khóa dòng hợp đồng. */
    @Query("select coalesce(max(l.position), -1) from SettlementLine l where l.contractId = :contractId")
    int maxPosition(@Param("contractId") UUID contractId);

    /** Hợp đồng của dòng, đọc giá trị (không nạp thực thể, để khóa hợp đồng trước). */
    @Query("select l.contractId from SettlementLine l where l.id = :id")
    Optional<UUID> findContractId(@Param("id") UUID id);

    /** Xóa mọi dòng nhập tay của hợp đồng (hủy báo trả, phán quyết R7); gọi dưới khóa dòng hợp đồng. */
    @Modifying(flushAutomatically = true, clearAutomatically = false)
    @Query("delete from SettlementLine l where l.contractId = :contractId")
    int deleteByContractId(@Param("contractId") UUID contractId);
}
