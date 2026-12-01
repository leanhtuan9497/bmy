package vn.bmy.leasing.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.web.PagedModel;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import vn.bmy.leasing.dto.AttachmentRequest;
import vn.bmy.leasing.dto.AttachmentResponse;
import vn.bmy.leasing.dto.ContractActivateRequest;
import vn.bmy.leasing.dto.ContractActivationResponse;
import vn.bmy.leasing.dto.ContractCancelRequest;
import vn.bmy.leasing.dto.ContractChangeResponse;
import vn.bmy.leasing.dto.ContractDraftRequest;
import vn.bmy.leasing.dto.ContractImportRequest;
import vn.bmy.leasing.dto.ContractImportResponse;
import vn.bmy.leasing.dto.ContractResponse;
import vn.bmy.leasing.dto.ContractScheduleRequest;
import vn.bmy.leasing.dto.ContractSummaryResponse;
import vn.bmy.leasing.dto.ExtendRequest;
import vn.bmy.leasing.dto.FeeOverridesRequest;
import vn.bmy.leasing.dto.MoveOutNoticeRequest;
import vn.bmy.leasing.dto.OccupantsRequest;
import vn.bmy.leasing.dto.OpeningBalanceEditRequest;
import vn.bmy.leasing.dto.RentPeriodRequest;
import vn.bmy.leasing.dto.ResidenceRequest;
import vn.bmy.leasing.dto.ShortenRequest;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.service.ActivationService;
import vn.bmy.leasing.service.ContractImportService;
import vn.bmy.leasing.service.ContractService;
import vn.bmy.leasing.service.FileService;
import vn.bmy.leasing.service.FirstInvoice;
import vn.bmy.leasing.service.FirstInvoicePreviewService;
import vn.bmy.leasing.service.MoveOutService;

/**
 * Hợp đồng: tạo, sửa, hủy nháp, xem, tìm, xem trước hóa đơn đầu, kích hoạt, sửa hợp đồng đang chạy. ADMIN và STAFF
 * (Q-39: nhân viên tạo, sửa nháp kể cả lịch và phí, gia hạn, rút ngắn, người ở cùng, tạm trú, báo trả phòng); giai
 * đoạn giá, lịch và
 * ghi đè phí của hợp đồng đã kích hoạt chỉ ADMIN.
 */
@RestController
@RequestMapping("/v1/contracts")
@PreAuthorize("hasAnyRole('ADMIN', 'STAFF')")
public class ContractController {

    private final ContractService service;
    private final FirstInvoicePreviewService previews;
    private final ActivationService activations;
    private final FileService files;
    private final MoveOutService moveOuts;
    private final ContractImportService imports;

    public ContractController(ContractService service, FirstInvoicePreviewService previews,
            ActivationService activations, FileService files, MoveOutService moveOuts,
            ContractImportService imports) {
        this.imports = imports;
        this.files = files;
        this.moveOuts = moveOuts;
        this.service = service;
        this.previews = previews;
        this.activations = activations;
    }

    /** Xin đường tải lên một tệp của hợp đồng (Q-49); báo xong và tải xuống qua {@code /v1/files/{id}/...}. */
    @PostMapping("/{id}/attachments")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadTicketResponse requestAttachment(@PathVariable UUID id,
            @Validated @RequestBody AttachmentRequest request) {
        return files.requestUpload(FileOwnerType.CONTRACT, id, FileService.KIND_CONTRACT_FILE, request.label(),
                request.contentType(), request.sizeBytes());
    }

    /** Tệp đã tải xong của hợp đồng, theo thứ tự đính kèm. */
    @GetMapping("/{id}/attachments")
    public List<AttachmentResponse> attachments(@PathVariable UUID id) {
        return files.attachedOfContract(id).stream().map(AttachmentResponse::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContractResponse create(@Validated @RequestBody ContractDraftRequest request) {
        return service.view(service.createDraft(request).getId());
    }

    /**
     * Nhập một hợp đồng đang chạy từ trước khi có hệ thống (8.1b; kế hoạch 2e, việc 2): vào thẳng {@code ACTIVE} kèm
     * số dư mở đầu, chỉ số mở đầu và con trỏ phí, không có hóa đơn đầu. Chỉ quản trị (Q-33, Q-39).
     */
    @PostMapping("/import")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ContractImportResponse importContract(@Validated @RequestBody ContractImportRequest request) {
        return imports.importContract(request);
    }

    /**
     * Sửa số dư mở đầu của hợp đồng nhập khi hợp đồng chưa có bản tính nào (kế hoạch 2e, việc 4; Q-32). {@code version}
     * là phiên bản của số dư mở đầu. Chỉ quản trị (Q-39). Trả như nhập: hợp đồng đầy đủ cộng {@code feesChargedThrough}.
     */
    @PutMapping("/{id}/opening-balance")
    @PreAuthorize("hasRole('ADMIN')")
    public ContractImportResponse editOpeningBalance(@PathVariable UUID id,
            @Validated @RequestBody OpeningBalanceEditRequest request) {
        return imports.editOpeningBalance(id, request);
    }

    /**
     * Hủy hợp đồng nhập khi chưa có bản tính nào và chưa có biên bản đã khóa (kế hoạch 2e, việc 4; Q-32). {@code version}
     * là phiên bản của hợp đồng. Chỉ quản trị (Q-39).
     */
    @PostMapping("/{id}/import/cancel")
    @PreAuthorize("hasRole('ADMIN')")
    public ContractResponse cancelImport(@PathVariable UUID id, @Validated @RequestBody ContractCancelRequest request) {
        return imports.cancelImport(id, request.version());
    }

    @GetMapping
    public PagedModel<ContractSummaryResponse> list(@RequestParam(required = false) UUID propertyId,
            @RequestParam(required = false) ContractStatus status, @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return new PagedModel<>(service.list(propertyId, status, q, page, size));
    }

    @GetMapping("/{id}")
    public ContractResponse get(@PathVariable UUID id) {
        return service.view(id);
    }

    @PutMapping("/{id}")
    public ContractResponse update(@PathVariable UUID id,
            @Validated(ContractDraftRequest.OnUpdate.class) @RequestBody ContractDraftRequest request) {
        return service.view(service.updateDraft(id, request).getId());
    }

    @PostMapping("/{id}/cancel")
    public ContractResponse cancel(@PathVariable UUID id, @Validated @RequestBody ContractCancelRequest request) {
        return service.view(service.cancelDraft(id, request.version()).getId());
    }

    /**
     * Kích hoạt nháp (8.1 bước 2 và 3): giữ chỗ trên lịch phòng, lưu bản tính hóa đơn đầu, phát sự kiện. Trả hợp đồng
     * đầy đủ kèm {@code firstReceivable} ({@code null} khi hóa đơn đầu không có dòng nào, Q-51).
     */
    @PostMapping("/{id}/activate")
    public ContractActivationResponse activate(@PathVariable UUID id,
            @Validated @RequestBody ContractActivateRequest request) {
        return activations.activate(id, request.version());
    }

    /**
     * Gia hạn (8.4, Q-26): lùi ngày kết thúc và dòng lịch; {@code newEndDate} null là thành không thời hạn. Sáu thao
     * tác có thể đổi số tiền (gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí, người ở cùng) tự tính lại bản tính
     * chưa phát hành và trả kèm {@code affectedReceivables}: bản đã phát hành mà thay đổi làm khác đi (Q-30).
     */
    @PostMapping("/{id}/extend")
    public ContractChangeResponse extend(@PathVariable UUID id, @Validated @RequestBody ExtendRequest request) {
        return response(service.extend(id, request.newEndDate(), request.version()));
    }

    /** Rút ngắn (8.4, Q-26): không sớm hơn hôm nay và ngày cuối cùng đã tính tiền thuê. */
    @PostMapping("/{id}/shorten")
    public ContractChangeResponse shorten(@PathVariable UUID id, @Validated @RequestBody ShortenRequest request) {
        return response(service.shorten(id, request.newEndDate(), request.version()));
    }

    /** Thêm giai đoạn giá (8.4, Q-20). Chỉ quản trị (Q-39). */
    @PostMapping("/{id}/rent-periods")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public ContractChangeResponse addRentPeriod(@PathVariable UUID id,
            @Validated @RequestBody RentPeriodRequest request) {
        return response(service.addRentPeriod(id, request.effectiveFrom(), request.rentVnd(), request.version()));
    }

    /** Đổi lịch đóng tiền của hợp đồng đang chạy (Q-08). Chỉ quản trị (Q-39); nháp sửa qua {@code PUT /{id}}. */
    @PutMapping("/{id}/payment-schedule")
    @PreAuthorize("hasRole('ADMIN')")
    public ContractChangeResponse changeSchedule(@PathVariable UUID id,
            @Validated @RequestBody ContractScheduleRequest request) {
        return response(service.changeSchedule(id, request.schedule(), request.version()));
    }

    /** Thay danh sách ghi đè phí của hợp đồng đang chạy, giữ lịch sử đơn giá (Q-17). Chỉ quản trị (Q-39). */
    @PutMapping("/{id}/fee-overrides")
    @PreAuthorize("hasRole('ADMIN')")
    public ContractChangeResponse replaceFeeOverrides(@PathVariable UUID id,
            @Validated @RequestBody FeeOverridesRequest request) {
        return response(service.replaceFeeOverrides(id, request.feeOverrides(), request.version()));
    }

    /** Thay danh sách người ở cùng của hợp đồng đang chạy hoặc đã báo trả phòng. */
    @PutMapping("/{id}/occupants")
    public ContractChangeResponse replaceOccupants(@PathVariable UUID id,
            @Validated @RequestBody OccupantsRequest request) {
        return response(service.replaceOccupants(id, request.occupants(), request.version()));
    }

    /**
     * Báo trả phòng (8.5 bước 1): {@code ACTIVE} → {@code NOTICE_GIVEN}. Ngày ra sau ngày kết thúc kéo dòng lịch tới
     * ngày ra (Q-26); không thì dòng lịch giữ nguyên. Trả như gia hạn (kèm {@code affectedReceivables}).
     */
    @PostMapping("/{id}/notice")
    public ContractChangeResponse giveNotice(@PathVariable UUID id,
            @Validated @RequestBody MoveOutNoticeRequest request) {
        return response(moveOuts.giveNotice(id, request.moveOutDate(), request.noticeGivenOn(), request.version()));
    }

    /** Sửa ngày ra hoặc ngày báo của hợp đồng đã báo trả, khi quyết toán chưa chốt. */
    @PutMapping("/{id}/notice")
    public ContractChangeResponse changeNotice(@PathVariable UUID id,
            @Validated @RequestBody MoveOutNoticeRequest request) {
        return response(moveOuts.changeNotice(id, request.moveOutDate(), request.noticeGivenOn(), request.version()));
    }

    /** Hủy báo trả (Q-27): về {@code ACTIVE}, khi quyết toán chưa chốt. */
    @PostMapping("/{id}/notice/cancel")
    public ContractChangeResponse cancelNotice(@PathVariable UUID id,
            @Validated @RequestBody ContractCancelRequest request) {
        return response(moveOuts.cancelNotice(id, request.version()));
    }

    private ContractChangeResponse response(ContractService.Change change) {
        return new ContractChangeResponse(service.view(change.contract().getId()), change.affectedReceivables()
                .stream().map(ContractChangeResponse.AffectedReceivable::of).toList());
    }

    /** Tình trạng tạm trú (Q-50). */
    @PutMapping("/{id}/residence")
    public ContractResponse changeResidence(@PathVariable UUID id, @Validated @RequestBody ResidenceRequest request) {
        return service.view(service.changeResidence(id, request.status(), request.registeredOn(), request.version())
                .getId());
    }

    /** Hóa đơn đầu nếu kích hoạt vào {@code activationDate} (bỏ trống: hôm nay giờ Việt Nam). Chỉ hợp đồng nháp. */
    @GetMapping("/{id}/first-invoice-preview")
    public FirstInvoice firstInvoicePreview(@PathVariable UUID id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate activationDate) {
        return previews.preview(id, activationDate);
    }
}
