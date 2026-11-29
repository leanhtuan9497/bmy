package vn.bmy.leasing.dto;

import java.util.UUID;

import vn.bmy.leasing.entity.Tenant;

public record TenantSummaryResponse(UUID id, String fullName, String phone, int idPhotoCount) {

    /** {@code idPhotoCount}: số ảnh giấy tờ ATTACHED. */
    public static TenantSummaryResponse of(Tenant t, long idPhotoCount) {
        return new TenantSummaryResponse(t.getId(), t.getFullName(), t.getPhone(), (int) idPhotoCount);
    }
}
