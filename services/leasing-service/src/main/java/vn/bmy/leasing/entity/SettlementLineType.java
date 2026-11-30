package vn.bmy.leasing.entity;

/**
 * Loại dòng nhập tay của quyết toán (Q-24, Q-34). Dấu số tiền: {@code DAMAGE} (bồi thường), {@code PENALTY} (phạt)
 * dương; {@code REFUND} (hoàn) âm; {@code ADJUSTMENT} (điều chỉnh) khác 0. Lý do bắt buộc trừ {@code DAMAGE}.
 */
public enum SettlementLineType {
    DAMAGE,
    REFUND,
    PENALTY,
    ADJUSTMENT;

    /** {@code amountVnd} có đúng dấu của loại này không. */
    public boolean acceptsAmount(long amountVnd) {
        return switch (this) {
            case DAMAGE, PENALTY -> amountVnd > 0;
            case REFUND -> amountVnd < 0;
            case ADJUSTMENT -> amountVnd != 0;
        };
    }

    /** Loại này có bắt buộc lý do không. */
    public boolean requiresReason() {
        return this != DAMAGE;
    }
}
