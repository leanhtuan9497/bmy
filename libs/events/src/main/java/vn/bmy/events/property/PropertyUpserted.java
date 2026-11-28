package vn.bmy.events.property;

import java.util.UUID;

/** Cơ sở được tạo hoặc sửa. {@code kind}: APARTMENT_BUILDING hoặc VILLA. */
public record PropertyUpserted(UUID propertyId, UUID ownerId, String name, String kind, String address,
                               boolean active) {
}
