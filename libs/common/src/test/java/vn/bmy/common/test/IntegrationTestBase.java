package vn.bmy.common.test;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.lifecycle.Startables;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;

/**
 * Lớp cơ sở cho kiểm thử tích hợp: PostgreSQL và RabbitMQ thật trong container.
 *
 * <p>Hai container là tĩnh, khởi động một lần và dùng chung cho cả lượt chạy (Ryuk dọn khi JVM thoát).
 * Lớp ứng dụng không cố định ở đây: {@code @SpringBootTest} tự tìm {@code @SpringBootConfiguration}
 * gần nhất theo gói của lớp test con.
 *
 * <p>Tiến trình đẩy sự kiện theo lịch bị tắt ({@code bmy.outbox.relay-enabled=false}); test tự gọi
 * {@code relayOnce()}. Thuộc tính này đặt bằng {@code @SpringBootTest(properties)}, không bằng
 * {@code @DynamicPropertySource}: giá trị của {@code @DynamicPropertySource} ở lớp cha thắng giá trị cùng tên ở lớp
 * con, nên một lớp test con muốn bật lịch đẩy (như {@code OutboxRelayScheduleIntegrationTest}) phải đè được nó.
 * Trước mỗi test, xóa dòng trong các bảng outbox/inbox nếu bảng đã có và làm rỗng
 * {@link TestQueue}, để không test nào thấy dữ liệu hay tin còn sót của test khác.
 *
 * <p>Hai địa chỉ bắt buộc của bảo mật được đặt sẵn bằng địa chỉ giả {@code http://keycloak.invalid/...}. Không có
 * Keycloak trong test: {@code TestJwt} đưa sẵn người dùng, bỏ qua giải mã; khóa ký chỉ được tải khi có mã thật cần
 * kiểm, nên tên miền {@code .invalid} (không bao giờ phân giải) không bị gọi lúc khởi động. Chúng là thuộc tính của
 * {@code @SpringBootTest} (độ ưu tiên thấp hơn {@code @DynamicPropertySource}), để một lớp test con trỏ
 * {@code jwk-set-uri} tới máy chủ khóa thử của nó được.
 *
 * <p>Không được tắt {@code spring.test.context.cache.pause}: nhiều test dựa vào việc Spring Framework 7 tạm dừng các
 * context đang nằm trong bộ đệm mà không dùng. Các hàng đợi bền ({@code test.copy}, {@code leasing.property-copy}) có
 * listener ở mọi context; nếu context không dùng vẫn chạy, listener của nó giành tin của test đang chạy.
 */
@SpringBootTest(properties = {
        "bmy.outbox.relay-enabled=false",
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://keycloak.invalid/realms/bmy",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://keycloak.invalid/realms/bmy/protocol/openid-connect/certs"})
@Import(TestQueue.Config.class)
public abstract class IntegrationTestBase {

    private static final List<String> TABLES_CLEARED_BEFORE_EACH_TEST = List.of("outbox_event", "processed_event");

    protected static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:18-alpine");

    protected static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:4.4-management-alpine");

    static {
        Startables.deepStart(POSTGRES, RABBIT).join();
    }

    @DynamicPropertySource
    static void containerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.rabbitmq.host", RABBIT::getHost);
        registry.add("spring.rabbitmq.port", RABBIT::getAmqpPort);
        registry.add("spring.rabbitmq.username", RABBIT::getAdminUsername);
        registry.add("spring.rabbitmq.password", RABBIT::getAdminPassword);
    }

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private TestQueue testQueue;

    @BeforeEach
    void clearSharedTablesAndTestQueue() {
        for (String table : TABLES_CLEARED_BEFORE_EACH_TEST) {
            Boolean exists = jdbcTemplate.queryForObject("select to_regclass(?) is not null", Boolean.class, table);
            if (Boolean.TRUE.equals(exists)) {
                jdbcTemplate.update("delete from " + table);
            }
        }
        testQueue.purge();
    }
}
