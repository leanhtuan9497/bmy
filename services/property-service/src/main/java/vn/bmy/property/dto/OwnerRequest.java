package vn.bmy.property.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import vn.bmy.property.entity.OwnerKind;

public record OwnerRequest(
        @NotBlank(message = "Tên không được để trống")
        @Size(max = 200, message = "Tên tối đa 200 ký tự")
        String name,
        @NotNull(message = "Phải chọn loại chủ nhà")
        OwnerKind kind,
        @Size(max = 30, message = "Số điện thoại tối đa 30 ký tự")
        String phone,
        @Email(message = "Email không hợp lệ")
        @Size(max = 200, message = "Email tối đa 200 ký tự")
        String email,
        @Size(max = 100, message = "Tên ngân hàng tối đa 100 ký tự")
        String bankName,
        @Size(max = 100, message = "Số tài khoản tối đa 100 ký tự")
        String bankAccountNumber,
        @Size(max = 100, message = "Tên chủ tài khoản tối đa 100 ký tự")
        String bankAccountHolder) {
}
