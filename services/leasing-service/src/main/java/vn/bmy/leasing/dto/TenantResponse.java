package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.Tenant;

public record TenantResponse(UUID id, String fullName, String phone, String email, String idNumber,
        LocalDate dateOfBirth, String nationality, List<IdPhoto> idPhotos, Long version) {

    public record IdPhoto(UUID fileId, long sizeBytes, String contentType) {
    }

    /** Ảnh giấy tờ chưa có (việc 5 nối thật): luôn rỗng. */
    public static TenantResponse of(Tenant t) {
        return new TenantResponse(t.getId(), t.getFullName(), t.getPhone(), t.getEmail(), t.getIdNumber(),
                t.getDateOfBirth(), t.getNationality(), List.of(), t.getVersion());
    }
}
