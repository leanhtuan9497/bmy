package vn.bmy.leasing.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;

public interface ReceivableRepository extends JpaRepository<Receivable, UUID> {

    /**
     * Ghi trạng thái hóa đơn Tài chính báo bằng một câu lệnh có điều kiện, không nạp rồi lưu thực thể (một lần tính lại
     * đang chạy có thể ghi dòng này). Chỉ ghi khi {@code calcNo} không vượt {@code calc_no} hiện hành và cặp
     * ({@code calcNo}, {@code aggregateVersion}) không nhỏ hơn cặp đang lưu, so theo thứ tự từ điển (Q-37, R4): số cũ
     * không đè số mới; cùng {@code calcNo} thì phiên bản hóa đơn cao hơn thắng; trùng cả hai thì ghi lại cùng giá trị.
     *
     * @return số dòng đã ghi; 0 nếu không có khoản phải thu đó, {@code calcNo} vượt hiện hành hoặc sự kiện cũ hơn
     */
    @Modifying
    @Query(value = """
            update receivable
               set invoice_status = :status, issued_calc_no = :calcNo, invoice_version = :version
             where id = :id and :calcNo <= calc_no
               and (issued_calc_no is null or (:calcNo, :version) >= (issued_calc_no, invoice_version))""",
            nativeQuery = true)
    int recordInvoiceStatus(@Param("id") UUID id, @Param("calcNo") int calcNo, @Param("version") long version,
            @Param("status") String status);

    /** {@code calc_no} hiện hành của khoản phải thu; rỗng nếu không có. */
    @Query(value = "select calc_no from receivable where id = :id", nativeQuery = true)
    Optional<Integer> currentCalcNo(@Param("id") UUID id);

    /** Bản tính loại {@code kind} không có kỳ (hóa đơn đầu, quyết toán) của hợp đồng; tối đa một (Q-06). */
    Optional<Receivable> findByContractIdAndKindAndPeriodIdIsNull(UUID contractId, ReceivableKind kind);

    /** Hợp đồng đã có bản tính loại {@code kind} nào chưa (ví dụ {@code PERIOD}: khóa lần đọc nhận phòng). */
    boolean existsByContractIdAndKind(UUID contractId, ReceivableKind kind);

    /** T của hợp đồng: ngày cuối cùng đã tính tiền thuê ({@code period_to} lớn nhất của dòng {@code RENT}); null nếu chưa có. */
    @Query("select max(l.periodTo) from ReceivableLine l where l.contractId = :contractId and l.type = 'RENT'")
    LocalDate rentCalculatedThrough(@Param("contractId") UUID contractId);

    /**
     * Kỳ (dạng {@code 2026-11}) của bản tính {@code PERIOD} mới nhất của hợp đồng; null nếu chưa có. Điện nước và khoản
     * phát sinh của các kỳ đến kỳ này đã lên hóa đơn: mỗi bản tính kỳ N gom mọi lần đọc và khoản phát sinh của các kỳ
     * từ sau kỳ này đến N.
     */
    @Query("""
            select max(p.periodMonth) from Receivable r, BillingPeriod p
            where p.id = r.periodId and r.contractId = :contractId
              and r.kind = vn.bmy.leasing.entity.ReceivableKind.PERIOD""")
    String lastPeriodBilled(@Param("contractId") UUID contractId);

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
