package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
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
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractBillingState;
import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.ReadingKind;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.exception.ReadingBelowBaselineException;
import vn.bmy.leasing.repository.ContractBillingStateRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.MeterRepository;
import vn.bmy.leasing.repository.OneOffChargeRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.SettlementLineRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;
import vn.bmy.leasing.service.PeriodInput.MeterUsage;
import vn.bmy.leasing.service.PeriodInput.OneOff;
import vn.bmy.leasing.service.SettlementInput.ManualLine;
import vn.bmy.leasing.service.SettlementInput.PaidRent;

/**
 * Gom đầu vào của {@link SettlementCalculator} từ database cho một hợp đồng đã báo trả (kế hoạch 2d, việc 6; Q-16,
 * Q-24, Q-29; phán quyết R5). Chạy trong giao dịch của người gọi, không ghi gì, không lấy khóa.
 *
 * <ul>
 *   <li>T: {@code period_to} lớn nhất của dòng {@code RENT}; con trỏ phí: {@code contract_billing_state}.</li>
 *   <li>Điện nước của các kỳ <b>đã chốt</b> sau kỳ của bản tính {@code PERIOD} mới nhất của hợp đồng (quy tắc phủ kỳ
 *       của 2c), mỗi lần đọc đúng một lần, giá tại ngày đọc của kỳ đó ({@link PeriodInputAssembler#usagesOf}).</li>
 *   <li>Đoạn cuối, mỗi lần đọc trả phòng một đoạn: từ lần đọc kỳ mới nhất của hợp đồng trên đồng hồ đó trong các kỳ đã
 *       chốt (không có thì lần đọc nhận phòng; không có nữa thì không tính được, bỏ qua) đến lần đọc trả phòng, đơn giá
 *       hiệu lực tại ngày ra. Nhờ vậy lượng dùng của kỳ chưa lên hóa đơn không bị phủ lại.</li>
 *   <li>Phí tháng, số người, giá thuê: như hóa đơn kỳ. Khoản phát sinh chưa lên hóa đơn: của mọi kỳ (mở hay đã chốt) sau
 *       kỳ của bản tính kỳ mới nhất. Dòng nhập tay theo {@code position}.</li>
 *   <li>Dòng tiền thuê đã lưu có ngày cuối sau ngày ra, với giá trên dòng: cho gợi ý hoàn.</li>
 * </ul>
 */
@Component
public class SettlementInputAssembler {

    /** Kỳ nhỏ hơn mọi mã kỳ thật: "chưa có kỳ nào lên hóa đơn". */
    private static final String BEFORE_ALL = "0000-00";
    /** Kỳ lớn hơn mọi mã kỳ thật. */
    private static final String AFTER_ALL = "9999-12";

    private final PeriodInputAssembler periodInputs;
    private final ReceivableRepository receivables;
    private final ContractBillingStateRepository states;
    private final MeterReadingRepository readings;
    private final MeterRepository meters;
    private final OneOffChargeRepository oneOffs;
    private final SettlementLineRepository lines;
    private final UnitCopyRepository units;

    public SettlementInputAssembler(PeriodInputAssembler periodInputs, ReceivableRepository receivables,
            ContractBillingStateRepository states, MeterReadingRepository readings, MeterRepository meters,
            OneOffChargeRepository oneOffs, SettlementLineRepository lines, UnitCopyRepository units) {
        this.periodInputs = periodInputs;
        this.receivables = receivables;
        this.states = states;
        this.readings = readings;
        this.meters = meters;
        this.oneOffs = oneOffs;
        this.lines = lines;
        this.units = units;
    }

    /** Đầu vào quyết toán của hợp đồng đã có ngày ra, với ngày chốt {@code settlementDate}. */
    public SettlementInput assemble(Contract contract, LocalDate settlementDate) {
        LocalDate moveOut = contract.getMoveOutDate();
        if (moveOut == null) {
            throw new IllegalStateException("Hợp đồng chưa có ngày ra: " + contract.getId());
        }
        UUID contractId = contract.getId();
        LocalDate rentThrough = receivables.rentCalculatedThrough(contractId);
        YearMonth feesThrough = states.findById(contractId).map(ContractBillingState::getFeesChargedThrough)
                .orElse(null);
        String billedThrough = Optional.ofNullable(receivables.lastPeriodBilled(contractId)).orElse(BEFORE_ALL);

        PeriodInputAssembler.Fees fees = periodInputs.fees(contract);
        List<MeterUsage> utilities = new ArrayList<>(periodInputs.usagesOf(contract,
                readings.findClosedPeriodReadingsAfter(contractId, billedThrough), fees));
        utilities.addAll(finalSegments(contract, moveOut, fees));

        List<OneOff> charges = oneOffs.findBetween(contractId, billedThrough, AFTER_ALL).stream()
                .map(o -> new OneOff(o.getKind().name(), o.getDescription(), o.getAmountVnd())).toList();
        List<ManualLine> manual = lines.findByContractIdOrderByPositionAsc(contractId).stream()
                .map(l -> new ManualLine(l.getType().name(), l.getDescription(), l.getAmountVnd())).toList();
        List<PaidRent> paidRent = receivables.findRentLinesEndingAfter(contractId, moveOut).stream()
                .map(ReceivableLine::toValue).map(SettlementInputAssembler::paidRent).toList();

        return new SettlementInput(settlementDate, contract.getSchedule(), contract.getStartDate(),
                contract.getEndDate(), moveOut, rentThrough, feesThrough, contract::rentAt,
                1 + contract.getOccupants().size(), utilities, fees.monthlyCharges(), charges, manual, paidRent);
    }

    private static PaidRent paidRent(ReceivableLine.Value line) {
        if (line.unitPriceVnd() == null) {
            throw new IllegalStateException("Dòng tiền thuê không có đơn giá: " + line.periodFrom());
        }
        return new PaidRent(line.periodFrom(), line.periodTo(), line.unitPriceVnd());
    }

    /** Đoạn cuối của mỗi đồng hồ có lần đọc trả phòng, điện trước nước rồi theo mã đồng hồ ({@code periodMonth} null). */
    private List<MeterUsage> finalSegments(Contract contract, LocalDate moveOut, PeriodInputAssembler.Fees fees) {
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
            Optional<FeeItem> fee = fees.meteredFee(meter.getType(), moveOut);
            if (fee.isEmpty()) {
                continue;
            }
            FeeRate rate = fees.rateAt(fee.get(), moveOut);
            if (rate == null) {
                continue;
            }
            Optional<ReadingService.Baseline> baseline = baseline(contractId, meter.getId());
            if (baseline.isEmpty()) {
                continue;
            }
            long usage = usage(contract, meter, reading, baseline.get());
            LocalDate to = reading.getReadingDate();
            LocalDate from = baseline.get().date().plusDays(1).isAfter(to) ? to : baseline.get().date().plusDays(1);
            result.add(new MeterUsage(null, meter.getId(), meter.getType(), fee.get().getName(), fee.get().getKind(),
                    baseline.get().value(), reading.getValue(), usage, rate.getUnitPriceVnd(), rate.getTiers(), from,
                    to));
        }
        return result;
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

    /** Lượng dùng của đoạn cuối, cùng quy tắc với lần đọc kỳ (kể cả thay đồng hồ); nhỏ hơn mốc: 400. */
    private long usage(Contract contract, Meter meter, MeterReading reading, ReadingService.Baseline baseline) {
        try {
            return ReadingService.usage(Optional.of(baseline), reading.getValue(), reading.getOldFinalValue(),
                    reading.getNewStartValue());
        } catch (DomainException e) {
            String unitCode = units.findById(contract.getUnitId()).map(UnitCopyResponse::code).orElse(null);
            String what = meter.getType() == MeterType.ELECTRICITY ? "điện" : "nước";
            throw new ReadingBelowBaselineException(unitCode, "Chỉ số " + what + " lúc trả phòng nhỏ hơn mốc trước");
        }
    }
}
