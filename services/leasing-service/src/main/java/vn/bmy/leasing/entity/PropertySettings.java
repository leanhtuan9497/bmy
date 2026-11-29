package vn.bmy.leasing.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;

/**
 * Cài đặt của một cơ sở: ngày đọc đồng hồ (Q-10) và lịch đóng tiền mặc định (Q-01, Q-02). Cơ sở chưa có dòng thì
 * dùng {@link #defaults}, không ghi.
 */
@Entity
@Table(name = "property_settings")
public class PropertySettings extends Auditable {

    /** Ngày đọc đồng hồ mặc định (Q-10, dữ liệu mẫu). */
    public static final int DEFAULT_READING_DAY = 25;

    @Id
    @Column(name = "property_id")
    private UUID propertyId;

    @Column(name = "reading_day", nullable = false)
    private int readingDay;

    @Embedded
    private PaymentScheduleColumns schedule;

    @Version
    private Long version;

    @Transient
    private boolean defaults;

    protected PropertySettings() {
    }

    public PropertySettings(UUID propertyId, int readingDay, PaymentSchedule schedule) {
        this.propertyId = propertyId;
        this.readingDay = readingDay;
        this.schedule = new PaymentScheduleColumns(schedule);
    }

    /** Giá trị mặc định cho cơ sở chưa có dòng; không có phiên bản. */
    public static PropertySettings defaults(UUID propertyId) {
        PropertySettings settings = new PropertySettings(propertyId, DEFAULT_READING_DAY, PaymentSchedule.DEFAULT);
        settings.defaults = true;
        return settings;
    }

    /** Ghi đè các giá trị. Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(int newReadingDay, PaymentSchedule newSchedule) {
        boolean scheduleChanged = schedule.set(newSchedule);
        boolean changed = readingDay != newReadingDay || scheduleChanged;
        this.readingDay = newReadingDay;
        return changed;
    }

    public UUID getPropertyId() { return propertyId; }
    public int getReadingDay() { return readingDay; }
    public PaymentSchedule getSchedule() { return schedule.toSchedule(); }
    public Long getVersion() { return version; }
    public boolean isDefault() { return defaults; }
}
