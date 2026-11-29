package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Xin đường tải lên: kiểu nội dung và kích thước (byte) của tệp sẽ tải. Giới hạn kiểm ở {@code UploadPolicy}. */
public record UploadRequest(
        @NotBlank(message = "Thiếu kiểu tệp")
        String contentType,
        @NotNull(message = "Thiếu kích thước tệp")
        Long sizeBytes) {
}
