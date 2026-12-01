package vn.bmy.leasing.entity;

import java.time.LocalDate;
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
 * Số dư mở đầu của hợp đồng nhập từ bên ngoài (Q-32): cọc đang giữ, nợ tồn đầu kỳ (kèm diễn giải) và ngày tiền thuê
 * đã đóng tới. Khóa chính là mã hợp đồng. {@code version} là {@code aggregateVersion} của
 * {@code OpeningBalanceUpserted}: bộ đếm riêng của số dư, bắt đầu ở 0.
 */
@Entity
@Table(name = "opening_balance")
public class OpeningBalance extends Auditable {

    @Id
    @Column(name = "contract_id")
    private UUID contractId;

    @Column(name = "deposit_held_vnd", nullable = false)
    private long depositHeldVnd;

    @Column(name = "opening_debt_vnd", nullable = false)
    private long openingDebtVnd;

    /** Bắt buộc khi nợ lớn hơn 0; {@code null} khi không nợ. */
    @Column(name = "debt_description", length = 500)
    private String debtDescription;

    @Column(name = "rent_paid_through", nullable = false)
    private LocalDate rentPaidThrough;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OpeningBalanceStatus status;

    @Version
    private Long version;

    protected OpeningBalance() {
    }

    /** Số dư mới, trạng thái {@code ACTIVE}. Dịch vụ kiểm đầu vào trước; ràng buộc cơ sở dữ liệu là chỗ dựa cuối. */
    public static OpeningBalance create(UUID contractId, long depositHeldVnd, long openingDebtVnd,
            String debtDescription, LocalDate rentPaidThrough) {
        OpeningBalance balance = new OpeningBalance();
        balance.contractId = contractId;
        balance.status = OpeningBalanceStatus.ACTIVE;
        balance.set(depositHeldVnd, openingDebtVnd, debtDescription, rentPaidThrough);
        return balance;
    }

    /** Ghi đè các giá trị. Trả {@code true} nếu có gì thay đổi. */
    public boolean set(long depositHeldVnd, long openingDebtVnd, String debtDescription, LocalDate rentPaidThrough) {
        boolean changed = this.depositHeldVnd != depositHeldVnd || this.openingDebtVnd != openingDebtVnd
                || !Objects.equals(this.debtDescription, debtDescription)
                || !Objects.equals(this.rentPaidThrough, rentPaidThrough);
        this.depositHeldVnd = depositHeldVnd;
        this.openingDebtVnd = openingDebtVnd;
        this.debtDescription = debtDescription;
        this.rentPaidThrough = rentPaidThrough;
        return changed;
    }

    /** Hủy số dư (cùng hợp đồng nhập bị hủy). Trả {@code true} nếu trước đó đang {@code ACTIVE}. */
    public boolean cancel() {
        boolean changed = status != OpeningBalanceStatus.CANCELLED;
        status = OpeningBalanceStatus.CANCELLED;
        return changed;
    }

    public UUID getContractId() { return contractId; }
    public long getDepositHeldVnd() { return depositHeldVnd; }
    public long getOpeningDebtVnd() { return openingDebtVnd; }
    public String getDebtDescription() { return debtDescription; }
    public LocalDate getRentPaidThrough() { return rentPaidThrough; }
    public OpeningBalanceStatus getStatus() { return status; }
    public Long getVersion() { return version; }
}
