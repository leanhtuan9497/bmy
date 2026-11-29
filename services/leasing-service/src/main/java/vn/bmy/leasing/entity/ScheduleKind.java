package vn.bmy.leasing.entity;

/**
 * Kiểu lịch đóng tiền (Q-01): gộp "kiểu ngày đóng" và "tháng tiền thuê" thành một lựa chọn.
 */
public enum ScheduleKind {
    /** Hạn đóng một ngày cố định trong tháng (1–28 hoặc cuối tháng); tháng tiền thuê là tháng dương lịch. */
    FIXED_DAY,
    /** Hạn đóng là ngày bắt đầu hợp đồng hằng tháng; tháng tiền thuê tính từ ngày bắt đầu (Q-03). */
    START_DAY
}
