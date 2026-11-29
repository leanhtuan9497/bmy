package vn.bmy.common.error;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.json.JsonMapper;

/**
 * Mã lỗi ổn định do thư viện phát ra và cách dựng, ghi một {@link ProblemDetail} (RFC 9457) có trường {@code code}.
 */
public final class Problems {

    /** 400: dữ liệu đầu vào không qua kiểm tra; kèm {@code errors[{field, message}]}. */
    public static final String VALIDATION_FAILED = "VALIDATION_FAILED";
    /** 400: yêu cầu không đọc được (JSON sai cú pháp, tham số sai kiểu, thiếu tham số hay phần bắt buộc). */
    public static final String MALFORMED_REQUEST = "MALFORMED_REQUEST";
    /** 401: thiếu mã đăng nhập, hoặc mã sai, hết hạn, không do Keycloak của hệ thống cấp. */
    public static final String UNAUTHENTICATED = "UNAUTHENTICATED";
    /** 403: đã đăng nhập nhưng không có vai trò cần thiết. */
    public static final String FORBIDDEN = "FORBIDDEN";
    /** 404: không có đường dẫn này. */
    public static final String NOT_FOUND = "NOT_FOUND";
    /** 405: đường dẫn có, nhưng không nhận phương thức HTTP này. */
    public static final String METHOD_NOT_ALLOWED = "METHOD_NOT_ALLOWED";
    /** 406: không trả được kiểu nội dung mà bên gọi yêu cầu (tiêu đề {@code Accept}). */
    public static final String NOT_ACCEPTABLE = "NOT_ACCEPTABLE";
    /** 413: thân yêu cầu quá lớn. */
    public static final String PAYLOAD_TOO_LARGE = "PAYLOAD_TOO_LARGE";
    /** 415: kiểu nội dung của thân yêu cầu không được nhận (tiêu đề {@code Content-Type}). */
    public static final String UNSUPPORTED_MEDIA_TYPE = "UNSUPPORTED_MEDIA_TYPE";
    /** 409: hai người sửa cùng một bản ghi cùng lúc (khóa lạc quan); người đến sau nhận mã này. */
    public static final String CONCURRENT_UPDATE = "CONCURRENT_UPDATE";
    /** 503: không kiểm tra được mã đăng nhập vì không tới được nơi cấp khóa ký (Keycloak). */
    public static final String AUTH_UNAVAILABLE = "AUTH_UNAVAILABLE";
    /** 503: tạm thời không phục vụ được. */
    public static final String SERVICE_UNAVAILABLE = "SERVICE_UNAVAILABLE";
    /** 400: loại tệp (ví dụ {@code id-photo}) không có trong cấu hình {@code bmy.files.kinds}. */
    public static final String FILE_KIND_UNKNOWN = "FILE_KIND_UNKNOWN";
    /** 400: kiểu nội dung của tệp không nằm trong danh sách cho phép của loại tệp. */
    public static final String FILE_TYPE_NOT_ALLOWED = "FILE_TYPE_NOT_ALLOWED";
    /** 400: tệp lớn hơn giới hạn của loại tệp. */
    public static final String FILE_TOO_LARGE = "FILE_TOO_LARGE";
    /** 400: kích thước khai báo bằng 0 hoặc âm. */
    public static final String FILE_SIZE_INVALID = "FILE_SIZE_INVALID";
    /** 500: lỗi không lường trước ở máy chủ; nguyên nhân chỉ ghi log. */
    public static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    private static final JsonMapper JSON = JsonMapper.shared();

    private Problems() {
    }

    /** Dựng lỗi có {@code status}, {@code detail} và {@code code}. */
    public static ProblemDetail of(HttpStatusCode status, String code, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setProperty("code", code);
        return problem;
    }

    /** 401 {@code UNAUTHENTICATED}. */
    public static ProblemDetail unauthenticated() {
        return of(HttpStatus.UNAUTHORIZED, UNAUTHENTICATED,
                "Cần đăng nhập: thiếu mã đăng nhập, hoặc mã không hợp lệ hay đã hết hạn.");
    }

    /** 503 {@code AUTH_UNAVAILABLE}. */
    public static ProblemDetail authUnavailable() {
        return of(HttpStatus.SERVICE_UNAVAILABLE, AUTH_UNAVAILABLE,
                "Không kiểm tra được đăng nhập lúc này. Vui lòng thử lại sau.");
    }

    /** 409 {@code CONCURRENT_UPDATE}. */
    public static ProblemDetail concurrentUpdate() {
        return of(HttpStatus.CONFLICT, CONCURRENT_UPDATE, "Dữ liệu vừa được người khác sửa. Vui lòng tải lại rồi thử lại.");
    }

    /** 403 {@code FORBIDDEN}. */
    public static ProblemDetail forbidden() {
        return of(HttpStatus.FORBIDDEN, FORBIDDEN, "Bạn không có quyền thực hiện thao tác này.");
    }

    /**
     * Mã lỗi mặc định cho một mã HTTP, dùng cho lỗi của Spring chưa có mã riêng. Mã không có trong danh sách
     * thành {@code HTTP_<số>}.
     */
    public static String codeFor(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> MALFORMED_REQUEST;
            case 401 -> UNAUTHENTICATED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 406 -> NOT_ACCEPTABLE;
            case 413 -> PAYLOAD_TOO_LARGE;
            case 415 -> UNSUPPORTED_MEDIA_TYPE;
            case 500 -> INTERNAL_ERROR;
            case 503 -> SERVICE_UNAVAILABLE;
            default -> "HTTP_" + status.value();
        };
    }

    /**
     * Ghi thẳng một lỗi ra phản hồi servlet, dùng ở nơi không qua Spring MVC (bộ lọc bảo mật).
     * Đặt mã HTTP, {@code Content-Type: application/problem+json} (UTF-8) và {@code instance} = đường dẫn yêu cầu.
     */
    public static void write(HttpServletRequest request, HttpServletResponse response, ProblemDetail problem)
            throws IOException {
        // Cùng dạng với ProblemDetail do Spring MVC ghi: trường null bị bỏ (không có "type" nghĩa là about:blank).
        Map<String, Object> body = new LinkedHashMap<>();
        if (problem.getType() != null) {
            body.put("type", problem.getType().toString());
        }
        body.put("title", problem.getTitle());
        body.put("status", problem.getStatus());
        body.put("detail", problem.getDetail());
        body.put("instance", problem.getInstance() != null ? problem.getInstance().toString() : request.getRequestURI());
        if (problem.getProperties() != null) {
            body.putAll(problem.getProperties());
        }
        response.setStatus(problem.getStatus());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.getOutputStream().write(JSON.writeValueAsBytes(body));
    }
}
