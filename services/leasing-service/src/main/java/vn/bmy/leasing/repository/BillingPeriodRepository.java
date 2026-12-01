package vn.bmy.leasing.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.PeriodStatus;

public interface BillingPeriodRepository extends JpaRepository<BillingPeriod, UUID> {

    /** Mã kỳ (dạng {@code 2026-11}) của các kỳ có trạng thái {@code status} của một cơ sở. */
    @Query("select b.periodMonth from BillingPeriod b where b.propertyId = :propertyId and b.status = :status")
    List<String> findPeriodMonths(@Param("propertyId") UUID propertyId, @Param("status") PeriodStatus status);

    /** Tháng (dạng {@code 2026-11}) của kỳ mới nhất của cơ sở, mọi trạng thái; null nếu chưa có kỳ nào. */
    @Query("select max(b.periodMonth) from BillingPeriod b where b.propertyId = :propertyId")
    String latestPeriodMonth(@Param("propertyId") UUID propertyId);

    /**
     * Ngày đọc của kỳ {@code OPEN} sớm nhất của cơ sở có ngày đọc không trước {@code from} (kỳ mà hợp đồng bắt đầu từ
     * {@code from} phải đọc); rỗng nếu không có. Chỉ đọc cột, không nạp thực thể kỳ.
     */
    @Query("""
            select b.readingDate from BillingPeriod b
            where b.propertyId = :propertyId and b.status = vn.bmy.leasing.entity.PeriodStatus.OPEN
              and b.readingDate >= :from
            order by b.periodMonth limit 1""")
    Optional<LocalDate> earliestOpenReadingDateFrom(@Param("propertyId") UUID propertyId,
            @Param("from") LocalDate from);

    /** Kỳ {@code periodMonth} (dạng {@code 2026-11}) của cơ sở. */
    Optional<BillingPeriod> findByPropertyIdAndPeriodMonth(UUID propertyId, String periodMonth);

    /** Kỳ mới nhất của cơ sở (mã kỳ dạng {@code yyyy-MM} nên thứ tự chữ là thứ tự tháng). */
    Optional<BillingPeriod> findFirstByPropertyIdOrderByPeriodMonthDesc(UUID propertyId);

    /**
     * Mã của kỳ có trạng thái {@code status} mới nhất của cơ sở (khoản phát sinh gắn vào kỳ {@code OPEN} mới nhất).
     * Chỉ trả mã, không nạp thực thể: thực thể phải được nạp lần đầu dưới khóa ({@link #findForShare}), nếu không
     * Hibernate trả lại bản đã nạp từ trước với trạng thái cũ.
     */
    @Query("select b.id from BillingPeriod b where b.propertyId = :propertyId and b.status = :status "
            + "order by b.periodMonth desc limit 1")
    Optional<UUID> findLatestIdByStatus(@Param("propertyId") UUID propertyId, @Param("status") PeriodStatus status);

    Page<BillingPeriod> findByPropertyIdOrderByPeriodMonthDesc(UUID propertyId, Pageable pageable);

    /** Cơ sở của kỳ, không nạp thực thể (chốt kỳ lấy khóa cơ sở trước rồi mới nạp kỳ dưới khóa). */
    @Query("select b.propertyId from BillingPeriod b where b.id = :id")
    Optional<UUID> findPropertyId(@Param("id") UUID id);

    /**
     * Tải kỳ và khóa ghi dòng kỳ ({@code for update}) tới hết giao dịch: chốt kỳ chờ các lần nhập chỉ số và thêm khoản
     * phát sinh đang giữ khóa chia sẻ, và chúng chờ chốt kỳ xong. Phải là lần nạp đầu của kỳ trong giao dịch.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BillingPeriod b where b.id = :id")
    Optional<BillingPeriod> findForUpdate(@Param("id") UUID id);

    /**
     * Tải kỳ và giữ khóa chia sẻ ({@code for share}) tới hết giao dịch: nhập chỉ số giữ khóa này, nên chốt kỳ (ghi
     * dòng kỳ) chờ các lần nhập đang chạy xong, và lần nhập đến sau thấy kỳ đã chốt.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select b from BillingPeriod b where b.id = :id")
    Optional<BillingPeriod> findForShare(@Param("id") UUID id);

    /**
     * Khóa ghi mọi dòng kỳ <b>đang mở</b> của cơ sở ({@code for no key update}, như {@code findForUpdate}), theo
     * {@code period_month} tăng dần (cùng thứ tự các đường nhập chỉ số lấy khóa chia sẻ trên nhiều kỳ); chỉ trả mã, không
     * nạp thực thể. Chốt quyết toán gọi sau khóa cơ sở (kế hoạch 2d, việc 7, vòng sửa 1): chờ mọi lần ghi đang giữ khóa
     * chia sẻ của kỳ mở (nhập chỉ số, khoản phát sinh) xác nhận xong, và chặn lần ghi mới tới khi chốt xong.
     */
    @Query(value = """
            select id from billing_period where property_id = :propertyId and status = 'OPEN'
             order by period_month, id for no key update""", nativeQuery = true)
    List<UUID> lockOpenOfProperty(@Param("propertyId") UUID propertyId);
}
