package vn.bmy.common.audit;

import java.util.UUID;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Thực thể thử của {@code TestApplication}: chỉ để kiểm {@link Auditable}. Bảng ở migration V1 của ứng dụng thử. */
@Entity
@Table(name = "audited_thing")
public class AuditedThing extends Auditable {

    @Id
    @GeneratedValue
    private UUID id;

    private String name;

    protected AuditedThing() {
    }

    public AuditedThing(String name) {
        this.name = name;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void rename(String name) {
        this.name = name;
    }
}
