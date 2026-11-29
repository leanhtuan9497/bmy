package vn.bmy.leasing.dto;

import java.net.URI;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import vn.bmy.common.files.PresignedUpload;

/** Đường tải lên đã ký: giao diện {@code PUT} tới {@code url} với các {@code headers} (trừ {@code content-length}). */
public record UploadTicketResponse(UUID fileId, URI url, Map<String, String> headers, Instant expiresAt) {

    public static UploadTicketResponse of(UUID fileId, PresignedUpload upload) {
        return new UploadTicketResponse(fileId, upload.url(), upload.headers(), upload.expiresAt());
    }
}
