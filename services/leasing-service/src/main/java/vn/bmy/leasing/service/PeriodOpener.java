package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.logging.SafeExceptions;
import vn.bmy.leasing.repository.PropertyCopyRepository;

/**
 * Mỗi ngày mở kỳ của các cơ sở tới ngày đọc (Q-10, 8.2 bước 1): cơ sở đang dùng có ít nhất một hợp đồng
 * {@code ACTIVE} hoặc {@code NOTICE_GIVEN}, hôm nay không trước ngày đọc của tháng, kỳ tháng này chưa có, và kỳ tháng trước đã có (hoặc cơ sở
 * chưa có kỳ nào). Mỗi cơ sở một giao dịch ({@link BillingPeriodService#openIfDue}); một cơ sở lỗi không chặn các cơ
 * sở sau.
 */
@Component
public class PeriodOpener {

    private static final Logger log = LoggerFactory.getLogger(PeriodOpener.class);

    private final PropertyCopyRepository properties;
    private final BillingPeriodService service;
    private final Clock clock;

    public PeriodOpener(PropertyCopyRepository properties, BillingPeriodService service, Clock clock) {
        this.properties = properties;
        this.service = service;
        this.clock = clock;
    }

    @Scheduled(cron = "${bmy.leasing.period-open-cron:0 5 0 * * *}", zone = "Asia/Ho_Chi_Minh")
    public void run() {
        int opened = runOnce(LocalDate.now(clock));
        if (opened > 0) {
            log.info("Đã mở {} kỳ đọc đồng hồ", opened);
        }
    }

    /** Một lượt với ngày {@code today}; trả số kỳ đã mở. */
    public int runOnce(LocalDate today) {
        int opened = 0;
        for (UUID propertyId : properties.findActiveWithActiveContracts()) {
            try {
                if (service.openIfDue(propertyId, today)) {
                    opened++;
                }
            } catch (DomainException e) {
                if (!BillingPeriodService.PERIOD_EXISTS.equals(e.getCode())) {
                    log.warn("Không mở được kỳ của cơ sở {}: {}", propertyId, SafeExceptions.describe(e));
                }
                // PERIOD_EXISTS: người khác vừa mở cùng kỳ, coi như đã mở.
            } catch (RuntimeException e) {
                log.warn("Không mở được kỳ của cơ sở {}: {}", propertyId, SafeExceptions.describe(e));
            }
        }
        return opened;
    }
}
