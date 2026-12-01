package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Component;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractBillingState;
import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.OneOffCharge;
import vn.bmy.leasing.entity.ReadingKind;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.SettlementLine;
import vn.bmy.leasing.exception.ReadingBelowBaselineException;
import vn.bmy.leasing.repository.ContractBillingStateRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.MeterRepository;
import vn.bmy.leasing.repository.OneOffChargeRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.SettlementLineRepository;
import vn.bmy.leasing.service.PeriodInput.MeterUsage;
import vn.bmy.leasing.service.PeriodInput.OneOff;
import vn.bmy.leasing.service.SettlementInput.ManualLine;
import vn.bmy.leasing.service.SettlementInput.PaidRent;

/**
 * Gom đầu vào của {@link SettlementCalculator} từ database cho một hợp đồng đã báo trả (kế hoạch 2d, việc 6, 7; Q-16,
 * Q-24, Q-29; phán quyết R5, R6). Chạy trong giao dịch của người gọi, không ghi gì, không lấy khóa.
 *
 * <ul>
 *   <li>Ba con trỏ: T ({@link ReceivableRepository#rentCalculatedThrough}: dòng {@code RENT} xa nhất hoặc mốc đã trả
 *       của số dư mở đầu), con trỏ phí ({@code contract_billing_state}),
 *       kỳ của bản tính {@code PERIOD} mới nhất. Chốt và xem trước dùng con trỏ hiện tại ({@link #assemble}); tính lại
 *       quyết toán dùng con trỏ đã lưu trên bản tính lúc chốt ({@link #reassemble}), vì sau khi chốt T đã gồm dòng tiền
 *       thuê của chính quyết toán và con trỏ phí đã sang tháng chứa ngày ra.</li>
 *   <li>Điện nước của các kỳ <b>đã chốt</b> sau kỳ của bản tính {@code PERIOD} mới nhất (quy tắc phủ kỳ của 2c), mỗi
 *       lần đọc đúng một lần, giá tại ngày đọc của kỳ đó ({@link PeriodInputAssembler#usagesOf}).</li>
 *   <li>Đoạn cuối, mỗi lần đọc trả phòng một đoạn: từ lần đọc kỳ mới nhất của hợp đồng trên đồng hồ đó trong các kỳ đã
 *       chốt (không có thì lần đọc nhận phòng; không có nữa thì không tính được, bỏ qua) đến lần đọc trả phòng, đơn giá
 *       hiệu lực tại ngày ra.</li>
 *   <li>Phí tháng, số người, giá thuê: như hóa đơn kỳ. Khoản phát sinh chưa lên hóa đơn: của mọi kỳ (mở hay đã chốt) sau
 *       kỳ của bản tính kỳ mới nhất; khi tính lại: đúng các khoản quyết toán đã thu lúc chốt. Dòng nhập tay theo
 *       {@code position}.</li>
 *   <li>Dòng tiền thuê đã lưu có ngày cuối sau ngày ra, với giá trên dòng, và mốc tiền thuê đã trả ngoài hệ thống
 *       của số dư mở đầu đang hiệu lực (hợp đồng nhập): cho gợi ý hoàn.</li>
 * </ul>
 *
 * <p>Dữ liệu không tính được thì không ném lỗi mà trả {@link Problem} (phán quyết R6; xem trước thành điều kiện chặn,
 * chốt và tính lại thành 409): {@code READING_CHAIN_BROKEN} (các đoạn của một đồng hồ không nối nhau),
 * {@code READING_ORDER_INVALID} (chỉ số nhỏ hơn mốc trước của nó), {@code RATE_MISSING_AT_MOVE_OUT} (đoạn cuối có lượng
 * dùng mà khoản tính theo đồng hồ đó không có đơn giá tại ngày ra), {@code SETTLEMENT_LINE_INVALID} (dòng nhập tay đã
 * lưu sai quy tắc). Khi có vấn đề, {@link Assembly#input()} là null.
 */
@Component
public class SettlementInputAssembler {

    static final String READING_CHAIN_BROKEN = "READING_CHAIN_BROKEN";
    static final String READING_ORDER_INVALID = "READING_ORDER_INVALID";
    static final String RATE_MISSING_AT_MOVE_OUT = "RATE_MISSING_AT_MOVE_OUT";

    /** Kỳ nhỏ hơn mọi mã kỳ thật: "chưa có kỳ nào lên hóa đơn". */
    private static final String BEFORE_ALL = "0000-00";
    /** Kỳ lớn hơn mọi mã kỳ thật. */
    private static final String AFTER_ALL = "9999-12";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Ba con trỏ mà phép tính bắt đầu từ đó; {@code periodsBilledThrough} null là chưa có kỳ nào lên hóa đơn. */
    public record Pointers(LocalDate rentThrough, YearMonth feesThrough, String periodsBilledThrough) {
    }

    /** Một lý do không tính được: {@code code} ổn định, {@code message} tiếng Việt. */
    public record Problem(String code, String message) {
    }

    /**
     * Kết quả gom: đầu vào (null khi có {@code problems}), các con trỏ đã dùng, mã các khoản phát sinh đã đưa vào.
     */
    public record Assembly(SettlementInput input, List<Problem> problems, Pointers pointers, List<UUID> oneOffIds) {
    }

    private final PeriodInputAssembler periodInputs;
    private final ReceivableRepository receivables;
    private final ContractBillingStateRepository states;
    private final MeterReadingRepository readings;
    private final MeterRepository meters;
    private final OneOffChargeRepository oneOffs;
    private final SettlementLineRepository lines;

    public SettlementInputAssembler(PeriodInputAssembler periodInputs, ReceivableRepository receivables,
            ContractBillingStateRepository states, MeterReadingRepository readings, MeterRepository meters,
            OneOffChargeRepository oneOffs, SettlementLineRepository lines) {
        this.periodInputs = periodInputs;
        this.receivables = receivables;
        this.states = states;
        this.readings = readings;
        this.meters = meters;
        this.oneOffs = oneOffs;
        this.lines = lines;
    }

    /** Đầu vào quyết toán của hợp đồng đã có ngày ra, với ngày chốt {@code settlementDate} và các con trỏ hiện tại. */
    public Assembly assemble(Contract contract, LocalDate settlementDate) {
        UUID contractId = contract.getId();
        Pointers pointers = new Pointers(receivables.rentCalculatedThrough(contractId),
                states.findById(contractId).map(ContractBillingState::getFeesChargedThrough).orElse(null),
                receivables.lastPeriodBilled(contractId));
        List<OneOffCharge> charges = oneOffs.findBetween(contractId, billed(pointers), AFTER_ALL);
        return build(contract, settlementDate, pointers, charges);
    }

    /**
     * Đầu vào để tính lại quyết toán {@code settlement} đã chốt (kế hoạch 2d, việc 7): con trỏ đã lưu trên bản tính,
     * ngày chốt là ngày phát hành của nó, đúng các khoản phát sinh nó đã thu; điện nước, phí, giá và dòng nhập tay theo
     * dữ liệu hiện tại.
     */
    public Assembly reassemble(Contract contract, Receivable settlement) {
        Pointers pointers = new Pointers(settlement.getRentThroughBefore(), settlement.getFeesThroughBefore(),
                settlement.getPeriodsBilledThroughBefore());
        return build(contract, settlement.getIssueDate(), pointers, oneOffs.findSettledBy(settlement.getId()));
    }

    private static String billed(Pointers pointers) {
        return Optional.ofNullable(pointers.periodsBilledThrough()).orElse(BEFORE_ALL);
    }

    private Assembly build(Contract contract, LocalDate settlementDate, Pointers pointers,
            List<OneOffCharge> charges) {
        LocalDate moveOut = contract.getMoveOutDate();
        if (moveOut == null) {
            throw new IllegalStateException("Hợp đồng chưa có ngày ra: " + contract.getId());
        }
        UUID contractId = contract.getId();
        List<Problem> problems = new ArrayList<>();

        PeriodInputAssembler.Fees fees = periodInputs.fees(contract);
        List<MeterUsage> utilities = new ArrayList<>();
        try {
            utilities.addAll(periodInputs.usagesOf(contract,
                    readings.findClosedPeriodReadingsAfter(contractId, billed(pointers)), fees));
        } catch (ReadingBelowBaselineException e) {
            problems.add(new Problem(READING_ORDER_INVALID, e.getReason() + "; sửa chỉ số đó trước khi chốt"));
        }
        utilities.addAll(finalSegments(contract, moveOut, fees, problems));
        if (problems.isEmpty()) {
            SettlementCalculator.chainProblem(utilities).ifPresent(p -> problems.add(new Problem(
                    READING_CHAIN_BROKEN, "Chỉ số " + what(p.meterType()) + " không nối liền: đoạn trước kết thúc ở "
                            + p.previousTo() + ", đoạn sau bắt đầu từ " + p.nextFrom()
                            + "; kiểm lại chỉ số các kỳ chưa lên hóa đơn trước khi chốt")));
        }

        List<ManualLine> manual = new ArrayList<>();
        for (SettlementLine line : lines.findByContractIdOrderByPositionAsc(contractId)) {
            try {
                manual.add(new ManualLine(line.getType().name(), line.getDescription(), line.getAmountVnd()));
            } catch (IllegalArgumentException e) {
                problems.add(new Problem(SettlementService.LINE_INVALID, "Dòng nhập tay \"" + line.getDescription()
                        + "\" sai quy tắc (loại, dấu số tiền); sửa hoặc xóa dòng đó"));
            }
        }
        List<OneOff> oneOffValues = charges.stream()
                .map(o -> new OneOff(o.getKind().name(), o.getDescription(), o.getAmountVnd())).toList();
        List<UUID> oneOffIds = charges.stream().map(OneOffCharge::getId).toList();
        if (!problems.isEmpty()) {
            return new Assembly(null, List.copyOf(problems), pointers, oneOffIds);
        }
        List<PaidRent> paidRent = receivables.findRentLinesEndingAfter(contractId, moveOut).stream()
                .map(ReceivableLine::toValue).map(SettlementInputAssembler::paidRent).toList();
        SettlementInput input = new SettlementInput(settlementDate, contract.getSchedule(), contract.getStartDate(),
                contract.getEndDate(), moveOut, pointers.rentThrough(), pointers.feesThrough(), contract::rentAt,
                1 + contract.getOccupants().size(), utilities, fees.monthlyCharges(), oneOffValues, manual, paidRent,
                receivables.openingRentPaidThrough(contractId).orElse(null));
        return new Assembly(input, List.of(), pointers, oneOffIds);
    }

    private static PaidRent paidRent(ReceivableLine.Value line) {
        if (line.unitPriceVnd() == null) {
            throw new IllegalStateException("Dòng tiền thuê không có đơn giá: " + line.periodFrom());
        }
        return new PaidRent(line.periodFrom(), line.periodTo(), line.unitPriceVnd());
    }

    /**
     * Đoạn cuối của mỗi đồng hồ có lần đọc trả phòng, điện trước nước rồi theo mã đồng hồ ({@code periodMonth} null).
     * Chỉ số trả phòng nhỏ hơn mốc: {@code READING_ORDER_INVALID}; có lượng dùng mà khoản tính theo đồng hồ đó (không bị
     * hợp đồng bỏ) không có khoản hay đơn giá tại ngày ra: {@code RATE_MISSING_AT_MOVE_OUT}. Hợp đồng bỏ khoản, hay cơ
     * sở không tính khoản nào theo loại đồng hồ đó: không lên dòng, không phải lỗi.
     */
    private List<MeterUsage> finalSegments(Contract contract, LocalDate moveOut, PeriodInputAssembler.Fees fees,
            List<Problem> problems) {
        UUID contractId = contract.getId();
        List<MeterReading> moveOuts = readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_OUT);
        if (moveOuts.isEmpty()) {
            return List.of();
        }
        Map<UUID, Meter> meterById = new HashMap<>();
        meters.findAllById(moveOuts.stream().map(MeterReading::getMeterId).toList())
                .forEach(m -> meterById.put(m.getId(), m));
        List<MeterReading> sorted = new ArrayList<>(moveOuts);
        sorted.sort(Comparator.comparing((MeterReading r) -> meterById.get(r.getMeterId()).getType())
                .thenComparing(MeterReading::getMeterId));

        List<MeterUsage> result = new ArrayList<>();
        for (MeterReading reading : sorted) {
            Meter meter = meterById.get(reading.getMeterId());
            Optional<ReadingService.Baseline> baseline = baseline(contractId, meter.getId());
            if (baseline.isEmpty()) {
                continue;
            }
            long usage;
            try {
                usage = ReadingService.usage(baseline, reading.getValue(), reading.getOldFinalValue(),
                        reading.getNewStartValue());
            } catch (DomainException e) {
                problems.add(new Problem(READING_ORDER_INVALID, "Chỉ số " + what(meter.getType()) + " lúc trả phòng ("
                        + reading.getValue() + ") nhỏ hơn mốc trước (" + baseline.get().value()
                        + "); sửa chỉ số trả phòng hoặc chỉ số kỳ trước khi chốt"));
                continue;
            }
            Optional<FeeItem> fee = fees.meteredFee(meter.getType(), moveOut);
            FeeRate rate = fee.map(f -> fees.rateAt(f, moveOut)).orElse(null);
            if (rate == null) {
                if (usage > 0 && fees.chargesMeter(meter.getType())) {
                    problems.add(new Problem(RATE_MISSING_AT_MOVE_OUT, "Chưa có đơn giá " + what(meter.getType())
                            + " tại ngày trả " + DATE.format(moveOut) + " cho lượng dùng " + baseline.get().value()
                            + " → " + reading.getValue() + "; thêm đơn giá trước khi chốt"));
                }
                continue;
            }
            LocalDate to = reading.getReadingDate();
            LocalDate from = baseline.get().date().plusDays(1).isAfter(to) ? to : baseline.get().date().plusDays(1);
            result.add(new MeterUsage(null, meter.getId(), meter.getType(), fee.get().getName(), fee.get().getKind(),
                    baseline.get().value(), reading.getValue(), usage, rate.getUnitPriceVnd(), rate.getTiers(), from,
                    to));
        }
        return result;
    }

    private static String what(MeterType type) {
        return type == MeterType.ELECTRICITY ? "điện" : "nước";
    }

    /** Lần đọc kỳ mới nhất của hợp đồng trên đồng hồ trong các kỳ đã chốt; không có thì lần đọc nhận phòng. */
    private Optional<ReadingService.Baseline> baseline(UUID contractId, UUID meterId) {
        Optional<MeterReading> latest = readings.findLatestClosedPeriodReading(contractId, meterId, Limit.of(1))
                .stream().findFirst();
        if (latest.isEmpty()) {
            latest = readings.findByMeterIdAndContractIdAndKind(meterId, contractId, ReadingKind.MOVE_IN);
        }
        return latest.map(r -> new ReadingService.Baseline(r.getValue(), r.getReadingDate()));
    }
}
