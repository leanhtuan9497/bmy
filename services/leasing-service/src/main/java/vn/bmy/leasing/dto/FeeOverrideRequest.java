package vn.bmy.leasing.dto;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import vn.bmy.leasing.entity.FeeOverrideMode;

/**
 * Ghi đè một khoản phí của cơ sở cho riêng hợp đồng. {@code EXCLUDED}: không gửi {@code quantity} hay
 * {@code rates}. {@code OVERRIDE}: gửi {@code quantity} (chỉ khoản kiểu {@code FIXED}) và/hoặc {@code rates}
 * (đơn giá có ngày hiệu lực, mỗi ngày một giá, cùng dạng với đơn giá của cơ sở).
 */
public record FeeOverrideRequest(
        @NotNull(message = "Thiếu khoản phí") UUID feeItemId,
        @NotNull(message = "Thiếu cách ghi đè (OVERRIDE hoặc EXCLUDED)") FeeOverrideMode mode,
        @PositiveOrZero(message = "Số lượng không được âm") Integer quantity,
        List<@Valid @NotNull(message = "Đơn giá không được rỗng") FeeRateRequest> rates) {
}
