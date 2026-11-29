package vn.bmy.leasing.service;

import java.math.BigInteger;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** Chia tiền theo ngày (Q-11). */
public final class Proration {

    private Proration() {
    }

    /**
     * {@code monthlyVnd × days ÷ daysInMonth}, nhân trước chia sau, làm tròn một lần ở phép chia, nửa lên.
     * {@code days == daysInMonth} trả đúng {@code monthlyVnd}. "Tháng" là tháng dương lịch, hoặc tháng tiền thuê
     * với kiểu theo ngày bắt đầu.
     */
    public static long prorate(long monthlyVnd, int days, int daysInMonth) {
        if (monthlyVnd < 0) {
            throw new IllegalArgumentException("Tiền trọn tháng âm: " + monthlyVnd);
        }
        if (daysInMonth < 1 || days < 1 || days > daysInMonth) {
            throw new IllegalArgumentException("Số ngày ngoài khoảng: " + days + "/" + daysInMonth);
        }
        // (monthly × days × 2 + dim) ÷ (2 × dim) = làm tròn nửa lên của monthly × days ÷ dim
        try {
            long numerator = Math.addExact(Math.multiplyExact(Math.multiplyExact(monthlyVnd, days), 2L), daysInMonth);
            return numerator / (2L * daysInMonth);
        } catch (ArithmeticException overflow) {
            return BigInteger.valueOf(monthlyVnd)
                    .multiply(BigInteger.valueOf(2L * days))
                    .add(BigInteger.valueOf(daysInMonth))
                    .divide(BigInteger.valueOf(2L * daysInMonth))
                    .longValueExact();
        }
    }

    /** Số ngày từ {@code from} đến {@code to}, đếm cả hai đầu. */
    public static int daysInclusive(LocalDate from, LocalDate to) {
        if (to.isBefore(from)) {
            throw new IllegalArgumentException("Ngày cuối trước ngày đầu: " + from + " – " + to);
        }
        return Math.toIntExact(ChronoUnit.DAYS.between(from, to) + 1);
    }
}
