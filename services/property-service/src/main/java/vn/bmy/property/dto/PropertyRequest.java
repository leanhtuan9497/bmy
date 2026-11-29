package vn.bmy.property.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import vn.bmy.property.entity.PropertyKind;

public record PropertyRequest(
        @NotNull(message = "Phải chọn chủ nhà")
        UUID ownerId,
        @NotBlank(message = "Tên không được để trống")
        @Size(max = 200, message = "Tên tối đa 200 ký tự")
        String name,
        @NotNull(message = "Phải chọn loại cơ sở")
        PropertyKind kind,
        @Size(max = 500, message = "Địa chỉ tối đa 500 ký tự")
        String address) {
}
