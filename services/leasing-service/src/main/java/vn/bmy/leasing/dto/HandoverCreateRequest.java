package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import vn.bmy.leasing.entity.HandoverKind;

/**
 * Thân lập biên bản bàn giao; {@code performedOn} bỏ trống là hôm nay. {@code notes} tùy chọn; bắt buộc với biên bản
 * nhận phòng bổ sung của hợp đồng nhập (kế hoạch 2e, việc 3; Q-33).
 */
public record HandoverCreateRequest(
        @NotNull(message = "Thiếu loại biên bản") HandoverKind kind,
        LocalDate performedOn,
        @Size(max = 2000, message = "Ghi chú tối đa 2000 ký tự") String notes) {
}
