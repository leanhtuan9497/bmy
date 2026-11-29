package vn.bmy.property.entity;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;
import vn.bmy.events.property.UnitItemsReplaced;
import vn.bmy.events.property.UnitUpserted;
import vn.bmy.property.dto.UnitItemRequest;
import vn.bmy.property.dto.UnitRequest;

/**
 * Đơn vị cho thuê (phòng, hoặc nguyên villa), thuộc một cơ sở. Chủ nhà lấy từ cơ sở, không lưu ở đây.
 *
 * <p>Khóa lạc quan theo cột {@code version}; số này là {@code aggregateVersion} của cả {@code UnitUpserted} lẫn
 * {@code UnitItemsReplaced}. {@link #items} là phía {@code mappedBy}: thay đồ đạc không làm phòng bẩn, nên dịch vụ
 * ép tăng phiên bản (khóa {@code PESSIMISTIC_FORCE_INCREMENT}) khi thay đồ đạc hoặc khi cơ sở đổi chủ.
 */
@Entity
@Table(name = "unit")
public class Unit extends Auditable {

    @Id
    private UUID id;

    @Column(name = "property_id", nullable = false, updatable = false)
    private UUID propertyId;

    @Column(nullable = false)
    private String code;

    @Column(name = "code_normalized", nullable = false)
    private String codeNormalized;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private UnitKind kind;

    private Integer floor;

    @Column(name = "area_m2", precision = 8, scale = 2)
    private BigDecimal areaM2;

    @Column(name = "listed_rent_vnd", nullable = false)
    private long listedRentVnd;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private Long version;

    @OneToMany(mappedBy = "unit", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sortOrder")
    private List<UnitItem> items = new ArrayList<>();

    protected Unit() {
    }

    public Unit(UUID propertyId, UnitRequest request) {
        this.id = UUID.randomUUID();
        this.propertyId = propertyId;
        apply(request);
    }

    /** Mã dùng để chống trùng: bỏ khoảng trắng hai đầu, đổi sang chữ hoa. */
    public static String normalizeCode(String code) {
        return code.strip().toUpperCase(Locale.ROOT);
    }

    /** Ghi đè mọi trường sửa được. Không đổi {@code active} và cơ sở. Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(UnitRequest request) {
        String newCode = request.code().strip();
        String newName = request.name().strip();
        boolean areaChanged = !sameDecimal(areaM2, request.areaM2());
        boolean changed = !Objects.equals(code, newCode) || !Objects.equals(name, newName)
                || kind != request.kind() || !Objects.equals(floor, request.floor()) || areaChanged
                || listedRentVnd != request.listedRentVnd();
        this.code = newCode;
        this.codeNormalized = normalizeCode(newCode);
        this.name = newName;
        this.kind = request.kind();
        this.floor = request.floor();
        if (areaChanged) {
            this.areaM2 = request.areaM2(); // 25.5 và 25.50 là một: không ghi lại
        }
        this.listedRentVnd = request.listedRentVnd();
        return changed;
    }

    public void deactivate() {
        this.active = false;
    }

    /** Dùng lại. Người gọi đã kiểm {@code active} nên chỉ gọi khi đang ngừng (để mỗi lần ghi đúng một lần tăng phiên bản). */
    public void reactivate() {
        this.active = true;
    }

    /**
     * Thay toàn bộ danh mục đồ đạc, giữ thứ tự gửi lên. Danh sách giống hệt danh sách đang có thì không làm gì và
     * trả {@code false} (không ghi, không tăng phiên bản).
     */
    public boolean replaceItems(List<UnitItemRequest> requests) {
        List<UnitItemsReplaced.Item> wanted = requests.stream()
                .map(r -> new UnitItemsReplaced.Item(r.name().strip(), r.quantity(), blankToNull(r.condition())))
                .toList();
        if (wanted.equals(itemValues())) {
            return false;
        }
        items.clear();
        for (int i = 0; i < wanted.size(); i++) {
            items.add(new UnitItem(this, i, wanted.get(i)));
        }
        return true;
    }

    public List<UnitItemsReplaced.Item> itemValues() {
        return items.stream().map(UnitItem::toValue).toList();
    }

    /** Toàn bộ trạng thái hiện tại, cho sự kiện {@code UnitUpserted}; {@code ownerId} lấy từ cơ sở. */
    public UnitUpserted toEvent(UUID ownerId) {
        return new UnitUpserted(id, propertyId, ownerId, code, name, kind.name(), listedRentVnd, active);
    }

    /** Danh mục đồ đạc hiện tại, cho sự kiện {@code UnitItemsReplaced}. */
    public UnitItemsReplaced itemsEvent() {
        return new UnitItemsReplaced(id, itemValues());
    }

    private static boolean sameDecimal(BigDecimal a, BigDecimal b) {
        return a == null ? b == null : b != null && a.compareTo(b) == 0;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getId() { return id; }
    public UUID getPropertyId() { return propertyId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public UnitKind getKind() { return kind; }
    public Integer getFloor() { return floor; }
    public BigDecimal getAreaM2() { return areaM2; }
    public long getListedRentVnd() { return listedRentVnd; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
}
