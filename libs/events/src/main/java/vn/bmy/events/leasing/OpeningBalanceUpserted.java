package vn.bmy.events.leasing;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Số dư mở đầu của hợp đồng nhập từ bên ngoài (đang chạy trước khi dùng hệ thống) được nhập, sửa hoặc hủy (Q-32).
 * {@code depositHeldVnd}: cọc đang giữ; {@code openingDebtVnd}: nợ tồn đầu kỳ, kèm {@code debtDescription} (bắt buộc
 * khi nợ lớn hơn 0, còn lại có thể {@code null}); {@code rentPaidThrough}: tiền thuê đã đóng tới hết ngày này.
 * {@code status}: ACTIVE hoặc CANCELLED. Ngoài tên khách ({@code tenantName}), không mang dữ liệu cá nhân.
 */
public record OpeningBalanceUpserted(UUID contractId, UUID unitId, UUID propertyId, UUID ownerId,
                                     long depositHeldVnd, long openingDebtVnd, String debtDescription,
                                     LocalDate rentPaidThrough, String status, String tenantName) {
}
