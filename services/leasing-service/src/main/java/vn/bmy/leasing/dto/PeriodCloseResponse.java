package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Kết quả chốt kỳ: kỳ sau khi chốt, bản tính đã tạo (theo mã hợp đồng) và hợp đồng được xét mà không có bản tính.
 * {@code reason}: {@code EXPIRED_UNHANDLED} (đã qua ngày kết thúc chưa xử lý, Q-25), {@code MOVE_OUT_SETTLEMENT} (đã báo
 * trả: tiền thuê đã tính đến ngày ra hoặc ngày ra trước ngày phát hành; mọi khoản dồn vào quyết toán, Q-23) hoặc
 * {@code NOTHING_TO_CHARGE} (không có khoản nào, Q-51).
 */
public record PeriodCloseResponse(PeriodResponse period, List<Receivable> receivables, List<Skipped> skipped) {

    public record Receivable(UUID receivableId, UUID contractId, String unitCode, String tenantName,
                             LocalDate issueDate, LocalDate dueDate, long totalVnd) {
    }

    public record Skipped(UUID contractId, String unitCode, String reason) {
    }
}
