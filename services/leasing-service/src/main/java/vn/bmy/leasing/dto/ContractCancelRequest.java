package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;

/** Thân hủy hợp đồng nháp: số phiên bản người dùng đang xem (Q-41). */
public record ContractCancelRequest(@NotNull(message = "Thiếu số phiên bản") Long version) {
}
