package vn.bmy.leasing.service;

import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.ReceivableResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Tính lại bản tính (8.2 "Sửa sai"; Q-08, Q-12, Q-30, Q-39, Q-51): bằng tay ({@link #recalculate}) và tự động trong
 * giao dịch của thao tác đổi dữ liệu ({@link #recalculateUnissued}, {@link #afterPeriodDataChange}).
 *
 * <ul>
 *   <li>Tính lại dùng lịch đã lưu trong bản tính, giữ ngày phát hành, hạn đóng và khoảng ngày tiền thuê; số tiền theo
 *       dữ liệu hiện tại. Hóa đơn đầu: giữ khoảng ngày của từng dòng {@code RENT}, giá tại ngày đầu dòng, cọc theo hợp
 *       đồng. Bản tính kỳ: chạy lại {@link PeriodCalculator} với hai con trỏ nó đã bắt đầu từ
 *       ({@link PeriodInputAssembler#assembleAsOf}).</li>
 *   <li>Kết quả giống hệt (các dòng theo thứ tự và tổng): không ghi, không tăng {@code calcNo}, không sự kiện (chỉ
 *       tắt cờ cần tính lại nếu đang bật). Khác: thay cả bộ dòng, {@code calcNo} + 1, ghi lý do, tắt cờ, phát một
 *       {@code ReceivableCalculated}. Rỗng: bản tính thành hủy, vẫn tăng và phát với {@code voided} (Q-30).</li>
 *   <li>Bản tính đã phát hành: chỉ tính lại bằng tay, chỉ quản trị và bắt buộc lý do. Tự tính lại không đụng nó;
 *       nếu dữ liệu làm nó khác đi thì nó được đánh dấu cần tính lại và trả cho người gọi.</li>
 * </ul>
 *
 * <p>Thứ tự khóa của mọi đường tính lại: dòng hợp đồng ({@code for update}, người gọi giữ) → dòng bản sao phòng (chỉ
 * khi thao tác vốn lấy nó) → khóa cơ sở ({@link PropertyLock}) → các dòng bản tính của hợp đồng ({@code for update},
 * {@link ReceivableRepository#lockOfContract}); "đã phát hành" quyết trên giá trị đọc dưới khóa đó. Chốt kỳ chỉ giữ
 * khóa cơ sở rồi dòng kỳ, không khóa hợp đồng, nên không thể khóa chéo với đường này.
 */
@Service
public class RecalculationService {

    static final String RECEIVABLE_NOT_FOUND = "RECEIVABLE_NOT_FOUND";

    private final ReceivableRepository receivables;
    private final ContractRepository contracts;
    private final BillingPeriodRepository periods;
    private final TenantRepository tenants;
    private final UnitCopyRepository units;
    private final PeriodInputAssembler assembler;
    private final PropertyLock propertyLock;
    private final ReceivableEvents events;

    public RecalculationService(ReceivableRepository receivables, ContractRepository contracts,
            BillingPeriodRepository periods, TenantRepository tenants, UnitCopyRepository units,
            PeriodInputAssembler assembler, PropertyLock propertyLock, ReceivableEvents events) {
        this.receivables = receivables;
        this.contracts = contracts;
        this.periods = periods;
        this.tenants = tenants;
        this.units = units;
        this.assembler = assembler;
        this.propertyLock = propertyLock;
        this.events = events;
    }

    /**
     * Tính lại bằng tay một bản tính. Không có: 404 {@code RECEIVABLE_NOT_FOUND}. Đã phát hành: nhân viên 403
     * {@code FORBIDDEN}; quản trị thiếu lý do (trống hay chỉ khoảng trắng) 400 {@code VALIDATION_FAILED}. Chưa phát
     * hành: quản trị, nhân viên, lý do tùy chọn. Khóa như mọi đường tính lại (hợp đồng tìm bằng mã trước, không nạp
     * bản tính trước khi khóa).
     */
    @Transactional
    public ReceivableResponse recalculate(UUID receivableId, String reason) {
        UUID contractId = receivables.findContractId(receivableId).orElseThrow(RecalculationService::notFound);
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(RecalculationService::notFound);
        Map<UUID, Boolean> issued = lock(contract);
        String why = reason == null || reason.isBlank() ? null : reason.strip();
        boolean wasIssued = issued.getOrDefault(receivableId, false);
        if (wasIssued) {
            if (!currentUserIsAdmin()) {
                throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN,
                        "Bản tính đã phát hành: chỉ quản trị tính lại được");
            }
            if (why == null) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                        "Tính lại bản tính đã phát hành phải có lý do");
            }
        }
        Receivable receivable = receivables.findById(receivableId).orElseThrow(RecalculationService::notFound);
        boolean changed = apply(contract, receivable, compute(contract, receivable), why);
        return response(receivable, contract, wasIssued && !changed);
    }

    /**
     * Tự tính lại mọi bản tính chưa phát hành của hợp đồng (Q-30), theo thứ tự thời gian (hóa đơn đầu, rồi bản tính kỳ
     * theo kỳ), sau khi thao tác của người gọi đã đổi dữ liệu và đã flush. Người gọi đã giữ khóa dòng hợp đồng; hàm này
     * lấy khóa cơ sở rồi khóa các bản tính. Bản tính đã phát hành không bị đụng; bản nào trong số đó sẽ khác đi nếu tính
     * lại thì được đánh dấu cần tính lại và trả về (để phản hồi nêu trong {@code affectedReceivables}).
     */
    public List<Receivable> recalculateUnissued(Contract contract, String reason) {
        Map<UUID, Boolean> issued = lock(contract);
        List<Receivable> affected = new ArrayList<>();
        for (Receivable receivable : load(receivables.idsInOrder(contract.getId()))) {
            List<ReceivableLine.Value> lines = compute(contract, receivable);
            if (!issued.getOrDefault(receivable.getId(), false)) {
                apply(contract, receivable, lines, reason);
            } else if (!receivable.sameAs(lines)) {
                receivable.markNeedsRecalc();
                affected.add(receivable);
            }
        }
        receivables.flush();
        return affected;
    }

    /**
     * Trước khi sửa dữ liệu của các kỳ {@code months} (chỉ số, khoản phát sinh, lần đọc nhận phòng): lấy khóa cơ sở,
     * khóa các bản tính của hợp đồng, và nếu bản tính phủ một trong các kỳ đó đã phát hành thì chỉ quản trị được sửa
     * (Q-30, Q-39; nhân viên: 403 {@code FORBIDDEN}). Người gọi đã giữ khóa dòng hợp đồng.
     */
    public void lockForPeriodData(Contract contract, Collection<YearMonth> months) {
        Map<UUID, Boolean> issued = lock(contract);
        if (currentUserIsAdmin()) {
            return;
        }
        for (YearMonth month : months) {
            receivables.findCovering(contract.getId(), month.toString())
                    .filter(id -> issued.getOrDefault(id, false))
                    .ifPresent(id -> {
                        throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN,
                                "Bản tính kỳ " + month + " của hợp đồng đã phát hành: chỉ quản trị sửa được dữ liệu"
                                        + " của nó");
                    });
        }
    }

    /**
     * Sau khi dữ liệu của các kỳ {@code recalcMonths} đã đổi và đã flush (người gọi đã qua {@link #lockForPeriodData}):
     * bản tính phủ mỗi kỳ đó được tính lại nếu chưa phát hành, được đánh dấu cần tính lại nếu đã phát hành mà sẽ khác
     * đi. Bản tính phủ các kỳ {@code flagMonths} (ví dụ kỳ sau của chỉ số vừa sửa: mốc của nó đổi) chỉ được đánh dấu
     * cần tính lại, không tính, không phát sự kiện (Q-30, không phát dây chuyền).
     */
    public void afterPeriodDataChange(Contract contract, Collection<YearMonth> recalcMonths,
            Collection<YearMonth> flagMonths) {
        Map<UUID, Boolean> issued = lock(contract);
        Set<UUID> recalc = covering(contract.getId(), recalcMonths);
        for (Receivable receivable : load(recalc)) {
            List<ReceivableLine.Value> lines = compute(contract, receivable);
            if (!issued.getOrDefault(receivable.getId(), false)) {
                apply(contract, receivable, lines, null);
            } else if (!receivable.sameAs(lines)) {
                receivable.markNeedsRecalc();
            }
        }
        for (UUID id : covering(contract.getId(), flagMonths)) {
            if (!recalc.contains(id)) {
                receivables.findById(id).orElseThrow().markNeedsRecalc();
            }
        }
        receivables.flush();
    }

    /** Bản tính của một kỳ, theo mã phòng. Kỳ không có: 404 {@code PERIOD_NOT_FOUND}. */
    @Transactional(readOnly = true)
    public List<ReceivableResponse> ofPeriod(UUID periodId) {
        if (!periods.existsById(periodId)) {
            throw new DomainException(HttpStatus.NOT_FOUND, "PERIOD_NOT_FOUND", "Không tìm thấy kỳ");
        }
        List<Receivable> list = receivables.findByPeriodId(periodId);
        Map<UUID, Contract> contractById = new HashMap<>();
        contracts.findAllById(list.stream().map(Receivable::getContractId).distinct().toList())
                .forEach(c -> contractById.put(c.getId(), c));
        Map<UUID, Tenant> tenantById = new HashMap<>();
        tenants.findAllById(contractById.values().stream().map(Contract::getTenantId).distinct().toList())
                .forEach(t -> tenantById.put(t.getId(), t));
        Map<UUID, UnitCopyResponse> unitById = units.findAllById(contractById.values().stream()
                .map(Contract::getUnitId).distinct().toList());
        return list.stream().map(r -> {
            Contract c = contractById.get(r.getContractId());
            UnitCopyResponse unit = unitById.get(c.getUnitId());
            Tenant tenant = tenantById.get(c.getTenantId());
            return ReceivableResponse.of(r, unit == null ? null : unit.code(),
                    tenant == null ? null : tenant.getFullName(), r.isIssued());
        }).sorted(Comparator.comparing(ReceivableResponse::unitCode, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(ReceivableResponse::receivableId)).toList();
    }

    /** Người dùng của yêu cầu có vai trò {@code ADMIN}. */
    static boolean currentUserIsAdmin() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    /** Khóa cơ sở rồi các bản tính của hợp đồng; trả "đã phát hành" của từng bản, đọc dưới khóa. */
    private Map<UUID, Boolean> lock(Contract contract) {
        propertyLock.acquire(contract.getPropertyId());
        Map<UUID, Boolean> issued = new HashMap<>();
        receivables.lockOfContract(contract.getId()).forEach(s -> issued.put(s.getId(), s.getIssued()));
        return issued;
    }

    private Set<UUID> covering(UUID contractId, Collection<YearMonth> months) {
        Set<UUID> ids = new LinkedHashSet<>();
        months.stream().distinct().sorted()
                .forEach(m -> receivables.findCovering(contractId, m.toString()).ifPresent(ids::add));
        return ids;
    }

    /** Các bản tính theo đúng thứ tự của danh sách mã. */
    private List<Receivable> load(Collection<UUID> ids) {
        Map<UUID, Receivable> byId = new HashMap<>();
        receivables.findAllById(ids).forEach(r -> byId.put(r.getId(), r));
        return ids.stream().map(byId::get).toList();
    }

    /** Các dòng mà bản tính sẽ có nếu tính lại bây giờ. */
    private List<ReceivableLine.Value> compute(Contract contract, Receivable receivable) {
        if (receivable.getKind() == ReceivableKind.FIRST) {
            return firstLines(contract, receivable);
        }
        if (receivable.getKind() == ReceivableKind.PERIOD) {
            BillingPeriod period = periods.findById(receivable.getPeriodId()).orElseThrow(
                    () -> new IllegalStateException("Bản tính trỏ tới kỳ không tồn tại: " + receivable.getId()));
            return PeriodCalculator.calculate(assembler.assembleAsOf(contract, period, receivable)).lines();
        }
        throw new IllegalStateException("Chưa tính lại được bản tính loại " + receivable.getKind());
    }

    /**
     * Hóa đơn đầu (Q-12, Q-13, Q-30): cọc theo hợp đồng; mỗi dòng {@code RENT} đã lưu giữ khoảng ngày, tính lại số
     * tiền theo giá tại ngày đầu dòng, chia ngày theo tháng tiền thuê của lịch đã lưu.
     */
    private static List<ReceivableLine.Value> firstLines(Contract contract, Receivable receivable) {
        RentCalendar calendar = new RentCalendar(receivable.getSchedule(), contract.getStartDate());
        List<FirstInvoice.Line> lines = new ArrayList<>();
        FirstInvoice.Line deposit = FirstInvoiceCalculator.depositLine(contract.getDepositVnd());
        if (deposit != null) {
            lines.add(deposit);
        }
        receivable.getLines().stream().map(ReceivableLine::toValue)
                .filter(v -> FirstInvoiceCalculator.RENT.equals(v.type()))
                .forEach(v -> lines.add(FirstInvoiceCalculator.rentLine(calendar.monthContaining(v.periodFrom()),
                        v.periodFrom(), v.periodTo(), contract::rentAt)));
        return lines.stream().map(l -> new ReceivableLine.Value(l.type(), l.description(), l.quantity(),
                l.unitPriceVnd(), l.amountVnd(), l.periodFrom(), l.periodTo(), null, null, null)).toList();
    }

    /**
     * Ghi kết quả tính lại nếu khác lần tính hiện hành; trả {@code true} nếu đã ghi (và đã phát sự kiện). Giống hệt:
     * chỉ tắt cờ cần tính lại.
     */
    private boolean apply(Contract contract, Receivable receivable, List<ReceivableLine.Value> lines, String reason) {
        if (receivable.sameAs(lines)) {
            receivable.clearNeedsRecalc();
            return false;
        }
        // Xóa dòng cũ và flush trước khi chèn dòng mới: ràng buộc receivable_line_rent_no_overlap.
        receivable.clearLines();
        receivables.flush();
        receivable.recalculated(lines, reason);
        receivables.flush();
        events.publish(receivable, contract);
        return true;
    }

    private ReceivableResponse response(Receivable receivable, Contract contract, boolean issued) {
        String unitCode = units.findById(contract.getUnitId()).map(UnitCopyResponse::code).orElse(null);
        String tenantName = tenants.findById(contract.getTenantId()).map(Tenant::getFullName).orElse(null);
        return ReceivableResponse.of(receivable, unitCode, tenantName, issued);
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, RECEIVABLE_NOT_FOUND, "Không tìm thấy bản tính");
    }
}
