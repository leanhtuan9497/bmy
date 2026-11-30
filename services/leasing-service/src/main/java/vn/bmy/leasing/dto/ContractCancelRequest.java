package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;

/** Thân hủy hợp đồng nháp và hủy báo trả phòng: số phiên bản người dùng đang xem (Q-41). */
public record ContractCancelRequest(@NotNull(message = "Thiếu số phiên bản") Long version) {
}
