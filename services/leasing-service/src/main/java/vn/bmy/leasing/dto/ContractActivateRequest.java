package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;

/** Thân kích hoạt hợp đồng nháp: số phiên bản người dùng đang xem (Q-41). */
public record ContractActivateRequest(@NotNull(message = "Thiếu số phiên bản") Long version) {
}
