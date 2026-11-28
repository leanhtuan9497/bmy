# BMY: hệ thống quản lý cho thuê lưu trú

## Phiên bản

Tra ngày 2026-11-28 trên Maven Central và start.spring.io. Chỉ dùng bản phát hành chính thức (không milestone, RC, snapshot).

| Thành phần | Bản | Lý do |
|---|---|---|
| Java | 25 | Chốt trong thiết kế. JDK dùng khi dựng: Temurin 25.0.5.1. |
| Maven | 3.9.16 (qua Maven Wrapper 3.3.4) | Bản 3.9.x mới nhất. Chạy bằng `./mvnw`, không cần cài Maven. |
| Spring Boot | 4.2.0 | Bản `release` mới nhất trên Maven Central và là bản mặc định của start.spring.io. Đã dựng và chạy test trên Java 25. |
| Spring Cloud | 2026.0.0 | start.spring.io ghép 2026.0.0 với Spring Boot `>=4.2.0-M1 and <4.3.0-M1`. BOM này khai báo `spring-boot.version` 4.2.0. Spring Cloud Gateway 5.1.0. |
| Testcontainers | 2.0.5 | Bản Spring Boot 4.2.0 quản lý (`testcontainers.version`), cũng là bản 2.x mới nhất. Tên artifact dạng `testcontainers-postgresql`, gói `org.testcontainers.postgresql`. |
| WireMock | 3.13.2 (`org.wiremock:wiremock-standalone`) | Bản ổn định mới nhất; dòng 4.x vẫn là beta. Spring Boot không quản lý WireMock. Bản `standalone` đóng gói sẵn Jetty riêng nên không đụng Jetty 12 của Spring Boot. |

Ảnh container dùng trong kiểm thử: `postgres:18-alpine`, `rabbitmq:4.4-management-alpine`.
