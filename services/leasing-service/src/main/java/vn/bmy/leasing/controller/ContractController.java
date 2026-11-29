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

import vn.bmy.leasing.dto.ContractCancelRequest;
import vn.bmy.leasing.dto.ContractDraftRequest;
import vn.bmy.leasing.dto.ContractResponse;
import vn.bmy.leasing.dto.ContractSummaryResponse;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.service.ContractService;

/** Hợp đồng nháp: tạo, sửa, hủy, xem, tìm. ADMIN và STAFF (Q-39: nhân viên tạo, sửa nháp kể cả lịch và phí). */
@RestController
@RequestMapping("/v1/contracts")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class ContractController {

    private final ContractService service;

    public ContractController(ContractService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContractResponse create(@Validated @RequestBody ContractDraftRequest request) {
        return service.view(service.createDraft(request).getId());
    }

    @GetMapping
    public PagedModel<ContractSummaryResponse> list(@RequestParam(required = false) UUID propertyId,
            @RequestParam(required = false) ContractStatus status, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(service.list(propertyId, status, q, page, size));
    }

    @GetMapping("/{id}")
    public ContractResponse get(@PathVariable UUID id) {
        return service.view(id);
    }

    @PutMapping("/{id}")
    public ContractResponse update(@PathVariable UUID id,
            @Validated(ContractDraftRequest.OnUpdate.class) @RequestBody ContractDraftRequest request) {
        return service.view(service.updateDraft(id, request).getId());
    }

    @PostMapping("/{id}/cancel")
    public ContractResponse cancel(@PathVariable UUID id, @Validated @RequestBody ContractCancelRequest request) {
        return service.view(service.cancelDraft(id, request.version()).getId());
    }
}
