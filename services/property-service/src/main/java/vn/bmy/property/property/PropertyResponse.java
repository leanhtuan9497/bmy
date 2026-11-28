package vn.bmy.property.property;

import java.util.UUID;

public record PropertyResponse(UUID id, UUID ownerId, String name, PropertyKind kind, String address,
        boolean active) {

    static PropertyResponse of(Property p) {
        return new PropertyResponse(p.getId(), p.getOwnerId(), p.getName(), p.getKind(), p.getAddress(),
                p.isActive());
    }
}
