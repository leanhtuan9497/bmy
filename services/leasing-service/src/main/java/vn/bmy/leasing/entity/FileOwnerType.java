package vn.bmy.leasing.entity;

/**
 * Loại chủ thể giữ tệp: khách thuê (ảnh giấy tờ), hợp đồng (tệp hợp đồng), một lần đọc đồng hồ (ảnh đồng hồ) hoặc một
 * biên bản bàn giao (ảnh theo khu vực, chữ ký).
 */
public enum FileOwnerType {
    TENANT, CONTRACT, METER_READING, HANDOVER
}
