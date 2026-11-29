package vn.bmy.leasing.entity;

/** Loại bản tính khoản phải thu (Q-06): hóa đơn đầu, hóa đơn kỳ, quyết toán. Chỉ {@link #PERIOD} có kỳ. */
public enum ReceivableKind {
    FIRST,
    PERIOD,
    SETTLEMENT
}
