package vn.bmy.leasing.service;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.common.files.FileStorage;
import vn.bmy.common.files.FilesProperties;
import vn.bmy.common.files.PresignedUpload;
import vn.bmy.common.files.UploadPolicy;
import vn.bmy.common.security.CurrentUser;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.FileStatus;
import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverStatus;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.StoredFile;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.exception.TemplateInvalidException;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.HandoverRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.PropertyCopyRepository;
import vn.bmy.leasing.repository.StoredFileRepository;

/** Tệp đính kèm: xin đường tải lên, báo xong, tải xuống, xóa. Mọi lời gọi kho đi qua {@link FileStorage}. */
@Service
public class FileService {

    private static final Logger log = LoggerFactory.getLogger(FileService.class);

    public static final String KIND_ID_PHOTO = "id-photo";
    public static final String KIND_CONTRACT_FILE = "contract-file";
    public static final String KIND_METER_PHOTO = "meter-photo";
    public static final String KIND_HANDOVER_PHOTO = "handover-photo";
    public static final String KIND_HANDOVER_SIGNATURE = "handover-signature";
    /** Mẫu hợp đồng của cơ sở (kế hoạch 2e, việc 6): chủ là {@link FileOwnerType#PROPERTY}, nhãn là tên tệp gốc. */
    public static final String KIND_CONTRACT_TEMPLATE = "contract-template";

    /** Số ảnh giấy tờ tối đa của một khách, tính cả ảnh chờ còn hạn tải lên (Q-54). */
    static final int MAX_ID_PHOTOS = 6;

    /** Số ảnh tối đa của một biên bản bàn giao, tính cả ảnh chờ còn hạn tải lên (Q-48, Q-54). */
    static final int MAX_HANDOVER_PHOTOS = 60;

    private final StoredFileRepository repository;
    private final FileStorage storage;
    private final UploadPolicy policy;
    private final FilesProperties properties;
    private final TenantService tenants;
    private final ContractRepository contracts;
    private final MeterReadingRepository meterReadings;
    private final HandoverRepository handovers;
    private final PropertyCopyRepository propertyCopies;
    private final PropertyLock propertyLock;
    private final FillPermits permits;
    private final TransactionTemplate transaction;
    private final Clock clock;

    public FileService(StoredFileRepository repository, FileStorage storage, UploadPolicy policy,
            FilesProperties properties, TenantService tenants, ContractRepository contracts,
            MeterReadingRepository meterReadings, HandoverRepository handovers, PropertyCopyRepository propertyCopies,
            PropertyLock propertyLock, FillPermits permits, TransactionTemplate transaction, Clock clock) {
        this.permits = permits;
        this.transaction = transaction;
        this.propertyCopies = propertyCopies;
        this.propertyLock = propertyLock;
        this.clock = clock;
        this.handovers = handovers;
        this.contracts = contracts;
        this.meterReadings = meterReadings;
        this.repository = repository;
        this.storage = storage;
        this.policy = policy;
        this.properties = properties;
        this.tenants = tenants;
    }

    /** Kiểm chủ thể tồn tại, {@link UploadPolicy#check}, sinh khóa, lưu bản ghi PENDING, ký. */
    @Transactional
    public UploadTicketResponse requestUpload(FileOwnerType ownerType, UUID ownerId, String kind, String label,
            String contentType, long sizeBytes) {
        requireOwner(ownerType, ownerId);
        policy.check(kind, contentType, sizeBytes);
        // Tệp chờ quá hạn đường tải lên không còn tải xong được nữa nên không tính vào giới hạn (Q-54).
        Instant pendingSince = Instant.now(clock).minus(properties.uploadTtl());
        if (KIND_ID_PHOTO.equals(kind) && repository.countAttachedOrRecentPending(ownerType, ownerId, kind,
                pendingSince) >= MAX_ID_PHOTOS) {
            throw new DomainException(HttpStatus.CONFLICT, "FILE_LIMIT_REACHED",
                    "Mỗi khách chỉ có tối đa " + MAX_ID_PHOTOS + " ảnh giấy tờ. Hãy xóa bớt ảnh cũ.");
        }
        if (KIND_HANDOVER_PHOTO.equals(kind) && repository.countAttachedOrRecentPending(ownerType, ownerId, kind,
                pendingSince) >= MAX_HANDOVER_PHOTOS) {
            throw new DomainException(HttpStatus.CONFLICT, "FILE_LIMIT_REACHED",
                    "Mỗi biên bản chỉ có tối đa " + MAX_HANDOVER_PHOTOS + " ảnh. Hãy xóa bớt ảnh cũ.");
        }
        String key = storage.newKey(kind);
        PresignedUpload upload = storage.presignUpload(key, contentType, sizeBytes);
        // Kiểu lưu là kiểu đã chuẩn hóa mà thư viện ký, để bước báo xong so đúng với kho.
        StoredFile file = repository.saveAndFlush(new StoredFile(key, kind, ownerType, ownerId, label,
                upload.headers().get("content-type"), sizeBytes));
        return UploadTicketResponse.of(file.getId(), upload);
    }

    /**
     * Giao diện báo đã tải xong. Không có tệp: 409 {@code FILE_NOT_UPLOADED}. Khác kích thước hay kiểu: xóa tệp, giữ
     * bản ghi PENDING, 409 {@code FILE_MISMATCH}. Khớp: gắn (ATTACHED). Đã ATTACHED: trả nguyên, không đổi gì. Khóa dòng
     * tệp tới hết giao dịch, để chạy lần lượt với {@link PendingFileCleanup}: tệp đã gắn không bị dọn, tệp đã bị dọn thì
     * 404 {@code FILE_NOT_FOUND}.
     *
     * <p>Mẫu hợp đồng ({@link #KIND_CONTRACT_TEMPLATE}, kế hoạch 2e việc 6, vòng sửa 1): xem {@link #completeTemplate}.
     * Loại tệp khác: một giao dịch như trước.
     */
    public StoredFile complete(UUID fileId, boolean admin) {
        StoredFileRepository.OwnerRef ref = repository.findOwnerRef(fileId).orElseThrow(FileService::fileNotFound);
        if (KIND_CONTRACT_TEMPLATE.equals(ref.getKind())) {
            return completeTemplate(fileId, ref.getOwnerId(), admin);
        }
        return transaction.execute(status -> completeLocked(fileId, ref));
    }

    /** {@link #complete} của mọi loại trừ mẫu hợp đồng, trong giao dịch của người gọi. */
    private StoredFile completeLocked(UUID fileId, StoredFileRepository.OwnerRef ref) {
        // Tệp của biên bản: khóa dòng biên bản trước, rồi mới khóa dòng tệp (cùng thứ tự với delete và với việc xóa
        // chữ ký cũ ở linkSignature), nên các đường tệp của một biên bản không bao giờ chết khóa lẫn nhau.
        Handover handover = lockHandoverOf(ref);
        StoredFile file = findForUpdate(fileId);
        if (file.getStatus() == FileStatus.ATTACHED) {
            return file;
        }
        requireUploadedAsDeclared(file);
        if (handover != null && handover.getStatus() != HandoverStatus.DRAFT) {
            // Biên bản khóa xong thì không nhận tệp nữa: bỏ tệp vừa tải lên (bản ghi vẫn PENDING cho lượt dọn, giao
            // dịch này hủy), để không còn tệp mồ côi trên kho.
            storage.delete(file.getObjectKey());
            throw handoverLocked();
        }
        file.attach(Instant.now());
        if (file.getOwnerType() == FileOwnerType.METER_READING) {
            linkMeterPhoto(file);
        } else if (handover != null && KIND_HANDOVER_SIGNATURE.equals(file.getKind())) {
            linkSignature(file, handover);
        }
        repository.flush();
        return file;
    }

    /** Tệp có trên kho và khớp kích thước, kiểu đã khai; không có: 409 {@code FILE_NOT_UPLOADED}; lệch: xóa tệp, 409. */
    private void requireUploadedAsDeclared(StoredFile file) {
        var stat = storage.stat(file.getObjectKey()).orElseThrow(FileService::notUploaded);
        if (stat.sizeBytes() != file.getSizeBytes() || !file.getContentType().equalsIgnoreCase(stat.contentType())) {
            storage.delete(file.getObjectKey());
            throw new DomainException(HttpStatus.CONFLICT, "FILE_MISMATCH",
                    "Tệp đã tải lên không khớp kích thước hoặc kiểu đã khai, đã xóa tệp. Hãy xin đường tải lên mới.");
        }
    }

    private static DomainException notUploaded() {
        return new DomainException(HttpStatus.CONFLICT, "FILE_NOT_UPLOADED",
                "Chưa thấy tệp trên kho. Hãy tải tệp lên rồi báo lại.");
    }

    /**
     * Báo xong một mẫu hợp đồng, hai bước. Chỉ quản trị (403 {@code FORBIDDEN}).
     *
     * <p><b>Bước kiểm</b> (không giao dịch, không giữ khóa nào): đọc bản ghi; đã gắn thì trả nguyên. Kho chưa có tệp:
     * 409 {@code FILE_NOT_UPLOADED}; lệch kích thước, kiểu: xóa tệp, 409 {@code FILE_MISMATCH}. Rồi trong
     * {@link FillPermits} (cùng giới hạn với sinh tệp; hết chờ: 503 {@code DOCUMENT_BUSY}, không gắn gì) đọc tệp và kiểm
     * bằng {@link ContractTemplateCheck}; không hợp lệ thì xóa tệp trên kho, 422 {@code TEMPLATE_INVALID}, bản ghi còn
     * {@code PENDING} cho lượt dọn. Tệp trên kho chỉ ghi một lần (Q-43), nên byte đã kiểm là byte được gắn.
     *
     * <p><b>Bước gắn</b> (một giao dịch ngắn): {@link PropertyLock} của cơ sở rồi khóa dòng tệp (thứ tự khóa chung: khóa
     * cơ sở → tệp); đã gắn (lượt song song cùng tệp) thì trả nguyên; tệp còn trên kho không ({@code stat}); khóa và xóa
     * bản ghi mẫu cũ của cơ sở; gắn. Khóa cơ sở làm hai lượt báo xong mẫu của cùng cơ sở gắn lần lượt, nên luôn còn một
     * mẫu hiện hành. Tệp của mẫu cũ chỉ bị xóa trên kho sau khi giao dịch xác nhận (kho lỗi: log {@code WARN}, tệp mồ
     * côi trên kho, bản ghi đã mất). Vi phạm chỉ mục {@code stored_file_contract_template_uq} (lưới an toàn): 409
     * {@code CONCURRENT_UPDATE}.
     */
    private StoredFile completeTemplate(UUID fileId, UUID propertyId, boolean admin) {
        if (!admin) {
            throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN, "Chỉ quản trị tải được mẫu hợp đồng.");
        }
        StoredFile pending = find(fileId);
        if (pending.getStatus() == FileStatus.ATTACHED) {
            return pending;
        }
        requireUploadedAsDeclared(pending);
        permits.call("kiểm mẫu hợp đồng " + fileId + " của cơ sở " + propertyId, () -> {
            validateTemplate(pending);
            return null;
        });

        Map<UUID, String> removed = new HashMap<>();
        StoredFile attached;
        try {
            attached = transaction.execute(status -> attachTemplate(fileId, propertyId, removed));
        } catch (RuntimeException e) {
            DomainException conflict = templateConflict(e);
            if (conflict != null) {
                throw conflict;
            }
            throw e;
        }
        removed.forEach((id, key) -> {
            try {
                storage.delete(key);
            } catch (RuntimeException e) {
                log.warn("Không xóa được tệp của mẫu hợp đồng cũ {} trên kho: {}", id, e.getClass().getName());
            }
        });
        return attached;
    }

    /**
     * Đọc mẫu (tối đa kích thước đã khai) và kiểm; không hợp lệ thì xóa tệp trên kho rồi ném 422. Kho lỗi khi đọc: 503
     * {@code STORAGE_UNAVAILABLE} (bản ghi còn {@code PENDING}, báo xong lại được).
     */
    private void validateTemplate(StoredFile file) {
        byte[] bytes;
        try {
            bytes = storage.read(file.getObjectKey(), file.getSizeBytes()).orElseThrow(FileService::notUploaded);
        } catch (DomainException e) {
            throw e;
        } catch (RuntimeException e) {
            log.warn("Kho tệp lỗi khi đọc mẫu hợp đồng {} của cơ sở {} để kiểm: {}", file.getId(), file.getOwnerId(),
                    e.getClass().getName());
            throw new DomainException(HttpStatus.SERVICE_UNAVAILABLE, ContractDocumentService.STORAGE_UNAVAILABLE,
                    "Kho tệp đang lỗi, chưa đọc được tệp mẫu vừa tải lên. Vui lòng báo xong lại sau ít phút.");
        }
        try {
            ContractTemplateCheck.check(bytes, HttpStatus.UNPROCESSABLE_ENTITY);
        } catch (TemplateInvalidException e) {
            storage.delete(file.getObjectKey());
            log.info("Từ chối mẫu hợp đồng {} của cơ sở {} bởi {}: {}", file.getId(), file.getOwnerId(),
                    CurrentUser.id(), e.getReason());
            throw e;
        }
    }

    /** Bước gắn của {@link #completeTemplate}, trong giao dịch; {@code removed} nhận mã và khóa kho của mẫu cũ đã xóa. */
    private StoredFile attachTemplate(UUID fileId, UUID propertyId, Map<UUID, String> removed) {
        propertyLock.acquire(propertyId);
        StoredFile file = findForUpdate(fileId);
        if (file.getStatus() == FileStatus.ATTACHED) {
            return file;
        }
        if (storage.stat(file.getObjectKey()).isEmpty()) {
            throw notUploaded();
        }
        for (UUID previous : repository.findAttachedIds(FileOwnerType.PROPERTY, propertyId, KIND_CONTRACT_TEMPLATE)) {
            if (!previous.equals(fileId)) {
                repository.findForUpdate(previous).ifPresent(old -> {
                    repository.delete(old);
                    repository.flush();
                    removed.put(old.getId(), old.getObjectKey());
                    log.info("Xóa tệp {} loại {} của {} {} bởi {}", old.getId(), old.getKind(), old.getOwnerType(),
                            old.getOwnerId(), CurrentUser.id());
                });
            }
        }
        file.attach(Instant.now());
        repository.flush();
        return file;
    }

    /** Vi phạm chỉ mục "một mẫu mỗi cơ sở" thành 409 {@code CONCURRENT_UPDATE}; lỗi khác: {@code null}. */
    static DomainException templateConflict(RuntimeException e) {
        return Constraints.is(e, Constraints.CONTRACT_TEMPLATE_CURRENT)
                ? new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                        Problems.concurrentUpdate().getDetail())
                : null;
    }

    /**
     * Chữ ký vừa tải xong thành chữ ký của biên bản, thay chữ ký cũ: xóa bản ghi và tệp của chữ ký cũ (sau khi biên
     * bản đã trỏ sang chữ ký mới, để khóa ngoại không vướng). Biên bản đã được khóa dòng bởi {@link #complete}.
     */
    private void linkSignature(StoredFile file, Handover handover) {
        UUID previous = handover.getSignatureFileId();
        handover.signWith(file.getId());
        handovers.flush();
        if (previous != null && !previous.equals(file.getId())) {
            repository.findForUpdate(previous).ifPresent(this::remove);
        }
    }

    /**
     * Nếu tệp thuộc một biên bản thì khóa dòng biên bản ({@code for update}) và trả về; không thì {@code null}. Đọc
     * chủ thể bằng truy vấn giá trị (không nạp thực thể tệp), để tệp vẫn được nạp lần đầu bằng truy vấn có khóa. Tệp
     * không có: 404 {@code FILE_NOT_FOUND}.
     */
    private Handover lockHandoverOf(UUID fileId) {
        return lockHandoverOf(repository.findOwnerRef(fileId).orElseThrow(FileService::fileNotFound));
    }

    private Handover lockHandoverOf(StoredFileRepository.OwnerRef ref) {
        if (ref.getOwnerType() != FileOwnerType.HANDOVER) {
            return null;
        }
        return handovers.findForUpdate(ref.getOwnerId()).orElseThrow(FileService::handoverNotFound);
    }

    private static DomainException handoverNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "HANDOVER_NOT_FOUND", "Không tìm thấy biên bản bàn giao");
    }

    private static DomainException handoverLocked() {
        return new DomainException(HttpStatus.CONFLICT, "HANDOVER_LOCKED",
                "Biên bản đã khóa: không thêm hay xóa ảnh, chữ ký. Bổ sung bằng phụ lục.");
    }

    /**
     * Ảnh đồng hồ vừa tải xong thành ảnh của lần đọc, thay ảnh cũ (một ảnh mỗi lần đọc): xóa bản ghi và tệp của ảnh
     * cũ. Khóa dòng lần đọc để hai ảnh báo xong cùng lúc chạy lần lượt (thứ tự khóa: tệp rồi lần đọc). Lần đọc đã
     * không còn: 404 {@code READING_NOT_FOUND}, tệp vẫn {@code PENDING} cho lượt dọn.
     */
    private void linkMeterPhoto(StoredFile file) {
        // Thứ tự khóa: tệp mới, tệp cũ, rồi lần đọc (như DELETE tệp cũ: tệp rồi lần đọc qua khóa ngoại). Ảnh cũ đọc
        // bằng truy vấn giá trị (không nạp lần đọc) để khóa nó trước khi khóa dòng lần đọc.
        meterReadings.findPhotoFileId(file.getOwnerId()).filter(id -> !id.equals(file.getId()))
                .ifPresent(repository::findForUpdate);
        MeterReading reading = meterReadings.findForUpdate(file.getOwnerId()).orElseThrow(FileService::readingNotFound);
        UUID previous = reading.getPhotoFileId();
        reading.attachPhoto(file.getId());
        meterReadings.flush();
        if (previous != null && !previous.equals(file.getId())) {
            repository.findForUpdate(previous).ifPresent(this::remove);
        }
    }

    private static DomainException readingNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "READING_NOT_FOUND", "Không tìm thấy lần đọc đồng hồ");
    }

    /** Đường tải xuống. Chỉ tệp ATTACHED; PENDING: 409 {@code FILE_NOT_READY}. */
    @Transactional(readOnly = true)
    public URI downloadUrl(UUID fileId) {
        StoredFile file = find(fileId);
        if (file.getStatus() != FileStatus.ATTACHED) {
            throw new DomainException(HttpStatus.CONFLICT, "FILE_NOT_READY", "Tệp chưa tải lên xong");
        }
        return storage.presignDownload(file.getObjectKey());
    }

    public Duration downloadTtl() {
        return properties.downloadTtl();
    }

    /**
     * Xóa bản ghi rồi xóa tệp trên kho; kho lỗi thì cả hai cùng quay lại (bản ghi còn nguyên). Khóa dòng tệp như
     * {@link #complete}, nên chạy lần lượt với lượt dọn tệp chờ.
     */
    @Transactional
    public void delete(UUID fileId, boolean admin) {
        Handover handover = lockHandoverOf(fileId);   // biên bản trước, tệp sau (xem complete)
        StoredFile file = findForUpdate(fileId);
        if (!admin && KIND_CONTRACT_FILE.equals(file.getKind())
                && findContractStatus(file.getOwnerId()) != ContractStatus.DRAFT) {
            // Q-53: hợp đồng đã ký là chứng cứ, chỉ quản trị xóa được tệp của hợp đồng không còn nháp.
            throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN,
                    "Tệp của hợp đồng đã kích hoạt chỉ quản trị mới xóa được.");
        }
        if (!admin && KIND_CONTRACT_TEMPLATE.equals(file.getKind())) {
            // Q-39: mẫu hợp đồng là cấu hình của cơ sở, chỉ quản trị.
            throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN, "Chỉ quản trị xóa được mẫu hợp đồng.");
        }
        if (handover != null) {
            // Ảnh và chữ ký của biên bản: quản trị và nhân viên xóa được khi còn nháp; đã khóa thì không ai xóa được.
            if (handover.getStatus() != HandoverStatus.DRAFT) {
                throw handoverLocked();
            }
            if (file.getId().equals(handover.getSignatureFileId())) {
                handover.clearSignature();
                handovers.flush();
            }
        }
        remove(file);
    }

    /** Xóa bản ghi rồi tệp trên kho (kho lỗi thì cả hai quay lại); dòng tệp đã được khóa. */
    void remove(StoredFile file) {
        repository.delete(file);
        repository.flush();
        storage.delete(file.getObjectKey());
        // Không ghi tên tệp, nhãn, khóa trên kho hay dữ liệu cá nhân (Q-53).
        log.info("Xóa tệp {} loại {} của {} {} bởi {}", file.getId(), file.getKind(), file.getOwnerType(),
                file.getOwnerId(), CurrentUser.id());
    }

    /**
     * Khóa dòng các tệp (theo mã, thứ tự cố định) trước khi xóa các lần đọc giữ chúng: thứ tự khóa là tệp rồi lần đọc,
     * như {@code DELETE /v1/files/{id}} (xóa tệp làm khóa ngoại cập nhật dòng lần đọc). Tệp không còn thì bỏ qua.
     */
    @Transactional
    public void lockForRemoval(Collection<UUID> fileIds) {
        fileIds.stream().sorted().forEach(repository::findForUpdate);
    }

    /**
     * Xóa ảnh của một lần đọc sắp bị bỏ (không kiểm quyền: do nghiệp vụ gọi, không phải người dùng chọn tệp). Không có
     * bản ghi thì không làm gì.
     */
    @Transactional
    public void deleteQuietly(UUID fileId) {
        repository.findForUpdate(fileId).ifPresent(this::remove);
    }

    @Transactional(readOnly = true)
    public List<StoredFile> attachedOf(FileOwnerType ownerType, UUID ownerId) {
        return repository.findByOwnerTypeAndOwnerIdAndStatusOrderByAttachedAtAscIdAsc(ownerType, ownerId,
                FileStatus.ATTACHED);
    }

    /** Ảnh đã tải xong của các biên bản, theo mã biên bản; mỗi danh sách theo thứ tự tải lên. */
    @Transactional(readOnly = true)
    public Map<UUID, List<StoredFile>> attachedPhotosOfHandovers(Collection<UUID> handoverIds) {
        Map<UUID, List<StoredFile>> result = new HashMap<>();
        if (handoverIds.isEmpty()) {
            return result;
        }
        repository.findByOwnerTypeAndOwnerIdInAndKindAndStatusOrderByAttachedAtAscIdAsc(FileOwnerType.HANDOVER,
                handoverIds, KIND_HANDOVER_PHOTO, FileStatus.ATTACHED)
                .forEach(f -> result.computeIfAbsent(f.getOwnerId(), id -> new ArrayList<>()).add(f));
        return result;
    }

    /** Số tệp ATTACHED của từng chủ thể; chủ thể không có tệp thì thiếu trong kết quả (coi như 0). */
    @Transactional(readOnly = true)
    public Map<UUID, Long> attachedCounts(FileOwnerType ownerType, Collection<UUID> ownerIds) {
        Map<UUID, Long> counts = new HashMap<>();
        if (ownerIds.isEmpty()) {
            return counts;
        }
        for (Object[] row : repository.countAttachedByOwner(ownerType, ownerIds)) {
            counts.put((UUID) row[0], (Long) row[1]);
        }
        return counts;
    }

    private StoredFile find(UUID fileId) {
        return repository.findById(fileId).orElseThrow(FileService::fileNotFound);
    }

    /** Như {@link #find}, và khóa dòng ({@code for update}) tới hết giao dịch. */
    private StoredFile findForUpdate(UUID fileId) {
        return repository.findForUpdate(fileId).orElseThrow(FileService::fileNotFound);
    }

    private static DomainException fileNotFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "FILE_NOT_FOUND", "Không tìm thấy tệp");
    }

    /** Tệp đã tải xong của hợp đồng (mọi trạng thái hợp đồng); không có hợp đồng: 404 {@code CONTRACT_NOT_FOUND}. */
    @Transactional(readOnly = true)
    public List<StoredFile> attachedOfContract(UUID contractId) {
        findContractStatus(contractId);
        return attachedOf(FileOwnerType.CONTRACT, contractId);
    }

    /**
     * Chủ thể phải tồn tại. Hợp đồng: 404 {@code CONTRACT_NOT_FOUND} khi không có, 409 {@code CONTRACT_CANCELLED} khi
     * đã hủy; mọi trạng thái khác đính tệp được (Q-49).
     */
    private void requireOwner(FileOwnerType ownerType, UUID ownerId) {
        switch (ownerType) {
            case TENANT -> tenants.get(ownerId);
            case CONTRACT -> {
                if (findContractStatus(ownerId) == ContractStatus.CANCELLED) {
                    throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_CANCELLED",
                            "Hợp đồng đã hủy, không đính thêm tệp");
                }
            }
            case METER_READING -> {
                if (!meterReadings.existsById(ownerId)) {
                    throw readingNotFound();
                }
            }
            case HANDOVER -> {
                // Chỉ biên bản nháp nhận thêm ảnh, chữ ký (kể cả phụ lục nháp).
                Handover handover = handovers.findById(ownerId).orElseThrow(FileService::handoverNotFound);
                if (handover.getStatus() != HandoverStatus.DRAFT) {
                    throw handoverLocked();
                }
            }
            case PROPERTY -> {
                if (!propertyCopies.exists(ownerId)) {
                    throw new DomainException(HttpStatus.NOT_FOUND, "PROPERTY_NOT_FOUND",
                            "Chưa có cơ sở này trong dữ liệu Cho thuê");
                }
            }
        }
    }

    private ContractStatus findContractStatus(UUID contractId) {
        return contracts.findById(contractId).orElseThrow(
                () -> new DomainException(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"))
                .getStatus();
    }
}
