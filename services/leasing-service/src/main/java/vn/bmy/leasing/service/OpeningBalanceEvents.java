package vn.bmy.leasing.service;

import org.springframework.stereotype.Service;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.leasing.OpeningBalanceUpserted;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.OpeningBalance;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.OpeningBalanceRepository;
import vn.bmy.leasing.repository.TenantRepository;

/**
 * Nơi duy nhất dựng và ghi {@code OpeningBalanceUpserted} (Q-34) vào bảng chờ gửi. Ngoài tên khách, thân tin không
 * mang dữ liệu cá nhân.
 */
@Service
public class OpeningBalanceEvents {

    private final OutboxPublisher publisher;
    private final TenantRepository tenants;
    private final OpeningBalanceRepository balances;

    public OpeningBalanceEvents(OutboxPublisher publisher, TenantRepository tenants,
            OpeningBalanceRepository balances) {
        this.publisher = publisher;
        this.tenants = tenants;
        this.balances = balances;
    }

    /**
     * Gọi trong giao dịch. Tự ghi và flush số dư trước khi đọc phiên bản (phán quyết R1 của 2e: không phụ thuộc người
     * gọi đã flush chưa): số dư mới được chèn với phiên bản 0, số dư vừa sửa mang phiên bản trước + 1. Số đó thành
     * {@code aggregateVersion} (bộ đếm riêng của số dư, bắt đầu từ 0 như hợp đồng; bên nhận coi 0 là phiên bản đầu
     * hợp lệ).
     */
    public void publish(OpeningBalance balance, Contract contract) {
        OpeningBalance saved = balances.saveAndFlush(balance);
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow(
                () -> new IllegalStateException("Hợp đồng trỏ tới khách không tồn tại: " + contract.getId()));
        publisher.publish(RoutingKeys.OPENING_BALANCE_UPSERTED, 1, contract.getId(), saved.getVersion(),
                payload(saved, contract, tenant));
    }

    static OpeningBalanceUpserted payload(OpeningBalance balance, Contract contract, Tenant tenant) {
        return new OpeningBalanceUpserted(contract.getId(), contract.getUnitId(), contract.getPropertyId(),
                contract.getOwnerId(), balance.getDepositHeldVnd(), balance.getOpeningDebtVnd(),
                balance.getDebtDescription(), balance.getRentPaidThrough(), balance.getStatus().name(),
                tenant.getFullName());
    }
}
