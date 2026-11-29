package vn.bmy.leasing.service;

import org.springframework.stereotype.Service;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.leasing.ContractUpserted;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.TenantRepository;

/**
 * Nơi duy nhất dựng và ghi {@code ContractUpserted} (Q-34) vào bảng chờ gửi. Thân tin không mang số giấy tờ, ngày
 * sinh, quốc tịch của khách hay bất cứ gì về người ở cùng ngoài số người (Q-44).
 */
@Service
public class ContractEvents {

    private final OutboxPublisher publisher;
    private final TenantRepository tenants;

    public ContractEvents(OutboxPublisher publisher, TenantRepository tenants) {
        this.publisher = publisher;
        this.tenants = tenants;
    }

    /**
     * Gọi trong giao dịch, sau khi flush (và sau khi ép tăng phiên bản nếu chỉ bảng con đổi), để
     * {@code contract.getVersion()} là số mới: số đó thành {@code aggregateVersion}.
     */
    public void publish(Contract contract) {
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow(
                () -> new IllegalStateException("Hợp đồng trỏ tới khách không tồn tại: " + contract.getId()));
        publisher.publish(RoutingKeys.CONTRACT_UPSERTED, 1, contract.getId(), contract.getVersion(),
                payload(contract, tenant));
    }

    /** Toàn bộ trạng thái hợp đồng cho sự kiện; {@code occupantCount} = 1 (khách đứng tên) + số người ở cùng. */
    static ContractUpserted payload(Contract contract, Tenant tenant) {
        return new ContractUpserted(contract.getId(), contract.getUnitId(), contract.getPropertyId(),
                contract.getOwnerId(), contract.getStatus().name(), contract.getStartDate(), contract.getEndDate(),
                contract.getMoveOutDate(),
                new ContractUpserted.Tenant(tenant.getId(), tenant.getFullName(), tenant.getPhone(), tenant.getEmail()),
                1 + contract.getOccupants().size(),
                new ContractUpserted.Residence(contract.getResidenceStatus().name(),
                        contract.getResidenceRegisteredOn()));
    }
}
