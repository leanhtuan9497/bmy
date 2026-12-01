package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.ContractActivationResponse;
import vn.bmy.leasing.dto.FirstReceivableResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.Occupancy;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.exception.OccupancyOverlap;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.OccupancyRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Kích hoạt hợp đồng nháp (8.1 bước 2 và 3; Q-06, Q-12, Q-13, Q-25, Q-35): giữ chỗ trên lịch phòng, lưu bản tính hóa
 * đơn đầu, đổi trạng thái và phát {@code ContractUpserted} rồi {@code ReceivableCalculated}, trong một giao dịch.
 *
 * <p>Chồng lịch do database quyết (ràng buộc {@code occupancy_no_overlap}), không đọc trước để kiểm. Các kích hoạt
 * trên cùng một phòng chạy lần lượt nhờ khóa dòng bản sao phòng ({@code unit_copy ... for update}): nhờ đó kiểm
 * "phòng còn hợp đồng đã hết hạn chưa xử lý" (Q-25), mà ràng buộc lịch không thấy, không bị hai giao dịch cùng vượt.
 * Sau đó lấy khóa cơ sở ({@link PropertyLock}) trước khi đọc kỳ đã chốt, để không đan xen với chốt kỳ.
 */
@Service
public class ActivationService {

    static final String CONTRACT_INCOMPLETE = "CONTRACT_INCOMPLETE";

    private final ContractRepository contracts;
    private final UnitCopyRepository units;
    private final TenantRepository tenants;
    private final OccupancyRepository occupancies;
    private final ReceivableRepository receivables;
    private final FirstInvoicePreviewService firstInvoices;
    private final ContractService contractService;
    private final ContractEvents contractEvents;
    private final ReceivableEvents receivableEvents;
    private final PropertyLock propertyLock;
    private final Clock clock;

    public ActivationService(ContractRepository contracts, UnitCopyRepository units, TenantRepository tenants,
            OccupancyRepository occupancies, ReceivableRepository receivables, FirstInvoicePreviewService firstInvoices,
            ContractService contractService, ContractEvents contractEvents, ReceivableEvents receivableEvents,
            PropertyLock propertyLock, Clock clock) {
        this.contracts = contracts;
        this.units = units;
        this.tenants = tenants;
        this.occupancies = occupancies;
        this.receivables = receivables;
        this.firstInvoices = firstInvoices;
        this.contractService = contractService;
        this.contractEvents = contractEvents;
        this.receivableEvents = receivableEvents;
        this.propertyLock = propertyLock;
        this.clock = clock;
    }

    /**
     * Một giao dịch: khóa hợp đồng (for update), kiểm, chèn dòng lịch, tính và lưu bản tính {@code FIRST}
     * ({@code calcNo} 1), đổi trạng thái, phát {@code ContractUpserted} rồi {@code ReceivableCalculated}. Bản tính
     * không có dòng nào thì không lưu, không phát (Q-51). Trả luôn phản hồi đầy đủ, dựng trong giao dịch này.
     *
     * <p>Thứ tự kiểm: phiên bản (409 {@code CONCURRENT_UPDATE}); nháp (409 {@code CONTRACT_NOT_DRAFT}); ngày kết thúc
     * không trước hôm nay (409 {@code CONTRACT_ALREADY_EXPIRED}; kết thúc đúng hôm nay vẫn được); bản sao phòng
     * có và đang dùng (409 {@code UNIT_INACTIVE}; khóa dòng bản sao); khách có điện thoại hoặc email, có giai đoạn giá
     * (409 {@code CONTRACT_INCOMPLETE}); phòng không còn hợp đồng khác {@code ACTIVE} đã qua ngày kết thúc (409
     * {@code UNIT_HAS_EXPIRED_CONTRACT}); dòng lịch không chồng (409 {@code OCCUPANCY_OVERLAP}).
     */
    @Transactional
    public ContractActivationResponse activate(UUID contractId, long version) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(
                () -> new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        if (contract.getVersion() != version) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_DRAFT", "Chỉ kích hoạt được hợp đồng nháp");
        }
        LocalDate today = LocalDate.now(clock);
        if (contract.getEndDate() != null && contract.getEndDate().isBefore(today)) {
            // Kích hoạt nó sẽ tạo đúng tình trạng "đã hết hạn, chưa xử lý" mà Q-25 chặn; hợp đồng đã xong đi đường nhập.
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_ALREADY_EXPIRED",
                    "Hợp đồng đã qua ngày kết thúc. Sửa ngày kết thúc trước khi kích hoạt.");
        }
        UnitCopyResponse unit = units.findByIdForUpdate(contract.getUnitId()).filter(UnitCopyResponse::active)
                .orElseThrow(() -> new DomainException(HttpStatus.CONFLICT, "UNIT_INACTIVE",
                        "Phòng đã ngừng dùng, không kích hoạt hợp đồng được"));
        // Khóa cơ sở (sau dòng hợp đồng và dòng bản sao phòng, trước khi đọc kỳ đã chốt): kích hoạt và chốt kỳ của cùng
        // cơ sở chạy lần lượt, nên tháng tiền thuê được gán vào kỳ đang chốt nằm ở đúng một bản tính (phán quyết R2).
        propertyLock.acquire(unit.propertyId());
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow(
                () -> new IllegalStateException("Hợp đồng trỏ tới khách không tồn tại: " + contractId));
        if (tenant.getPhone() == null && tenant.getEmail() == null) {
            throw new DomainException(HttpStatus.CONFLICT, CONTRACT_INCOMPLETE,
                    "Khách đứng tên chưa có số điện thoại hoặc email");
        }
        if (contract.getRentPeriods().isEmpty()) {
            throw new DomainException(HttpStatus.CONFLICT, CONTRACT_INCOMPLETE, "Hợp đồng chưa có giá thuê");
        }
        requireNoExpiredContract(contract, today);

        reserve(contract);
        contract.activate(unit.propertyId(), unit.ownerId(), Instant.now(clock));
        FirstInvoice invoice = firstInvoices.calculate(contract, today);
        Receivable receivable = null;
        if (!invoice.lines().isEmpty()) {
            // Q-51: bản tính không dòng nào (trả sau, cọc 0, kích hoạt đúng hạn) không được tạo và không được phát.
            receivable = new Receivable(contract.getId(), ReceivableKind.FIRST, null, invoice.issueDate(),
                    invoice.dueDate(), true, contract.getSchedule(), invoice.lines().stream()
                            .map(l -> new ReceivableLine.Value(l.type(), l.description(), l.quantity(),
                                    l.unitPriceVnd(), l.amountVnd(), l.periodFrom(), l.periodTo(), null, null, null))
                            .toList());
            receivables.save(receivable);
        }
        contracts.flush();
        contractEvents.publish(contract);
        if (receivable != null) {
            receivableEvents.publish(receivable, contract);
        }
        // Dựng phản hồi ngay trong giao dịch này: không còn lần đọc nào sau khi giao dịch đã xác nhận.
        return new ContractActivationResponse(contractService.view(contract.getId()),
                receivable == null ? null : FirstReceivableResponse.of(receivable));
    }

    /**
     * Q-25 (bổ sung 29/11): phòng còn hợp đồng {@code ACTIVE} khác đã qua ngày kết thúc mà chưa xử lý thì 409
     * {@code UNIT_HAS_EXPIRED_CONTRACT}. Người gọi đã khóa dòng bản sao phòng (kích hoạt, nhập hợp đồng đang chạy).
     */
    void requireNoExpiredContract(Contract contract, LocalDate today) {
        if (contracts.existsByUnitIdAndStatusAndEndDateBeforeAndIdNot(contract.getUnitId(), ContractStatus.ACTIVE,
                today, contract.getId())) {
            throw new DomainException(HttpStatus.CONFLICT, "UNIT_HAS_EXPIRED_CONTRACT",
                    "Phòng còn hợp đồng đã hết hạn chưa xử lý. Gia hạn hoặc báo trả hợp đồng đó trước.");
        }
    }

    /**
     * Chèn dòng lịch và ghi ngay, để database kiểm chồng ngày lúc này. Vi phạm {@code occupancy_no_overlap}: 409
     * {@code OCCUPANCY_OVERLAP}, không nêu hợp đồng kia; giao dịch bị hủy nên không còn gì được ghi. Dùng chung với
     * nhập hợp đồng đang chạy.
     */
    void reserve(Contract contract) {
        try {
            occupancies.saveAndFlush(Occupancy.forContract(contract));
        } catch (DataIntegrityViolationException e) {
            throw OccupancyOverlap.translate(e);
        }
    }
}
