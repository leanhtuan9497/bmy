package vn.bmy.common.error;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;

/**
 * Tự cấu hình {@link ProblemHandler} cho ứng dụng web servlet.
 *
 * <p>Chạy trước {@link WebMvcAutoConfiguration}: bộ xử lý lỗi problem+json mặc định của Spring Boot
 * ({@code spring.mvc.problemdetails.enabled}) lùi lại khi đã có một {@code ResponseEntityExceptionHandler}.
 */
@AutoConfiguration(before = WebMvcAutoConfiguration.class)
@ConditionalOnWebApplication(type = Type.SERVLET)
public class ProblemAutoConfiguration {

    @Bean
    ProblemHandler bmyProblemHandler() {
        return new ProblemHandler();
    }
}
