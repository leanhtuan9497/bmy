package vn.bmy.gateway.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

/**
 * Hai route cho mỗi dịch vụ có địa chỉ trong {@code bmy.gateway.services}:
 *
 * <ul>
 *   <li>{@code /api/<tên>/v<số>/**} → dịch vụ, bỏ hai đoạn đầu ({@code /api/property/v1/owners} thành {@code /v1/owners});
 *       đường khác dưới {@code /api/<tên>/} (như {@code /actuator/**} của dịch vụ) không có route, trả 404 {@code ROUTE_NOT_FOUND};</li>
 *   <li>{@code /public/<tên>/**} → {@code /public/**} của dịch vụ ({@code /public/property/ping} thành {@code /public/ping}).</li>
 * </ul>
 *
 * Chuỗi truy vấn giữ nguyên. Dịch vụ không có địa chỉ thì không có route (gọi tới trả 404 {@code ROUTE_NOT_FOUND}),
 * trừ dịch vụ bắt buộc: thiếu địa chỉ thì gateway không khởi động.
 */
@Configuration(proxyBeanMethods = false)
class RouteConfig {

    private static final Logger log = LoggerFactory.getLogger(RouteConfig.class);

    @Bean
    RouteLocator bmyRoutes(RouteLocatorBuilder builder, GatewayProperties properties) {
        for (String required : properties.requiredServices()) {
            if (!StringUtils.hasText(properties.services().get(required))) {
                throw new IllegalStateException("Thiếu địa chỉ của dịch vụ " + required + " (đặt qua biến môi trường "
                        + GatewayProperties.urlVariable(required) + ", ví dụ http://" + required + "-service:<cổng>)."
                        + " Gateway không khởi động khi thiếu dịch vụ bắt buộc.");
            }
        }
        RouteLocatorBuilder.Builder routes = builder.routes();
        properties.services().forEach((name, url) -> {
            if (!StringUtils.hasText(url)) {
                log.info("Dịch vụ {} chưa có địa chỉ ({}): không tạo route", name, GatewayProperties.urlVariable(name));
                return;
            }
            String target = url.trim();
            routes.route(name + "-api", r -> r.path("/api/" + name + "/{version:v[0-9]+}/**")
                    .filters(f -> f.stripPrefix(2))
                    .uri(target));
            routes.route(name + "-public", r -> r.path("/public/" + name + "/**")
                    .filters(f -> f.rewritePath("^/public/" + name + "/?(?<rest>.*)$", "/public/${rest}"))
                    .uri(target));
            log.info("Route /api/{}/v<số>/** và /public/{}/** → {}", name, name, target);
        });
        return routes.build();
    }
}
