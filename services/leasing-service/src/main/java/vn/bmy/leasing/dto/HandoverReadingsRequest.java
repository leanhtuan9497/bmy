package vn.bmy.leasing.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Bộ chỉ số đồng hồ của một biên bản bàn giao: thay cả bộ đang có. Ngày đọc là ngày lập biên bản. {@code version} là
 * phiên bản biên bản người dùng đang xem (Q-41). Chỉ số là số nguyên không âm (Q-18). {@code replaced},
 * {@code oldFinalValue}, {@code newStartValue} chỉ dùng khi trả phòng và đã thay đồng hồ giữa chừng, như lần đọc kỳ.
 */
public record HandoverReadingsRequest(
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
            Boolean replaced,
            @Min(value = 0, message = "Chỉ số không được âm")
            @Digits(integer = 15, fraction = 0, message = "Chỉ số phải là số nguyên")
            BigDecimal oldFinalValue,
            @Min(value = 0, message = "Chỉ số không được âm")
            @Digits(integer = 15, fraction = 0, message = "Chỉ số phải là số nguyên")
            BigDecimal newStartValue) {
    }
}
