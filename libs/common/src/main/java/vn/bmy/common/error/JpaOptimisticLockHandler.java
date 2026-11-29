package vn.bmy.common.error;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Lỗi khóa lạc quan của {@code EntityManager} gọi trực tiếp (ví dụ {@code lock()} ép tăng phiên bản) không qua
 * repository nên Spring không đổi sang {@code OptimisticLockingFailureException}; cùng kết quả 409
 * {@code CONCURRENT_UPDATE}. Chỉ đăng ký khi có JPA (xem {@link ProblemAutoConfiguration}).
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class JpaOptimisticLockHandler {

    @ExceptionHandler(OptimisticLockException.class)
    ResponseEntity<ProblemDetail> handle(OptimisticLockException ex, HttpServletRequest request) {
        ProblemDetail problem = Problems.concurrentUpdate();
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
