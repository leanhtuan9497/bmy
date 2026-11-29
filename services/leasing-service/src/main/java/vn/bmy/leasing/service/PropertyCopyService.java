package vn.bmy.leasing.service;

import org.springframework.stereotype.Service;

import vn.bmy.events.EventEnvelope;
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.events.property.PropertyUpserted;
import vn.bmy.leasing.repository.OwnerCopyRepository;
import vn.bmy.leasing.repository.PropertyCopyRepository;

/** Áp sự kiện của Tài sản vào bản sao. Không giả định bản sao cha đã có. */
@Service
public class PropertyCopyService {

    private final OwnerCopyRepository owners;
    private final PropertyCopyRepository properties;

    public PropertyCopyService(OwnerCopyRepository owners, PropertyCopyRepository properties) {
        this.owners = owners;
        this.properties = properties;
    }

    /** @return {@code true} khi đã ghi; {@code false} khi tin cũ hơn bản đang giữ */
    public boolean applyOwner(EventEnvelope<OwnerUpserted> event) {
        return owners.upsert(event.payload(), event.aggregateVersion());
    }

    /** @return {@code true} khi đã ghi; {@code false} khi tin cũ hơn bản đang giữ */
    public boolean applyProperty(EventEnvelope<PropertyUpserted> event) {
        return properties.upsert(event.payload(), event.aggregateVersion());
    }
}
