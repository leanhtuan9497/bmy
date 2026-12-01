package vn.bmy.leasing.service;

import org.springframework.stereotype.Service;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.leasing.OpeningBalanceUpserted;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.OpeningBalance;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.TenantRepository;

/**
 * Nơi duy nhất dựng và ghi {@code OpeningBalanceUpserted} (Q-34) vào bảng chờ gửi. Ngoài tên khách, thân tin không
 * mang dữ liệu cá nhân.
 */
@Service
public class OpeningBalanceEvents {

    private final OutboxPublisher publisher;
    private final TenantRepository tenants;

    public OpeningBalanceEvents(OutboxPublisher publisher, TenantRepository tenants) {
        this.publisher = publisher;
        this.tenants = tenants;
    }

    /**
     * Gọi trong giao dịch, sau khi flush, để {@code balance.getVersion()} là số mới: số đó thành
     * {@code aggregateVersion} (bộ đếm riêng của số dư, không phải của hợp đồng).
     */
    public void publish(OpeningBalance balance, Contract contract) {
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow(
                () -> new IllegalStateException("Hợp đồng trỏ tới khách không tồn tại: " + contract.getId()));
        publisher.publish(RoutingKeys.OPENING_BALANCE_UPSERTED, 1, contract.getId(), balance.getVersion(),
                payload(balance, contract, tenant));
    }

    static OpeningBalanceUpserted payload(OpeningBalance balance, Contract contract, Tenant tenant) {
        return new OpeningBalanceUpserted(contract.getId(), contract.getUnitId(), contract.getPropertyId(),
                contract.getOwnerId(), balance.getDepositHeldVnd(), balance.getOpeningDebtVnd(),
                balance.getDebtDescription(), balance.getRentPaidThrough(), balance.getStatus().name(),
                tenant.getFullName());
    }
}
