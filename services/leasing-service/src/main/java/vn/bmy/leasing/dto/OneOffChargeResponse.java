package vn.bmy.leasing.dto;

import java.util.UUID;

import vn.bmy.leasing.entity.OneOffCharge;
import vn.bmy.leasing.entity.OneOffKind;

/** Một khoản phát sinh. {@code unitCode}, {@code tenantName} chỉ có ở danh sách của kỳ (null khi thêm, sửa). */
public record OneOffChargeResponse(UUID id, UUID contractId, UUID periodId, OneOffKind kind, String description,
                                   long amountVnd, String reason, UUID ticketId, String unitCode, String tenantName,
                                   long version) {

    public static OneOffChargeResponse of(OneOffCharge charge) {
        return of(charge, null, null);
    }

    public static OneOffChargeResponse of(OneOffCharge charge, String unitCode, String tenantName) {
        return new OneOffChargeResponse(charge.getId(), charge.getContractId(), charge.getPeriodId(),
                charge.getKind(), charge.getDescription(), charge.getAmountVnd(), charge.getReason(),
                charge.getTicketId(), unitCode, tenantName, charge.getVersion());
    }
}
