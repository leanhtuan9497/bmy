package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.MeterType;

/**
 * Một chỉ số đồng hồ của biên bản bàn giao: lần đọc nhận phòng (biên bản nhận phòng) hoặc trả phòng (biên bản trả
 * phòng). {@code id} dùng để xin hay tải ảnh đồng hồ ({@code /v1/meter-readings/{id}/photo}).
 */
public record HandoverReadingResponse(UUID id, UUID meterId, MeterType type, String label, long value,
        LocalDate readingDate, boolean replaced, Long oldFinalValue, Long newStartValue, UUID photoFileId) {

    public static HandoverReadingResponse of(Meter meter, MeterReading reading) {
        return new HandoverReadingResponse(reading.getId(), reading.getMeterId(), meter.getType(), meter.getLabel(),
                reading.getValue(), reading.getReadingDate(), reading.isReplaced(), reading.getOldFinalValue(),
                reading.getNewStartValue(), reading.getPhotoFileId());
    }
}
