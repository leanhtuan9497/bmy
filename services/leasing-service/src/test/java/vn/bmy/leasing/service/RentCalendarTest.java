package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.bmy.leasing.entity.RentTiming.POSTPAID;
import static vn.bmy.leasing.entity.RentTiming.PREPAID;
import static vn.bmy.leasing.entity.ScheduleKind.FIXED_DAY;
import static vn.bmy.leasing.entity.ScheduleKind.START_DAY;
import static vn.bmy.leasing.service.RentCalendar.periodMonthFor;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import vn.bmy.leasing.entity.PaymentSchedule;

class RentCalendarTest {

    private static LocalDate d(int y, int m, int day) {
        return LocalDate.of(y, m, day);
    }

    @Test
    void defaultScheduleDecemberBelongsToPeriod11() {
        var cal = new RentCalendar(PaymentSchedule.DEFAULT, d(2026, 11, 16));
        var dec = cal.monthContaining(d(2026, 12, 1));
        assertThat(dec.from()).isEqualTo(d(2026, 12, 1));
        assertThat(dec.to()).isEqualTo(d(2026, 12, 31));
        assertThat(cal.dueDateFor(dec)).isEqualTo(d(2026, 12, 5));
        assertThat(cal.issueDateFor(cal.dueDateFor(dec))).isEqualTo(d(2026, 11, 26));
        assertThat(periodMonthFor(d(2026, 11, 26), 25)).isEqualTo(YearMonth.of(2026, 11));
    }

    @Test
    void fixedDayPostpaidNovemberDueFifthDecember() {
        var cal = new RentCalendar(new PaymentSchedule(FIXED_DAY, 5, POSTPAID, 26), d(2026, 10, 1));
        var nov = cal.monthContaining(d(2026, 11, 20));
        assertThat(nov.from()).isEqualTo(d(2026, 11, 1));
        assertThat(nov.to()).isEqualTo(d(2026, 11, 30));
        var due = cal.dueDateFor(nov);
        assertThat(due).isEqualTo(d(2026, 12, 5));
        var issue = cal.issueDateFor(due);
        assertThat(issue).isEqualTo(d(2026, 11, 26));
        assertThat(periodMonthFor(issue, 25)).isEqualTo(YearMonth.of(2026, 11));
    }

    @Test
    void startDay16PrepaidIssueDay7() {
        var cal = new RentCalendar(new PaymentSchedule(START_DAY, null, PREPAID, 7), d(2026, 11, 16));
        var m = cal.monthContaining(d(2026, 12, 20));
        assertThat(m.from()).isEqualTo(d(2026, 12, 16));
        assertThat(m.to()).isEqualTo(d(2027, 1, 15));
        assertThat(m.index()).isEqualTo(1);
        var due = cal.dueDateFor(m);
        assertThat(due).isEqualTo(d(2026, 12, 16));
        var issue = cal.issueDateFor(due);
        assertThat(issue).isEqualTo(d(2026, 12, 7));
        assertThat(periodMonthFor(issue, 25)).isEqualTo(YearMonth.of(2026, 11));
    }

    @Test
    void startDayPostpaidDueIsStartOfNextRentMonth() {
        var cal = new RentCalendar(new PaymentSchedule(START_DAY, null, POSTPAID, 7), d(2026, 11, 16));
        var first = cal.monthContaining(d(2026, 11, 16));
        assertThat(cal.dueDateFor(first)).isEqualTo(d(2026, 12, 16));
    }

    @Test
    void issueDateForDue5March2027Is26February() {
        var cal = new RentCalendar(PaymentSchedule.DEFAULT, d(2026, 11, 16));
        assertThat(cal.issueDateFor(d(2027, 3, 5))).isEqualTo(d(2027, 2, 26));
        // hạn đúng ngày phát hành: phát hành chính ngày đó
        assertThat(cal.issueDateFor(d(2027, 3, 26))).isEqualTo(d(2027, 3, 26));
    }

    @Test
    void startDay31NeverSkipsOrDoublesAMonth() {
        var cal = new RentCalendar(new PaymentSchedule(START_DAY, null, PREPAID, 22), d(2027, 1, 31));
        var m0 = cal.monthContaining(d(2027, 1, 31));
        var m1 = cal.next(m0);
        var m2 = cal.next(m1);
        var m3 = cal.next(m2);
        var m4 = cal.next(m3);
        assertThat(List.of(m0, m1, m2, m3, m4)).containsExactly(
                new RentMonth(0, d(2027, 1, 31), d(2027, 2, 27)),
                new RentMonth(1, d(2027, 2, 28), d(2027, 3, 30)),
                new RentMonth(2, d(2027, 3, 31), d(2027, 4, 29)),
                new RentMonth(3, d(2027, 4, 30), d(2027, 5, 30)),
                new RentMonth(4, d(2027, 5, 31), d(2027, 6, 29)));
        assertThat(List.of(m0, m1, m2, m3, m4).stream().map(cal::dueDateFor).toList()).containsExactly(
                d(2027, 1, 31), d(2027, 2, 28), d(2027, 3, 31), d(2027, 4, 30), d(2027, 5, 31));

        var m = m0;
        var dueMonths = new ArrayList<YearMonth>();
        for (int k = 0; k <= 23; k++) {
            var n = cal.next(m);
            assertThat(n.from()).isEqualTo(m.to().plusDays(1));
            assertThat(n.index()).isEqualTo(k + 1);
            dueMonths.add(YearMonth.from(cal.dueDateFor(m)));
            m = n;
        }
        // mỗi tháng dương lịch đúng một hạn, liên tiếp
        for (int k = 0; k < dueMonths.size(); k++) {
            assertThat(dueMonths.get(k)).isEqualTo(YearMonth.of(2027, 1).plusMonths(k));
        }
    }

    @Test
    void endOfMonthDueDay() {
        var cal = new RentCalendar(new PaymentSchedule(FIXED_DAY, 0, PREPAID, 26), d(2027, 1, 1));
        var feb = cal.monthContaining(d(2027, 2, 10));
        assertThat(cal.dueDateFor(feb)).isEqualTo(d(2027, 2, 28));
        assertThat(cal.dueDateFor(cal.next(feb))).isEqualTo(d(2027, 3, 31));
        // trả sau, cuối tháng: tháng 2 → 31/03
        var post = new RentCalendar(new PaymentSchedule(FIXED_DAY, 0, POSTPAID, 26), d(2027, 1, 1));
        assertThat(post.dueDateFor(post.monthContaining(d(2027, 2, 10)))).isEqualTo(d(2027, 3, 31));
    }

    @Test
    void everyDayBelongsToExactlyOneRentMonth() {
        var schedules = List.of(
                new PaymentSchedule(FIXED_DAY, 5, PREPAID, 26),
                new PaymentSchedule(FIXED_DAY, 0, POSTPAID, 26),
                new PaymentSchedule(START_DAY, null, PREPAID, 20),
                new PaymentSchedule(START_DAY, null, POSTPAID, 20));
        var starts = List.of(d(2027, 1, 29), d(2027, 1, 30), d(2027, 1, 31), d(2027, 12, 31));
        for (var schedule : schedules) {
            for (var start : starts) {
                var cal = new RentCalendar(schedule, start);
                var current = cal.monthContaining(start);
                var previousDue = cal.dueDateFor(current);
                for (int i = 0; i < 800; i++) {
                    var day = start.plusDays(i);
                    var m = cal.monthContaining(day);
                    assertThat(day).as("%s, bắt đầu %s, ngày %s", schedule, start, day)
                            .isBetween(m.from(), m.to());
                    assertThat(m.days()).isEqualTo(Proration.daysInclusive(m.from(), m.to()));
                    if (day.isAfter(current.to())) {
                        var expectedNext = cal.next(current);
                        assertThat(m).as("%s, bắt đầu %s, ngày %s", schedule, start, day).isEqualTo(expectedNext);
                        assertThat(m.from()).isEqualTo(current.to().plusDays(1));
                        var due = cal.dueDateFor(m);
                        assertThat(YearMonth.from(due)).isEqualTo(YearMonth.from(previousDue).plusMonths(1));
                        previousDue = due;
                        current = m;
                    } else {
                        assertThat(m).isEqualTo(current);
                    }
                }
            }
        }
    }

    @Test
    void periodMonthWhenIssueDayBeforeReadingDay() {
        assertThat(periodMonthFor(d(2026, 12, 7), 25)).isEqualTo(YearMonth.of(2026, 11));
        assertThat(periodMonthFor(d(2026, 11, 25), 25)).isEqualTo(YearMonth.of(2026, 11));
        assertThat(periodMonthFor(d(2026, 11, 24), 25)).isEqualTo(YearMonth.of(2026, 10));
        assertThat(periodMonthFor(d(2027, 1, 7), 25)).isEqualTo(YearMonth.of(2026, 12));
    }
}
