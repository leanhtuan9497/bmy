package vn.bmy.leasing.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.HandoverAppendixRequest;
import vn.bmy.leasing.dto.HandoverCompareResponse;
import vn.bmy.leasing.dto.HandoverCreateRequest;
import vn.bmy.leasing.dto.HandoverLockRequest;
import vn.bmy.leasing.dto.HandoverResponse;
import vn.bmy.leasing.dto.HandoverUpdateRequest;
import vn.bmy.leasing.service.HandoverService;

/** Biên bản bàn giao nhận phòng và trả phòng (kế hoạch 2d, việc 3). */
@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class HandoverController {

    private final HandoverService service;

    public HandoverController(HandoverService service) {
        this.service = service;
    }

    @PostMapping("/v1/contracts/{contractId}/handovers")
    @ResponseStatus(HttpStatus.CREATED)
    public HandoverResponse create(@PathVariable UUID contractId, @Validated @RequestBody HandoverCreateRequest request) {
        return service.create(contractId, request);
    }

    @GetMapping("/v1/contracts/{contractId}/handovers")
    public List<HandoverResponse> list(@PathVariable UUID contractId) {
        return service.listByContract(contractId);
    }

    @GetMapping("/v1/contracts/{contractId}/handovers/compare")
    public HandoverCompareResponse compare(@PathVariable UUID contractId) {
        return service.compare(contractId);
    }

    @GetMapping("/v1/handovers/{id}")
    public HandoverResponse get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/v1/handovers/{id}")
    public HandoverResponse update(@PathVariable UUID id, @Validated @RequestBody HandoverUpdateRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/v1/handovers/{id}/lock")
    public HandoverResponse lock(@PathVariable UUID id, @Validated @RequestBody HandoverLockRequest request) {
        return service.lock(id, request);
    }

    @PostMapping("/v1/handovers/{id}/appendices")
    @ResponseStatus(HttpStatus.CREATED)
    public HandoverResponse createAppendix(@PathVariable UUID id,
            @Validated @RequestBody HandoverAppendixRequest request) {
        return service.createAppendix(id, request);
    }
}
