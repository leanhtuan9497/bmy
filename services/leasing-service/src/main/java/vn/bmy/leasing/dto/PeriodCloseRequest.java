package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;

/** Chốt kỳ; {@code version} là phiên bản kỳ người dùng đang xem (Q-41). */
public record PeriodCloseRequest(@NotNull(message = "Thiếu số phiên bản") Long version) {
}
