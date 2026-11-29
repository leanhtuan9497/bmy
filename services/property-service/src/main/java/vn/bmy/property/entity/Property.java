package vn.bmy.property.entity;

import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;
import vn.bmy.events.property.PropertyUpserted;
import vn.bmy.property.dto.PropertyRequest;

/**
 * Cơ sở (tòa apartment hoặc villa), thuộc một chủ nhà. Khóa lạc quan theo cột {@code version}; số này cũng là
 * {@code aggregateVersion} của sự kiện.
 */
@Entity
@Table(name = "property")
public class Property extends Auditable {

    @Id
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PropertyKind kind;

    private String address;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private Long version;

    protected Property() {
    }

    public Property(PropertyRequest request) {
        this.id = UUID.randomUUID();
        apply(request);
    }

    /** Ghi đè mọi trường sửa được (kể cả chủ nhà). Không đổi {@code active}. Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(PropertyRequest request) {
        String newName = request.name().strip();
        String newAddress = blankToNull(request.address());
        boolean changed = !Objects.equals(ownerId, request.ownerId()) || !Objects.equals(name, newName)
                || kind != request.kind() || !Objects.equals(address, newAddress);
        this.ownerId = request.ownerId();
        this.name = newName;
        this.kind = request.kind();
        this.address = newAddress;
        return changed;
    }

    public void deactivate() {
        this.active = false;
    }

    /** Dùng lại. Người gọi đã kiểm {@code active} nên chỉ gọi khi đang ngừng (để mỗi lần ghi đúng một lần tăng phiên bản). */
    public void reactivate() {
        this.active = true;
    }

    /** Toàn bộ trạng thái hiện tại, cho sự kiện {@code PropertyUpserted}. */
    public PropertyUpserted toEvent() {
        return new PropertyUpserted(id, ownerId, name, kind.name(), address, active);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public String getName() { return name; }
    public PropertyKind getKind() { return kind; }
    public String getAddress() { return address; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
}
