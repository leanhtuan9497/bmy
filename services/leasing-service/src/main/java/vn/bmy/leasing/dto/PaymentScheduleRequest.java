package vn.bmy.leasing.dto;

import org.springframework.http.HttpStatus;

import jakarta.validation.constraints.NotNull;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.RentTiming;
import vn.bmy.leasing.entity.ScheduleKind;

/**
 * Lịch đóng tiền trong thân yêu cầu (cài đặt cơ sở; việc 7 dùng lại cho hợp đồng). Tổ hợp sai không phải lỗi dạng
 * dữ liệu mà lỗi nghiệp vụ: {@link #toSchedule()} trả 400 {@code SCHEDULE_INVALID}.
 */
public record PaymentScheduleRequest(
        @NotNull(message = "Thiếu kiểu lịch") ScheduleKind kind,
        Integer dueDay,
        @NotNull(message = "Thiếu kiểu trả trước hoặc trả sau") RentTiming timing,
        @NotNull(message = "Thiếu ngày phát hành") Integer issueDay) {

    public static final String SCHEDULE_INVALID = "SCHEDULE_INVALID";

    private static final String ALLOWED = "Hai kiểu: FIXED_DAY (ngày đóng 1 đến 28, hoặc 0 là cuối tháng) và START_DAY "
            + "(không có ngày đóng); mỗi kiểu với PREPAID hoặc POSTPAID; ngày phát hành 1 đến 28.";

    public PaymentSchedule toSchedule() {
        try {
            return new PaymentSchedule(kind, dueDay, timing, issueDay);
        } catch (IllegalArgumentException e) {
            throw new DomainException(HttpStatus.BAD_REQUEST, SCHEDULE_INVALID, e.getMessage() + ". " + ALLOWED);
        }
    }
}
