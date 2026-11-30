package vn.bmy.leasing.entity;

import java.time.LocalDate;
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
 * Một lần đọc đồng hồ (7.2, Q-18). Ở việc 4 chỉ có lần đọc nhận phòng ({@link ReadingKind#MOVE_IN}): chỉ số lúc khách
 * vào ở, mốc tính điện nước của kỳ đầu của hợp đồng (Q-55). Các cột của lần đọc theo kỳ (kỳ, lượng dùng, bất
 * thường, thay đồng hồ) đã có trong bảng nhưng chưa ánh xạ; việc 5 thêm.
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

    @Column(name = "contract_id", updatable = false)
    private UUID contractId;

    @Column(name = "reading_date", nullable = false)
    private LocalDate readingDate;

    @Column(name = "value", nullable = false)
    private long value;

    @Column(name = "photo_file_id")
    private UUID photoFileId;

    @Version
    private Long version;

    protected MeterReading() {
    }

    public static MeterReading moveIn(UUID meterId, UUID contractId, long value, LocalDate readingDate) {
        MeterReading reading = new MeterReading();
        reading.id = UUID.randomUUID();
        reading.meterId = meterId;
        reading.kind = ReadingKind.MOVE_IN;
        reading.contractId = contractId;
        reading.value = value;
        reading.readingDate = readingDate;
        return reading;
    }

    /** Đổi chỉ số và ngày đọc; trả {@code true} nếu có gì thay đổi. */
    public boolean change(long newValue, LocalDate newDate) {
        boolean changed = value != newValue || !readingDate.equals(newDate);
        value = newValue;
        readingDate = newDate;
        return changed;
    }

    public void attachPhoto(UUID fileId) {
        this.photoFileId = fileId;
    }

    public UUID getId() { return id; }
    public UUID getMeterId() { return meterId; }
    public ReadingKind getKind() { return kind; }
    public UUID getContractId() { return contractId; }
    public LocalDate getReadingDate() { return readingDate; }
    public long getValue() { return value; }
    public UUID getPhotoFileId() { return photoFileId; }
    public Long getVersion() { return version; }
}
