package vn.bmy.leasing.entity;

/**
 * Loại chủ thể giữ tệp: khách thuê (ảnh giấy tờ), hợp đồng (tệp hợp đồng), một lần đọc đồng hồ (ảnh đồng hồ) hoặc một
 * biên bản bàn giao (ảnh theo khu vực, chữ ký), một cơ sở (mẫu hợp đồng, kế hoạch 2e việc 6).
 */
public enum FileOwnerType {
    TENANT, CONTRACT, METER_READING, HANDOVER, PROPERTY
}
