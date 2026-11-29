package vn.bmy.leasing.dto;

import java.util.UUID;

import vn.bmy.leasing.entity.StoredFile;

/** Kết quả báo tải xong. */
public record FileResponse(UUID fileId, long sizeBytes, String contentType) {

    public static FileResponse of(StoredFile file) {
        return new FileResponse(file.getId(), file.getSizeBytes(), file.getContentType());
    }
}
