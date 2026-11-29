package vn.bmy.leasing.controller;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.dto.OwnerCopyResponse;
import vn.bmy.leasing.dto.PropertyCopyResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.repository.OwnerCopyRepository;
import vn.bmy.leasing.repository.PropertyCopyRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/** Đọc bản sao chủ nhà, cơ sở, phòng. Quyền: mặc định của thư viện (ADMIN, STAFF). */
@RestController
public class PropertyCopyController {

    private final OwnerCopyRepository owners;
    private final PropertyCopyRepository properties;
    private final UnitCopyRepository units;

    public PropertyCopyController(OwnerCopyRepository owners, PropertyCopyRepository properties,
                                  UnitCopyRepository units) {
        this.owners = owners;
        this.properties = properties;
        this.units = units;
    }

    @GetMapping("/v1/owners/{id}")
    OwnerCopyResponse owner(@PathVariable UUID id) {
        return owners.findById(id).orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "OWNER_NOT_FOUND",
                "Chưa có chủ nhà này trong dữ liệu Cho thuê"));
    }

    @GetMapping("/v1/properties/{id}")
    PropertyCopyResponse property(@PathVariable UUID id) {
        return properties.findById(id).orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                "PROPERTY_NOT_FOUND", "Chưa có cơ sở này trong dữ liệu Cho thuê"));
    }

    /** Đồ đạc đã về mà phòng chưa về: vẫn 404 (đồ đạc được giữ, hiện ra khi {@code UnitUpserted} tới). */
    @GetMapping("/v1/units/{id}")
    UnitCopyResponse unit(@PathVariable UUID id) {
        return units.findById(id).orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND, "UNIT_NOT_FOUND",
                "Chưa có phòng này trong dữ liệu Cho thuê"));
    }
}
