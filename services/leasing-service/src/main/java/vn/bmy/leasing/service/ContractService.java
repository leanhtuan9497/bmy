package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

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
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractFeeOverride;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeOverrideMode;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.Occupant;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.PropertySettings;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.FeeItemRepository;
import vn.bmy.leasing.repository.PropertySettingsRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Hợp đồng nháp (7.2, 7.2b, 7.3): tạo, sửa, hủy, xem, tìm. Nháp chưa giữ chỗ trên lịch phòng, không kiểm chồng
 * ngày, nhưng mỗi lần đổi phát đúng một {@code ContractUpserted} với phiên bản tăng đúng 1 (Q-34, Q-41).
 */
@Service
public class ContractService {

    private final ContractRepository repository;
    private final TenantRepository tenants;
    private final UnitCopyRepository units;
    private final PropertySettingsRepository settings;
    private final FeeItemRepository feeItems;
    private final FeeService fees;
    private final ContractEvents events;
    private final EntityManager entityManager;
    private final Clock clock;

    public ContractService(ContractRepository repository, TenantRepository tenants, UnitCopyRepository units,
            PropertySettingsRepository settings, FeeItemRepository feeItems, FeeService fees, ContractEvents events,
            EntityManager entityManager, Clock clock) {
        this.repository = repository;
        this.tenants = tenants;
        this.units = units;
        this.settings = settings;
        this.feeItems = feeItems;
        this.fees = fees;
        this.events = events;
        this.entityManager = entityManager;
        this.clock = clock;
    }

    /** Tạo nháp, phát {@code ContractUpserted} phiên bản 0. Không kiểm chồng lịch với hợp đồng khác. */
    @Transactional
    public Contract createDraft(ContractDraftRequest request) {
        Contract.Terms terms = terms(request);
        List<ContractFeeOverride.Value> overrides = feeOverrides(request, terms.propertyId());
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
        List<ContractFeeOverride.Value> overrides = feeOverrides(request, terms.propertyId());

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
        if (!ownChanged) {
            // Chỉ bảng con đổi: hợp đồng không bẩn nên phải ép tăng phiên bản (bẩn mà ép thì tăng 2). Khóa bi quan
            // ghi phiên bản mới ngay (bản lạc quan chỉ tăng lúc xác nhận, sự kiện sẽ mang số cũ).
            entityManager.lock(contract, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        }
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
                appliedFees(contract));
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
        if (request.endDate() != null && request.endDate().isBefore(request.startDate())) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Ngày kết thúc không được trước ngày bắt đầu");
        }
        PaymentSchedule custom = request.schedule() == null ? null : request.schedule().toSchedule(request.startDate());
        UnitCopyResponse unit = units.findById(request.unitId()).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "UNIT_NOT_FOUND", "Chưa có phòng này trong dữ liệu Cho thuê"));
        if (!unit.active()) {
            throw new DomainException(HttpStatus.CONFLICT, "UNIT_INACTIVE",
                    "Phòng đã ngừng dùng, không lập hợp đồng được");
        }
        if (!tenants.existsById(request.tenantId())) {
            throw new DomainException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Không tìm thấy khách thuê");
        }
        PaymentSchedule defaults = settings.findById(unit.propertyId())
                .orElseGet(() -> PropertySettings.defaults(unit.propertyId())).getSchedule();
        PaymentSchedule schedule = custom == null ? defaults : custom;
        long deposit = request.depositVnd() == null ? request.rentVnd() : request.depositVnd();
        return new Contract.Terms(unit.id(), unit.propertyId(), unit.ownerId(), request.tenantId(),
                request.startDate(), request.endDate(), deposit, schedule, !schedule.equals(defaults));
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
    private List<ContractFeeOverride.Value> feeOverrides(ContractDraftRequest request, UUID propertyId) {
        LocalDate today = LocalDate.now(clock);
        Set<UUID> seen = new HashSet<>();
        List<ContractFeeOverride.Value> values = new ArrayList<>();
        for (FeeOverrideRequest o : request.feeOverridesOrEmpty()) {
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
