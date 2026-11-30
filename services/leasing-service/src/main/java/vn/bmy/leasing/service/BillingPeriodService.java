package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.PeriodDetailResponse;
import vn.bmy.leasing.dto.PeriodMeterResponse;
import vn.bmy.leasing.dto.PeriodResponse;
import vn.bmy.leasing.dto.PeriodUnitResponse;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.PropertySettings;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.PropertyCopyRepository;
import vn.bmy.leasing.repository.PropertySettingsRepository;
import vn.bmy.leasing.repository.TenantRepository;

/**
 * Kỳ đọc đồng hồ của cơ sở (8.2 bước 1, Q-10): mở tay hoặc do việc định kỳ ({@link PeriodOpener}), xem danh sách và
 * xem một kỳ cùng các phòng phải đọc. Mở kỳ phát {@code BillingPeriodUpserted} trạng thái {@code OPEN}; không đụng hợp
 * đồng nào. Chốt kỳ: {@link PeriodCloseService}.
 */
@Service
public class BillingPeriodService {

    static final String PERIOD_EXISTS = "PERIOD_EXISTS";

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final BillingPeriodRepository periods;
    private final PropertyCopyRepository properties;
    private final PropertySettingsRepository settings;
    private final MeterReadingRepository readings;
    private final TenantRepository tenants;
    private final ReadingService readingService;
    private final BillingPeriodEvents events;
    private final PropertyLock propertyLock;
    private final Clock clock;

    public BillingPeriodService(BillingPeriodRepository periods, PropertyCopyRepository properties,
            PropertySettingsRepository settings, MeterReadingRepository readings, TenantRepository tenants,
            ReadingService readingService, BillingPeriodEvents events, PropertyLock propertyLock, Clock clock) {
        this.periods = periods;
        this.properties = properties;
        this.settings = settings;
        this.readings = readings;
        this.tenants = tenants;
        this.readingService = readingService;
        this.events = events;
        this.propertyLock = propertyLock;
        this.clock = clock;
    }

    /** Các kỳ của cơ sở, mới trước. Cơ sở không có trong bản sao: 404 {@code PROPERTY_NOT_FOUND}. */
    @Transactional(readOnly = true)
    public Page<PeriodResponse> list(UUID propertyId, int page, int size) {
        requireProperty(propertyId);
        return periods.findByPropertyIdOrderByPeriodMonthDesc(propertyId, PageRequest.of(page, size))
                .map(PeriodResponse::of);
    }

    /**
     * Mở tay kỳ {@code month}: chỉ được kỳ ngay sau kỳ mới nhất của cơ sở, hoặc kỳ bất kỳ nếu cơ sở chưa có kỳ nào;
     * trong mọi trường hợp không sau tháng sau của tháng hiện tại theo bean {@link Clock} (400
     * {@code VALIDATION_FAILED} nêu kỳ muộn nhất được mở; không có cận dưới), để một lần gõ nhầm không tạo kỳ mà việc
     * định kỳ không bao giờ theo được. Ngày đọc là ngày đọc trong cài đặt của cơ sở (mặc định 25) của tháng đó. Đã
     * có: 409 {@code PERIOD_EXISTS} (cả khi
     * hai người mở cùng lúc: ràng buộc {@code billing_period_month_uq}); nhảy cóc: 409 {@code PERIOD_NOT_NEXT}. Giữ
     * khóa cơ sở ({@link PropertyLock}) từ trước khi kiểm: hai người mở hai tháng khác nhau cho cơ sở chưa có kỳ nào
     * chạy lần lượt, người sau thấy kỳ của người trước.
     */
    @Transactional
    public PeriodResponse open(UUID propertyId, YearMonth month) {
        requireProperty(propertyId);
        YearMonth latestAllowed = YearMonth.now(clock).plusMonths(1);
        if (month.isAfter(latestAllowed)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Chỉ mở tay được kỳ đến " + latestAllowed.format(MONTH) + " (tháng sau của tháng hiện tại)");
        }
        propertyLock.acquire(propertyId);
        if (periods.findByPropertyIdAndPeriodMonth(propertyId, month.toString()).isPresent()) {
            throw exists(month);
        }
        Optional<BillingPeriod> latest = periods.findFirstByPropertyIdOrderByPeriodMonthDesc(propertyId);
        if (latest.isPresent() && !month.equals(latest.get().getPeriodMonth().plusMonths(1))) {
            throw new DomainException(HttpStatus.CONFLICT, "PERIOD_NOT_NEXT", "Chỉ mở được kỳ ngay sau kỳ mới nhất ("
                    + latest.get().getPeriodMonth().plusMonths(1).format(MONTH) + ")");
        }
        return PeriodResponse.of(create(propertyId, month));
    }

    /**
     * Việc định kỳ, một cơ sở: mở kỳ của tháng chứa {@code today} nếu {@code today} không trước ngày đọc của tháng đó,
     * kỳ đó chưa có, và kỳ tháng trước đã có (hoặc cơ sở chưa có kỳ nào). Trả {@code true} nếu đã mở. Người khác vừa
     * mở cùng kỳ: ném {@link DomainException} {@code PERIOD_EXISTS} (giao dịch hủy; {@link PeriodOpener} bỏ qua).
     */
    @Transactional
    public boolean openIfDue(UUID propertyId, LocalDate today) {
        propertyLock.acquire(propertyId);
        YearMonth month = YearMonth.from(today);
        if (today.isBefore(readingDate(propertyId, month))
                || periods.findByPropertyIdAndPeriodMonth(propertyId, month.toString()).isPresent()) {
            return false;
        }
        Optional<BillingPeriod> latest = periods.findFirstByPropertyIdOrderByPeriodMonthDesc(propertyId);
        if (latest.isPresent() && !latest.get().getPeriodMonth().equals(month.minusMonths(1))) {
            return false;
        }
        create(propertyId, month);
        return true;
    }

    /**
     * Kỳ và các phòng phải đọc (Q-22), mỗi đồng hồ kèm mốc trước và lần đọc của kỳ của hợp đồng đang ở; lần đọc của
     * khách trước hiện là {@code staleReading} và được đếm vào {@code missingReadings}.
     */
    @Transactional(readOnly = true)
    public PeriodDetailResponse detail(UUID periodId) {
        BillingPeriod period = periods.findById(periodId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "PERIOD_NOT_FOUND", "Không tìm thấy kỳ"));
        List<ReadingService.RequiredUnit> required = readingService.requiredUnits(period);
        Map<UUID, MeterReading> byMeter = new HashMap<>();
        readings.findByPeriodId(periodId).forEach(r -> byMeter.put(r.getMeterId(), r));
        Map<UUID, String> names = new HashMap<>();
        tenants.findAllById(required.stream().map(u -> u.contract().getTenantId()).distinct().toList())
                .forEach(t -> names.put(t.getId(), t.getFullName()));

        List<PeriodUnitResponse> units = new ArrayList<>();
        int missing = 0;
        int unconfirmed = 0;
        for (ReadingService.RequiredUnit unit : required) {
            List<PeriodMeterResponse> unitMeters = new ArrayList<>();
            for (Meter meter : unit.meters()) {
                MeterReading reading = byMeter.get(meter.getId());
                // Lần đọc của khách trước (phòng đổi khách trong kỳ) coi như chưa đọc.
                if (reading == null || ReadingService.isStale(unit, reading)) {
                    missing++;
                } else if (reading.isAnomaly() && !reading.isAnomalyConfirmed()) {
                    unconfirmed++;
                }
                unitMeters.add(readingService.view(period, unit, meter, reading));
            }
            units.add(new PeriodUnitResponse(unit.unit().id(), unit.unit().code(), unit.contract().getId(),
                    names.get(unit.contract().getTenantId()), unitMeters));
        }
        return new PeriodDetailResponse(PeriodResponse.of(period), units, missing, unconfirmed);
    }

    /** Thêm kỳ {@code OPEN}, flush (phiên bản 0), phát sự kiện. */
    private BillingPeriod create(UUID propertyId, YearMonth month) {
        BillingPeriod period = BillingPeriod.open(propertyId, month, readingDate(propertyId, month));
        try {
            periods.saveAndFlush(period);
        } catch (DataIntegrityViolationException e) {
            if (Constraints.is(e, "billing_period_month_uq")) {
                throw exists(month);
            }
            throw e;
        }
        events.publish(period);
        return period;
    }

    private LocalDate readingDate(UUID propertyId, YearMonth month) {
        int day = settings.findById(propertyId).map(PropertySettings::getReadingDay)
                .orElse(PropertySettings.DEFAULT_READING_DAY);
        return month.atDay(day);
    }

    private void requireProperty(UUID propertyId) {
        if (!properties.exists(propertyId)) {
            throw new DomainException(HttpStatus.NOT_FOUND, "PROPERTY_NOT_FOUND",
                    "Chưa có cơ sở này trong dữ liệu Cho thuê");
        }
    }

    private static DomainException exists(YearMonth month) {
        return new DomainException(HttpStatus.CONFLICT, PERIOD_EXISTS, "Kỳ " + month.format(MONTH) + " đã mở");
    }
}
