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
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

import vn.bmy.property.dto.PropertyRequest;
import vn.bmy.property.dto.PropertyResponse;
import vn.bmy.property.service.PropertyService;

@RestController
@RequestMapping("/v1/properties")
public class PropertyController {

    private final PropertyService service;

    public PropertyController(PropertyService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public PropertyResponse create(@Valid @RequestBody PropertyRequest request) {
        return PropertyResponse.of(service.create(request));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public List<PropertyResponse> list(@RequestParam(required = false) UUID ownerId,
            @RequestParam(required = false) Boolean active) {
        return service.list(ownerId, active).stream().map(PropertyResponse::of).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public PropertyResponse get(@PathVariable UUID id) {
        return PropertyResponse.of(service.get(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public PropertyResponse update(@PathVariable UUID id, @Valid @RequestBody PropertyRequest request) {
        return PropertyResponse.of(service.update(id, request));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public PropertyResponse deactivate(@PathVariable UUID id) {
        return PropertyResponse.of(service.deactivate(id));
    }

    @PostMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public PropertyResponse reactivate(@PathVariable UUID id) {
        return PropertyResponse.of(service.reactivate(id));
    }
}
