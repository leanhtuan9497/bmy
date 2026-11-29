package vn.bmy.leasing.entity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/**
 * Ghi đè một khoản phí của cơ sở cho riêng một hợp đồng (7.3). {@link FeeOverrideMode#EXCLUDED}: bỏ khoản phí.
 * {@link FeeOverrideMode#OVERRIDE}: đổi số lượng ({@code quantity}, chỉ kiểu {@code FIXED}) và/hoặc đơn giá có ngày
 * hiệu lực ({@link #getRates()}, Q-17). Trên nháp, đổi thì {@link Contract} thay cả ghi đè; trên hợp đồng đang chạy,
 * ghi đè cùng cách được sửa tại chỗ ({@link #revise}: số lượng đổi được, đơn giá chỉ thêm).
 */
@Entity
@Table(name = "contract_fee_override")
public class ContractFeeOverride extends Auditable {

    /** Một đơn giá ghi đè: kiểu bậc thang dùng {@code tiers}, kiểu khác dùng {@code unitPriceVnd}. */
    public record Rate(LocalDate effectiveFrom, Long unitPriceVnd, List<FeeTier> tiers) {
    }

    /** Giá trị của một ghi đè; {@code rates} không null, xếp theo ngày hiệu lực tăng dần. */
    public record Value(UUID feeItemId, FeeOverrideMode mode, Integer quantity, List<Rate> rates) {
        public Value {
            rates = rates == null ? List.of()
                    : rates.stream().sorted(Comparator.comparing(Rate::effectiveFrom)).toList();
        }
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false, updatable = false)
    private Contract contract;

    @Column(name = "fee_item_id", nullable = false, updatable = false)
    private UUID feeItemId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private FeeOverrideMode mode;

    /** Sửa được trên hợp đồng đang chạy ({@link #revise}); đơn giá thì chỉ thêm. */
    private Integer quantity;

    /** Dòng {@code fee_rate} có {@code contract_fee_override_id} trỏ về đây ({@code fee_item_id} null). */
    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "contract_fee_override_id", nullable = false, updatable = false)
    @OrderBy("effectiveFrom")
    private List<FeeRate> rates = new ArrayList<>();

    protected ContractFeeOverride() {
    }

    ContractFeeOverride(Contract contract, Value value) {
        this.id = UUID.randomUUID();
        this.contract = contract;
        this.feeItemId = value.feeItemId();
        this.mode = value.mode();
        this.quantity = value.quantity();
        value.rates().forEach(r -> rates.add(FeeRate.forOverride(r.effectiveFrom(), r.unitPriceVnd(), r.tiers())));
    }

    /**
     * Ngày hiệu lực đầu tiên mà {@code value} mang một đơn giá khác đơn giá đã lưu cùng ngày (đơn giá đã lưu không sửa
     * được, Q-17); rỗng nếu không có.
     */
    public Optional<LocalDate> conflictingRateDate(Value value) {
        return value.rates().stream()
                .filter(r -> storedRate(r.effectiveFrom()).filter(s -> !sameRate(s, r)).isPresent())
                .map(Rate::effectiveFrom).findFirst();
    }

    /** {@code true} nếu {@link #revise} với {@code value} sẽ đổi gì. */
    public boolean differsFrom(Value value) {
        return !Objects.equals(quantity, value.quantity()) || !newRates(value).isEmpty();
    }

    /**
     * Sửa ghi đè cùng cách ({@code mode}) trên hợp đồng đang chạy: đặt số lượng của {@code value}, thêm các đơn giá có
     * ngày hiệu lực chưa có; đơn giá đã lưu giữ nguyên, kể cả khi {@code value} không nhắc tới (Q-17). Người gọi đã
     * kiểm {@link #conflictingRateDate}.
     */
    public void revise(Value value) {
        this.quantity = value.quantity();
        newRates(value).forEach(r -> rates.add(FeeRate.forOverride(r.effectiveFrom(), r.unitPriceVnd(), r.tiers())));
    }

    private List<Rate> newRates(Value value) {
        return value.rates().stream().filter(r -> storedRate(r.effectiveFrom()).isEmpty()).toList();
    }

    private Optional<FeeRate> storedRate(LocalDate effectiveFrom) {
        return rates.stream().filter(s -> s.getEffectiveFrom().equals(effectiveFrom)).findFirst();
    }

    private static boolean sameRate(FeeRate stored, Rate rate) {
        return Objects.equals(stored.getUnitPriceVnd(), rate.unitPriceVnd())
                && Objects.equals(stored.getTiers(), rate.tiers());
    }

    Value toValue() {
        return new Value(feeItemId, mode, quantity,
                rates.stream().map(r -> new Rate(r.getEffectiveFrom(), r.getUnitPriceVnd(), r.getTiers())).toList());
    }

    public UUID getId() { return id; }
    public UUID getFeeItemId() { return feeItemId; }
    public FeeOverrideMode getMode() { return mode; }
    public Integer getQuantity() { return quantity; }
    public List<FeeRate> getRates() { return rates; }
}
