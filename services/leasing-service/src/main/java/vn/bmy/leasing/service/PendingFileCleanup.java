package vn.bmy.leasing.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import vn.bmy.common.files.FileStorage;
import vn.bmy.common.logging.SafeExceptions;
import vn.bmy.leasing.entity.FileStatus;
import vn.bmy.leasing.entity.StoredFile;
import vn.bmy.leasing.repository.StoredFileRepository;

/**
 * Mỗi ngày xóa bản ghi PENDING quá 24 giờ (Q-43) cùng tệp trên kho. Mỗi tệp một giao dịch: khóa dòng, đọc lại xem còn
 * PENDING và quá hạn không, xóa tệp trên kho, rồi xóa bản ghi. {@link FileService#complete} cũng khóa dòng đó, nên tệp
 * vừa được gắn (ATTACHED) không bao giờ bị dọn.
 */
@Component
public class PendingFileCleanup {

    private static final Logger log = LoggerFactory.getLogger(PendingFileCleanup.class);

    static final Duration MAX_PENDING_AGE = Duration.ofHours(24);

    private final StoredFileRepository repository;
    private final FileStorage storage;
    private final TransactionTemplate transaction;

    public PendingFileCleanup(StoredFileRepository repository, FileStorage storage, TransactionTemplate transaction) {
        this.repository = repository;
        this.storage = storage;
        this.transaction = transaction;
    }

    @Scheduled(cron = "${bmy.leasing.pending-file-cleanup-cron:0 15 4 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void run() {
        int removed = runOnce(Instant.now());
        if (removed > 0) {
            log.info("Đã dọn {} tệp chờ quá 24 giờ", removed);
        }
    }

    /**
     * Dọn các bản ghi PENDING có {@code created_at} trước {@code now} quá 24 giờ. Danh sách đọc trước chỉ là ứng viên:
     * tệp nào đã được gắn hay đã bị xóa khi tới lượt thì bỏ qua. Kho lỗi ở tệp nào thì giao dịch của tệp đó quay lại,
     * giữ bản ghi cho lượt sau. Trả số bản ghi đã xóa.
     */
    public int runOnce(Instant now) {
        Instant cutoff = now.minus(MAX_PENDING_AGE);
        int removed = 0;
        for (StoredFile candidate : repository.findByStatusAndCreatedAtBefore(FileStatus.PENDING, cutoff)) {
            UUID id = candidate.getId();
            try {
                if (Boolean.TRUE.equals(transaction.execute(status -> removeIfStillStale(id, cutoff)))) {
                    removed++;
                }
            } catch (RuntimeException e) {
                log.warn("Không dọn được tệp chờ {}: {}", id, SafeExceptions.describe(e));
            }
        }
        return removed;
    }

    /** Trong giao dịch đang mở: khóa dòng; còn PENDING và quá hạn thì xóa tệp trên kho rồi xóa bản ghi. */
    private boolean removeIfStillStale(UUID id, Instant cutoff) {
        return repository.findStalePendingForUpdate(id, cutoff).map(file -> {
            storage.delete(file.getObjectKey());
            repository.delete(file);
            return true;
        }).orElse(false);
    }
}
