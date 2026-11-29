package vn.bmy.property.service;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.property.dto.OwnerRequest;
import vn.bmy.property.entity.Owner;
import vn.bmy.property.repository.OwnerRepository;
import vn.bmy.property.repository.PropertyRepository;

@Service
public class OwnerService {

    private final OwnerRepository repository;
    private final PropertyRepository properties;
    private final OutboxPublisher publisher;

    public OwnerService(OwnerRepository repository, PropertyRepository properties, OutboxPublisher publisher) {
        this.repository = repository;
        this.properties = properties;
        this.publisher = publisher;
    }

    @Transactional
    public Owner create(OwnerRequest request) {
        Owner owner = repository.saveAndFlush(new Owner(request));
        publish(owner);
        return owner;
    }

    @Transactional
    public Owner update(UUID id, OwnerRequest request) {
        Owner owner = repository.findById(id).orElseThrow(OwnerService::notFound);
        if (!owner.apply(request)) {
            return owner; // không đổi gì: không ghi, không sự kiện, phiên bản giữ nguyên
        }
        repository.flush();
        publish(owner);
        return owner;
    }

    /**
     * Ngừng dùng chủ nhà. Đã ngừng rồi thì không làm gì (không sự kiện, không đổi phiên bản). Còn cơ sở đang dùng:
     * 409 {@code HAS_ACTIVE_CHILDREN}. Khóa dòng chủ nhà trước khi kiểm, để không lọt một cơ sở được tạo song song
     * ({@link #requireActive} giữ khóa chia sẻ trên cùng dòng).
     */
    @Transactional
    public Owner deactivate(UUID id) {
        Owner owner = repository.findLockedById(id).orElseThrow(OwnerService::notFound);
        if (!owner.isActive()) {
            return owner;
        }
        if (properties.existsByOwnerIdAndActiveTrue(id)) {
            throw new DomainException(HttpStatus.CONFLICT, "HAS_ACTIVE_CHILDREN", "Chủ nhà còn cơ sở đang hoạt động");
        }
        owner.deactivate();
        repository.flush();
        publish(owner);
        return owner;
    }

    /**
     * Dùng lại chủ nhà (Q-46). Đang dùng rồi thì không làm gì (không ghi, không sự kiện, phiên bản giữ nguyên). Khóa
     * dòng chủ nhà như ngừng dùng, để hai thao tác ngược nhau không đan xen.
     */
    @Transactional
    public Owner reactivate(UUID id) {
        Owner owner = repository.findLockedById(id).orElseThrow(OwnerService::notFound);
        if (owner.isActive()) {
            return owner;
        }
        owner.reactivate();
        repository.flush();
        publish(owner);
        return owner;
    }

    @Transactional(readOnly = true)
    public Owner get(UUID id) {
        return repository.findById(id).orElseThrow(OwnerService::notFound);
    }

    @Transactional(readOnly = true)
    public List<Owner> list(Boolean active) {
        return active == null ? repository.findTop200ByOrderByNameAsc()
                : repository.findTop200ByActiveOrderByNameAsc(active);
    }

    /**
     * Chủ nhà phải tồn tại và còn dùng: 404 {@code OWNER_NOT_FOUND} hoặc 409 {@code OWNER_INACTIVE}. Giữ khóa chia sẻ
     * trên dòng chủ nhà đến hết giao dịch của bên gọi, để việc ngừng dùng chủ nhà song song phải chờ.
     */
    /** Chủ nhà phải tồn tại; giữ khóa chia sẻ như {@link #requireActive} nhưng không đòi còn dùng (người gọi tự xét). */
    @Transactional
    public Owner requireShared(UUID ownerId) {
        return repository.findSharedById(ownerId).orElseThrow(OwnerService::notFound);
    }

    @Transactional
    public Owner requireActive(UUID ownerId) {
        Owner owner = repository.findSharedById(ownerId).orElseThrow(OwnerService::notFound);
        if (!owner.isActive()) {
            throw new DomainException(HttpStatus.CONFLICT, "OWNER_INACTIVE", "Chủ nhà đã ngừng dùng");
        }
        return owner;
    }

    private void publish(Owner owner) {
        publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, owner.getId(), owner.getVersion(), owner.toEvent());
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "OWNER_NOT_FOUND", "Không tìm thấy chủ nhà");
    }
}
