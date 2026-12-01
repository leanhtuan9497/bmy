package vn.bmy.leasing.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Mẫu hợp đồng hiện hành của cơ sở (kế hoạch 2e, việc 6). {@code fileName}: tên tệp gốc lúc tải lên;
 * {@code uploadedBy}: người xin đường tải lên ({@code created_by}); {@code fields}: tên các trường mẫu dùng, xếp theo
 * tên (đọc lại tệp trên kho mỗi lần xem; tệp không còn đọc được thì rỗng).
 */
public record ContractTemplateResponse(UUID fileId, String fileName, long sizeBytes, Instant uploadedAt,
                                       String uploadedBy, List<String> fields) {
}
