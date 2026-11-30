package vn.bmy.leasing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Bộ lần đọc nhận phòng của một hợp đồng: thay cả bộ đang có. {@code version} là phiên bản hợp đồng người dùng đang
 * xem (Q-41). Chỉ số là số nguyên không âm (Q-18).
 */
public record MoveInReadingsRequest(
        @NotNull(message = "Thiếu danh sách lần đọc")
        List<@NotNull(message = "Lần đọc không được để trống") @Valid Item> readings,
        @NotNull(message = "Thiếu số phiên bản")
        Long version) {

    public record Item(
            @NotNull(message = "Thiếu đồng hồ")
            UUID meterId,
            @NotNull(message = "Thiếu chỉ số")
            @Min(value = 0, message = "Chỉ số không được âm")
            @Digits(integer = 15, fraction = 0, message = "Chỉ số phải là số nguyên")
            BigDecimal value,
            @NotNull(message = "Thiếu ngày đọc")
            LocalDate readingDate) {
    }
}
