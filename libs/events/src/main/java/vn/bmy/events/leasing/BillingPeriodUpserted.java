package vn.bmy.events.leasing;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Kỳ tính phí của một cơ sở được mở hoặc chốt. {@code status}: OPEN hoặc CLOSED. {@code periodMonth} dạng
 * "2026-11". {@code closedAt} và {@code receivableCount} chỉ có khi đã chốt, còn lại {@code null}.
 */
public record BillingPeriodUpserted(UUID periodId, UUID propertyId, String periodMonth, LocalDate readingDate,
                                    String status, Instant closedAt, Integer receivableCount) {
}
