package vn.bmy.leasing.dto;

import java.time.Instant;
import java.util.UUID;

import vn.bmy.leasing.entity.StoredFile;

/** Một tệp đã tải xong của hợp đồng. {@code attachedBy} là người xin đường tải lên (cột {@code created_by}). */
public record AttachmentResponse(UUID fileId, String label, String contentType, long sizeBytes, Instant attachedAt,
                                 String attachedBy) {

    public static AttachmentResponse of(StoredFile file) {
        return new AttachmentResponse(file.getId(), file.getLabel(), file.getContentType(), file.getSizeBytes(),
                file.getAttachedAt(), file.getCreatedBy());
    }
}
