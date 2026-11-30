package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;

/** Thân chốt quyết toán: số phiên bản hợp đồng người dùng đang xem (Q-41). */
public record SettlementCloseRequest(@NotNull(message = "Thiếu số phiên bản") Long version) {
}
