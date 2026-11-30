package vn.bmy.leasing.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;

import vn.bmy.leasing.entity.OneOffKind;

/**
 * Thân thêm và sửa khoản phát sinh. {@code version} chỉ bắt buộc khi sửa (nhóm {@link OnUpdate}). {@code periodId}
 * chỉ dùng khi thêm (Q-21): bỏ trống là kỳ đang mở mới nhất; có thì là kỳ đó, kể cả kỳ đã chốt; khi sửa bị bỏ qua (kỳ
 * của khoản cố định). Các quy tắc về dấu của số tiền và lý do kiểm ở {@code OneOffChargeService}.
 */
public record OneOffChargeRequest(
        @NotNull(message = "Thiếu loại khoản")
        OneOffKind kind,
        @NotNull(message = "Diễn giải không được để trống")
        @Pattern(regexp = "^\\s*\\S(?:[\\s\\S]{0,198}\\S)?\\s*$", message = "Diễn giải phải từ 1 đến 200 ký tự")
        String description,
        @NotNull(message = "Thiếu số tiền")
        Long amountVnd,
        @Size(max = 500, message = "Lý do tối đa 500 ký tự")
        String reason,
        UUID ticketId,
        @NotNull(groups = OnUpdate.class, message = "Thiếu số phiên bản")
        Long version,
        UUID periodId) {

    /** Nhóm kiểm khi sửa; gồm cả nhóm mặc định. */
    public interface OnUpdate extends Default {
    }
}
