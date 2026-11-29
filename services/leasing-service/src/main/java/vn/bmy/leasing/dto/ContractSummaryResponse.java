package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

import vn.bmy.leasing.entity.ContractStatus;

/**
 * Một dòng của danh sách hợp đồng. {@code unitCode}, {@code unitName} từ bản sao phòng (null nếu không có);
 * {@code rentVnd}: giá thuê áp dụng hôm nay, hoặc giá đầu nếu hợp đồng chưa bắt đầu.
 */
public record ContractSummaryResponse(UUID id, UUID unitId, String unitCode, String unitName, UUID propertyId,
        UUID tenantId, String tenantName, ContractStatus status, LocalDate startDate, LocalDate endDate, long rentVnd,
        long depositVnd, Long version) {
}
