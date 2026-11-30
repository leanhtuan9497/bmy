package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.entity.ReceivableLine;

/**
 * Một bản tính với lần tính hiện hành (Q-06, Q-30): {@code issued} = hóa đơn của đúng lần tính này đã phát hành;
 * {@code needsRecalc} = dữ liệu phụ thuộc đã đổi mà chưa tính lại; {@code voided} = lần tính hiện hành rỗng (hủy);
 * {@code lastReason} = lý do của lần tính lại gần nhất. Mã phòng và họ tên khách để hiển thị (không số điện thoại).
 */
public record ReceivableResponse(UUID receivableId, UUID contractId, ReceivableKind kind, UUID periodId,
                                 String unitCode, String tenantName, int calcNo, LocalDate issueDate,
                                 LocalDate dueDate, long totalVnd, boolean voided, boolean issued,
                                 boolean needsRecalc, String lastReason, List<Line> lines) {

    /** Một dòng; khoảng ngày, đồng hồ, chỉ số có thể null. */
    public record Line(String type, String description, Long quantity, Long unitPriceVnd, long amountVnd,
                       LocalDate periodFrom, LocalDate periodTo, UUID meterId, Long readingFrom, Long readingTo) {
    }

    public static ReceivableResponse of(Receivable r, String unitCode, String tenantName, boolean issued) {
        return new ReceivableResponse(r.getId(), r.getContractId(), r.getKind(), r.getPeriodId(), unitCode, tenantName,
                r.getCalcNo(), r.getIssueDate(), r.getDueDate(), r.getTotalVnd(), r.isVoided(), issued,
                r.isNeedsRecalc(), r.getLastReason(), r.getLines().stream().map(ReceivableLine::toValue)
                        .map(v -> new Line(v.type(), v.description(), v.quantity(), v.unitPriceVnd(), v.amountVnd(),
                                v.periodFrom(), v.periodTo(), v.meterId(), v.readingFrom(), v.readingTo()))
                        .toList());
    }
}
