package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;

/**
 * Kết quả thêm giai đoạn giá: mọi trường của hợp đồng đầy đủ ({@link ContractResponse}, trải phẳng) cộng
 * {@code affectedReceivables}, các bản tính có dòng tiền thuê kết thúc từ ngày áp dụng trở đi. Không bản nào được tự
 * tính lại (Q-20).
 */
public record RentPeriodAddedResponse(@JsonUnwrapped ContractResponse contract,
                                      List<AffectedReceivable> affectedReceivables) {

    public record AffectedReceivable(UUID receivableId, ReceivableKind kind, UUID periodId, int calcNo,
                                     LocalDate issueDate, LocalDate dueDate, long totalVnd) {

        public static AffectedReceivable of(Receivable r) {
            return new AffectedReceivable(r.getId(), r.getKind(), r.getPeriodId(), r.getCalcNo(), r.getIssueDate(),
                    r.getDueDate(), r.getTotalVnd());
        }
    }
}
