package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** Xin đường tải lên một tệp của hợp đồng (Q-49): loại tệp, kiểu nội dung, kích thước (byte). */
public record AttachmentRequest(
        @NotBlank(message = "Thiếu loại tệp")
        @Pattern(regexp = "SIGNED_CONTRACT|APPENDIX|OTHER",
                message = "Loại tệp phải là SIGNED_CONTRACT, APPENDIX hoặc OTHER")
        String label,
        @NotBlank(message = "Thiếu kiểu tệp")
        String contentType,
        @NotNull(message = "Thiếu kích thước tệp")
        Long sizeBytes) {
}
