package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.StoredFile;
import vn.bmy.leasing.entity.Tenant;

public record TenantResponse(UUID id, String fullName, String phone, String email, String idNumber,
        LocalDate dateOfBirth, String nationality, List<IdPhoto> idPhotos, Long version) {

    public record IdPhoto(UUID fileId, long sizeBytes, String contentType) {
    }

    /** {@code idPhotos}: các ảnh ATTACHED của khách (ảnh chờ tải xong không tính). */
    public static TenantResponse of(Tenant t, List<StoredFile> idPhotos) {
        return new TenantResponse(t.getId(), t.getFullName(), t.getPhone(), t.getEmail(), t.getIdNumber(),
                t.getDateOfBirth(), t.getNationality(),
                idPhotos.stream().map(f -> new IdPhoto(f.getId(), f.getSizeBytes(), f.getContentType())).toList(),
                t.getVersion());
    }
}
