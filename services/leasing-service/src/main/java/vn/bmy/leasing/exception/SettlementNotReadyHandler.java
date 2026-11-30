package vn.bmy.leasing.exception;

import java.net.URI;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import jakarta.servlet.http.HttpServletRequest;

import vn.bmy.common.error.Problems;

/**
 * Trả {@link SettlementNotReadyException} như mọi {@code DomainException} ({@code application/problem+json}, {@code code},
 * {@code detail}, {@code instance}) cộng {@code errors[{code, message}]}. Đứng trước bộ xử lý chung của
 * {@code libs/common}, vốn không mang {@code errors} cho lỗi nghiệp vụ.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SettlementNotReadyHandler {

    @ExceptionHandler(SettlementNotReadyException.class)
    ResponseEntity<ProblemDetail> handle(SettlementNotReadyException ex, HttpServletRequest request) {
        ProblemDetail problem = Problems.of(ex.getStatus(), ex.getCode(), ex.getMessage());
        problem.setProperty("errors", ex.getErrors());
        problem.setInstance(URI.create(request.getRequestURI()));
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }
}
