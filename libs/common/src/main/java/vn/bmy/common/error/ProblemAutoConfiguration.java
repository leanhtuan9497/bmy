package vn.bmy.common.error;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type;
import org.springframework.boot.webmvc.autoconfigure.WebMvcAutoConfiguration;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Tự cấu hình định dạng lỗi problem+json cho ứng dụng web servlet: {@link ProblemHandler}, hai handler xung đột ghi
 * và {@link ProblemErrorController} cho đường {@code /error}.
 *
 * <p>Chạy trước {@link WebMvcAutoConfiguration}: bộ xử lý lỗi problem+json mặc định của Spring Boot
 * ({@code spring.mvc.problemdetails.enabled}) lùi lại khi đã có một {@code ResponseEntityExceptionHandler}.
 * Chạy trước {@link ErrorMvcAutoConfiguration} để {@code BasicErrorController} lùi lại khi đã có
 * {@code ErrorController}.
 */
@AutoConfiguration(before = {WebMvcAutoConfiguration.class, ErrorMvcAutoConfiguration.class})
@ConditionalOnWebApplication(type = Type.SERVLET)
public class ProblemAutoConfiguration {

    @Bean
    ProblemHandler bmyProblemHandler() {
        return new ProblemHandler();
    }

    @Bean
    ConcurrencyHandler bmyConcurrencyHandler() {
        return new ConcurrencyHandler();
    }

    @Bean
    // Tên mặc định của @Controller khi bị quét: ứng dụng có quét gói này (như ứng dụng thử) vẫn chỉ có một bean.
    ProblemErrorController problemErrorController() {
        return new ProblemErrorController();
    }

    /** JPA là phụ thuộc tùy chọn của thư viện: chỉ đăng ký khi dịch vụ có JPA. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "jakarta.persistence.OptimisticLockException")
    static class JpaConcurrencyConfiguration {

        @Bean
        JpaOptimisticLockHandler bmyJpaOptimisticLockHandler() {
            return new JpaOptimisticLockHandler();
        }
    }
}
