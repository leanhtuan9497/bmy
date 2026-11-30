package vn.bmy.events.finance;

import java.time.LocalDate;
import java.util.UUID;

/** Tài chính đã tất toán tiền cọc của hợp đồng vào ngày {@code settledOn}. */
public record DepositSettled(UUID contractId, LocalDate settledOn) {
}
