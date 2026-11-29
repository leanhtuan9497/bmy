package vn.bmy.leasing.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/** Bản ghi một tệp trên kho. Khóa tệp ({@code objectKey}) do {@code FileStorage.newKey} sinh, không chứa dữ liệu cá nhân. */
@Entity
@Table(name = "stored_file")
public class StoredFile extends Auditable {

    @Id
    private UUID id;

    @Column(name = "object_key", nullable = false, updatable = false)
    private String objectKey;

    @Column(nullable = false, updatable = false)
    private String kind;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, updatable = false)
    private FileOwnerType ownerType;

    @Column(name = "owner_id", nullable = false, updatable = false)
    private UUID ownerId;

    private String label;

    @Column(name = "content_type", nullable = false, updatable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private long sizeBytes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FileStatus status;

    @Column(name = "attached_at")
    private Instant attachedAt;

    protected StoredFile() {
    }

    /** Bản ghi mới ở trạng thái {@link FileStatus#PENDING}. */
    public StoredFile(String objectKey, String kind, FileOwnerType ownerType, UUID ownerId, String label,
            String contentType, long sizeBytes) {
        this.id = UUID.randomUUID();
        this.objectKey = objectKey;
        this.kind = kind;
        this.ownerType = ownerType;
        this.ownerId = ownerId;
        this.label = label;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.status = FileStatus.PENDING;
    }

    public void attach(Instant now) {
        this.status = FileStatus.ATTACHED;
        this.attachedAt = now;
    }

    public UUID getId() { return id; }
    public String getObjectKey() { return objectKey; }
    public String getKind() { return kind; }
    public FileOwnerType getOwnerType() { return ownerType; }
    public UUID getOwnerId() { return ownerId; }
    public String getLabel() { return label; }
    public String getContentType() { return contentType; }
    public long getSizeBytes() { return sizeBytes; }
    public FileStatus getStatus() { return status; }
    public Instant getAttachedAt() { return attachedAt; }
}
