package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.RentTiming;
import vn.bmy.leasing.entity.ScheduleKind;

/**
 * Tháng tiền thuê, hạn đóng, ngày phát hành và kỳ của một hợp đồng theo lịch đóng tiền (Q-01…Q-04).
 */
public final class RentCalendar {

    private final PaymentSchedule schedule;
    private final LocalDate contractStart;

    public RentCalendar(PaymentSchedule schedule, LocalDate contractStart) {
        this.schedule = Objects.requireNonNull(schedule, "schedule");
        this.contractStart = Objects.requireNonNull(contractStart, "contractStart");
    }

    /**
     * Tháng tiền thuê chứa ngày {@code d}. FIXED_DAY: tháng dương lịch. START_DAY: tháng thứ k là
     * {@code start.plusMonths(k)} … {@code start.plusMonths(k + 1) − 1}, luôn tính từ ngày bắt đầu gốc (Q-03).
     */
    public RentMonth monthContaining(LocalDate d) {
        int k = Math.toIntExact(ChronoUnit.MONTHS.between(YearMonth.from(contractStart), YearMonth.from(d)));
        if (schedule.kind() == ScheduleKind.START_DAY) {
            while (contractStart.plusMonths(k).isAfter(d)) {
                k--;
            }
            while (!contractStart.plusMonths(k + 1L).isAfter(d)) {
                k++;
            }
        }
        return monthAt(k);
    }

    public RentMonth next(RentMonth m) {
        return monthAt(m.index() + 1);
    }

    /**
     * Q-04 bước 1. PREPAID: hạn đóng đầu tiên không trước {@code m.from}. POSTPAID: hạn đóng đầu tiên sau
     * {@code m.to}. Với START_DAY, hạn đóng là ngày đầu của mỗi tháng tiền thuê.
     */
    public LocalDate dueDateFor(RentMonth m) {
        boolean prepaid = schedule.timing() == RentTiming.PREPAID;
        if (schedule.kind() == ScheduleKind.START_DAY) {
            return prepaid ? m.from() : next(m).from();
        }
        if (prepaid) {
            LocalDate due = fixedDueIn(YearMonth.from(m.from()));
            return due.isBefore(m.from()) ? fixedDueIn(YearMonth.from(m.from()).plusMonths(1)) : due;
        }
        LocalDate due = fixedDueIn(YearMonth.from(m.to()));
        return due.isAfter(m.to()) ? due : fixedDueIn(YearMonth.from(m.to()).plusMonths(1));
    }

    /** Q-02: ngày gần nhất mang số {@code issueDay}, không sau hạn đóng. */
    public LocalDate issueDateFor(LocalDate dueDate) {
        LocalDate sameMonth = dueDate.withDayOfMonth(schedule.issueDay());
        return sameMonth.isAfter(dueDate) ? sameMonth.minusMonths(1) : sameMonth;
    }

    /** Q-04 bước 3: tháng của kỳ có ngày đọc gần nhất không sau ngày phát hành. {@code readingDay} 1–28. */
    public static YearMonth periodMonthFor(LocalDate issueDate, int readingDay) {
        if (readingDay < 1 || readingDay > 28) {
            throw new IllegalArgumentException("Ngày đọc phải từ 1 đến 28: " + readingDay);
        }
        YearMonth month = YearMonth.from(issueDate);
        return issueDate.getDayOfMonth() >= readingDay ? month : month.minusMonths(1);
    }

    private RentMonth monthAt(int k) {
        if (schedule.kind() == ScheduleKind.START_DAY) {
            return new RentMonth(k, contractStart.plusMonths(k), contractStart.plusMonths(k + 1L).minusDays(1));
        }
        YearMonth month = YearMonth.from(contractStart).plusMonths(k);
        return new RentMonth(k, month.atDay(1), month.atEndOfMonth());
    }

    private LocalDate fixedDueIn(YearMonth month) {
        int dueDay = schedule.dueDay();
        return dueDay == PaymentSchedule.END_OF_MONTH ? month.atEndOfMonth() : month.atDay(dueDay);
    }
}
