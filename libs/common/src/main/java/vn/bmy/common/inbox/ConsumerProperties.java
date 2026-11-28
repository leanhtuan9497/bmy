package vn.bmy.common.inbox;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình {@code bmy.consumer.*}.
 *
 * @param retryInitial khoảng chờ trước lần thử lại đầu tiên (mặc định {@code 1s}); lần sau gấp 5
 * @param cleanupCron  lịch dọn dấu đã xử lý quá 30 ngày, giờ Việt Nam (mặc định {@code 0 45 3 * * *}: 3 giờ 45 sáng)
 */
@ConfigurationProperties("bmy.consumer")
public record ConsumerProperties(
        @DefaultValue("1s") Duration retryInitial,
        @DefaultValue("0 45 3 * * *") String cleanupCron) {
}
