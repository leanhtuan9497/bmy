package vn.bmy.leasing.entity;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/**
 * Đơn giá có ngày hiệu lực (Q-17): kiểu bậc thang dùng {@code tiers}, các kiểu khác dùng {@code unitPriceVnd}.
 * Bất biến sau khi tạo. Khóa do Hibernate sinh (id rỗng khi mới) để kiểm toán nhận ra bản mới.
 *
 * <p>Thuộc đúng một trong hai chủ: khoản phí của cơ sở ({@code feeItemId}) hoặc một ghi đè của hợp đồng (cột
 * {@code contract_fee_override_id}, do {@link ContractFeeOverride#getRates()} ghi; khi đó {@code feeItemId} null).
 */
@Entity
@Table(name = "fee_rate")
public class FeeRate extends Auditable {

    @Id
    @GeneratedValue
    private UUID id;

    @Column(name = "fee_item_id", updatable = false)
    private UUID feeItemId;

    @Column(name = "effective_from", nullable = false, updatable = false)
    private LocalDate effectiveFrom;

    @Column(name = "unit_price_vnd", updatable = false)
    private Long unitPriceVnd;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(updatable = false)
    private List<FeeTier> tiers;

    protected FeeRate() {
    }

    public FeeRate(UUID feeItemId, LocalDate effectiveFrom, Long unitPriceVnd, List<FeeTier> tiers) {
        this.feeItemId = feeItemId;
        this.effectiveFrom = effectiveFrom;
        this.unitPriceVnd = unitPriceVnd;
        this.tiers = tiers;
    }

    /** Đơn giá của một ghi đè; chỉ thêm qua {@link ContractFeeOverride}. */
    static FeeRate forOverride(LocalDate effectiveFrom, Long unitPriceVnd, List<FeeTier> tiers) {
        return new FeeRate(null, effectiveFrom, unitPriceVnd, tiers);
    }

    public UUID getId() { return id; }
    public UUID getFeeItemId() { return feeItemId; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public Long getUnitPriceVnd() { return unitPriceVnd; }
    public List<FeeTier> getTiers() { return tiers; }
}
