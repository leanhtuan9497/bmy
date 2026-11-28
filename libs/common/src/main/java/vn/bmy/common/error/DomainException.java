package vn.bmy.common.error;

import org.springframework.http.HttpStatus;

/**
 * Lỗi nghiệp vụ có chủ đích: mã HTTP, mã lỗi ổn định và lời giải thích cho người dùng.
 *
 * <p>{@link ProblemHandler} chuyển nó thành {@code application/problem+json}: {@code status} là mã HTTP,
 * {@code code} là mã lỗi, {@code detail} là {@code message}. Lời giải thích được trả nguyên văn cho người gọi,
 * nên viết tiếng Việt và không để lộ chi tiết bên trong.
 *
 * <pre>{@code
 * throw new DomainException(HttpStatus.NOT_FOUND, "OWNER_NOT_FOUND", "Không tìm thấy chủ nhà");
 * }</pre>
 */
public class DomainException extends RuntimeException {

    private final HttpStatus status;
    private final String code;

    public DomainException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() {
        return status;
    }

    /** Mã lỗi ổn định, viết HOA_GẠCH_DƯỚI, ví dụ {@code OWNER_NOT_FOUND}. */
    public String getCode() {
        return code;
    }
}
