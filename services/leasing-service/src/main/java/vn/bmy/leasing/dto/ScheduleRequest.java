package vn.bmy.leasing.dto;

import java.time.LocalDate;

import org.springframework.http.HttpStatus;

import jakarta.validation.constraints.NotNull;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.RentTiming;
import vn.bmy.leasing.entity.ScheduleKind;

/**
 * Lịch đóng tiền riêng của một hợp đồng. Khác {@link PaymentScheduleRequest} (cài đặt cơ sở) ở chỗ
 * {@code issueDay} bỏ trống được với {@code START_DAY}: khi đó lấy ngày phát hành đề xuất theo ngày bắt đầu
 * ({@link PaymentSchedule#suggestedIssueDay}, Q-02). Tổ hợp sai: 400 {@code SCHEDULE_INVALID}.
 */
public record ScheduleRequest(
        @NotNull(message = "Thiếu kiểu lịch") ScheduleKind kind,
        Integer dueDay,
        @NotNull(message = "Thiếu kiểu trả trước hoặc trả sau") RentTiming timing,
        Integer issueDay) {

    public PaymentSchedule toSchedule(LocalDate startDate) {
        Integer issue = issueDay;
        if (issue == null) {
            if (kind != ScheduleKind.START_DAY) {
                throw new DomainException(HttpStatus.BAD_REQUEST, PaymentScheduleRequest.SCHEDULE_INVALID,
                        "Thiếu ngày phát hành (1 đến 28); chỉ lịch theo ngày bắt đầu mới được để trống");
            }
            issue = PaymentSchedule.suggestedIssueDay(startDate);
        }
        return new PaymentScheduleRequest(kind, dueDay, timing, issue).toSchedule();
    }
}
