package vn.bmy.leasing.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;

public interface ReceivableRepository extends JpaRepository<Receivable, UUID> {

    /** Bản tính loại {@code kind} không có kỳ (hóa đơn đầu, quyết toán) của hợp đồng; tối đa một (Q-06). */
    Optional<Receivable> findByContractIdAndKindAndPeriodIdIsNull(UUID contractId, ReceivableKind kind);

    /** Hợp đồng đã có bản tính loại {@code kind} nào chưa (ví dụ {@code PERIOD}: khóa lần đọc nhận phòng). */
    boolean existsByContractIdAndKind(UUID contractId, ReceivableKind kind);

    /** T của hợp đồng: ngày cuối cùng đã tính tiền thuê ({@code period_to} lớn nhất của dòng {@code RENT}); null nếu chưa có. */
    @Query("select max(l.periodTo) from ReceivableLine l where l.contractId = :contractId and l.type = 'RENT'")
    LocalDate rentCalculatedThrough(@Param("contractId") UUID contractId);

    /** Bản tính của hợp đồng có dòng {@code RENT} kết thúc từ ngày {@code from} trở đi (Q-20), theo ngày phát hành. */
    @Query("""
            select r from Receivable r
            where r.contractId = :contractId
              and exists (select l from ReceivableLine l
                          where l.receivable = r and l.type = 'RENT' and l.periodTo >= :from)
            order by r.issueDate, r.id""")
    List<Receivable> findWithRentEndingOnOrAfter(@Param("contractId") UUID contractId,
            @Param("from") LocalDate from);
}
