package vn.bmy.leasing.dto;

import java.util.UUID;

import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterType;

/** Đồng hồ kèm lần đọc gần nhất ({@code latestReading} null nếu chưa có lần đọc nào). */
public record MeterResponse(UUID id, UUID unitId, MeterType type, String label, boolean active, long version,
                            MeterReadingResponse latestReading) {

    public static MeterResponse of(Meter meter, MeterReadingResponse latestReading) {
        return new MeterResponse(meter.getId(), meter.getUnitId(), meter.getType(), meter.getLabel(),
                meter.isActive(), meter.getVersion(), latestReading);
    }
}
