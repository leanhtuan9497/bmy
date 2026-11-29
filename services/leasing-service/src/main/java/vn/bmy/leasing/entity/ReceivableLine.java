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

/**
 * Một dòng của bản tính (loại theo Q-34: {@code RENT}, {@code DEPOSIT}, ...). Dòng tiền thuê có khoảng ngày
 * [{@code periodFrom}, {@code periodTo}], hai đầu đều tính; ràng buộc {@code receivable_line_rent_no_overlap} cấm hai
 * dòng tiền thuê của cùng hợp đồng chồng ngày (Q-12). {@code contractId} chép từ bản tính cho ràng buộc đó.
 */
@Entity
@Table(name = "receivable_line")
public class ReceivableLine extends Auditable {

    /** Nội dung một dòng; khoảng ngày, đồng hồ và chỉ số có thể null. */
    public record Value(String type, String description, Long quantity, Long unitPriceVnd, long amountVnd,
                        LocalDate periodFrom, LocalDate periodTo, UUID meterId, Long readingFrom, Long readingTo) {
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "receivable_id", nullable = false, updatable = false)
    private Receivable receivable;

    @Column(name = "contract_id", nullable = false, updatable = false)
    private UUID contractId;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private String type;

    @Column(nullable = false)
    private String description;

    private Long quantity;

    @Column(name = "unit_price_vnd")
    private Long unitPriceVnd;

    @Column(name = "amount_vnd", nullable = false)
    private long amountVnd;

    @Column(name = "period_from")
    private LocalDate periodFrom;

    @Column(name = "period_to")
    private LocalDate periodTo;

    @Column(name = "meter_id")
    private UUID meterId;

    @Column(name = "reading_from")
    private Long readingFrom;

    @Column(name = "reading_to")
    private Long readingTo;

    protected ReceivableLine() {
    }

    ReceivableLine(Receivable receivable, int position, Value value) {
        this.id = UUID.randomUUID();
        this.receivable = receivable;
        this.contractId = receivable.getContractId();
        this.position = position;
        this.type = value.type();
        this.description = value.description();
        this.quantity = value.quantity();
        this.unitPriceVnd = value.unitPriceVnd();
        this.amountVnd = value.amountVnd();
        this.periodFrom = value.periodFrom();
        this.periodTo = value.periodTo();
        this.meterId = value.meterId();
        this.readingFrom = value.readingFrom();
        this.readingTo = value.readingTo();
    }

    public Value toValue() {
        return new Value(type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo, meterId,
                readingFrom, readingTo);
    }

    public UUID getId() { return id; }
    public int getPosition() { return position; }
}
