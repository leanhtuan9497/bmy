package vn.bmy.leasing.service;

import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Khóa theo cơ sở: khóa tư vấn của PostgreSQL trong giao dịch
 * ({@code pg_advisory_xact_lock(hashtextextended('leasing.property:' || id, 0))}), nhả khi giao dịch kết thúc. Chốt kỳ,
 * mở kỳ và kích hoạt hợp đồng lấy khóa này, nên chúng chạy lần lượt trên cùng một cơ sở (kế hoạch 2c, việc 8): kích hoạt
 * thấy kỳ đã chốt, hoặc chốt kỳ thấy hợp đồng đã kích hoạt, không bao giờ cả hai cùng không thấy nhau.
 *
 * <p>Thứ tự khóa: kích hoạt lấy dòng hợp đồng, dòng bản sao phòng rồi khóa này; chốt kỳ lấy khóa này rồi dòng kỳ.
 */
@Component
public final class PropertyLock {

    private final JdbcTemplate jdbc;

    public PropertyLock(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Chờ tới khi có khóa của cơ sở; phải gọi trong giao dịch đang mở. */
    public void acquire(UUID propertyId) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Khóa cơ sở chỉ lấy được trong một giao dịch");
        }
        jdbc.query("select pg_advisory_xact_lock(hashtextextended('leasing.property:' || cast(? as text), 0))",
                rs -> null, propertyId);
    }
}
