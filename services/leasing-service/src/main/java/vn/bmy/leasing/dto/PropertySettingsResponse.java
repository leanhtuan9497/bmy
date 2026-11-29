package vn.bmy.leasing.dto;

import java.util.UUID;

import vn.bmy.leasing.entity.PropertySettings;

/** Cài đặt cơ sở. {@code isDefault}: chưa có dòng, đây là giá trị mặc định (khi đó {@code version} là null). */
public record PropertySettingsResponse(UUID propertyId, int readingDay, PaymentScheduleResponse schedule,
        boolean isDefault, Long version) {

    public static PropertySettingsResponse of(PropertySettings settings) {
        return new PropertySettingsResponse(settings.getPropertyId(), settings.getReadingDay(),
                PaymentScheduleResponse.of(settings.getSchedule()), settings.isDefault(), settings.getVersion());
    }
}
