package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.files.FileStorage;
import vn.bmy.common.security.CurrentUser;
import vn.bmy.leasing.dto.ContractTemplateResponse;
import vn.bmy.leasing.dto.ContractTemplateUploadRequest;
import vn.bmy.leasing.dto.OwnerCopyResponse;
import vn.bmy.leasing.dto.PropertyCopyResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.FileStatus;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.StoredFile;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.exception.DocxTemplateException;
import vn.bmy.leasing.exception.TemplateInvalidException;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.OwnerCopyRepository;
import vn.bmy.leasing.repository.PropertyCopyRepository;
import vn.bmy.leasing.repository.StoredFileRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;
import vn.bmy.leasing.service.ContractTemplateFields.Data;
import vn.bmy.leasing.service.ContractTemplateFields.OccupantLine;
import vn.bmy.leasing.service.PeriodInput.FeeCharge;

/**
 * Mẫu hợp đồng của cơ sở và sinh tệp hợp đồng (kế hoạch 2e, việc 6; Q-49).
 *
 * <p>Sinh tệp: đọc dữ liệu hợp đồng trong một giao dịch chỉ đọc, không khóa bi quan, rồi kết thúc giao dịch; đọc tệp
 * mẫu trên kho và điền ngoài mọi giao dịch, trong giới hạn {@link FillPermits}. Không lưu tệp sinh ra. Mỗi lần sinh một
 * dòng log {@code INFO} chỉ có mã hợp đồng và người sinh.
 */
@Service
public class ContractDocumentService {

    private static final Logger log = LoggerFactory.getLogger(ContractDocumentService.class);

    private static final DateTimeFormatter COMPACT = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** Câu cố định cho khoản điện nước bậc thang (brief việc 6). */
    static final String TIERED_SENTENCE = "theo bảng giá bậc thang của cơ sở";

    /** Tệp DOCX đã điền và tên tệp đề xuất ({@code hop-dong-<mã phòng>-<yyyyMMdd ngày bắt đầu>.docx}). */
    public record GeneratedDocument(String fileName, byte[] bytes) {
    }

    /** Những gì cần để điền, đọc xong trong giao dịch. */
    private record Prepared(UUID contractId, UUID propertyId, UUID templateId, String templateKey,
                            long templateSize, Map<String, String> values, String fileName) {
    }

    private final ContractRepository contracts;
    private final TenantRepository tenants;
    private final UnitCopyRepository units;
    private final PropertyCopyRepository propertyCopies;
    private final OwnerCopyRepository owners;
    private final StoredFileRepository storedFiles;
    private final PeriodInputAssembler assembler;
    private final FileService files;
    private final FileStorage storage;
    private final FillPermits permits;
    private final Clock clock;
    private final TransactionTemplate readOnly;

    public ContractDocumentService(ContractRepository contracts, TenantRepository tenants, UnitCopyRepository units,
            PropertyCopyRepository propertyCopies, OwnerCopyRepository owners, StoredFileRepository storedFiles,
            PeriodInputAssembler assembler, FileService files, FileStorage storage, FillPermits permits, Clock clock,
            PlatformTransactionManager transactionManager) {
        this.contracts = contracts;
        this.tenants = tenants;
        this.units = units;
        this.propertyCopies = propertyCopies;
        this.owners = owners;
        this.storedFiles = storedFiles;
        this.assembler = assembler;
        this.files = files;
        this.storage = storage;
        this.permits = permits;
        this.clock = clock;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    // ---------- mẫu ----------

    /** Vé tải mẫu lên cho cơ sở (chỉ quản trị, kiểm ở bộ điều khiển); nhãn của bản ghi là tên tệp gốc. */
    public UploadTicketResponse requestTemplateUpload(UUID propertyId, ContractTemplateUploadRequest request) {
        return files.requestUpload(FileOwnerType.PROPERTY, propertyId, FileService.KIND_CONTRACT_TEMPLATE,
                request.fileName().strip(), request.contentType(), request.sizeBytes());
    }

    /**
     * Mẫu hiện hành của cơ sở. Không có cơ sở: 404 {@code PROPERTY_NOT_FOUND}; chưa có mẫu: 404
     * {@code TEMPLATE_NOT_FOUND}. {@code fields} đọc lại tệp trên kho (ngoài giao dịch, trong giới hạn
     * {@link FillPermits}); không đọc được thì rỗng, ghi {@code WARN}.
     */
    public ContractTemplateResponse template(UUID propertyId) {
        StoredFile file = readOnly.execute(status -> {
            if (!propertyCopies.exists(propertyId)) {
                throw new DomainException(HttpStatus.NOT_FOUND, "PROPERTY_NOT_FOUND",
                        "Chưa có cơ sở này trong dữ liệu Cho thuê");
            }
            return currentTemplate(propertyId).orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                    "TEMPLATE_NOT_FOUND", "Cơ sở chưa có mẫu hợp đồng"));
        });
        List<String> fields = permits.call("xem mẫu hợp đồng " + file.getId() + " của cơ sở " + propertyId, () -> {
            try {
                return readTemplate(file.getId(), file.getObjectKey(), file.getSizeBytes(), propertyId, null)
                        .map(bytes -> List.copyOf(DocxTemplate.placeholders(bytes))).orElseGet(() -> {
                            log.warn("Không thấy tệp của mẫu hợp đồng {} của cơ sở {} trên kho", file.getId(),
                                    propertyId);
                            return List.of();
                        });
            } catch (DocxTemplateException e) {
                log.warn("Mẫu hợp đồng {} của cơ sở {} không đọc được: {}", file.getId(), propertyId, e.reason());
                return List.of();
            }
        });
        return new ContractTemplateResponse(file.getId(), file.getLabel(), file.getSizeBytes(), file.getAttachedAt(),
                file.getCreatedBy(), fields);
    }

    /** Mã lỗi khi kho tệp lỗi lúc đọc tệp mẫu: 503. */
    public static final String STORAGE_UNAVAILABLE = "STORAGE_UNAVAILABLE";

    /**
     * Đọc tệp mẫu trên kho (tối đa kích thước đã ghi). Không có tệp: rỗng. Kho lỗi (mạng, quyền, tệp lớn hơn kích thước
     * đã ghi...): {@code WARN} chỉ với mã và tên lớp của lỗi, rồi 503 {@value #STORAGE_UNAVAILABLE}, không phải 500.
     */
    private Optional<byte[]> readTemplate(UUID templateId, String key, long size, UUID propertyId, UUID contractId) {
        try {
            return storage.read(key, size);
        } catch (RuntimeException e) {
            log.warn("Kho tệp lỗi khi đọc mẫu hợp đồng {} của cơ sở {}{}: {}", templateId, propertyId,
                    contractId == null ? "" : " (sinh hợp đồng " + contractId + ")", e.getClass().getName());
            throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, STORAGE_UNAVAILABLE,
                    "Kho tệp đang lỗi, chưa đọc được tệp mẫu hợp đồng. Vui lòng thử lại sau ít phút; nếu vẫn lỗi, báo "
                            + "quản trị.");
        }
    }

    private Optional<StoredFile> currentTemplate(UUID propertyId) {
        return storedFiles.findFirstByOwnerTypeAndOwnerIdAndKindAndStatus(FileOwnerType.PROPERTY, propertyId,
                FileService.KIND_CONTRACT_TEMPLATE, FileStatus.ATTACHED);
    }

    // ---------- sinh tệp ----------

    /**
     * Sinh tệp hợp đồng từ mẫu hiện hành của cơ sở. Không có hợp đồng: 404 {@code CONTRACT_NOT_FOUND}; đã hủy: 409
     * {@code CONTRACT_CANCELLED}; cơ sở chưa có mẫu (hay tệp mẫu không còn trên kho): 409 {@code TEMPLATE_NOT_FOUND};
     * mẫu đã lưu không điền được nữa: 409 {@code TEMPLATE_INVALID} kèm {@code reason}; quá nhiều lượt cùng lúc: 503
     * {@code DOCUMENT_BUSY}.
     */
    public GeneratedDocument generate(UUID contractId) {
        Prepared prepared = readOnly.execute(status -> prepare(contractId));
        byte[] bytes = permits.call("sinh hợp đồng " + contractId + " từ mẫu " + prepared.templateId(),
                () -> fill(prepared));
        log.info("Sinh tệp hợp đồng {} bởi {}", contractId, CurrentUser.id());
        return new GeneratedDocument(prepared.fileName(), bytes);
    }

    private Prepared prepare(UUID contractId) {
        Contract contract = contracts.findById(contractId).orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        if (contract.getStatus() == ContractStatus.CANCELLED) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_CANCELLED",
                    "Hợp đồng đã hủy, không sinh tệp hợp đồng");
        }
        StoredFile template = currentTemplate(contract.getPropertyId()).orElseThrow(ContractDocumentService::templateMissing);
        Tenant tenant = tenants.findById(contract.getTenantId()).orElseThrow(
                () -> new IllegalStateException("Hợp đồng trỏ tới khách không tồn tại: " + contractId));
        UnitCopyResponse unit = units.findById(contract.getUnitId()).orElse(null);
        PropertyCopyResponse property = propertyCopies.findById(contract.getPropertyId()).orElse(null);
        OwnerCopyResponse owner = owners.findById(contract.getOwnerId()).orElse(null);
        LocalDate today = LocalDate.now(clock);
        LocalDate start = contract.getStartDate();
        LocalDate priceDate = priceDate(today, start, contract.getEndDate(), contract.getMoveOutDate(),
                contract.getEndedOn());

        List<OccupantLine> occupants = contract.getOccupants().stream()
                .map(o -> new OccupantLine(o.getFullName(), o.getIdNumber(), o.getRelation())).toList();
        Data data = new Data(owner == null ? null : owner.name(), property == null ? null : property.name(),
                property == null ? null : property.address(), unit == null ? null : unit.code(),
                unit == null ? null : unit.name(), tenant.getFullName(), tenant.getIdNumber(),
                tenant.getDateOfBirth(), tenant.getNationality(), tenant.getPhone(), tenant.getEmail(), occupants,
                start, contract.getEndDate(), contract.rentAt(start), contract.getDepositVnd(),
                contract.getSchedule(), feeLines(contract, priceDate), today);
        String fileName = "hop-dong-" + fileNamePart(unit == null ? null : unit.code()) + "-" + start.format(COMPACT)
                + ".docx";
        return new Prepared(contractId, contract.getPropertyId(), template.getId(), template.getObjectKey(),
                template.getSizeBytes(), ContractTemplateFields.values(data), fileName);
    }

    /**
     * Ngày lấy đơn giá phí: ngày sau hơn giữa hôm nay và ngày bắt đầu; rồi lùi về ngày sớm nhất trong ngày kết thúc,
     * ngày trả phòng ({@code moveOutDate}) và ngày kết thúc thật ({@code endedOn}) nếu ngày đó đã trước nó (hợp đồng đã
     * hết hạn, đã trả phòng hay đã kết thúc in phí của ngày cuối cùng còn ở).
     */
    static LocalDate priceDate(LocalDate today, LocalDate start, LocalDate end, LocalDate moveOut, LocalDate endedOn) {
        LocalDate d = today.isAfter(start) ? today : start;
        for (LocalDate last : new LocalDate[] {end, moveOut, endedOn}) {
            if (last != null && last.isBefore(d)) {
                d = last;
            }
        }
        return d;
    }

    private static DomainException templateMissing() {
        return new DomainException(HttpStatus.CONFLICT, "TEMPLATE_NOT_FOUND",
                "Cơ sở chưa có mẫu hợp đồng. Quản trị tải mẫu lên ở màn Cài đặt rồi sinh lại.");
    }

    /**
     * Mỗi khoản phí áp cho hợp đồng tại {@code at} một dòng, theo đúng cách bộ tính hóa đơn kỳ chọn khoản và đơn giá
     * ({@link PeriodInputAssembler#fees}: khoản theo đồng hồ đầu tiên không bị hợp đồng bỏ và chưa ngừng của mỗi loại
     * đồng hồ; phí tháng trừ khoản bị bỏ, đã ngừng hay chưa có giá; đơn giá ghi đè của hợp đồng nếu đã có hiệu lực).
     * Phí cố định số lượng 0 không thu nên không ghi.
     */
    private List<String> feeLines(Contract contract, LocalDate at) {
        PeriodInputAssembler.Fees fees = assembler.fees(contract);
        List<String> lines = new ArrayList<>();
        for (MeterType type : MeterType.values()) {
            fees.meteredFee(type, at).ifPresent(item -> {
                FeeRate rate = fees.rateAt(item, at);
                if (rate == null) {
                    return;
                }
                if (item.getKind() == FeeKind.METERED_TIERED) {
                    lines.add(item.getName() + ": " + TIERED_SENTENCE);
                } else {
                    lines.add(item.getName() + ": " + ContractTemplateFields.money(rate.getUnitPriceVnd()) + " đồng/"
                            + (type == MeterType.ELECTRICITY ? "kWh" : "m³"));
                }
            });
        }
        for (FeeCharge charge : fees.monthlyCharges()) {
            Long price = charge.rateAt().apply(at);
            if (price == null) {
                continue;
            }
            String unitPrice = ContractTemplateFields.money(price);
            if (charge.kind() == FeeKind.PER_HEAD) {
                lines.add(charge.feeName() + ": " + unitPrice + " đồng/người/tháng");
            } else if (charge.quantity() > 0) {
                lines.add(charge.feeName() + ": " + unitPrice + " đồng/tháng"
                        + (charge.quantity() > 1 ? " × " + charge.quantity() : ""));
            }
        }
        return lines;
    }

    /** Mã phòng dùng trong tên tệp: bỏ ký tự cấm trong tên tệp ({@code / \ : * ? " < > |}, ký tự điều khiển). */
    static String fileNamePart(String unitCode) {
        if (unitCode == null || unitCode.isBlank()) {
            return "phong";
        }
        StringBuilder sb = new StringBuilder();
        unitCode.strip().codePoints().forEach(cp -> {
            boolean bad = cp < 0x20 || cp == 0x7F || "/\\:*?\"<>|".indexOf(cp) >= 0
                    || Character.getType(cp) == Character.CONTROL || Character.getType(cp) == Character.SURROGATE;
            sb.append(bad ? "-" : Character.toString(cp));
        });
        return sb.toString();
    }

    /**
     * Ngoài giao dịch: đọc tệp mẫu, điền. Lỗi điền đổi thành 409 {@code TEMPLATE_INVALID} kèm lý do, log WARN mã: lý do
     * của lượt soát lại mẫu nếu mẫu không qua nữa, không thì lý do của chính lỗi điền (ví dụ {@code TOO_LARGE} khi chữ
     * điền vào quá giới hạn), lỗi khác là {@code FILL_FAILED}. Kho lỗi: 503 {@code STORAGE_UNAVAILABLE}.
     */
    private byte[] fill(Prepared p) {
        UUID templateId = p.templateId();
        byte[] template = readTemplate(templateId, p.templateKey(), p.templateSize(), p.propertyId(), p.contractId())
                .orElse(null);
        if (template == null) {
            // Mẫu có thể vừa bị thay bởi một lượt tải mẫu mới (bản ghi và tệp cũ đã xóa): tìm mẫu hiện hành một lần nữa.
            Optional<StoredFile> current = readOnly.execute(status -> currentTemplate(p.propertyId()));
            if (current != null && current.isPresent() && !current.get().getId().equals(templateId)) {
                templateId = current.get().getId();
                template = readTemplate(templateId, current.get().getObjectKey(), current.get().getSizeBytes(),
                        p.propertyId(), p.contractId()).orElse(null);
            }
        }
        if (template == null) {
            log.warn("Không thấy tệp của mẫu hợp đồng {} của cơ sở {} trên kho khi sinh hợp đồng {}", templateId,
                    p.propertyId(), p.contractId());
            throw templateMissing();
        }
        try {
            return DocxTemplate.fill(template, p.values());
        } catch (RuntimeException e) {
            TemplateInvalidException cause;
            try {
                ContractTemplateCheck.check(template, HttpStatus.CONFLICT);
                cause = e instanceof DocxTemplateException rejection
                        ? ContractTemplateCheck.rejected(HttpStatus.CONFLICT, rejection)
                        : new TemplateInvalidException(HttpStatus.CONFLICT, ContractTemplateCheck.FILL_FAILED, List.of(),
                                "Không điền được mẫu.");
            } catch (TemplateInvalidException invalid) {
                cause = invalid;
            }
            log.warn("Mẫu hợp đồng {} của cơ sở {} không điền được cho hợp đồng {}: {}", templateId,
                    p.propertyId(), p.contractId(), cause.getReason());
            throw new TemplateInvalidException(HttpStatus.CONFLICT, cause.getReason(), cause.getFields(),
                    "Mẫu hợp đồng hiện hành của cơ sở không dùng được nữa; nhờ quản trị tải mẫu mới ở màn Cài đặt. "
                            + "Hướng dẫn cho quản trị: " + cause.getMessage());
        }
    }
}
