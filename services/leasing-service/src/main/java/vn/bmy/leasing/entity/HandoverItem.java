package vn.bmy.leasing.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/** Một hạng mục của biên bản bàn giao. Chỉ thay qua {@link Handover#apply}. */
@Entity
@Table(name = "handover_item")
public class HandoverItem extends Auditable {

    /** Giá trị một hạng mục đã chuẩn hóa: cắt khoảng trắng; khu vực, tình trạng, ghi chú trống thành {@code null}. */
    public record Value(String area, String name, int quantity, String condition, String note) {
        public Value {
            area = blankToNull(area);
            name = name.strip();
            condition = blankToNull(condition);
            note = blankToNull(note);
        }

        private static String blankToNull(String value) {
            return value == null || value.isBlank() ? null : value.strip();
        }
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "handover_id", nullable = false, updatable = false)
    private Handover handover;

    @Column(nullable = false)
    private int position;

    private String area;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private int quantity;

    private String condition;

    private String note;

    protected HandoverItem() {
    }

    HandoverItem(Handover handover, int position, Value value) {
        this.id = UUID.randomUUID();
        this.handover = handover;
        this.position = position;
        this.area = value.area();
        this.name = value.name();
        this.quantity = value.quantity();
        this.condition = value.condition();
        this.note = value.note();
    }

    Value toValue() {
        return new Value(area, name, quantity, condition, note);
    }

    public UUID getId() { return id; }
    public int getPosition() { return position; }
    public String getArea() { return area; }
    public String getName() { return name; }
    public int getQuantity() { return quantity; }
    public String getCondition() { return condition; }
    public String getNote() { return note; }
}
