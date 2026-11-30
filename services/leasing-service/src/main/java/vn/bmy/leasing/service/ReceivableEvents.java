package vn.bmy.leasing.service;

import org.springframework.stereotype.Service;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.leasing.ReceivableCalculated;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Nơi duy nhất dựng và ghi {@code ReceivableCalculated} (Q-34) vào bảng chờ gửi: {@code aggregateId} là mã bản tính,
 * {@code aggregateVersion} là số lần tính. Tên khách và tên phòng là ảnh chụp lúc tính, để Tài chính in hóa đơn mà
 * không giữ bản sao của Cho thuê.
 */
@Service
public class ReceivableEvents {

    private final OutboxPublisher publisher;
    private final TenantRepository tenants;
    private final UnitCopyRepository units;
    private final BillingPeriodRepository periods;

    public ReceivableEvents(OutboxPublisher publisher, TenantRepository tenants, UnitCopyRepository units,
            BillingPeriodRepository periods) {
        this.publisher = publisher;
        this.tenants = tenants;
        this.units = units;
        this.periods = periods;
    }

    /**
     * Gọi trong giao dịch đã ghi bản tính. {@code reason} là lý do của lần tính lại đã ghi trong bản tính
     * ({@code last_reason}): trống ở lần tính đầu và khi tính lại không kèm lý do; bắt buộc khi tính lại bản đã phát
     * hành (Q-30). {@code voided} và dòng rỗng khi tính lại làm bản tính thành rỗng.
     */
    public void publish(Receivable r, Contract c) {
        Tenant tenant = tenants.findById(c.getTenantId()).orElseThrow(
                () -> new IllegalStateException("Hợp đồng trỏ tới khách không tồn tại: " + c.getId()));
        String unitName = units.findById(c.getUnitId()).map(UnitCopyResponse::name).orElse(null);
        String periodMonth = r.getPeriodId() == null ? null
                : periods.findById(r.getPeriodId()).map(p -> p.getPeriodMonth().toString()).orElse(null);
        var payload = new ReceivableCalculated(r.getId(), c.getId(), c.getUnitId(), c.getPropertyId(),
                c.getOwnerId(), r.getKind().name(), r.getPeriodId(), periodMonth, r.getCalcNo(), r.getIssueDate(),
                r.getDueDate(), r.isIssueImmediately(), r.isVoided(), tenant.getFullName(), unitName, r.getLastReason(),
                r.getLines().stream().map(ReceivableLine::toValue).map(ReceivableEvents::line).toList());
        publisher.publish(RoutingKeys.RECEIVABLE_CALCULATED, 1, r.getId(), r.getCalcNo(), payload);
    }

    /** Số lượng, đơn giá trống (dòng nhập tay chỉ có số tiền) thành 0 trong sự kiện. */
    private static ReceivableCalculated.Line line(ReceivableLine.Value v) {
        return new ReceivableCalculated.Line(v.type(), v.description(), v.quantity() == null ? 0 : v.quantity(),
                v.unitPriceVnd() == null ? 0 : v.unitPriceVnd(), v.amountVnd(), v.periodFrom(), v.periodTo(),
                v.meterId(), v.readingFrom(), v.readingTo());
    }
}
