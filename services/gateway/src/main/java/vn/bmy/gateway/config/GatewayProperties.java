package vn.bmy.gateway.config;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

/**
 * Cấu hình riêng của gateway ({@code bmy.gateway.*}).
 *
 * @param services         tên dịch vụ → địa chỉ gốc (ví dụ {@code property} → {@code http://property-service:8101}).
 *                         Địa chỉ trống thì dịch vụ đó không có route.
 * @param requiredServices dịch vụ bắt buộc có địa chỉ; thiếu thì gateway không khởi động.
 * @param webOrigins       nguồn được gọi chéo (CORS), một chuỗi, các nguồn cách nhau bằng dấu phẩy. Trống thì không cho
 *                         gọi chéo nguồn nào.
 */
@ConfigurationProperties("bmy.gateway")
public record GatewayProperties(Map<String, String> services, Set<String> requiredServices, String webOrigins) {

    public GatewayProperties {
        services = services == null ? Map.of() : services;
        requiredServices = requiredServices == null ? Set.of() : requiredServices;
    }

    /** Các nguồn của {@code webOrigins}, đã bỏ khoảng trắng và phần tử rỗng. */
    public List<String> webOriginList() {
        if (!StringUtils.hasText(webOrigins)) {
            return List.of();
        }
        return Arrays.stream(webOrigins.split(",")).map(String::trim).filter(StringUtils::hasText).toList();
    }

    /** Tên biến môi trường chứa địa chỉ của một dịch vụ, theo quy ước {@code BMY_<TÊN>_URL}. */
    public static String urlVariable(String service) {
        return "BMY_" + service.toUpperCase(java.util.Locale.ROOT) + "_URL";
    }
}
