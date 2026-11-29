package vn.bmy.property.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.leasing.ContractUpserted;
import vn.bmy.property.repository.ContractCopyRepository;
import vn.bmy.property.repository.UnitRepository;

/**
 * Áp {@code ContractUpserted} vào bản sao hợp đồng (Q-47). Không giả định phòng đã có ở đây.
 *
 * <p>Hợp đồng có hiệu lực ({@code ACTIVE}) đến cho một phòng đã ngừng dùng (ngừng dùng lọt trước khi tin tới): vẫn ghi
 * bản sao, ghi một dòng {@code WARN} (chỉ mã hợp đồng và mã phòng) và tăng {@value #ON_INACTIVE_UNIT}; không tự dùng
 * lại phòng. Người vận hành xem và xử lý tay. Thứ tự khóa: dòng {@code contract_copy} (lệnh ghi) rồi dòng {@code unit}
 * ({@code for share}); ngừng dùng phòng khóa {@code unit} rồi chỉ đọc {@code contract_copy}, nên không có vòng chờ.
 */
@Service
public class ContractCopyService {

    static final String ON_INACTIVE_UNIT = "bmy.property.contract.on.inactive.unit";

    private static final Logger log = LoggerFactory.getLogger(ContractCopyService.class);

    private final ContractCopyRepository contracts;
    private final UnitRepository units;
    private final Counter onInactiveUnit;

    public ContractCopyService(ContractCopyRepository contracts, UnitRepository units, MeterRegistry meters) {
        this.contracts = contracts;
        this.units = units;
        this.onInactiveUnit = Counter.builder(ON_INACTIVE_UNIT)
                .description("Hợp đồng có hiệu lực nhận được cho phòng đã ngừng dùng")
                .register(meters);
    }

    /** @return {@code true} khi đã ghi; {@code false} khi tin cũ hơn bản đang giữ */
    public boolean applyContract(EventEnvelope<ContractUpserted> event) {
        ContractUpserted contract = event.payload();
        if (!contracts.upsert(contract, event.aggregateVersion())) {
            return false;
        }
        // Sau lệnh ghi, khóa chia sẻ dòng phòng: một lần ngừng dùng đang chạy (giữ for update) xác nhận xong thì mới
        // đọc, nên không lọt trường hợp "ngừng dùng đã kiểm, chưa xác nhận" (xem UnitService.deactivate).
        if ("ACTIVE".equals(contract.status())
                && Boolean.FALSE.equals(units.findActiveForShare(contract.unitId()))) {
            log.warn("Hợp đồng có hiệu lực trên phòng đã ngừng dùng: hợp đồng {}, phòng {}", contract.contractId(),
                    contract.unitId());
            onInactiveUnit.increment();
        }
        return true;
    }
}
