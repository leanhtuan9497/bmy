# property-service

Giữ dữ liệu gốc về chủ nhà (sau này thêm cơ sở và phòng). Phát sự kiện cho các dịch vụ khác. Hiện có phần **chủ nhà** (Task 7).

Gói gốc `vn.bmy.property`, cổng 8101, database `property_db`. Đường dẫn dịch vụ phục vụ là `/v1/...`; qua gateway là `/api/property/v1/...`.

## Chạy dịch vụ

Cần PostgreSQL và RabbitMQ (xem `ha-tang.md`) và Keycloak (hoặc hai địa chỉ giả để khởi động):

```bash
export PROPERTY_DB_PASSWORD=...            # mật khẩu trong infra/.env
export BMY_ISSUER_URI=http://localhost:8081/realms/bmy
export BMY_JWK_SET_URI=http://localhost:8081/realms/bmy/protocol/openid-connect/certs
./mvnw -pl services/property-service spring-boot:run
```

## Cấu hình (`application.yml`)

| Thuộc tính | Giá trị |
|---|---|
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/property_db` |
| `spring.datasource.username` / `password` | `property_db` / biến `PROPERTY_DB_PASSWORD` |
| `spring.jpa.open-in-view` | `false` |
| `spring.jpa.hibernate.ddl-auto` | `validate` (cấu trúc chỉ đổi bằng Flyway) |
| `...jwt.issuer-uri` / `jwk-set-uri` | biến `BMY_ISSUER_URI` / `BMY_JWK_SET_URI` (bắt buộc, xem `libs-common.md`) |
| `server.port` | `8101` |

## Chạy test

```bash
./mvnw -q -pl services/property-service -am verify
```

Cần Docker đang chạy (PostgreSQL và RabbitMQ thật qua Testcontainers).

- `OwnerApiTest` (14 test): 9 test của brief (tạo và sự kiện, STAFF không tạo được, STAFF liệt kê được, tên trống 400, id lạ 404, STAFF không thấy tài khoản ngân hàng, mỗi lần sửa tăng `aggregateVersion`, lỗi kiểm tra không phát sự kiện, trường kiểm toán) và 5 test thêm (ngừng dùng idempotent và phát một lần, STAFF không sửa hay ngừng dùng, sửa chủ nhà đã ngừng, lọc `active` và sắp theo tên, email sai).
- `OwnerConcurrencyTest` (2 test): ghi với phiên bản cũ bị khóa lạc quan chặn; thua cuộc đua thì API trả 409 `CONCURRENT_UPDATE`.
- `ContextLoadsTest` (1 test).

## Bảng `owner` (`V1__owner.sql`)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | `uuid` khóa chính | |
| `name` | `text` not null | |
| `kind` | `text` not null | `SELF` hoặc `EXTERNAL` (ràng buộc `check`) |
| `phone`, `email` | `text` | |
| `bank_name`, `bank_account_number`, `bank_account_holder` | `text` | tài khoản nhận tiền của chủ nhà |
| `active` | `boolean` not null, mặc định `true` | |
| `version` | `bigint` not null, mặc định 0 | khóa lạc quan (`@Version`); cũng là `aggregateVersion` của sự kiện |
| `created_at`, `created_by`, `updated_at`, `updated_by` | | bốn cột kiểm toán, tự điền |

## API chủ nhà

Mọi đường dẫn cần đăng nhập. Vai trò ghi bên dưới.

| Phương thức, đường dẫn | Vai trò | Kết quả |
|---|---|---|
| `POST /v1/owners` | ADMIN | 201, `OwnerResponse` |
| `GET /v1/owners?active=true\|false` | ADMIN, STAFF | 200, danh sách tối đa 200 dòng, sắp theo tên; bỏ `active` thì lấy cả hai |
| `GET /v1/owners/{id}` | ADMIN, STAFF | 200, hoặc 404 `OWNER_NOT_FOUND` |
| `PUT /v1/owners/{id}` | ADMIN | 200. Ghi đè mọi trường; sửa được cả chủ nhà đã ngừng dùng (không bật lại). Không có gì đổi thì vẫn 200, không sự kiện, phiên bản giữ nguyên |
| `POST /v1/owners/{id}/deactivate` | ADMIN | 200. Đã ngừng rồi thì vẫn 200, không sự kiện mới, phiên bản giữ nguyên |

Chưa có đường bật lại chủ nhà. Từ chối ngừng dùng khi còn cơ sở đang hoạt động (409 `HAS_ACTIVE_CHILDREN`) sẽ thêm ở Task 8.

### Yêu cầu `OwnerRequest` (POST, PUT)

| Trường | Ràng buộc |
|---|---|
| `name` | bắt buộc, không rỗng, tối đa 200 ký tự (khoảng trắng đầu cuối bị cắt) |
| `kind` | bắt buộc, `SELF` hoặc `EXTERNAL` |
| `phone` | tùy chọn, tối đa 30 ký tự (văn bản tự do) |
| `email` | tùy chọn, đúng dạng email, tối đa 200 ký tự |
| `bankName`, `bankAccountNumber`, `bankAccountHolder` | tùy chọn, mỗi trường tối đa 100 ký tự |

Thông điệp lỗi kiểm tra bằng tiếng Việt, đặt thẳng trên từng ràng buộc (ví dụ "Tên không được để trống").

### Phản hồi `OwnerResponse`

`id, name, kind, phone, email, bankName, bankAccountNumber, bankAccountHolder, active`. Trường không có giá trị là `null`.

### STAFF không thấy gì

Ba trường `bankName`, `bankAccountNumber`, `bankAccountHolder` chỉ trả cho ADMIN. Với STAFF chúng là `null`, ở cả `GET /v1/owners/{id}` lẫn danh sách.

### Mã lỗi

| `code` | HTTP | Khi nào |
|---|---|---|
| `VALIDATION_FAILED` | 400 | thân yêu cầu sai (kèm `errors[{field, message}]`) |
| `FORBIDDEN` | 403 | không đủ vai trò |
| `OWNER_NOT_FOUND` | 404 | không có chủ nhà với `id` này |
| `OWNER_INACTIVE` | 409 | `OwnerService.requireActive` gặp chủ nhà đã ngừng (dành cho cơ sở ở Task 8) |
| `CONCURRENT_UPDATE` | 409 | hai người sửa cùng bản ghi cùng lúc; người đến sau tải lại rồi thử lại |

Các mã chung (401, 400 `MALFORMED_REQUEST`...) xem `libs-common.md`.

## Sự kiện phát ra

`OwnerUpserted` (routing key `property.owner.upserted.v1`, phiên bản định dạng 1), mang toàn bộ trạng thái: `ownerId, name, kind, active`. Ghi vào bảng chờ gửi cùng giao dịch khi **tạo**, **sửa** và **ngừng dùng**. `aggregateId` = mã chủ nhà.

`aggregateVersion` = cột `version` sau khi lưu. Chủ nhà mới tạo có số **0**; mỗi lần sửa hoặc ngừng dùng có thay đổi thật tăng đúng 1 (0, 1, 2...), không nhảy cóc. `PUT` không đổi nội dung, hoặc `deactivate` trên chủ nhà đã ngừng, không phát sự kiện và không đổi phiên bản.

Thân tin lấy từ cột `jsonb` của bảng chờ gửi nên có khoảng trắng sau dấu hai chấm; bên nhận đọc bằng bộ phân tích JSON, đừng so chuỗi.

## Khóa lạc quan

Cột `version` (`@Version`) tăng 1 mỗi lần ghi thật. Hai giao dịch cùng sửa một bản ghi: giao dịch sau không khớp `version` và nhận `OptimisticLockingFailureException`; `ConcurrencyHandler` đổi thành 409 `CONCURRENT_UPDATE`. Handler này đặt `@Order(HIGHEST_PRECEDENCE)` vì `ProblemHandler` của thư viện bắt mọi `Exception` thành 500.
