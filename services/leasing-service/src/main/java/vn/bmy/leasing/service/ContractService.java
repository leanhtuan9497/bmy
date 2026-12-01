package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.ContractDraftRequest;
import vn.bmy.leasing.dto.ContractFeeResponse;
import vn.bmy.leasing.dto.ContractResponse;
import vn.bmy.leasing.dto.ContractSummaryResponse;
import vn.bmy.leasing.dto.FeeOverrideRequest;
import vn.bmy.leasing.dto.FeeRateRequest;
import vn.bmy.leasing.dto.FeeRateResponse;
import vn.bmy.leasing.dto.OccupantRequest;
import vn.bmy.leasing.dto.ScheduleRequest;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractFeeOverride;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeOverrideMode;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.Occupancy;
import vn.bmy.leasing.entity.Occupant;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.PropertySettings;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ResidenceStatus;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.exception.OccupancyOverlap;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.FeeItemRepository;
import vn.bmy.leasing.repository.OccupancyRepository;
import vn.bmy.leasing.repository.OpeningBalanceRepository;
import vn.bmy.leasing.repository.PropertySettingsRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Hợp đồng (7.2, 7.2b, 7.3, 8.4): tạo, sửa, hủy nháp; sửa hợp đồng đang chạy (gia hạn, rút ngắn, giai đoạn giá, lịch,
 * ghi đè phí, người ở cùng, tạm trú); xem, tìm. Mỗi lần đổi phát đúng một {@code ContractUpserted} với phiên bản tăng
 * đúng 1 (Q-34, Q-41); yêu cầu không đổi gì thì không ghi, không phát.
 *
 * <p>Sáu thao tác có thể đổi số tiền (gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí, người ở cùng) lấy khóa cơ sở
 * ({@link PropertyLock}) ngay sau khóa dòng hợp đồng (và dòng bản sao phòng với gia hạn, rút ngắn), kể cả khi không có
 * gì để tính lại, nên không đan xen với chốt kỳ; sau khi ghi thay đổi thì tự tính lại bản tính chưa phát hành trong
 * cùng giao dịch ({@link RecalculationService#recalculateUnissued}, Q-30).
 */
@Service
public class ContractService {

    /**
     * Kết quả một thao tác có thể đổi số tiền: hợp đồng sau thao tác và các bản tính đã phát hành mà thay đổi làm
     * chúng khác đi (bản chưa phát hành đã được tự tính lại, Q-30).
     */
    public record Change(Contract contract, List<Receivable> affectedReceivables) {

        static Change none(Contract contract) {
            return new Change(contract, List.of());
        }
    }

    static final String CONTRACT_NOT_ACTIVE = "CONTRACT_NOT_ACTIVE";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final Set<ContractStatus> CLOSED = EnumSet.of(ContractStatus.CANCELLED, ContractStatus.ENDED);

    private final ContractRepository repository;
    private final TenantRepository tenants;
    private final UnitCopyRepository units;
    private final PropertySettingsRepository settings;
    private final FeeItemRepository feeItems;
    private final OccupancyRepository occupancies;
    private final ReceivableRepository receivables;
    private final FeeService fees;
    private final ContractEvents events;
    private final PropertyLock propertyLock;
    private final RecalculationService recalculation;
    private final OpeningBalanceRepository openingBalances;
    private final EntityManager entityManager;
    private final Clock clock;

    public ContractService(ContractRepository repository, TenantRepository tenants, UnitCopyRepository units,
            PropertySettingsRepository settings, FeeItemRepository feeItems, OccupancyRepository occupancies,
            ReceivableRepository receivables, FeeService fees, ContractEvents events, PropertyLock propertyLock,
            RecalculationService recalculation, OpeningBalanceRepository openingBalances,
            EntityManager entityManager, Clock clock) {
        this.openingBalances = openingBalances;
        this.repository = repository;
        this.tenants = tenants;
        this.units = units;
        this.settings = settings;
        this.feeItems = feeItems;
        this.occupancies = occupancies;
        this.receivables = receivables;
        this.fees = fees;
        this.events = events;
        this.propertyLock = propertyLock;
        this.recalculation = recalculation;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /** Tạo nháp, phát {@code ContractUpserted} phiên bản 0. Không kiểm chồng lịch với hợp đồng khác. */
    @Transactional
    public Contract createDraft(ContractDraftRequest request) {
        Contract.Terms terms = terms(request);
        List<ContractFeeOverride.Value> overrides = feeOverrides(request.feeOverridesOrEmpty(), terms.propertyId());
        Contract contract = new Contract(terms);
        contract.replaceOccupants(occupants(request));
        contract.setInitialRent(request.rentVnd());
        contract.addFeeOverrides(overrides);
        contract.setFeesCustomized(!overrides.isEmpty());
        repository.saveAndFlush(contract);
        events.publish(contract);
        return contract;
    }

    /**
     * Sửa nháp (thay toàn bộ nội dung). Phiên bản lệch: 409 {@code CONCURRENT_UPDATE}; không phải nháp: 409
     * {@code CONTRACT_NOT_DRAFT}. Không có gì đổi thì không ghi, không phát sự kiện.
     */
    @Transactional
    public Contract updateDraft(UUID id, ContractDraftRequest request) {
        Contract contract = find(id);
        requireVersion(contract, request.version());
        requireDraft(contract);
        Contract.Terms terms = terms(request);
        List<ContractFeeOverride.Value> overrides = feeOverrides(request.feeOverridesOrEmpty(), terms.propertyId());

        boolean ownChanged = contract.apply(terms);
        boolean childChanged = contract.replaceOccupants(occupants(request));
        childChanged |= contract.setInitialRent(request.rentVnd());
        boolean overridesChanged = contract.feeOverridesDiffer(overrides);
        if (!ownChanged && !childChanged && !overridesChanged) {
            return contract;
        }
        if (overridesChanged) {
            ownChanged |= contract.setFeesCustomized(!overrides.isEmpty());
        }
        bumpVersionIfRowClean(contract, ownChanged);
        if (overridesChanged) {
            // Xóa trước rồi mới chèn: ràng buộc duy nhất (contract_id, fee_item_id), Hibernate mặc định xóa sau chèn.
            // Mọi cột của hợp đồng đã đặt xong trước lần flush này, nên dòng hợp đồng chỉ được ghi một lần.
            contract.clearFeeOverrides();
            repository.flush();
            contract.addFeeOverrides(overrides);
        }
        repository.flush();
        events.publish(contract);
        return contract;
    }

    /** Hủy nháp (7.2: chỉ hủy khi còn nháp); phát {@code ContractUpserted} trạng thái {@code CANCELLED}. */
    @Transactional
    public Contract cancelDraft(UUID id, long version) {
        Contract contract = find(id);
        requireVersion(contract, version);
        requireDraft(contract);
        contract.cancel();
        repository.flush();
        events.publish(contract);
        return contract;
    }

    /**
     * Gia hạn (8.4, Q-26): lùi ngày kết thúc và dòng lịch trong một giao dịch; {@code newEndDate} null là thành không
     * thời hạn. Chỉ {@code ACTIVE}, kể cả hợp đồng đã qua ngày kết thúc mà chưa xử lý (Q-25: gia hạn là cách xử lý nó).
     * Hợp đồng không thời hạn: 409 {@code CONTRACT_OPEN_ENDED}. Ngày mới trước ngày cũ: 400 {@code VALIDATION_FAILED}.
     * Ngày mới trước hôm nay (hợp đồng đã hết hạn mà gia hạn chưa tới hôm nay, phòng vẫn bị chặn): 409
     * {@code END_DATE_TOO_EARLY} nêu hôm nay; gia hạn tới đúng hôm nay được. Chồng lịch phòng: 409
     * {@code OCCUPANCY_OVERLAP}, không ghi gì. Tự tính lại bản tính chưa phát hành (Q-30).
     */
    @Transactional
    public Change extend(UUID id, LocalDate newEndDate, long version) {
        Contract contract = lockForChange(id, version);
        requireActive(contract);
        LocalDate current = contract.getEndDate();
        if (current == null) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_OPEN_ENDED",
                    "Hợp đồng không thời hạn, không cần gia hạn");
        }
        if (newEndDate != null && newEndDate.isBefore(current)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Ngày kết thúc mới phải sau " + DATE.format(current) + ". Kết thúc sớm hơn thì rút ngắn.");
        }
        LocalDate today = LocalDate.now(clock);
        if (newEndDate != null && newEndDate.isBefore(today)) {
            throw new DomainException(HttpStatus.CONFLICT, "END_DATE_TOO_EARLY",
                    "Ngày kết thúc mới không được trước hôm nay (" + DATE.format(today) + ").");
        }
        if (newEndDate != null && newEndDate.equals(current)) {
            return Change.none(contract);
        }
        lockUnitAndProperty(contract);
        moveEndDate(contract, newEndDate);
        return recalculate(contract);
    }

    /**
     * Rút ngắn (8.4, Q-26), kể cả hợp đồng không thời hạn rút về có thời hạn. Chỉ {@code ACTIVE}. Ngày mới không sớm hơn
     * hôm nay, ngày bắt đầu và T (ngày cuối cùng đã tính tiền thuê), sai: 409 {@code END_DATE_TOO_EARLY} nêu ngày sớm
     * nhất. Ngày mới sau ngày cũ: 400 {@code VALIDATION_FAILED}. Hợp đồng đã qua ngày kết thúc (ngày kết thúc trước hôm
     * nay) thì không rút ngắn được, ngày mới là gì cũng vậy: 409 {@code END_DATE_TOO_EARLY}, chỉ sang gia hạn hoặc báo
     * trả phòng. Tự tính lại bản tính chưa phát hành (Q-30).
     */
    @Transactional
    public Change shorten(UUID id, LocalDate newEndDate, long version) {
        Contract contract = lockForChange(id, version);
        requireActive(contract);
        LocalDate current = contract.getEndDate();
        LocalDate today = LocalDate.now(clock);
        if (current != null && current.isBefore(today)) {
            throw new DomainException(HttpStatus.CONFLICT, "END_DATE_TOO_EARLY",
                    "Hợp đồng đã qua ngày kết thúc: gia hạn hoặc báo trả phòng.");
        }
        if (current != null && !newEndDate.isBefore(current)) {
            if (newEndDate.equals(current)) {
                return Change.none(contract);
            }
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Ngày kết thúc mới phải trước " + DATE.format(current) + ". Kết thúc muộn hơn thì gia hạn.");
        }
        // Khóa cơ sở trước khi đọc T: chốt kỳ không chen vào thêm dòng tiền thuê sau ngày kết thúc mới.
        lockUnitAndProperty(contract);
        LocalDate earliest = later(today, contract.getStartDate());
        LocalDate rentThrough = receivables.rentCalculatedThrough(contract.getId());
        if (rentThrough != null) {
            earliest = later(earliest, rentThrough);
        }
        if (newEndDate.isBefore(earliest)) {
            throw new DomainException(HttpStatus.CONFLICT, "END_DATE_TOO_EARLY",
                    "Ngày kết thúc sớm nhất được phép là " + DATE.format(earliest)
                            + " (không trước hôm nay và ngày cuối cùng đã tính tiền thuê). Kết thúc sớm hơn thì báo"
                            + " trả phòng.");
        }
        moveEndDate(contract, newEndDate);
        return recalculate(contract);
    }

    /**
     * Thêm giai đoạn giá (8.4, Q-20). Chỉ {@code ACTIVE}. Thứ tự kiểm: ngày trong thời hạn hợp đồng (400
     * {@code RENT_PERIOD_OUT_OF_RANGE}); chưa có giai đoạn cùng ngày (409 {@code RENT_PERIOD_DATE_DUPLICATE}); là ngày
     * đầu một tháng tiền thuê theo lịch hiện tại (400 {@code RENT_PERIOD_NOT_MONTH_START}, nêu hai ngày hợp lệ gần
     * nhất). Ngày áp dụng trong quá khứ được (Q-20): bản tính chưa phát hành được tự tính lại (Q-30); trả các bản đã
     * phát hành mà giá mới làm chúng khác đi.
     */
    @Transactional
    public Change addRentPeriod(UUID id, LocalDate effectiveFrom, long rentVnd, long version) {
        Contract contract = lockForChange(id, version);
        requireActive(contract);
        propertyLock.acquire(contract.getPropertyId());
        LocalDate start = contract.getStartDate();
        LocalDate end = contract.getEndDate();
        if (effectiveFrom.isBefore(start) || (end != null && effectiveFrom.isAfter(end))) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "RENT_PERIOD_OUT_OF_RANGE",
                    "Ngày áp dụng phải trong thời hạn hợp đồng: từ " + DATE.format(start)
                            + (end == null ? "" : " đến " + DATE.format(end)));
        }
        if (contract.hasRentPeriodFrom(effectiveFrom)) {
            throw new DomainException(HttpStatus.CONFLICT, "RENT_PERIOD_DATE_DUPLICATE",
                    "Đã có giai đoạn giá từ ngày " + DATE.format(effectiveFrom));
        }
        requireRentMonthStart(new RentCalendar(contract.getSchedule(), start), effectiveFrom);
        contract.addRentPeriod(effectiveFrom, rentVnd);
        commit(contract, false);
        return recalculate(contract);
    }

    /**
     * Đổi lịch đóng tiền của hợp đồng đang chạy (7.2b, Q-08). Chỉ {@code ACTIVE}. Lịch mới áp dụng cho bản tính chưa
     * tạo; bản tính đã có giữ lịch đã lưu trong nó. {@code scheduleCustomized} = lịch khác bộ mặc định của cơ sở.
     * {@code START_DAY} thì tháng tiền thuê vẫn tính từ ngày bắt đầu hợp đồng. Tự tính lại bản tính chưa phát hành như
     * mọi thao tác khác (Q-30); vì chúng tính bằng lịch đã lưu, thường không bản nào đổi.
     */
    @Transactional
    public Change changeSchedule(UUID id, ScheduleRequest request, long version) {
        Contract contract = lockForChange(id, version);
        requireActive(contract);
        propertyLock.acquire(contract.getPropertyId());
        PaymentSchedule schedule = request.toSchedule(contract.getStartDate());
        if (!contract.changeSchedule(schedule, !schedule.equals(defaultSchedule(contract.getPropertyId())))) {
            return Change.none(contract);
        }
        commit(contract, true);
        return recalculate(contract);
    }

    /**
     * Thay danh sách ghi đè phí của hợp đồng đang chạy (7.3). Chỉ {@code ACTIVE}; kiểm từng ghi đè như nháp. Khác nháp
     * (xóa rồi chèn lại cả danh sách), ở đây giữ lịch sử đơn giá (Q-17): khoản không còn trong danh sách thì bỏ ghi
     * đè; khoản còn và cùng cách ({@code mode}) thì sửa tại chỗ, đặt số lượng mới và chỉ thêm đơn giá có ngày hiệu lực
     * chưa có, đơn giá đã lưu giữ nguyên dù yêu cầu không nhắc tới; khác cách thì thay cả ghi đè. Đơn giá gửi lên trùng
     * ngày với đơn giá đã lưu mà khác giá: 409 {@code FEE_RATE_DATE_DUPLICATE}. Tự tính lại bản tính chưa phát hành
     * (Q-30).
     */
    @Transactional
    public Change replaceFeeOverrides(UUID id, List<FeeOverrideRequest> requests, long version) {
        Contract contract = lockForChange(id, version);
        requireActive(contract);
        propertyLock.acquire(contract.getPropertyId());
        List<ContractFeeOverride.Value> wanted = feeOverrides(requests, contract.getPropertyId());
        Map<UUID, ContractFeeOverride> current = contract.getFeeOverrides().stream()
                .collect(Collectors.toMap(ContractFeeOverride::getFeeItemId, Function.identity()));

        Set<UUID> remove = new HashSet<>(current.keySet());
        List<ContractFeeOverride.Value> add = new ArrayList<>();
        Map<ContractFeeOverride, ContractFeeOverride.Value> revise = new HashMap<>();
        for (ContractFeeOverride.Value value : wanted) {
            ContractFeeOverride existing = current.get(value.feeItemId());
            if (existing != null && existing.getMode() == value.mode()) {
                remove.remove(value.feeItemId());
                existing.conflictingRateDate(value).ifPresent(d -> {
                    throw new DomainException(HttpStatus.CONFLICT, "FEE_RATE_DATE_DUPLICATE",
                            "Ghi đè đã có đơn giá khác hiệu lực từ " + DATE.format(d)
                                    + "; đơn giá đã lưu không sửa được, hãy thêm đơn giá với ngày hiệu lực mới");
                });
                if (existing.differsFrom(value)) {
                    revise.put(existing, value);
                }
            } else {
                add.add(value);
            }
        }
        if (remove.isEmpty() && add.isEmpty() && revise.isEmpty()) {
            return Change.none(contract);
        }
        // Như updateDraft: đặt cột của hợp đồng và ép phiên bản trước lần flush giữa chừng, để dòng hợp đồng chỉ ghi
        // một lần; xóa trước rồi mới chèn (ràng buộc duy nhất (contract_id, fee_item_id) khi một khoản đổi cách).
        boolean ownChanged = contract.setFeesCustomized(!wanted.isEmpty());
        bumpVersionIfRowClean(contract, ownChanged);
        if (!remove.isEmpty()) {
            contract.removeFeeOverrides(remove);
            repository.flush();
        }
        contract.addFeeOverrides(add);
        revise.forEach(ContractFeeOverride::revise);
        repository.flush();
        events.publish(contract);
        return recalculate(contract);
    }

    /**
     * Thay danh sách người ở cùng của hợp đồng {@code ACTIVE} hoặc {@code NOTICE_GIVEN} (nháp sửa qua
     * {@link #updateDraft}). Số người đổi phí theo đầu người: tự tính lại bản tính chưa phát hành (Q-14, Q-30).
     */
    @Transactional
    public Change replaceOccupants(UUID id, List<OccupantRequest> requests, long version) {
        Contract contract = lockForChange(id, version);
        requireRunning(contract);
        propertyLock.acquire(contract.getPropertyId());
        if (!contract.replaceOccupants(requests.stream().map(OccupantRequest::toValue).toList())) {
            return Change.none(contract);
        }
        commit(contract, false);
        return recalculate(contract);
    }

    /**
     * Tình trạng tạm trú (Q-50) của hợp đồng {@code ACTIVE} hoặc {@code NOTICE_GIVEN}. {@code REGISTERED} đòi
     * {@code registeredOn} không sau hôm nay; {@code NOT_REGISTERED} không nhận {@code registeredOn}; sai: 400
     * {@code VALIDATION_FAILED}.
     */
    @Transactional
    public Contract changeResidence(UUID id, ResidenceStatus status, LocalDate registeredOn, long version) {
        Contract contract = lockForChange(id, version);
        requireRunning(contract);
        requireValidResidence(status, registeredOn, LocalDate.now(clock));
        if (!contract.changeResidence(status, registeredOn)) {
            return contract;
        }
        return commit(contract, true);
    }

    /**
     * {@code effectiveFrom} phải là ngày đầu một tháng tiền thuê theo {@code calendar}; sai: 400
     * {@code RENT_PERIOD_NOT_MONTH_START}, nêu hai ngày hợp lệ gần nhất.
     */
    static void requireRentMonthStart(RentCalendar calendar, LocalDate effectiveFrom) {
        RentMonth month = calendar.monthContaining(effectiveFrom);
        if (!month.from().equals(effectiveFrom)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "RENT_PERIOD_NOT_MONTH_START",
                    "Ngày áp dụng phải là ngày đầu một tháng tiền thuê của hợp đồng; hai ngày gần nhất: "
                            + DATE.format(month.from()) + " và " + DATE.format(calendar.next(month).from()));
        }
    }

    /**
     * Tạm trú (Q-50): {@code REGISTERED} đòi {@code registeredOn} không sau {@code today}; {@code NOT_REGISTERED} không
     * nhận {@code registeredOn}; sai: 400 {@code VALIDATION_FAILED}.
     */
    static void requireValidResidence(ResidenceStatus status, LocalDate registeredOn, LocalDate today) {
        if (status == ResidenceStatus.REGISTERED && (registeredOn == null || registeredOn.isAfter(today))) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Đã đăng ký tạm trú thì phải có ngày đăng ký, không sau hôm nay");
        }
        if (status == ResidenceStatus.NOT_REGISTERED && registeredOn != null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Chưa đăng ký tạm trú thì không có ngày đăng ký");
        }
    }

    /** Khách đứng tên hợp đồng {@code ACTIVE} hoặc {@code NOTICE_GIVEN} (hợp đồng "còn hiệu lực", Q-52). */
    @Transactional(readOnly = true)
    public boolean hasRunningContract(UUID tenantId) {
        return repository.existsByTenantIdAndStatusIn(tenantId,
                EnumSet.of(ContractStatus.ACTIVE, ContractStatus.NOTICE_GIVEN));
    }

    /**
     * Phát lại {@code ContractUpserted} cho mọi hợp đồng của khách ngoài {@code CANCELLED}, {@code ENDED} (Q-34), mỗi
     * hợp đồng tăng đúng 1 phiên bản. Chạy trong giao dịch sửa khách, sau khi khách đã flush; người gọi chỉ gọi khi họ
     * tên, điện thoại hoặc email đổi.
     */
    @Transactional
    public void republishForTenant(UUID tenantId) {
        for (Contract contract : repository.findByTenantIdAndStatusNotInOrderById(tenantId, CLOSED)) {
            commit(contract, false);
        }
    }

    @Transactional(readOnly = true)
    public Contract get(UUID id) {
        return find(id);
    }

    /** Hợp đồng đầy đủ cho API: khách (tên, điện thoại), phòng từ bản sao, phí đã trộn ghi đè. */
    @Transactional(readOnly = true)
    public ContractResponse view(UUID id) {
        Contract contract = find(id);
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow(
                () -> new IllegalStateException("Hợp đồng trỏ tới khách không tồn tại: " + id));
        return ContractResponse.of(contract, tenant, units.findById(contract.getUnitId()).orElse(null),
                appliedFees(contract),
                contract.isImported() ? openingBalances.findById(contract.getId()).orElse(null) : null);
    }

    /**
     * Tìm hợp đồng: lọc theo cơ sở và trạng thái (bỏ trống: tất cả), {@code q} khớp tên hoặc điện thoại của khách đứng
     * tên, không dấu, không phân biệt hoa thường. Mới bắt đầu sau lên trước.
     */
    @Transactional(readOnly = true)
    public Page<ContractSummaryResponse> list(UUID propertyId, ContractStatus status, String q, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "startDate").and(Sort.by("id")));
        String folded = q == null ? "" : Tenant.fold(q);
        String pattern = folded.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        Set<ContractStatus> statuses = status == null ? EnumSet.allOf(ContractStatus.class) : EnumSet.of(status);
        Page<Contract> contracts = repository.search(statuses, propertyId == null,
                propertyId == null ? new UUID(0, 0) : propertyId, pattern, pageable);
        Map<UUID, Tenant> tenantsById = tenants.findAllById(contracts.map(Contract::getTenantId).toSet()).stream()
                .collect(Collectors.toMap(Tenant::getId, Function.identity()));
        Map<UUID, UnitCopyResponse> unitsById = units.findAllById(contracts.map(Contract::getUnitId).toSet());
        LocalDate today = LocalDate.now(clock);
        return contracts.map(c -> {
            UnitCopyResponse unit = unitsById.get(c.getUnitId());
            Tenant tenant = tenantsById.get(c.getTenantId());
            return new ContractSummaryResponse(c.getId(), c.getUnitId(), unit == null ? null : unit.code(),
                    unit == null ? null : unit.name(), c.getPropertyId(), c.getTenantId(),
                    tenant == null ? null : tenant.getFullName(), c.getStatus(), c.getStartDate(), c.getEndDate(),
                    rentAt(c, later(today, c.getStartDate())), c.getDepositVnd(), c.getVersion());
        });
    }

    /** Giá thuê có hiệu lực tại ngày {@code d} (giai đoạn giá có ngày áp dụng lớn nhất không sau {@code d}). */
    public long rentAt(Contract contract, LocalDate d) {
        return contract.rentAt(d);
    }

    /**
     * Các khoản đang áp dụng của cơ sở (chưa ngừng tính đến hôm nay, R7) trộn ghi đè của hợp đồng. Đơn giá lấy tại ngày
     * bắt đầu hợp đồng hoặc hôm nay, ngày nào sau hơn: ghi đè nếu đã có hiệu lực, không thì của cơ sở.
     */
    private List<ContractFeeResponse> appliedFees(Contract contract) {
        LocalDate today = LocalDate.now(clock);
        LocalDate at = later(today, contract.getStartDate());
        List<FeeItem> items = feeItems.findActiveOn(contract.getPropertyId(), today);
        Map<UUID, List<FeeRate>> propertyRates = fees.ratesOf(items);
        Map<UUID, ContractFeeOverride> overrides = contract.getFeeOverrides().stream()
                .collect(Collectors.toMap(ContractFeeOverride::getFeeItemId, Function.identity()));
        List<ContractFeeResponse> result = new ArrayList<>();
        for (FeeItem item : items) {
            ContractFeeOverride override = overrides.get(item.getId());
            boolean overridden = override != null && override.getMode() == FeeOverrideMode.OVERRIDE;
            boolean excluded = override != null && override.getMode() == FeeOverrideMode.EXCLUDED;
            Integer quantity = null;
            if (item.getKind() == FeeKind.FIXED) {
                quantity = overridden && override.getQuantity() != null ? override.getQuantity()
                        : item.getDefaultQuantity();
            }
            FeeRate rate = overridden ? latestNotAfter(override.getRates(), at) : null;
            if (rate == null) {
                rate = latestNotAfter(propertyRates.getOrDefault(item.getId(), List.of()), at);
            }
            List<FeeRateResponse> overrideRates = override == null ? List.of()
                    : override.getRates().stream().map(FeeRateResponse::of).toList();
            result.add(new ContractFeeResponse(item.getId(), item.getName(), item.getKind(), item.getMeterType(),
                    quantity, rate == null ? null : FeeRateResponse.of(rate), overridden, excluded, overrideRates));
        }
        return result;
    }

    private static FeeRate latestNotAfter(List<FeeRate> rates, LocalDate d) {
        return rates.stream().filter(r -> !r.getEffectiveFrom().isAfter(d))
                .max(Comparator.comparing(FeeRate::getEffectiveFrom)).orElse(null);
    }

    /**
     * Kiểm và dựng các cột của hợp đồng: ngày, lịch, phòng (có trong bản sao và đang dùng), khách. Lịch bỏ trống thì
     * chép bộ mặc định của cơ sở; cơ sở chưa có dòng cài đặt (hay bản sao cơ sở chưa về) thì dùng
     * {@link PaymentSchedule#DEFAULT}.
     */
    private Contract.Terms terms(ContractDraftRequest request) {
        long deposit = request.depositVnd() == null ? request.rentVnd() : request.depositVnd();
        return terms(request.unitId(), request.tenantId(), request.startDate(), request.endDate(), deposit,
                request.schedule());
    }

    /**
     * Như {@link #terms(ContractDraftRequest)}, từng tham số (nhập hợp đồng đang chạy dùng lại, kế hoạch 2e việc 2).
     * {@code schedule} null: lịch mặc định của cơ sở.
     */
    Contract.Terms terms(UUID unitId, UUID tenantId, LocalDate startDate, LocalDate endDate, long depositVnd,
            ScheduleRequest scheduleRequest) {
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Ngày kết thúc không được trước ngày bắt đầu");
        }
        PaymentSchedule custom = scheduleRequest == null ? null : scheduleRequest.toSchedule(startDate);
        UnitCopyResponse unit = units.findById(unitId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "UNIT_NOT_FOUND", "Chưa có phòng này trong dữ liệu Cho thuê"));
        if (!unit.active()) {
            throw new DomainException(HttpStatus.CONFLICT, "UNIT_INACTIVE",
                    "Phòng đã ngừng dùng, không lập hợp đồng được");
        }
        // Khóa chia sẻ dòng khách (và nạp vào phiên): sự kiện của nháp đọc đúng bản này, không lệch với lượt sửa khách.
        if (tenants.findForShare(tenantId).isEmpty()) {
            throw new DomainException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Không tìm thấy khách thuê");
        }
        PaymentSchedule defaults = defaultSchedule(unit.propertyId());
        PaymentSchedule schedule = custom == null ? defaults : custom;
        return new Contract.Terms(unit.id(), unit.propertyId(), unit.ownerId(), tenantId, startDate, endDate,
                depositVnd, schedule, !schedule.equals(defaults));
    }

    /** Lịch mặc định của cơ sở; chưa có dòng cài đặt thì {@link PaymentSchedule#DEFAULT}. */
    private PaymentSchedule defaultSchedule(UUID propertyId) {
        return settings.findById(propertyId).orElseGet(() -> PropertySettings.defaults(propertyId)).getSchedule();
    }

    private static List<Occupant.Value> occupants(ContractDraftRequest request) {
        return request.occupantsOrEmpty().stream().map(OccupantRequest::toValue).toList();
    }

    /**
     * Kiểm ghi đè phí: khoản phí phải thuộc cơ sở của phòng và chưa ngừng tính đến hôm nay (R7), 400
     * {@code FEE_NOT_IN_PROPERTY}; mỗi khoản một lần, {@code EXCLUDED} không kèm số lượng hay đơn giá, {@code OVERRIDE}
     * phải đổi ít nhất một trong hai, số lượng chỉ cho kiểu {@code FIXED}, mỗi ngày hiệu lực một giá, 400
     * {@code FEE_OVERRIDE_INVALID}; đơn giá đúng dạng của kiểu tính, 400 {@code FEE_RATE_INVALID}.
     */
    List<ContractFeeOverride.Value> feeOverrides(List<FeeOverrideRequest> requests, UUID propertyId) {
        LocalDate today = LocalDate.now(clock);
        Set<UUID> seen = new HashSet<>();
        List<ContractFeeOverride.Value> values = new ArrayList<>();
        for (FeeOverrideRequest o : requests) {
            if (!seen.add(o.feeItemId())) {
                throw invalidOverride("Mỗi khoản phí chỉ ghi đè một lần");
            }
            FeeItem fee = feeItems.findById(o.feeItemId())
                    .filter(f -> f.getPropertyId().equals(propertyId))
                    .filter(f -> f.getEndedOn() == null || f.getEndedOn().isAfter(today))
                    .orElseThrow(() -> new DomainException(HttpStatus.BAD_REQUEST, "FEE_NOT_IN_PROPERTY",
                            "Khoản phí không thuộc cơ sở của phòng hoặc đã ngừng áp dụng"));
            List<FeeRateRequest> rates = o.rates() == null ? List.of() : o.rates();
            if (o.mode() == FeeOverrideMode.EXCLUDED) {
                if (o.quantity() != null || !rates.isEmpty()) {
                    throw invalidOverride("Bỏ khoản phí (EXCLUDED) thì không gửi số lượng hay đơn giá");
                }
            } else {
                if (o.quantity() == null && rates.isEmpty()) {
                    throw invalidOverride("Ghi đè (OVERRIDE) phải đổi số lượng hoặc đơn giá");
                }
                if (o.quantity() != null && fee.getKind() != FeeKind.FIXED) {
                    throw invalidOverride("Chỉ khoản phí cố định mỗi tháng (FIXED) mới đổi được số lượng");
                }
                if (rates.stream().map(FeeRateRequest::effectiveFrom).distinct().count() != rates.size()) {
                    throw invalidOverride("Mỗi ngày hiệu lực chỉ có một đơn giá ghi đè");
                }
                rates.forEach(r -> FeeService.validateRate(fee.getKind(), r));
            }
            values.add(new ContractFeeOverride.Value(o.feeItemId(), o.mode(), o.quantity(), rates.stream()
                    .map(r -> new ContractFeeOverride.Rate(r.effectiveFrom(), r.unitPriceVnd(), r.tiers())).toList()));
        }
        return values;
    }

    private Contract find(UUID id) {
        return repository.findById(id).orElseThrow(
                () -> new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
    }

    /** So sánh rõ ràng (Q-41): bản vừa tải luôn mang phiên bản hiện tại nên chỉ {@code @Version} không bắt được. */
    private static void requireVersion(Contract contract, long version) {
        if (contract.getVersion() != version) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
    }

    /**
     * Tải và khóa dòng hợp đồng ({@code for update}) tới hết giao dịch, rồi so phiên bản (Q-41). Mọi thao tác sửa hợp
     * đồng đang chạy đi qua đây (kể cả báo trả phòng, {@link MoveOutService}), nên chúng chạy lần lượt với nhau và với
     * kích hoạt.
     */
    public Contract lockForChange(UUID id, long version) {
        Contract contract = repository.findForUpdate(id).orElseThrow(
                () -> new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        requireVersion(contract, version);
        return contract;
    }

    public static void requireActive(Contract contract) {
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, CONTRACT_NOT_ACTIVE,
                    "Chỉ làm được trên hợp đồng đang có hiệu lực");
        }
    }

    /** {@code ACTIVE} hoặc {@code NOTICE_GIVEN} (người ở cùng, tạm trú). */
    private static void requireRunning(Contract contract) {
        if (contract.getStatus() != ContractStatus.ACTIVE && contract.getStatus() != ContractStatus.NOTICE_GIVEN) {
            throw new DomainException(HttpStatus.CONFLICT, CONTRACT_NOT_ACTIVE,
                    "Chỉ làm được trên hợp đồng đang có hiệu lực hoặc đã báo trả phòng");
        }
    }

    /**
     * Gia hạn, rút ngắn, báo trả phòng: khóa như kích hoạt, dòng hợp đồng (đã khóa ở {@link #lockForChange}) rồi dòng
     * bản sao phòng (chạy lần lượt với kích hoạt trên cùng phòng), rồi khóa cơ sở (không đan xen với chốt kỳ; việc 10).
     */
    public void lockUnitAndProperty(Contract contract) {
        units.findByIdForUpdate(contract.getUnitId());
        propertyLock.acquire(contract.getPropertyId());
    }

    /** Tự tính lại bản tính chưa phát hành sau thay đổi đã ghi (Q-30); cùng giao dịch, lỗi thì hủy cả thay đổi. */
    public Change recalculate(Contract contract) {
        return new Change(contract, recalculation.recalculateUnissued(contract, null));
    }

    /**
     * Đổi ngày kết thúc và dòng lịch cùng lúc; người gọi đã qua {@link #lockUnitAndProperty}. Chồng ngày do ràng buộc
     * {@code occupancy_no_overlap} quyết lúc flush, không đọc trước để kiểm; vi phạm: 409 {@code OCCUPANCY_OVERLAP},
     * giao dịch hủy nên không còn gì được ghi.
     */
    private Contract moveEndDate(Contract contract, LocalDate newEndDate) {
        Occupancy occupancy = occupancyOf(contract);
        contract.changeEndDate(newEndDate);
        occupancy.cover(contract.getStartDate(), newEndDate);
        flushOccupancy();
        events.publish(contract);
        return contract;
    }

    /** Dòng lịch của hợp đồng đang chạy (luôn có từ lúc kích hoạt). */
    public Occupancy occupancyOf(Contract contract) {
        return occupancies.findBySourceId(contract.getId()).orElseThrow(() ->
                new IllegalStateException("Hợp đồng đang chạy không có dòng lịch: " + contract.getId()));
    }

    /**
     * Flush sau khi đổi dòng lịch: chồng ngày do ràng buộc {@code occupancy_no_overlap} quyết, vi phạm thành 409
     * {@code OCCUPANCY_OVERLAP} và cả giao dịch hủy.
     */
    public void flushOccupancy() {
        try {
            repository.flush();
        } catch (DataIntegrityViolationException e) {
            throw OccupancyOverlap.translate(e);
        }
    }

    /** Ghi một thay đổi đã áp vào {@code contract} và phát đúng một {@code ContractUpserted} (phiên bản +1). */
    public Contract commit(Contract contract, boolean ownChanged) {
        bumpVersionIfRowClean(contract, ownChanged);
        repository.flush();
        events.publish(contract);
        return contract;
    }

    /**
     * Chỉ bảng con đổi (hay chỉ phát lại): dòng hợp đồng không bẩn nên phải ép tăng phiên bản (bẩn mà ép thì tăng 2).
     * Khóa bi quan ghi phiên bản mới ngay (bản lạc quan chỉ tăng lúc xác nhận, sự kiện sẽ mang số cũ).
     */
    private void bumpVersionIfRowClean(Contract contract, boolean ownChanged) {
        if (!ownChanged) {
            entityManager.lock(contract, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        }
    }

    private static void requireDraft(Contract contract) {
        if (contract.getStatus() != ContractStatus.DRAFT) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_DRAFT",
                    "Chỉ sửa hoặc hủy được hợp đồng nháp");
        }
    }

    private static DomainException invalidOverride(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, "FEE_OVERRIDE_INVALID", message);
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }
}
