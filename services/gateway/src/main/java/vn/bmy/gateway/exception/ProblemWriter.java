package vn.bmy.gateway.exception;

import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ghi lỗi dạng {@code application/problem+json} (RFC 9457) có trường {@code code}, cùng dạng với lỗi của các dịch vụ
 * ({@code libs/common}): {@code title}, {@code status}, {@code detail}, {@code instance} (đường dẫn yêu cầu), {@code code}.
 * Không có {@code type} (nghĩa là {@code about:blank}). Không bao giờ có stack trace hay địa chỉ nội bộ.
 */
public final class ProblemWriter {

    /** 401: thiếu mã đăng nhập, hoặc mã sai, hết hạn, sai issuer. */
    public static final String UNAUTHENTICATED = "UNAUTHENTICATED";
    /** 403: không dùng trong luồng thường, vì gateway không kiểm vai trò. */
    public static final String FORBIDDEN = "FORBIDDEN";
    /** 404: không có route cho đường dẫn này (dịch vụ không tồn tại hoặc chưa cấu hình địa chỉ). */
    static final String ROUTE_NOT_FOUND = "ROUTE_NOT_FOUND";
    /** 503: không nối được tới dịch vụ phía sau, hoặc dịch vụ trả lời quá hạn. */
    static final String UPSTREAM_UNAVAILABLE = "UPSTREAM_UNAVAILABLE";
    /** 500: lỗi không lường trước trong gateway; nguyên nhân chỉ ghi log. */
    static final String INTERNAL_ERROR = "INTERNAL_ERROR";

    private static final JsonMapper JSON = JsonMapper.shared();

    private ProblemWriter() {
    }

    public static Mono<Void> write(ServerWebExchange exchange, HttpStatus status, String code, String detail) {
        ServerHttpResponse response = exchange.getResponse();
        if (response.isCommitted()) {
            return Mono.empty();
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", status.getReasonPhrase());
        body.put("status", status.value());
        body.put("detail", detail);
        body.put("instance", exchange.getRequest().getPath().value());
        body.put("code", code);
        byte[] bytes = JSON.writeValueAsBytes(body);
        response.setStatusCode(status);
        response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        response.getHeaders().setContentLength(bytes.length);
        DataBuffer buffer = response.bufferFactory().wrap(bytes);
        return response.writeWith(Mono.just(buffer));
    }
}
