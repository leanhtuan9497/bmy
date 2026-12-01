package vn.bmy.leasing.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.service.RepublishService;

@RestController
public class RepublishController {

    private final RepublishService service;

    public RepublishController(RepublishService service) {
        this.service = service;
    }

    /**
     * 202: sự kiện đã nằm trong bảng chờ gửi, tiến trình đẩy sẽ gửi dần. Thân: số bản ghi đã phát lại theo loại
     * ({@code contracts}, {@code periods}, {@code receivables}, {@code openingBalances}; Q-38).
     */
    @PostMapping("/v1/admin/republish")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('ADMIN')")
    public RepublishService.Result republish() {
        return service.republishAll();
    }
}
