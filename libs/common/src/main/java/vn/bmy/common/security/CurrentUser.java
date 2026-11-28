package vn.bmy.common.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Người dùng của yêu cầu đang xử lý, đọc từ mã đăng nhập trong {@link SecurityContextHolder}.
 *
 * <p>Khi không có người dùng đăng nhập (sự kiện từ RabbitMQ, việc chạy theo lịch, khách ở {@code /public/**}),
 * cả hai phương thức trả {@link #SYSTEM}.
 */
public final class CurrentUser {

    /** Giá trị khi không có người dùng đăng nhập. */
    public static final String SYSTEM = "system";

    private CurrentUser() {
    }

    /** Mã người dùng: claim {@code sub} của mã đăng nhập; {@code system} khi không có người dùng. */
    public static String id() {
        Jwt jwt = currentJwt();
        return jwt == null || jwt.getSubject() == null ? SYSTEM : jwt.getSubject();
    }

    /**
     * Tên đăng nhập: claim {@code preferred_username}; nếu mã không có claim đó thì dùng {@code sub};
     * {@code system} khi không có người dùng.
     */
    public static String name() {
        Jwt jwt = currentJwt();
        if (jwt == null) {
            return SYSTEM;
        }
        String username = jwt.getClaimAsString("preferred_username");
        return username == null || username.isBlank() ? id() : username;
    }

    private static Jwt currentJwt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication instanceof JwtAuthenticationToken token && token.isAuthenticated() ? token.getToken() : null;
    }
}
