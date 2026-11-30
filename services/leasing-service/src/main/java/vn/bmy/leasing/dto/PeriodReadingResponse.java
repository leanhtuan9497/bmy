package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.MeterReading;

/**
 * Lần đọc của một kỳ. {@code usage} null khi chưa có mốc trước. {@code oldFinalValue}, {@code newStartValue} chỉ có
 * khi thay đồng hồ ({@code replaced}).
 */
public record PeriodReadingResponse(UUID id, long value, LocalDate readingDate, Long usage, boolean anomaly,
                                    boolean anomalyConfirmed, boolean replaced, Long oldFinalValue, Long newStartValue,
                                    boolean hasPhoto, long version) {

    public static PeriodReadingResponse of(MeterReading reading) {
        return new PeriodReadingResponse(reading.getId(), reading.getValue(), reading.getReadingDate(),
                reading.getUsage(), reading.isAnomaly(), reading.isAnomalyConfirmed(), reading.isReplaced(),
                reading.getOldFinalValue(), reading.getNewStartValue(), reading.getPhotoFileId() != null,
                reading.getVersion());
    }
}
