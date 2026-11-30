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

import vn.bmy.leasing.dto.MeterCreateRequest;
import vn.bmy.leasing.dto.MeterDeactivateRequest;
import vn.bmy.leasing.dto.MeterResponse;
import vn.bmy.leasing.dto.MoveInReadingResponse;
import vn.bmy.leasing.dto.MoveInReadingsRequest;
import vn.bmy.leasing.dto.MoveInReadingsResponse;
import vn.bmy.leasing.dto.UploadRequest;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.service.MeterService;

@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class MeterController {

    private final MeterService service;

    public MeterController(MeterService service) {
        this.service = service;
    }

    @GetMapping("/v1/units/{unitId}/meters")
    public List<MeterResponse> list(@PathVariable UUID unitId) {
        return service.metersOfUnit(unitId);
    }

    @PostMapping("/v1/units/{unitId}/meters")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public MeterResponse create(@PathVariable UUID unitId, @Validated @RequestBody MeterCreateRequest request) {
        return service.create(unitId, request);
    }

    @PostMapping("/v1/meters/{id}/deactivate")
    @PreAuthorize("hasRole('ADMIN')")
    public MeterResponse deactivate(@PathVariable UUID id, @Validated @RequestBody MeterDeactivateRequest request) {
        return service.deactivate(id, request.version());
    }

    @GetMapping("/v1/contracts/{contractId}/move-in-readings")
    public List<MoveInReadingResponse> moveInReadings(@PathVariable UUID contractId) {
        return service.moveInReadingsOf(contractId);
    }

    @PutMapping("/v1/contracts/{contractId}/move-in-readings")
    public MoveInReadingsResponse replaceMoveIn(@PathVariable UUID contractId,
            @Validated @RequestBody MoveInReadingsRequest request) {
        return service.replaceMoveIn(contractId, request);
    }

    @PostMapping("/v1/meter-readings/{readingId}/photo")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicketResponse requestPhoto(@PathVariable UUID readingId,
            @Validated @RequestBody UploadRequest request) {
        return service.requestPhoto(readingId, request.contentType(), request.sizeBytes());
    }
}
