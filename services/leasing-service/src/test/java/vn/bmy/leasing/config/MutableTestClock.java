package vn.bmy.leasing.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/**
 * Đồng hồ test dời được giữa các bước của một test (kế hoạch 2e, việc 3): nhập hợp đồng hôm nay 20/09/2026, rồi sang
 * 26/09 để nhập chỉ số và chốt kỳ 9. Mọi test của kế hoạch 2e cần dời ngày dùng chung {@link Config} (cùng đồng hồ thì
 * cùng Spring context; hồ kết nối test giới hạn 5) và đặt lại ngày trong {@code @BeforeEach}. Giờ trong ngày cố định
 * 10:00 giờ Việt Nam.
 */
public final class MutableTestClock extends Clock {

    private static final ZoneId ZONE = ClockConfig.BUSINESS_ZONE;

    private volatile Instant now;

    MutableTestClock(LocalDate today) {
        set(today);
    }

    /** Hôm nay thành {@code today}, 10:00 giờ Việt Nam. */
    public void set(LocalDate today) {
        this.now = today.atTime(LocalTime.of(10, 0)).atZone(ZONE).toInstant();
    }

    /** Như {@link #set(LocalDate)}, ngày dạng {@code yyyy-MM-dd}. */
    public void set(String today) {
        set(LocalDate.parse(today));
    }

    @Override
    public ZoneId getZone() {
        return ZONE;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(now, zone);
    }

    @Override
    public Instant instant() {
        return now;
    }

    /** Đồng hồ dời được, mặc định 20/09/2026 (ngày bắt đầu dùng hệ thống trong dữ liệu mẫu). */
    @TestConfiguration
    public static class Config {
        @Bean @Primary MutableTestClock mutableTestClock() {
            return new MutableTestClock(LocalDate.of(2026, 9, 20));
        }
    }
}
