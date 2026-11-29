package vn.bmy.property.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.property.entity.Owner;
import vn.bmy.property.entity.Property;
import vn.bmy.property.entity.Unit;
import vn.bmy.property.repository.OwnerRepository;
import vn.bmy.property.repository.PropertyRepository;
import vn.bmy.property.repository.UnitRepository;

/**
 * Phát lại trạng thái hiện tại của mọi chủ nhà, cơ sở, phòng (kể cả đã ngừng dùng) và danh mục đồ đạc của mọi phòng,
 * cho dịch vụ mới đưa vào chạy. Mỗi sự kiện mang số phiên bản đang lưu (không tăng), nên bên nhận đã có bản sao
 * coi là phát lại vô hại.
 */
@Service
public class RepublishService {

    /** Số bản ghi đã phát lại theo từng loại. */
    public record Result(int owners, int properties, int units) {
    }

    private static final Sort BY_ID = Sort.by("id");

    private final OwnerRepository owners;
    private final PropertyRepository properties;
    private final UnitRepository units;
    private final OutboxPublisher publisher;

    public RepublishService(OwnerRepository owners, PropertyRepository properties, UnitRepository units,
            OutboxPublisher publisher) {
        this.owners = owners;
        this.properties = properties;
        this.units = units;
        this.publisher = publisher;
    }

    /**
     * Một giao dịch: ghi mọi sự kiện vào bảng chờ gửi theo thứ tự chủ nhà, cơ sở, phòng, đồ đạc.
     *
     * <p>REPEATABLE READ: mọi câu đọc thấy cùng một ảnh chụp dữ liệu. Chủ của phòng lấy từ lần đọc cơ sở; ở READ
     * COMMITTED, một lần đổi chủ xác nhận giữa hai câu đọc sẽ làm phát ra {@code UnitUpserted} ở phiên bản mới của phòng
     * mà mang chủ cũ, và bên nhận (bỏ qua bản cũ hơn, nhận bản bằng) ghi đè bản đúng. Không đặt {@code readOnly} vì
     * giao dịch ghi bảng chờ gửi.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public Result republishAll() {
        List<Owner> allOwners = owners.findAll(BY_ID);
        for (Owner owner : allOwners) {
            publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, owner.getId(), owner.getVersion(), owner.toEvent());
        }
        List<Property> allProperties = properties.findAll(BY_ID);
        for (Property property : allProperties) {
            publisher.publish(RoutingKeys.PROPERTY_UPSERTED, 1, property.getId(), property.getVersion(),
                    property.toEvent());
        }
        Map<UUID, UUID> ownerOfProperty = allProperties.stream()
                .collect(Collectors.toMap(Property::getId, Property::getOwnerId));
        List<Unit> allUnits = units.findAll(BY_ID);
        for (Unit unit : allUnits) {
            publisher.publish(RoutingKeys.UNIT_UPSERTED, 1, unit.getId(), unit.getVersion(),
                    unit.toEvent(ownerOfProperty.get(unit.getPropertyId())));
        }
        // Mọi phòng, kể cả phòng chưa có món nào (danh sách rỗng), để bản sao bên nhận khớp đúng hiện trạng.
        for (Unit unit : allUnits) {
            publisher.publish(RoutingKeys.UNIT_ITEMS_REPLACED, 1, unit.getId(), unit.getVersion(),
                    unit.itemsEvent());
        }
        return new Result(allOwners.size(), allProperties.size(), allUnits.size());
    }
}
