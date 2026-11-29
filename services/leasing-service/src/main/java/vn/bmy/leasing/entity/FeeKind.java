package vn.bmy.leasing.entity;

/** Cách tính một khoản phí (bản thiết kế 7.3). */
public enum FeeKind {
    /** Theo đồng hồ, bậc thang (điện). */
    METERED_TIERED,
    /** Theo đồng hồ, một giá (nước). */
    METERED_FLAT,
    /** Theo đầu người. */
    PER_HEAD,
    /** Cố định mỗi tháng, đơn giá × số lượng (Q-15). */
    FIXED;

    public boolean isMetered() {
        return this == METERED_TIERED || this == METERED_FLAT;
    }
}
