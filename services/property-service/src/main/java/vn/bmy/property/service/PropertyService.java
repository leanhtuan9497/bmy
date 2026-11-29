package vn.bmy.property.service;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.property.dto.PropertyRequest;
import vn.bmy.property.entity.Property;
import vn.bmy.property.entity.Unit;
import vn.bmy.property.entity.UnitKind;
import vn.bmy.property.repository.ContractCopyRepository;
import vn.bmy.property.repository.PropertyRepository;
import vn.bmy.property.repository.UnitRepository;

@Service
public class PropertyService {

    private final PropertyRepository repository;
    private final UnitRepository units;
    private final OwnerService owners;
    private final OutboxPublisher publisher;
    private final EntityManager entityManager;
    private final ContractCopyRepository contracts;

    public PropertyService(PropertyRepository repository, UnitRepository units, OwnerService owners,
            OutboxPublisher publisher, EntityManager entityManager, ContractCopyRepository contracts) {
        this.repository = repository;
        this.units = units;
        this.owners = owners;
        this.publisher = publisher;
        this.entityManager = entityManager;
        this.contracts = contracts;
    }

    @Transactional
    public Property create(PropertyRequest request) {
        owners.requireActive(request.ownerId());
        Property property = repository.saveAndFlush(new Property(request));
        publish(property);
        return property;
    }

    /**
     * Sửa cơ sở. Đổi chủ: chủ mới phải còn dùng; mọi phòng của cơ sở (kể cả đã ngừng) được tăng phiên bản 1 và phát
     * lại {@code UnitUpserted} mang chủ mới. Đổi loại cơ sở bị từ chối khi có phòng không hợp loại mới.
     *
     * <p>Khóa dòng cơ sở ({@code for update}) trước khi kiểm loại phòng: việc tạo phòng song song giữ khóa chia sẻ trên
     * dòng này đến hết giao dịch, nên hoặc nó xong trước và phép kiểm thấy phòng mới, hoặc nó chờ và đọc loại mới.
     */
    @Transactional
    public Property update(UUID id, PropertyRequest request) {
        Property property = repository.findLockedById(id).orElseThrow(PropertyService::notFound);
        boolean ownerChanged = !property.getOwnerId().equals(request.ownerId());
        if (ownerChanged) {
            owners.requireActive(request.ownerId());
        }
        if (property.getKind() != request.kind()
                && units.existsByPropertyIdAndKindNot(id, UnitKind.forProperty(request.kind()))) {
            throw new DomainException(HttpStatus.CONFLICT, "UNIT_KIND_MISMATCH",
                    "Cơ sở có phòng không hợp với loại cơ sở mới");
        }
        if (!property.apply(request)) {
            return property; // không đổi gì: không ghi, không sự kiện, phiên bản giữ nguyên
        }
        repository.flush();
        publish(property);
        if (ownerChanged) {
            republishUnits(property);
        }
        return property;
    }

    /**
     * Ngừng dùng cơ sở. Đã ngừng rồi thì không làm gì. Một phòng của cơ sở (kể cả phòng đã ngừng) đang có hợp đồng
     * (Q-47): 409 {@code HAS_ACTIVE_CONTRACT}; kiểm trước phòng đang dùng vì nó nói rõ việc phải làm trước. Còn phòng
     * đang dùng: 409 {@code HAS_ACTIVE_CHILDREN}. Khóa dòng cơ sở trước khi kiểm, để không lọt một phòng được tạo song
     * song.
     */
    @Transactional
    public Property deactivate(UUID id) {
        Property property = repository.findLockedById(id).orElseThrow(PropertyService::notFound);
        if (!property.isActive()) {
            return property;
        }
        if (contracts.existsRunningOnProperty(id)) {
            throw new DomainException(HttpStatus.CONFLICT, "HAS_ACTIVE_CONTRACT", "Cơ sở còn phòng đang có hợp đồng");
        }
        if (units.existsByPropertyIdAndActiveTrue(id)) {
            throw new DomainException(HttpStatus.CONFLICT, "HAS_ACTIVE_CHILDREN", "Cơ sở còn phòng đang dùng");
        }
        property.deactivate();
        repository.flush();
        publish(property);
        return property;
    }

    /**
     * Dùng lại cơ sở (Q-46), không kéo theo phòng. Đang dùng rồi thì không làm gì. Khóa dòng cơ sở {@code for update}
     * (như ngừng dùng), rồi khóa chia sẻ dòng chủ nhà: chủ nhà đã ngừng thì 409 {@code PARENT_INACTIVE}; ngừng dùng chủ
     * nhà song song phải chờ rồi thấy cơ sở đang dùng.
     */
    @Transactional
    public Property reactivate(UUID id) {
        Property property = repository.findLockedById(id).orElseThrow(PropertyService::notFound);
        if (property.isActive()) {
            return property;
        }
        if (!owners.requireShared(property.getOwnerId()).isActive()) {
            throw new DomainException(HttpStatus.CONFLICT, "PARENT_INACTIVE", "Chủ nhà của cơ sở đang ngừng dùng");
        }
        property.reactivate();
        repository.flush();
        publish(property);
        return property;
    }

    @Transactional(readOnly = true)
    public Property get(UUID id) {
        return repository.findById(id).orElseThrow(PropertyService::notFound);
    }

    @Transactional(readOnly = true)
    public List<Property> list(UUID ownerId, Boolean active) {
        if (ownerId == null) {
            return active == null ? repository.findTop200ByOrderByNameAsc()
                    : repository.findTop200ByActiveOrderByNameAsc(active);
        }
        return active == null ? repository.findTop200ByOwnerIdOrderByNameAsc(ownerId)
                : repository.findTop200ByOwnerIdAndActiveOrderByNameAsc(ownerId, active);
    }

    /**
     * Cơ sở phải tồn tại và còn dùng: 404 {@code PROPERTY_NOT_FOUND} hoặc 409 {@code PROPERTY_INACTIVE}. Giữ khóa
     * chia sẻ trên dòng cơ sở đến hết giao dịch, để việc ngừng dùng cơ sở song song phải chờ.
     */
    @Transactional
    public Property requireActive(UUID id) {
        Property property = repository.findSharedById(id).orElseThrow(PropertyService::notFound);
        if (!property.isActive()) {
            throw new DomainException(HttpStatus.CONFLICT, "PROPERTY_INACTIVE", "Cơ sở đã ngừng dùng");
        }
        return property;
    }

    /**
     * Cơ sở của một phòng sắp được dùng lại phải còn dùng: 409 {@code PARENT_INACTIVE}. Giữ khóa chia sẻ trên dòng cơ sở
     * đến hết giao dịch của bên gọi (cùng khóa với {@link #requireActive}), để việc ngừng dùng cơ sở song song phải chờ.
     */
    @Transactional
    public Property requireParentActive(UUID id) {
        Property property = repository.findSharedById(id).orElseThrow(PropertyService::notFound);
        if (!property.isActive()) {
            throw new DomainException(HttpStatus.CONFLICT, "PARENT_INACTIVE", "Cơ sở của phòng đang ngừng dùng");
        }
        return property;
    }

    /** Phòng không đổi cột nào khi cơ sở đổi chủ, nên ép tăng phiên bản (đúng 1) để bên nhận chịu nhận bản mới. */
    private void republishUnits(Property property) {
        for (Unit unit : units.findByPropertyIdOrderByCodeAsc(property.getId())) {
            entityManager.lock(unit, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
            publisher.publish(RoutingKeys.UNIT_UPSERTED, 1, unit.getId(), unit.getVersion(),
                    unit.toEvent(property.getOwnerId()));
        }
    }

    private void publish(Property property) {
        publisher.publish(RoutingKeys.PROPERTY_UPSERTED, 1, property.getId(), property.getVersion(),
                property.toEvent());
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "PROPERTY_NOT_FOUND", "Không tìm thấy cơ sở");
    }
}
