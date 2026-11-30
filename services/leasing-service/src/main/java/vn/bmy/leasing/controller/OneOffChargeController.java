package vn.bmy.leasing.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.OneOffChargeRequest;
import vn.bmy.leasing.dto.OneOffChargeResponse;
import vn.bmy.leasing.service.OneOffChargeService;

@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class OneOffChargeController {

    private final OneOffChargeService service;

    public OneOffChargeController(OneOffChargeService service) {
        this.service = service;
    }

    @PostMapping("/v1/contracts/{contractId}/one-off-charges")
    @ResponseStatus(HttpStatus.CREATED)
    public OneOffChargeResponse add(@PathVariable UUID contractId, @Validated @RequestBody OneOffChargeRequest request) {
        return service.add(contractId, request);
    }

    @PutMapping("/v1/one-off-charges/{id}")
    public OneOffChargeResponse update(@PathVariable UUID id,
            @Validated(OneOffChargeRequest.OnUpdate.class) @RequestBody OneOffChargeRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/v1/one-off-charges/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id, @RequestParam long version) {
        service.delete(id, version);
    }

    @GetMapping("/v1/periods/{periodId}/one-off-charges")
    public List<OneOffChargeResponse> list(@PathVariable UUID periodId) {
        return service.listByPeriod(periodId);
    }
}
