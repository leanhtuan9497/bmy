package vn.bmy.common.outbox;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;

/** Mỗi ngày xóa các dòng của {@code outbox_event} đã gửi quá 7 ngày. Dòng chưa gửi không bao giờ bị xóa. */
public class OutboxCleanup {

    private static final Logger log = LoggerFactory.getLogger(OutboxCleanup.class);

    private final JdbcTemplate jdbcTemplate;

    public OutboxCleanup(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Scheduled(cron = "${bmy.outbox.cleanup-cron:0 30 3 * * *}", zone = "Asia/Ho_Chi_Minh")
    public int deleteSentOlderThanSevenDays() {
        int deleted = jdbcTemplate.update(
                "delete from outbox_event where sent_at is not null and sent_at < now() - interval '7 days'");
        if (deleted > 0) {
            log.info("Đã xóa {} sự kiện đã gửi quá 7 ngày khỏi outbox_event", deleted);
        }
        return deleted;
    }
}
