package vn.bmy.property.unit;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/** Một món đồ trong danh mục đồ đạc của phòng. */
public record UnitItemRequest(
        @NotBlank(message = "Tên món đồ không được để trống")
        @Size(max = 200, message = "Tên món đồ tối đa 200 ký tự")
        String name,
        @Positive(message = "Số lượng phải lớn hơn 0")
        int quantity,
        @Size(max = 500, message = "Tình trạng tối đa 500 ký tự")
        String condition) {
}
