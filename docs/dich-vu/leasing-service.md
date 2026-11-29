# leasing-service

Dịch vụ Cho thuê: sẽ giữ hợp đồng, kỳ tính phí và các khoản khách nợ (xem bản thiết kế, phần Cho thuê). **Hiện chỉ có khung** (Kế hoạch 2a, Task 8): chạy được, đóng ảnh, nằm trong Compose, có route ở gateway, chưa có bảng nghiệp vụ, API hay bên nhận sự kiện.

Gói gốc `vn.bmy.leasing`, cổng **8102**, database `leasing_db` (tài khoản `leasing_db`, mật khẩu `LEASING_DB_PASSWORD`). Đường dẫn dịch vụ phục vụ là `/v1/...`; qua gateway là `/api/leasing/v1/...`. Trong Docker không mở cổng ra máy.

## Chạy dịch vụ

Cần PostgreSQL, RabbitMQ (xem `ha-tang.md`) và Keycloak (hoặc hai địa chỉ giả để khởi động):

```bash
export LEASING_DB_PASSWORD=...             # mật khẩu trong infra/.env
export BMY_ISSUER_URI=http://localhost:8081/realms/bmy
export BMY_JWK_SET_URI=http://localhost:8081/realms/bmy/protocol/openid-connect/certs
./mvnw -pl services/leasing-service spring-boot:run
```

Trong Compose: `docker compose -f infra/docker-compose.yml up -d --build --wait`; gọi thử qua gateway (`/api/leasing/v1/khong-co` trả 404 `NOT_FOUND` do chính dịch vụ này, còn `ROUTE_NOT_FOUND` là do gateway chưa có route).

## Cấu hình (`application.yml`)

Giống `property-service`, trừ tên, cổng, database và không có phần JPA.

| Thuộc tính | Giá trị |
|---|---|
| `spring.application.name` | `leasing-service` |
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/leasing_db` |
| `spring.datasource.username` / `password` | `leasing_db` / biến `LEASING_DB_PASSWORD` |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` / `jwk-set-uri` | biến `BMY_ISSUER_URI` / `BMY_JWK_SET_URI` |
| `server.port` | `8102` |
| `management.*` | chỉ mở `/actuator/health`; dấu vết và số đo xuất OTLP khi `BMY_OTLP_ENABLED=true` (`BMY_OTLP_URL`, mặc định `http://localhost:4318`) |

Bảo mật, bảng chờ gửi, bảng `processed_event`, lượt Flyway chung, kiểm tra cấu hình RabbitMQ và số đo hàng đợi lỗi đến từ `bmy-common` (xem `libs-common.md`): mọi đường dẫn bị từ chối với vai trò không phải `ADMIN`/`STAFF`, trừ `/public/**` và `/actuator/health/**`. Khi khởi động, lượt Flyway chung áp 3 migration của `libs/common`; lượt của dịch vụ báo "No migrations found" (chưa có migration riêng).

Compose (`infra/docker-compose.yml`): container `leasing-service`, `mem_limit: 512m`, healthcheck `/actuator/health`, phụ thuộc PostgreSQL, RabbitMQ, Keycloak, bộ thu OTLP. Gateway nhận `BMY_LEASING_URL=http://leasing-service:8102`. Ảnh CI: `ghcr.io/<chủ kho>/bmy-leasing-service` (xem `ci.md`).

## Chạy test

```bash
./mvnw -q -pl services/leasing-service -am verify
```

Cần Docker (Testcontainers: PostgreSQL và RabbitMQ thật). Hiện có `ContextLoadsTest` (1 test, dựng toàn bộ ngữ cảnh trên `IntegrationTestBase`). `src/test/resources/application.properties` đặt `bmy.consumer.retry-initial=10ms` để test bên nhận sự kiện (2b) không phải chờ lâu giữa các lần thử lại. Phụ thuộc test gồm `awaitility`.

## Cấu trúc mã

Chia gói theo tầng, như `property-service`. Chỉ tạo gói khi có lớp.

| Gói | Hiện có | Các kế hoạch sau thêm |
|---|---|---|
| `vn.bmy.leasing` | `LeasingServiceApplication` | |
| `listener` | | bên nhận sự kiện của property-service (2b) |
| `entity`, `repository`, `service`, `controller`, `dto`, `exception`, `config` | | thực thể, truy cập dữ liệu, nghiệp vụ, API (2b trở đi) |

Chưa có `spring-boot-starter-data-jpa`; trình điều khiển PostgreSQL ở phạm vi `runtime`. Bản sao dữ liệu dùng `JdbcTemplate`; kế hoạch 2b thêm JPA khi có thực thể.
