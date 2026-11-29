package vn.bmy.leasing.entity;

import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/**
 * Bốn cột của một {@link PaymentSchedule} ({@code schedule_kind, due_day, rent_timing, issue_day}). Dùng chung cho
 * lịch mặc định của cơ sở và lịch của hợp đồng: thực thể nào có lịch thì {@code @Embedded} lớp này.
 */
@Embeddable
public class PaymentScheduleColumns {

    @Enumerated(EnumType.STRING)
    @Column(name = "schedule_kind", nullable = false)
    private ScheduleKind kind;

    @Column(name = "due_day")
    private Integer dueDay;

    @Enumerated(EnumType.STRING)
    @Column(name = "rent_timing", nullable = false)
    private RentTiming timing;

    @Column(name = "issue_day", nullable = false)
    private int issueDay;

    protected PaymentScheduleColumns() {
    }

    public PaymentScheduleColumns(PaymentSchedule schedule) {
        set(schedule);
    }

    public PaymentSchedule toSchedule() {
        return new PaymentSchedule(kind, dueDay, timing, issueDay);
    }

    /** Ghi lịch mới; trả {@code true} nếu khác lịch đang giữ. */
    public boolean set(PaymentSchedule schedule) {
        boolean changed = kind == null || !toSchedule().equals(schedule);
        this.kind = schedule.kind();
        this.dueDay = schedule.dueDay();
        this.timing = schedule.timing();
        this.issueDay = schedule.issueDay();
        return changed;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof PaymentScheduleColumns other && Objects.equals(toSchedule(), other.toSchedule());
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, dueDay, timing, issueDay);
    }
}
