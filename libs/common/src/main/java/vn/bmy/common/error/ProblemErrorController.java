package vn.bmy.common.error;

import java.io.IOException;
import java.net.URI;

import org.springframework.boot.webmvc.error.ErrorController;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RequestMapping;

import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Lỗi đi qua lượt chuyển {@code /error} của bộ chứa servlet (ví dụ {@code response.sendError}, lỗi trước khi tới
 * Spring MVC) cũng trả {@code application/problem+json} có {@code code}. Có bean này thì Spring Boot lùi
 * {@code BasicErrorController} (JSON mặc định không có {@code code}).
 */
@Controller
public class ProblemErrorController implements ErrorController {

    @RequestMapping("${server.error.path:/error}")
    void error(HttpServletRequest request, HttpServletResponse response) throws IOException {
        int status = statusOf(request);
        HttpStatusCode code = HttpStatusCode.valueOf(status);
        ProblemDetail problem = Problems.of(code, Problems.codeFor(code), detailFor(status));
        Object uri = request.getAttribute(RequestDispatcher.ERROR_REQUEST_URI);
        if (uri instanceof String path && !path.isEmpty()) {
            problem.setInstance(URI.create(path));
        }
        Problems.write(request, response, problem);
    }

    private static int statusOf(HttpServletRequest request) {
        Object value = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        if (value instanceof Integer code && code >= 400 && code <= 599) {
            return code;
        }
        return 500;
    }

    private static String detailFor(int status) {
        return status >= 500
                ? "Máy chủ tạm thời không xử lý được yêu cầu. Vui lòng thử lại sau."
                : "Yêu cầu không hợp lệ hoặc không thực hiện được.";
    }
}
