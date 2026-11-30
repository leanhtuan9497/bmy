package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import vn.bmy.leasing.entity.ReceivableLine;

/**
 * Bản tính kỳ của một hợp đồng do {@link PeriodCalculator} trả về.
 *
 * @param issueDate             ngày phát hành dự kiến (Q-02, Q-05)
 * @param dueDate               hạn đóng theo lịch (Q-07: Tài chính chỉ lùi khi phát hành trễ)
 * @param lines                 các dòng theo thứ tự: tiền thuê, điện nước, phí tháng, phát sinh
 * @param totalVnd              tổng các dòng đã làm tròn
 * @param rentCalculatedThrough T mới (Q-12)
 * @param feesChargedThrough    con trỏ phí tháng mới (Q-12)
 */
public record PeriodResult(LocalDate issueDate, LocalDate dueDate, List<ReceivableLine.Value> lines, long totalVnd,
        LocalDate rentCalculatedThrough, YearMonth feesChargedThrough) {

    public PeriodResult {
        lines = List.copyOf(lines);
    }

    /** Không có dòng nào: không tạo bản tính (Q-51). */
    public boolean isEmpty() {
        return lines.isEmpty();
    }
}
