package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.SettlementCloseResponse;
import vn.bmy.leasing.dto.SettlementLineRequest;
import vn.bmy.leasing.dto.SettlementLineResponse;
import vn.bmy.leasing.dto.SettlementResponse;
import vn.bmy.leasing.dto.SettlementResponse.Blocker;
import vn.bmy.leasing.dto.SettlementResponse.Warning;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractBillingState;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverKind;
import vn.bmy.leasing.entity.HandoverStatus;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.Occupancy;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.SettlementLine;
import vn.bmy.leasing.entity.SettlementLineType;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.exception.SettlementNotReadyException;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractBillingStateRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.HandoverRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.OccupancyRepository;
import vn.bmy.leasing.repository.OneOffChargeRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.SettlementLineRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Quyết toán trả phòng (kế hoạch 2d, việc 6, 7; 8.5 bước 3–4; Q-24, Q-29, Q-30, Q-36; phán quyết R3, R5, R6, R7):
 * xem trước, dòng nhập tay, chốt.
 *
 * <p>Xem trước: đọc, không ghi, không lấy khóa bi quan; tính bằng {@link SettlementInputAssembler} và
 * {@link SettlementCalculator} với ngày chốt là hôm nay. Dữ liệu chỉ số không tính được thành điều kiện chặn (R6), không
 * thành lỗi của cả yêu cầu.
 *
 * <p>Chốt ({@link #close}), một giao dịch, thứ tự khóa chung: dòng hợp đồng ({@code findForUpdate}, lần nạp đầu) → dòng
 * bản sao phòng → khóa cơ sở ({@link PropertyLock}) → các dòng kỳ <b>đang mở</b> của cơ sở ({@code for no key update},
 * theo tháng tăng dần; vòng sửa 1) → các dòng bản tính của hợp đồng ({@code for update}). Mọi thứ còn lại (biên bản,
 * chỉ số, bản tính kỳ, con trỏ phí, khoản phát sinh) đọc sau các khóa đó, không khóa: chốt kỳ chỉ giữ khóa cơ sở và dòng
 * kỳ nên chạy lần lượt với chốt quyết toán và thấy kết quả của nhau; nhập chỉ số và khoản phát sinh của kỳ mở chỉ giữ
 * khóa chia sẻ dòng kỳ (không chờ hợp đồng, bản sao phòng hay khóa cơ sở), nên chốt chờ chúng xác nhận rồi mới đọc. Biên bản đọc không khóa (đường
 * chỉ số nhận phòng của biên bản khóa biên bản rồi hợp đồng; khóa ngược lại sẽ khóa chéo).
 *
 * <p>Dòng nhập tay: khóa dòng hợp đồng trước. Quyết toán chưa chốt: hợp đồng phải {@code NOTICE_GIVEN}. Đã chốt và hợp
 * đồng {@code DEPOSIT_PENDING}: chỉ quản trị sửa được (nhân viên 403), bản tính quyết toán được đánh dấu cần tính lại
 * (quản trị tính lại kèm lý do, {@link RecalculationService#recalculate}); trạng thái khác: 409 {@code SETTLEMENT_CLOSED}.
 */
@Service
public class SettlementService {

    static final String LINE_INVALID = "SETTLEMENT_LINE_INVALID";
    static final String LINE_NOT_FOUND = "SETTLEMENT_LINE_NOT_FOUND";
    static final String SETTLEMENT_CLOSED = "SETTLEMENT_CLOSED";

    static final String HANDOVER_NOT_LOCKED = "HANDOVER_NOT_LOCKED";
    static final String MOVE_OUT_READING_MISSING = "MOVE_OUT_READING_MISSING";
    static final String PERIOD_RECEIVABLE_NOT_ISSUED = "PERIOD_RECEIVABLE_NOT_ISSUED";
    static final String OPEN_PERIOD_HAS_READING = "OPEN_PERIOD_HAS_READING";
    static final String PERIOD_RECEIVABLE_NEEDS_RECALC = "PERIOD_RECEIVABLE_NEEDS_RECALC";

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final ContractRepository contracts;
    private final BillingPeriodRepository periods;
    private final ReceivableRepository receivables;
    private final SettlementLineRepository lines;
    private final HandoverRepository handovers;
    private final MeterReadingRepository readings;
    private final ContractBillingStateRepository states;
    private final OccupancyRepository occupancies;
    private final OneOffChargeRepository oneOffs;
    private final UnitCopyRepository units;
    private final MeterService meters;
    private final SettlementInputAssembler assembler;
    private final PropertyLock propertyLock;
    private final ContractService contractService;
    private final ContractEvents contractEvents;
    private final ReceivableEvents receivableEvents;
    private final RecalculationService recalculation;
    private final Clock clock;

    public SettlementService(ContractRepository contracts, ReceivableRepository receivables,
            SettlementLineRepository lines, HandoverRepository handovers, MeterReadingRepository readings,
            ContractBillingStateRepository states, OccupancyRepository occupancies, OneOffChargeRepository oneOffs,
            BillingPeriodRepository periods,
            UnitCopyRepository units, MeterService meters, SettlementInputAssembler assembler,
            PropertyLock propertyLock, ContractService contractService, ContractEvents contractEvents,
            ReceivableEvents receivableEvents, RecalculationService recalculation, Clock clock) {
        this.contracts = contracts;
        this.receivables = receivables;
        this.lines = lines;
        this.handovers = handovers;
        this.readings = readings;
        this.states = states;
        this.periods = periods;
        this.occupancies = occupancies;
        this.oneOffs = oneOffs;
        this.units = units;
        this.meters = meters;
        this.assembler = assembler;
        this.propertyLock = propertyLock;
        this.contractService = contractService;
        this.contractEvents = contractEvents;
        this.receivableEvents = receivableEvents;
        this.recalculation = recalculation;
        this.clock = clock;
    }

    /**
     * Quyết toán của hợp đồng. Đã có bản tính {@code SETTLEMENT}: trả bản đã lưu ({@code closed}). Chưa có: hợp đồng
     * phải {@code NOTICE_GIVEN} (khác: 409 {@code CONTRACT_NOT_NOTICE_GIVEN}), tính tại chỗ, kèm {@code blockers}. Dữ
     * liệu chỉ số không tính được (R6): các dòng rỗng, tổng 0, không gợi ý hoàn, lý do ở {@code blockers}. Không có hợp
     * đồng: 404 {@code CONTRACT_NOT_FOUND}.
     */
    @Transactional(readOnly = true)
    public SettlementResponse preview(UUID contractId) {
        Contract contract = contracts.findById(contractId).orElseThrow(SettlementService::contractNotFound);
        List<SettlementLineResponse> manual = lines.findByContractIdOrderByPositionAsc(contractId).stream()
                .map(SettlementLineResponse::of).toList();
        Optional<Receivable> closed = receivables.findByContractIdAndKindAndPeriodIdIsNull(contractId,
                ReceivableKind.SETTLEMENT);
        if (closed.isPresent()) {
            Receivable r = closed.get();
            return new SettlementResponse(contractId, contract.getMoveOutDate(), r.getLines().stream()
                    .map(ReceivableLine::toValue).map(SettlementResponse::line).toList(), r.getTotalVnd(),
                    contract.getDepositVnd(), null, List.of(), List.of(), manual, true, r.getId(),
                    r.isNeedsRecalc());
        }
        requireNoticeGiven(contract);
        SettlementInputAssembler.Assembly assembly = assembler.assemble(contract, LocalDate.now(clock));
        List<Blocker> blockers = blockers(contract, assembly);
        List<Warning> warnings = warnings(contractId);
        if (assembly.input() == null) {
            return new SettlementResponse(contractId, contract.getMoveOutDate(), List.of(), 0,
                    contract.getDepositVnd(), null, blockers, warnings, manual, false, null, false);
        }
        SettlementResult result = SettlementCalculator.calculate(assembly.input());
        SettlementResponse.RefundHint hint = result.refundHint() == null ? null
                : new SettlementResponse.RefundHint(result.refundHint().paidThrough(),
                        result.refundHint().unusedDays(), result.refundHint().suggestedRefundVnd());
        return new SettlementResponse(contractId, contract.getMoveOutDate(),
                result.lines().stream().map(SettlementResponse::line).toList(), result.totalVnd(),
                contract.getDepositVnd(), hint, blockers, warnings, manual, false, null, false);
    }

    /**
     * Cảnh báo không chặn chốt (phán quyết R11, mặc định của nhóm xây; chủ dự án quyết có thành điều kiện chặn không):
     * {@code PERIOD_RECEIVABLE_NEEDS_RECALC} khi còn bản tính kỳ của hợp đồng bị đánh dấu cần tính lại (ví dụ hóa đơn
     * kỳ đã phát hành với phí trọn tháng, rồi báo trả giữa tháng đó). Quyết toán không đụng bản tính kỳ; người vận hành
     * tính lại nó (quản trị, kèm lý do) hoặc xử lý chênh lệch bằng dòng nhập tay.
     */
    private List<Warning> warnings(UUID contractId) {
        List<String> months = receivables.periodMonthsNeedingRecalc(contractId);
        if (months.isEmpty()) {
            return List.of();
        }
        return List.of(new Warning(PERIOD_RECEIVABLE_NEEDS_RECALC, "Hóa đơn kỳ "
                + months.stream().map(m -> YearMonth.parse(m).format(MONTH)).collect(Collectors.joining(", "))
                + " đã phát hành và cần tính lại (dữ liệu nó dùng đã đổi, ví dụ ngày ra); quyết toán không tự sửa hóa"
                + " đơn kỳ: tính lại hóa đơn đó hoặc thêm dòng điều chỉnh trước khi chốt"));
    }

    /**
     * Chốt quyết toán (8.5 bước 4; Q-29, Q-36), một giao dịch. Thứ tự kiểm: hợp đồng có (404
     * {@code CONTRACT_NOT_FOUND}; khóa dòng); phiên bản (409 {@code CONCURRENT_UPDATE}); chưa chốt (409
     * {@code SETTLEMENT_CLOSED}); {@code NOTICE_GIVEN} (409 {@code CONTRACT_NOT_NOTICE_GIVEN}). Khóa dòng bản sao phòng,
     * khóa cơ sở, khóa các dòng kỳ đang mở, khóa các bản tính; rồi mọi điều kiện chặn của xem trước, đọc lại dưới khóa (409
     * {@code SETTLEMENT_NOT_READY}, {@code errors[]} đủ danh sách; không ghi gì).
     *
     * <p>Ghi: bản tính {@code SETTLEMENT} ({@code calcNo} 1, không kỳ, phát hành ngay, ngày phát hành = hạn đóng = hôm
     * nay, lịch của hợp đồng, ba con trỏ trước), kể cả khi không có dòng nào; khoản phát sinh đã đưa vào được ghi mã
     * quyết toán; con trỏ phí sang tháng chứa ngày ra (không lùi); dòng lịch thu về {@code [start, X]} (phòng trống từ
     * X + 1; không bao giờ nới ra nên không chồng được); hợp đồng sang {@code DEPOSIT_PENDING} (phiên bản + 1). Phát
     * {@code ContractUpserted} rồi {@code ReceivableCalculated} ({@code kind SETTLEMENT}, {@code aggregateVersion} 1).
     * Dòng tiền thuê đã lưu không bị thu hẹp (phán quyết R3).
     */
    @Transactional
    public SettlementCloseResponse close(UUID contractId, long version) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(SettlementService::contractNotFound);
        if (contract.getVersion() != version) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (receivables.existsByContractIdAndKind(contractId, ReceivableKind.SETTLEMENT)) {
            throw closedException();
        }
        requireNoticeGiven(contract);
        units.findByIdForUpdate(contract.getUnitId());
        propertyLock.acquire(contract.getPropertyId());
        // Vòng sửa 1: chờ mọi lần ghi vào kỳ đang mở (giữ khóa chia sẻ dòng kỳ, không khóa hợp đồng) xác nhận xong, và
        // chặn lần ghi mới, để điều kiện chặn và khoản phát sinh đọc dưới đây là bản cuối cùng.
        periods.lockOpenOfProperty(contract.getPropertyId());
        receivables.lockOfContract(contractId);

        LocalDate today = LocalDate.now(clock);
        SettlementInputAssembler.Assembly assembly = assembler.assemble(contract, today);
        List<Blocker> blockers = blockers(contract, assembly);
        if (!blockers.isEmpty()) {
            throw new SettlementNotReadyException("Chưa chốt được quyết toán: "
                    + blockers.stream().map(Blocker::code).collect(Collectors.joining(", ")), blockers);
        }
        SettlementResult result = SettlementCalculator.calculate(assembly.input());
        SettlementInputAssembler.Pointers before = assembly.pointers();
        Receivable settlement = Receivable.settlement(contractId, today, contract.getSchedule(), result.lines(),
                before.rentThrough(), before.feesThrough(), before.periodsBilledThrough());
        receivables.save(settlement);
        oneOffs.findAllById(assembly.oneOffIds()).forEach(o -> o.settledBy(settlement.getId()));
        states.findById(contractId).ifPresentOrElse(
                s -> s.chargeFeesThrough(result.feesChargedThrough()),
                () -> states.save(new ContractBillingState(contractId, result.feesChargedThrough())));
        Occupancy occupancy = occupancies.findBySourceId(contractId).orElseThrow(() ->
                new IllegalStateException("Hợp đồng đã báo trả không có dòng lịch: " + contractId));
        occupancy.cover(contract.getStartDate(), contract.getMoveOutDate());
        contract.closeSettlement();
        contracts.flush();
        contractEvents.publish(contract);
        receivableEvents.publish(settlement, contract);
        return new SettlementCloseResponse(contractService.view(contractId),
                SettlementCloseResponse.Settlement.of(settlement));
    }

    /**
     * Điều kiện chặn chốt quyết toán (Q-29), theo thứ tự cố định; rỗng là chốt được. Chốt gọi lại dưới khóa.
     * <ol>
     *   <li>{@code HANDOVER_NOT_LOCKED}: chưa có biên bản trả phòng chính đã khóa.</li>
     *   <li>{@code MOVE_OUT_READING_MISSING}: phòng có đồng hồ đang dùng thiếu lần đọc trả phòng.</li>
     *   <li>{@code PERIOD_RECEIVABLE_NOT_ISSUED}: còn bản tính kỳ chưa hủy mà lần tính hiện hành chưa phát hành.</li>
     *   <li>{@code OPEN_PERIOD_HAS_READING}: kỳ đang mở có lần đọc của hợp đồng, bất kể ngày đọc (đợt sửa sau rà soát
     *       toàn nhánh: lần đọc sau ngày ra cũng chặn, vì khi kỳ đó chốt, tính lại quyết toán sẽ đếm nó).</li>
     *   <li>Vấn đề của dữ liệu chỉ số và dòng nhập tay do bên gom báo (phán quyết R6): {@code READING_ORDER_INVALID},
     *       {@code RATE_MISSING_AT_MOVE_OUT}, {@code READING_CHAIN_BROKEN}, {@code SETTLEMENT_LINE_INVALID}.</li>
     * </ol>
     */
    private List<Blocker> blockers(Contract contract, SettlementInputAssembler.Assembly assembly) {
        UUID contractId = contract.getId();
        List<Blocker> result = new ArrayList<>();
        Optional<Handover> checkOut = handovers.findByContractIdAndKindAndParentIdIsNull(contractId,
                HandoverKind.CHECK_OUT);
        if (checkOut.isEmpty() || checkOut.get().getStatus() != HandoverStatus.LOCKED) {
            result.add(new Blocker(HANDOVER_NOT_LOCKED, checkOut.isEmpty()
                    ? "Chưa có biên bản trả phòng"
                    : "Biên bản trả phòng chưa khóa (cần khách ký hoặc ghi chú khóa)"));
        }
        List<Meter> missing = meters.metersMissingMoveOut(contractId, contract.getUnitId());
        if (!missing.isEmpty()) {
            result.add(new Blocker(MOVE_OUT_READING_MISSING, "Thiếu chỉ số trả phòng của đồng hồ: "
                    + missing.stream().map(m -> (m.getType() == MeterType.ELECTRICITY ? "điện" : "nước") + " "
                            + m.getLabel()).collect(Collectors.joining(", "))));
        }
        long unissued = receivables.countUnissuedPeriodReceivables(contractId);
        if (unissued > 0) {
            result.add(new Blocker(PERIOD_RECEIVABLE_NOT_ISSUED, "Còn " + unissued
                    + " hóa đơn kỳ chưa phát hành; phát hành trước khi chốt quyết toán (sớm hơn ngày phát hành cũng được)"));
        }
        List<String> openMonths = readings.findOpenPeriodMonthsWithReading(contractId);
        if (!openMonths.isEmpty()) {
            result.add(new Blocker(OPEN_PERIOD_HAS_READING, "Kỳ "
                    + openMonths.stream().map(m -> YearMonth.parse(m).format(MONTH)).collect(Collectors.joining(", "))
                    + " đang mở đã có chỉ số của hợp đồng; chốt kỳ đó trước (hoặc xóa chỉ số nếu nhập nhầm)"));
        }
        assembly.problems().forEach(p -> result.add(new Blocker(p.code(), p.message())));
        return result;
    }

    /**
     * Thêm dòng nhập tay. Thứ tự kiểm: hợp đồng có (404), khóa dòng hợp đồng; quy tắc theo trạng thái quyết toán
     * ({@link #lockForLines}); giá trị (400 {@code SETTLEMENT_LINE_INVALID}). Dòng mới đứng sau cùng.
     */
    @Transactional
    public SettlementLineResponse addLine(UUID contractId, SettlementLineRequest request) {
        Contract contract = lockForLines(contractId);
        Normalized value = normalize(contractId, request);
        SettlementLine line = new SettlementLine(contractId, lines.maxPosition(contractId) + 1, value.type(),
                value.description(), value.amountVnd(), value.reason(), value.handoverItemId());
        lines.save(line);
        flush();
        afterClosedEdit(contract, true);
        return SettlementLineResponse.of(line);
    }

    /**
     * Sửa dòng nhập tay. Không có dòng: 404 {@code SETTLEMENT_LINE_NOT_FOUND}; rồi như {@link #addLine}; phiên bản lệch
     * 409 {@code CONCURRENT_UPDATE}. Không có gì đổi thì không ghi, phiên bản giữ nguyên.
     */
    @Transactional
    public SettlementLineResponse updateLine(UUID id, SettlementLineRequest request) {
        UUID contractId = lines.findContractId(id).orElseThrow(SettlementService::lineNotFound);
        Contract contract = lockForLines(contractId);
        SettlementLine line = lines.findById(id).orElseThrow(SettlementService::lineNotFound);
        requireVersion(line, request.version());
        Normalized value = normalize(line.getContractId(), request);
        boolean changed = line.apply(value.type(), value.description(), value.amountVnd(), value.reason(),
                value.handoverItemId());
        flush();
        afterClosedEdit(contract, changed);
        return SettlementLineResponse.of(line);
    }

    /** Xóa dòng nhập tay; kiểm như {@link #updateLine}. */
    @Transactional
    public void deleteLine(UUID id, long version) {
        UUID contractId = lines.findContractId(id).orElseThrow(SettlementService::lineNotFound);
        Contract contract = lockForLines(contractId);
        SettlementLine line = lines.findById(id).orElseThrow(SettlementService::lineNotFound);
        requireVersion(line, version);
        lines.delete(line);
        flush();
        afterClosedEdit(contract, true);
    }

    /**
     * Khóa dòng hợp đồng ({@code for update}, lần nạp đầu; dòng nhập tay nạp sau khóa), rồi kiểm theo trạng thái quyết
     * toán. Chưa chốt: hợp đồng {@code NOTICE_GIVEN} (409 {@code CONTRACT_NOT_NOTICE_GIVEN}). Đã chốt: hợp đồng
     * {@code DEPOSIT_PENDING} và người dùng quản trị (nhân viên: 403 {@code FORBIDDEN}); trạng thái khác: 409
     * {@code SETTLEMENT_CLOSED}.
     */
    private Contract lockForLines(UUID contractId) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(SettlementService::contractNotFound);
        if (!receivables.existsByContractIdAndKind(contractId, ReceivableKind.SETTLEMENT)) {
            requireNoticeGiven(contract);
            return contract;
        }
        if (contract.getStatus() != ContractStatus.DEPOSIT_PENDING) {
            throw closedException();
        }
        if (!RecalculationService.currentUserIsAdmin()) {
            throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN,
                    "Quyết toán đã chốt: chỉ quản trị sửa được dòng nhập tay, rồi tính lại quyết toán");
        }
        return contract;
    }

    /** Sau khi sửa dòng nhập tay của quyết toán đã chốt: đánh dấu bản tính quyết toán cần tính lại. */
    private void afterClosedEdit(Contract contract, boolean changed) {
        if (changed && contract.getStatus() == ContractStatus.DEPOSIT_PENDING) {
            recalculation.flagSettlement(contract);
        }
    }

    private static DomainException closedException() {
        return new DomainException(HttpStatus.CONFLICT, SETTLEMENT_CLOSED,
                "Quyết toán đã chốt: không chốt lại, không thêm, sửa, xóa dòng được nữa");
    }

    private static void requireNoticeGiven(Contract contract) {
        if (contract.getStatus() != ContractStatus.NOTICE_GIVEN) {
            throw new DomainException(HttpStatus.CONFLICT, MoveOutService.CONTRACT_NOT_NOTICE_GIVEN,
                    "Chỉ quyết toán được hợp đồng đã báo trả phòng");
        }
    }

    /** Ràng buộc của bảng là chỗ dựa cuối: vi phạm thành 400 như kiểm ở {@link #normalize}. */
    private void flush() {
        try {
            lines.flush();
        } catch (DataIntegrityViolationException e) {
            if (Constraints.is(e, Constraints.SETTLEMENT_LINE_TYPE) || Constraints.is(e, Constraints.SETTLEMENT_LINE_SIGN)
                    || Constraints.is(e, Constraints.SETTLEMENT_LINE_REASON)) {
                throw invalid("Dòng nhập tay không hợp lệ");
            }
            throw e;
        }
    }

    private static void requireVersion(SettlementLine line, Long version) {
        if (!line.getVersion().equals(version)) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
    }

    /**
     * Kiểm và chuẩn hóa trước khi dựng dòng (phán quyết R5): loại một trong bốn; dấu theo loại ({@code DAMAGE},
     * {@code PENALTY} dương; {@code REFUND} âm; {@code ADJUSTMENT} khác 0); lý do bắt buộc trừ {@code DAMAGE}; hạng mục
     * (nếu có) thuộc một biên bản của chính hợp đồng. Sai: 400 {@code SETTLEMENT_LINE_INVALID}.
     */
    private Normalized normalize(UUID contractId, SettlementLineRequest request) {
        SettlementLineType type;
        try {
            type = SettlementLineType.valueOf(request.type().strip());
        } catch (IllegalArgumentException e) {
            throw invalid("Loại dòng phải là DAMAGE, REFUND, PENALTY hoặc ADJUSTMENT");
        }
        long amount = request.amountVnd();
        if (!type.acceptsAmount(amount)) {
            throw invalid(switch (type) {
                case DAMAGE -> "Bồi thường phải là số dương";
                case PENALTY -> "Tiền phạt phải là số dương";
                case REFUND -> "Tiền hoàn phải là số âm";
                case ADJUSTMENT -> "Điều chỉnh phải khác 0";
            });
        }
        String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().strip();
        if (reason == null && type.requiresReason()) {
            throw invalid("Dòng hoàn, phạt, điều chỉnh phải có lý do");
        }
        UUID item = request.handoverItemId();
        if (item != null && !handovers.findContractIdOfItem(item).map(contractId::equals).orElse(false)) {
            throw invalid("Hạng mục không thuộc biên bản nào của hợp đồng này");
        }
        return new Normalized(type, request.description().strip(), amount, reason, item);
    }

    private record Normalized(SettlementLineType type, String description, long amountVnd, String reason,
                              UUID handoverItemId) {
    }

    private static DomainException invalid(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, LINE_INVALID, message);
    }

    private static DomainException contractNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng");
    }

    private static DomainException lineNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, LINE_NOT_FOUND, "Không tìm thấy dòng quyết toán");
    }
}
