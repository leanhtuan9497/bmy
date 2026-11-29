package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/** Thân gia hạn hợp đồng (8.4, Q-26): ngày kết thúc mới, {@code null} là thành không thời hạn; số phiên bản (Q-41). */
public record ExtendRequest(LocalDate newEndDate, @NotNull(message = "Thiếu số phiên bản") Long version) {
}
