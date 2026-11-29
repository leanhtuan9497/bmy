package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Thân sửa khoản phí: tên và số lượng mặc định (chỉ áp cho {@code FIXED}); không đổi kiểu tính. */
public record FeeUpdateRequest(
        @NotBlank(message = "Tên khoản phí không được để trống")
        @Size(max = 100, message = "Tên khoản phí tối đa 100 ký tự")
        String name,
        @NotNull(message = "Thiếu số lượng mặc định")
        @PositiveOrZero(message = "Số lượng mặc định không được âm")
        Integer defaultQuantity,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
