package vn.bmy.property.entity;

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
import vn.bmy.events.property.OwnerUpserted;
import vn.bmy.property.dto.OwnerRequest;

/** Chủ nhà. Khóa lạc quan theo cột {@code version}; số này cũng là {@code aggregateVersion} của sự kiện. */
@Entity
@Table(name = "owner")
public class Owner extends Auditable {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OwnerKind kind;

    private String phone;
    private String email;

    @Column(name = "bank_name")
    private String bankName;

    @Column(name = "bank_account_number")
    private String bankAccountNumber;

    @Column(name = "bank_account_holder")
    private String bankAccountHolder;

    @Column(nullable = false)
    private boolean active = true;

    @Version
    private Long version;

    protected Owner() {
    }

    public Owner(OwnerRequest request) {
        this.id = UUID.randomUUID();
        apply(request);
    }

    /** Ghi đè mọi trường sửa được bằng nội dung của yêu cầu. Không đổi {@code active}. Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(OwnerRequest request) {
        boolean changed = !Objects.equals(name, request.name().strip()) || kind != request.kind()
                || !Objects.equals(phone, request.phone()) || !Objects.equals(email, request.email())
                || !Objects.equals(bankName, request.bankName())
                || !Objects.equals(bankAccountNumber, request.bankAccountNumber())
                || !Objects.equals(bankAccountHolder, request.bankAccountHolder());
        this.name = request.name().strip();
        this.kind = request.kind();
        this.phone = request.phone();
        this.email = request.email();
        this.bankName = request.bankName();
        this.bankAccountNumber = request.bankAccountNumber();
        this.bankAccountHolder = request.bankAccountHolder();
        return changed;
    }

    public void deactivate() {
        this.active = false;
    }

    /** Dùng lại. Người gọi đã kiểm {@code active} nên chỉ gọi khi đang ngừng (để mỗi lần ghi đúng một lần tăng phiên bản). */
    public void reactivate() {
        this.active = true;
    }

    /** Toàn bộ trạng thái hiện tại, cho sự kiện {@code OwnerUpserted}. */
    public OwnerUpserted toEvent() {
        return new OwnerUpserted(id, name, kind.name(), active);
    }

    public UUID getId() { return id; }
    public String getName() { return name; }
    public OwnerKind getKind() { return kind; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getBankName() { return bankName; }
    public String getBankAccountNumber() { return bankAccountNumber; }
    public String getBankAccountHolder() { return bankAccountHolder; }
    public boolean isActive() { return active; }
    public Long getVersion() { return version; }
}
