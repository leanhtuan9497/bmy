package vn.bmy.leasing.entity;

import java.time.LocalDate;
import java.util.UUID;

import org.hibernate.annotations.ColumnTransformer;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/**
 * Một dòng của lịch chiếm chỗ (7.2): phòng, khoảng ngày, nguồn. Ràng buộc {@code occupancy_no_overlap} của database
 * cấm hai dòng cùng phòng chồng ngày, kể cả khi hai giao dịch ghi cùng lúc.
 *
 * <p>Cột {@code during} là {@code daterange}, giữ trong Java dạng chữ của PostgreSQL ({@code [2026-12-10,2027-01-01)},
 * {@code [2026-12-10,infinity)}) và ép kiểu khi ghi.
 */
@Entity
@Table(name = "occupancy")
public class Occupancy extends Auditable {

    public static final String SOURCE_CONTRACT = "CONTRACT";

    @Id
    private UUID id;

    @Column(name = "unit_id", nullable = false, updatable = false)
    private UUID unitId;

    @Column(name = "source_type", nullable = false, updatable = false)
    private String sourceType;

    @Column(name = "source_id", nullable = false, updatable = false)
    private UUID sourceId;

    @ColumnTransformer(write = "cast(? as daterange)")
    @Column(name = "during", nullable = false, columnDefinition = "daterange")
    private String during;

    protected Occupancy() {
    }

    /** Dòng lịch của hợp đồng: {@code [startDate, endDate + 1)}, không thời hạn ({@code endDate} null) là đến {@code infinity}. */
    public static Occupancy forContract(Contract contract) {
        Occupancy o = new Occupancy();
        o.id = UUID.randomUUID();
        o.unitId = contract.getUnitId();
        o.sourceType = SOURCE_CONTRACT;
        o.sourceId = contract.getId();
        o.during = range(contract.getStartDate(), contract.getEndDate());
        return o;
    }

    /**
     * Đặt lại khoảng ngày (gia hạn, rút ngắn hợp đồng). Database kiểm chồng ngày khi ghi; người gọi flush và nhận lỗi
     * {@code occupancy_no_overlap}.
     */
    public void cover(LocalDate from, LocalDate to) {
        this.during = range(from, to);
    }

    /** Khoảng {@code [from, to + 1)} dạng chữ của PostgreSQL; {@code to} null là không có ngày cuối. */
    static String range(LocalDate from, LocalDate to) {
        return "[" + from + "," + (to == null ? "infinity" : to.plusDays(1).toString()) + ")";
    }

    public UUID getId() { return id; }
    public UUID getUnitId() { return unitId; }
    public String getSourceType() { return sourceType; }
    public UUID getSourceId() { return sourceId; }
    public String getDuring() { return during; }
}
