package vn.bmy.leasing.entity;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;
import vn.bmy.leasing.dto.TenantRequest;

/** Khách thuê. Khóa lạc quan theo cột {@code version}. */
@Entity
@Table(name = "tenant")
public class Tenant extends Auditable {

    @Id
    private UUID id;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String phone;
    private String email;

    @Column(name = "id_number")
    private String idNumber;

    @Column(name = "date_of_birth")
    private LocalDate dateOfBirth;

    private String nationality;

    @Column(name = "search_text", nullable = false)
    private String searchText;

    @Version
    private Long version;

    protected Tenant() {
    }

    public Tenant(TenantRequest request) {
        this.id = UUID.randomUUID();
        apply(request);
    }

    /** Ghi đè mọi trường sửa được. Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(TenantRequest request) {
        String newName = request.fullName().strip();
        String newPhone = normalizePhone(request.phone());
        String newEmail = blankToNull(request.email());
        String newIdNumber = blankToNull(request.idNumber());
        String newNationality = blankToNull(request.nationality());
        boolean changed = !Objects.equals(fullName, newName) || !Objects.equals(phone, newPhone)
                || !Objects.equals(email, newEmail) || !Objects.equals(idNumber, newIdNumber)
                || !Objects.equals(dateOfBirth, request.dateOfBirth())
                || !Objects.equals(nationality, newNationality);
        this.fullName = newName;
        this.phone = newPhone;
        this.email = newEmail;
        this.idNumber = newIdNumber;
        this.dateOfBirth = request.dateOfBirth();
        this.nationality = newNationality;
        this.searchText = fold(newPhone == null ? newName : newName + " " + newPhone);
        return changed;
    }

    /** Bỏ khoảng trắng, dấu chấm và gạch khỏi số điện thoại; rỗng thành {@code null}. */
    public static String normalizePhone(String phone) {
        return phone == null ? null : blankToNull(phone.replaceAll("[\\s.\\-]", ""));
    }

    /** Chữ thường, bỏ dấu tiếng Việt ({@code đ} thành {@code d}), cắt khoảng trắng đầu cuối. */
    public static String fold(String text) {
        String lower = text.strip().toLowerCase(Locale.ROOT);
        return Normalizer.normalize(lower, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").replace('đ', 'd');
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    public UUID getId() { return id; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getEmail() { return email; }
    public String getIdNumber() { return idNumber; }
    public LocalDate getDateOfBirth() { return dateOfBirth; }
    public String getNationality() { return nationality; }
    public Long getVersion() { return version; }
}
