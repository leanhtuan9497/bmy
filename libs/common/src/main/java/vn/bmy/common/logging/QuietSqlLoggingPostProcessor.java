package vn.bmy.common.logging;

import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

/**
 * Mặc định cho mọi dịch vụ dùng {@code bmy-common}: tắt
 * logger {@code org.hibernate.orm.jdbc.error} (Hibernate 7: {@code SqlExceptionHelper} ghi qua logger này nên đặt mức
 * theo tên lớp sẽ không có tác dụng).
 *
 * <p>Logger này ghi thông báo của PostgreSQL khi vi phạm ràng buộc ({@code Failing row contains (...)},
 * {@code Key (...)=(...)}), tức là dữ liệu của dòng bị lỗi (tên, liên hệ, tài khoản ngân hàng). Nguồn thuộc tính
 * {@value #SOURCE_NAME} được thêm cuối cùng (ưu tiên thấp nhất) nên dịch vụ đặt giá trị khác trong cấu hình thì giá trị
 * của dịch vụ thắng.
 */
public class QuietSqlLoggingPostProcessor implements EnvironmentPostProcessor {

    static final String SOURCE_NAME = "bmyLoggingDefaults";
    static final String PROPERTY = "logging.level.org.hibernate.orm.jdbc.error";

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, Map.of(PROPERTY, "OFF")));
    }
}
