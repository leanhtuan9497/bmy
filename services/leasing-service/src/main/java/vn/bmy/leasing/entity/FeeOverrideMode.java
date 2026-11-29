package vn.bmy.leasing.entity;

/** Cách một hợp đồng ghi đè một khoản phí của cơ sở (7.3). */
public enum FeeOverrideMode {
    /** Đổi số lượng (chỉ kiểu {@link FeeKind#FIXED}) và/hoặc đơn giá có ngày hiệu lực riêng của hợp đồng. */
    OVERRIDE,
    /** Bỏ khoản phí cho riêng hợp đồng này. */
    EXCLUDED
}
