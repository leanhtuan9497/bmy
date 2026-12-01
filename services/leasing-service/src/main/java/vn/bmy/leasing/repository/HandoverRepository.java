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
import vn.bmy.leasing.entity.HandoverStatus;

public interface HandoverRepository extends JpaRepository<Handover, UUID> {

    /** Mọi biên bản và phụ lục của hợp đồng, theo thứ tự lập. */
    List<Handover> findByContractIdOrderByCreatedAtAscIdAsc(UUID contractId);

    Optional<Handover> findByContractIdAndKindAndParentIdIsNull(UUID contractId, HandoverKind kind);

    boolean existsByContractIdAndKindAndParentIdIsNull(UUID contractId, HandoverKind kind);

    /**
     * Trạng thái của biên bản chính loại {@code kind} của hợp đồng, đọc giá trị (không nạp thực thể, không khóa): hủy
     * báo trả giữ dòng hợp đồng và không được khóa biên bản (thứ tự chung là biên bản rồi hợp đồng).
     */
    @Query("select h.status from Handover h where h.contractId = :contractId and h.kind = :kind and h.parentId is null")
    Optional<HandoverStatus> findMainStatus(@Param("contractId") UUID contractId, @Param("kind") HandoverKind kind);

    /**
     * Mã mọi biên bản (cả phụ lục) của hợp đồng theo mã, đọc giá trị (không nạp thực thể): hủy hợp đồng nhập khóa từng
     * dòng theo thứ tự này trước khi khóa dòng hợp đồng (thứ tự chung biên bản → hợp đồng).
     */
    @Query("select h.id from Handover h where h.contractId = :contractId order by h.id")
    List<UUID> findIdsByContractId(@Param("contractId") UUID contractId);

    /** Hợp đồng của biên bản chứa hạng mục {@code itemId}, đọc giá trị; rỗng nếu không có hạng mục đó. */
    @Query("select i.handover.contractId from HandoverItem i where i.id = :itemId")
    Optional<UUID> findContractIdOfItem(@Param("itemId") UUID itemId);

    /**
     * Tải và khóa dòng biên bản ({@code select ... for update}) tới hết giao dịch. Dùng khi báo tệp xong và khi xóa tệp
     * (sau khi đã khóa dòng tệp), để một biên bản vừa khóa không nhận hay mất tệp.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from Handover h where h.id = :id")
    Optional<Handover> findForUpdate(@Param("id") UUID id);
}
