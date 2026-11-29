package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/** Thân thêm giai đoạn giá (8.4, Q-20): giá {@code rentVnd} mỗi tháng từ {@code effectiveFrom}; số phiên bản (Q-41). */
public record RentPeriodRequest(
        @NotNull(message = "Thiếu ngày áp dụng") LocalDate effectiveFrom,
        @NotNull(message = "Thiếu giá thuê") @Positive(message = "Giá thuê phải lớn hơn 0") Long rentVnd,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
