package vn.bmy.common.error;

import java.net.URI;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Hai người sửa cùng một bản ghi cùng lúc: người đến sau nhận 409 {@code CONCURRENT_UPDATE}. Gồm khóa lạc quan
 * ({@link OptimisticLockingFailureException}) và khóa bi quan thất bại ({@link PessimisticLockingFailureException}, gồm
 * {@code CannotAcquireLockException}: cơ sở dữ liệu báo khóa chết hay hết chờ khóa và đã hủy giao dịch của người này).
 * Cả hai trường hợp không có gì được ghi; người dùng tải lại rồi thử lại.
 *
 * <p>Đứng trước {@link ProblemHandler} ({@code @Order(HIGHEST_PRECEDENCE)}) vì handler đó bắt mọi {@code Exception}
 * thành 500.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ConcurrencyHandler {

    private static final Logger log = LoggerFactory.getLogger(ConcurrencyHandler.class);

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handle(OptimisticLockingFailureException ex, HttpServletRequest request) {
        return conflict(request);
    }

    @ExceptionHandler(PessimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> handle(PessimisticLockingFailureException ex, HttpServletRequest request) {
        // Hiếm và đáng biết (thứ tự khóa của hai đường có thể đã lệch); không ghi câu SQL hay tham số.
        log.warn("Khóa bi quan thất bại ({}) ở {} {}: trả 409 CONCURRENT_UPDATE", ex.getClass().getSimpleName(),
                request.getMethod(), request.getRequestURI());
        return conflict(request);
    }

    private static ResponseEntity<ProblemDetail> conflict(HttpServletRequest request) {
        ProblemDetail problem = Problems.concurrentUpdate();
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
