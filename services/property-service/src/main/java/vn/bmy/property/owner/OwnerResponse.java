package vn.bmy.property.owner;

import java.util.UUID;

public record OwnerResponse(UUID id, String name, OwnerKind kind, String phone, String email, String bankName,
        String bankAccountNumber, String bankAccountHolder, boolean active) {

    /** @param showBank {@code false} thì ba trường ngân hàng là {@code null} (dành cho STAFF). */
    static OwnerResponse of(Owner o, boolean showBank) {
        return new OwnerResponse(o.getId(), o.getName(), o.getKind(), o.getPhone(), o.getEmail(),
                showBank ? o.getBankName() : null,
                showBank ? o.getBankAccountNumber() : null,
                showBank ? o.getBankAccountHolder() : null,
                o.isActive());
    }
}
