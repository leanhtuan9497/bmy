package vn.bmy.leasing.entity;

import java.time.YearMonth;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/**
 * Con trỏ phí tháng của một hợp đồng (Q-12): phí cố định và phí theo đầu người đã tính đến hết tháng
 * {@link #getFeesChargedThrough()}. Chỉ chốt kỳ ghi (dưới khóa của cơ sở). T không lưu ở đây: suy từ dòng
 * {@code RENT}.
 */
@Entity
@Table(name = "contract_billing_state")
public class ContractBillingState extends Auditable {

    @Id
    @Column(name = "contract_id")
    private UUID contractId;

    @Column(name = "fees_charged_through", nullable = false)
    private String feesChargedThrough;

    protected ContractBillingState() {
    }

    public ContractBillingState(UUID contractId, YearMonth feesChargedThrough) {
        this.contractId = contractId;
        this.feesChargedThrough = feesChargedThrough.toString();
    }

    public void chargeFeesThrough(YearMonth month) {
        this.feesChargedThrough = month.toString();
    }

    public UUID getContractId() { return contractId; }
    public YearMonth getFeesChargedThrough() { return YearMonth.parse(feesChargedThrough); }
}
