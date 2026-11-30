package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;

/** Xác nhận một lần đọc bất thường (Q-19); {@code version} là phiên bản lần đọc người dùng đang xem (Q-41). */
public record AnomalyConfirmRequest(@NotNull(message = "Thiếu số phiên bản") Long version) {
}
