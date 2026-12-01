package vn.bmy.leasing.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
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

/**
 * Biên bản bàn giao của một hợp đồng (8.1 bước 4, 8.5 bước 2, Q-48). {@code parentId} null là biên bản chính (mỗi
 * hợp đồng một biên bản chính mỗi loại, ràng buộc {@code handover_main_uq}); có giá trị là phụ lục của biên bản chính
 * đã khóa. Nháp sửa được; đã khóa thì chỉ đọc. Việc kiểm trạng thái hợp đồng và phiên bản làm ở
 * {@code HandoverService}.
 */
@Entity
@Table(name = "handover")
public class Handover extends Auditable {

    @Id
    private UUID id;

    @Column(name = "contract_id", nullable = false, updatable = false)
    private UUID contractId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private HandoverKind kind;

    @Column(name = "parent_id", updatable = false)
    private UUID parentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private HandoverStatus status = HandoverStatus.DRAFT;

    @Column(name = "performed_on", nullable = false)
    private LocalDate performedOn;

    private String notes;

    @Column(name = "signature_file_id")
    private UUID signatureFileId;

    @Column(name = "locked_at")
    private Instant lockedAt;

    @Column(name = "locked_by")
    private String lockedBy;

    @Column(name = "lock_note")
    private String lockNote;

    /**
     * Số lần thay danh sách hạng mục. Danh sách là phía "mappedBy" nên đổi riêng nó không làm {@code @Version} nhảy;
     * cột này đổi theo để mọi lần thay hạng mục đều tăng phiên bản đúng một lần.
     */
    @Column(name = "items_revision", nullable = false)
    private int itemsRevision;

    /** Như {@link #itemsRevision}, cho bộ chỉ số đồng hồ (lưu ở {@code meter_reading}). */
    @Column(name = "readings_revision", nullable = false)
    private int readingsRevision;

    /**
     * Biên bản nhận phòng bổ sung của hợp đồng nhập (kế hoạch 2e, việc 3; Q-33): ghi chú bắt buộc, không mang chỉ số
     * đồng hồ. Chỉ biên bản chính loại nhận phòng.
     */
    @Column(nullable = false, updatable = false)
    private boolean supplementary;

    @Version
    private Long version;

    @OneToMany(mappedBy = "handover", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<HandoverItem> items = new ArrayList<>();

    protected Handover() {
    }

    public Handover(UUID contractId, HandoverKind kind, UUID parentId, LocalDate performedOn) {
        this.id = UUID.randomUUID();
        this.contractId = contractId;
        this.kind = kind;
        this.parentId = parentId;
        this.performedOn = performedOn;
    }

    /**
     * Biên bản nhận phòng bổ sung (chính, loại nhận phòng) của hợp đồng nhập, với ghi chú {@code notes} không trống
     * (người gọi đã kiểm; {@code handover_supplementary_note_ck} giữ lần cuối).
     */
    public static Handover supplementaryCheckIn(UUID contractId, LocalDate performedOn, String notes) {
        Handover handover = new Handover(contractId, HandoverKind.CHECK_IN, null, performedOn);
        handover.supplementary = true;
        handover.notes = notes.strip();
        return handover;
    }

    /** Ghi chú lúc lập (biên bản thường; trống thì không lưu). */
    public void initialNotes(String notes) {
        this.notes = notes == null || notes.isBlank() ? null : notes.strip();
    }

    /** Điền hạng mục lúc tạo, giữ thứ tự. */
    public void addItems(List<HandoverItem.Value> values) {
        for (HandoverItem.Value value : values) {
            items.add(new HandoverItem(this, items.size(), value));
        }
    }

    /**
     * Ghi đè ngày lập, ghi chú và cả danh sách hạng mục (giữ thứ tự gửi lên). Trả {@code true} nếu có gì thay đổi; không
     * đổi thì không động tới thực thể.
     */
    public boolean apply(LocalDate performedOn, String notes, List<HandoverItem.Value> values) {
        String normalizedNotes = notes == null || notes.isBlank() ? null : notes.strip();
        boolean itemsChanged = !values.equals(itemValues());
        if (this.performedOn.equals(performedOn) && Objects.equals(this.notes, normalizedNotes) && !itemsChanged) {
            return false;
        }
        this.performedOn = performedOn;
        this.notes = normalizedNotes;
        if (itemsChanged) {
            items.clear();
            addItems(values);
            this.itemsRevision++;
        }
        return true;
    }

    /** Bộ chỉ số đồng hồ của biên bản vừa đổi: tăng phiên bản đúng một lần. */
    public void readingsChanged() {
        this.readingsRevision++;
    }

    /** Chữ ký vừa tải xong thành chữ ký của biên bản (thay chữ ký cũ nếu có). */
    public void signWith(UUID fileId) {
        this.signatureFileId = fileId;
    }

    /** Bỏ chữ ký (xóa tệp chữ ký khi biên bản còn nháp). */
    public void clearSignature() {
        this.signatureFileId = null;
    }

    /**
     * Khóa. Phải có chữ ký hoặc ghi chú không trống (người gọi đã kiểm; {@code handover_lock_ck} giữ lần cuối); ghi
     * chú trống thì không lưu.
     */
    public void lock(String lockNote, Instant at, String by) {
        this.status = HandoverStatus.LOCKED;
        this.lockNote = lockNote == null || lockNote.isBlank() ? null : lockNote.strip();
        this.lockedAt = at;
        this.lockedBy = by;
    }

    public List<HandoverItem.Value> itemValues() {
        return items.stream().map(HandoverItem::toValue).toList();
    }

    public UUID getId() { return id; }
    public UUID getContractId() { return contractId; }
    public HandoverKind getKind() { return kind; }
    public UUID getParentId() { return parentId; }
    public HandoverStatus getStatus() { return status; }
    public LocalDate getPerformedOn() { return performedOn; }
    public String getNotes() { return notes; }
    public UUID getSignatureFileId() { return signatureFileId; }
    public Instant getLockedAt() { return lockedAt; }
    public String getLockedBy() { return lockedBy; }
    public String getLockNote() { return lockNote; }
    public boolean isSupplementary() { return supplementary; }
    public Long getVersion() { return version; }
    public List<HandoverItem> getItems() { return List.copyOf(items); }
}
