package vn.bmy.leasing.entity;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/** Một giai đoạn giá thuê: giá {@code rentVnd} mỗi tháng từ ngày {@code effectiveFrom} (7.2). */
@Entity
@Table(name = "rent_period")
public class RentPeriod extends Auditable {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false, updatable = false)
    private Contract contract;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "rent_vnd", nullable = false)
    private long rentVnd;

    protected RentPeriod() {
    }

    RentPeriod(Contract contract, LocalDate effectiveFrom, long rentVnd) {
        this.id = UUID.randomUUID();
        this.contract = contract;
        this.effectiveFrom = effectiveFrom;
        this.rentVnd = rentVnd;
    }

    /** Đổi ngày và giá (chỉ dùng cho giai đoạn đầu của hợp đồng nháp). Trả {@code true} nếu có gì đổi. */
    boolean set(LocalDate newEffectiveFrom, long newRentVnd) {
        boolean changed = !effectiveFrom.equals(newEffectiveFrom) || rentVnd != newRentVnd;
        this.effectiveFrom = newEffectiveFrom;
        this.rentVnd = newRentVnd;
        return changed;
    }

    public UUID getId() { return id; }
    public LocalDate getEffectiveFrom() { return effectiveFrom; }
    public long getRentVnd() { return rentVnd; }
}
