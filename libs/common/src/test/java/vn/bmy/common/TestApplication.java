package vn.bmy.common;

import java.io.IOException;
import java.util.Map;

import org.springframework.amqp.core.Declarables;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.persistence.OptimisticLockException;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import vn.bmy.common.error.DomainException;
import vn.bmy.common.inbox.ConsumerQueues;
import vn.bmy.common.security.BmyAuthorizationRules;
import vn.bmy.common.security.CurrentUser;

/**
 * Ứng dụng Spring Boot thử của {@code libs/common}: đóng vai một dịch vụ dùng thư viện chung.
 *
 * <p>Nó có migration riêng ({@code src/test/resources/db/migration}) để kiểm lượt Flyway chung chạy trước
 * lượt Flyway của dịch vụ, một bên nhận thử ({@code TestCopyListener}) trên hàng đợi {@code test.copy},
 * một thực thể thử ({@code AuditedThing}) và các đường dẫn thử của {@link TestEndpoints} cho bảo mật và định dạng lỗi.
 * Lớp này không nằm trong jar phân loại {@code tests}, nên không lọt sang test của dịch vụ.
 */
@SpringBootApplication
public class TestApplication {

    @Bean
    Declarables testCopyQueues() {
        return ConsumerQueues.declare("test.copy", "test.#");
    }

    /** Mở rõ một đường {@code /v1/**} cho {@code OWNER_VIEWER}, như một dịch vụ thật sẽ làm (và chỉ cho vai trò đó). */
    @Bean
    BmyAuthorizationRules ownerViewRules() {
        return requests -> requests.requestMatchers("/v1/owner-view/**").hasRole("OWNER_VIEWER");
    }

    /** Đường dẫn thử cho {@code SecurityIntegrationTest} và {@code ProblemHandlerIntegrationTest}. */
    @RestController
    static class TestEndpoints {

        record EchoRequest(@NotBlank String name) {
        }

        @GetMapping("/v1/ping")
        String ping() {
            return "pong";
        }

        /** Đường ngoài {@code /v1/**}: vẫn chịu chặn mặc định theo vai trò. */
        @GetMapping("/v2/ping")
        String pingV2() {
            return "pong v2";
        }

        /** Mở riêng cho {@code OWNER_VIEWER} bằng bean {@code ownerViewRules} (không cho ADMIN, STAFF). */
        @GetMapping("/v1/owner-view/ping")
        String ownerViewPing() {
            return "pong";
        }

        @PostMapping("/v1/config")
        @PreAuthorize("hasRole('ADMIN')")
        String changeConfig() {
            return "ok";
        }

        @GetMapping("/public/hello")
        String hello() {
            return "xin chào";
        }

        @GetMapping("/public/guarded")
        @PreAuthorize("hasRole('ADMIN')")
        String guardedPublic() {
            return "ok";
        }

        @GetMapping("/v1/boom")
        String boom() {
            throw new DomainException(HttpStatus.CONFLICT, "X_CODE", "lý do");
        }

        @GetMapping("/v1/crash")
        String crash() {
            throw new IllegalStateException("chi tiết bí mật của máy chủ");
        }

        @GetMapping("/v1/me")
        Map<String, String> me() {
            return Map.of("id", CurrentUser.id(), "name", CurrentUser.name());
        }

        @PostMapping("/v1/echo")
        EchoRequest echo(@Valid @RequestBody EchoRequest request) {
            return request;
        }

        @GetMapping("/v1/echo")
        int echoSize(@RequestParam @Min(1) int size) {
            return size;
        }

        @GetMapping("/v1/stale")
        String stale() {
            throw new OptimisticLockingFailureException("phiên bản cũ");
        }

        @GetMapping("/v1/stale-jpa")
        String staleJpa() {
            throw new OptimisticLockException("phiên bản cũ");
        }

        /** Khóa chết của PostgreSQL ({@code 40P01}) sau lớp dịch lỗi của Spring. */
        @GetMapping("/v1/deadlock")
        String deadlock() {
            throw new CannotAcquireLockException("deadlock detected");
        }

        @GetMapping("/v1/pessimistic-lock")
        String pessimisticLock() {
            throw new PessimisticLockingFailureException("could not obtain lock");
        }

        /** Đi qua lượt chuyển {@code /error} của bộ chứa servlet, không qua bộ xử lý ngoại lệ của MVC. */
        @GetMapping("/public/send-error")
        void sendError(@RequestParam int status, HttpServletResponse response) throws IOException {
            response.sendError(status);
        }
    }
}
