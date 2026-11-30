package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;

import vn.bmy.leasing.entity.ReceivableLine;

/**
 * Quyết toán trả phòng của một hợp đồng do {@link SettlementCalculator} trả về.
 *
 * @param lines                 các dòng theo thứ tự: tiền thuê, điện nước, phí tháng, phát sinh, dòng nhập tay
 * @param totalVnd              tổng các dòng đã làm tròn; được âm (Tài chính hoàn thêm cùng cọc)
 * @param rentCalculatedThrough T mới: {@code periodTo} lớn nhất của dòng tiền thuê, không có thì giữ T cũ
 * @param feesChargedThrough    con trỏ phí mới: tháng chứa ngày ra (không lùi)
 * @param refundHint            gợi ý hoàn (Q-24); {@code null} khi không có ngày nào đã thu mà chưa ở
 */
public record SettlementResult(List<ReceivableLine.Value> lines, long totalVnd,
        LocalDate rentCalculatedThrough, YearMonth feesChargedThrough, RefundHint refundHint) {

    public SettlementResult {
        lines = List.copyOf(lines);
    }

    /**
     * Q-24: có khi T > ngày ra. Chỉ là thông tin, không thành dòng nào.
     *
     * @param paidThrough        T
     * @param unusedDays         số ngày từ ngày ra + 1 đến T
     * @param suggestedRefundVnd tổng theo từng dòng tiền thuê đã lưu của giá trên dòng × số ngày chưa ở của dòng ÷ số
     *                           ngày của tháng tiền thuê, làm tròn từng dòng (dương; phán quyết R5)
     */
    public record RefundHint(LocalDate paidThrough, int unusedDays, long suggestedRefundVnd) {
    }
}
