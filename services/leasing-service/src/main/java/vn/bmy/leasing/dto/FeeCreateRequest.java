package vn.bmy.leasing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.MeterType;

/**
 * Thân thêm khoản phí kèm đơn giá đầu tiên. {@code defaultQuantity} chỉ có nghĩa với {@code FIXED} (Q-15), bỏ
 * trống thì là 1.
 */
public record FeeCreateRequest(
        @NotBlank(message = "Tên khoản phí không được để trống")
        @Size(max = 100, message = "Tên khoản phí tối đa 100 ký tự")
        String name,
        @NotNull(message = "Thiếu kiểu tính") FeeKind kind,
        MeterType meterType,
        @PositiveOrZero(message = "Số lượng mặc định không được âm") Integer defaultQuantity,
        @NotNull(message = "Thiếu đơn giá") @Valid FeeRateRequest rate) {
}
