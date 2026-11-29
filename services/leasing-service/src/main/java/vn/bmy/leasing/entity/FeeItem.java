package vn.bmy.leasing.entity;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;

/** Một khoản phí của cơ sở (điện, nước, phí dịch vụ, gửi xe...). Đơn giá nằm ở {@link FeeRate}. */
@Entity
@Table(name = "fee_item")
public class FeeItem extends Auditable {

    @Id
    private UUID id;

    @Column(name = "property_id", nullable = false, updatable = false)
    private UUID propertyId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private FeeKind kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "meter_type", updatable = false)
    private MeterType meterType;

    @Column(name = "default_quantity", nullable = false)
    private int defaultQuantity;

    /** Ngừng áp dụng từ ngày này (Q-17); {@code null} là còn áp dụng. */
    @Column(name = "ended_on")
    private LocalDate endedOn;

    @Version
    private Long version;

    protected FeeItem() {
    }

    public FeeItem(UUID propertyId, String name, FeeKind kind, MeterType meterType, int defaultQuantity) {
        this.id = UUID.randomUUID();
        this.propertyId = propertyId;
        this.name = name;
        this.kind = kind;
        this.meterType = meterType;
        this.defaultQuantity = defaultQuantity;
    }

    /** Đổi tên và số lượng mặc định. Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(String newName, int newDefaultQuantity) {
        boolean changed = !name.equals(newName) || defaultQuantity != newDefaultQuantity;
        this.name = newName;
        this.defaultQuantity = newDefaultQuantity;
        return changed;
    }

    public void end(LocalDate date) {
        this.endedOn = date;
    }

    public boolean isEnded() {
        return endedOn != null;
    }

    public UUID getId() { return id; }
    public UUID getPropertyId() { return propertyId; }
    public String getName() { return name; }
    public FeeKind getKind() { return kind; }
    public MeterType getMeterType() { return meterType; }
    public int getDefaultQuantity() { return defaultQuantity; }
    public LocalDate getEndedOn() { return endedOn; }
    public Long getVersion() { return version; }
}
