package vn.bmy.leasing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverKind;

public interface HandoverRepository extends JpaRepository<Handover, UUID> {

    /** Mọi biên bản và phụ lục của hợp đồng, theo thứ tự lập. */
    List<Handover> findByContractIdOrderByCreatedAtAscIdAsc(UUID contractId);

    Optional<Handover> findByContractIdAndKindAndParentIdIsNull(UUID contractId, HandoverKind kind);

    boolean existsByContractIdAndKindAndParentIdIsNull(UUID contractId, HandoverKind kind);

    /**
     * Tải và khóa dòng biên bản ({@code select ... for update}) tới hết giao dịch. Dùng khi báo tệp xong và khi xóa tệp
     * (sau khi đã khóa dòng tệp), để một biên bản vừa khóa không nhận hay mất tệp.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Handover h where h.id = :id")
    Optional<Handover> findForUpdate(@Param("id") UUID id);
}
