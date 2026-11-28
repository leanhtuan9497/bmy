package vn.bmy.events;

import java.time.Instant;
import java.util.UUID;

/**
 * Phong bì bọc mọi sự kiện trên exchange {@code bmy.events}.
 *
 * @param eventId          mã duy nhất của sự kiện (bên nhận dùng để loại sự kiện trùng)
 * @param type             loại sự kiện, trùng routing key (xem {@link RoutingKeys})
 * @param version          phiên bản của định dạng sự kiện
 * @param occurredAt       thời điểm xảy ra
 * @param aggregateId      mã đối tượng (chủ nhà, cơ sở, phòng)
 * @param aggregateVersion số phiên bản của đối tượng, tăng thêm một sau mỗi lần sửa. Nhiều loại sự kiện có thể dùng
 *                         chung một dãy số của cùng đối tượng (ví dụ phòng: {@code UnitUpserted} và
 *                         {@code UnitItemsReplaced}), nên bên nhận giữ số đã áp dụng riêng cho từng cặp
 *                         ({@code aggregateId}, {@code type}) và chỉ bỏ sự kiện cũ hơn số của đúng cặp đó
 * @param payload          nội dung sự kiện
 */
public record EventEnvelope<T>(UUID eventId, String type, int version, Instant occurredAt,
                               UUID aggregateId, long aggregateVersion, T payload) {
}
