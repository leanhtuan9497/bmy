package vn.bmy.leasing.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.AvailabilityResponse;
import vn.bmy.leasing.dto.OccupancyEntryResponse;
import vn.bmy.leasing.dto.UnitOccupancyResponse;
import vn.bmy.leasing.service.OccupancyService;

/** Lịch phòng chỉ đọc (màn Lịch phòng, dòng kiểm tra lịch của màn Tạo hợp đồng). ADMIN và STAFF. */
@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class OccupancyController {

    private final OccupancyService service;

    public OccupancyController(OccupancyService service) {
        this.service = service;
    }

    @GetMapping("/v1/units/{id}/occupancy")
    public List<OccupancyEntryResponse> unitOccupancy(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.ofUnit(id, from, to);
    }

    @GetMapping("/v1/properties/{id}/occupancy")
    public List<UnitOccupancyResponse> propertyOccupancy(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.ofProperty(id, from, to);
    }

    @GetMapping("/v1/units/{id}/availability")
    public AvailabilityResponse availability(@PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return service.availability(id, from, to);
    }
}
