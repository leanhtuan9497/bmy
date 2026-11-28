package vn.bmy.common.inbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Mỗi ngày xóa dấu "đã xử lý" quá 30 ngày khỏi {@code processed_event}.
 *
 * <p>Sau 30 ngày, một bản giao trùng của sự kiện đó sẽ được xử lý lại. Điều này vô hại vì bên nhận giữ bản sao
 * luôn kiểm {@link VersionGuard} trước khi ghi.
 */
public class InboxCleanup {

    private static final Logger log = LoggerFactory.getLogger(InboxCleanup.class);

    private final JdbcTemplate jdbcTemplate;

    public InboxCleanup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(cron = "${bmy.consumer.cleanup-cron:0 45 3 * * *}", zone = "Asia/Ho_Chi_Minh")
    public int deleteOlderThanThirtyDays() {
        int deleted = jdbcTemplate.update("delete from processed_event where processed_at < now() - interval '30 days'");
        if (deleted > 0) {
            log.info("Đã xóa {} dấu đã xử lý quá 30 ngày khỏi processed_event", deleted);
        }
        return deleted;
    }
}
