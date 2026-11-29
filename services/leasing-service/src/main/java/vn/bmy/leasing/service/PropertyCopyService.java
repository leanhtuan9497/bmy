package vn.bmy.leasing.service;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import vn.bmy.common.error.DomainException;
import vn.bmy.events.EventEnvelope;
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.events.property.PropertyUpserted;
import vn.bmy.events.property.UnitItemsReplaced;
import vn.bmy.events.property.UnitUpserted;
import vn.bmy.leasing.repository.OwnerCopyRepository;
import vn.bmy.leasing.repository.PropertyCopyRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;
import vn.bmy.leasing.repository.UnitItemsCopyRepository;

/**
 * Áp sự kiện của Tài sản vào bản sao. Không giả định bản sao cha đã có. Mỗi loại sự kiện so với số phiên bản của
 * riêng bảng nó ghi (quy tắc theo cặp đối tượng, loại sự kiện).
 */
@Service
public class PropertyCopyService {

    private final OwnerCopyRepository owners;
    private final PropertyCopyRepository properties;
    private final UnitCopyRepository units;
    private final UnitItemsCopyRepository unitItems;

    public PropertyCopyService(OwnerCopyRepository owners, PropertyCopyRepository properties, UnitCopyRepository units,
                               UnitItemsCopyRepository unitItems) {
        this.owners = owners;
        this.properties = properties;
        this.units = units;
        this.unitItems = unitItems;
    }

    /** Cơ sở phải có trong bản sao, nếu không 404 {@code PROPERTY_NOT_FOUND} (dùng cho cài đặt và cấu hình phí). */
    public void requireProperty(UUID propertyId) {
        if (!properties.exists(propertyId)) {
            throw new DomainException(HttpStatus.NOT_FOUND, "PROPERTY_NOT_FOUND",
                    "Chưa có cơ sở này trong dữ liệu Cho thuê");
        }
    }

    /** @return {@code true} khi đã ghi; {@code false} khi tin cũ hơn bản đang giữ */
    public boolean applyOwner(EventEnvelope<OwnerUpserted> event) {
        return owners.upsert(event.payload(), event.aggregateVersion());
    }

    /** @return {@code true} khi đã ghi; {@code false} khi tin cũ hơn bản đang giữ */
    public boolean applyProperty(EventEnvelope<PropertyUpserted> event) {
        return properties.upsert(event.payload(), event.aggregateVersion());
    }

    /** @return {@code true} khi đã ghi; {@code false} khi tin {@code UnitUpserted} cũ hơn bản đang giữ */
    public boolean applyUnit(EventEnvelope<UnitUpserted> event) {
        return units.upsert(event.payload(), event.aggregateVersion());
    }

    /**
     * Thay toàn bộ đồ đạc; danh sách rỗng xóa hết đồ đạc. Thiếu danh sách ({@code items} null) là tin sai dạng: ném
     * lỗi để tin sang hàng đợi lỗi, không ghi {@code null} thành "không có đồ".
     *
     * @return {@code true} khi đã ghi; {@code false} khi tin {@code UnitItemsReplaced} cũ hơn bản đang giữ
     */
    public boolean applyUnitItems(EventEnvelope<UnitItemsReplaced> event) {
        if (event.payload().items() == null) {
            throw new IllegalArgumentException("UnitItemsReplaced thiếu danh sách items");
        }
        return unitItems.upsert(event.payload(), event.aggregateVersion());
    }
}
