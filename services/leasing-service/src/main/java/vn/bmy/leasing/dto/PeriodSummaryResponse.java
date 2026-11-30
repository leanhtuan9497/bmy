package vn.bmy.leasing.dto;

import java.util.List;

/**
 * Tóm tắt một kỳ cho màn Chốt kỳ (Q-05): tiến độ chỉ số, đối chiếu các bản tính kỳ (không tính bản đã hủy) và tổng
 * theo loại dòng. {@code skipped} luôn rỗng: danh sách hợp đồng bị bỏ qua khi chốt không lưu lại, chỉ có trong phản
 * hồi của lần chốt ({@link PeriodCloseResponse}).
 */
public record PeriodSummaryResponse(PeriodResponse period, ReadingProgress readingProgress,
                                    ReceivableTotals receivables, List<TypeTotal> byType, List<PeriodCloseResponse.Skipped> skipped) {

    /** Số đồng hồ phải đọc, số đã có chỉ số, số lần đọc bất thường chưa xác nhận. */
    public record ReadingProgress(int required, int entered, int anomaliesUnconfirmed) {
    }

    /** {@code issued}: đã phát hành đúng lần tính hiện hành; {@code needsRecalc}: đang chờ tính lại. */
    public record ReceivableTotals(int count, long totalVnd, int issued, int needsRecalc) {
    }

    public record TypeTotal(String type, long totalVnd) {
    }
}
