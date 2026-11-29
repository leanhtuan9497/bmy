package vn.bmy.leasing.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

/** Thân đổi lịch đóng tiền của hợp đồng đang chạy (Q-08); số phiên bản (Q-41). */
public record ContractScheduleRequest(
        @NotNull(message = "Thiếu lịch đóng tiền") @Valid ScheduleRequest schedule,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
