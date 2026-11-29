package vn.bmy.events.leasing;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Hợp đồng được tạo hoặc đổi trạng thái hay nội dung. {@code status}: DRAFT, ACTIVE, NOTICE_GIVEN,
 * DEPOSIT_PENDING, ENDED hoặc CANCELLED. {@code endDate} và {@code moveOutDate} có thể {@code null}.
 * Chỉ mang dữ liệu bên nhận cần; không thêm trường cá nhân (giấy tờ, ngày sinh...) vào đây.
 */
public record ContractUpserted(UUID contractId, UUID unitId, UUID propertyId, UUID ownerId, String status,
                               LocalDate startDate, LocalDate endDate, LocalDate moveOutDate, Tenant tenant,
                               int occupantCount, Residence residence) {
    /** Người thuê đứng tên hợp đồng. */
    public record Tenant(UUID tenantId, String fullName, String phone, String email) {
    }

    /** Tình trạng đăng ký tạm trú. {@code status}: NOT_REGISTERED hoặc REGISTERED. */
    public record Residence(String status, LocalDate registeredOn) {
    }
}
