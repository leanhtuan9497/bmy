package vn.bmy.leasing.dto;

import jakarta.validation.constraints.Size;

/** Thân của tính lại: lý do, bắt buộc khi bản tính đã phát hành (Q-30); cắt khoảng trắng hai đầu. */
public record RecalculateRequest(@Size(max = 500, message = "Lý do tối đa 500 ký tự") String reason) {
}
