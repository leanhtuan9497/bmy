package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Mở tay một kỳ: mã kỳ dạng {@code 2026-11}. */
public record PeriodOpenRequest(
        @NotNull(message = "Thiếu kỳ")
        @Pattern(regexp = "^[0-9]{4}-(0[1-9]|1[0-2])$", message = "Kỳ phải có dạng yyyy-MM")
        String periodMonth) {
}
