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

/**
 * Một người ở cùng của hợp đồng (không tính khách đứng tên). Chỉ thay qua {@link Contract#replaceOccupants}.
 * {@code idNumber} là dữ liệu cá nhân (Q-44): không vào sự kiện, không vào log.
 */
@Entity
@Table(name = "contract_occupant")
public class Occupant extends Auditable {

    /**
     * Giá trị của một người ở cùng, đã chuẩn hóa: cắt khoảng trắng, chuỗi rỗng thành {@code null}.
     * {@link #toString()} không in số giấy tờ.
     */
    public record Value(String fullName, String idNumber, String relation) {
        public Value {
            fullName = fullName.strip();
            idNumber = blankToNull(idNumber);
            relation = blankToNull(relation);
        }

        @Override
        public String toString() {
            return "Occupant.Value[fullName=" + fullName + ", relation=" + relation + "]";
        }
    }

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "contract_id", nullable = false, updatable = false)
    private Contract contract;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    @Column(name = "id_number")
    private String idNumber;

    private String relation;

    @Column(nullable = false)
    private int position;

    protected Occupant() {
    }

    Occupant(Contract contract, int position, Value value) {
        this.id = UUID.randomUUID();
        this.contract = contract;
        this.position = position;
        this.fullName = value.fullName();
        this.idNumber = value.idNumber();
        this.relation = value.relation();
    }

    Value toValue() {
        return new Value(fullName, idNumber, relation);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getId() { return id; }
    public String getFullName() { return fullName; }
    public String getIdNumber() { return idNumber; }
    public String getRelation() { return relation; }
    public int getPosition() { return position; }
}
