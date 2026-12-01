package vn.bmy.leasing.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.OneOffChargeRequest;
import vn.bmy.leasing.dto.OneOffChargeResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.OneOffCharge;
import vn.bmy.leasing.entity.OneOffKind;
import vn.bmy.leasing.entity.PeriodStatus;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.OneOffChargeRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Khoản phát sinh của hợp đồng theo kỳ (Q-21). Thêm: không kèm {@code periodId} thì gắn vào kỳ {@code OPEN} mới nhất
 * của cơ sở; kèm {@code periodId} thì vào đúng kỳ đó ({@link #addToPeriod}), kể cả kỳ đã chốt ("muốn đưa vào kỳ đã chốt
 * thì tính lại bản tính kỳ đó": quy tắc phát hành, rồi bản tính kỳ đó tự tính lại). Sửa, xóa: kỳ còn mở thì được; kỳ đã
 * chốt thì theo quy tắc tính lại ({@link #lockForEdit}) và bản tính phủ kỳ đó được tự tính lại (việc 10, Q-30). Khoản
 * phát sinh không đổi dòng hợp đồng, không có sự kiện riêng (lên bản tính kỳ).
 */
@Service
public class OneOffChargeService {

    private final OneOffChargeRepository charges;
    private final ContractRepository contracts;
    private final BillingPeriodRepository periods;
    private final TenantRepository tenants;
    private final UnitCopyRepository units;
    private final ReceivableRepository receivables;
    private final RecalculationService recalculation;

    public OneOffChargeService(OneOffChargeRepository charges, ContractRepository contracts,
            BillingPeriodRepository periods, TenantRepository tenants, UnitCopyRepository units,
            ReceivableRepository receivables, RecalculationService recalculation) {
        this.charges = charges;
        this.contracts = contracts;
        this.periods = periods;
        this.tenants = tenants;
        this.units = units;
        this.receivables = receivables;
        this.recalculation = recalculation;
    }

    /**
     * Thêm khoản phát sinh. Có {@code periodId}: vào đúng kỳ đó, kể cả kỳ đã chốt ({@link #addToPeriod}). Không có:
     * vào kỳ {@code OPEN} mới nhất của cơ sở của hợp đồng. Hợp đồng không có: 404 {@code CONTRACT_NOT_FOUND}; không
     * {@code ACTIVE}: 409 {@code CONTRACT_NOT_ACTIVE}; cơ sở không có kỳ mở: 409 {@code NO_OPEN_PERIOD}. Giá trị sai:
     * 400 {@code VALIDATION_FAILED}. Kỳ giữ khóa chia sẻ tới hết giao dịch để chốt kỳ chạy lần lượt.
     */
    @Transactional
    public OneOffChargeResponse add(UUID contractId, OneOffChargeRequest request) {
        if (request.periodId() != null) {
            return addToPeriod(contractId, request);
        }
        Contract contract = contracts.findById(contractId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        Normalized value = Normalized.of(request);
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Chỉ thêm được khoản phát sinh cho hợp đồng đang có hiệu lực");
        }
        BillingPeriod period = lockLatestOpenPeriod(contract.getPropertyId());
        requireStillActive(contractId);
        OneOffCharge charge = charges.saveAndFlush(new OneOffCharge(contractId, period.getId(), value.kind(),
                value.description(), value.amountVnd(), value.reason(), value.ticketId()));
        return OneOffChargeResponse.of(charge);
    }

    /**
     * Thêm vào kỳ {@code periodId} chỉ định (Q-21: "muốn đưa vào kỳ đã chốt thì tính lại bản tính kỳ đó"). Thứ tự: kỳ
     * có (404 {@code PERIOD_NOT_FOUND}; kỳ nạp lần đầu dưới khóa chia sẻ); hợp đồng có (404), giá trị (400), hợp đồng
     * {@code ACTIVE} (409 {@code CONTRACT_NOT_ACTIVE}); kỳ thuộc cơ sở của hợp đồng (400 {@code VALIDATION_FAILED}). Kỳ
     * còn mở: như thêm thường. Kỳ đã chốt: hợp đồng khóa {@code for update} (thứ tự như sửa kỳ đã chốt: kỳ → hợp đồng →
     * khóa cơ sở); hợp đồng không có bản tính ở đúng kỳ đó (bị bỏ vì rỗng, Q-51): 409 {@code PERIOD_CLOSED}, không có
     * gì để tính lại, thêm vào kỳ đang mở; rồi quy tắc phát hành ({@link RecalculationService#lockForPeriodData}: đã
     * phát hành thì chỉ quản trị), lưu, tự tính lại bản tính đó.
     */
    private OneOffChargeResponse addToPeriod(UUID contractId, OneOffChargeRequest request) {
        BillingPeriod period = lockPeriod(request.periodId());
        boolean closed = period.getStatus() != PeriodStatus.OPEN;
        Contract contract = (closed ? contracts.findForUpdate(contractId) : contracts.findById(contractId))
                .orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND",
                        "Không tìm thấy hợp đồng"));
        Normalized value = Normalized.of(request);
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Chỉ thêm được khoản phát sinh cho hợp đồng đang có hiệu lực");
        }
        if (!period.getPropertyId().equals(contract.getPropertyId())) {
            throw invalid("Kỳ không thuộc cơ sở của hợp đồng");
        }
        if (closed) {
            if (!receivables.existsByContractIdAndPeriodId(contractId, period.getId())) {
                throw new DomainException(HttpStatus.CONFLICT, "PERIOD_CLOSED",
                        "Kỳ đã chốt mà hợp đồng không có hóa đơn kỳ đó; hãy thêm khoản vào kỳ đang mở");
            }
            recalculation.lockForPeriodData(contract, Set.of(period.getPeriodMonth()));
        } else {
            requireStillActive(contractId);
        }
        OneOffCharge charge = charges.saveAndFlush(new OneOffCharge(contractId, period.getId(), value.kind(),
                value.description(), value.amountVnd(), value.reason(), value.ticketId()));
        if (closed) {
            recalculation.afterPeriodDataChange(contract, Set.of(period.getPeriodMonth()), Set.of());
        }
        return OneOffChargeResponse.of(charge);
    }

    /**
     * Sửa. Kỳ đã chốt: theo {@link #lockForEdit}, rồi tự tính lại. {@code version} lệch: 409 {@code CONCURRENT_UPDATE}.
     * Không có gì đổi thì không ghi, phiên bản giữ nguyên, không tính lại.
     */
    @Transactional
    public OneOffChargeResponse update(UUID id, OneOffChargeRequest request) {
        OneOffCharge charge = charges.findById(id).orElseThrow(OneOffChargeService::notFound);
        requireNotSettled(charge);
        BillingPeriod period = lockPeriod(charge.getPeriodId());
        Contract closedContract = lockForEdit(charge, period);
        requireVersion(charge, request.version());
        Normalized value = Normalized.of(request);
        boolean changed = charge.apply(value.kind(), value.description(), value.amountVnd(), value.reason(),
                value.ticketId());
        charges.flush();
        if (closedContract != null && changed) {
            recalculation.afterPeriodDataChange(closedContract, Set.of(period.getPeriodMonth()), Set.of());
        }
        return OneOffChargeResponse.of(charge);
    }

    /** Xóa. Kỳ đã chốt: theo {@link #lockForEdit}, rồi tự tính lại. {@code version} lệch: 409 {@code CONCURRENT_UPDATE}. */
    @Transactional
    public void delete(UUID id, long version) {
        OneOffCharge charge = charges.findById(id).orElseThrow(OneOffChargeService::notFound);
        requireNotSettled(charge);
        BillingPeriod period = lockPeriod(charge.getPeriodId());
        Contract closedContract = lockForEdit(charge, period);
        requireVersion(charge, version);
        charges.delete(charge);
        charges.flush();
        if (closedContract != null) {
            recalculation.afterPeriodDataChange(closedContract, Set.of(period.getPeriodMonth()), Set.of());
        }
    }

    /** Khoản của một kỳ kèm mã phòng và họ tên khách (không số điện thoại, không số giấy tờ). */
    @Transactional(readOnly = true)
    public List<OneOffChargeResponse> listByPeriod(UUID periodId) {
        if (!periods.existsById(periodId)) {
            throw periodNotFound();
        }
        List<OneOffCharge> list = charges.findByPeriodIdOrderByCreatedAtAscIdAsc(periodId);
        Map<UUID, Contract> contractById = contracts.findAllById(
                list.stream().map(OneOffCharge::getContractId).distinct().toList()).stream()
                .collect(Collectors.toMap(Contract::getId, c -> c));
        Map<UUID, Tenant> tenantById = tenants.findAllById(
                contractById.values().stream().map(Contract::getTenantId).distinct().toList()).stream()
                .collect(Collectors.toMap(Tenant::getId, t -> t));
        Map<UUID, UnitCopyResponse> unitById = new HashMap<>(units.findAllById(
                contractById.values().stream().map(Contract::getUnitId).distinct().toList()));
        return list.stream().map(charge -> {
            Contract contract = contractById.get(charge.getContractId());
            UnitCopyResponse unit = unitById.get(contract.getUnitId());
            Tenant tenant = tenantById.get(contract.getTenantId());
            return OneOffChargeResponse.of(charge, unit == null ? null : unit.code(),
                    tenant == null ? null : tenant.getFullName());
        }).toList();
    }

    /**
     * Kỳ đang mở đã giữ khóa chia sẻ: đọc lại trạng thái hợp đồng từ database (hợp đồng đọc lúc đầu không khóa). Hủy hợp
     * đồng nhập khóa ghi các dòng kỳ đang mở trước khi kiểm khoản phát sinh; lần thêm chờ dòng kỳ đó thì sau khi hủy
     * xác nhận thấy hợp đồng đã hủy: 409 {@code CONTRACT_NOT_ACTIVE}, không chèn (phán quyết R10 của 2e).
     */
    private void requireStillActive(UUID contractId) {
        if (contracts.findStatus(contractId).orElse(null) != ContractStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Chỉ thêm được khoản phát sinh cho hợp đồng đang có hiệu lực");
        }
    }

    /**
     * Quy tắc sửa, xóa khoản phát sinh (Q-21, Q-30, Q-39), nơi duy nhất kiểm; kỳ đã giữ khóa chia sẻ. Kỳ còn mở: được,
     * trả {@code null}. Kỳ đã chốt (việc 10): khóa dòng hợp đồng rồi khóa cơ sở và các bản tính
     * ({@link RecalculationService#lockForPeriodData}); bản tính phủ kỳ đó đã phát hành thì chỉ quản trị (nhân viên:
     * 403 {@code FORBIDDEN}); trả hợp đồng đã khóa để người gọi tự tính lại sau khi ghi. Khóa chia sẻ trên dòng kỳ đã
     * chốt giữ trước khóa hợp đồng không gây khóa chéo: không ai khóa ghi dòng kỳ đã chốt.
     */
    private Contract lockForEdit(OneOffCharge charge, BillingPeriod period) {
        if (period.getStatus() == PeriodStatus.OPEN) {
            return null;
        }
        Contract contract = contracts.findForUpdate(charge.getContractId()).orElseThrow(
                () -> new IllegalStateException("Khoản phát sinh trỏ tới hợp đồng không tồn tại: " + charge.getId()));
        recalculation.lockForPeriodData(contract, Set.of(period.getPeriodMonth()));
        return contract;
    }

    /**
     * Kỳ {@code OPEN} mới nhất của cơ sở, đã giữ khóa chia sẻ. Tìm chỉ lấy mã rồi mới nạp thực thể dưới khóa, nên
     * trạng thái đọc được là trạng thái sau mọi lần chốt đang chạy. Nếu kỳ vừa bị chốt trong lúc chờ khóa thì tìm lại
     * một lần kỳ mở mới hơn; không còn kỳ mở: 409 {@code NO_OPEN_PERIOD}.
     */
    private BillingPeriod lockLatestOpenPeriod(UUID propertyId) {
        UUID id = periods.findLatestIdByStatus(propertyId, PeriodStatus.OPEN).orElseThrow(
                OneOffChargeService::noOpenPeriod);
        BillingPeriod period = lockPeriod(id);
        if (period.getStatus() == PeriodStatus.OPEN) {
            return period;
        }
        UUID newer = periods.findLatestIdByStatus(propertyId, PeriodStatus.OPEN).orElseThrow(
                OneOffChargeService::noOpenPeriod);
        period = lockPeriod(newer);
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw noOpenPeriod();
        }
        return period;
    }

    private static DomainException noOpenPeriod() {
        return new DomainException(HttpStatus.CONFLICT, "NO_OPEN_PERIOD",
                "Cơ sở chưa có kỳ nào đang mở để nhận khoản phát sinh");
    }

    private BillingPeriod lockPeriod(UUID periodId) {
        return periods.findForShare(periodId).orElseThrow(OneOffChargeService::periodNotFound);
    }

    /**
     * Khoản đã lên quyết toán (kế hoạch 2d, việc 7): 409 {@code SETTLEMENT_CLOSED}. Chốt quyết toán ghi dấu lên dòng
     * khoản (phiên bản tăng), nên một lần sửa đã nạp khoản trước đó gặp {@code @Version} lúc ghi và cũng nhận 409.
     */
    private static void requireNotSettled(OneOffCharge charge) {
        if (charge.getSettlementReceivableId() != null) {
            throw new DomainException(HttpStatus.CONFLICT, "SETTLEMENT_CLOSED",
                    "Khoản phát sinh đã lên quyết toán: không sửa, không xóa được nữa");
        }
    }

    private static void requireVersion(OneOffCharge charge, Long version) {
        if (!charge.getVersion().equals(version)) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "ONE_OFF_NOT_FOUND", "Không tìm thấy khoản phát sinh");
    }

    private static DomainException periodNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "PERIOD_NOT_FOUND", "Không tìm thấy kỳ");
    }

    private static DomainException invalid(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED, message);
    }

    /** Giá trị đã cắt khoảng trắng và kiểm quy tắc về dấu của số tiền (Q-21, Q-34). */
    private record Normalized(OneOffKind kind, String description, long amountVnd, String reason, UUID ticketId) {

        static Normalized of(OneOffChargeRequest request) {
            long amount = request.amountVnd();
            String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
            if (amount == 0) {
                throw invalid("Số tiền phải khác 0");
            }
            if (request.kind() == OneOffKind.DEPOSIT_TOPUP && amount < 0) {
                throw invalid("Cọc bổ sung phải là số dương");
            }
            if (amount < 0 && reason == null) {
                throw invalid("Khoản âm phải có lý do");
            }
            return new Normalized(request.kind(), request.description().strip(), amount, reason, request.ticketId());
        }
    }
}
