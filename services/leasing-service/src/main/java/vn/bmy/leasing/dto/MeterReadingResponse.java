package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.ReadingKind;

/** Một lần đọc. {@code photoFileId} là tệp ảnh đã tải xong (tải xuống qua {@code /v1/files/{id}/download-url}), hoặc null. */
public record MeterReadingResponse(UUID id, UUID meterId, ReadingKind kind, LocalDate readingDate, long value,
                                   UUID photoFileId) {

    public static MeterReadingResponse of(MeterReading reading) {
        return new MeterReadingResponse(reading.getId(), reading.getMeterId(), reading.getKind(),
                reading.getReadingDate(), reading.getValue(), reading.getPhotoFileId());
    }
}
