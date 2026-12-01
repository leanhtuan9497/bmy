package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.ContractImportRequest;
import vn.bmy.leasing.dto.ContractImportResponse;
import vn.bmy.leasing.dto.ContractResponse;
import vn.bmy.leasing.dto.OccupantRequest;
import vn.bmy.leasing.dto.OpeningBalanceEditRequest;
import vn.bmy.leasing.dto.OpeningBalanceRequest;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractBillingState;
import vn.bmy.leasing.entity.ContractFeeOverride;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverStatus;
import vn.bmy.leasing.entity.OpeningBalance;
import vn.bmy.leasing.entity.OpeningBalanceStatus;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.PeriodStatus;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractBillingStateRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.HandoverRepository;
import vn.bmy.leasing.repository.OccupancyRepository;
import vn.bmy.leasing.repository.OneOffChargeRepository;
import vn.bmy.leasing.repository.OpeningBalanceRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.StoredFileRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Nhập một hợp đồng đã chạy từ trước khi có hệ thống (8.1b; kế hoạch 2e, việc 2; Q-09, Q-31, Q-33). Hợp đồng vào thẳng
 * {@code ACTIVE}, {@code imported = true}, không có bản tính hóa đơn đầu và không phát {@code ReceivableCalculated};
 * trạng thái mở đầu nằm ở {@code opening_balance} và đi sang Tài chính bằng {@code OpeningBalanceUpserted}.
 *
 * <p>Một giao dịch, thứ tự khóa như kích hoạt: dòng {@code unit_copy} ({@code for update}; các lần nhập và kích hoạt
 * trên cùng phòng chạy lần lượt) → khóa cơ sở ({@link PropertyLock}; không đan xen với mở, chốt kỳ) → ghi. Chồng lịch
 * do ràng buộc {@code occupancy_no_overlap} quyết. Kiểm và dựng các cột hợp đồng dùng lại {@link ContractService},
 * kiểm phòng còn hợp đồng hết hạn chưa xử lý và giữ chỗ trên lịch dùng lại {@link ActivationService}, kiểm và ghi chỉ
 * số mở đầu dùng lại {@link MeterService}.
 */
@Service
public class ContractImportService {

    static final String IMPORT_ALREADY_ENDED = "IMPORT_ALREADY_ENDED";
    static final String OPENING_DEBT_DESCRIPTION_REQUIRED = "OPENING_DEBT_DESCRIPTION_REQUIRED";
    static final String RENT_PAID_THROUGH_NOT_MONTH_END = "RENT_PAID_THROUGH_NOT_MONTH_END";
    static final String RENT_PAID_THROUGH_AFTER_END = "RENT_PAID_THROUGH_AFTER_END";
    static final String FEES_CHARGED_THROUGH_TOO_EARLY = "FEES_CHARGED_THROUGH_TOO_EARLY";
    static final String CONTRACT_NOT_IMPORTED = "CONTRACT_NOT_IMPORTED";
    static final String OPENING_BALANCE_LOCKED = "OPENING_BALANCE_LOCKED";
    static final String IMPORT_HAS_LOCKED_HANDOVER = "IMPORT_HAS_LOCKED_HANDOVER";
    static final String IMPORT_HAS_CHARGES = "IMPORT_HAS_CHARGES";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final ContractRepository contracts;
    private final UnitCopyRepository units;
    private final BillingPeriodRepository periods;
    private final ContractBillingStateRepository billingStates;
    private final ContractService contractService;
    private final ActivationService activations;
    private final MeterService meters;
    private final ContractEvents contractEvents;
    private final OpeningBalanceEvents openingBalanceEvents;
    private final PropertyLock propertyLock;
    private final TenantRepository tenants;
    private final OpeningBalanceRepository openingBalances;
    private final ReceivableRepository receivables;
    private final HandoverRepository handovers;
    private final OccupancyRepository occupancies;
    private final StoredFileRepository storedFiles;
    private final FileService files;
    private final EntityManager entityManager;
    private final OneOffChargeRepository oneOffCharges;
    private final Clock clock;

    public ContractImportService(ContractRepository contracts, UnitCopyRepository units,
            BillingPeriodRepository periods, ContractBillingStateRepository billingStates,
            ContractService contractService, ActivationService activations, MeterService meters,
            ContractEvents contractEvents, OpeningBalanceEvents openingBalanceEvents, PropertyLock propertyLock,
            TenantRepository tenants, OpeningBalanceRepository openingBalances, ReceivableRepository receivables,
            HandoverRepository handovers, OccupancyRepository occupancies, StoredFileRepository storedFiles,
            FileService files, EntityManager entityManager, OneOffChargeRepository oneOffCharges, Clock clock) {
        this.oneOffCharges = oneOffCharges;
        this.openingBalances = openingBalances;
        this.receivables = receivables;
        this.handovers = handovers;
        this.occupancies = occupancies;
        this.storedFiles = storedFiles;
        this.files = files;
        this.entityManager = entityManager;
        this.tenants = tenants;
        this.contracts = contracts;
        this.units = units;
        this.periods = periods;
        this.billingStates = billingStates;
        this.contractService = contractService;
        this.activations = activations;
        this.meters = meters;
        this.contractEvents = contractEvents;
        this.openingBalanceEvents = openingBalanceEvents;
        this.propertyLock = propertyLock;
        this.clock = clock;
    }

    /**
     * Thứ tự kiểm: ngày bắt đầu không sau hôm nay (400 {@code VALIDATION_FAILED}); ngày kết thúc không trước hôm nay
     * (400 {@code IMPORT_ALREADY_ENDED}; đúng hôm nay được); nợ lớn hơn 0 phải có diễn giải (400
     * {@code OPENING_DEBT_DESCRIPTION_REQUIRED}); giai đoạn giá đầu bắt đầu đúng ngày bắt đầu, không trùng ngày (400
     * {@code VALIDATION_FAILED}), trong thời hạn (400 {@code RENT_PERIOD_OUT_OF_RANGE}); tạm trú (400); con trỏ phí gửi
     * lên trong khoảng (400). Khóa dòng bản sao phòng: phòng có (404 {@code UNIT_NOT_FOUND}), đang dùng (409
     * {@code UNIT_INACTIVE}). Phòng, khách, lịch như nháp; khách có điện thoại hoặc email (409
     * {@code CONTRACT_INCOMPLETE}; phán quyết R3 của 2e, Q-52); mốc tiền thuê đã trả ({@link #requireRentPaidThrough}:
     * 400 {@code RENT_PAID_THROUGH_AFTER_END}, {@code RENT_PAID_THROUGH_NOT_MONTH_END}); giai đoạn giá sau là ngày đầu
     * một tháng tiền thuê (400 {@code RENT_PERIOD_NOT_MONTH_START}); ghi đè phí như nháp. Khóa cơ sở. Phòng không còn
     * hợp đồng hết hạn chưa xử lý (409 {@code UNIT_HAS_EXPIRED_CONTRACT}); chỉ số mở đầu (400
     * {@code OPENING_READING_REQUIRED}, {@code OPENING_READING_AFTER_PERIOD} …); con trỏ phí gửi lên không trước mặc
     * định (400 {@code FEES_CHARGED_THROUGH_TOO_EARLY}; phán quyết R5); lịch không chồng (409 {@code OCCUPANCY_OVERLAP}).
     */
    @Transactional
    public ContractImportResponse importContract(ContractImportRequest request) {
        LocalDate today = LocalDate.now(clock);
        LocalDate start = request.startDate();
        OpeningBalanceRequest opening = request.openingBalance();
        if (start.isAfter(today)) {
            throw badRequest(Problems.VALIDATION_FAILED, "Ngày bắt đầu của hợp đồng nhập phải là ngày thật, không sau"
                    + " hôm nay (" + DATE.format(today) + "). Hợp đồng chưa bắt đầu thì lập hợp đồng mới.");
        }
        if (request.endDate() != null && request.endDate().isBefore(today)) {
            throw badRequest(IMPORT_ALREADY_ENDED, "Hợp đồng đã qua ngày kết thúc ("
                    + DATE.format(request.endDate()) + "), không nhập bằng đường này.");
        }
        String description = opening.debtDescription() == null || opening.debtDescription().isBlank() ? null
                : opening.debtDescription().strip();
        if (opening.openingDebtVnd() > 0 && description == null) {
            throw badRequest(OPENING_DEBT_DESCRIPTION_REQUIRED, "Có số còn nợ thì phải ghi diễn giải");
        }
        List<ContractImportRequest.RentPeriod> rentPeriods = request.rentPeriods().stream()
                .sorted(Comparator.comparing(ContractImportRequest.RentPeriod::effectiveFrom)).toList();
        requireRentPeriodDates(rentPeriods, start, request.endDate());
        if (request.residence() != null) {
            ContractService.requireValidResidence(request.residence().status(), request.residence().registeredOn(),
                    today);
        }
        YearMonth requestedFees = request.feesChargedThrough();
        if (requestedFees != null && (requestedFees.isAfter(YearMonth.from(today))
                || requestedFees.isBefore(YearMonth.from(start).minusMonths(1)))) {
            throw badRequest(Problems.VALIDATION_FAILED, "Phí đã tính đến tháng phải từ tháng liền trước tháng bắt"
                    + " đầu hợp đồng đến tháng hiện tại");
        }

        // Thứ tự khóa: dòng bản sao phòng, rồi (khóa chia sẻ dòng khách trong terms) khóa cơ sở.
        UnitCopyResponse unit = units.findByIdForUpdate(request.unitId()).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "UNIT_NOT_FOUND", "Chưa có phòng này trong dữ liệu Cho thuê"));
        if (!unit.active()) {
            throw new DomainException(HttpStatus.CONFLICT, "UNIT_INACTIVE",
                    "Phòng đã ngừng dùng, không nhập hợp đồng được");
        }
        Contract.Terms terms = contractService.terms(unit.id(), request.tenantId(), start, request.endDate(),
                opening.depositHeldVnd(), request.schedule());
        // Phán quyết R3 (2e; Q-52): như kích hoạt, khách đứng tên phải có điện thoại hoặc email. Dòng khách đã được
        // terms khóa chia sẻ và nạp vào phiên.
        Tenant tenant = tenants.findById(request.tenantId()).orElseThrow(
                () -> new IllegalStateException("Khách vừa kiểm đã không còn: " + request.tenantId()));
        if (tenant.getPhone() == null && tenant.getEmail() == null) {
            throw new DomainException(HttpStatus.CONFLICT, ActivationService.CONTRACT_INCOMPLETE,
                    "Khách đứng tên chưa có số điện thoại hoặc email");
        }
        RentCalendar calendar = new RentCalendar(terms.schedule(), start);
        requireRentPaidThrough(terms.schedule(), start, request.endDate(), opening.rentPaidThrough());
        rentPeriods.stream().skip(1)
                .forEach(p -> ContractService.requireRentMonthStart(calendar, p.effectiveFrom()));
        List<ContractFeeOverride.Value> overrides = contractService.feeOverrides(request.feeOverridesOrEmpty(),
                unit.propertyId());

        propertyLock.acquire(unit.propertyId());
        Contract contract = new Contract(terms);
        activations.requireNoExpiredContract(contract, today);
        meters.validateOpeningReadings(unit.id(), unit.propertyId(), start, request.openingReadingsOrEmpty());
        YearMonth defaultFees = defaultFeesChargedThrough(unit.propertyId(), today);
        if (requestedFees != null && requestedFees.isBefore(defaultFees)) {
            // Phán quyết R5 (2e; Q-33): không thu lùi phí; các tháng trước đã xử lý ngoài hệ thống, thiếu thì vào nợ.
            throw badRequest(FEES_CHARGED_THROUGH_TOO_EARLY, "Phí đã tính đến tháng không được trước "
                    + defaultFees.format(MONTH) + " (phí các tháng trước đó coi như đã xử lý ngoài hệ thống; phần còn"
                    + " thiếu cộng vào số còn nợ mở đầu)");
        }
        YearMonth feesThrough = requestedFees != null ? requestedFees : defaultFees;

        contract.replaceOccupants(request.occupantsOrEmpty().stream().map(OccupantRequest::toValue).toList());
        contract.setInitialRent(rentPeriods.get(0).rentVnd());
        rentPeriods.stream().skip(1).forEach(p -> contract.addRentPeriod(p.effectiveFrom(), p.rentVnd()));
        contract.addFeeOverrides(overrides);
        contract.setFeesCustomized(!overrides.isEmpty());
        if (request.residence() != null) {
            contract.changeResidence(request.residence().status(), request.residence().registeredOn());
        }
        contract.markImported();
        contract.activate(unit.propertyId(), unit.ownerId(), Instant.now(clock));
        contracts.saveAndFlush(contract);
        activations.reserve(contract);
        meters.recordOpeningReadings(contract.getId(), request.openingReadingsOrEmpty());
        billingStates.save(new ContractBillingState(contract.getId(), feesThrough));
        contracts.flush();

        // Đúng hai tin: hợp đồng (phiên bản 0, như mọi hợp đồng mới) rồi số dư mở đầu (phiên bản 0, phán quyết R1);
        // phát kể cả khi cọc và nợ đều 0 (Tài chính tự bỏ qua số 0).
        contractEvents.publish(contract);
        openingBalanceEvents.publish(OpeningBalance.create(contract.getId(), opening.depositHeldVnd(),
                opening.openingDebtVnd(), description, opening.rentPaidThrough()), contract);
        return new ContractImportResponse(contractService.view(contract.getId()), feesThrough.toString());
    }

    /**
     * Sửa số dư mở đầu của hợp đồng nhập (kế hoạch 2e, việc 4; Q-32, Q-41). Thứ tự kiểm: diễn giải khi nợ lớn hơn 0
     * (400 {@code OPENING_DEBT_DESCRIPTION_REQUIRED}); khóa dòng hợp đồng (lần nạp đầu): có (404), là hợp đồng nhập (409
     * {@code CONTRACT_NOT_IMPORTED}); nạp số dư sau khóa: phiên bản số dư (409 {@code CONCURRENT_UPDATE}); hợp đồng
     * {@code ACTIVE} và số dư {@code ACTIVE} (409 {@code CONTRACT_NOT_ACTIVE}; đã báo trả thì hủy báo trả trước). Khóa
     * dòng bản sao phòng, khóa cơ sở, rồi chưa có bản tính nào, mọi loại, kể cả bản đã hủy (409
     * {@code OPENING_BALANCE_LOCKED}; chốt kỳ tạo bản tính khi giữ khóa cơ sở nên không lọt). Mốc "tiền thuê đã trả
     * đến" chỉ kiểm khi đổi ({@link #requireRentPaidThrough} theo lịch và ngày kết thúc hiện tại); con trỏ phí chỉ kiểm
     * khi gửi lên và khác giá trị đang lưu (cận như lúc nhập, cận dưới là giá trị mặc định tính lại lúc sửa; 400
     * {@code VALIDATION_FAILED}, {@code FEES_CHARGED_THROUGH_TOO_EARLY}). Không đổi gì: không ghi, không phát. Có đổi:
     * số dư tăng đúng một phiên bản và phát một {@code OpeningBalanceUpserted} (kể cả khi chỉ con trỏ phí đổi); cọc đổi
     * thì cọc của hợp đồng đổi theo và phát một {@code ContractUpserted} ({@link ContractService#commit}).
     */
    @Transactional
    public ContractImportResponse editOpeningBalance(UUID contractId, OpeningBalanceEditRequest request) {
        String description = request.debtDescription() == null || request.debtDescription().isBlank() ? null
                : request.debtDescription().strip();
        if (request.openingDebtVnd() > 0 && description == null) {
            throw badRequest(OPENING_DEBT_DESCRIPTION_REQUIRED, "Có số còn nợ thì phải ghi diễn giải");
        }
        Contract contract = lockImported(contractId);
        OpeningBalance balance = balanceOf(contract);
        if (!balance.getVersion().equals(request.version())) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        requireActive(contract, balance);
        lockUnitAndPropertyAndRequireNoReceivable(contract);

        LocalDate paidThrough = request.rentPaidThrough();
        if (!paidThrough.equals(balance.getRentPaidThrough())) {
            requireRentPaidThrough(contract.getSchedule(), contract.getStartDate(), contract.getEndDate(), paidThrough);
        }
        ContractBillingState state = billingStates.findById(contractId).orElseThrow(() ->
                new IllegalStateException("Hợp đồng nhập không có con trỏ phí: " + contractId));
        YearMonth requestedFees = request.feesChargedThrough();
        boolean feesChanged = requestedFees != null && !requestedFees.equals(state.getFeesChargedThrough());
        if (feesChanged) {
            LocalDate today = LocalDate.now(clock);
            if (requestedFees.isAfter(YearMonth.from(today))
                    || requestedFees.isBefore(YearMonth.from(contract.getStartDate()).minusMonths(1))) {
                throw badRequest(Problems.VALIDATION_FAILED, "Phí đã tính đến tháng phải từ tháng liền trước tháng"
                        + " bắt đầu hợp đồng đến tháng hiện tại");
            }
            YearMonth defaultFees = defaultFeesChargedThrough(contract.getPropertyId(), today);
            if (requestedFees.isBefore(defaultFees)) {
                throw badRequest(FEES_CHARGED_THROUGH_TOO_EARLY, "Phí đã tính đến tháng không được trước "
                        + defaultFees.format(MONTH) + " (phí các tháng trước đó coi như đã xử lý ngoài hệ thống; phần"
                        + " còn thiếu cộng vào số còn nợ mở đầu)");
            }
        }

        boolean balanceChanged = balance.set(request.depositHeldVnd(), request.openingDebtVnd(), description,
                paidThrough);
        if (!balanceChanged && !feesChanged) {
            return new ContractImportResponse(contractService.view(contractId), state.getFeesChargedThrough()
                    .toString());
        }
        boolean depositChanged = contract.changeDeposit(request.depositHeldVnd());
        if (feesChanged) {
            state.chargeFeesThrough(requestedFees);
            billingStates.flush();
        }
        if (depositChanged) {
            contractService.commit(contract, true);
        }
        if (!balanceChanged) {
            // Chỉ con trỏ phí đổi: dòng số dư không bẩn, ép tăng phiên bản để lần sửa sau thấy (Q-41).
            entityManager.lock(balance, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        }
        openingBalanceEvents.publish(balance, contract);
        return new ContractImportResponse(contractService.view(contractId), state.getFeesChargedThrough().toString());
    }

    /**
     * Hủy hợp đồng nhập (kế hoạch 2e, việc 4; Q-32): nhập nhầm cả hợp đồng. Khóa: các dòng biên bản của hợp đồng (theo
     * mã; thứ tự chung biên bản → hợp đồng, như khóa biên bản) rồi dòng hợp đồng (lần nạp đầu) → bản sao phòng → khóa
     * cơ sở → các dòng kỳ đang mở theo tháng (phán quyết R10) → tệp → lần đọc. Thứ tự kiểm: có (404), phiên bản hợp
     * đồng hoặc danh sách biên bản đã đổi sau khi khóa (409 {@code CONCURRENT_UPDATE}), là hợp đồng nhập (409
     * {@code CONTRACT_NOT_IMPORTED}), {@code ACTIVE} (409 {@code CONTRACT_NOT_ACTIVE}), chưa có bản tính nào (409
     * {@code OPENING_BALANCE_LOCKED}), không có biên bản đã khóa (409 {@code IMPORT_HAS_LOCKED_HANDOVER}), không có
     * khoản phát sinh nào (409 {@code IMPORT_HAS_CHARGES}). Rồi xóa
     * dòng lịch, lần đọc nhận phòng cùng ảnh, biên bản nháp cùng tệp, dòng con trỏ phí; hợp đồng → {@code CANCELLED}
     * (một {@code ContractUpserted}); số dư → {@code CANCELLED}, phiên bản + 1 (một {@code OpeningBalanceUpserted}).
     * Phòng nhập lại được ngay.
     */
    @Transactional
    public ContractResponse cancelImport(UUID contractId, long version) {
        List<UUID> lockedIds = handovers.findIdsByContractId(contractId);
        List<Handover> handoverRows = new ArrayList<>();
        for (UUID handoverId : lockedIds) {
            handovers.findForUpdate(handoverId).ifPresent(handoverRows::add);
        }
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(ContractImportService::contractNotFound);
        if (contract.getVersion() != version
                || !new HashSet<>(handovers.findIdsByContractId(contractId)).equals(new HashSet<>(lockedIds))) {
            // Vòng sửa 1, minor 1: biên bản lập (hay bị xóa) giữa lúc đọc danh sách và lúc khóa hợp đồng; lập biên bản
            // khóa dòng hợp đồng nên sau khóa này danh sách không đổi nữa.
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        requireImported(contract);
        OpeningBalance balance = balanceOf(contract);
        requireActive(contract, balance);
        lockUnitAndPropertyAndRequireNoReceivable(contract);
        // Phán quyết R10: khóa ghi các dòng kỳ đang mở theo tháng (như chốt quyết toán): chờ mọi lần thêm khoản phát
        // sinh đang giữ khóa chia sẻ xác nhận xong, và lần thêm mới sẽ thấy hợp đồng đã hủy.
        periods.lockOpenOfProperty(contract.getPropertyId());
        if (handoverRows.stream().anyMatch(h -> h.getStatus() != HandoverStatus.DRAFT)) {
            throw new DomainException(HttpStatus.CONFLICT, IMPORT_HAS_LOCKED_HANDOVER,
                    "Hợp đồng đã có biên bản bàn giao đã khóa (chứng cứ đã ký), không hủy nhập được");
        }
        if (oneOffCharges.existsByContractId(contractId)) {
            throw new DomainException(HttpStatus.CONFLICT, IMPORT_HAS_CHARGES,
                    "Hợp đồng còn khoản phát sinh: xóa các khoản đó trước rồi hủy (khoản của hợp đồng đã hủy không lên"
                            + " hóa đơn nào)");
        }

        // Tệp trước, lần đọc sau: khóa một lượt (theo mã) mọi tệp sắp xóa, của biên bản nháp và ảnh đồng hồ.
        List<UUID> handoverIds = handoverRows.stream().map(Handover::getId).toList();
        List<UUID> handoverFiles = handoverIds.isEmpty() ? List.of()
                : storedFiles.findIdsByOwners(FileOwnerType.HANDOVER, handoverIds);
        List<UUID> toLock = new ArrayList<>(handoverFiles);
        toLock.addAll(meters.moveInPhotos(contractId));
        files.lockForRemoval(toLock);
        meters.removeMoveInReadings(contractId);
        handoverRows.forEach(handovers::delete);
        handovers.flush();
        handoverFiles.forEach(files::deleteQuietly);

        occupancies.delete(contractService.occupancyOf(contract));
        billingStates.findById(contractId).ifPresent(billingStates::delete);
        contract.cancel();
        contractService.commit(contract, true);
        balance.cancel();
        openingBalanceEvents.publish(balance, contract);
        return contractService.view(contractId);
    }

    /** Khóa dòng hợp đồng (lần nạp đầu) và đòi hợp đồng nhập: 404 {@code CONTRACT_NOT_FOUND}, 409 {@code CONTRACT_NOT_IMPORTED}. */
    private Contract lockImported(UUID contractId) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(ContractImportService::contractNotFound);
        requireImported(contract);
        return contract;
    }

    private static void requireImported(Contract contract) {
        if (!contract.isImported()) {
            throw new DomainException(HttpStatus.CONFLICT, CONTRACT_NOT_IMPORTED,
                    "Chỉ hợp đồng nhập (đang chạy trước khi có hệ thống) mới có số dư mở đầu");
        }
    }

    private OpeningBalance balanceOf(Contract contract) {
        return openingBalances.findById(contract.getId()).orElseThrow(() ->
                new IllegalStateException("Hợp đồng nhập không có số dư mở đầu: " + contract.getId()));
    }

    /** Hợp đồng {@code ACTIVE} và số dư {@code ACTIVE}; không thì 409 {@code CONTRACT_NOT_ACTIVE}. */
    private static void requireActive(Contract contract, OpeningBalance balance) {
        if (contract.getStatus() != ContractStatus.ACTIVE || balance.getStatus() != OpeningBalanceStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, ContractService.CONTRACT_NOT_ACTIVE,
                    "Chỉ sửa, hủy số dư mở đầu khi hợp đồng nhập đang có hiệu lực (đã báo trả phòng thì hủy báo trả"
                            + " trước)");
        }
    }

    /**
     * Khóa dòng bản sao phòng rồi khóa cơ sở (như rút ngắn), rồi đòi hợp đồng chưa có bản tính nào, mọi loại, kể cả bản
     * đã hủy: 409 {@code OPENING_BALANCE_LOCKED}. Đọc dưới khóa cơ sở nên không đua với chốt kỳ.
     */
    private void lockUnitAndPropertyAndRequireNoReceivable(Contract contract) {
        contractService.lockUnitAndProperty(contract);
        if (receivables.existsByContractId(contract.getId())) {
            throw new DomainException(HttpStatus.CONFLICT, OPENING_BALANCE_LOCKED,
                    "Hợp đồng đã có bản tính: số dư mở đầu không sửa, không hủy được nữa; sửa bằng nghiệp vụ thường");
        }
    }

    private static DomainException contractNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng");
    }

    /**
     * Giai đoạn giá (đã xếp theo ngày): giai đoạn đầu bắt đầu đúng {@code start}, không hai giai đoạn cùng ngày (400
     * {@code VALIDATION_FAILED}); mọi ngày trong thời hạn (400 {@code RENT_PERIOD_OUT_OF_RANGE}).
     */
    private static void requireRentPeriodDates(List<ContractImportRequest.RentPeriod> rentPeriods, LocalDate start,
            LocalDate end) {
        if (!rentPeriods.get(0).effectiveFrom().equals(start)) {
            throw badRequest(Problems.VALIDATION_FAILED, "Giai đoạn giá đầu tiên phải bắt đầu đúng ngày bắt đầu hợp đồng ("
                    + DATE.format(start) + ")");
        }
        for (int i = 1; i < rentPeriods.size(); i++) {
            LocalDate d = rentPeriods.get(i).effectiveFrom();
            if (d.equals(rentPeriods.get(i - 1).effectiveFrom())) {
                throw badRequest(Problems.VALIDATION_FAILED, "Hai giai đoạn giá cùng áp dụng từ ngày " + DATE.format(d));
            }
            if (end != null && d.isAfter(end)) {
                throw badRequest("RENT_PERIOD_OUT_OF_RANGE", "Ngày áp dụng phải trong thời hạn hợp đồng: từ "
                        + DATE.format(start) + " đến " + DATE.format(end));
            }
        }
    }

    /**
     * Kiểm mốc "tiền thuê đã trả đến" theo lịch {@code schedule} (lúc nhập: lịch vừa nhập; sửa số dư mở đầu ở việc 4:
     * lịch hiện tại của hợp đồng). Thứ tự: không sau ngày kết thúc {@code end} khi có (400
     * {@code RENT_PAID_THROUGH_AFTER_END}; phán quyết R2 của 2e; hợp đồng không thời hạn không có cận trên); rồi
     * (Q-31) là ngày liền trước ngày bắt đầu (chưa trả tháng nào), ngày cuối một tháng tiền thuê, hoặc đúng ngày kết
     * thúc (tháng tiền thuê cuối dừng ở ngày kết thúc; mặc định của nhóm xây). Sai: 400
     * {@code RENT_PAID_THROUGH_NOT_MONTH_END}, nêu hai ngày hợp lệ gần nhất (trước và sau ngày gửi lên).
     */
    static void requireRentPaidThrough(PaymentSchedule schedule, LocalDate start, LocalDate end,
            LocalDate paidThrough) {
        if (end != null && paidThrough.isAfter(end)) {
            throw badRequest(RENT_PAID_THROUGH_AFTER_END, "Tiền thuê đã trả đến không được sau ngày kết thúc hợp đồng ("
                    + DATE.format(end) + "). Phần trả dư xử lý ngoài hệ thống.");
        }
        RentCalendar calendar = new RentCalendar(schedule, start);
        LocalDate dayBeforeStart = start.minusDays(1);
        if (paidThrough.equals(dayBeforeStart) || paidThrough.equals(end)) {
            return;
        }
        LocalDate before;
        LocalDate after;
        if (paidThrough.isBefore(start)) {
            before = null;
            after = dayBeforeStart;
        } else {
            RentMonth month = calendar.monthContaining(paidThrough);
            if (month.to().equals(paidThrough)) {
                return;
            }
            before = month.index() == 0 ? dayBeforeStart : month.from().minusDays(1);
            after = month.to();
        }
        // Phán quyết R8 của 2e (sửa ví dụ của Q-31): hệ thống thu tiền thuê từ ngày liền sau mốc, nên tiền thuê đó không
        // được ghi thêm vào nợ mở đầu. Tháng đang trả dở: chọn ngày sau, nợ chỉ là phần chưa trả của tháng đó.
        String guidance = before == null
                ? "hai ngày hợp lệ gần nhất: " + DATE.format(after) + " (chưa trả tháng nào; hệ thống thu tiền thuê từ"
                        + " ngày bắt đầu, không ghi tiền thuê vào số còn nợ mở đầu) và "
                        + DATE.format(calendar.monthContaining(start).to())
                : "hai ngày hợp lệ gần nhất: " + DATE.format(before) + " và " + DATE.format(after)
                        + ". Tháng tiền thuê mới trả một phần thì chọn " + DATE.format(after) + " và chỉ ghi phần chưa"
                        + " trả của tháng tiền thuê đó vào số còn nợ mở đầu, kèm diễn giải (tiền thuê từ ngày sau mốc"
                        + " hệ thống sẽ tự thu, không ghi vào nợ)";
        throw badRequest(RENT_PAID_THROUGH_NOT_MONTH_END, "Tiền thuê đã trả đến phải là ngày cuối một tháng tiền thuê"
                + " theo lịch đóng tiền của hợp đồng, hoặc ngày liền trước ngày bắt đầu; " + guidance + ".");
    }

    /**
     * Q-33 (mặc định của nhóm xây, chờ chủ dự án duyệt ở trường hợp chỉ có kỳ đã chốt): tháng liền trước tháng của kỳ
     * đang mở sớm nhất của cơ sở; không có kỳ mở mà có kỳ đã chốt thì tháng của kỳ mới nhất (kỳ kế tiếp sẽ thu phí từ
     * tháng sau nó); cơ sở chưa có kỳ nào thì tháng liền trước tháng hiện tại. Gọi dưới khóa cơ sở. Chỉ đọc cột tháng,
     * không nạp thực thể kỳ. Đây cũng là cận dưới của giá trị gửi lên (phán quyết R5 của 2e).
     */
    YearMonth defaultFeesChargedThrough(UUID propertyId, LocalDate today) {
        return periods.findPeriodMonths(propertyId, PeriodStatus.OPEN).stream().map(YearMonth::parse)
                .min(Comparator.naturalOrder()).map(m -> m.minusMonths(1))
                .or(() -> java.util.Optional.ofNullable(periods.latestPeriodMonth(propertyId)).map(YearMonth::parse))
                .orElse(YearMonth.from(today).minusMonths(1));
    }

    private static DomainException badRequest(String code, String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, code, message);
    }
}
