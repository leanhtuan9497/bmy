package vn.bmy.leasing.entity;

/**
 * Loại lần đọc đồng hồ: lúc nhận phòng của một hợp đồng (Q-55), lúc trả phòng (do biên bản trả phòng ghi; quyết toán
 * tính đoạn cuối từ đó), hoặc của một kỳ tính phí.
 */
public enum ReadingKind {
    MOVE_IN,
    MOVE_OUT,
    PERIOD
}
