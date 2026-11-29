package vn.bmy.property.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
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

import vn.bmy.property.dto.OwnerRequest;
import vn.bmy.property.dto.OwnerResponse;
import vn.bmy.property.service.OwnerService;

@RestController
@RequestMapping("/v1/owners")
public class OwnerController {

    private final OwnerService service;

    public OwnerController(OwnerService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public OwnerResponse create(@Valid @RequestBody OwnerRequest request, Authentication auth) {
        return OwnerResponse.of(service.create(request), isAdmin(auth));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public List<OwnerResponse> list(@RequestParam(required = false) Boolean active, Authentication auth) {
        boolean admin = isAdmin(auth);
        return service.list(active).stream().map(o -> OwnerResponse.of(o, admin)).toList();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
    public OwnerResponse get(@PathVariable UUID id, Authentication auth) {
        return OwnerResponse.of(service.get(id), isAdmin(auth));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public OwnerResponse update(@PathVariable UUID id, @Valid @RequestBody OwnerRequest request,
            Authentication auth) {
        return OwnerResponse.of(service.update(id, request), isAdmin(auth));
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public OwnerResponse deactivate(@PathVariable UUID id, Authentication auth) {
        return OwnerResponse.of(service.deactivate(id), isAdmin(auth));
    }

    @PostMapping("/{id}/reactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public OwnerResponse reactivate(@PathVariable UUID id, Authentication auth) {
        return OwnerResponse.of(service.reactivate(id), isAdmin(auth));
    }

    /** Chỉ ADMIN thấy tài khoản ngân hàng. */
    private static boolean isAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }
}
