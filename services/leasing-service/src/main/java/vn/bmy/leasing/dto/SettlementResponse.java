package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.ReceivableLine;

/**
 * Quyết toán trả phòng của một hợp đồng (kế hoạch 2d, việc 6). Chưa chốt ({@code closed} sai): xem trước tính tại chỗ,
 * không ghi gì; {@code receivableId} null. Đã chốt: các dòng và tổng của bản tính {@code SETTLEMENT} đã lưu,
 * {@code refundHint} null, {@code blockers} và {@code warnings} rỗng.
 *
 * @param lines       dòng theo thứ tự: tiền thuê, điện nước (mỗi kỳ chưa lên hóa đơn, rồi đoạn cuối), phí tháng,
 *                    khoản phát sinh, dòng nhập tay
 * @param depositVnd  cọc ghi trên hợp đồng (Tài chính giữ số cọc thật)
 * @param refundHint  gợi ý hoàn (Q-24); null khi không có ngày nào đã tính tiền thuê mà chưa ở
 * @param blockers    điều kiện chặn chốt quyết toán còn lại (việc 7 kiểm lại dưới khóa)
 * @param warnings    điều người vận hành nên xem trước khi chốt nhưng không chặn chốt (phán quyết R11), cùng dạng với
 *                    {@code blockers}: {@code PERIOD_RECEIVABLE_NEEDS_RECALC}
 * @param manualLines các dòng nhập tay (để sửa, xóa) theo thứ tự nhập
 * @param needsRecalc đã chốt: bản tính quyết toán bị đánh dấu cần tính lại (dữ liệu nó đã dùng đổi sau khi chốt; kế
 *                    hoạch 2d, việc 7, vòng sửa 1), để màn nhắc quản trị tính lại. Chưa chốt: luôn sai
 */
public record SettlementResponse(UUID contractId, LocalDate moveOutDate, List<ReceivableResponse.Line> lines,
                                 long totalVnd, long depositVnd, RefundHint refundHint, List<Blocker> blockers,
                                 List<Warning> warnings, List<SettlementLineResponse> manualLines, boolean closed,
                                 UUID receivableId, boolean needsRecalc) {

    /** Q-24: đã tính tiền thuê đến {@code paidThrough}, {@code unusedDays} ngày chưa ở, chia theo ngày là bao nhiêu. */
    public record RefundHint(LocalDate paidThrough, int unusedDays, long suggestedRefundVnd) {
    }

    /** Một điều kiện chặn chốt quyết toán: {@code code} ổn định, {@code message} tiếng Việt. */
    public record Blocker(String code, String message) {
    }

    /** Một cảnh báo không chặn chốt: {@code code} ổn định, {@code message} tiếng Việt. */
    public record Warning(String code, String message) {
    }

    public static ReceivableResponse.Line line(ReceivableLine.Value v) {
        return new ReceivableResponse.Line(v.type(), v.description(), v.quantity(), v.unitPriceVnd(), v.amountVnd(),
                v.periodFrom(), v.periodTo(), v.meterId(), v.readingFrom(), v.readingTo());
    }
}
