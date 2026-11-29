package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.util.List;

/**
 * Hóa đơn đầu do {@link FirstInvoiceCalculator} tính (Q-13): ngày phát hành, hạn đóng, các dòng và tổng (tổng các
 * dòng đã làm tròn, Q-11).
 */
public record FirstInvoice(LocalDate issueDate, LocalDate dueDate, List<Line> lines, long totalVnd) {

    public FirstInvoice {
        lines = List.copyOf(lines);
    }

    /**
     * Một dòng. {@code type} là {@code DEPOSIT} (không có khoảng ngày) hoặc {@code RENT} (khoảng ngày [periodFrom,
     * periodTo], cả hai đầu). {@code unitPriceVnd} là giá trọn tháng, {@code amountVnd} là số đã chia ngày.
     */
    public record Line(String type, String description, long quantity, long unitPriceVnd, long amountVnd,
                       LocalDate periodFrom, LocalDate periodTo) {
    }
}
