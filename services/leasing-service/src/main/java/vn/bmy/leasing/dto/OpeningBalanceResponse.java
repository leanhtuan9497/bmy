package vn.bmy.leasing.dto;

import java.time.LocalDate;

import vn.bmy.leasing.entity.OpeningBalance;
import vn.bmy.leasing.entity.OpeningBalanceStatus;

/**
 * Số dư mở đầu của hợp đồng nhập (Q-32). {@code version}: bộ đếm riêng của số dư, bắt đầu từ 0 (phán quyết R1 của
 * 2e); là {@code aggregateVersion} của {@code OpeningBalanceUpserted}.
 */
public record OpeningBalanceResponse(long depositHeldVnd, long openingDebtVnd, String debtDescription,
        LocalDate rentPaidThrough, OpeningBalanceStatus status, Long version) {

    public static OpeningBalanceResponse of(OpeningBalance b) {
        return new OpeningBalanceResponse(b.getDepositHeldVnd(), b.getOpeningDebtVnd(), b.getDebtDescription(),
                b.getRentPaidThrough(), b.getStatus(), b.getVersion());
    }
}
