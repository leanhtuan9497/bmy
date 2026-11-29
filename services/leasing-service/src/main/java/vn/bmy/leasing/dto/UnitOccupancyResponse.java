package vn.bmy.leasing.dto;

import java.util.List;
import java.util.UUID;

/** Lịch của một phòng trong khoảng hỏi (màn Lịch phòng); phòng không có dòng nào vẫn có mặt, {@code occupancy} rỗng. */
public record UnitOccupancyResponse(UUID unitId, String code, String name, List<OccupancyEntryResponse> occupancy) {
}
