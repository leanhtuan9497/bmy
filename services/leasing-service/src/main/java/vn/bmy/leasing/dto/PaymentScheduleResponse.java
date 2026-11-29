package vn.bmy.leasing.dto;

import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.RentTiming;
import vn.bmy.leasing.entity.ScheduleKind;

/** Lịch đóng tiền trong phản hồi. {@code dueDay}: 0 là cuối tháng; null với {@code START_DAY}. */
public record PaymentScheduleResponse(ScheduleKind kind, Integer dueDay, RentTiming timing, int issueDay) {

    public static PaymentScheduleResponse of(PaymentSchedule schedule) {
        return new PaymentScheduleResponse(schedule.kind(), schedule.dueDay(), schedule.timing(),
                schedule.issueDay());
    }
}
