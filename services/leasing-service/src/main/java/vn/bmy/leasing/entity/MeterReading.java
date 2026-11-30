package vn.bmy.leasing.entity;

import java.time.Instant;
import java.time.LocalDate;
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

/**
 * Một lần đọc đồng hồ (7.2, Q-18). Lần đọc nhận phòng ({@link ReadingKind#MOVE_IN}) là chỉ số lúc khách vào ở, mốc
 * tính điện nước của kỳ đầu của hợp đồng (Q-55). Lần đọc của kỳ ({@link ReadingKind#PERIOD}) thuộc một kỳ và một hợp
 * đồng, mang lượng dùng so với mốc trước, cờ bất thường (Q-19) và, khi thay đồng hồ, chỉ số cuối của đồng hồ cũ cùng
 * chỉ số đầu của đồng hồ mới.
 */
@Entity
@Table(name = "meter_reading")
public class MeterReading extends Auditable {

    @Id
    private UUID id;

    @Column(name = "meter_id", nullable = false, updatable = false)
    private UUID meterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ReadingKind kind;

    /** Hợp đồng của lần đọc. Lần đọc kỳ đổi hợp đồng khi phòng đổi khách trong kỳ ({@link #belongTo}). */
    @Column(name = "contract_id")
    private UUID contractId;

    @Column(name = "period_id", updatable = false)
    private UUID periodId;

    @Column(name = "reading_date", nullable = false)
    private LocalDate readingDate;

    @Column(name = "value", nullable = false)
    private long value;

    @Column(nullable = false)
    private boolean replaced;

    @Column(name = "old_final_value")
    private Long oldFinalValue;

    @Column(name = "new_start_value")
    private Long newStartValue;

    /** Lượng dùng so với mốc trước; null với lần đọc nhận phòng và khi chưa có mốc. */
    @Column(name = "usage")
    private Long usage;

    @Column(nullable = false)
    private boolean anomaly;

    @Column(name = "anomaly_confirmed_by")
    private String anomalyConfirmedBy;

    @Column(name = "anomaly_confirmed_at")
    private Instant anomalyConfirmedAt;

    @Column(name = "photo_file_id")
    private UUID photoFileId;

    /** Biên bản bàn giao đã ghi lần đọc nhận phòng hoặc trả phòng này; null khi nhập ở đường khác. */
    @Column(name = "handover_id")
    private UUID handoverId;

    @Version
    private Long version;

    protected MeterReading() {
    }

    public static MeterReading moveIn(UUID meterId, UUID contractId, long value, LocalDate readingDate,
            UUID handoverId) {
        MeterReading reading = new MeterReading();
        reading.id = UUID.randomUUID();
        reading.meterId = meterId;
        reading.kind = ReadingKind.MOVE_IN;
        reading.contractId = contractId;
        reading.value = value;
        reading.readingDate = readingDate;
        reading.handoverId = handoverId;
        return reading;
    }

    /** Lần đọc trả phòng do biên bản {@code handoverId} ghi; chỉ số đặt bằng {@link #record}. */
    public static MeterReading moveOut(UUID meterId, UUID contractId, UUID handoverId) {
        MeterReading reading = new MeterReading();
        reading.id = UUID.randomUUID();
        reading.meterId = meterId;
        reading.kind = ReadingKind.MOVE_OUT;
        reading.contractId = contractId;
        reading.handoverId = handoverId;
        return reading;
    }

    /** Ghi nhận biên bản đã nhập lần đọc này; trả {@code true} nếu có thay đổi. */
    public boolean linkHandover(UUID newHandoverId) {
        if (newHandoverId == null || newHandoverId.equals(handoverId)) {
            return false;
        }
        handoverId = newHandoverId;
        return true;
    }

    /** Lần đọc mới của kỳ {@code periodId} cho hợp đồng đang ở phòng; chỉ số đặt bằng {@link #record}. */
    public static MeterReading period(UUID meterId, UUID contractId, UUID periodId) {
        MeterReading reading = new MeterReading();
        reading.id = UUID.randomUUID();
        reading.meterId = meterId;
        reading.kind = ReadingKind.PERIOD;
        reading.contractId = contractId;
        reading.periodId = periodId;
        return reading;
    }

    /** Đổi chỉ số và ngày đọc; trả {@code true} nếu có gì thay đổi. */
    public boolean change(long newValue, LocalDate newDate) {
        boolean changed = value != newValue || !readingDate.equals(newDate);
        value = newValue;
        readingDate = newDate;
        return changed;
    }

    /**
     * Ghi chỉ số của lần đọc kỳ ({@code oldFinal}, {@code newStart} chỉ có khi thay đồng hồ). Chỉ số đổi thì bỏ xác
     * nhận bất thường cũ (Q-19). Trả {@code true} nếu có gì thay đổi.
     */
    public boolean record(long newValue, LocalDate newDate, Long oldFinal, Long newStart) {
        boolean valuesChanged = value != newValue || !Objects.equals(oldFinalValue, oldFinal)
                || !Objects.equals(newStartValue, newStart);
        boolean changed = valuesChanged || !newDate.equals(readingDate);
        value = newValue;
        readingDate = newDate;
        replaced = oldFinal != null;
        oldFinalValue = oldFinal;
        newStartValue = newStart;
        if (valuesChanged) {
            clearConfirmation();
        }
        return changed;
    }

    /**
     * Gắn lần đọc kỳ vào hợp đồng {@code newContractId} (hợp đồng đang ở tại ngày đọc, khi lần đọc đã lưu là của khách
     * trước). Đổi thì bỏ xác nhận bất thường của khách trước. Trả {@code true} nếu có gì thay đổi.
     */
    public boolean belongTo(UUID newContractId) {
        if (newContractId.equals(contractId)) {
            return false;
        }
        contractId = newContractId;
        clearConfirmation();
        return true;
    }

    /** Đặt lượng dùng và cờ bất thường đã tính; đổi thì bỏ xác nhận cũ. Trả {@code true} nếu có gì thay đổi. */
    public boolean assess(Long newUsage, boolean newAnomaly) {
        boolean changed = !Objects.equals(usage, newUsage) || anomaly != newAnomaly;
        usage = newUsage;
        anomaly = newAnomaly;
        if (changed) {
            clearConfirmation();
        }
        return changed;
    }

    /** Ghi người và lúc xác nhận cờ bất thường; đã xác nhận thì không đổi gì và trả {@code false}. */
    public boolean confirmAnomaly(String by, Instant at) {
        if (anomalyConfirmedBy != null) {
            return false;
        }
        anomalyConfirmedBy = by;
        anomalyConfirmedAt = at;
        return true;
    }

    private void clearConfirmation() {
        anomalyConfirmedBy = null;
        anomalyConfirmedAt = null;
    }

    public void attachPhoto(UUID fileId) {
        this.photoFileId = fileId;
    }

    public UUID getId() { return id; }
    public UUID getMeterId() { return meterId; }
    public ReadingKind getKind() { return kind; }
    public UUID getContractId() { return contractId; }
    public UUID getPeriodId() { return periodId; }
    public LocalDate getReadingDate() { return readingDate; }
    public long getValue() { return value; }
    public boolean isReplaced() { return replaced; }
    public Long getOldFinalValue() { return oldFinalValue; }
    public Long getNewStartValue() { return newStartValue; }
    public Long getUsage() { return usage; }
    public boolean isAnomaly() { return anomaly; }
    public boolean isAnomalyConfirmed() { return anomalyConfirmedBy != null; }
    public String getAnomalyConfirmedBy() { return anomalyConfirmedBy; }
    public Instant getAnomalyConfirmedAt() { return anomalyConfirmedAt; }
    public UUID getPhotoFileId() { return photoFileId; }
    public UUID getHandoverId() { return handoverId; }
    public Long getVersion() { return version; }
}
