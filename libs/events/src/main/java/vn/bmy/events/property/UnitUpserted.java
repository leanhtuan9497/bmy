package vn.bmy.events.property;

import java.util.UUID;

/** Phòng được tạo hoặc sửa. {@code kind}: ROOM hoặc WHOLE_VILLA. Giá niêm yết tính bằng đồng. */
public record UnitUpserted(UUID unitId, UUID propertyId, UUID ownerId, String code, String name, String kind,
                           long listedRentVnd, boolean active) {
}
