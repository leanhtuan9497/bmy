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
 * Một dòng nhập tay của quyết toán trả phòng (Q-24): bồi thường, hoàn, phạt, điều chỉnh. Thứ tự theo
 * {@code position}. Việc kiểm giá trị (dấu theo loại, lý do, hạng mục) làm ở {@code SettlementService}; bảng có ràng
 * buộc kiểm lặp lại.
 */
@Entity
@Table(name = "settlement_line")
public class SettlementLine extends Auditable {

    @Id
    private UUID id;

    @Column(name = "contract_id", nullable = false, updatable = false)
    private UUID contractId;

    @Column(nullable = false, updatable = false)
    private int position;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SettlementLineType type;

    @Column(nullable = false)
    private String description;

    @Column(name = "amount_vnd", nullable = false)
    private long amountVnd;

    private String reason;

    @Column(name = "handover_item_id")
    private UUID handoverItemId;

    @Version
    private Long version;

    protected SettlementLine() {
    }

    public SettlementLine(UUID contractId, int position, SettlementLineType type, String description, long amountVnd,
            String reason, UUID handoverItemId) {
        this.id = UUID.randomUUID();
        this.contractId = contractId;
        this.position = position;
        apply(type, description, amountVnd, reason, handoverItemId);
    }

    /** Ghi đè các trường sửa được (đã chuẩn hóa). Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(SettlementLineType type, String description, long amountVnd, String reason,
            UUID handoverItemId) {
        boolean changed = this.type != type || !Objects.equals(this.description, description)
                || this.amountVnd != amountVnd || !Objects.equals(this.reason, reason)
                || !Objects.equals(this.handoverItemId, handoverItemId);
        this.type = type;
        this.description = description;
        this.amountVnd = amountVnd;
        this.reason = reason;
        this.handoverItemId = handoverItemId;
        return changed;
    }

    public UUID getId() { return id; }
    public UUID getContractId() { return contractId; }
    public int getPosition() { return position; }
    public SettlementLineType getType() { return type; }
    public String getDescription() { return description; }
    public long getAmountVnd() { return amountVnd; }
    public String getReason() { return reason; }
    public UUID getHandoverItemId() { return handoverItemId; }
    public Long getVersion() { return version; }
}
