package vn.bmy.common.db;

import java.util.Set;

import javax.sql.DataSource;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnSingleCandidate;
import org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration;
import org.springframework.boot.flyway.autoconfigure.FlywayConfigurationCustomizer;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.boot.sql.init.dependency.AbstractBeansOfTypeDatabaseInitializerDetector;
import org.springframework.context.annotation.Bean;

/**
 * Lượt Flyway riêng của {@code libs/common}: tạo các bảng dùng chung (như {@code outbox_event}) trong database
 * của dịch vụ, trước lượt Flyway của chính dịch vụ.
 *
 * <ul>
 *   <li>Migration ở {@code classpath:db/common}, lịch sử ở bảng {@code flyway_common_history}; số phiên bản
 *       {@code 0.x} không đụng số phiên bản {@code V1, V2...} của dịch vụ.</li>
 *   <li>Lượt Flyway của dịch vụ (Spring Boot tự cấu hình) được đặt {@code baselineOnMigrate=true},
 *       {@code baselineVersion=0}: schema đã có bảng chung nên Flyway coi là "không rỗng"; mốc 0 cho phép
 *       migration {@code V1} trở đi của dịch vụ chạy bình thường.</li>
 * </ul>
 *
 * Dịch vụ không phải khai báo gì thêm.
 */
@AutoConfiguration(after = DataSourceAutoConfiguration.class, before = FlywayAutoConfiguration.class)
@ConditionalOnClass(Flyway.class)
@ConditionalOnSingleCandidate(DataSource.class)
public class CommonMigrationAutoConfiguration {

    static final String LOCATION = "classpath:db/common";
    static final String HISTORY_TABLE = "flyway_common_history";

    @Bean
    CommonMigration bmyCommonMigration(DataSource dataSource) {
        return new CommonMigration(dataSource);
    }

    /**
     * Tham số {@code commonMigration} buộc lượt chung chạy xong trước khi Spring Boot dựng Flyway của dịch vụ.
     */
    @Bean
    FlywayConfigurationCustomizer bmyServiceFlywayBaseline(CommonMigration commonMigration) {
        return configuration -> configuration.baselineOnMigrate(true).baselineVersion("0");
    }

    /** Chạy lượt Flyway chung khi bean được khởi tạo. Không phải bean kiểu {@link Flyway}, để không thay Flyway của dịch vụ. */
    public static final class CommonMigration implements InitializingBean {

        private final DataSource dataSource;

        CommonMigration(DataSource dataSource) {
            this.dataSource = dataSource;
        }

        @Override
        public void afterPropertiesSet() {
            Flyway.configure()
                    .dataSource(dataSource)
                    .locations(LOCATION)
                    .table(HISTORY_TABLE)
                    // Database của dịch vụ có thể đã có bảng trước khi bảng chung ra đời.
                    .baselineOnMigrate(true)
                    .baselineVersion("0")
                    .load()
                    .migrate();
        }
    }

    /**
     * Báo cho Spring Boot biết {@link CommonMigration} là bước khởi tạo database: bean dùng database
     * (như {@code JdbcTemplate}) chờ nó, và nó đứng trước Flyway của dịch vụ (thứ tự nhỏ hơn bộ dò của Flyway).
     */
    public static final class CommonMigrationDatabaseInitializerDetector extends AbstractBeansOfTypeDatabaseInitializerDetector {

        @Override
        protected Set<Class<?>> getDatabaseInitializerBeanTypes() {
            return Set.of(CommonMigration.class);
        }

        @Override
        public int getOrder() {
            return -100;
        }
    }
}
