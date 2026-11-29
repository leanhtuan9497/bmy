package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

import vn.bmy.leasing.entity.ResidenceStatus;

/**
 * Thân đặt tình trạng tạm trú (Q-50). {@code REGISTERED} đòi {@code registeredOn} không ở tương lai;
 * {@code NOT_REGISTERED} không gửi {@code registeredOn}.
 */
public record ResidenceRequest(
        @NotNull(message = "Thiếu tình trạng tạm trú") ResidenceStatus status,
        LocalDate registeredOn,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
