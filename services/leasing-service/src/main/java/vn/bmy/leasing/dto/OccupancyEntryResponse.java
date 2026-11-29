package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Một dòng lịch chiếm chỗ. {@code from}, {@code to} là ngày bao gồm cả hai đầu; {@code to} null là không thời hạn.
 * {@code tenantName} là họ tên khách đứng tên, không kèm liên hệ hay giấy tờ.
 */
public record OccupancyEntryResponse(String sourceType, UUID contractId, LocalDate from, LocalDate to,
                                     String tenantName, String status) {
}
