package vn.bmy.leasing.entity;

import static vn.bmy.leasing.entity.RentTiming.PREPAID;
import static vn.bmy.leasing.entity.ScheduleKind.FIXED_DAY;

import java.time.LocalDate;

/**
 * Lịch đóng tiền của cơ sở (mặc định) hoặc của hợp đồng (Q-01, Q-02).
 *
 * @param kind     kiểu lịch
 * @param dueDay   ngày đóng 1–28, hoặc 0 = ngày cuối tháng; chỉ dùng với {@link ScheduleKind#FIXED_DAY},
 *                 với {@link ScheduleKind#START_DAY} phải là {@code null}
 * @param timing   trả trước hay trả sau
 * @param issueDay ngày phát hành trong tháng, 1–28, cho cả hai kiểu lịch
 */
public record PaymentSchedule(ScheduleKind kind, Integer dueDay, RentTiming timing, int issueDay) {

    /** Mặc định của cơ sở: ngày cố định, ngày 5, trả trước, phát hành ngày 26 (Q-01). */
    public static final PaymentSchedule DEFAULT = new PaymentSchedule(FIXED_DAY, 5, PREPAID, 26);

    /** Giá trị của {@code dueDay} nghĩa là "ngày cuối tháng". */
    public static final int END_OF_MONTH = 0;

    public PaymentSchedule {
        if (kind == null) {
            throw new IllegalArgumentException("Thiếu kiểu lịch");
        }
        if (timing == null) {
            throw new IllegalArgumentException("Thiếu kiểu trả trước/trả sau");
        }
        switch (kind) {
            case FIXED_DAY -> {
                if (dueDay == null || dueDay < 0 || dueDay > 28) {
                    throw new IllegalArgumentException("Ngày đóng phải từ 1 đến 28, hoặc 0 (cuối tháng): " + dueDay);
                }
            }
            case START_DAY -> {
                if (dueDay != null) {
                    throw new IllegalArgumentException("Lịch theo ngày bắt đầu không có ngày đóng riêng");
                }
            }
        }
        if (issueDay < 1 || issueDay > 28) {
            throw new IllegalArgumentException("Ngày phát hành phải từ 1 đến 28: " + issueDay);
        }
    }

    /**
     * Ngày phát hành đề xuất khi chọn kiểu theo ngày bắt đầu (Q-02): ngày bắt đầu − 9, nhỏ hơn 1 thì cộng 28;
     * ngày bắt đầu 29–31 tính như 28.
     */
    public static int suggestedIssueDay(LocalDate startDate) {
        int day = Math.min(startDate.getDayOfMonth(), 28) - 9;
        return day < 1 ? day + 28 : day;
    }
}
