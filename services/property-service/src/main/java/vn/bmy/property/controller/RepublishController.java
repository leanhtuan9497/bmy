package vn.bmy.property.controller;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.property.service.RepublishService;

@RestController
public class RepublishController {

    private final RepublishService service;

    public RepublishController(RepublishService service) {
        this.service = service;
    }

    /** 202: sự kiện đã nằm trong bảng chờ gửi, tiến trình đẩy sẽ gửi dần. */
    @PostMapping("/v1/admin/republish")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasRole('ADMIN')")
    public RepublishService.Result republish() {
        return service.republishAll();
    }
}
