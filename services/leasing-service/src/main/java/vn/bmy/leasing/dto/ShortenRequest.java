package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/** Thân rút ngắn hợp đồng (8.4, Q-26): ngày kết thúc mới; số phiên bản (Q-41). */
public record ShortenRequest(
        @NotNull(message = "Thiếu ngày kết thúc mới") LocalDate newEndDate,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
