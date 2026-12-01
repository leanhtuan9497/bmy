package vn.bmy.leasing.controller;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.DownloadUrlResponse;
import vn.bmy.leasing.dto.FileResponse;
import vn.bmy.leasing.dto.UploadRequest;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.service.FileService;

@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class FileController {

    private final FileService service;

    public FileController(FileService service) {
        this.service = service;
    }

    @PostMapping("/v1/tenants/{tenantId}/id-photos")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicketResponse requestIdPhotoUpload(@PathVariable UUID tenantId,
            @Validated @RequestBody UploadRequest request) {
        return service.requestUpload(FileOwnerType.TENANT, tenantId, FileService.KIND_ID_PHOTO, null,
                request.contentType(), request.sizeBytes());
    }

    /** Mẫu hợp đồng chỉ quản trị báo xong được (Q-39); kiểm ở {@link FileService#complete}. */
    @PostMapping("/v1/files/{fileId}/complete")
    public FileResponse complete(@PathVariable UUID fileId, Authentication authentication) {
        return FileResponse.of(service.complete(fileId, isAdmin(authentication)));
    }

    static boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
    }

    /** Đường tải xuống có hạn; không ghi vào log (không log thân trả về, không log đường dẫn đã ký). */
    @GetMapping("/v1/files/{fileId}/download-url")
    public DownloadUrlResponse downloadUrl(@PathVariable UUID fileId) {
        return new DownloadUrlResponse(service.downloadUrl(fileId), Instant.now().plus(service.downloadTtl()));
    }

    @DeleteMapping("/v1/files/{fileId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID fileId, Authentication authentication) {
        service.delete(fileId, isAdmin(authentication));
    }
}
