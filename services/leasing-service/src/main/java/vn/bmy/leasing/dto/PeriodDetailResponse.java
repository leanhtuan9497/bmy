package vn.bmy.leasing.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * Một kỳ (mọi trường của {@link PeriodResponse}, trải phẳng) cùng các phòng phải đọc (Q-22). {@code missingReadings}:
 * số đồng hồ phải đọc chưa có chỉ số; {@code unconfirmedAnomalies}: số lần đọc bất thường chưa xác nhận (Q-19).
 */
public record PeriodDetailResponse(@JsonUnwrapped PeriodResponse period, List<PeriodUnitResponse> units,
                                   int missingReadings, int unconfirmedAnomalies) {
}
