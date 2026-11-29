package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableLine;

/** Bản tính hóa đơn đầu đã lưu lúc kích hoạt (Q-13). Dòng cọc không có {@code periodFrom}, {@code periodTo}. */
public record FirstReceivableResponse(UUID receivableId, LocalDate dueDate, long totalVnd, List<Line> lines) {

    public record Line(String type, String description, Long quantity, Long unitPriceVnd, long amountVnd,
                       LocalDate periodFrom, LocalDate periodTo) {
    }

    public static FirstReceivableResponse of(Receivable r) {
        return new FirstReceivableResponse(r.getId(), r.getDueDate(), r.getTotalVnd(), r.getLines().stream()
                .map(ReceivableLine::toValue)
                .map(v -> new Line(v.type(), v.description(), v.quantity(), v.unitPriceVnd(), v.amountVnd(),
                        v.periodFrom(), v.periodTo()))
                .toList());
    }
}
