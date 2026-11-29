package vn.bmy.leasing.entity;

/**
 * Trạng thái hợp đồng (7.2): nháp → có hiệu lực → đã báo kết thúc → chờ xử lý cọc → đã kết thúc; hoặc hủy khi còn
 * nháp. Kế hoạch 2b chỉ có thao tác đưa tới {@link #ACTIVE} và {@link #CANCELLED}; các trạng thái sau thuộc 2d.
 */
public enum ContractStatus {
    DRAFT,
    ACTIVE,
    NOTICE_GIVEN,
    DEPOSIT_PENDING,
    ENDED,
    CANCELLED
}
