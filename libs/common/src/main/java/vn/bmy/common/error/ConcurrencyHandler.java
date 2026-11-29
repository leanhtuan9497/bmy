package vn.bmy.common.error;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Hai người sửa cùng một bản ghi cùng lúc: người đến sau nhận 409 {@code CONCURRENT_UPDATE}.
 *
 * <p>Đứng trước {@link ProblemHandler} ({@code @Order(HIGHEST_PRECEDENCE)}) vì handler đó bắt mọi {@code Exception}
 * thành 500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConcurrencyHandler {

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handle(OptimisticLockingFailureException ex, HttpServletRequest request) {
        ProblemDetail problem = Problems.concurrentUpdate();
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
