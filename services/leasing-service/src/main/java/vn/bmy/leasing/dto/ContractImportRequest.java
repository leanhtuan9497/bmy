package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import vn.bmy.leasing.dto.MoveInReadingsRequest.Item;
import vn.bmy.leasing.entity.ResidenceStatus;

/**
 * Thân nhập một hợp đồng đang chạy (8.1b; kế hoạch 2e, việc 2). Phòng, khách, người ở cùng, lịch, ghi đè phí kiểm như
 * tạo hợp đồng nháp. {@code rentPeriods}: giai đoạn đầu bắt đầu đúng {@code startDate}. {@code openingReadings}: một
 * lần đọc cho mỗi đồng hồ đang dùng của phòng. {@code feesChargedThrough} (dạng {@code yyyy-MM}) bỏ trống thì lấy mặc
 * định (Q-33). {@code residence} bỏ trống: chưa đăng ký tạm trú.
 */
public record ContractImportRequest(
        @NotNull(message = "Thiếu phòng") UUID unitId,
        @NotNull(message = "Thiếu khách đứng tên") UUID tenantId,
        @NotNull(message = "Thiếu ngày bắt đầu") LocalDate startDate,
        LocalDate endDate,
        @NotEmpty(message = "Thiếu giá thuê") @Size(max = 50, message = "Tối đa 50 giai đoạn giá")
        List<@Valid @NotNull(message = "Giai đoạn giá không được rỗng") RentPeriod> rentPeriods,
        @Size(max = 20, message = "Tối đa 20 người ở cùng")
        List<@Valid @NotNull(message = "Người ở cùng không được rỗng") OccupantRequest> occupants,
        @Valid Residence residence,
        @Valid ScheduleRequest schedule,
        @Size(max = 50, message = "Tối đa 50 ghi đè phí")
        List<@Valid @NotNull(message = "Ghi đè phí không được rỗng") FeeOverrideRequest> feeOverrides,
        @NotNull(message = "Thiếu trạng thái mở đầu") @Valid OpeningBalanceRequest openingBalance,
        @Size(max = 20, message = "Tối đa 20 lần đọc mở đầu")
        List<@Valid @NotNull(message = "Lần đọc không được rỗng") Item> openingReadings,
        YearMonth feesChargedThrough) {

    /** Một giai đoạn giá: giá {@code rentVnd} mỗi tháng từ {@code effectiveFrom}. */
    public record RentPeriod(
            @NotNull(message = "Thiếu ngày áp dụng") LocalDate effectiveFrom,
            @NotNull(message = "Thiếu giá thuê") @Positive(message = "Giá thuê phải lớn hơn 0") Long rentVnd) {
    }

    /** Tình trạng tạm trú lúc nhập (Q-50). */
    public record Residence(
            @NotNull(message = "Thiếu tình trạng tạm trú") ResidenceStatus status,
            LocalDate registeredOn) {
    }

    public List<OccupantRequest> occupantsOrEmpty() {
        return occupants == null ? List.of() : occupants;
    }

    public List<FeeOverrideRequest> feeOverridesOrEmpty() {
        return feeOverrides == null ? List.of() : feeOverrides;
    }

    public List<MoveInReadingsRequest.Item> openingReadingsOrEmpty() {
        return openingReadings == null ? List.of() : openingReadings;
    }
}
