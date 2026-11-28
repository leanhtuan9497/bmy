package vn.bmy.events.property;

import java.util.UUID;

/** Chủ nhà được tạo hoặc sửa. {@code kind}: SELF hoặc EXTERNAL. */
public record OwnerUpserted(UUID ownerId, String name, String kind, boolean active) {
}
