package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import vn.bmy.leasing.entity.FeeTier;

/** Đơn giá có ngày hiệu lực: kiểu bậc thang gửi {@code tiers}, các kiểu khác gửi {@code unitPriceVnd}. */
public record FeeRateRequest(
        @NotNull(message = "Thiếu ngày hiệu lực") LocalDate effectiveFrom,
        @PositiveOrZero(message = "Đơn giá không được âm") Long unitPriceVnd,
        List<FeeTier> tiers) {
}
