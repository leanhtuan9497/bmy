package vn.bmy.property.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import vn.bmy.property.dto.UnitItemRequest;
import vn.bmy.property.dto.UnitRequest;
import vn.bmy.property.dto.UnitResponse;
import vn.bmy.property.service.UnitService;

@RestController
public class UnitController {

    private final UnitService service;

    public UnitController(UnitService service) {
        this.service = service;
    }

    @PostMapping("/v1/properties/{propertyId}/units")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public UnitResponse create(@PathVariable UUID propertyId, @Valid @RequestBody UnitRequest request) {
        return service.create(propertyId, request);
    }

    @GetMapping("/v1/properties/{propertyId}/units")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public List<UnitResponse> list(@PathVariable UUID propertyId) {
        return service.list(propertyId);
    }

    @GetMapping("/v1/units/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public UnitResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/v1/units/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public UnitResponse update(@PathVariable UUID id, @Valid @RequestBody UnitRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/v1/units/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public UnitResponse deactivate(@PathVariable UUID id) {
        return service.deactivate(id);
    }

    @PostMapping("/v1/units/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public UnitResponse reactivate(@PathVariable UUID id) {
        return service.reactivate(id);
    }

    /** Thay toàn bộ danh mục đồ đạc. STAFF làm được: đây là việc hằng ngày, không phải cấu hình. */
    @PutMapping("/v1/units/{id}/items")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public List<UnitResponse.Item> replaceItems(@PathVariable UUID id,
            @RequestBody @Size(max = 200, message = "Tối đa 200 món đồ") List<@NotNull @Valid UnitItemRequest> items) {
        return service.replaceItems(id, items);
    }

    @GetMapping("/v1/units/{id}/items")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public List<UnitResponse.Item> items(@PathVariable UUID id) {
        return service.items(id);
    }
}
