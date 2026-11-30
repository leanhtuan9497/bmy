package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableLine;

/**
 * Kết quả chốt quyết toán (kế hoạch 2d, việc 7): mọi trường của hợp đồng ở trạng thái mới ({@link ContractResponse},
 * trải phẳng; {@code DEPOSIT_PENDING}) cộng {@code settlement}, bản tính {@code SETTLEMENT} vừa lưu.
 */
public record SettlementCloseResponse(@JsonUnwrapped ContractResponse contract, Settlement settlement) {

    /** Bản tính quyết toán: phát hành ngay, ngày phát hành = hạn đóng = ngày chốt; tổng được âm. */
    public record Settlement(UUID receivableId, int calcNo, LocalDate issueDate, LocalDate dueDate, long totalVnd,
                             List<ReceivableResponse.Line> lines) {

        public static Settlement of(Receivable r) {
            return new Settlement(r.getId(), r.getCalcNo(), r.getIssueDate(), r.getDueDate(), r.getTotalVnd(),
                    r.getLines().stream().map(ReceivableLine::toValue).map(SettlementResponse::line).toList());
        }
    }
}
