package vn.bmy.leasing.service;

import java.time.YearMonth;

/** Kỳ nào đã chốt (Q-04, Q-13). Bản thật đọc bảng {@code billing_period} của một cơ sở. */
@FunctionalInterface
public interface ClosedPeriods {

    boolean isClosed(YearMonth periodMonth);
}
