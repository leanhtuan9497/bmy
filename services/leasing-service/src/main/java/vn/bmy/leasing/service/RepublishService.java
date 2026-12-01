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

import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.OpeningBalance;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.OpeningBalanceRepository;
import vn.bmy.leasing.repository.ReceivableRepository;

/**
 * Phát lại trạng thái hiện tại của mọi hợp đồng (mọi trạng thái), mọi kỳ và mọi bản tính hiện hành (Q-38), cho dịch vụ mới
 * đưa vào chạy. Mỗi sự kiện mang số phiên bản đang lưu ({@code version} của hợp đồng và kỳ, {@code calcNo} của bản tính),
 * không tăng, nên bên nhận đã có bản sao coi là phát lại vô hại (Q-37). Từ kế hoạch 2e (việc 4) thêm mọi số dư mở đầu
 * (cả bản đã hủy) với {@code version} đang lưu.
 */
@Service
public class RepublishService {

    /** Số bản ghi đã phát lại theo từng loại. */
    public record Result(int contracts, int periods, int receivables, int openingBalances) {
    }

    private static final Sort BY_ID = Sort.by("id");

    private final ContractRepository contracts;
    private final BillingPeriodRepository periods;
    private final ReceivableRepository receivables;
    private final ContractEvents contractEvents;
    private final BillingPeriodEvents periodEvents;
    private final ReceivableEvents receivableEvents;
    private final OpeningBalanceRepository openingBalances;
    private final OpeningBalanceEvents openingBalanceEvents;

    public RepublishService(ContractRepository contracts, BillingPeriodRepository periods,
            ReceivableRepository receivables, BillingPeriodEvents periodEvents,
            ContractEvents contractEvents, ReceivableEvents receivableEvents,
            OpeningBalanceRepository openingBalances, OpeningBalanceEvents openingBalanceEvents) {
        this.openingBalances = openingBalances;
        this.openingBalanceEvents = openingBalanceEvents;
        this.contracts = contracts;
        this.periods = periods;
        this.receivables = receivables;
        this.periodEvents = periodEvents;
        this.contractEvents = contractEvents;
        this.receivableEvents = receivableEvents;
    }

    /**
     * Một giao dịch: ghi mọi sự kiện vào bảng chờ gửi: hợp đồng, rồi kỳ, rồi bản tính (kể cả bản đã hủy), rồi số dư mở
     * đầu, mỗi loại theo mã.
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
        List<BillingPeriod> allPeriods = periods.findAll(BY_ID);
        for (BillingPeriod period : allPeriods) {
            periodEvents.publish(period);
        }
        List<Receivable> allReceivables = receivables.findAll(BY_ID);
        for (Receivable receivable : allReceivables) {
            receivableEvents.publish(receivable, byId.get(receivable.getContractId()));
        }
        // Q-38 (kế hoạch 2e, việc 4): mọi số dư mở đầu, cả bản đã hủy, với phiên bản đang lưu. publish ghi và flush số
        // dư, nhưng số dư không đổi nên không có câu lệnh nào và phiên bản giữ nguyên.
        List<OpeningBalance> allBalances = openingBalances.findAll(Sort.by("contractId"));
        for (OpeningBalance balance : allBalances) {
            openingBalanceEvents.publish(balance, byId.get(balance.getContractId()));
        }
        return new Result(allContracts.size(), allPeriods.size(), allReceivables.size(), allBalances.size());
    }
}
