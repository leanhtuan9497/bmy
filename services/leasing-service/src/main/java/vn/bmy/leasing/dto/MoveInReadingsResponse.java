package vn.bmy.leasing.dto;

import java.util.List;

/** Bộ lần đọc nhận phòng sau khi lưu; {@code version} là phiên bản hợp đồng (không đổi khi lưu lần đọc). */
public record MoveInReadingsResponse(long version, List<MeterReadingResponse> readings) {
}
