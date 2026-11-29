package vn.bmy.leasing.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vn.bmy.leasing.entity.RentTiming.POSTPAID;
import static vn.bmy.leasing.entity.RentTiming.PREPAID;
import static vn.bmy.leasing.entity.ScheduleKind.FIXED_DAY;
import static vn.bmy.leasing.entity.ScheduleKind.START_DAY;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PaymentScheduleTest {

    @Test
    void defaultIsFixedDay5PrepaidIssue26() {
        assertThat(PaymentSchedule.DEFAULT).isEqualTo(new PaymentSchedule(FIXED_DAY, 5, PREPAID, 26));
    }

    @Test
    void suggestedIssueDay() {
        assertThat(PaymentSchedule.suggestedIssueDay(LocalDate.of(2026, 11, 16))).isEqualTo(7);
        assertThat(PaymentSchedule.suggestedIssueDay(LocalDate.of(2026, 11, 5))).isEqualTo(24);
        assertThat(PaymentSchedule.suggestedIssueDay(LocalDate.of(2027, 1, 31))).isEqualTo(19);
        assertThat(PaymentSchedule.suggestedIssueDay(LocalDate.of(2026, 12, 29))).isEqualTo(19);
        assertThat(PaymentSchedule.suggestedIssueDay(LocalDate.of(2026, 12, 10))).isEqualTo(1);
        assertThat(PaymentSchedule.suggestedIssueDay(LocalDate.of(2026, 12, 9))).isEqualTo(28);
        assertThat(PaymentSchedule.suggestedIssueDay(LocalDate.of(2026, 12, 1))).isEqualTo(20);
    }

    @Test
    void acceptsValidCombinations() {
        assertThat(new PaymentSchedule(FIXED_DAY, 0, POSTPAID, 1).dueDay()).isZero();
        assertThat(new PaymentSchedule(FIXED_DAY, 28, PREPAID, 28).dueDay()).isEqualTo(28);
        assertThat(new PaymentSchedule(START_DAY, null, POSTPAID, 7).dueDay()).isNull();
    }

    @Test
    void rejectsInvalidCombinations() {
        assertThatThrownBy(() -> new PaymentSchedule(START_DAY, 5, PREPAID, 7))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaymentSchedule(FIXED_DAY, null, PREPAID, 26))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaymentSchedule(FIXED_DAY, 5, PREPAID, 29))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaymentSchedule(FIXED_DAY, 5, PREPAID, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaymentSchedule(FIXED_DAY, 29, PREPAID, 26))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaymentSchedule(FIXED_DAY, -1, PREPAID, 26))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaymentSchedule(null, 5, PREPAID, 26))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PaymentSchedule(FIXED_DAY, 5, null, 26))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
