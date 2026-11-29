package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import vn.bmy.leasing.entity.Occupant;

/** Một người ở cùng. {@code idNumber} chỉ trả về qua API (Q-44), không vào sự kiện hay log. */
public record OccupantRequest(
        @NotNull(message = "Họ tên người ở cùng không được để trống")
        @Pattern(regexp = "^\\s*\\S(?:[\\s\\S]{0,198}\\S)?\\s*$", message = "Họ tên phải từ 1 đến 200 ký tự")
        String fullName,
        @Size(max = 50, message = "Số giấy tờ tối đa 50 ký tự")
        String idNumber,
        @Size(max = 100, message = "Quan hệ tối đa 100 ký tự")
        String relation) {

    public Occupant.Value toValue() {
        return new Occupant.Value(fullName, idNumber, relation);
    }
}
