package vn.bmy.leasing.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.ReceivableRepository;

/**
 * Phát lại trạng thái hiện tại của mọi hợp đồng (mọi trạng thái) và mọi bản tính hiện hành (Q-38), cho dịch vụ mới
 * đưa vào chạy. Mỗi sự kiện mang số phiên bản đang lưu ({@code version} của hợp đồng, {@code calcNo} của bản tính),
 * không tăng, nên bên nhận đã có bản sao coi là phát lại vô hại (Q-37). Kỳ và số dư mở đầu thêm ở kế hoạch 2c, 2e.
 */
@Service
public class RepublishService {

    /** Số bản ghi đã phát lại theo từng loại. */
    public record Result(int contracts, int receivables) {
    }

    private static final Sort BY_ID = Sort.by("id");

    private final ContractRepository contracts;
    private final ReceivableRepository receivables;
    private final ContractEvents contractEvents;
    private final ReceivableEvents receivableEvents;

    public RepublishService(ContractRepository contracts, ReceivableRepository receivables,
            ContractEvents contractEvents, ReceivableEvents receivableEvents) {
        this.contracts = contracts;
        this.receivables = receivables;
        this.contractEvents = contractEvents;
        this.receivableEvents = receivableEvents;
    }

    /**
     * Một giao dịch: ghi mọi sự kiện vào bảng chờ gửi, hợp đồng trước rồi bản tính, mỗi loại theo mã.
     *
     * <p>REPEATABLE READ: mọi câu đọc (kể cả đọc lười người ở cùng, khách, dòng của bản tính) thấy cùng một ảnh chụp,
     * nên sự kiện mang số phiên bản nào thì mang đúng trạng thái của phiên bản đó. Không đặt {@code readOnly} vì giao
     * dịch ghi bảng chờ gửi. Không thực thể nào bị sửa nên Hibernate không ghi gì xuống bảng nghiệp vụ.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Result republishAll() {
        List<Contract> allContracts = contracts.findAll(BY_ID);
        for (Contract contract : allContracts) {
            contractEvents.publish(contract);
        }
        Map<UUID, Contract> byId = allContracts.stream().collect(Collectors.toMap(Contract::getId, Function.identity()));
        List<Receivable> allReceivables = receivables.findAll(BY_ID);
        for (Receivable receivable : allReceivables) {
            receivableEvents.publish(receivable, byId.get(receivable.getContractId()));
        }
        return new Result(allContracts.size(), allReceivables.size());
    }
}
