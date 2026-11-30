package vn.bmy.leasing.dto;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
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
        @Min(value = -MAX_AMOUNT_VND, message = "Số tiền vượt giới hạn (±1.000.000.000.000 đồng)")
        @Max(value = MAX_AMOUNT_VND, message = "Số tiền vượt giới hạn (±1.000.000.000.000 đồng)")
        Long amountVnd,
        @Size(max = 500, message = "Lý do tối đa 500 ký tự")
        String reason,
        UUID handoverItemId,
        @NotNull(groups = OnUpdate.class, message = "Thiếu số phiên bản")
        Long version) {

    /** Giới hạn tuyệt đối của số tiền một dòng (một nghìn tỷ đồng): tổng quyết toán không thể tràn {@code long}. */
    public static final long MAX_AMOUNT_VND = 1_000_000_000_000L;

    /** Nhóm kiểm khi sửa; gồm cả nhóm mặc định. */
    public interface OnUpdate extends Default {
    }
}
