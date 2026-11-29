package vn.bmy.leasing.dto;

import java.util.UUID;

import vn.bmy.leasing.entity.Tenant;

public record TenantSummaryResponse(UUID id, String fullName, String phone, int idPhotoCount) {

    /** Số ảnh giấy tờ chưa có (việc 5 nối thật): luôn 0. */
    public static TenantSummaryResponse of(Tenant t) {
        return new TenantSummaryResponse(t.getId(), t.getFullName(), t.getPhone(), 0);
    }
}
