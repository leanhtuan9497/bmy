package vn.bmy.leasing.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;

/**
 * Đồng hồ điện hoặc nước của một phòng (7.2). Mỗi phòng một đồng hồ đang dùng cho mỗi loại; ngừng dùng thì có thể
 * thêm đồng hồ mới cùng loại. Không bao giờ xóa: các lần đọc cũ còn trỏ tới.
 */
@Entity
@Table(name = "meter")
public class Meter extends Auditable {

    @Id
    private UUID id;

    @Column(name = "unit_id", nullable = false, updatable = false)
    private UUID unitId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private MeterType type;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private boolean active;

    @Version
    private Long version;

    protected Meter() {
    }

    public Meter(UUID unitId, MeterType type, String label) {
        this.id = UUID.randomUUID();
        this.unitId = unitId;
        this.type = type;
        this.label = label;
        this.active = true;
    }

    /** Ngừng dùng; đã ngừng thì không làm gì và trả {@code false}. */
    public boolean deactivate() {
        boolean was = active;
        active = false;
        return was;
    }

    public UUID getId() { return id; }
    public UUID getUnitId() { return unitId; }
    public MeterType getType() { return type; }
    public String getLabel() { return label; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
}
