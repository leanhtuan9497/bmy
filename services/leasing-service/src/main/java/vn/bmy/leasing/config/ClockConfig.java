package vn.bmy.leasing.config;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Đồng hồ nghiệp vụ theo giờ Việt Nam; test thay bằng đồng hồ cố định. */
@Configuration(proxyBeanMethods = false)
public class ClockConfig {

    public static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    @Bean
    Clock clock() {
        return Clock.system(BUSINESS_ZONE);
    }
}
