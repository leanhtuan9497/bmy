package vn.bmy.leasing.controller;

import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import vn.bmy.leasing.dto.TenantRequest;
import vn.bmy.leasing.dto.TenantResponse;
import vn.bmy.leasing.dto.TenantSummaryResponse;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.service.FileService;
import vn.bmy.leasing.service.TenantService;

@RestController
@RequestMapping("/v1/tenants")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class TenantController {

    private final TenantService service;
    private final FileService files;

    public TenantController(TenantService service, FileService files) {
        this.service = service;
        this.files = files;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TenantResponse create(@Validated @RequestBody TenantRequest request) {
        return response(service.create(request));
    }

    @GetMapping
    public PagedModel<TenantSummaryResponse> list(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var tenants = service.search(q, page, size);
        var counts = files.attachedCounts(FileOwnerType.TENANT, tenants.map(Tenant::getId).getContent());
        return new PagedModel<>(tenants.map(t -> TenantSummaryResponse.of(t, counts.getOrDefault(t.getId(), 0L))));
    }

    @GetMapping("/{id}")
    public TenantResponse get(@PathVariable UUID id) {
        return response(service.get(id));
    }

    @PutMapping("/{id}")
    public TenantResponse update(@PathVariable UUID id,
            @Validated(TenantRequest.OnUpdate.class) @RequestBody TenantRequest request) {
        return response(service.update(id, request));
    }

    private TenantResponse response(Tenant tenant) {
        return TenantResponse.of(tenant, files.attachedOf(FileOwnerType.TENANT, tenant.getId()));
    }
}
