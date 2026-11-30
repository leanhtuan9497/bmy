package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;

/**
 * Kết quả một thao tác sửa hợp đồng đang chạy có thể đổi số tiền (gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí,
 * người ở cùng): mọi trường của hợp đồng đầy đủ ({@link ContractResponse}, trải phẳng) cộng
 * {@code affectedReceivables}, các bản tính <b>đã phát hành</b> mà thay đổi làm chúng khác đi. Bản tính chưa phát hành
 * đã được tự tính lại trong cùng giao dịch (Q-30); bản đã phát hành không bị đụng, được đánh dấu cần tính lại và chờ
 * quản trị tính lại kèm lý do.
 */
public record ContractChangeResponse(@JsonUnwrapped ContractResponse contract,
                                     List<AffectedReceivable> affectedReceivables) {

    public record AffectedReceivable(UUID receivableId, ReceivableKind kind, UUID periodId, int calcNo,
                                     LocalDate issueDate, LocalDate dueDate, long totalVnd) {

        public static AffectedReceivable of(Receivable r) {
            return new AffectedReceivable(r.getId(), r.getKind(), r.getPeriodId(), r.getCalcNo(), r.getIssueDate(),
                    r.getDueDate(), r.getTotalVnd());
        }
    }
}
