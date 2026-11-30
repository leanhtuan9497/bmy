package vn.bmy.leasing.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.RecalculateRequest;
import vn.bmy.leasing.dto.ReceivableResponse;
import vn.bmy.leasing.service.RecalculationService;

/**
 * Bản tính: xem theo kỳ, tính lại bằng tay (8.2 "Sửa sai", Q-30). ADMIN và STAFF; tính lại bản đã phát hành chỉ ADMIN,
 * kiểm trong {@link RecalculationService} (cần đọc trạng thái phát hành dưới khóa).
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class ReceivableController {

    private final RecalculationService service;

    public ReceivableController(RecalculationService service) {
        this.service = service;
    }

    @PostMapping("/v1/receivables/{id}/recalculate")
    public ReceivableResponse recalculate(@PathVariable UUID id, @Validated @RequestBody RecalculateRequest request) {
        return service.recalculate(id, request.reason());
    }

    @GetMapping("/v1/periods/{periodId}/receivables")
    public List<ReceivableResponse> ofPeriod(@PathVariable UUID periodId) {
        return service.ofPeriod(periodId);
    }
}
