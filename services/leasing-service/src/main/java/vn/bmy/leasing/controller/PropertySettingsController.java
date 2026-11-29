package vn.bmy.leasing.controller;

import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.PropertySettingsRequest;
import vn.bmy.leasing.dto.PropertySettingsResponse;
import vn.bmy.leasing.service.PropertySettingsService;

/** Cài đặt cơ sở: xem (ADMIN, STAFF), sửa (chỉ ADMIN, Q-39). */
@RestController
@RequestMapping("/v1/properties/{propertyId}/settings")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class PropertySettingsController {

    private final PropertySettingsService service;

    public PropertySettingsController(PropertySettingsService service) {
        this.service = service;
    }

    @GetMapping
    public PropertySettingsResponse get(@PathVariable UUID propertyId) {
        return PropertySettingsResponse.of(service.get(propertyId));
    }

    @PutMapping
    @PreAuthorize("hasRole('ADMIN')")
    public PropertySettingsResponse put(@PathVariable UUID propertyId,
            @Validated @RequestBody PropertySettingsRequest request) {
        return PropertySettingsResponse.of(service.put(propertyId, request));
    }
}
