package vn.bmy.common.outbox;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Cấu hình {@code bmy.outbox.*}.
 *
 * @param relayEnabled  bật tiến trình đẩy theo lịch (mặc định {@code true}; test đặt {@code false} và tự gọi {@code relayOnce()})
 * @param relayInterval khoảng nghỉ giữa hai lượt đẩy (mặc định {@code 1s})
 * @param cleanupCron   lịch dọn dòng đã gửi quá 7 ngày, giờ Việt Nam (mặc định {@code 0 30 3 * * *}: 3 giờ 30 sáng)
 */
@ConfigurationProperties("bmy.outbox")
public record OutboxProperties(
        @DefaultValue("true") boolean relayEnabled,
        @DefaultValue("1s") Duration relayInterval,
        @DefaultValue("0 30 3 * * *") String cleanupCron) {
}
