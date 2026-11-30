package vn.bmy.events.finance;

import java.util.UUID;

/**
 * Hóa đơn của một bản tính đổi trạng thái. {@code status}: DRAFT, ISSUED hoặc VOIDED. Tài chính sẽ thêm trường
 * ở kế hoạch 3; Cho thuê chỉ đọc bốn trường này và bỏ qua trường lạ.
 */
public record InvoiceUpserted(UUID invoiceId, UUID receivableId, int calcNo, String status) {
}
