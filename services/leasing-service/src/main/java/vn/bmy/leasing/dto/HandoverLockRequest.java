package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Thân khóa biên bản. {@code lockNote} (ví dụ "khách không ký") phải không trống; việc 4 thêm cách khóa bằng chữ ký đã
 * tải. Trống không kiểm ở đây mà ở dịch vụ để trả {@code HANDOVER_LOCK_NOTE_REQUIRED}.
 */
public record HandoverLockRequest(
        @Size(max = 500, message = "Ghi chú khóa tối đa 500 ký tự") String lockNote,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
