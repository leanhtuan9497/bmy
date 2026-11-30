package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;

/** Ngừng dùng đồng hồ: số phiên bản người dùng đang xem (Q-41). */
public record MeterDeactivateRequest(@NotNull(message = "Thiếu số phiên bản") Long version) {
}
