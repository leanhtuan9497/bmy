package vn.bmy.leasing.dto;

import java.util.UUID;

import vn.bmy.leasing.entity.SettlementLine;
import vn.bmy.leasing.entity.SettlementLineType;

/** Một dòng nhập tay của quyết toán. */
public record SettlementLineResponse(UUID id, UUID contractId, int position, SettlementLineType type,
                                     String description, long amountVnd, String reason, UUID handoverItemId,
                                     long version) {

    public static SettlementLineResponse of(SettlementLine line) {
        return new SettlementLineResponse(line.getId(), line.getContractId(), line.getPosition(), line.getType(),
                line.getDescription(), line.getAmountVnd(), line.getReason(), line.getHandoverItemId(),
                line.getVersion());
    }
}
