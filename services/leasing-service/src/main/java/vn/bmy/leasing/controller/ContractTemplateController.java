package vn.bmy.leasing.controller;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.util.List;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import vn.bmy.leasing.dto.ContractTemplateResponse;
import vn.bmy.leasing.dto.ContractTemplateUploadRequest;
import vn.bmy.leasing.dto.TemplateFieldResponse;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.service.ContractDocumentService;
import vn.bmy.leasing.service.ContractDocumentService.GeneratedDocument;
import vn.bmy.leasing.service.ContractTemplateFields;

/**
 * Mẫu hợp đồng của cơ sở và sinh tệp hợp đồng (kế hoạch 2e, việc 6; Q-49, Q-39). Tải mẫu lên chỉ quản trị; xem mẫu,
 * danh sách trường và sinh tệp: quản trị và nhân viên. Báo xong và xóa mẫu đi qua đường tệp chung
 * ({@code /v1/files/{id}/complete}, {@code DELETE /v1/files/{id}}), quyền kiểm ở {@code FileService}.
 */
@RestController
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class ContractTemplateController {

    static final MediaType DOCX = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document");

    private final ContractDocumentService service;

    public ContractTemplateController(ContractDocumentService service) {
        this.service = service;
    }

    @GetMapping("/v1/contract-template/fields")
    public List<TemplateFieldResponse> fields() {
        return ContractTemplateFields.fields().stream()
                .map(f -> new TemplateFieldResponse(f.name(), f.description(), f.example())).toList();
    }

    @PostMapping("/v1/properties/{propertyId}/contract-template")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicketResponse requestUpload(@PathVariable UUID propertyId,
            @Validated @RequestBody ContractTemplateUploadRequest request) {
        return service.requestTemplateUpload(propertyId, request);
    }

    @GetMapping("/v1/properties/{propertyId}/contract-template")
    public ContractTemplateResponse template(@PathVariable UUID propertyId) {
        return service.template(propertyId);
    }

    /**
     * Tệp DOCX đã điền. Có dữ liệu cá nhân: {@code Cache-Control: no-store}; tên tệp có bản ASCII ({@code filename}) và
     * bản UTF-8 ({@code filename*}, RFC 6266 / RFC 5987). Thân không vào log (dịch vụ không log thân).
     */
    @PostMapping("/v1/contracts/{contractId}/document")
    public ResponseEntity<byte[]> document(@PathVariable UUID contractId) {
        GeneratedDocument document = service.generate(contractId);
        return ResponseEntity.ok()
                .contentType(DOCX)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(document.fileName(), UTF_8).build().toString())
                .cacheControl(CacheControl.noStore())
                .body(document.bytes());
    }
}
