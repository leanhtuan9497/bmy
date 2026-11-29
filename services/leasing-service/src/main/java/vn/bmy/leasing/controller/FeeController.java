package vn.bmy.leasing.controller;

import java.time.Clock;
import java.time.LocalDate;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.FeeCreateRequest;
import vn.bmy.leasing.dto.FeeEndRequest;
import vn.bmy.leasing.dto.FeeRateRequest;
import vn.bmy.leasing.dto.FeeRateResponse;
import vn.bmy.leasing.dto.FeeResponse;
import vn.bmy.leasing.dto.FeeUpdateRequest;
import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.service.FeeService;

/** Cấu hình phí: xem (ADMIN, STAFF), thêm, sửa, thêm đơn giá, ngừng (chỉ ADMIN, Q-39). */
@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class FeeController {

    private final FeeService service;
    private final Clock clock;

    public FeeController(FeeService service, Clock clock) {
        this.service = service;
        this.clock = clock;
    }

    @GetMapping("/v1/properties/{propertyId}/fees")
    public List<FeeResponse> list(@PathVariable UUID propertyId,
            @RequestParam(defaultValue = "false") boolean includeEnded) {
        return responses(service.list(propertyId, includeEnded));
    }

    @PostMapping("/v1/properties/{propertyId}/fees")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public FeeResponse create(@PathVariable UUID propertyId, @Validated @RequestBody FeeCreateRequest request) {
        return response(service.create(propertyId, request));
    }

    @PutMapping("/v1/fees/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public FeeResponse update(@PathVariable UUID id, @Validated @RequestBody FeeUpdateRequest request) {
        return response(service.update(id, request));
    }

    @PostMapping("/v1/fees/{id}/rates")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public FeeRateResponse addRate(@PathVariable UUID id, @Validated @RequestBody FeeRateRequest request) {
        return FeeRateResponse.of(service.addRate(id, request));
    }

    @PostMapping("/v1/fees/{id}/end")
    @PreAuthorize("hasRole('ADMIN')")
    public FeeResponse end(@PathVariable UUID id, @Validated @RequestBody FeeEndRequest request) {
        return response(service.end(id, request));
    }

    private FeeResponse response(FeeItem item) {
        return responses(List.of(item)).get(0);
    }

    private List<FeeResponse> responses(List<FeeItem> items) {
        LocalDate today = LocalDate.now(clock);
        var rates = service.ratesOf(items);
        return items.stream().map(i -> FeeResponse.of(i, rates.getOrDefault(i.getId(), List.of()), today)).toList();
    }
}
