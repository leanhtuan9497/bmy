package vn.bmy.leasing.controller;

import java.time.YearMonth;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import vn.bmy.leasing.dto.AnomalyConfirmRequest;
import vn.bmy.leasing.dto.PeriodCloseRequest;
import vn.bmy.leasing.dto.PeriodCloseResponse;
import vn.bmy.leasing.dto.PeriodDetailResponse;
import vn.bmy.leasing.dto.PeriodMeterResponse;
import vn.bmy.leasing.dto.PeriodOpenRequest;
import vn.bmy.leasing.dto.PeriodReadingRequest;
import vn.bmy.leasing.dto.PeriodResponse;
import vn.bmy.leasing.dto.PeriodSummaryResponse;
import vn.bmy.leasing.service.BillingPeriodService;
import vn.bmy.leasing.service.PeriodCloseService;
import vn.bmy.leasing.service.PeriodSummaryService;
import vn.bmy.leasing.service.ReadingService;

@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class BillingPeriodController {

    private final BillingPeriodService periods;
    private final ReadingService readings;
    private final PeriodCloseService closer;
    private final PeriodSummaryService summaries;

    public BillingPeriodController(BillingPeriodService periods, ReadingService readings, PeriodCloseService closer,
            PeriodSummaryService summaries) {
        this.periods = periods;
        this.readings = readings;
        this.closer = closer;
        this.summaries = summaries;
    }

    @GetMapping("/v1/properties/{propertyId}/periods")
    public PagedModel<PeriodResponse> list(@PathVariable UUID propertyId,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(periods.list(propertyId, page, size));
    }

    @PostMapping("/v1/properties/{propertyId}/periods")
    @ResponseStatus(HttpStatus.CREATED)
    public PeriodResponse open(@PathVariable UUID propertyId, @Validated @RequestBody PeriodOpenRequest request) {
        return periods.open(propertyId, YearMonth.parse(request.periodMonth()));
    }

    @GetMapping("/v1/periods/{periodId}")
    public PeriodDetailResponse get(@PathVariable UUID periodId) {
        return periods.detail(periodId);
    }

    @GetMapping("/v1/periods/{periodId}/summary")
    public PeriodSummaryResponse summary(@PathVariable UUID periodId) {
        return summaries.summarize(periodId);
    }

    @PostMapping("/v1/periods/{periodId}/close")
    public PeriodCloseResponse close(@PathVariable UUID periodId, @Validated @RequestBody PeriodCloseRequest request) {
        return closer.close(periodId, request.version());
    }

    @PutMapping("/v1/periods/{periodId}/readings/{meterId}")
    public PeriodMeterResponse enter(@PathVariable UUID periodId, @PathVariable UUID meterId,
            @Validated @RequestBody PeriodReadingRequest request) {
        return readings.enter(periodId, meterId, request);
    }

    @PostMapping("/v1/meter-readings/{readingId}/confirm-anomaly")
    public PeriodMeterResponse confirmAnomaly(@PathVariable UUID readingId,
            @Validated @RequestBody AnomalyConfirmRequest request) {
        return readings.confirmAnomaly(readingId, request.version());
    }
}
