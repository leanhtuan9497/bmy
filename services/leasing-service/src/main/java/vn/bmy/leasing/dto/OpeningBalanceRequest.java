package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Trạng thái mở đầu của hợp đồng nhập (8.1b, Q-31, Q-32): cọc đang giữ, số còn nợ kèm diễn giải (bắt buộc khi nợ lớn
 * hơn 0, kiểm ở dịch vụ: 400 {@code OPENING_DEBT_DESCRIPTION_REQUIRED}), tiền thuê đã trả đến hết ngày nào.
 */
public record OpeningBalanceRequest(
        @NotNull(message = "Thiếu số cọc đang giữ") @PositiveOrZero(message = "Cọc đang giữ không được âm")
        Long depositHeldVnd,
        @NotNull(message = "Thiếu số còn nợ") @PositiveOrZero(message = "Số còn nợ không được âm")
        Long openingDebtVnd,
        @Size(max = 500, message = "Diễn giải tối đa 500 ký tự")
        String debtDescription,
        @NotNull(message = "Thiếu ngày tiền thuê đã trả đến")
        LocalDate rentPaidThrough) {
}
