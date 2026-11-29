package vn.bmy.leasing.service;

import java.time.LocalDate;

/**
 * Một tháng tiền thuê [from, to] (cả hai đầu), thứ {@code index} tính từ tháng chứa ngày bắt đầu hợp đồng (0).
 */
public record RentMonth(int index, LocalDate from, LocalDate to) {

    /** Số ngày của tháng tiền thuê, đếm cả ngày đầu và ngày cuối. */
    public int days() {
        return Proration.daysInclusive(from, to);
    }
}
