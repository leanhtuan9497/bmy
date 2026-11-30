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
import vn.bmy.leasing.dto.SettlementLineRequest;
import vn.bmy.leasing.dto.SettlementLineResponse;
import vn.bmy.leasing.dto.SettlementResponse;
import vn.bmy.leasing.dto.SettlementResponse.Blocker;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverKind;
import vn.bmy.leasing.entity.HandoverStatus;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.SettlementLine;
import vn.bmy.leasing.entity.SettlementLineType;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.HandoverRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.SettlementLineRepository;

/**
 * Xem trước quyết toán và dòng nhập tay (kế hoạch 2d, việc 6; 8.5 bước 3–4; Q-24, Q-29; phán quyết R5).
 *
 * <p>Xem trước: đọc, không ghi, không lấy khóa bi quan; tính bằng {@link SettlementInputAssembler} và
 * {@link SettlementCalculator} với ngày chốt là hôm nay. Dòng nhập tay: khóa dòng hợp đồng trước
 * ({@code findForUpdate}, lần nạp đầu của hợp đồng trong giao dịch), rồi kiểm "chưa chốt" và trạng thái, rồi ghi.
 * Dòng nhập tay không đổi dòng hợp đồng, không phát sự kiện (lên quyết toán khi chốt, việc 7).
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

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final ContractRepository contracts;
    private final ReceivableRepository receivables;
    private final SettlementLineRepository lines;
    private final HandoverRepository handovers;
    private final MeterReadingRepository readings;
    private final MeterService meters;
    private final SettlementInputAssembler assembler;
    private final Clock clock;

    public SettlementService(ContractRepository contracts, ReceivableRepository receivables,
            SettlementLineRepository lines, HandoverRepository handovers, MeterReadingRepository readings,
            MeterService meters, SettlementInputAssembler assembler, Clock clock) {
        this.contracts = contracts;
        this.receivables = receivables;
        this.lines = lines;
        this.handovers = handovers;
        this.readings = readings;
        this.meters = meters;
        this.assembler = assembler;
        this.clock = clock;
    }

    /**
     * Quyết toán của hợp đồng. Đã có bản tính {@code SETTLEMENT}: trả bản đã lưu ({@code closed}). Chưa có: hợp đồng
     * phải {@code NOTICE_GIVEN} (khác: 409 {@code CONTRACT_NOT_NOTICE_GIVEN}), tính tại chỗ, kèm {@code blockers}.
     * Không có hợp đồng: 404 {@code CONTRACT_NOT_FOUND}.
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
                    contract.getDepositVnd(), null, List.of(), manual, true, r.getId());
        }
        requireNoticeGiven(contract);
        SettlementResult result = SettlementCalculator.calculate(assembler.assemble(contract, LocalDate.now(clock)));
        SettlementResponse.RefundHint hint = result.refundHint() == null ? null
                : new SettlementResponse.RefundHint(result.refundHint().paidThrough(),
                        result.refundHint().unusedDays(), result.refundHint().suggestedRefundVnd());
        return new SettlementResponse(contractId, contract.getMoveOutDate(),
                result.lines().stream().map(SettlementResponse::line).toList(), result.totalVnd(),
                contract.getDepositVnd(), hint, blockers(contract), manual, false, null);
    }

    /**
     * Điều kiện chặn chốt quyết toán (Q-29), theo thứ tự cố định; rỗng là chốt được. Việc 7 gọi lại dưới khóa.
     * <ol>
     *   <li>{@code HANDOVER_NOT_LOCKED}: chưa có biên bản trả phòng chính đã khóa.</li>
     *   <li>{@code MOVE_OUT_READING_MISSING}: phòng có đồng hồ đang dùng thiếu lần đọc trả phòng.</li>
     *   <li>{@code PERIOD_RECEIVABLE_NOT_ISSUED}: còn bản tính kỳ chưa hủy mà lần tính hiện hành chưa phát hành.</li>
     *   <li>{@code OPEN_PERIOD_HAS_READING}: kỳ đang mở có lần đọc của hợp đồng với ngày đọc không sau ngày ra (phải chốt
     *       kỳ đó trước, để chỉ số không bị bỏ rơi).</li>
     * </ol>
     */
    public List<Blocker> blockers(Contract contract) {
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
        List<String> openMonths = readings.findOpenPeriodMonthsWithReadingNotAfter(contractId,
                contract.getMoveOutDate());
        if (!openMonths.isEmpty()) {
            result.add(new Blocker(OPEN_PERIOD_HAS_READING, "Kỳ "
                    + openMonths.stream().map(m -> YearMonth.parse(m).format(MONTH)).collect(Collectors.joining(", "))
                    + " đang mở đã có chỉ số của hợp đồng đọc không sau ngày ra "
                    + DATE.format(contract.getMoveOutDate()) + "; chốt kỳ đó trước"));
        }
        return result;
    }

    /**
     * Thêm dòng nhập tay. Thứ tự kiểm: hợp đồng có (404), khóa dòng hợp đồng; quyết toán chưa chốt (409
     * {@code SETTLEMENT_CLOSED}); hợp đồng {@code NOTICE_GIVEN} (409 {@code CONTRACT_NOT_NOTICE_GIVEN}); giá trị (400
     * {@code SETTLEMENT_LINE_INVALID}). Dòng mới đứng sau cùng.
     */
    @Transactional
    public SettlementLineResponse addLine(UUID contractId, SettlementLineRequest request) {
        lockOpen(contractId);
        Normalized value = normalize(contractId, request);
        SettlementLine line = new SettlementLine(contractId, lines.maxPosition(contractId) + 1, value.type(),
                value.description(), value.amountVnd(), value.reason(), value.handoverItemId());
        lines.save(line);
        flush();
        return SettlementLineResponse.of(line);
    }

    /**
     * Sửa dòng nhập tay. Không có dòng: 404 {@code SETTLEMENT_LINE_NOT_FOUND}; rồi như {@link #addLine}; phiên bản lệch
     * 409 {@code CONCURRENT_UPDATE}. Không có gì đổi thì không ghi, phiên bản giữ nguyên.
     */
    @Transactional
    public SettlementLineResponse updateLine(UUID id, SettlementLineRequest request) {
        SettlementLine line = lockLine(id);
        requireVersion(line, request.version());
        Normalized value = normalize(line.getContractId(), request);
        line.apply(value.type(), value.description(), value.amountVnd(), value.reason(), value.handoverItemId());
        flush();
        return SettlementLineResponse.of(line);
    }

    /** Xóa dòng nhập tay; kiểm như {@link #updateLine}. */
    @Transactional
    public void deleteLine(UUID id, long version) {
        SettlementLine line = lockLine(id);
        requireVersion(line, version);
        lines.delete(line);
        flush();
    }

    /**
     * Dòng {@code id} sau khi đã khóa dòng hợp đồng của nó: đọc mã hợp đồng bằng truy vấn giá trị (không nạp thực thể
     * nào trước khóa), khóa hợp đồng, kiểm như {@link #lockOpen}, rồi mới nạp dòng.
     */
    private SettlementLine lockLine(UUID id) {
        UUID contractId = lines.findContractId(id).orElseThrow(SettlementService::lineNotFound);
        lockOpen(contractId);
        return lines.findById(id).orElseThrow(SettlementService::lineNotFound);
    }

    /** Khóa dòng hợp đồng ({@code for update}, lần nạp đầu), rồi đòi quyết toán chưa chốt và {@code NOTICE_GIVEN}. */
    private Contract lockOpen(UUID contractId) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(SettlementService::contractNotFound);
        if (receivables.existsByContractIdAndKind(contractId, ReceivableKind.SETTLEMENT)) {
            throw new DomainException(HttpStatus.CONFLICT, SETTLEMENT_CLOSED,
                    "Quyết toán đã chốt: không thêm, sửa, xóa dòng được nữa");
        }
        requireNoticeGiven(contract);
        return contract;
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
