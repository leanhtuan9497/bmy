package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.time.YearMonth;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Sửa số dư mở đầu của hợp đồng nhập (kế hoạch 2e, việc 4; Q-32): thay cả bốn giá trị như lúc nhập, cộng con trỏ phí
 * ({@code feesChargedThrough}, dạng {@code yyyy-MM}; bỏ trống là giữ nguyên). {@code version} là phiên bản của số dư
 * mở đầu (không phải của hợp đồng), Q-41.
 */
public record OpeningBalanceEditRequest(
        @NotNull(message = "Thiếu số cọc đang giữ") @PositiveOrZero(message = "Cọc đang giữ không được âm")
        Long depositHeldVnd,
        @NotNull(message = "Thiếu số còn nợ") @PositiveOrZero(message = "Số còn nợ không được âm")
        Long openingDebtVnd,
        @Size(max = 500, message = "Diễn giải tối đa 500 ký tự")
        String debtDescription,
        @NotNull(message = "Thiếu ngày tiền thuê đã trả đến")
        LocalDate rentPaidThrough,
        YearMonth feesChargedThrough,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
