package vn.bmy.property.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import vn.bmy.property.entity.UnitKind;

public record UnitRequest(
        @NotBlank(message = "Mã phòng không được để trống")
        @Size(max = 30, message = "Mã phòng tối đa 30 ký tự")
        String code,
        @NotBlank(message = "Tên không được để trống")
        @Size(max = 200, message = "Tên tối đa 200 ký tự")
        String name,
        @NotNull(message = "Phải chọn loại phòng")
        UnitKind kind,
        Integer floor,
        @PositiveOrZero(message = "Diện tích không được âm")
        @Digits(integer = 6, fraction = 2, message = "Diện tích tối đa 6 chữ số phần nguyên và 2 chữ số thập phân")
        BigDecimal areaM2,
        @PositiveOrZero(message = "Giá thuê niêm yết không được âm")
        long listedRentVnd) {
}
