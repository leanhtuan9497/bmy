package vn.bmy.leasing.dto;

import java.util.List;
import java.util.UUID;

/**
 * Bản sao phòng kèm đồ đạc. {@code propertyName}, {@code ownerName} là null khi chưa nhận được bản sao cha;
 * {@code items} rỗng khi chưa nhận được (hoặc đã nhận danh sách rỗng) {@code UnitItemsReplaced}.
 */
public record UnitCopyResponse(UUID id, UUID propertyId, String propertyName, UUID ownerId, String ownerName,
                               String code, String name, String kind, long listedRentVnd, boolean active,
                               List<Item> items) {

    /** Một món đồ; {@code condition} có thể null. */
    public record Item(String name, int quantity, String condition) {
    }
}
