package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Xin đường tải mẫu hợp đồng lên (kế hoạch 2e, việc 6): tên tệp gốc (đuôi {@code .docx}, không có dấu gạch chéo hay ký
 * tự điều khiển, tối đa 200 ký tự), kiểu nội dung và kích thước. Kiểu và kích thước kiểm ở {@code UploadPolicy}.
 */
public record ContractTemplateUploadRequest(
        @NotBlank(message = "Thiếu tên tệp")
        @Size(max = 200, message = "Tên tệp tối đa 200 ký tự")
        @Pattern(regexp = "(?i)[^/\\\\\\p{Cntrl}]*[^/\\\\\\p{Cntrl}\\s][^/\\\\\\p{Cntrl}]*\\.docx",
                message = "Tên tệp phải có đuôi .docx, không có dấu gạch chéo hay ký tự điều khiển")
        String fileName,
        @NotBlank(message = "Thiếu kiểu tệp")
        String contentType,
        @NotNull(message = "Thiếu kích thước tệp")
        Long sizeBytes) {
}
