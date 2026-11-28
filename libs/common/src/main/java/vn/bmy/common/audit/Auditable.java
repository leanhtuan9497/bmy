package vn.bmy.common.audit;

import java.time.Instant;

import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;

/**
 * Lớp cha của thực thể JPA có bốn cột kiểm toán: {@code created_at}, {@code created_by}, {@code updated_at},
 * {@code updated_by}.
 *
 * <p>Tự điền khi lưu (cần {@link AuditAutoConfiguration}, bật sẵn khi dịch vụ có JPA): thời điểm là {@link Instant}
 * lúc lưu; người ghi là {@link vn.bmy.common.security.CurrentUser#id()}, tức claim {@code sub} của mã đăng nhập,
 * hoặc {@code system} khi không có người dùng. Khi tạo, hai cột {@code updated_*} bằng hai cột {@code created_*};
 * khi sửa, chỉ hai cột {@code updated_*} đổi. Không có setter: mã nghiệp vụ không tự ghi các cột này.
 *
 * <p>Bảng cần bốn cột: {@code created_at timestamptz not null, created_by text not null,
 * updated_at timestamptz not null, updated_by text not null}.
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class Auditable {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false)
    private String createdBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false)
    private String updatedBy;

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public String getUpdatedBy() {
        return updatedBy;
    }
}
