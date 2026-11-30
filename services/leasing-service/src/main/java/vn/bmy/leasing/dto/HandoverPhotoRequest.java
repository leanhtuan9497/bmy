package vn.bmy.leasing.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Xin đường tải lên cho một ảnh của biên bản bàn giao: khu vực chụp (1 đến 100 ký tự), kiểu và kích thước tệp. */
public record HandoverPhotoRequest(
        @NotBlank(message = "Thiếu khu vực")
        @Size(max = 100, message = "Khu vực tối đa 100 ký tự")
        String area,
        @NotBlank(message = "Thiếu kiểu tệp")
        String contentType,
        @NotNull(message = "Thiếu kích thước tệp")
        Long sizeBytes) {
}
