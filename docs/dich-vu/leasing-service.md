# leasing-service

Dịch vụ Cho thuê: sẽ giữ hợp đồng, kỳ tính phí và các khoản khách nợ (xem bản thiết kế, phần Cho thuê). **Hiện có khung** (Kế hoạch 2a, Task 8) **và bản sao chủ nhà, cơ sở** (Task 9): chạy được, đóng ảnh, nằm trong Compose, có route ở gateway, một hàng đợi, hai bản sao cha và hai API đọc. Chưa có bảng nghiệp vụ của Cho thuê.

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

Bảo mật, bảng chờ gửi, bảng `processed_event`, lượt Flyway chung, kiểm tra cấu hình RabbitMQ và số đo hàng đợi lỗi đến từ `bmy-common` (xem `libs-common.md`): mọi đường dẫn bị từ chối với vai trò không phải `ADMIN`/`STAFF`, trừ `/public/**` và `/actuator/health/**`. Khi khởi động, lượt Flyway chung áp 3 migration của `libs/common`; lượt của dịch vụ áp `V1__property_copies`.

Compose (`infra/docker-compose.yml`): container `leasing-service`, `mem_limit: 512m`, healthcheck `/actuator/health`, phụ thuộc PostgreSQL, RabbitMQ, Keycloak, bộ thu OTLP. Gateway nhận `BMY_LEASING_URL=http://leasing-service:8102`. Ảnh CI: `ghcr.io/<chủ kho>/bmy-leasing-service` (xem `ci.md`).

## Chạy test

```bash
./mvnw -q -pl services/leasing-service -am verify
```

Cần Docker (Testcontainers: PostgreSQL và RabbitMQ thật). Hiện có `ContextLoadsTest` (1) và `OwnerPropertyCopyTest` (12, xem "Bản sao"), cùng chạy trên `IntegrationTestBase`. `src/test/resources/application.properties` đặt `bmy.consumer.retry-initial=10ms` để test bên nhận sự kiện (2b) không phải chờ lâu giữa các lần thử lại. Phụ thuộc test gồm `awaitility`.

## Cấu trúc mã

Chia gói theo tầng, như `property-service`. Chỉ tạo gói khi có lớp.

| Gói | Hiện có | Các kế hoạch sau thêm |
|---|---|---|
| `vn.bmy.leasing` | `LeasingServiceApplication` | |
| `listener` | `PropertyCopyListener` | bên nhận sự kiện còn lại của property-service (Task 10), của Tài chính... |
| `config` | `MessagingConfig` | |
| `service`, `repository`, `controller`, `dto` | `PropertyCopyService`, `OwnerCopyRepository`, `PropertyCopyRepository`, `PropertyCopyController`, `OwnerCopyResponse`, `PropertyCopyResponse` | nghiệp vụ, truy cập dữ liệu, API (2b trở đi) |
| `entity`, `exception` | | thực thể, lỗi riêng (2b trở đi) |

Chưa có `spring-boot-starter-data-jpa`; trình điều khiển PostgreSQL ở phạm vi `runtime`. Bản sao dữ liệu dùng `JdbcTemplate`; kế hoạch 2b thêm JPA khi có thực thể.

## Bản sao chủ nhà và cơ sở (Task 9)

Leasing không gọi property-service; nó giữ bản sao dữ liệu cha, cập nhật từ sự kiện (Q-37, Q-45 mục 9).

### Bảng (`V1__property_copies.sql`)

Bốn bảng, mỗi bảng có bốn cột kiểm toán (người ghi luôn là `system`) và một cột `version` cho đúng một loại sự kiện. **Không có khóa ngoại** giữa chúng: tin của con có thể đến trước tin của cha. Task 9 chỉ ghi `owner_copy` và `property_copy`; `unit_copy` và `unit_items_copy` tạo sẵn cho Task 10 để khỏi cần migration thứ hai.

| Bảng | Cột chính | Chỉ mục |
|---|---|---|
| `owner_copy` | `id` (khóa), `name`, `kind`, `active`, `version` | |
| `property_copy` | `id`, `owner_id`, `name`, `kind`, `address` (có thể rỗng), `active`, `version` | `property_copy_owner_idx(owner_id)` |
| `unit_copy` | `id`, `property_id`, `owner_id`, `code`, `name`, `kind`, `listed_rent_vnd`, `active`, `version` | `unit_copy_property_idx(property_id, code)` |
| `unit_items_copy` | `unit_id` (khóa), `items` (jsonb), `version` | |

### Hàng đợi và sự kiện nghe

`MessagingConfig.PROPERTY_COPY_QUEUE = "leasing.property-copy"`, khai bằng `ConsumerQueues.declare`, kèm `leasing.property-copy.dlq`. Một hàng đợi cho cả bốn loại (một luồng nhận, ít hàng đợi phải theo dõi); Task 10 thêm hai routing key. Hiện gắn với:

| Routing key | Việc |
|---|---|
| `property.owner.upserted.v1` | ghi `owner_copy` |
| `property.property.upserted.v1` | ghi `property_copy` |

`PropertyCopyListener.onMessage` đọc phong bì bằng `EventJson.mapper()` và rẽ theo `type` của phong bì (không theo routing key của tin, vì tin phát lại từ hàng đợi lỗi mang routing key khác), rồi gọi trong `IdempotentConsumer.runOnce(eventId, "leasing.property-copy", ...)`.

| Tình huống | Xử lý |
|---|---|
| Sự kiện trùng (cùng `eventId`) | `runOnce` thấy dấu trong `processed_event`, không làm gì |
| Tin cũ hơn bản đang giữ (`aggregateVersion` nhỏ hơn) | không ghi (số dòng của câu upsert là 0) |
| Cùng số phiên bản (phát lại, hay sự kiện khác cùng số) | ghi đè |
| Tin của con đến trước tin của cha | ghi bình thường; `ownerName` của cơ sở là `null` tới khi chủ nhà về |
| `type` lạ trên hàng đợi này | log `WARN` "Bỏ qua tin loại lạ ...", bỏ qua, không lỗi, không vào hàng đợi lỗi |
| Tin hỏng (không phải JSON, không có `type`, thân sai dạng) | log `WARN` "Không đọc được tin ..." mỗi lần, ném lỗi; thử 3 lần rồi sang `leasing.property-copy.dlq`; tin sau vẫn được xử lý |

So phiên bản nằm trong một câu lệnh, không đọc rồi ghi: `insert ... on conflict (id) do update set ... where <bảng>.version <= excluded.version`. Hai tin song song của cùng đối tượng không vượt nhau; nghĩa giống `VersionGuard.isStale`.

### API

Chỉ `ADMIN`, `STAFF` (chặn mặc định của thư viện); vai trò khác nhận 403 `FORBIDDEN`.

| Đường | Trả về |
|---|---|
| `GET /v1/owners/{id}` | `{id, name, kind, active}` |
| `GET /v1/properties/{id}` | `{id, ownerId, ownerName, name, kind, address, active}`; `ownerName` là `null` khi chưa có bản sao chủ nhà |

### Mã lỗi

| `code` | HTTP | Khi nào |
|---|---|---|
| `OWNER_NOT_FOUND` | 404 | "Chưa có chủ nhà này trong dữ liệu Cho thuê" |
| `PROPERTY_NOT_FOUND` | 404 | "Chưa có cơ sở này trong dữ liệu Cho thuê" |

Thiếu bản sao có thể do sự kiện chưa tới hoặc property-service chưa có đối tượng đó; dịch vụ ra đời sau nạp dữ liệu bằng "phát lại toàn bộ" của property-service.
