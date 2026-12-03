package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.common.security.CurrentUser;
import vn.bmy.leasing.dto.HandoverAppendixRequest;
import vn.bmy.leasing.dto.HandoverCompareResponse;
import vn.bmy.leasing.dto.HandoverCreateRequest;
import vn.bmy.leasing.dto.HandoverItemRequest;
import vn.bmy.leasing.dto.HandoverLockRequest;
import vn.bmy.leasing.dto.HandoverPhotoRequest;
import vn.bmy.leasing.dto.HandoverReadingResponse;
import vn.bmy.leasing.dto.HandoverReadingsRequest;
import vn.bmy.leasing.dto.HandoverResponse;
import vn.bmy.leasing.dto.HandoverUpdateRequest;
import vn.bmy.leasing.dto.UploadRequest;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverItem;
import vn.bmy.leasing.entity.HandoverKind;
import vn.bmy.leasing.entity.HandoverStatus;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.HandoverRepository;
import vn.bmy.leasing.repository.UnitItemsCopyRepository;

/**
 * Biên bản bàn giao (8.1 bước 4, 8.5 bước 2, Q-13, Q-48). Biên bản không đổi dòng hợp đồng, không phát sự kiện, không
 * khóa cơ sở: một biên bản lập lệch với trạng thái hợp đồng đổi cùng lúc là vô hại, nên trạng thái hợp đồng chỉ đọc
 * thường khi lập. Sửa, khóa tải biên bản rồi so phiên bản rõ ràng (Q-41; {@code @Version} bắt phần còn lại).
 *
 * <p>Lập: nhận phòng khi hợp đồng {@code ACTIVE} hoặc {@code NOTICE_GIVEN}; trả phòng chỉ khi {@code NOTICE_GIVEN}
 * (đang {@code ACTIVE}: 409 {@code CONTRACT_NOT_NOTICE_GIVEN}); trạng thái khác: 409 {@code CONTRACT_NOT_ACTIVE}.
 * Phụ lục và đọc thì mọi trạng thái; sửa biên bản đã có không xét trạng thái hợp đồng; khóa biên bản chính trả phòng
 * đòi hợp đồng {@code NOTICE_GIVEN} ({@link #lock}, phán quyết R10), các biên bản khác khóa ở mọi trạng thái.
 */
@Service
public class HandoverService {

    static final String HANDOVER_NOT_FOUND = "HANDOVER_NOT_FOUND";
    static final String HANDOVER_EXISTS = "HANDOVER_EXISTS";
    static final String HANDOVER_LOCKED = "HANDOVER_LOCKED";
    static final String HANDOVER_NOT_LOCKED = "HANDOVER_NOT_LOCKED";
    static final String HANDOVER_LOCK_NOTE_REQUIRED = "HANDOVER_LOCK_NOTE_REQUIRED";

    static final String HANDOVER_INCOMPLETE = "HANDOVER_INCOMPLETE";
    static final String SUPPLEMENTARY_NOTE_REQUIRED = "SUPPLEMENTARY_NOTE_REQUIRED";
    static final String HANDOVER_SUPPLEMENTARY_NO_READINGS = "HANDOVER_SUPPLEMENTARY_NO_READINGS";

    private final HandoverRepository handovers;
    private final ContractRepository contracts;
    private final UnitItemsCopyRepository unitItems;
    private final FileService files;
    private final MeterService meters;
    private final Clock clock;

    public HandoverService(HandoverRepository handovers, ContractRepository contracts,
            UnitItemsCopyRepository unitItems, FileService files, MeterService meters, Clock clock) {
        this.handovers = handovers;
        this.contracts = contracts;
        this.unitItems = unitItems;
        this.files = files;
        this.meters = meters;
        this.clock = clock;
    }

    /**
     * Lập biên bản chính. Hạng mục: nhận phòng chép từ bản sao đồ đạc của phòng (không có bản sao thì rỗng); trả phòng
     * chép từ biên bản nhận phòng đã khóa của hợp đồng nếu có, không thì từ bản sao đồ đạc. Đã có biên bản chính cùng
     * loại: 409 {@code HANDOVER_EXISTS} (cả khi hai yêu cầu đua nhau: ràng buộc {@code handover_main_uq}). Nhận phòng
     * trên hợp đồng nhập là biên bản bổ sung (kế hoạch 2e, việc 3; Q-33): ghi chú bắt buộc (400
     * {@code SUPPLEMENTARY_NOTE_REQUIRED}, kiểm trước {@code HANDOVER_EXISTS}), không nhận chỉ số.
     */
    @Transactional
    public HandoverResponse create(UUID contractId, HandoverCreateRequest request) {
        // Khóa dòng hợp đồng (lần nạp đầu; chưa giữ khóa biên bản nào nên hợp đồng trước là đúng thứ tự): lập biên bản
        // chạy lần lượt với hủy hợp đồng nhập, không lọt biên bản lên hợp đồng đang bị hủy (kế hoạch 2e, việc 4, vòng
        // sửa 1). Sau đó chỉ chèn biên bản mới, không khóa biên bản có sẵn nào.
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        requireStatusFor(contract, request.kind());
        LocalDate performedOn = performedOn(request.performedOn());
        boolean supplementary = contract.isImported() && request.kind() == HandoverKind.CHECK_IN;
        if (supplementary) {
            requireSupplementaryNote(request.notes());
        }
        if (handovers.existsByContractIdAndKindAndParentIdIsNull(contractId, request.kind())) {
            throw exists();
        }
        Handover handover;
        if (supplementary) {
            handover = Handover.supplementaryCheckIn(contractId, performedOn, request.notes());
        } else {
            handover = new Handover(contractId, request.kind(), null, performedOn);
            handover.initialNotes(request.notes());
        }
        handover.addItems(initialItems(contract, request.kind()));
        try {
            handovers.saveAndFlush(handover);
        } catch (DataIntegrityViolationException e) {
            if (Constraints.is(e, Constraints.HANDOVER_MAIN)) {
                throw exists();
            }
            throw e;
        }
        return HandoverResponse.of(handover, List.of());
    }

    /**
     * Sửa biên bản nháp (cả phụ lục): ngày lập, ghi chú, thay cả danh sách hạng mục. Thứ tự kiểm: có biên bản (404),
     * phiên bản (409 {@code CONCURRENT_UPDATE}), còn nháp (409 {@code HANDOVER_LOCKED}), ngày lập không ở tương lai
     * (400). Không có gì đổi: 200, không ghi, phiên bản giữ nguyên.
     *
     * <p>Khóa: dòng biên bản ({@code for update}) ngay ở lần nạp đầu (đợt sửa cuối kế hoạch 2e), đúng thứ tự chung biên
     * bản → hợp đồng; sau đó không khóa gì khác (không đụng dòng hợp đồng, kỳ hay tệp). Trước đây nạp không khóa rồi mới
     * chờ khóa khi ghi, nên có thể chết khóa với hủy hợp đồng nhập (khóa biên bản rồi hợp đồng); nay hai bên chạy lần lượt.
     */
    @Transactional
    public HandoverResponse update(UUID id, HandoverUpdateRequest request) {
        Handover handover = handovers.findForUpdate(id).orElseThrow(HandoverService::notFound);
        requireVersion(handover, request.version());
        requireDraft(handover);
        LocalDate performedOn = performedOn(request.performedOn());
        if (handover.isSupplementary()) {
            requireSupplementaryNote(request.notes());
        }
        List<HandoverItem.Value> values = request.items().stream().map(HandoverItemRequest::toValue).toList();
        if (handover.apply(performedOn, request.notes(), values)) {
            handovers.flush();
        }
        return respond(handover);
    }

    /**
     * Khóa biên bản bằng chữ ký đã tải lên, hoặc bằng ghi chú không trống (ví dụ "khách không ký"); có chữ ký thì không
     * cần ghi chú. Thứ tự kiểm: 404, phiên bản (409), còn nháp (409 {@code HANDOVER_LOCKED}), chữ ký hay ghi chú (400
     * {@code HANDOVER_LOCK_NOTE_REQUIRED}); rồi với biên bản <b>chính</b> trả phòng: hợp đồng còn {@code NOTICE_GIVEN}
     * (409 {@code CONTRACT_NOT_NOTICE_GIVEN}; phán quyết R10) và có lần đọc trả phòng cho mọi đồng hồ đang dùng của
     * phòng (409 {@code HANDOVER_INCOMPLETE}, nêu đồng hồ thiếu; phòng không có đồng hồ thì không đòi). Nhận phòng và phụ
     * lục không đòi chỉ số; mọi biên bản: hợp đồng đã hủy thì 409 {@code CONTRACT_NOT_ACTIVE} (hủy hợp đồng nhập, kế
     * hoạch 2e việc 4).
     *
     * <p>Khóa: dòng biên bản ({@code for update}, lần nạp đầu) rồi dòng hợp đồng ({@code for update}, lần nạp đầu), đúng
     * thứ tự chung biên bản → hợp đồng. Hủy báo trả giữ dòng hợp đồng rồi đọc
     * trạng thái biên bản (không khóa): hoặc hủy thấy biên bản đã khóa (409), hoặc khóa thấy hợp đồng không còn "đã báo
     * trả" (409); không bao giờ còn biên bản trả phòng đã khóa trên hợp đồng đã hủy báo trả.
     */
    @Transactional
    public HandoverResponse lock(UUID id, HandoverLockRequest request) {
        Handover handover = handovers.findForUpdate(id).orElseThrow(HandoverService::notFound);
        requireVersion(handover, request.version());
        requireDraft(handover);
        boolean hasNote = request.lockNote() != null && !request.lockNote().isBlank();
        if (!hasNote && handover.getSignatureFileId() == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, HANDOVER_LOCK_NOTE_REQUIRED,
                    "Cần chữ ký của khách hoặc ghi chú khóa (ví dụ: khách không ký)");
        }
        // Dòng hợp đồng (for update, lần nạp đầu; thứ tự biên bản → hợp đồng) với mọi biên bản: hủy hợp đồng nhập khóa
        // các biên bản trước rồi mới khóa hợp đồng, nên hoặc hủy thấy biên bản đã khóa (409), hoặc khóa thấy hợp đồng
        // đã hủy (409 CONTRACT_NOT_ACTIVE; kế hoạch 2e, việc 4).
        Contract contract = contracts.findForUpdate(handover.getContractId()).orElseThrow(() ->
                new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        if (contract.getStatus() == ContractStatus.CANCELLED) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Hợp đồng đã hủy, không khóa biên bản được");
        }
        if (handover.getKind() == HandoverKind.CHECK_OUT && handover.getParentId() == null) {
            if (contract.getStatus() != ContractStatus.NOTICE_GIVEN) {
                throw new DomainException(HttpStatus.CONFLICT, MoveOutService.CONTRACT_NOT_NOTICE_GIVEN,
                        "Chỉ khóa biên bản trả phòng khi hợp đồng đang ở trạng thái đã báo trả phòng");
            }
            requireAllMoveOutReadings(contract);
        }
        handover.lock(request.lockNote(), Instant.now(clock), CurrentUser.id());
        handovers.flush();
        return respond(handover);
    }

    private void requireAllMoveOutReadings(Contract contract) {
        List<Meter> missing = meters.metersMissingMoveOut(contract.getId(), contract.getUnitId());
        if (!missing.isEmpty()) {
            throw new DomainException(HttpStatus.CONFLICT, HANDOVER_INCOMPLETE,
                    "Chưa có chỉ số trả phòng của: " + missing.stream()
                            .map(m -> m.getType() + " (" + m.getLabel() + ")").collect(Collectors.joining(", ")));
        }
    }

    /**
     * Thay cả bộ chỉ số đồng hồ của biên bản nháp. Nhận phòng: lần đọc nhận phòng của hợp đồng, qua đúng đường của
     * {@link MeterService#replaceMoveIn}; trả phòng: lần đọc trả phòng ({@link MeterService#replaceMoveOutOfHandover}).
     * Ngày đọc là ngày lập biên bản. Thứ tự kiểm: 404, phiên bản (409), còn nháp (409 {@code HANDOVER_LOCKED}), là biên
     * bản chính (phụ lục: 400 {@code VALIDATION_FAILED}). Có ghi thì phiên bản biên bản tăng đúng một; gửi lại đúng như
     * đang lưu: 200, không ghi.
     */
    @Transactional
    public HandoverResponse replaceReadings(UUID id, HandoverReadingsRequest request) {
        // Khóa dòng biên bản đầu giao dịch: hai lần gửi cùng lúc chạy lần lượt, lần sau thấy phiên bản đã đổi (409).
        // Thứ tự khóa: biên bản rồi hợp đồng (replaceMoveIn), như tệp của biên bản (FileService).
        Handover handover = handovers.findForUpdate(id).orElseThrow(HandoverService::notFound);
        requireVersion(handover, request.version());
        requireDraft(handover);
        if (handover.getParentId() != null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Chỉ số đồng hồ ghi trên biên bản chính, không ghi trên phụ lục");
        }
        if (handover.isSupplementary()) {
            throw new DomainException(HttpStatus.CONFLICT, HANDOVER_SUPPLEMENTARY_NO_READINGS,
                    "Biên bản nhận phòng bổ sung không ghi chỉ số: chỉ số mở đầu của hợp đồng nhập là mốc tính tiền,"
                            + " sửa ở màn Nhập hợp đồng, chỉ quản trị");
        }
        if (handover.getKind() == HandoverKind.CHECK_IN) {
            if (request.readings().stream().anyMatch(r -> r.replaced() != null || r.oldFinalValue() != null
                    || r.newStartValue() != null)) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                        "Chỉ số nhận phòng không có thay đồng hồ");
            }
        }
        boolean changed;
        try {
            changed = handover.getKind() == HandoverKind.CHECK_IN
                    ? meters.replaceMoveInOfHandover(handover.getContractId(), handover.getId(),
                            handover.getPerformedOn(), request.readings())
                    : meters.replaceMoveOutOfHandover(handover.getContractId(), handover.getId(),
                            handover.getPerformedOn(), request.readings());
        } catch (DataIntegrityViolationException e) {
            // Chỗ dựa cuối nếu hai lần ghi vẫn gặp nhau: ràng buộc duy nhất của lần đọc trả phòng.
            if (Constraints.is(e, Constraints.METER_READING_MOVE_OUT)) {
                throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                        Problems.concurrentUpdate().getDetail());
            }
            throw e;
        }
        if (changed) {
            handover.readingsChanged();
            handovers.flush();
        }
        return respond(handover);
    }

    /** Xin đường tải lên cho một ảnh của biên bản nháp, gắn với khu vực {@code area} (nhãn của tệp). */
    @Transactional
    public UploadTicketResponse requestPhoto(UUID id, HandoverPhotoRequest request) {
        return files.requestUpload(FileOwnerType.HANDOVER, id, FileService.KIND_HANDOVER_PHOTO,
                request.area().strip(), request.contentType(), request.sizeBytes());
    }

    /** Xin đường tải lên cho chữ ký của biên bản nháp; chữ ký báo xong thay chữ ký cũ. */
    @Transactional
    public UploadTicketResponse requestSignature(UUID id, UploadRequest request) {
        return files.requestUpload(FileOwnerType.HANDOVER, id, FileService.KIND_HANDOVER_SIGNATURE, null,
                request.contentType(), request.sizeBytes());
    }

    /**
     * Lập phụ lục (Q-48) trên biên bản chính đã khóa: biên bản nháp có {@code parentId}, cùng loại, không chép hạng
     * mục. Biên bản chính còn nháp: 409 {@code HANDOVER_NOT_LOCKED}; phụ lục của phụ lục: 400
     * {@code VALIDATION_FAILED}. Mọi trạng thái hợp đồng.
     */
    @Transactional
    public HandoverResponse createAppendix(UUID parentId, HandoverAppendixRequest request) {
        Handover parent = load(parentId);
        if (parent.getParentId() != null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Phụ lục chỉ lập trên biên bản chính");
        }
        if (parent.getStatus() != HandoverStatus.LOCKED) {
            throw new DomainException(HttpStatus.CONFLICT, HANDOVER_NOT_LOCKED,
                    "Biên bản chính chưa khóa: sửa thẳng trên biên bản, không cần phụ lục");
        }
        Handover appendix = new Handover(parent.getContractId(), parent.getKind(), parent.getId(),
                performedOn(request == null ? null : request.performedOn()));
        handovers.saveAndFlush(appendix);
        return HandoverResponse.of(appendix, List.of());
    }

    /** Một biên bản kèm phụ lục. */
    @Transactional(readOnly = true)
    public HandoverResponse get(UUID id) {
        return respond(load(id));
    }

    /** Biên bản chính của hợp đồng (nhận phòng trước), mỗi biên bản kèm phụ lục. Mọi trạng thái hợp đồng. */
    @Transactional(readOnly = true)
    public List<HandoverResponse> listByContract(UUID contractId) {
        requireContract(contractId);
        List<Handover> all = handovers.findByContractIdOrderByCreatedAtAscIdAsc(contractId);
        Map<UUID, List<Handover>> appendicesOf = all.stream().filter(h -> h.getParentId() != null)
                .collect(Collectors.groupingBy(Handover::getParentId));
        return all.stream().filter(h -> h.getParentId() == null)
                .sorted((a, b) -> a.getKind().compareTo(b.getKind()))
                .map(h -> view(h, appendicesOf.getOrDefault(h.getId(), List.of()))).toList();
    }

    /**
     * So biên bản chính nhận phòng với trả phòng (phụ lục không tính). Không có biên bản nào: 404
     * {@code HANDOVER_NOT_FOUND}; chỉ có một bên: so sánh một phía.
     */
    @Transactional(readOnly = true)
    public HandoverCompareResponse compare(UUID contractId) {
        requireContract(contractId);
        Optional<Handover> checkIn = handovers.findByContractIdAndKindAndParentIdIsNull(contractId,
                HandoverKind.CHECK_IN);
        Optional<Handover> checkOut = handovers.findByContractIdAndKindAndParentIdIsNull(contractId,
                HandoverKind.CHECK_OUT);
        if (checkIn.isEmpty() && checkOut.isEmpty()) {
            throw notFound();
        }
        List<HandoverItem> inItems = checkIn.map(Handover::getItems).orElse(List.of());
        Map<String, Deque<HandoverItem>> outByKey = new LinkedHashMap<>();
        for (HandoverItem item : checkOut.map(Handover::getItems).orElse(List.of())) {
            outByKey.computeIfAbsent(key(item), k -> new ArrayDeque<>()).add(item);
        }
        List<HandoverCompareResponse.Line> lines = new ArrayList<>();
        for (HandoverItem in : inItems) {
            Deque<HandoverItem> candidates = outByKey.get(key(in));
            HandoverItem out = candidates == null ? null : candidates.pollFirst();
            lines.add(out == null ? line(in, null) : line(in, out));
        }
        outByKey.values().forEach(rest -> rest.forEach(out -> lines.add(line(null, out))));
        return new HandoverCompareResponse(contractId, checkIn.map(Handover::getId).orElse(null),
                checkOut.map(Handover::getId).orElse(null), lines);
    }

    private static HandoverCompareResponse.Line line(HandoverItem in, HandoverItem out) {
        HandoverItem named = in != null ? in : out;
        HandoverCompareResponse.Side inSide = in == null ? null
                : new HandoverCompareResponse.Side(in.getQuantity(), in.getCondition());
        HandoverCompareResponse.Side outSide = out == null ? null
                : new HandoverCompareResponse.Side(out.getQuantity(), out.getCondition());
        if (in == null || out == null) {
            return new HandoverCompareResponse.Line(named.getArea(), named.getName(), inSide, outSide,
                    in == null ? "CHECK_OUT_ONLY" : "CHECK_IN_ONLY", false);
        }
        boolean changed = in.getQuantity() != out.getQuantity()
                || !normalize(in.getCondition()).equals(normalize(out.getCondition()));
        return new HandoverCompareResponse.Line(named.getArea(), named.getName(), inSide, outSide, "BOTH", changed);
    }

    /** Khóa ghép (khu vực, tên) đã cắt khoảng trắng và hạ chữ thường. */
    private static String key(HandoverItem item) {
        return normalize(item.getArea()) + "\u0000" + normalize(item.getName());
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }

    private List<HandoverItem.Value> initialItems(Contract contract, HandoverKind kind) {
        if (kind == HandoverKind.CHECK_OUT) {
            Optional<Handover> checkIn = handovers.findByContractIdAndKindAndParentIdIsNull(contract.getId(),
                    HandoverKind.CHECK_IN).filter(h -> h.getStatus() == HandoverStatus.LOCKED);
            if (checkIn.isPresent()) {
                return checkIn.get().itemValues();
            }
        }
        return unitItems.find(contract.getUnitId()).stream()
                .map(i -> new HandoverItem.Value(null, i.name(), i.quantity(), i.condition(), null)).toList();
    }

    private static void requireStatusFor(Contract contract, HandoverKind kind) {
        ContractStatus status = contract.getStatus();
        if (status == ContractStatus.NOTICE_GIVEN) {
            return;
        }
        if (status != ContractStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Chỉ lập biên bản cho hợp đồng đang có hiệu lực hoặc đã báo trả phòng");
        }
        if (kind == HandoverKind.CHECK_OUT) {
            throw new DomainException(HttpStatus.CONFLICT, MoveOutService.CONTRACT_NOT_NOTICE_GIVEN,
                    "Biên bản trả phòng chỉ lập cho hợp đồng đã báo trả phòng");
        }
    }

    /** Biên bản bổ sung (Q-33): ghi chú không trống, không thì 400 {@code SUPPLEMENTARY_NOTE_REQUIRED}. */
    private static void requireSupplementaryNote(String notes) {
        if (notes == null || notes.isBlank()) {
            throw new DomainException(HttpStatus.BAD_REQUEST, SUPPLEMENTARY_NOTE_REQUIRED,
                    "Biên bản nhận phòng bổ sung của hợp đồng nhập phải có ghi chú (vì sao lập sau, tình trạng lúc lập)");
        }
    }

    /** Ngày lập: bỏ trống là hôm nay; sau hôm nay: 400 {@code VALIDATION_FAILED}. */
    private LocalDate performedOn(LocalDate requested) {
        LocalDate today = LocalDate.now(clock);
        if (requested == null) {
            return today;
        }
        if (requested.isAfter(today)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Ngày lập biên bản không được sau hôm nay");
        }
        return requested;
    }

    private HandoverResponse respond(Handover handover) {
        List<Handover> appendices = handover.getParentId() != null ? List.of()
                : handovers.findByContractIdOrderByCreatedAtAscIdAsc(handover.getContractId()).stream()
                        .filter(h -> handover.getId().equals(h.getParentId())).toList();
        return view(handover, appendices);
    }

    /** Biên bản kèm ảnh theo khu vực (của nó và của phụ lục) và chỉ số đồng hồ (của biên bản chính). */
    private HandoverResponse view(Handover handover, List<Handover> appendices) {
        List<UUID> ids = new ArrayList<>();
        ids.add(handover.getId());
        appendices.forEach(a -> ids.add(a.getId()));
        // Biên bản bổ sung không mang chỉ số: lần đọc nhận phòng của hợp đồng nhập là chỉ số mở đầu, không thuộc nó.
        List<HandoverReadingResponse> readings = handover.getParentId() != null || handover.isSupplementary()
                ? List.of() : meters.readingsOfHandover(handover.getContractId(), handover.getKind());
        return HandoverResponse.of(handover, appendices, files.attachedPhotosOfHandovers(ids), readings);
    }

    private Handover load(UUID id) {
        return handovers.findById(id).orElseThrow(HandoverService::notFound);
    }

    private void requireContract(UUID contractId) {
        if (!contracts.existsById(contractId)) {
            throw new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng");
        }
    }

    private static void requireVersion(Handover handover, Long version) {
        if (!handover.getVersion().equals(version)) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
    }

    private static void requireDraft(Handover handover) {
        if (handover.getStatus() != HandoverStatus.DRAFT) {
            throw new DomainException(HttpStatus.CONFLICT, HANDOVER_LOCKED,
                    "Biên bản đã khóa: bổ sung bằng phụ lục, không sửa được");
        }
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, HANDOVER_NOT_FOUND, "Không tìm thấy biên bản bàn giao");
    }

    private static DomainException exists() {
        return new DomainException(HttpStatus.CONFLICT, HANDOVER_EXISTS,
                "Hợp đồng đã có biên bản chính loại này; muốn bổ sung hãy lập phụ lục");
    }
}
