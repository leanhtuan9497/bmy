package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import vn.bmy.leasing.entity.MeterType;

/** Thêm đồng hồ cho phòng: loại và nhãn ghi trên đồng hồ. */
public record MeterCreateRequest(
        @NotNull(message = "Thiếu loại đồng hồ")
        MeterType type,
        @NotBlank(message = "Nhãn không được để trống")
        @Size(max = 100, message = "Nhãn tối đa 100 ký tự")
        String label) {
}
