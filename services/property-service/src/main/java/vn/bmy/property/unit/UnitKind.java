package vn.bmy.property.unit;

import vn.bmy.property.property.PropertyKind;

/** Loại đơn vị cho thuê: phòng trong tòa nhà, hoặc nguyên villa. */
public enum UnitKind {
    ROOM,
    WHOLE_VILLA;

    /** Loại đơn vị duy nhất hợp với một loại cơ sở: tòa apartment chỉ có {@code ROOM}, villa chỉ có {@code WHOLE_VILLA}. */
    public static UnitKind forProperty(PropertyKind propertyKind) {
        return switch (propertyKind) {
            case APARTMENT_BUILDING -> ROOM;
            case VILLA -> WHOLE_VILLA;
        };
    }
}
