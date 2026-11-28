package vn.bmy.events.property;

import java.util.List;
import java.util.UUID;

/** Danh mục đồ đạc của phòng được thay toàn bộ. Phong bì: aggregateId là mã phòng, aggregateVersion là phiên bản phòng. */
public record UnitItemsReplaced(UUID unitId, List<Item> items) {
    public record Item(String name, int quantity, String condition) {
    }
}
