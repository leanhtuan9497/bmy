package vn.bmy.leasing.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import vn.bmy.leasing.entity.HandoverItem;

/** Một hạng mục của biên bản: tên 1 đến 200 ký tự, số lượng không âm. */
public record HandoverItemRequest(
        @Size(max = 100, message = "Khu vực tối đa 100 ký tự")
        String area,
        @NotNull(message = "Tên hạng mục không được để trống")
        @Pattern(regexp = "^\\s*\\S(?:[\\s\\S]{0,198}\\S)?\\s*$", message = "Tên hạng mục phải từ 1 đến 200 ký tự")
        String name,
        @NotNull(message = "Thiếu số lượng") @Min(value = 0, message = "Số lượng không được âm")
        Integer quantity,
        @Size(max = 500, message = "Tình trạng tối đa 500 ký tự")
        String condition,
        @Size(max = 500, message = "Ghi chú hạng mục tối đa 500 ký tự")
        String note) {

    public HandoverItem.Value toValue() {
        return new HandoverItem.Value(area, name, quantity, condition, note);
    }
}
