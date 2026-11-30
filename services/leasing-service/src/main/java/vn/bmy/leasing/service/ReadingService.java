package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.context.annotation.Lazy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.common.security.CurrentUser;
import vn.bmy.leasing.dto.PeriodMeterResponse;
import vn.bmy.leasing.dto.PeriodReadingRequest;
import vn.bmy.leasing.dto.PeriodReadingResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.PeriodStatus;
import vn.bmy.leasing.entity.ReadingKind;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.MeterRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Chỉ số của kỳ (8.2 bước 1; Q-18, Q-19, Q-22, Q-55): phòng nào phải đọc, mốc trước của mỗi lần đọc, lượng dùng (kể
 * cả thay đồng hồ), cờ bất thường và xác nhận. Mọi lần đọc kỳ thuộc hợp đồng đang ở phòng lúc nhập.
 */
@Service
public class ReadingService {

    /** Ngày đọc của lần đọc kỳ được sớm nhất ngần này ngày trước ngày đọc của kỳ. */
    static final int READING_DAYS_BEFORE = 7;

    /** Số kỳ gần nhất lấy trung bình để cảnh báo bất thường (Q-19). */
    static final int ANOMALY_HISTORY = 3;

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    /** Trạng thái của hợp đồng có thể đang ở phòng tại ngày đọc (Q-22). */
    private static final Set<ContractStatus> OCCUPYING = EnumSet.of(ContractStatus.ACTIVE,
            ContractStatus.NOTICE_GIVEN);

    /** Một phòng phải đọc trong kỳ: bản sao phòng, hợp đồng đang ở, các đồng hồ đang dùng (theo loại). */
    public record RequiredUnit(UnitCopyResponse unit, Contract contract, List<Meter> meters) {
    }

    /** Mốc trước của một lần đọc kỳ. */
    public record Baseline(long value, LocalDate date) {
    }

    private record Assessment(Optional<Baseline> baseline, Long usage, boolean anomaly) {
    }

    private final BillingPeriodRepository periods;
    private final MeterRepository meters;
    private final MeterReadingRepository readings;
    private final ContractRepository contracts;
    private final UnitCopyRepository units;
    private final RecalculationService recalculation;
    private final Clock clock;

    /**
     * {@code recalculation} được tiêm trễ ({@link Lazy}): {@link RecalculationService} dùng {@link PeriodInputAssembler},
     * mà bộ gom đó dùng {@link #baseline} của lớp này.
     */
    public ReadingService(BillingPeriodRepository periods, MeterRepository meters, MeterReadingRepository readings,
            ContractRepository contracts, UnitCopyRepository units, @Lazy RecalculationService recalculation,
            Clock clock) {
        this.periods = periods;
        this.meters = meters;
        this.readings = readings;
        this.contracts = contracts;
        this.units = units;
        this.recalculation = recalculation;
        this.clock = clock;
    }

    /**
     * Phòng phải đọc trong kỳ (Q-22): phòng đang dùng, có đồng hồ đang dùng, có hợp đồng của cơ sở <b>đang ở</b> tại
     * ngày đọc của kỳ: {@code ACTIVE} hoặc {@code NOTICE_GIVEN}, bắt đầu không sau ngày đọc, chưa có ngày ra hoặc ngày
     * ra không trước ngày đọc (kể cả hợp đồng đã qua ngày kết thúc chưa xử lý). Hợp đồng này cũng là hợp đồng mà lần
     * đọc kỳ của phòng thuộc về; lần đọc đã lưu mang hợp đồng khác là của khách trước ({@link #isStale}). Theo mã phòng.
     * Chạy trong giao dịch của người gọi.
     */
    public List<RequiredUnit> requiredUnits(BillingPeriod period) {
        Map<UUID, Contract> byUnit = new HashMap<>();
        for (Contract contract : contracts.findOccupying(period.getPropertyId(), OCCUPYING, period.getReadingDate())) {
            // Ràng buộc chống chồng lịch cho mỗi phòng tối đa một hợp đồng như vậy; nếu có hơn, lấy hợp đồng bắt đầu
            // sau cùng.
            byUnit.merge(contract.getUnitId(), contract, (a, b) -> a.getStartDate().isAfter(b.getStartDate()) ? a : b);
        }
        Map<UUID, UnitCopyResponse> copies = units.findAllById(byUnit.keySet());
        Map<UUID, List<Meter>> metersByUnit = meters.findByUnitIdInAndActiveTrueOrderByTypeAscIdAsc(byUnit.keySet())
                .stream().collect(Collectors.groupingBy(Meter::getUnitId, LinkedHashMap::new, Collectors.toList()));
        List<RequiredUnit> result = new ArrayList<>();
        byUnit.forEach((unitId, contract) -> {
            UnitCopyResponse unit = copies.get(unitId);
            List<Meter> unitMeters = metersByUnit.get(unitId);
            if (unit != null && unit.active() && unitMeters != null) {
                result.add(new RequiredUnit(unit, contract, unitMeters));
            }
        });
        result.sort(Comparator.comparing((RequiredUnit u) -> u.unit().code()).thenComparing(u -> u.unit().id()));
        return result;
    }

    /**
     * Lần đọc kỳ đã lưu của một đồng hồ phòng {@code unit} là của khách trước (phòng đổi khách trong kỳ): nó mang hợp
     * đồng khác hợp đồng đang ở tại ngày đọc. Coi như chưa đọc: màn kỳ hiện {@code staleReading}, chốt kỳ bị chặn, nhập
     * lại thì ghi đè và gắn hợp đồng đang ở.
     */
    public static boolean isStale(RequiredUnit unit, MeterReading reading) {
        return reading != null && !unit.contract().getId().equals(reading.getContractId());
    }

    /**
     * Mốc trước của lần đọc kỳ (Q-55): lần đọc của cùng hợp đồng trên đồng hồ này ở kỳ liền trước của cơ sở; không có
     * thì lần đọc nhận phòng của hợp đồng; không có nữa thì rỗng.
     */
    public Optional<Baseline> baseline(BillingPeriod period, UUID contractId, UUID meterId) {
        String previousMonth = period.getPeriodMonth().minusMonths(1).toString();
        Optional<MeterReading> previous = periods.findByPropertyIdAndPeriodMonth(period.getPropertyId(), previousMonth)
                .flatMap(p -> readings.findByMeterIdAndPeriodId(meterId, p.getId()))
                .filter(r -> contractId.equals(r.getContractId()));
        if (previous.isEmpty()) {
            previous = readings.findByMeterIdAndContractIdAndKind(meterId, contractId, ReadingKind.MOVE_IN);
        }
        return previous.map(r -> new Baseline(r.getValue(), r.getReadingDate()));
    }

    /**
     * Nhập hoặc sửa chỉ số của đồng hồ trong kỳ. Thứ tự kiểm: kỳ có (404 {@code PERIOD_NOT_FOUND}); kỳ đã chốt thì sang
     * {@link #correctClosed}; đồng hồ có (404 {@code METER_NOT_FOUND}); thay đồng hồ đủ hai chỉ số và ngày đọc trong
     * cửa sổ (400 {@code VALIDATION_FAILED}); đồng hồ phải đọc trong kỳ (400 {@code READING_NOT_REQUIRED}); phiên bản
     * (409 {@code CONCURRENT_UPDATE}); chỉ số không giảm (400 {@code READING_DECREASED}). Gửi lại đúng nội dung: không
     * ghi gì.
     */
    @Transactional
    public PeriodMeterResponse enter(UUID periodId, UUID meterId, PeriodReadingRequest request) {
        BillingPeriod period = periods.findForShare(periodId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "PERIOD_NOT_FOUND", "Không tìm thấy kỳ"));
        if (period.getStatus() != PeriodStatus.OPEN) {
            return correctClosed(period, meterId, request);
        }
        Meter meter = meters.findById(meterId).orElseThrow(ReadingService::meterNotFound);
        boolean replaced = validate(period, request);
        RequiredUnit required = requiredUnits(period).stream()
                .filter(u -> u.meters().stream().anyMatch(m -> m.getId().equals(meterId)))
                .findFirst().orElseThrow(() -> new DomainException(HttpStatus.BAD_REQUEST, "READING_NOT_REQUIRED",
                        "Đồng hồ này không phải đọc trong kỳ (phòng trống, hợp đồng bắt đầu sau ngày đọc, "
                                + "hoặc đồng hồ đã ngừng dùng)"));

        MeterReading existing = readings.findByMeterIdAndPeriodId(meterId, periodId).orElse(null);
        // Q-41: tạo mới thì không gửi phiên bản; đã có thì phải gửi đúng phiên bản đang lưu.
        if (existing == null ? request.version() != null : !existing.getVersion().equals(request.version())) {
            throw concurrentUpdate();
        }
        // Lần đọc thuộc hợp đồng đang ở tại ngày đọc. Lần đọc đã lưu của khách trước (phòng đổi khách trong kỳ) bị ghi
        // đè và gắn hợp đồng này; mốc và lịch sử bất thường là của hợp đồng này.
        UUID contractId = required.contract().getId();
        long value = request.value().longValueExact();
        Long oldFinal = replaced ? request.oldFinalValue().longValueExact() : null;
        Long newStart = replaced ? request.newStartValue().longValueExact() : null;
        // Tính trước khi sửa thực thể: các câu truy vấn của phép tính tự flush thực thể bẩn, sẽ tăng phiên bản hai lần.
        Assessment assessment = assess(period, contractId, meterId, value, oldFinal, newStart, null);
        MeterReading reading = existing != null ? existing : MeterReading.period(meterId, contractId, periodId);
        boolean changed = reading.belongTo(contractId);
        changed |= reading.record(value, request.readingDate(), oldFinal, newStart);
        changed |= reading.assess(assessment.usage(), assessment.anomaly());
        if (existing == null) {
            readings.save(reading);
        }
        if (changed) {
            try {
                readings.flush();
            } catch (DataIntegrityViolationException e) {
                if (Constraints.is(e, "meter_reading_period_uq")) {
                    throw concurrentUpdate();
                }
                throw e;
            }
            refreshLater(reading, false);
        }
        return view(meter, assessment.baseline(), reading);
    }

    /**
     * Sửa chỉ số của kỳ đã chốt (việc 10; Q-30, Q-39). Chỉ sửa lần đọc đã có (không có: 409 {@code PERIOD_CLOSED}),
     * cùng các kiểm của {@link #enter} trừ "phòng phải đọc" (tính theo hợp đồng hiện tại, không còn đúng với kỳ cũ).
     * Khóa: dòng hợp đồng của lần đọc, rồi khóa cơ sở và các bản tính
     * ({@link RecalculationService#lockForPeriodData}): bản tính phủ kỳ này đã phát hành thì chỉ quản trị (nhân viên:
     * 403 {@code FORBIDDEN}). Ghi xong: lượng dùng của lần đọc kỳ sau (mốc của nó đổi) được tính lại kể cả khi kỳ đó đã
     * chốt; bản tính phủ kỳ này được tự tính lại; bản tính phủ kỳ của lần đọc kế tiếp được đánh dấu cần tính lại.
     */
    private PeriodMeterResponse correctClosed(BillingPeriod period, UUID meterId, PeriodReadingRequest request) {
        Meter meter = meters.findById(meterId).orElseThrow(ReadingService::meterNotFound);
        boolean replaced = validate(period, request);
        MeterReading reading = readings.findByMeterIdAndPeriodId(meterId, period.getId()).orElseThrow(
                () -> new DomainException(HttpStatus.CONFLICT, "PERIOD_CLOSED",
                        "Kỳ đã chốt: chỉ sửa được chỉ số đã nhập, không nhập chỉ số mới"));
        Contract contract = contracts.findForUpdate(reading.getContractId()).orElseThrow(
                () -> new IllegalStateException("Lần đọc trỏ tới hợp đồng không tồn tại: " + reading.getId()));
        recalculation.lockForPeriodData(contract, List.of(period.getPeriodMonth()));
        // Lần đọc nạp trước khóa: một lần sửa khác vừa xác nhận thì phiên bản của nó cũ, flush gặp @Version → 409.
        if (!reading.getVersion().equals(request.version())) {
            throw concurrentUpdate();
        }
        long value = request.value().longValueExact();
        Long oldFinal = replaced ? request.oldFinalValue().longValueExact() : null;
        Long newStart = replaced ? request.newStartValue().longValueExact() : null;
        Assessment assessment = assess(period, reading.getContractId(), meterId, value, oldFinal, newStart, null);
        boolean changed = reading.record(value, request.readingDate(), oldFinal, newStart);
        changed |= reading.assess(assessment.usage(), assessment.anomaly());
        if (changed) {
            readings.flush();
            refreshLater(reading, true);
            Set<YearMonth> next = readings.nextPeriodMonth(reading.getContractId(), meterId,
                    period.getPeriodMonth().toString()).map(m -> Set.of(YearMonth.parse(m))).orElse(Set.of());
            recalculation.afterPeriodDataChange(contract, List.of(period.getPeriodMonth()), next);
        }
        return view(meter, assessment.baseline(), reading);
    }

    /**
     * Kiểm thân nhập chỉ số: thay đồng hồ đủ hai chỉ số; ngày đọc từ 7 ngày trước ngày đọc của kỳ đến hôm nay (400
     * {@code VALIDATION_FAILED}). Trả "có thay đồng hồ".
     */
    private boolean validate(BillingPeriod period, PeriodReadingRequest request) {
        boolean replaced = Boolean.TRUE.equals(request.replaced());
        boolean hasOld = request.oldFinalValue() != null;
        boolean hasNew = request.newStartValue() != null;
        if (replaced != hasOld || replaced != hasNew) {
            throw invalid("Thay đồng hồ phải ghi cả chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; "
                    + "không thay thì không gửi hai chỉ số đó");
        }
        LocalDate earliest = period.getReadingDate().minusDays(READING_DAYS_BEFORE);
        LocalDate today = LocalDate.now(clock);
        if (request.readingDate().isBefore(earliest) || request.readingDate().isAfter(today)) {
            throw invalid("Ngày đọc phải từ " + READING_DAYS_BEFORE + " ngày trước ngày đọc của kỳ đến hôm nay");
        }
        return replaced;
    }

    private static DomainException meterNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "METER_NOT_FOUND", "Không tìm thấy đồng hồ");
    }

    /**
     * Xác nhận cờ bất thường (Q-19): lưu người và lúc xác nhận. Đã xác nhận thì không đổi gì. Lần đọc không có cờ: 409
     * {@code READING_NOT_ANOMALOUS}. Lần đọc của kỳ đã chốt (việc 10): theo quy tắc phát hành như sửa chỉ số kỳ đã
     * chốt (bản tính phủ kỳ đã phát hành thì chỉ quản trị, nhân viên 403 {@code FORBIDDEN}), cùng thứ tự khóa: kỳ (chia
     * sẻ) → dòng hợp đồng → khóa cơ sở và các bản tính → dòng lần đọc. Xác nhận không đổi số tiền nên không tính lại.
     */
    @Transactional
    public PeriodMeterResponse confirmAnomaly(UUID readingId, long version) {
        MeterReadingRepository.ReadingRef ref = readings.findRef(readingId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "READING_NOT_FOUND", "Không tìm thấy lần đọc"));
        if (ref.getPeriodId() != null) {
            BillingPeriod period = periods.findForShare(ref.getPeriodId()).orElseThrow();
            if (period.getStatus() != PeriodStatus.OPEN) {
                Contract contract = contracts.findForUpdate(ref.getContractId()).orElseThrow(
                        () -> new IllegalStateException("Lần đọc trỏ tới hợp đồng không tồn tại: " + readingId));
                recalculation.lockForPeriodData(contract, List.of(period.getPeriodMonth()));
            }
        }
        MeterReading reading = readings.findForUpdate(readingId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "READING_NOT_FOUND", "Không tìm thấy lần đọc"));
        if (reading.getVersion() != version) {
            throw concurrentUpdate();
        }
        if (reading.getKind() != ReadingKind.PERIOD || !reading.isAnomaly()) {
            throw new DomainException(HttpStatus.CONFLICT, "READING_NOT_ANOMALOUS",
                    "Lần đọc không bị đánh dấu bất thường");
        }
        if (reading.confirmAnomaly(CurrentUser.id(), Instant.now(clock))) {
            readings.flush();
        }
        BillingPeriod period = periods.findById(reading.getPeriodId()).orElseThrow();
        Meter meter = meters.findById(reading.getMeterId()).orElseThrow();
        return view(meter, baseline(period, reading.getContractId(), reading.getMeterId()), reading);
    }

    /**
     * Tính lại lượng dùng và cờ của mọi lần đọc kỳ của hợp đồng, theo kỳ tăng dần, mỗi kỳ dưới khóa chia sẻ. Gọi trong
     * giao dịch đã đổi lần đọc nhận phòng (phán quyết R3), sau khi đã giữ khóa dòng hợp đồng, khóa cơ sở và đã qua quy
     * tắc của kỳ đã chốt ({@link RecalculationService#lockForPeriodData}, việc 10): mốc của kỳ đầu đổi theo, kể cả khi
     * kỳ đó đã chốt. Mốc mới làm một chỉ số kỳ giảm: 400 {@code READING_DECREASED}. Bỏ mốc làm lượng dùng của một lần
     * đọc ở kỳ đã chốt thành null (lần đọc đó đã lên bản tính, không còn tính lại được): 409
     * {@code MOVE_IN_READING_IN_USE}. Cả hai: cả giao dịch hủy.
     */
    public void refreshAfterMoveIn(UUID contractId) {
        for (MeterReading reading : readings.findPeriodReadingsOfContract(contractId)) {
            boolean hadUsage = reading.getUsage() != null;
            BillingPeriod period = recompute(reading, " nhỏ hơn mốc mới. Sửa chỉ số của kỳ đó trước.", true);
            if (hadUsage && reading.getUsage() == null && period.getStatus() != PeriodStatus.OPEN) {
                throw new DomainException(HttpStatus.CONFLICT, "MOVE_IN_READING_IN_USE", "Lần đọc nhận phòng này là"
                        + " mốc của chỉ số kỳ " + period.getPeriodMonth().format(MONTH) + " đã chốt; không bỏ được."
                        + " Đồng hồ đã thay thì ngừng dùng đồng hồ cũ, mốc của nó được giữ.");
            }
        }
        readings.flush();
    }

    /**
     * Lần đọc của cùng hợp đồng, cùng đồng hồ ở các kỳ sau kỳ vừa sửa: mốc và lịch sử của chúng đổi theo.
     * {@code closedAllowed}: người gọi đã giữ khóa của đường sửa kỳ đã chốt, nên lần đọc của kỳ đã chốt được đổi.
     */
    private void refreshLater(MeterReading changedReading, boolean closedAllowed) {
        // Danh sách theo kỳ tăng dần, mỗi đồng hồ một lần đọc mỗi kỳ: các lần đọc cùng đồng hồ đứng sau lần đọc vừa sửa
        // là của các kỳ sau. Khóa kỳ lấy theo period_month tăng dần, sau khóa của kỳ vừa sửa; không tải kỳ nào trước
        // khi khóa (để trạng thái đọc được là trạng thái dưới khóa).
        boolean after = false;
        for (MeterReading reading : readings.findPeriodReadingsOfContract(changedReading.getContractId())) {
            if (reading.getId().equals(changedReading.getId())) {
                after = true;
            } else if (after && reading.getMeterId().equals(changedReading.getMeterId())) {
                recompute(reading, " sẽ nhỏ hơn chỉ số này. Sửa chỉ số của kỳ đó trước.", closedAllowed);
            }
        }
        readings.flush();
    }

    /**
     * Tính lại lượng dùng và cờ của một lần đọc kỳ khi mốc hay lịch sử của nó đổi. Giữ khóa chia sẻ trên dòng kỳ của nó
     * (như {@link #enter}) rồi mới xét trạng thái, để chốt kỳ (ghi dòng kỳ) không lọt vào giữa. Kỳ đã chốt: nếu
     * {@code closedAllowed} (người gọi đi đường sửa kỳ đã chốt, đã giữ khóa hợp đồng và khóa cơ sở) thì lần đọc được
     * đổi như kỳ mở; không thì lần đọc không được đổi, và nếu phép tính làm nó đổi (kể cả thành âm) thì 409
     * {@code PERIOD_CLOSED}, cả giao dịch hủy. Lần đọc không đổi thì để yên. Gọi theo kỳ tăng dần (thứ tự khóa cố định).
     * Trả kỳ của lần đọc (đã nạp dưới khóa chia sẻ).
     */
    private BillingPeriod recompute(MeterReading reading, String decreasedSuffix, boolean closedAllowed) {
        BillingPeriod period = periods.findForShare(reading.getPeriodId()).orElseThrow();
        String month = period.getPeriodMonth().format(MONTH);
        boolean closed = period.getStatus() != PeriodStatus.OPEN && !closedAllowed;
        Assessment assessment;
        try {
            assessment = assess(period, reading, "Chỉ số đã nhập ở kỳ " + month + decreasedSuffix);
        } catch (DomainException e) {
            throw closed ? periodClosed(month) : e;
        }
        boolean changes = !Objects.equals(reading.getUsage(), assessment.usage())
                || reading.isAnomaly() != assessment.anomaly();
        if (changes && closed) {
            throw periodClosed(month);
        }
        reading.assess(assessment.usage(), assessment.anomaly());
        return period;
    }

    private static DomainException periodClosed(String month) {
        return new DomainException(HttpStatus.CONFLICT, "PERIOD_CLOSED", "Kỳ " + month
                + " đã chốt; thay đổi này làm đổi lượng dùng của kỳ đó. Sửa chỉ số của kỳ đã chốt trước.");
    }

    /**
     * Mốc trước, lượng dùng và cờ bất thường của lần đọc kỳ theo chỉ số nó đang mang. Chỉ số giảm so với mốc: 400
     * {@code READING_DECREASED}, thông báo là {@code decreasedDetail} hoặc thông báo mặc định của lần nhập.
     */
    private Assessment assess(BillingPeriod period, MeterReading reading, String decreasedDetail) {
        return assess(period, reading.getContractId(), reading.getMeterId(), reading.getValue(),
                reading.getOldFinalValue(), reading.getNewStartValue(), decreasedDetail);
    }

    private Assessment assess(BillingPeriod period, UUID contractId, UUID meterId, long value, Long oldFinal,
            Long newStart, String decreasedDetail) {
        Optional<Baseline> baseline = baseline(period, contractId, meterId);
        Long usage;
        try {
            usage = usage(baseline, value, oldFinal, newStart);
        } catch (DomainException e) {
            throw decreasedDetail == null ? e
                    : new DomainException(HttpStatus.BAD_REQUEST, "READING_DECREASED", decreasedDetail);
        }
        boolean anomaly = usage != null && anomalous(usage, readings.findEarlierUsages(contractId, meterId,
                period.getPeriodMonth().toString(), Limit.of(ANOMALY_HISTORY)));
        return new Assessment(baseline, usage, anomaly);
    }

    /**
     * Lượng dùng so với mốc (Q-18). Thay đồng hồ: (chỉ số cuối đồng hồ cũ − mốc) + (chỉ số − chỉ số đầu đồng hồ mới),
     * mỗi vế không âm. Chưa có mốc: null (chỉ còn kiểm vế của đồng hồ mới).
     */
    static Long usage(Optional<Baseline> baseline, long value, Long oldFinal, Long newStart) {
        if (oldFinal != null) {
            if (value < newStart) {
                throw decreased("Chỉ số của đồng hồ mới (" + value + ") nhỏ hơn chỉ số đầu của nó (" + newStart + ")");
            }
            if (baseline.isEmpty()) {
                return null;
            }
            if (oldFinal < baseline.get().value()) {
                throw decreased("Chỉ số cuối của đồng hồ cũ (" + oldFinal + ") nhỏ hơn chỉ số trước ("
                        + baseline.get().value() + ")");
            }
            return (oldFinal - baseline.get().value()) + (value - newStart);
        }
        if (baseline.isEmpty()) {
            return null;
        }
        if (value < baseline.get().value()) {
            throw decreased("Chỉ số mới (" + value + ") nhỏ hơn chỉ số trước (" + baseline.get().value()
                    + "). Nếu đã thay đồng hồ, ghi chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới.");
        }
        return value - baseline.get().value();
    }

    /**
     * Q-19: lệch quá 50% (lên hoặc xuống) so với trung bình {@code history}; không có lịch sử thì không. So bằng số
     * nguyên: {@code usage > 1,5 × tb} ⇔ {@code 2 × usage × n > 3 × tổng}; {@code usage < 0,5 × tb} ⇔
     * {@code 2 × usage × n < tổng}.
     */
    static boolean anomalous(long usage, List<Long> history) {
        if (history.isEmpty()) {
            return false;
        }
        long sum = history.stream().mapToLong(Long::longValue).sum();
        long scaled = 2 * usage * history.size();
        return scaled > 3 * sum || scaled < sum;
    }

    private static PeriodMeterResponse view(Meter meter, Optional<Baseline> baseline, MeterReading reading) {
        return new PeriodMeterResponse(meter.getId(), meter.getType(),
                baseline.map(b -> new PeriodMeterResponse.Previous(b.value(), b.date())).orElse(null),
                reading == null ? null : PeriodReadingResponse.of(reading), false, null);
    }

    /**
     * Dòng đồng hồ của màn kỳ cho phòng phải đọc {@code unit}, dùng chung với {@link BillingPeriodService#detail}: mốc
     * của hợp đồng đang ở; lần đọc của khách trước ({@link #isStale}) không hiện, chỉ có cờ và phiên bản của nó.
     */
    PeriodMeterResponse view(BillingPeriod period, RequiredUnit unit, Meter meter, MeterReading reading) {
        Optional<Baseline> baseline = baseline(period, unit.contract().getId(), meter.getId());
        if (isStale(unit, reading)) {
            return new PeriodMeterResponse(meter.getId(), meter.getType(),
                    baseline.map(b -> new PeriodMeterResponse.Previous(b.value(), b.date())).orElse(null), null,
                    true, reading.getVersion());
        }
        return view(meter, baseline, reading);
    }

    private static DomainException decreased(String detail) {
        return new DomainException(HttpStatus.BAD_REQUEST, "READING_DECREASED", detail);
    }

    private static DomainException invalid(String detail) {
        return new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED, detail);
    }

    private static DomainException concurrentUpdate() {
        return new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                Problems.concurrentUpdate().getDetail());
    }
}
