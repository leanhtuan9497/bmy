package vn.bmy.leasing.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.ReadingKind;

public interface MeterReadingRepository extends JpaRepository<MeterReading, UUID> {

    /** Lần đọc gần nhất của đồng hồ: ngày đọc mới nhất, cùng ngày thì ghi sau cùng. */
    Optional<MeterReading> findFirstByMeterIdOrderByReadingDateDescCreatedAtDescIdDesc(UUID meterId);

    Optional<MeterReading> findByMeterIdAndContractIdAndKind(UUID meterId, UUID contractId, ReadingKind kind);

    List<MeterReading> findByContractIdAndKind(UUID contractId, ReadingKind kind);

    /**
     * Lần đọc kỳ gần nhất (kỳ mới nhất) của hợp đồng trên đồng hồ này; gọi với {@code Limit.of(1)}. Mốc thấp nhất của
     * lần đọc trả phòng (nếu không có thì lần đọc nhận phòng).
     */
    @Query("""
            select r from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId and r.meterId = :meterId
            order by p.periodMonth desc""")
    List<MeterReading> findLatestPeriodReading(@Param("contractId") UUID contractId, @Param("meterId") UUID meterId,
            Limit limit);

    /** Lần đọc của đồng hồ trong một kỳ (tối đa một: {@code meter_reading_period_uq}). */
    Optional<MeterReading> findByMeterIdAndPeriodId(UUID meterId, UUID periodId);

    List<MeterReading> findByPeriodId(UUID periodId);

    /**
     * Lượng dùng của các lần đọc kỳ trước kỳ {@code periodMonth} của cùng hợp đồng, cùng đồng hồ, có lượng dùng, kỳ
     * mới trước (cảnh báo bất thường, Q-19; gọi với {@code Limit.of(3)}).
     */
    @Query("""
            select r.usage from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId and r.meterId = :meterId and p.periodMonth < :periodMonth
              and r.usage is not null
            order by p.periodMonth desc""")
    List<Long> findEarlierUsages(@Param("contractId") UUID contractId, @Param("meterId") UUID meterId,
            @Param("periodMonth") String periodMonth, Limit limit);

    /**
     * Lần đọc kỳ của hợp đồng ở mọi kỳ, theo kỳ (cũ trước) rồi theo đồng hồ. Đọc thường, không khóa: người gọi khóa
     * từng kỳ ({@link BillingPeriodRepository#findForShare}) theo đúng thứ tự này rồi mới xét trạng thái kỳ.
     */
    @Query("""
            select r from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.contractId = :contractId
            order by p.periodMonth, r.meterId""")
    List<MeterReading> findPeriodReadingsOfContract(@Param("contractId") UUID contractId);

    /**
     * Lần đọc kỳ của hợp đồng ở các kỳ sau kỳ {@code after} đến hết kỳ {@code through} (mã kỳ dạng {@code 2026-11}),
     * theo kỳ (cũ trước) rồi theo đồng hồ: điện nước chưa lên hóa đơn của chốt kỳ.
     */
    @Query("""
            select r from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId and p.periodMonth > :after and p.periodMonth <= :through
            order by p.periodMonth, r.meterId""")
    List<MeterReading> findPeriodReadingsBetween(@Param("contractId") UUID contractId, @Param("after") String after,
            @Param("through") String through);

    /**
     * Lần đọc kỳ của hợp đồng ở các kỳ <b>đã chốt</b> sau kỳ {@code after} (mã kỳ dạng {@code 2026-11}), theo kỳ (cũ
     * trước) rồi theo đồng hồ: điện nước chưa lên hóa đơn của quyết toán (kế hoạch 2d, việc 6).
     */
    @Query("""
            select r from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId and p.periodMonth > :after
              and p.status = vn.bmy.leasing.entity.PeriodStatus.CLOSED
            order by p.periodMonth, r.meterId""")
    List<MeterReading> findClosedPeriodReadingsAfter(@Param("contractId") UUID contractId,
            @Param("after") String after);

    /**
     * Lần đọc kỳ mới nhất (kỳ mới nhất) của hợp đồng trên đồng hồ này trong các kỳ <b>đã chốt</b>; gọi với
     * {@code Limit.of(1)}. Mốc đầu của đoạn cuối trong quyết toán.
     */
    @Query("""
            select r from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId and r.meterId = :meterId
              and p.status = vn.bmy.leasing.entity.PeriodStatus.CLOSED
            order by p.periodMonth desc""")
    List<MeterReading> findLatestClosedPeriodReading(@Param("contractId") UUID contractId,
            @Param("meterId") UUID meterId, Limit limit);

    /**
     * Kỳ (dạng {@code 2026-12}) của các kỳ <b>đang mở</b> có lần đọc của hợp đồng, bất kể ngày đọc, theo kỳ (điều kiện
     * chặn {@code OPEN_PERIOD_HAS_READING} của quyết toán; đợt sửa sau rà soát toàn nhánh 2d: lần đọc sau ngày ra cũng
     * chặn, vì khi kỳ đó chốt, tính lại quyết toán sẽ đếm nó).
     */
    @Query("""
            select distinct p.periodMonth from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId
              and p.status = vn.bmy.leasing.entity.PeriodStatus.OPEN
            order by p.periodMonth""")
    List<String> findOpenPeriodMonthsWithReading(@Param("contractId") UUID contractId);

    /**
     * Kỳ (dạng {@code 2026-12}) của lần đọc kỳ kế tiếp sau kỳ {@code periodMonth} của cùng hợp đồng trên cùng đồng hồ:
     * lần đọc lấy chỉ số kỳ {@code periodMonth} làm mốc. Chỉ đọc giá trị, không nạp thực thể kỳ.
     */
    @Query("""
            select min(p.periodMonth) from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId and r.meterId = :meterId and p.periodMonth > :periodMonth""")
    Optional<String> nextPeriodMonth(@Param("contractId") UUID contractId, @Param("meterId") UUID meterId,
            @Param("periodMonth") String periodMonth);

    /**
     * Ngày đọc sớm nhất trong các lần đọc kỳ của hợp đồng (mọi kỳ, mở hay đã chốt); rỗng nếu chưa có. Lần đọc nhận
     * phòng không được dời sang sau ngày này (chỉ số mở đầu của hợp đồng nhập, rà soát việc 3 của 2e, m1).
     */
    @Query("""
            select min(r.readingDate) from MeterReading r
            where r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD and r.contractId = :contractId""")
    Optional<LocalDate> earliestPeriodReadingDate(@Param("contractId") UUID contractId);

    /**
     * Kỳ của lần đọc kỳ đầu tiên của hợp đồng trên mỗi đồng hồ trong {@code meterIds} (không rỗng): các lần đọc lấy lần
     * đọc nhận phòng làm mốc (Q-55). Chỉ đọc giá trị, không nạp thực thể kỳ.
     */
    @Query("""
            select min(p.periodMonth) from MeterReading r, BillingPeriod p
            where p.id = r.periodId and r.kind = vn.bmy.leasing.entity.ReadingKind.PERIOD
              and r.contractId = :contractId and r.meterId in :meterIds
            group by r.meterId""")
    List<String> firstPeriodMonthsOfMeters(@Param("contractId") UUID contractId,
            @Param("meterIds") Collection<UUID> meterIds);

    /**
     * Kỳ (dạng {@code 2026-11}) của lần đọc kỳ mới nhất trong các kỳ đã chốt của hợp đồng, trên mỗi đồng hồ có lần đọc
     * trả phòng của hợp đồng: mốc đầu của các đoạn cuối trong quyết toán (kế hoạch 2d, việc 7, vòng sửa 1). Sửa lần đọc
     * ở các kỳ này đổi quyết toán.
     */
    @Query(value = """
            select max(p.period_month) from meter_reading r join billing_period p on p.id = r.period_id
             where r.kind = 'PERIOD' and r.contract_id = :contractId and p.status = 'CLOSED'
               and r.meter_id in (select o.meter_id from meter_reading o
                                   where o.contract_id = :contractId and o.kind = 'MOVE_OUT')
             group by r.meter_id""", nativeQuery = true)
    List<String> finalSegmentBaselineMonths(@Param("contractId") UUID contractId);

    /** Kỳ và hợp đồng của một lần đọc, đọc giá trị (không nạp thực thể, để lần nạp đầu là lần nạp dưới khóa). */
    interface ReadingRef {
        UUID getPeriodId();
        UUID getContractId();
    }

    @Query("select r.periodId as periodId, r.contractId as contractId from MeterReading r where r.id = :id")
    Optional<ReadingRef> findRef(@Param("id") UUID id);

    /** Ảnh hiện tại của lần đọc, đọc giá trị (không nạp thực thể); rỗng khi không có lần đọc hoặc chưa có ảnh. */
    @Query("select r.photoFileId from MeterReading r where r.id = :id and r.photoFileId is not null")
    Optional<UUID> findPhotoFileId(@Param("id") UUID id);

    /** Tải và khóa dòng lần đọc ({@code select ... for update}) tới hết giao dịch. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MeterReading r where r.id = :id")
    Optional<MeterReading> findForUpdate(@Param("id") UUID id);
}
