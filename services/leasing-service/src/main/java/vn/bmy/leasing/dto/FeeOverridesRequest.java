package vn.bmy.leasing.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Thân thay danh sách ghi đè phí của hợp đồng đang chạy (7.3, Q-17); danh sách rỗng bỏ mọi ghi đè. */
public record FeeOverridesRequest(
        @NotNull(message = "Thiếu danh sách ghi đè phí") @Size(max = 50, message = "Tối đa 50 ghi đè phí")
        List<@Valid @NotNull(message = "Ghi đè phí không được rỗng") FeeOverrideRequest> feeOverrides,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
