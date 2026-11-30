package vn.bmy.leasing.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;

/**
 * Kỳ đọc đồng hồ của một cơ sở (Q-04, Q-10), mã kỳ dạng {@code 2026-11}. Mở bằng {@link #open} (kế hoạch 2c, việc
 * 5); chốt ở việc 8. Bộ tính hóa đơn đầu hỏi "kỳ nào đã chốt" (Q-13).
 */
@Entity
@Table(name = "billing_period")
public class BillingPeriod extends Auditable {

    @Id
    private UUID id;

    @Column(name = "property_id", nullable = false, updatable = false)
    private UUID propertyId;

    @Column(name = "period_month", nullable = false, updatable = false)
    private String periodMonth;

    @Column(name = "reading_date", nullable = false)
    private LocalDate readingDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PeriodStatus status;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** Số bản tính tạo lúc chốt (Q-05); {@code null} khi chưa chốt. */
    @Column(name = "receivable_count")
    private Integer receivableCount;

    @Version
    private Long version;

    protected BillingPeriod() {
    }

    /** Kỳ mới, trạng thái {@code OPEN} (8.2 bước 1). */
    public static BillingPeriod open(UUID propertyId, YearMonth month, LocalDate readingDate) {
        BillingPeriod period = new BillingPeriod();
        period.id = UUID.randomUUID();
        period.propertyId = propertyId;
        period.periodMonth = month.toString();
        period.readingDate = readingDate;
        period.status = PeriodStatus.OPEN;
        return period;
    }

    /** Chốt kỳ (8.2 bước 2–3): {@code CLOSED}, lúc chốt, số bản tính đã tạo (Q-05, Q-51: chỉ bản tính có dòng). */
    public void close(Instant at, int receivables) {
        this.status = PeriodStatus.CLOSED;
        this.closedAt = at;
        this.receivableCount = receivables;
    }

    public UUID getId() { return id; }
    public UUID getPropertyId() { return propertyId; }
    public YearMonth getPeriodMonth() { return YearMonth.parse(periodMonth); }
    public LocalDate getReadingDate() { return readingDate; }
    public PeriodStatus getStatus() { return status; }
    public Instant getClosedAt() { return closedAt; }
    public Integer getReceivableCount() { return receivableCount; }
    public Long getVersion() { return version; }
}
