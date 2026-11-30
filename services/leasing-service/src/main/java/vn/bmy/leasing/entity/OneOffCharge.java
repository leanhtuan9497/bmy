package vn.bmy.leasing.entity;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;

/**
 * Khoản phát sinh của một hợp đồng trong một kỳ (Q-21): diễn giải, số tiền khác 0 (âm là giảm trừ và phải có lý do),
 * mã sự cố tùy chọn. Việc kiểm giá trị làm ở {@code OneOffChargeService}; bảng có ràng buộc kiểm lặp lại.
 */
@Entity
@Table(name = "one_off_charge")
public class OneOffCharge extends Auditable {

    @Id
    private UUID id;

    @Column(name = "contract_id", nullable = false, updatable = false)
    private UUID contractId;

    @Column(name = "period_id", nullable = false, updatable = false)
    private UUID periodId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OneOffKind kind;

    @Column(nullable = false)
    private String description;

    @Column(name = "amount_vnd", nullable = false)
    private long amountVnd;

    private String reason;

    @Column(name = "ticket_id")
    private UUID ticketId;

    /** Quyết toán đã thu khoản này (kế hoạch 2d, việc 7); null khi chưa. Có rồi thì không sửa, không xóa được. */
    @Column(name = "settlement_receivable_id")
    private UUID settlementReceivableId;

    @Version
    private Long version;

    protected OneOffCharge() {
    }

    public OneOffCharge(UUID contractId, UUID periodId, OneOffKind kind, String description, long amountVnd,
            String reason, UUID ticketId) {
        this.id = UUID.randomUUID();
        this.contractId = contractId;
        this.periodId = periodId;
        apply(kind, description, amountVnd, reason, ticketId);
    }

    /** Ghi đè các trường sửa được (đã chuẩn hóa). Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(OneOffKind kind, String description, long amountVnd, String reason, UUID ticketId) {
        boolean changed = this.kind != kind || !Objects.equals(this.description, description)
                || this.amountVnd != amountVnd || !Objects.equals(this.reason, reason)
                || !Objects.equals(this.ticketId, ticketId);
        this.kind = kind;
        this.description = description;
        this.amountVnd = amountVnd;
        this.reason = reason;
        this.ticketId = ticketId;
        return changed;
    }

    /**
     * Ghi nhận quyết toán {@code receivableId} đã thu khoản này (phiên bản tăng: lần sửa đang chạy song song gặp
     * {@code @Version} và nhận 409).
     */
    public void settledBy(UUID receivableId) {
        this.settlementReceivableId = receivableId;
    }

    public UUID getSettlementReceivableId() { return settlementReceivableId; }
    public UUID getId() { return id; }
    public UUID getContractId() { return contractId; }
    public UUID getPeriodId() { return periodId; }
    public OneOffKind getKind() { return kind; }
    public String getDescription() { return description; }
    public long getAmountVnd() { return amountVnd; }
    public String getReason() { return reason; }
    public UUID getTicketId() { return ticketId; }
    public Long getVersion() { return version; }
}
