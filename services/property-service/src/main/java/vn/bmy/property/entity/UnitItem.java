package vn.bmy.property.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import vn.bmy.common.audit.Auditable;
import vn.bmy.events.property.UnitItemsReplaced;

/** Một món đồ của phòng. Chỉ thay qua {@link Unit#replaceItems}; không sửa từng món. */
@Entity
@Table(name = "unit_item")
public class UnitItem extends Auditable {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unit_id", nullable = false, updatable = false)
    private Unit unit;

    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int quantity;

    private String condition;

    protected UnitItem() {
    }

    UnitItem(Unit unit, int sortOrder, UnitItemsReplaced.Item value) {
        this.id = UUID.randomUUID();
        this.unit = unit;
        this.sortOrder = sortOrder;
        this.name = value.name();
        this.quantity = value.quantity();
        this.condition = value.condition();
    }

    UnitItemsReplaced.Item toValue() {
        return new UnitItemsReplaced.Item(name, quantity, condition);
    }

    public UUID getId() { return id; }
    public int getSortOrder() { return sortOrder; }
    public String getName() { return name; }
    public int getQuantity() { return quantity; }
    public String getCondition() { return condition; }
}
