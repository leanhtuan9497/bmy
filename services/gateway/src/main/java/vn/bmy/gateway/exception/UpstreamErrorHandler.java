package vn.bmy.gateway.exception;

import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.UnknownHostException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.webflux.error.ErrorWebExceptionHandler;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;

import reactor.core.publisher.Mono;
import reactor.netty.http.client.PrematureCloseException;

/**
 * Đổi mọi lỗi xảy ra trong gateway thành {@code application/problem+json} có {@code code}, thay cho trang lỗi mặc định
 * của Spring Boot (vốn trả 500 khi không nối được dịch vụ phía sau).
 *
 * <ul>
 *   <li>Không nối được dịch vụ phía sau (từ chối kết nối, không phân giải được tên, hết giờ kết nối hay chờ phản hồi,
 *       dịch vụ đóng kết nối giữa chừng): 503 {@code UPSTREAM_UNAVAILABLE}.</li>
 *   <li>Không có route cho đường dẫn: 404 {@code ROUTE_NOT_FOUND}.</li>
 *   <li>Lỗi HTTP khác do Spring ném: giữ mã HTTP, {@code code} = {@code HTTP_<số>}.</li>
 *   <li>Còn lại: 500 {@code INTERNAL_ERROR}, nguyên nhân chỉ ghi log.</li>
 * </ul>
 *
 * Thân lỗi không chứa stack trace, tên lớp hay địa chỉ nội bộ. Lỗi do dịch vụ phía sau trả về (ví dụ 404 của
 * property-service) không đi qua đây: gateway chuyển nguyên phản hồi đó.
 */
@Component
@Order(-2) // Trước bộ xử lý mặc định của Spring Boot (-1).
class UpstreamErrorHandler implements ErrorWebExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(UpstreamErrorHandler.class);

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable error) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(error);
        }
        String method = exchange.getRequest().getMethod().name();
        String path = exchange.getRequest().getPath().value();

        if (isUpstreamUnavailable(error)) {
            log.warn("Không nối được dịch vụ phía sau cho {} {}: {}", method, path, describe(error));
            return ProblemWriter.write(exchange, HttpStatus.SERVICE_UNAVAILABLE, ProblemWriter.UPSTREAM_UNAVAILABLE,
                    "Dịch vụ tạm thời không phục vụ được. Vui lòng thử lại sau.");
        }
        if (error instanceof ResponseStatusException statusError) {
            HttpStatus status = HttpStatus.resolve(statusError.getStatusCode().value());
            if (status == HttpStatus.NOT_FOUND) {
                return ProblemWriter.write(exchange, status, ProblemWriter.ROUTE_NOT_FOUND, "Không có đường dẫn này.");
            }
            if (status != null && !status.is5xxServerError()) {
                return ProblemWriter.write(exchange, status, "HTTP_" + status.value(), "Yêu cầu không được chấp nhận.");
            }
        }
        log.error("Lỗi không lường trước trong gateway khi xử lý {} {}", method, path, error);
        return ProblemWriter.write(exchange, HttpStatus.INTERNAL_SERVER_ERROR, ProblemWriter.INTERNAL_ERROR,
                "Đã có lỗi ở máy chủ. Vui lòng thử lại sau.");
    }

    /**
     * Lỗi kết nối hoặc hết giờ ở bất kỳ tầng nào của chuỗi nguyên nhân. Gateway gói hết giờ chờ phản hồi thành
     * {@link ResponseStatusException} 504; lỗi không tìm thấy dịch vụ là 503.
     */
    static boolean isUpstreamUnavailable(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (t instanceof ConnectException // gồm io.netty.channel.ConnectTimeoutException
                    || t instanceof UnknownHostException
                    || t instanceof NoRouteToHostException
                    || t instanceof PrematureCloseException
                    || t instanceof java.util.concurrent.TimeoutException
                    || t instanceof org.springframework.cloud.gateway.support.TimeoutException
                    || t instanceof io.netty.handler.timeout.TimeoutException) {
                return true;
            }
            if (t instanceof ResponseStatusException statusError) {
                int status = statusError.getStatusCode().value();
                if (status == HttpStatus.GATEWAY_TIMEOUT.value() || status == HttpStatus.SERVICE_UNAVAILABLE.value()) {
                    return true;
                }
            }
            if (t.getCause() == t) {
                break;
            }
        }
        return false;
    }

    private static String describe(Throwable error) {
        Throwable root = error;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        return root.getClass().getSimpleName() + ": " + root.getMessage();
    }
}
