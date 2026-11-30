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
import vn.bmy.leasing.dto.HandoverPhotoRequest;
import vn.bmy.leasing.dto.HandoverReadingsRequest;
import vn.bmy.leasing.dto.HandoverResponse;
import vn.bmy.leasing.dto.HandoverUpdateRequest;
import vn.bmy.leasing.dto.UploadRequest;
import vn.bmy.leasing.dto.UploadTicketResponse;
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

    /** Thay cả bộ chỉ số đồng hồ của biên bản nháp (nhận phòng: lần đọc nhận phòng; trả phòng: lần đọc trả phòng). */
    @PutMapping("/v1/handovers/{id}/readings")
    public HandoverResponse replaceReadings(@PathVariable UUID id,
            @Validated @RequestBody HandoverReadingsRequest request) {
        return service.replaceReadings(id, request);
    }

    @PostMapping("/v1/handovers/{id}/photos")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicketResponse requestPhoto(@PathVariable UUID id, @Validated @RequestBody HandoverPhotoRequest request) {
        return service.requestPhoto(id, request);
    }

    @PostMapping("/v1/handovers/{id}/signature")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicketResponse requestSignature(@PathVariable UUID id, @Validated @RequestBody UploadRequest request) {
        return service.requestSignature(id, request);
    }

    @PostMapping("/v1/handovers/{id}/appendices")
    @ResponseStatus(HttpStatus.CREATED)
    public HandoverResponse createAppendix(@PathVariable UUID id,
            @Validated @RequestBody HandoverAppendixRequest request) {
        return service.createAppendix(id, request);
    }
}
