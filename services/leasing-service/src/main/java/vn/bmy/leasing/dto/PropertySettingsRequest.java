package vn.bmy.leasing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Thân sửa cài đặt cơ sở. {@code version} bỏ trống khi cơ sở chưa có dòng cài đặt (đang dùng mặc định); đã có
 * dòng thì bắt buộc và phải khớp bản đang lưu (Q-41).
 */
public record PropertySettingsRequest(
        @NotNull(message = "Thiếu ngày đọc đồng hồ")
        @Min(value = 1, message = "Ngày đọc đồng hồ phải từ 1 đến 28")
        @Max(value = 28, message = "Ngày đọc đồng hồ phải từ 1 đến 28")
        Integer readingDay,
        @NotNull(message = "Thiếu lịch đóng tiền") @Valid PaymentScheduleRequest schedule,
        Long version) {
}
