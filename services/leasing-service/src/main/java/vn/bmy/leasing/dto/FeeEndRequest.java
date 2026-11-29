package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/** Thân ngừng áp dụng một khoản phí từ ngày {@code endedOn} (Q-17). */
public record FeeEndRequest(
        @NotNull(message = "Thiếu ngày ngừng áp dụng") LocalDate endedOn,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
