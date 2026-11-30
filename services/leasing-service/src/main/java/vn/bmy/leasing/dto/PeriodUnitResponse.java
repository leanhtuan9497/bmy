package vn.bmy.leasing.dto;

import java.util.List;
import java.util.UUID;

/** Một phòng phải đọc trong kỳ: hợp đồng đang ở, họ tên khách đứng tên, từng đồng hồ đang dùng. */
public record PeriodUnitResponse(UUID unitId, String unitCode, UUID contractId, String tenantName,
                                 List<PeriodMeterResponse> meters) {
}
