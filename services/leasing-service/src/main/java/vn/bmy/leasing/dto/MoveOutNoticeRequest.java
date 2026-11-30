package vn.bmy.leasing.dto;

import java.time.LocalDate;

import jakarta.validation.constraints.NotNull;

/**
 * Thân báo trả phòng và sửa báo trả (8.5 bước 1): ngày ra, ngày khách báo, số phiên bản (Q-41). {@code noticeGivenOn}
 * bỏ trống: báo mới thì lấy hôm nay, sửa thì giữ ngày đã lưu.
 */
public record MoveOutNoticeRequest(@NotNull(message = "Thiếu ngày ra") LocalDate moveOutDate, LocalDate noticeGivenOn,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
