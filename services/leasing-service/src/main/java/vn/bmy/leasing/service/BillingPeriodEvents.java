package vn.bmy.leasing.service;

import org.springframework.stereotype.Service;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.leasing.BillingPeriodUpserted;
import vn.bmy.leasing.entity.BillingPeriod;

/** Nơi duy nhất dựng và ghi {@code BillingPeriodUpserted} (Q-34) vào bảng chờ gửi: mở kỳ (việc 5), chốt kỳ (việc 8). */
@Service
public class BillingPeriodEvents {

    private final OutboxPublisher publisher;

    public BillingPeriodEvents(OutboxPublisher publisher) {
        this.publisher = publisher;
    }

    /** Gọi trong giao dịch, sau khi flush, để {@code period.getVersion()} là số mới ({@code aggregateVersion}). */
    public void publish(BillingPeriod period) {
        publisher.publish(RoutingKeys.BILLING_PERIOD_UPSERTED, 1, period.getId(), period.getVersion(),
                payload(period));
    }

    static BillingPeriodUpserted payload(BillingPeriod period) {
        return new BillingPeriodUpserted(period.getId(), period.getPropertyId(), period.getPeriodMonth().toString(),
                period.getReadingDate(), period.getStatus().name(), period.getClosedAt(),
                period.getReceivableCount());
    }
}
