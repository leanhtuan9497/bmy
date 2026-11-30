package vn.bmy.leasing.dto;

import java.util.List;
import java.util.UUID;

/**
 * So sánh biên bản chính nhận phòng với trả phòng theo (khu vực, tên hạng mục), không phân biệt hoa thường. Thiếu một
 * bên thì {@code checkInId} hoặc {@code checkOutId} là {@code null} và mọi hạng mục chỉ có một bên.
 */
public record HandoverCompareResponse(UUID contractId, UUID checkInId, UUID checkOutId, List<Line> items) {

    /** Số lượng và tình trạng của hạng mục ở một biên bản. */
    public record Side(int quantity, String condition) {
    }

    /**
     * {@code presence}: {@code BOTH}, {@code CHECK_IN_ONLY} hoặc {@code CHECK_OUT_ONLY}. {@code changed} chỉ đúng khi
     * có cả hai bên và số lượng hay tình trạng khác nhau.
     */
    public record Line(String area, String name, Side checkIn, Side checkOut, String presence, boolean changed) {
    }
}
