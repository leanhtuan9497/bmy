package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vn.bmy.leasing.service.Proration.daysInclusive;
import static vn.bmy.leasing.service.Proration.prorate;

import java.math.BigInteger;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ProrationTest {

    @Test
    void examplesFromDecisions() {
        assertThat(prorate(7_000_000, 22, 31)).isEqualTo(4_967_742);   // P.401
        assertThat(prorate(6_500_000, 15, 30)).isEqualTo(3_250_000);   // P.304
        assertThat(prorate(6_000_000, 14, 28)).isEqualTo(3_000_000);   // tháng 2/2027
        assertThat(prorate(6_000_000, 10, 31)).isEqualTo(1_935_484);   // Q-23
        assertThat(prorate(6_000_000, 21, 31)).isEqualTo(4_064_516);   // Q-24
        assertThat(prorate(300_000, 10, 31)).isEqualTo(96_774);        // Q-29
        assertThat(prorate(7_000_000, 31, 31)).isEqualTo(7_000_000);
    }

    @Test
    void halfRoundsUp() {
        assertThat(prorate(1, 1, 2)).isEqualTo(1);
        assertThat(prorate(1, 1, 3)).isZero();
    }

    @Test
    void doesNotOverflowForLargeRent() {
        // 900 000 000 000 × 30 ÷ 31 = 870 967 741 935,48… → 870 967 741 935
        assertThat(prorate(900_000_000_000L, 30, 31)).isEqualTo(870_967_741_935L);
    }

    @Test
    void fallsBackToExactArithmeticWhenLongWouldOverflow() {
        // monthly × 30 × 2 vượt long; kết quả (monthly × 60 + 31) ÷ 62 vẫn vừa long
        long monthly = Long.MAX_VALUE / 31;
        long expected = BigInteger.valueOf(monthly).multiply(BigInteger.valueOf(60))
                .add(BigInteger.valueOf(31))
                .divide(BigInteger.valueOf(62))
                .longValueExact();
        assertThat(prorate(monthly, 30, 31)).isEqualTo(expected);
        assertThat(prorate(monthly, 31, 31)).isEqualTo(monthly);
    }

    @Test
    void rejectsDaysOutOfRange() {
        assertThatThrownBy(() -> prorate(7_000_000, 0, 31)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> prorate(7_000_000, -1, 31)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> prorate(7_000_000, 32, 31)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> prorate(7_000_000, 1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> prorate(-1, 1, 31)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void daysInclusiveCountsBothEnds() {
        assertThat(daysInclusive(LocalDate.of(2026, 11, 10), LocalDate.of(2026, 11, 30))).isEqualTo(21);
        assertThat(daysInclusive(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1))).isEqualTo(1);
        assertThat(daysInclusive(LocalDate.of(2027, 2, 15), LocalDate.of(2027, 2, 28))).isEqualTo(14);
        assertThatThrownBy(() -> daysInclusive(LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 1)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
