package vn.bmy.common.error;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationTrustResolver;
import org.springframework.security.authentication.AuthenticationTrustResolverImpl;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterErrors;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import jakarta.validation.ConstraintViolationException;
import vn.bmy.common.logging.SafeExceptions;

/**
 * Chuyển mọi lỗi ra khỏi bộ điều khiển thành {@code application/problem+json} có trường {@code code} ổn định.
 *
 * <ul>
 *   <li>{@link DomainException}: mã HTTP, {@code code} và {@code detail} của chính nó.</li>
 *   <li>Lỗi kiểm tra đầu vào ({@code @Valid}, ràng buộc trên tham số): 400 {@code VALIDATION_FAILED} kèm
 *       {@code errors[{field, message}]}.</li>
 *   <li>Lỗi chuẩn của Spring MVC (JSON sai cú pháp, sai kiểu, không có đường dẫn...): mã HTTP của Spring, {@code code}
 *       theo {@link Problems#codeFor}.</li>
 *   <li>Bị từ chối quyền ở mức phương thức ({@code @PreAuthorize}): 403 {@code FORBIDDEN}, hoặc 401
 *       {@code UNAUTHENTICATED} khi chưa đăng nhập.</li>
 *   <li>Mọi lỗi khác: 500 {@code INTERNAL_ERROR} với lời chung chung; nguyên nhân chỉ ghi log mức {@code ERROR}
 *       (tên lớp và vết gọi, không có thông điệp ngoại lệ).</li>
 * </ul>
 */
@RestControllerAdvice
public class ProblemHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ProblemHandler.class);

    private static final AuthenticationTrustResolver TRUST_RESOLVER = new AuthenticationTrustResolverImpl();

    /** Một lỗi kiểm tra đầu vào trong {@code errors}. */
    public record FieldViolation(String field, String message) {
    }

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ProblemDetail> handleDomain(DomainException ex, WebRequest request) {
        log.debug("Lỗi nghiệp vụ {}: {}", ex.getCode(), ex.getMessage());
        return respond(Problems.of(ex.getStatus(), ex.getCode(), ex.getMessage()), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<ProblemDetail> handleConstraintViolation(ConstraintViolationException ex, WebRequest request) {
        List<FieldViolation> errors = ex.getConstraintViolations().stream()
                .map(v -> new FieldViolation(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return respond(validationFailed(errors), request);
    }

    @ExceptionHandler({AccessDeniedException.class, AuthenticationException.class})
    ResponseEntity<ProblemDetail> handleAccessDenied(Exception ex, WebRequest request) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (ex instanceof AuthenticationException || authentication == null || TRUST_RESOLVER.isAnonymous(authentication)) {
            return respond(Problems.unauthenticated(), request);
        }
        return respond(Problems.forbidden(), request);
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ProblemDetail> handleUnexpected(Exception ex, WebRequest request) {
        logServerError("Lỗi không mong muốn khi xử lý", request, ex);
        return respond(Problems.of(HttpStatus.INTERNAL_SERVER_ERROR, Problems.INTERNAL_ERROR,
                vietnameseDetail(Problems.INTERNAL_ERROR)), request);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> errors = new ArrayList<>();
        ex.getBindingResult().getFieldErrors()
                .forEach(e -> errors.add(new FieldViolation(e.getField(), e.getDefaultMessage())));
        ex.getBindingResult().getGlobalErrors()
                .forEach(e -> errors.add(new FieldViolation(e.getObjectName(), e.getDefaultMessage())));
        return handleExceptionInternal(ex, validationFailed(errors), headers, HttpStatus.BAD_REQUEST, request);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<FieldViolation> errors = new ArrayList<>();
        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            String parameter = result.getMethodParameter().getParameterName();
            if (result instanceof ParameterErrors parameterErrors) {
                for (FieldError fieldError : parameterErrors.getFieldErrors()) {
                    errors.add(new FieldViolation(fieldError.getField(), fieldError.getDefaultMessage()));
                }
            } else {
                for (MessageSourceResolvable error : result.getResolvableErrors()) {
                    errors.add(new FieldViolation(parameter, error.getDefaultMessage()));
                }
            }
        }
        if (status.is4xxClientError()) {
            return handleExceptionInternal(ex, validationFailed(errors), headers, HttpStatus.BAD_REQUEST, request);
        }
        // Ràng buộc trên giá trị trả về bị vi phạm: lỗi của máy chủ, không phải của bên gọi.
        return handleExceptionInternal(ex, null, headers, status, request);
    }

    /** Thêm {@code code} (và lời tiếng Việt) cho lỗi chuẩn của Spring MVC chưa có mã. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest request) {
        ResponseEntity<Object> response = super.handleExceptionInternal(ex, body, headers, statusCode, request);
        if (response != null && response.getBody() instanceof ProblemDetail problem) {
            if (problem.getProperties() == null || !problem.getProperties().containsKey("code")) {
                String code = Problems.codeFor(statusCode);
                problem.setProperty("code", code);
                // ResponseStatusException mang lời do mã của dịch vụ đặt: giữ nguyên lời đó.
                String detail = ex instanceof ResponseStatusException ? null : vietnameseDetail(code);
                if (detail != null) {
                    problem.setDetail(detail);
                }
                if (statusCode.is5xxServerError()) {
                    logServerError("Lỗi máy chủ khi xử lý", request, ex);
                }
            }
            setInstance(problem, request);
        }
        return response;
    }

    private static ResponseEntity<ProblemDetail> respond(ProblemDetail problem, WebRequest request) {
        setInstance(problem, request);
        return ResponseEntity.status(problem.getStatus()).body(problem);
    }

    /** {@code instance} là đường dẫn của yêu cầu, như lỗi 401, 403 do bộ lọc bảo mật ghi. */
    private static void setInstance(ProblemDetail problem, WebRequest request) {
        if (problem.getInstance() == null && request instanceof ServletWebRequest servlet) {
            try {
                problem.setInstance(URI.create(servlet.getRequest().getRequestURI()));
            } catch (IllegalArgumentException e) {
                // Đường dẫn không hợp lệ theo cú pháp URI: bỏ trường instance.
            }
        }
    }

    private static ProblemDetail validationFailed(List<FieldViolation> errors) {
        ProblemDetail problem = Problems.of(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                "Dữ liệu gửi lên không hợp lệ.");
        problem.setProperty("errors", errors);
        return problem;
    }

    private static String vietnameseDetail(String code) {
        return switch (code) {
            case Problems.MALFORMED_REQUEST ->
                    "Yêu cầu không đọc được: thân JSON sai cú pháp, giá trị sai kiểu hoặc thiếu phần bắt buộc.";
            case Problems.NOT_FOUND -> "Không có đường dẫn này.";
            case Problems.METHOD_NOT_ALLOWED -> "Đường dẫn không nhận phương thức HTTP này.";
            case Problems.NOT_ACCEPTABLE -> "Không trả được kiểu nội dung được yêu cầu.";
            case Problems.UNSUPPORTED_MEDIA_TYPE -> "Kiểu nội dung của thân yêu cầu không được nhận.";
            case Problems.PAYLOAD_TOO_LARGE -> "Thân yêu cầu quá lớn.";
            case Problems.INTERNAL_ERROR -> "Máy chủ gặp lỗi không mong muốn. Vui lòng thử lại sau.";
            case Problems.SERVICE_UNAVAILABLE -> "Dịch vụ tạm thời không phục vụ được. Vui lòng thử lại sau.";
            default -> null;
        };
    }

    /**
     * Ghi lỗi máy chủ mức {@code ERROR}: chuỗi tên lớp và vết gọi, không có thông điệp ngoại lệ. Thông điệp có thể chép
     * dữ liệu người dùng gửi lên (PostgreSQL chép cả dòng vi phạm ràng buộc vào {@code Failing row contains}); xem
     * {@link SafeExceptions}.
     */
    private static void logServerError(String what, WebRequest request, Throwable ex) {
        log.error("{} {}: {}", what, describe(request), SafeExceptions.describe(ex), SafeExceptions.redacted(ex));
    }

    private static String describe(WebRequest request) {
        if (request instanceof ServletWebRequest servlet) {
            return servlet.getRequest().getMethod() + " " + servlet.getRequest().getRequestURI();
        }
        return request.getDescription(false);
    }
}
