package vn.bmy.leasing.controller;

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

import vn.bmy.leasing.dto.SettlementCloseRequest;
import vn.bmy.leasing.dto.SettlementCloseResponse;
import vn.bmy.leasing.dto.SettlementLineRequest;
import vn.bmy.leasing.dto.SettlementLineResponse;
import vn.bmy.leasing.dto.SettlementResponse;
import vn.bmy.leasing.service.SettlementService;

/**
 * Quyết toán trả phòng: xem trước, dòng nhập tay (kế hoạch 2d, việc 6) và chốt (việc 7). ADMIN và STAFF (Q-39); sửa dòng
 * nhập tay sau khi đã chốt chỉ ADMIN, kiểm trong {@link SettlementService} (cần đọc trạng thái dưới khóa hợp đồng).
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class SettlementController {

    private final SettlementService service;

    public SettlementController(SettlementService service) {
        this.service = service;
    }

    @GetMapping("/v1/contracts/{id}/settlement")
    public SettlementResponse preview(@PathVariable UUID id) {
        return service.preview(id);
    }

    @PostMapping("/v1/contracts/{id}/settlement/close")
    public SettlementCloseResponse close(@PathVariable UUID id, @Validated @RequestBody SettlementCloseRequest request) {
        return service.close(id, request.version());
    }

    @PostMapping("/v1/contracts/{id}/settlement/lines")
    @ResponseStatus(HttpStatus.CREATED)
    public SettlementLineResponse addLine(@PathVariable UUID id,
            @Validated @RequestBody SettlementLineRequest request) {
        return service.addLine(id, request);
    }

    @PutMapping("/v1/settlement-lines/{id}")
    public SettlementLineResponse updateLine(@PathVariable UUID id,
            @Validated(SettlementLineRequest.OnUpdate.class) @RequestBody SettlementLineRequest request) {
        return service.updateLine(id, request);
    }

    @DeleteMapping("/v1/settlement-lines/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteLine(@PathVariable UUID id, @RequestParam long version) {
        service.deleteLine(id, version);
    }
}
