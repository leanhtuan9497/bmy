package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.MeterType;

/** Một lần đọc nhận phòng của hợp đồng ({@code GET /v1/contracts/{id}/move-in-readings}). */
public record MoveInReadingResponse(UUID id, UUID meterId, MeterType type, long value, LocalDate readingDate,
                                    boolean hasPhoto, long version) {

    public static MoveInReadingResponse of(Meter meter, MeterReading reading) {
        return new MoveInReadingResponse(reading.getId(), reading.getMeterId(), meter.getType(), reading.getValue(),
                reading.getReadingDate(), reading.getPhotoFileId() != null, reading.getVersion());
    }
}
