package vn.bmy.leasing.service;

import java.time.Duration;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vn.bmy.common.files.FileStorage;
import vn.bmy.common.logging.SafeExceptions;
import vn.bmy.leasing.entity.FileStatus;
import vn.bmy.leasing.entity.StoredFile;
import vn.bmy.leasing.repository.StoredFileRepository;

/** Mỗi ngày xóa bản ghi PENDING quá 24 giờ (Q-43) cùng tệp trên kho: xóa tệp trước, rồi mới xóa bản ghi. */
@Component
public class PendingFileCleanup {

    private static final Logger log = LoggerFactory.getLogger(PendingFileCleanup.class);

    static final Duration MAX_PENDING_AGE = Duration.ofHours(24);

    private final StoredFileRepository repository;
    private final FileStorage storage;

    public PendingFileCleanup(StoredFileRepository repository, FileStorage storage) {
        this.repository = repository;
        this.storage = storage;
    }

    @Scheduled(cron = "${bmy.leasing.pending-file-cleanup-cron:0 15 4 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void run() {
        int removed = runOnce(Instant.now());
        if (removed > 0) {
            log.info("Đã dọn {} tệp chờ quá 24 giờ", removed);
        }
    }

    /**
     * Dọn các bản ghi PENDING có {@code created_at} trước {@code now} quá 24 giờ. Kho lỗi ở tệp nào thì giữ bản ghi
     * đó cho lượt sau. Trả số bản ghi đã xóa.
     */
    public int runOnce(Instant now) {
        int removed = 0;
        for (StoredFile file : repository.findByStatusAndCreatedAtBefore(FileStatus.PENDING,
                now.minus(MAX_PENDING_AGE))) {
            try {
                storage.delete(file.getObjectKey());
                repository.delete(file);
                removed++;
            } catch (RuntimeException e) {
                log.warn("Không dọn được tệp chờ {}: {}", file.getId(), SafeExceptions.describe(e));
            }
        }
        return removed;
    }
}
