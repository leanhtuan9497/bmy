package vn.bmy.property.exception;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import vn.bmy.common.error.Problems;

/** Hai người sửa cùng một bản ghi cùng lúc: người đến sau nhận 409 {@code CONCURRENT_UPDATE}. */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE) // phải đứng trước ProblemHandler (bắt mọi Exception thành 500)
public class ConcurrencyHandler {

    // jakarta.persistence.OptimisticLockException: lỗi của EntityManager gọi trực tiếp (ví dụ lock() ép tăng phiên bản),
    // không qua repository nên Spring không đổi sang OptimisticLockingFailureException.
    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    ResponseEntity<ProblemDetail> handle(Exception ex, HttpServletRequest request) {
        ProblemDetail problem = Problems.of(HttpStatus.CONFLICT, "CONCURRENT_UPDATE",
                "Dữ liệu vừa được người khác sửa. Vui lòng tải lại rồi thử lại.");
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(HttpStatus.CONFLICT).body(problem);
    }
}
