package vn.bmy.leasing.entity;

/**
 * Loại khoản phát sinh (Q-21, Q-34). {@code ONE_OFF}: khoản thu hay giảm trừ một lần; {@code DEPOSIT_TOPUP}: cọc bổ
 * sung, luôn dương, Tài chính ghi vào cọc đang giữ chứ không vào doanh thu; {@code ADJUSTMENT}: điều chỉnh, dương hay
 * âm.
 */
public enum OneOffKind {
    ONE_OFF,
    DEPOSIT_TOPUP,
    ADJUSTMENT
}
