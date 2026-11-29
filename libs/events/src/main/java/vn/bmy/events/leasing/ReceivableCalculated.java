package vn.bmy.events.leasing;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Khoản khách phải trả được tính (hoặc tính lại, hoặc hủy). {@code kind}: FIRST, PERIOD hoặc SETTLEMENT.
 * {@code periodMonth} dạng "2026-11", {@code null} với FIRST và SETTLEMENT. Tiền tính bằng đồng.
 */
public record ReceivableCalculated(UUID receivableId, UUID contractId, UUID unitId, UUID propertyId,
                                   UUID ownerId, String kind, UUID periodId, String periodMonth, int calcNo,
                                   LocalDate issueDate, LocalDate dueDate, boolean issueImmediately,
                                   boolean voided, String tenantName, String unitName, String reason,
                                   List<Line> lines) {
    /**
     * Một dòng của khoản phải thu. {@code type}: RENT, DEPOSIT, DEPOSIT_TOPUP, ELECTRICITY, WATER, FIXED_FEE,
     * PER_HEAD_FEE, ONE_OFF, DAMAGE, REFUND, PENALTY hoặc ADJUSTMENT.
     */
    public record Line(String type, String description, long quantity, long unitPriceVnd, long amountVnd,
                       LocalDate periodFrom, LocalDate periodTo, UUID meterId, Long readingFrom,
                       Long readingTo) {
    }
}
