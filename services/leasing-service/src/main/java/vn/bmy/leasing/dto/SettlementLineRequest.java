package vn.bmy.leasing.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;

/**
 * Thân thêm và sửa dòng nhập tay của quyết toán. {@code version} chỉ bắt buộc khi sửa (nhóm {@link OnUpdate}).
 * {@code type} là chuỗi ({@code DAMAGE}, {@code REFUND}, {@code PENALTY}, {@code ADJUSTMENT}); loại lạ, dấu số tiền
 * sai với loại, thiếu lý do và hạng mục không thuộc hợp đồng kiểm ở {@code SettlementService} (400
 * {@code SETTLEMENT_LINE_INVALID}).
 */
public record SettlementLineRequest(
        @NotNull(message = "Thiếu loại dòng")
        String type,
        @NotNull(message = "Diễn giải không được để trống")
        @Pattern(regexp = "^\\s*\\S(?:[\\s\\S]{0,198}\\S)?\\s*$", message = "Diễn giải phải từ 1 đến 200 ký tự")
        String description,
        @NotNull(message = "Thiếu số tiền")
        Long amountVnd,
        @Size(max = 500, message = "Lý do tối đa 500 ký tự")
        String reason,
        UUID handoverItemId,
        @NotNull(groups = OnUpdate.class, message = "Thiếu số phiên bản")
        Long version) {

    /** Nhóm kiểm khi sửa; gồm cả nhóm mặc định. */
    public interface OnUpdate extends Default {
    }
}
