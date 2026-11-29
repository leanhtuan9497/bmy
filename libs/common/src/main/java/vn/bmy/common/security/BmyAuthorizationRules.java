package vn.bmy.common.security;

import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;

/**
 * Luật phân quyền theo đường dẫn do dịch vụ thêm vào chuỗi lọc chung, trước luật mặc định
 * "mọi đường còn lại chỉ cho {@code ADMIN}, {@code STAFF}".
 *
 * <p>Đây là cách duy nhất để mở một đường (ngoài {@code /public/**} và health) cho vai trò khác
 * ({@code OWNER_VIEWER}, {@code TENANT}).
 * Mỗi dịch vụ khai một bean, để mọi đường được mở nằm ở một chỗ đọc được:
 *
 * <pre>{@code
 * @Bean
 * BmyAuthorizationRules ownerViewRules() {
 *     return requests -> requests.requestMatchers(HttpMethod.GET, "/v1/owner-reports/**").hasRole("OWNER_VIEWER");
 * }
 * }</pre>
 *
 * <p>Luật khớp đầu tiên thắng: một đường đã khai ở đây không còn chịu luật mặc định, nên muốn giữ cả {@code ADMIN},
 * {@code STAFF} thì ghi rõ ({@code hasAnyRole("ADMIN", "STAFF", "OWNER_VIEWER")}). Nhiều bean thì áp theo
 * {@code @Order}. Không dùng {@code anyRequest()} ở đây (Spring Security từ chối luật đứng sau {@code anyRequest}).
 */
@FunctionalInterface
public interface BmyAuthorizationRules {

    void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry requests);
}
