package vn.bmy.property.dto;

import java.util.UUID;

import vn.bmy.property.entity.Property;
import vn.bmy.property.entity.PropertyKind;

public record PropertyResponse(UUID id, UUID ownerId, String name, PropertyKind kind, String address,
        boolean active) {

    public static PropertyResponse of(Property p) {
        return new PropertyResponse(p.getId(), p.getOwnerId(), p.getName(), p.getKind(), p.getAddress(),
                p.isActive());
    }
}
