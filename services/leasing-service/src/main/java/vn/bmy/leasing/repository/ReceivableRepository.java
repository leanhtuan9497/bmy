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
import vn.bmy.leasing.entity.ReceivableLine;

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

    /**
     * Hợp đồng đã có bản tính nào chưa, mọi loại, kể cả bản đã hủy (sửa, hủy số dư mở đầu; kế hoạch 2e, việc 4). Gọi
     * dưới khóa cơ sở: chốt kỳ tạo bản tính khi giữ khóa đó.
     */
    boolean existsByContractId(UUID contractId);

    /** Hợp đồng đã có bản tính loại {@code kind} chưa (quyết toán đã chốt: có bản tính {@code SETTLEMENT}). */
    boolean existsByContractIdAndKind(UUID contractId, ReceivableKind kind);

    /** Bản tính loại {@code kind} không có kỳ (hóa đơn đầu, quyết toán) của hợp đồng; tối đa một (Q-06). */
    Optional<Receivable> findByContractIdAndKindAndPeriodIdIsNull(UUID contractId, ReceivableKind kind);

    /**
     * T của hợp đồng (Q-12, Q-31): ngày cuối cùng tiền thuê đã được thu, là ngày lớn hơn giữa {@code period_to} lớn
     * nhất của dòng {@code RENT} và mốc "tiền thuê đã trả đến" của số dư mở đầu đang hiệu lực (hợp đồng nhập, kế hoạch
     * 2e việc 3); null nếu chưa có cả hai. Nơi duy nhất tính T: chốt kỳ, tính lại, rút ngắn, quyết toán đều gọi hàm này.
     */
    default LocalDate rentCalculatedThrough(UUID contractId) {
        LocalDate lines = maxRentLineTo(contractId);
        LocalDate opening = openingRentPaidThrough(contractId).orElse(null);
        if (lines == null) {
            return opening;
        }
        return opening != null && opening.isAfter(lines) ? opening : lines;
    }

    /** {@code period_to} lớn nhất của dòng {@code RENT} của hợp đồng; null nếu chưa có. Dùng qua {@link #rentCalculatedThrough}. */
    @Query("select max(l.periodTo) from ReceivableLine l where l.contractId = :contractId and l.type = 'RENT'")
    LocalDate maxRentLineTo(@Param("contractId") UUID contractId);

    /**
     * Mốc "tiền thuê đã trả đến" của số dư mở đầu {@code ACTIVE} của hợp đồng (tiền thuê đã trả ngoài hệ thống, Q-31);
     * rỗng nếu hợp đồng không phải hợp đồng nhập hoặc số dư đã hủy.
     */
    @Query("""
            select o.rentPaidThrough from OpeningBalance o
            where o.contractId = :contractId and o.status = vn.bmy.leasing.entity.OpeningBalanceStatus.ACTIVE""")
    Optional<LocalDate> openingRentPaidThrough(@Param("contractId") UUID contractId);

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

    /** Một bản tính đã khóa để tính lại: đã phát hành hay chưa, đọc dưới khóa. */
    interface LockedState {
        UUID getId();
        boolean getIssued();
    }

    /**
     * Khóa mọi bản tính của hợp đồng ({@code select ... for update}, theo mã: thứ tự khóa cố định) và đọc "đã phát
     * hành" (Q-35: hóa đơn {@code ISSUED} của đúng {@code calc_no} hiện hành) ngay dưới khóa, bằng câu lệnh gốc: các
     * cột hóa đơn do bên nghe sự kiện ghi bằng SQL, thực thể đã nạp trước có thể mang giá trị cũ. Bên nghe chờ khóa
     * này nên không ghi xen vào giữa lúc tính lại.
     */
    @Query(value = """
            select id, coalesce(invoice_status = 'ISSUED' and issued_calc_no = calc_no, false) as issued
              from receivable where contract_id = :contractId order by id for update""", nativeQuery = true)
    List<LockedState> lockOfContract(@Param("contractId") UUID contractId);

    /**
     * Mã các bản tính của hợp đồng theo thứ tự thời gian: hóa đơn đầu, rồi bản tính kỳ theo kỳ, rồi quyết toán.
     */
    @Query(value = """
            select r.id from receivable r left join billing_period p on p.id = r.period_id
             where r.contract_id = :contractId
             order by case r.kind when 'FIRST' then 0 when 'PERIOD' then 1 else 2 end, p.period_month, r.id""",
            nativeQuery = true)
    List<UUID> idsInOrder(@Param("contractId") UUID contractId);

    /** Hợp đồng của bản tính; rỗng nếu không có bản tính đó. */
    @Query("select r.contractId from Receivable r where r.id = :id")
    Optional<UUID> findContractId(@Param("id") UUID id);

    /** Hợp đồng có bản tính ở đúng kỳ này chưa (kỳ bị bỏ vì rỗng thì không, Q-51). */
    boolean existsByContractIdAndPeriodId(UUID contractId, UUID periodId);

    /**
     * Kỳ của bản tính {@code PERIOD} mới nhất của hợp đồng trước kỳ {@code periodMonth}, kể cả bản đã hủy (bản đã hủy
     * vẫn giữ khoảng kỳ của nó, chỉ là rỗng); null nếu không có. Bản tính kỳ N phủ các kỳ (kỳ này, N].
     */
    @Query("""
            select max(p.periodMonth) from Receivable r, BillingPeriod p
            where p.id = r.periodId and r.contractId = :contractId
              and r.kind = vn.bmy.leasing.entity.ReceivableKind.PERIOD and p.periodMonth < :periodMonth""")
    String lastPeriodBilledBefore(@Param("contractId") UUID contractId, @Param("periodMonth") String periodMonth);

    /**
     * Bản tính {@code PERIOD} phủ kỳ {@code periodMonth} của hợp đồng: bản có kỳ nhỏ nhất không trước
     * {@code periodMonth} (điện nước và khoản phát sinh của một kỳ lên bản tính kỳ đầu tiên từ kỳ đó trở đi); rỗng
     * nếu chưa có (sẽ lên bản tính của lần chốt kỳ sau).
     */
    @Query(value = """
            select r.id from receivable r join billing_period p on p.id = r.period_id
             where r.contract_id = :contractId and r.kind = 'PERIOD' and p.period_month >= :periodMonth
             order by p.period_month limit 1""", nativeQuery = true)
    Optional<UUID> findCovering(@Param("contractId") UUID contractId, @Param("periodMonth") String periodMonth);

    /** Bản tính của một kỳ. */
    List<Receivable> findByPeriodId(UUID periodId);

    /**
     * Dòng {@code RENT} của hợp đồng có ngày cuối sau {@code date}, theo ngày đầu: những ngày đã tính tiền thuê sau
     * ngày ra (gợi ý hoàn của quyết toán, Q-24, phán quyết R5).
     */
    @Query("""
            select l from ReceivableLine l
            where l.contractId = :contractId and l.type = 'RENT' and l.periodTo > :date
            order by l.periodFrom""")
    List<ReceivableLine> findRentLinesEndingAfter(@Param("contractId") UUID contractId,
            @Param("date") LocalDate date);

    /**
     * Số bản tính {@code PERIOD} của hợp đồng chưa hủy mà lần tính hiện hành chưa phát hành (Q-29, Q-35), đọc bằng
     * câu lệnh gốc như {@link #lockOfContract} (các cột hóa đơn do bên nghe sự kiện ghi bằng SQL).
     */
    @Query(value = """
            select count(*) from receivable
             where contract_id = :contractId and kind = 'PERIOD' and not voided
               and not coalesce(invoice_status = 'ISSUED' and issued_calc_no = calc_no, false)""", nativeQuery = true)
    long countUnissuedPeriodReceivables(@Param("contractId") UUID contractId);

    /**
     * Kỳ (dạng {@code 2026-11}) của các bản tính {@code PERIOD} của hợp đồng đang bị đánh dấu cần tính lại, theo kỳ
     * (cảnh báo {@code PERIOD_RECEIVABLE_NEEDS_RECALC} của xem trước quyết toán, phán quyết R11). Câu lệnh gốc như
     * {@link #countUnissuedPeriodReceivables}.
     */
    @Query(value = """
            select p.period_month from receivable r join billing_period p on p.id = r.period_id
             where r.contract_id = :contractId and r.kind = 'PERIOD' and r.needs_recalc
             order by p.period_month""", nativeQuery = true)
    List<String> periodMonthsNeedingRecalc(@Param("contractId") UUID contractId);
}
