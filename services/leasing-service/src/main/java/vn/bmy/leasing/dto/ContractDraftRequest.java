package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import jakarta.validation.groups.Default;

/**
 * Thân tạo và sửa hợp đồng nháp. {@code depositVnd} bỏ trống: bằng {@code rentVnd} (7.2). {@code schedule} bỏ trống:
 * chép lịch mặc định của cơ sở. {@code endDate} bỏ trống: không thời hạn. {@code version} chỉ bắt buộc khi sửa
 * (nhóm {@link OnUpdate}).
 */
public record ContractDraftRequest(
        @NotNull(message = "Thiếu phòng") UUID unitId,
        @NotNull(message = "Thiếu khách đứng tên") UUID tenantId,
        @NotNull(message = "Thiếu ngày bắt đầu") LocalDate startDate,
        LocalDate endDate,
        @NotNull(message = "Thiếu giá thuê") @Positive(message = "Giá thuê phải lớn hơn 0") Long rentVnd,
        @PositiveOrZero(message = "Tiền cọc không được âm") Long depositVnd,
        @Size(max = 20, message = "Tối đa 20 người ở cùng")
        List<@Valid @NotNull(message = "Người ở cùng không được rỗng") OccupantRequest> occupants,
        @Valid ScheduleRequest schedule,
        @Size(max = 50, message = "Tối đa 50 ghi đè phí")
        List<@Valid @NotNull(message = "Ghi đè phí không được rỗng") FeeOverrideRequest> feeOverrides,
        @NotNull(groups = OnUpdate.class, message = "Thiếu số phiên bản") Long version) {

    /** Nhóm kiểm khi sửa; gồm cả nhóm mặc định. */
    public interface OnUpdate extends Default {
    }

    public List<OccupantRequest> occupantsOrEmpty() {
        return occupants == null ? List.of() : occupants;
    }

    public List<FeeOverrideRequest> feeOverridesOrEmpty() {
        return feeOverrides == null ? List.of() : feeOverrides;
    }
}
