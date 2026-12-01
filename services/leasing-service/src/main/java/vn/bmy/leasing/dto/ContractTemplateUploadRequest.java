package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Xin đường tải mẫu hợp đồng lên (kế hoạch 2e, việc 6): tên tệp gốc (đuôi {@code .docx}, tối đa 200 ký tự; không có
 * dấu gạch chéo, ký tự điều khiển C0/C1, ký tự định dạng ẩn như điều hướng hai chiều U+202E, U+2066–U+2069, U+200E,
 * U+200F, hay ngắt dòng/đoạn Unicode), kiểu nội dung và kích thước. Kiểu và kích thước kiểm ở {@code UploadPolicy}.
 */
public record ContractTemplateUploadRequest(
        @NotBlank(message = "Thiếu tên tệp")
        @Size(max = 200, message = "Tên tệp tối đa 200 ký tự")
        @Pattern(regexp = "(?i)[^/\\\\\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]*[^/\\\\\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}\\s]"
                + "[^/\\\\\\p{Cc}\\p{Cf}\\p{Zl}\\p{Zp}]*\\.docx",
                message = "Tên tệp phải có đuôi .docx, không có dấu gạch chéo, ký tự điều khiển hay ký tự định dạng ẩn")
        String fileName,
        @NotBlank(message = "Thiếu kiểu tệp")
        String contentType,
        @NotNull(message = "Thiếu kích thước tệp")
        Long sizeBytes) {
}
