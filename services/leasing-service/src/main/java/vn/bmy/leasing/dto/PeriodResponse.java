package vn.bmy.leasing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.PeriodStatus;

/** Một kỳ đọc đồng hồ của cơ sở. {@code closedAt}, {@code receivableCount} chỉ có khi đã chốt. */
public record PeriodResponse(UUID id, UUID propertyId, String periodMonth, LocalDate readingDate, PeriodStatus status,
                             Instant closedAt, Integer receivableCount, long version) {

    public static PeriodResponse of(BillingPeriod period) {
        return new PeriodResponse(period.getId(), period.getPropertyId(), period.getPeriodMonth().toString(),
                period.getReadingDate(), period.getStatus(), period.getClosedAt(), period.getReceivableCount(),
                period.getVersion());
    }
}
