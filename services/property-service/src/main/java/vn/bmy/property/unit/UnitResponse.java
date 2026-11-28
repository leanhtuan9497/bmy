package vn.bmy.property.unit;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record UnitResponse(UUID id, UUID propertyId, UUID ownerId, String code, String name, UnitKind kind,
        Integer floor, BigDecimal areaM2, long listedRentVnd, boolean active) {

    /** Một món đồ trong danh mục đồ đạc trả về. */
    public record Item(String name, int quantity, String condition) {
    }

    /** @param ownerId chủ nhà của cơ sở chứa phòng. */
    static UnitResponse of(Unit u, UUID ownerId) {
        return new UnitResponse(u.getId(), u.getPropertyId(), ownerId, u.getCode(), u.getName(), u.getKind(),
                u.getFloor(), u.getAreaM2(), u.getListedRentVnd(), u.isActive());
    }

    static List<Item> items(Unit u) {
        return u.itemValues().stream().map(i -> new Item(i.name(), i.quantity(), i.condition())).toList();
    }
}
