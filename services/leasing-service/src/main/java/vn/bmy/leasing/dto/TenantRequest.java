package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;

/** Thân tạo và sửa khách thuê. {@code version} chỉ bắt buộc khi sửa (nhóm {@link OnUpdate}). */
public record TenantRequest(
        @NotNull(message = "Họ tên không được để trống")
        @Pattern(regexp = "^\\s*\\S(?:[\\s\\S]{0,198}\\S)?\\s*$", message = "Họ tên phải từ 1 đến 200 ký tự")
        String fullName,
        @Pattern(regexp = "^\\s*\\+?(?:[ .\\-]*[0-9]){8,15}[ .\\-]*$", message = "Số điện thoại không hợp lệ")
        String phone,
        @Email(message = "Email không hợp lệ")
        @Size(max = 200, message = "Email tối đa 200 ký tự")
        String email,
        @Size(max = 50, message = "Số giấy tờ tối đa 50 ký tự")
        String idNumber,
        @Past(message = "Ngày sinh phải trong quá khứ")
        LocalDate dateOfBirth,
        @Size(max = 100, message = "Quốc tịch tối đa 100 ký tự")
        String nationality,
        @NotNull(groups = OnUpdate.class, message = "Thiếu số phiên bản")
        Long version) {

    /** Nhóm kiểm khi sửa; gồm cả nhóm mặc định. */
    public interface OnUpdate extends Default {
    }
}
