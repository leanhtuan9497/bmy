package vn.bmy.leasing.service;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.dto.PeriodResponse;
import vn.bmy.leasing.dto.PeriodSummaryResponse;
import vn.bmy.leasing.dto.PeriodSummaryResponse.ReadingProgress;
import vn.bmy.leasing.dto.PeriodSummaryResponse.TypeTotal;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.PeriodStatus;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.PeriodSummaryRepository;

/**
 * Tóm tắt một kỳ cho màn Chốt kỳ (Q-05), chỉ đọc. Kỳ đang mở: tiến độ tính từ các phòng phải đọc hiện tại
 * ({@link ReadingService#requiredUnits}); kỳ đã chốt: từ các lần đọc đã lưu (người ở hiện tại có thể đã khác lúc
 * chốt). Các tổng bản tính và theo loại dòng cộng bằng SQL.
 */
@Service
public class PeriodSummaryService {

    /** Thứ tự cố định của các loại dòng trong {@code byType}. */
    private static final List<String> TYPE_ORDER = List.of("RENT", "ELECTRICITY", "WATER", "FIXED_FEE",
            "PER_HEAD_FEE", "ONE_OFF", "DEPOSIT_TOPUP", "ADJUSTMENT");

    private final BillingPeriodRepository periods;
    private final MeterReadingRepository readings;
    private final ReadingService readingService;
    private final PeriodSummaryRepository summary;

    public PeriodSummaryService(BillingPeriodRepository periods, MeterReadingRepository readings,
            ReadingService readingService, PeriodSummaryRepository summary) {
        this.periods = periods;
        this.readings = readings;
        this.readingService = readingService;
        this.summary = summary;
    }

    /** Kỳ không có: 404 {@code PERIOD_NOT_FOUND}. {@code skipped} luôn rỗng (không lưu sau khi chốt). */
    @Transactional(readOnly = true)
    public PeriodSummaryResponse summarize(UUID periodId) {
        BillingPeriod period = periods.findById(periodId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "PERIOD_NOT_FOUND", "Không tìm thấy kỳ"));
        ReadingProgress progress = period.getStatus() == PeriodStatus.CLOSED
                ? summary.storedReadingProgress(periodId)
                : openProgress(period);
        List<TypeTotal> byType = summary.totalsByType(periodId).stream()
                .sorted(Comparator.comparingInt(t -> rank(t.type()))).toList();
        return new PeriodSummaryResponse(PeriodResponse.of(period), progress, summary.receivableTotals(periodId),
                byType, List.of());
    }

    private ReadingProgress openProgress(BillingPeriod period) {
        Map<UUID, ReadingService.RequiredUnit> required = new HashMap<>();
        for (ReadingService.RequiredUnit unit : readingService.requiredUnits(period)) {
            unit.meters().forEach((Meter m) -> required.put(m.getId(), unit));
        }
        int entered = 0;
        int unconfirmed = 0;
        for (MeterReading reading : readings.findByPeriodId(period.getId())) {
            ReadingService.RequiredUnit unit = required.get(reading.getMeterId());
            // Đồng hồ không phải đọc, hay lần đọc của khách trước (phòng đổi khách trong kỳ): không tính là đã đọc.
            if (unit == null || ReadingService.isStale(unit, reading)) {
                continue;
            }
            entered++;
            if (reading.isAnomaly() && !reading.isAnomalyConfirmed()) {
                unconfirmed++;
            }
        }
        return new ReadingProgress(required.size(), entered, unconfirmed);
    }

    private static int rank(String type) {
        int index = TYPE_ORDER.indexOf(type);
        return index < 0 ? TYPE_ORDER.size() : index;
    }
}
