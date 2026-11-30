package vn.bmy.leasing.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * Nhập hoặc sửa chỉ số của một đồng hồ trong kỳ. Chỉ số là số nguyên không âm (Q-18). Thay đồng hồ:
 * {@code replaced = true} cùng chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; {@code value} là chỉ số
 * của đồng hồ mới. {@code version}: bỏ trống khi nhập lần đầu, bắt buộc khi sửa (Q-41).
 */
public record PeriodReadingRequest(
        @NotNull(message = "Thiếu chỉ số")
        @Min(value = 0, message = "Chỉ số không được âm")
        @Digits(integer = 15, fraction = 0, message = "Chỉ số phải là số nguyên")
        BigDecimal value,
        @NotNull(message = "Thiếu ngày đọc")
        LocalDate readingDate,
        Boolean replaced,
        @Min(value = 0, message = "Chỉ số không được âm")
        @Digits(integer = 15, fraction = 0, message = "Chỉ số phải là số nguyên")
        BigDecimal oldFinalValue,
        @Min(value = 0, message = "Chỉ số không được âm")
        @Digits(integer = 15, fraction = 0, message = "Chỉ số phải là số nguyên")
        BigDecimal newStartValue,
        Long version) {
}
