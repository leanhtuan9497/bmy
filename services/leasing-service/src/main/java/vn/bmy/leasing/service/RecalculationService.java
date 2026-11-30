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
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.ReceivableResponse;
import vn.bmy.leasing.dto.SettlementResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.exception.SettlementNotReadyException;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Tính lại bản tính (8.2 "Sửa sai"; Q-08, Q-12, Q-30, Q-39, Q-51): bằng tay ({@link #recalculate}) và tự động trong
 * giao dịch của thao tác đổi dữ liệu ({@link #recalculateUnissued}, {@link #afterPeriodDataChange}).
 *
 * <ul>
 *   <li>Tính lại dùng lịch đã lưu trong bản tính, giữ ngày phát hành, hạn đóng và khoảng ngày của từng dòng
 *       {@code RENT} (Q-12, Q-30); số tiền theo dữ liệu hiện tại: mỗi dòng tiền thuê lấy giá tại ngày đầu dòng, chia
 *       ngày theo tháng tiền thuê của lịch đã lưu. Hóa đơn đầu: thêm cọc theo hợp đồng. Bản tính kỳ: điện nước, phí
 *       tháng, khoản phát sinh tính lại bằng {@link PeriodCalculator} với lịch và con trỏ phí đã lưu
 *       ({@link PeriodInputAssembler#assembleAsOf}), không áp bước Q-25 của lúc chốt. Phán quyết R6 (Q-25: "gia hạn
 *       trước khi phát hành thì nháp tự tính lại có tháng 1"): bộ tính chạy từ T hiện tại của hợp đồng, nên dòng tiền
 *       thuê nó trả ra là các tháng mới thu được từ T + 1 có kỳ được gán không sau kỳ của bản tính; chúng được nối sau
 *       các khoảng đã lưu. Bắt đầu từ T + 1 nên không bao giờ chồng ngày với bản tính nào; bản đã phát hành mà sẽ được
 *       nối thêm thì chỉ bị đánh dấu, lần chốt kỳ sau thu các tháng đó (rồi nó giống hệt trở lại).</li>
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
    private final SettlementInputAssembler settlementInputs;
    private final PropertyLock propertyLock;
    private final ReceivableEvents events;
    private final MeterReadingRepository readings;

    public RecalculationService(ReceivableRepository receivables, ContractRepository contracts,
            BillingPeriodRepository periods, TenantRepository tenants, UnitCopyRepository units,
            PeriodInputAssembler assembler, SettlementInputAssembler settlementInputs, PropertyLock propertyLock,
            ReceivableEvents events, MeterReadingRepository readings) {
        this.readings = readings;
        this.receivables = receivables;
        this.contracts = contracts;
        this.periods = periods;
        this.tenants = tenants;
        this.units = units;
        this.assembler = assembler;
        this.settlementInputs = settlementInputs;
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
        Receivable receivable = receivables.findById(receivableId).orElseThrow(RecalculationService::notFound);
        if (receivable.getKind() == ReceivableKind.SETTLEMENT) {
            return recalculateSettlement(contract, receivable, why, wasIssued);
        }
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
        boolean changed = apply(contract, receivable, compute(contract, receivable), why);
        return response(receivable, contract, wasIssued && !changed);
    }

    /**
     * Tính lại quyết toán (kế hoạch 2d, việc 7; Q-30): chỉ quản trị (nhân viên: 403 {@code FORBIDDEN}); hợp đồng đã
     * {@code ENDED}: 409 {@code SETTLEMENT_CLOSED} (phán quyết R8); bắt buộc lý do (400 {@code VALIDATION_FAILED}), dù đã
     * phát hành hay chưa. Dựng lại bằng {@link SettlementInputAssembler#reassemble}
     * từ ba con trỏ đã lưu lúc chốt (tiền thuê T + 1…X đúng khoảng ngày cũ, giá hiện tại; phí từ sau con trỏ phí cũ đến
     * tháng chứa X; điện nước của các kỳ đã chốt sau kỳ đã lên hóa đơn lúc chốt và đoạn cuối), đúng các khoản phát sinh
     * đã thu lúc chốt, dòng nhập tay hiện tại theo {@code position}. Dữ liệu không tính được: 409
     * {@code SETTLEMENT_NOT_READY} với {@code errors[]}, không ghi gì. Giống hệt: không ghi, không sự kiện (chỉ tắt cờ);
     * khác: {@code calcNo} + 1, phát {@code ReceivableCalculated} mang lý do. Không bao giờ thành "hủy" (Q-36).
     */
    private ReceivableResponse recalculateSettlement(Contract contract, Receivable receivable, String why,
            boolean wasIssued) {
        if (!currentUserIsAdmin()) {
            throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN,
                    "Quyết toán: chỉ quản trị tính lại được");
        }
        if (contract.getStatus() == ContractStatus.ENDED) {
            // Phán quyết R8: cọc đã xử lý xong theo quyết toán này; như dòng nhập tay, không đổi nữa.
            throw new DomainException(HttpStatus.CONFLICT, SettlementService.SETTLEMENT_CLOSED,
                    "Hợp đồng đã kết thúc (cọc đã xử lý xong): không tính lại quyết toán được nữa");
        }
        if (why == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Tính lại quyết toán phải có lý do");
        }
        SettlementInputAssembler.Assembly assembly = settlementInputs.reassemble(contract, receivable);
        if (assembly.input() == null) {
            List<SettlementResponse.Blocker> errors = assembly.problems().stream()
                    .map(p -> new SettlementResponse.Blocker(p.code(), p.message())).toList();
            throw new SettlementNotReadyException("Chưa tính lại được quyết toán: " + errors.stream()
                    .map(SettlementResponse.Blocker::code).collect(Collectors.joining(", ")), errors);
        }
        boolean changed = apply(contract, receivable, SettlementCalculator.calculate(assembly.input()).lines(), why);
        return response(receivable, contract, wasIssued && !changed);
    }

    /**
     * Sau khi quản trị sửa dòng nhập tay của quyết toán đã chốt (người gọi giữ khóa dòng hợp đồng): khóa cơ sở và các
     * bản tính, đánh dấu bản tính quyết toán cần tính lại. Không tính, không phát sự kiện.
     */
    public void flagSettlement(Contract contract) {
        lock(contract);
        receivables.findByContractIdAndKindAndPeriodIdIsNull(contract.getId(), ReceivableKind.SETTLEMENT)
                .ifPresent(Receivable::markNeedsRecalc);
        receivables.flush();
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
            if (recalculateOrFlag(contract, receivable, issued.getOrDefault(receivable.getId(), false), reason)) {
                affected.add(receivable);
            }
        }
        receivables.flush();
        return affected;
    }

    /**
     * Chưa phát hành: tính lại. Đã phát hành: không đụng dòng; sẽ khác đi thì đánh dấu cần tính lại (trả {@code true}),
     * giống hệt thì tắt cờ. Quyết toán bị bỏ qua: chỉ quản trị tính lại nó bằng tay ({@link #recalculateSettlement}).
     */
    private boolean recalculateOrFlag(Contract contract, Receivable receivable, boolean issued, String reason) {
        if (!supported(receivable)) {
            return false;
        }
        List<ReceivableLine.Value> lines = compute(contract, receivable);
        if (!issued) {
            apply(contract, receivable, lines, reason);
            return false;
        }
        if (receivable.sameAs(lines)) {
            receivable.clearNeedsRecalc();
            return false;
        }
        receivable.markNeedsRecalc();
        return true;
    }

    /**
     * Trước khi sửa dữ liệu của các kỳ {@code months} (chỉ số, khoản phát sinh, lần đọc nhận phòng): lấy khóa cơ sở,
     * khóa các bản tính của hợp đồng, và nếu bản tính phủ một trong các kỳ đó đã phát hành thì chỉ quản trị được sửa
     * (Q-30, Q-39; nhân viên: 403 {@code FORBIDDEN}). Quyết toán đã chốt mà dùng dữ liệu của một trong các kỳ đó
     * ({@link #settlementCovering}) được xét như bản tính phủ kỳ (kế hoạch 2d, việc 7, vòng sửa 1). Người gọi đã giữ
     * khóa dòng hợp đồng.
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
        settlementCovering(contract, months)
                .filter(r -> issued.getOrDefault(r.getId(), false))
                .ifPresent(r -> {
                    throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN,
                            "Quyết toán của hợp đồng đã phát hành và đã dùng dữ liệu này: chỉ quản trị sửa được");
                });
    }

    /**
     * Bản tính quyết toán đã chốt của hợp đồng nếu nó dùng dữ liệu của một trong các kỳ {@code months} (kế hoạch 2d,
     * việc 7, vòng sửa 1): kỳ sau kỳ đã lên hóa đơn lúc chốt ({@code periods_billed_through_before}; null là mọi kỳ),
     * hoặc kỳ của lần đọc làm mốc đầu cho đoạn cuối của một đồng hồ. Gọi sau {@link #lock} (bản tính nạp lần đầu dưới
     * khóa).
     */
    private java.util.Optional<Receivable> settlementCovering(Contract contract, Collection<YearMonth> months) {
        if (months.isEmpty()) {
            return java.util.Optional.empty();
        }
        java.util.Optional<Receivable> settlement = receivables.findByContractIdAndKindAndPeriodIdIsNull(
                contract.getId(), ReceivableKind.SETTLEMENT);
        if (settlement.isEmpty()) {
            return settlement;
        }
        String billed = settlement.get().getPeriodsBilledThroughBefore();
        Set<String> baselines = new java.util.HashSet<>(readings.finalSegmentBaselineMonths(contract.getId()));
        boolean covers = months.stream().map(YearMonth::toString)
                .anyMatch(m -> billed == null || m.compareTo(billed) > 0 || baselines.contains(m));
        return covers ? settlement : java.util.Optional.empty();
    }

    /**
     * Sau khi dữ liệu của các kỳ {@code recalcMonths} đã đổi và đã flush (người gọi đã qua {@link #lockForPeriodData}):
     * bản tính phủ mỗi kỳ đó được tính lại nếu chưa phát hành, được đánh dấu cần tính lại nếu đã phát hành mà sẽ khác
     * đi. Bản tính phủ các kỳ {@code flagMonths} (ví dụ kỳ sau của chỉ số vừa sửa: mốc của nó đổi) chỉ được đánh dấu
     * cần tính lại, không tính, không phát sự kiện (Q-30, không phát dây chuyền). Quyết toán đã chốt dùng dữ liệu của
     * một trong hai nhóm kỳ: chỉ đánh dấu (vòng sửa 1 của việc 7).
     */
    public void afterPeriodDataChange(Contract contract, Collection<YearMonth> recalcMonths,
            Collection<YearMonth> flagMonths) {
        Map<UUID, Boolean> issued = lock(contract);
        Set<UUID> recalc = covering(contract.getId(), recalcMonths);
        for (Receivable receivable : load(recalc)) {
            recalculateOrFlag(contract, receivable, issued.getOrDefault(receivable.getId(), false), null);
        }
        for (UUID id : covering(contract.getId(), flagMonths)) {
            if (!recalc.contains(id)) {
                receivables.findById(id).orElseThrow().markNeedsRecalc();
            }
        }
        // Quyết toán đã chốt dùng dữ liệu của các kỳ này: chỉ đánh dấu, không tự tính lại (chỉ quản trị tính lại nó).
        List<YearMonth> all = new ArrayList<>(recalcMonths);
        all.addAll(flagMonths);
        settlementCovering(contract, all).ifPresent(Receivable::markNeedsRecalc);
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

    /** Loại bản tính mà đường tự động tính lại; quyết toán ({@code SETTLEMENT}) chỉ tính lại bằng tay. */
    private static boolean supported(Receivable receivable) {
        return receivable.getKind() == ReceivableKind.FIRST || receivable.getKind() == ReceivableKind.PERIOD;
    }

    /**
     * Các dòng mà bản tính sẽ có nếu tính lại bây giờ (Q-12, Q-30: khoảng ngày tiền thuê đã lưu giữ nguyên, chỉ tính
     * lại số tiền; bản tính kỳ còn nối thêm tháng tiền thuê mới thu được từ T + 1, phán quyết R6). Dòng tiền thuê đã lưu
     * không bao giờ bị thu hẹp, kể cả khi hợp đồng đã báo trả (phán quyết R3 của kế hoạch 2d việc 2): phạm vi tiền thuê
     * của hợp đồng là một khoảng liền từ ngày bắt đầu đến T, và T không bao giờ lùi. Chỉ gọi với loại
     * {@link #supported}.
     */
    private List<ReceivableLine.Value> compute(Contract contract, Receivable receivable) {
        List<ReceivableLine.Value> lines = new ArrayList<>();
        if (receivable.getKind() == ReceivableKind.FIRST) {
            FirstInvoice.Line deposit = FirstInvoiceCalculator.depositLine(contract.getDepositVnd());
            if (deposit != null) {
                lines.add(value(deposit));
            }
            lines.addAll(storedRent(contract, receivable));
            return lines;
        }
        BillingPeriod period = periods.findById(receivable.getPeriodId()).orElseThrow(
                () -> new IllegalStateException("Bản tính trỏ tới kỳ không tồn tại: " + receivable.getId()));
        lines.addAll(storedRent(contract, receivable));
        // Phán quyết R6 (Q-25, Q-30): bộ tính chạy với T hiện tại của hợp đồng, lịch đã lưu và kỳ của bản tính. Dòng
        // tiền thuê nó trả ra là các tháng mới thu được (sau gia hạn) có kỳ được gán không sau kỳ này, từ T + 1: nối sau
        // các khoảng đã lưu, không chồng được bản tính nào. Bản tính không phải mới nhất thì T đã qua các tháng của kỳ
        // nó (bản sau đã thu), nên thường không nối gì. Không áp bước Q-25 của lúc chốt (skipExpiredUnhandled = false):
        // ngày kết thúc giờ trước ngày đọc thì điện nước, khoản phát sinh vẫn giữ, phí chia ngày đến ngày kết thúc.
        List<ReceivableLine.Value> calculated = PeriodCalculator.calculate(
                assembler.assembleAsOf(contract, period, receivable), false).lines();
        calculated.stream().filter(v -> PeriodCalculator.RENT.equals(v.type())).forEach(lines::add);
        calculated.stream().filter(v -> !PeriodCalculator.RENT.equals(v.type())).forEach(lines::add);
        return lines;
    }

    /**
     * Mỗi dòng {@code RENT} đã lưu giữ khoảng ngày, số tiền tính lại theo giá tại ngày đầu dòng, chia ngày theo tháng
     * tiền thuê chứa ngày đó của lịch đã lưu (trọn tháng thì trọn giá; Q-11), cùng quy tắc với bộ tính.
     */
    private static List<ReceivableLine.Value> storedRent(Contract contract, Receivable receivable) {
        RentCalendar calendar = new RentCalendar(receivable.getSchedule(), contract.getStartDate());
        return receivable.getLines().stream().map(ReceivableLine::toValue)
                .filter(v -> FirstInvoiceCalculator.RENT.equals(v.type()))
                .map(v -> value(FirstInvoiceCalculator.rentLine(calendar.monthContaining(v.periodFrom()),
                        v.periodFrom(), v.periodTo(), contract::rentAt)))
                .toList();
    }

    private static ReceivableLine.Value value(FirstInvoice.Line l) {
        return new ReceivableLine.Value(l.type(), l.description(), l.quantity(), l.unitPriceVnd(), l.amountVnd(),
                l.periodFrom(), l.periodTo(), null, null, null);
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
