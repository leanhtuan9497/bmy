package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.stereotype.Component;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractBillingState;
import vn.bmy.leasing.entity.ContractFeeOverride;
import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeOverrideMode;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.PropertySettings;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.exception.ReadingBelowBaselineException;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractBillingStateRepository;
import vn.bmy.leasing.repository.FeeItemRepository;
import vn.bmy.leasing.repository.FeeRateRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.MeterRepository;
import vn.bmy.leasing.repository.OneOffChargeRepository;
import vn.bmy.leasing.repository.PropertySettingsRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;
import vn.bmy.leasing.service.PeriodInput.FeeCharge;
import vn.bmy.leasing.service.PeriodInput.MeterUsage;
import vn.bmy.leasing.service.PeriodInput.OneOff;

/**
 * Gom đầu vào của {@link PeriodCalculator} từ database cho một hợp đồng và một kỳ: bản tính mới khi chốt kỳ
 * ({@link #assemble}) hoặc tính lại một bản tính đã có ({@link #assembleAsOf}, việc 10). Chạy trong giao dịch của người
 * gọi, không ghi gì.
 *
 * <ul>
 *   <li>T: {@link ReceivableRepository#rentCalculatedThrough} ({@code period_to} lớn nhất của dòng {@code RENT}, hoặc
 *       mốc "tiền thuê đã trả đến" của số dư mở đầu nếu xa hơn; cả khi tính lại, phán quyết R6); con trỏ phí:
 *       {@code contract_billing_state} (tính lại: {@code fees_through_before} của bản tính).</li>
 *   <li>Điện nước và khoản phát sinh chưa lên hóa đơn (Q-16, Q-21, Q-25): của các kỳ sau kỳ của bản tính
 *       {@code PERIOD} mới nhất của hợp đồng (chưa có thì mọi kỳ) đến hết kỳ đang tính.</li>
 *   <li>Đơn giá điện nước của kỳ P (Q-17): đơn giá hiệu lực tại ngày đọc của P, ghi đè của hợp đồng nếu có hiệu lực
 *       tại ngày đó, không thì của cơ sở. Khoản đã ngừng tại ngày đó, bị hợp đồng bỏ, hoặc chưa có giá: lần đọc đó
 *       không lên dòng nào.</li>
 *   <li>Lượng dùng trên dòng điện nước tính lại từ chỉ số đã lưu và mốc hiện tại (không lấy {@code usage} đã lưu);
 *       nhỏ hơn mốc: {@link ReadingBelowBaselineException}. Khoảng ngày: từ ngày sau ngày của mốc, kẹp không sau ngày
 *       đọc, đến ngày đọc.</li>
 *   <li>Phí tháng: mọi khoản {@code FIXED}, {@code PER_HEAD} của cơ sở trừ khoản hợp đồng bỏ; số lượng của ghi đè nếu
 *       có; đơn giá tại một ngày = ghi đè hiệu lực tại ngày đó, không thì của cơ sở; null khi khoản đã ngừng.</li>
 *   <li>Số người = khách đứng tên + người ở cùng đang ghi trên hợp đồng.</li>
 *   <li>Ngày kết thúc đưa vào bộ tính là ngày kết thúc hiệu dụng ({@link PeriodCalculator#effectiveEnd}): ngày ra của
 *       hợp đồng đã báo trả, không thì ngày kết thúc.</li>
 * </ul>
 */
@Component
public class PeriodInputAssembler {

    /** Kỳ nhỏ hơn mọi mã kỳ thật: "chưa có kỳ nào lên hóa đơn". */
    private static final String BEFORE_ALL = "0000-00";

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final ReceivableRepository receivables;
    private final ContractBillingStateRepository states;
    private final PropertySettingsRepository settings;
    private final MeterReadingRepository readings;
    private final MeterRepository meters;
    private final BillingPeriodRepository periods;
    private final OneOffChargeRepository oneOffs;
    private final FeeItemRepository feeItems;
    private final FeeRateRepository feeRates;
    private final UnitCopyRepository units;
    private final ReadingService readingService;

    public PeriodInputAssembler(ReceivableRepository receivables, ContractBillingStateRepository states,
            PropertySettingsRepository settings, MeterReadingRepository readings, MeterRepository meters,
            BillingPeriodRepository periods, OneOffChargeRepository oneOffs, FeeItemRepository feeItems,
            FeeRateRepository feeRates, UnitCopyRepository units, ReadingService readingService) {
        this.receivables = receivables;
        this.states = states;
        this.settings = settings;
        this.readings = readings;
        this.meters = meters;
        this.periods = periods;
        this.oneOffs = oneOffs;
        this.feeItems = feeItems;
        this.feeRates = feeRates;
        this.units = units;
        this.readingService = readingService;
    }

    /** Đầu vào cho bản tính mới của kỳ {@code period} (chốt kỳ): lịch hiện tại của hợp đồng và hai con trỏ hiện tại. */
    public PeriodInput assemble(Contract contract, BillingPeriod period) {
        UUID contractId = contract.getId();
        LocalDate rentThrough = receivables.rentCalculatedThrough(contractId);
        YearMonth feesThrough = states.findById(contractId).map(ContractBillingState::getFeesChargedThrough)
                .orElse(null);
        String billedThrough = Optional.ofNullable(receivables.lastPeriodBilled(contractId)).orElse(BEFORE_ALL);
        return assemble(contract, period, contract.getSchedule(), rentThrough, feesThrough, billedThrough);
    }

    /**
     * Đầu vào để tính lại bản tính kỳ {@code receivable} của kỳ {@code period} (việc 10; phán quyết R1, R5, R6; Q-08,
     * Q-25, Q-30): lịch đã lưu trong bản tính; con trỏ phí nó đã bắt đầu từ ({@code fees_through_before}); điện nước và
     * khoản phát sinh của các kỳ sau bản tính kỳ đứng trước nó (kể cả bản đã hủy) đến hết kỳ của nó. T đưa vào là T
     * **hiện tại** của hợp đồng ({@code rentCalculatedThrough}, không phải {@code rent_through_before}): dòng tiền thuê
     * bộ tính trả ra là các tháng mới thu được từ T + 1 có kỳ được gán không sau kỳ của bản tính, người gọi nối chúng
     * sau các khoảng ngày đã lưu ({@link RecalculationService}). Dữ liệu còn lại (giá, phí, ghi đè, số người, ngày kết
     * thúc) là dữ liệu hiện tại.
     */
    public PeriodInput assembleAsOf(Contract contract, BillingPeriod period, Receivable receivable) {
        String billedThrough = Optional.ofNullable(receivables.lastPeriodBilledBefore(contract.getId(),
                period.getPeriodMonth().toString())).orElse(BEFORE_ALL);
        return assemble(contract, period, receivable.getSchedule(), receivables.rentCalculatedThrough(contract.getId()),
                receivable.getFeesThroughBefore(), billedThrough);
    }

    private PeriodInput assemble(Contract contract, BillingPeriod period, PaymentSchedule schedule,
            LocalDate rentThrough, YearMonth feesThrough, String billedThrough) {
        UUID contractId = contract.getId();
        int readingDay = settings.findById(period.getPropertyId()).map(PropertySettings::getReadingDay)
                .orElse(PropertySettings.DEFAULT_READING_DAY);
        String through = period.getPeriodMonth().toString();

        Fees fees = new Fees(contract);
        List<MeterUsage> utilities = utilities(contract, billedThrough, through, fees);
        List<OneOff> charges = oneOffs.findBetween(contractId, billedThrough, through).stream()
                .map(o -> new OneOff(o.getKind().name(), o.getDescription(), o.getAmountVnd())).toList();

        // Ngày kết thúc hiệu dụng (Q-23, Q-26): ngày ra nếu đã báo trả. Chỉ đặt ở đây, cho cả chốt kỳ lẫn tính lại.
        LocalDate end = PeriodCalculator.effectiveEnd(contract.getEndDate(), contract.getMoveOutDate());
        return new PeriodInput(period.getPeriodMonth(), period.getReadingDate(), readingDay, schedule,
                contract.getStartDate(), end, rentThrough, feesThrough, contract::rentAt,
                1 + contract.getOccupants().size(), utilities, fees.monthlyCharges(), charges);
    }

    /** Mỗi lần đọc kỳ chưa lên hóa đơn có lượng dùng và có khoản phí áp dụng: một {@link MeterUsage}. */
    private List<MeterUsage> utilities(Contract contract, String after, String through, Fees fees) {
        return usagesOf(contract, readings.findPeriodReadingsBetween(contract.getId(), after, through), fees);
    }

    /** Khoản phí, đơn giá và ghi đè của hợp đồng; dùng chung với {@link SettlementInputAssembler}. */
    Fees fees(Contract contract) {
        return new Fees(contract);
    }

    /**
     * Lượng dùng của các lần đọc kỳ {@code list} của hợp đồng (mỗi lần đọc có lượng dùng và có khoản phí áp dụng tại
     * ngày đọc của kỳ: một {@link MeterUsage}), cũ trước; trong một kỳ điện trước nước. Dùng chung với
     * {@link SettlementInputAssembler}.
     */
    List<MeterUsage> usagesOf(Contract contract, List<MeterReading> list, Fees fees) {
        if (list.isEmpty()) {
            return List.of();
        }
        Map<UUID, Meter> meterById = new HashMap<>();
        meters.findAllById(list.stream().map(MeterReading::getMeterId).distinct().toList())
                .forEach(m -> meterById.put(m.getId(), m));
        Map<UUID, BillingPeriod> periodById = new HashMap<>();
        periods.findAllById(list.stream().map(MeterReading::getPeriodId).distinct().toList())
                .forEach(p -> periodById.put(p.getId(), p));

        record Item(BillingPeriod period, Meter meter, MeterReading reading) {
        }
        List<Item> items = new ArrayList<>();
        for (MeterReading reading : list) {
            // Lượng dùng null (chưa có mốc) không lên hóa đơn; chốt kỳ đã chặn trường hợp này ở phòng phải đọc.
            if (reading.getUsage() != null) {
                items.add(new Item(periodById.get(reading.getPeriodId()), meterById.get(reading.getMeterId()),
                        reading));
            }
        }
        // Cũ trước; trong một kỳ, điện trước nước (thứ tự của MeterType), rồi theo mã đồng hồ.
        items.sort(Comparator.comparing((Item i) -> i.period().getPeriodMonth())
                .thenComparing(i -> i.meter().getType()).thenComparing(i -> i.meter().getId()));

        List<MeterUsage> result = new ArrayList<>();
        for (Item item : items) {
            LocalDate priceDate = item.period().getReadingDate();
            Optional<FeeItem> fee = fees.meteredFee(item.meter().getType(), priceDate);
            if (fee.isEmpty()) {
                continue;
            }
            FeeRate rate = fees.rateAt(fee.get(), priceDate);
            if (rate == null) {
                continue;
            }
            MeterReading reading = item.reading();
            // Lượng dùng có thì mốc có (ReadingService tính lượng dùng từ mốc và tính lại khi mốc đổi).
            ReadingService.Baseline baseline = readingService.baseline(item.period(), contract.getId(),
                    reading.getMeterId()).orElseThrow(() -> new IllegalStateException(
                            "Lần đọc có lượng dùng mà không có mốc: " + reading.getId()));
            long usage = usage(contract, item.period(), item.meter(), reading, baseline);
            LocalDate to = reading.getReadingDate();
            // Mốc cùng ngày hay sau ngày đọc (nhận phòng đúng ngày đọc, lần đọc kỳ trước nhập muộn): kẹp về ngày đọc.
            LocalDate from = baseline.date().plusDays(1).isAfter(to) ? to : baseline.date().plusDays(1);
            result.add(new MeterUsage(item.period().getPeriodMonth(), reading.getMeterId(), item.meter().getType(),
                    fee.get().getName(), fee.get().getKind(), baseline.value(), reading.getValue(), usage,
                    rate.getUnitPriceVnd(), rate.getTiers(), from, to));
        }
        return result;
    }

    /**
     * Lượng dùng tính từ chỉ số đã lưu và mốc hiện tại ({@link ReadingService#usage}, cùng quy tắc với lúc nhập, kể cả
     * thay đồng hồ), không lấy {@code usage} đã lưu: số lượng trên hóa đơn luôn khớp hai chỉ số in trên nó, kể cả khi
     * {@code usage} đã lưu lệch (đua giữa các lần nhập). Chỉ số nhỏ hơn mốc: {@link ReadingBelowBaselineException}.
     */
    private long usage(Contract contract, BillingPeriod period, Meter meter, MeterReading reading,
            ReadingService.Baseline baseline) {
        try {
            Long usage = ReadingService.usage(Optional.of(baseline), reading.getValue(), reading.getOldFinalValue(),
                    reading.getNewStartValue());
            return Objects.requireNonNull(usage);
        } catch (DomainException e) {
            String unitCode = units.findById(contract.getUnitId()).map(UnitCopyResponse::code).orElse(null);
            String what = meter.getType() == MeterType.ELECTRICITY ? "điện" : "nước";
            throw new ReadingBelowBaselineException(unitCode, "Chỉ số " + what + " kỳ "
                    + period.getPeriodMonth().format(MONTH) + " nhỏ hơn mốc trước");
        }
    }

    /** Khoản phí của cơ sở, đơn giá của chúng và ghi đè của hợp đồng (Q-15, Q-17). */
    final class Fees {

        private final List<FeeItem> items;
        private final Map<UUID, List<FeeRate>> propertyRates = new HashMap<>();
        private final Map<UUID, ContractFeeOverride> overrides = new HashMap<>();

        Fees(Contract contract) {
            this.items = feeItems.findByPropertyIdOrderByNameAscIdAsc(contract.getPropertyId());
            if (!items.isEmpty()) {
                feeRates.findByFeeItemIdInOrderByEffectiveFromAsc(items.stream().map(FeeItem::getId).toList())
                        .forEach(r -> propertyRates.computeIfAbsent(r.getFeeItemId(), k -> new ArrayList<>()).add(r));
            }
            contract.getFeeOverrides().forEach(o -> overrides.put(o.getFeeItemId(), o));
        }

        private boolean excluded(FeeItem item) {
            ContractFeeOverride o = overrides.get(item.getId());
            return o != null && o.getMode() == FeeOverrideMode.EXCLUDED;
        }

        private static boolean endedOn(FeeItem item, LocalDate d) {
            return item.getEndedOn() != null && !item.getEndedOn().isAfter(d);
        }

        /** Khoản tính theo đồng hồ loại {@code type} áp dụng tại ngày {@code d} cho hợp đồng; tối đa một được dùng. */
        Optional<FeeItem> meteredFee(MeterType type, LocalDate d) {
            return items.stream().filter(i -> i.getKind().isMetered() && i.getMeterType() == type)
                    .filter(i -> !excluded(i) && !endedOn(i, d)).findFirst();
        }

        /**
         * Cơ sở có khoản tính theo đồng hồ loại {@code type} mà hợp đồng không bỏ (kể cả khoản đã ngừng): lượng dùng của
         * loại đó là thứ phải thu (quyết toán dùng để phân biệt "thiếu giá" với "không thu", kế hoạch 2d, việc 7).
         */
        boolean chargesMeter(MeterType type) {
            return items.stream().anyMatch(i -> i.getKind().isMetered() && i.getMeterType() == type && !excluded(i));
        }

        /** Đơn giá hiệu lực tại {@code d}: ghi đè của hợp đồng nếu có, không thì của cơ sở; null nếu chưa có. */
        FeeRate rateAt(FeeItem item, LocalDate d) {
            ContractFeeOverride o = overrides.get(item.getId());
            if (o != null && o.getMode() == FeeOverrideMode.OVERRIDE) {
                FeeRate own = latestOn(o.getRates(), d);
                if (own != null) {
                    return own;
                }
            }
            return latestOn(propertyRates.getOrDefault(item.getId(), List.of()), d);
        }

        private static FeeRate latestOn(List<FeeRate> rates, LocalDate d) {
            FeeRate found = null;
            for (FeeRate r : rates) {
                if (!r.getEffectiveFrom().isAfter(d)
                        && (found == null || r.getEffectiveFrom().isAfter(found.getEffectiveFrom()))) {
                    found = r;
                }
            }
            return found;
        }

        /** Phí tháng ({@code FIXED}, {@code PER_HEAD}) trừ khoản hợp đồng bỏ, theo tên khoản. */
        List<FeeCharge> monthlyCharges() {
            List<FeeCharge> charges = new ArrayList<>();
            for (FeeItem item : items) {
                if (item.getKind().isMetered() || excluded(item)) {
                    continue;
                }
                ContractFeeOverride o = overrides.get(item.getId());
                int quantity = item.getKind() == FeeKind.FIXED && o != null && o.getQuantity() != null
                        ? o.getQuantity() : item.getDefaultQuantity();
                Function<LocalDate, Long> rateAt = d -> {
                    if (endedOn(item, d)) {
                        return null;
                    }
                    FeeRate rate = rateAt(item, d);
                    return rate == null ? null : rate.getUnitPriceVnd();
                };
                charges.add(new FeeCharge(item.getName(), item.getKind(), quantity, rateAt));
            }
            return charges;
        }
    }
}
