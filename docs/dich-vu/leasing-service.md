# leasing-service

Dịch vụ Cho thuê: sẽ giữ hợp đồng, kỳ tính phí và các khoản khách nợ (xem bản thiết kế, phần Cho thuê). **Hiện có khung** (Kế hoạch 2a, Task 8) **và bản sao chủ nhà, cơ sở** (Task 9), **phòng và đồ đạc** (Task 10): chạy được, đóng ảnh, nằm trong Compose, có route ở gateway, một hàng đợi, bốn bản sao và ba API đọc. Chưa có bảng nghiệp vụ của Cho thuê.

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

Cần Docker (Testcontainers: PostgreSQL và RabbitMQ thật). Hiện có `ContextLoadsTest` (1), `OwnerPropertyCopyTest` (13), `UnitCopyTest` (9), `PropertyCopyListenerBindingsTest` (1) và `CopyEndToEndTest` (6) (xem "Bản sao"), cùng chạy trên `IntegrationTestBase`; và ba lớp test đơn vị Java thuần, không cần Docker: `PaymentScheduleTest` (4), `ProrationTest` (6), `RentCalendarTest` (9) (xem "Lịch đóng tiền").

`CopyEndToEndTest` kiểm đầu cuối các bảo đảm của bên nhận: sự kiện gửi lại (cùng `eventId`) sau khi dịch vụ khởi động lại chỉ xử lý một lần; sai thứ tự giữ bản mới; phát lại cũ hơn bản sao giữ bản sao; phát lại bằng bản sao vô hại; hàng đợi bị xóa lúc dịch vụ dừng (tin lúc đó mất) được khai lại khi khởi động và dữ liệu về lại nhờ phát lại; tin hỏng sang hàng đợi lỗi, tin sau vẫn được ghi, gauge `bmy.consumer.dlq.depth` = 1. "Khởi động lại" mô hình bằng `RabbitListenerEndpointRegistry.stop()`/`start()` và `RabbitAdmin.initialize()` (việc RabbitAdmin làm khi mở kết nối), không dừng container dùng chung; `@AfterEach` luôn khai lại hàng đợi và chạy lại listener. Viết test mới cần dừng listener hay xóa hàng đợi thì giữ cách dọn đó: ngữ cảnh dùng chung với các lớp test khác. `src/test/resources/application.properties` đặt `bmy.consumer.retry-initial=10ms` để test bên nhận sự kiện (2b) không phải chờ lâu giữa các lần thử lại. Phụ thuộc test gồm `awaitility`.

## Cấu trúc mã

Chia gói theo tầng, như `property-service`. Chỉ tạo gói khi có lớp.

| Gói | Hiện có | Các kế hoạch sau thêm |
|---|---|---|
| `vn.bmy.leasing` | `LeasingServiceApplication` | |
| `listener` | `PropertyCopyListener` | bên nhận sự kiện của Tài chính... |
| `config` | `MessagingConfig` | |
| `service`, `repository`, `controller`, `dto` | `PropertyCopyService`, `RentCalendar`, `RentMonth`, `Proration`, `OwnerCopyRepository`, `PropertyCopyRepository`, `UnitCopyRepository`, `UnitItemsCopyRepository`, `PropertyCopyController`, `OwnerCopyResponse`, `PropertyCopyResponse`, `UnitCopyResponse`, `TenantService`, `TenantRepository`, `TenantController`, `TenantRequest`, `TenantResponse`, `TenantSummaryResponse` | nghiệp vụ, truy cập dữ liệu, API (2b trở đi) |
| `entity` | `PaymentSchedule`, `ScheduleKind`, `RentTiming`, `Tenant` | thực thể (2b trở đi) |
| `exception` | | lỗi riêng (2b trở đi) |

Có `spring-boot-starter-data-jpa` (từ 2b việc 4; `ddl-auto: validate` chỉ kiểm các thực thể đã ánh xạ, `open-in-view: false`) và trình điều khiển PostgreSQL ở phạm vi `compile`. Bản sao dữ liệu của Tài sản vẫn dùng `JdbcTemplate`; thực thể mới dùng JPA, kế thừa `Auditable`, khóa lạc quan `@Version`.

## Bản sao chủ nhà, cơ sở, phòng và đồ đạc (Task 9, Task 10)

Leasing không gọi property-service; nó giữ bản sao dữ liệu cha, cập nhật từ sự kiện (Q-37, Q-45 mục 9).

### Bảng (`V1__property_copies.sql`)

Bốn bảng, mỗi bảng có bốn cột kiểm toán (người ghi luôn là `system`) và một cột `version` cho đúng một loại sự kiện. **Không có khóa ngoại** giữa chúng: tin của con có thể đến trước tin của cha. Task 9 tạo cả bốn; Task 10 bắt đầu ghi `unit_copy` và `unit_items_copy` mà không cần migration mới (hình bảng đã khớp).

`unit_items_copy.items` là mảng JSON `[{"name", "quantity", "condition"}]` (đúng thứ tự trong sự kiện), ghi bằng `EventJson.mapper()`. Danh sách rỗng ghi thành `[]` (không bỏ qua): nghĩa là phòng không còn đồ nào.

| Bảng | Cột chính | Chỉ mục |
|---|---|---|
| `owner_copy` | `id` (khóa), `name`, `kind`, `active`, `version` | |
| `property_copy` | `id`, `owner_id`, `name`, `kind`, `address` (có thể rỗng), `active`, `version` | `property_copy_owner_idx(owner_id)` |
| `unit_copy` | `id`, `property_id`, `owner_id`, `code`, `name`, `kind`, `listed_rent_vnd`, `active`, `version` | `unit_copy_property_idx(property_id, code)` |
| `unit_items_copy` | `unit_id` (khóa), `items` (jsonb), `version` | |

### Hàng đợi và sự kiện nghe

`MessagingConfig.PROPERTY_COPY_QUEUE = "leasing.property-copy"`, khai bằng `ConsumerQueues.declare`, kèm `leasing.property-copy.dlq`. Một hàng đợi cho cả bốn loại (một luồng nhận, ít hàng đợi phải theo dõi). Hàng đợi đã có trên broker được thêm liên kết mới khi dịch vụ khởi động, không cần xóa. Gắn với:

| Routing key | Việc | Phương thức |
|---|---|---|
| `property.owner.upserted.v1` | ghi `owner_copy` | `PropertyCopyService.applyOwner` |
| `property.property.upserted.v1` | ghi `property_copy` | `applyProperty` |
| `property.unit.upserted.v1` | ghi `unit_copy` | `applyUnit` |
| `property.unit-items.replaced.v1` | thay `unit_items_copy` của phòng | `applyUnitItems` |

`PropertyCopyListener.onMessage` đọc phong bì bằng `EventJson.mapper()` và rẽ theo `type` của phong bì (không theo routing key của tin, vì tin phát lại từ hàng đợi lỗi mang routing key khác) qua một bảng `type` → nhánh xử lý, rồi gọi trong `IdempotentConsumer.runOnce(eventId, "leasing.property-copy", ...)` (dấu đã xử lý và lệnh ghi chung một giao dịch). **Thêm routing key vào `MessagingConfig` thì phải thêm nhánh vào bảng đó:** `PropertyCopyListenerBindingsTest` đọc mọi liên kết tới `leasing.property-copy` trong ngữ cảnh và thất bại nếu khóa nào không có nhánh (hoặc nhánh nào không có khóa); không có test này, tin của khóa thiếu nhánh rơi vào "loại lạ", được xác nhận và mất.

**Gỡ một routing key khỏi `MessagingConfig` không gỡ liên kết trên broker.** `RabbitAdmin` chỉ khai thêm, không xóa liên kết đã có: hàng đợi bền `leasing.property-copy` vẫn nhận tin của khóa cũ. Nếu nhánh của khóa đó cũng bị bỏ, tin của nó thành "loại lạ": ghi log `WARN`, được xác nhận và mất. Khi gỡ một khóa, gỡ tay liên kết trên broker (trang quản trị RabbitMQ → Exchanges → `bmy.events` → Bindings → "Unbind" dòng tới `leasing.property-copy`, hoặc `rabbitmqadmin delete binding source=bmy.events destination=leasing.property-copy destination_type=queue properties_key=<khóa>`) cùng lúc triển khai bản mới.

**Phiên bản theo từng cặp (đối tượng, loại sự kiện).** `UnitUpserted` và `UnitItemsReplaced` dùng chung dãy `unit.version` của property-service nhưng mỗi loại so với cột `version` của bảng mình ghi: `unit_copy.version` cho phòng, `unit_items_copy.version` cho đồ đạc. Ví dụ: `UnitUpserted` v2 tới trước `UnitItemsReplaced` v1 thì giữ cả hai; `UnitItemsReplaced` v0 sau v1 bị bỏ dù phòng đang ở v4, `UnitUpserted` v3 sau v4 bị bỏ dù đồ đạc chỉ ở v1.

| Tình huống | Xử lý |
|---|---|
| Sự kiện trùng (cùng `eventId`) | `runOnce` thấy dấu trong `processed_event`, không làm gì (cả sau khi dịch vụ khởi động lại: dấu nằm trong database) |
| Hàng đợi `leasing.property-copy` bị xóa | khai lại khi dịch vụ khởi động (và khi listener kết nối lại: container của Spring AMQP tự gọi `RabbitAdmin.initialize()` khi thấy thiếu hàng đợi); tin gửi lúc không có hàng đợi đã mất, nạp lại bằng "phát lại toàn bộ" của property-service |
| Tin cũ hơn bản đang giữ (`aggregateVersion` nhỏ hơn) | không ghi (số dòng của câu upsert là 0) |
| Cùng số phiên bản (phát lại, hay sự kiện khác cùng số) | ghi đè |
| Tin của con đến trước tin của cha | ghi bình thường; `ownerName` của cơ sở, `propertyName`/`ownerName` của phòng là `null` tới khi cha về (nối trái lúc đọc, không cần phát lại tin của con) |
| Đồ đạc đến trước phòng | ghi `unit_items_copy`; `GET /v1/units/{id}` vẫn 404 tới khi `UnitUpserted` về, rồi trả kèm đồ đạc |
| `UnitItemsReplaced` có `items` rỗng | ghi `[]` (xóa hết đồ) |
| `UnitItemsReplaced` thiếu `items` (`null`) | tin sai dạng: ném lỗi, thử 3 lần rồi sang hàng đợi lỗi; không ghi |
| `type` lạ trên hàng đợi này | log `WARN` "Bỏ qua tin loại lạ ...", bỏ qua, không lỗi, không vào hàng đợi lỗi |
| Tin hỏng (không phải JSON, không có `type`, thân sai dạng) | log `WARN` "Không đọc được tin trên leasing.property-copy (messageId=..., routingKey=...): <tên lớp ngoại lệ>" mỗi lần, ném lỗi; thử 3 lần rồi sang `leasing.property-copy.dlq`; tin sau vẫn được xử lý. Dòng này chỉ có tên lớp ngoại lệ, không có thông điệp: lỗi phân tích JSON chép một mẩu thân tin vào thông điệp |
| Lỗi khi ghi (database chết, vi phạm ràng buộc) | thử 3 lần rồi sang hàng đợi lỗi. Dòng `ERROR` của thư viện ("Bỏ tin sang hàng đợi lỗi ...") chỉ có hàng đợi, `messageId`, routing key và chuỗi tên lớp ngoại lệ kèm `SQLState`, tên ràng buộc; không có "Failing row contains (...)" của PostgreSQL (`OwnerPropertyCopyTest.databaseFailureGoesToDlqWithoutRowDataInLog`) |

So phiên bản nằm trong một câu lệnh, không đọc rồi ghi: `insert ... on conflict (id) do update set ... where <bảng>.version <= excluded.version`. Hai tin song song của cùng đối tượng không vượt nhau; nghĩa giống `VersionGuard.isStale`.

### API

Chỉ `ADMIN`, `STAFF` (chặn mặc định của thư viện); vai trò khác nhận 403 `FORBIDDEN`.

| Đường | Trả về |
|---|---|
| `GET /v1/owners/{id}` | `{id, name, kind, active}` |
| `GET /v1/properties/{id}` | `{id, ownerId, ownerName, name, kind, address, active}`; `ownerName` là `null` khi chưa có bản sao chủ nhà |
| `GET /v1/units/{id}` | `{id, propertyId, propertyName, ownerId, ownerName, code, name, kind, listedRentVnd, active, items: [{name, quantity, condition}]}`; tên cha `null` khi chưa có bản sao cha; `items` rỗng khi chưa có đồ đạc; phòng ngừng dùng vẫn đọc được (`active: false`) |

### Mã lỗi

| `code` | HTTP | Khi nào |
|---|---|---|
| `OWNER_NOT_FOUND` | 404 | "Chưa có chủ nhà này trong dữ liệu Cho thuê" |
| `PROPERTY_NOT_FOUND` | 404 | "Chưa có cơ sở này trong dữ liệu Cho thuê" |
| `UNIT_NOT_FOUND` | 404 | "Chưa có phòng này trong dữ liệu Cho thuê" (cả khi đồ đạc đã về mà phòng chưa) |

Thiếu bản sao có thể do sự kiện chưa tới hoặc property-service chưa có đối tượng đó; dịch vụ ra đời sau nạp dữ liệu bằng "phát lại toàn bộ" của property-service.

## Khách thuê (kế hoạch 2b, việc 4)

Bảng `tenant` (`V2__tenant.sql`): `id`, `full_name`, `phone`, `email`, `id_number`, `date_of_birth`, `nationality`, `search_text`, `version`, bốn cột kiểm toán. `search_text` = tên và điện thoại, chữ thường, bỏ dấu (`đ` thành `d`), tính trong `Tenant.fold` mỗi lần ghi; chỉ mục `tenant_search_idx` (`text_pattern_ops`). Tìm kiếm là `like %q%` (ký tự đại diện của `q` được thoát), nên chỉ mục chưa giúp tìm giữa chuỗi; đủ cho vài trăm khách. Bảng `stored_file` (ảnh giấy tờ) thuộc việc 5.

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `POST /v1/tenants` | ADMIN, STAFF | `{fullName*, phone, email, idNumber, dateOfBirth, nationality}` → 201 `{id, fullName, phone, email, idNumber, dateOfBirth, nationality, idPhotos, version}` |
| `GET /v1/tenants?q=&page=&size=` | ADMIN, STAFF | trang (`content`, `page`) các `{id, fullName, phone, idPhotoCount}`, xếp theo tên; `size` 1–100, mặc định 20 |
| `GET /v1/tenants/{id}` | ADMIN, STAFF | như bản tạo |
| `PUT /v1/tenants/{id}` | ADMIN, STAFF | thân như tạo, thêm `version*`; lệch phiên bản đang lưu: 409 `CONCURRENT_UPDATE` (so sánh rõ ràng trong `TenantService.update`); không đổi gì thì không ghi, phiên bản giữ nguyên |

Kiểm đầu vào: `fullName` 1–200 ký tự sau khi cắt khoảng trắng; `phone` `^+?[0-9]{8,15}# leasing-service

Dịch vụ Cho thuê: sẽ giữ hợp đồng, kỳ tính phí và các khoản khách nợ (xem bản thiết kế, phần Cho thuê). **Hiện có khung** (Kế hoạch 2a, Task 8) **và bản sao chủ nhà, cơ sở** (Task 9), **phòng và đồ đạc** (Task 10): chạy được, đóng ảnh, nằm trong Compose, có route ở gateway, một hàng đợi, bốn bản sao và ba API đọc. Chưa có bảng nghiệp vụ của Cho thuê.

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

Cần Docker (Testcontainers: PostgreSQL và RabbitMQ thật). Hiện có `ContextLoadsTest` (1), `OwnerPropertyCopyTest` (13), `UnitCopyTest` (9), `PropertyCopyListenerBindingsTest` (1) và `CopyEndToEndTest` (6) (xem "Bản sao"), cùng chạy trên `IntegrationTestBase`; và ba lớp test đơn vị Java thuần, không cần Docker: `PaymentScheduleTest` (4), `ProrationTest` (6), `RentCalendarTest` (9) (xem "Lịch đóng tiền").

`CopyEndToEndTest` kiểm đầu cuối các bảo đảm của bên nhận: sự kiện gửi lại (cùng `eventId`) sau khi dịch vụ khởi động lại chỉ xử lý một lần; sai thứ tự giữ bản mới; phát lại cũ hơn bản sao giữ bản sao; phát lại bằng bản sao vô hại; hàng đợi bị xóa lúc dịch vụ dừng (tin lúc đó mất) được khai lại khi khởi động và dữ liệu về lại nhờ phát lại; tin hỏng sang hàng đợi lỗi, tin sau vẫn được ghi, gauge `bmy.consumer.dlq.depth` = 1. "Khởi động lại" mô hình bằng `RabbitListenerEndpointRegistry.stop()`/`start()` và `RabbitAdmin.initialize()` (việc RabbitAdmin làm khi mở kết nối), không dừng container dùng chung; `@AfterEach` luôn khai lại hàng đợi và chạy lại listener. Viết test mới cần dừng listener hay xóa hàng đợi thì giữ cách dọn đó: ngữ cảnh dùng chung với các lớp test khác. `src/test/resources/application.properties` đặt `bmy.consumer.retry-initial=10ms` để test bên nhận sự kiện (2b) không phải chờ lâu giữa các lần thử lại. Phụ thuộc test gồm `awaitility`.

## Cấu trúc mã

Chia gói theo tầng, như `property-service`. Chỉ tạo gói khi có lớp.

| Gói | Hiện có | Các kế hoạch sau thêm |
|---|---|---|
| `vn.bmy.leasing` | `LeasingServiceApplication` | |
| `listener` | `PropertyCopyListener` | bên nhận sự kiện của Tài chính... |
| `config` | `MessagingConfig` | |
| `service`, `repository`, `controller`, `dto` | `PropertyCopyService`, `RentCalendar`, `RentMonth`, `Proration`, `OwnerCopyRepository`, `PropertyCopyRepository`, `UnitCopyRepository`, `UnitItemsCopyRepository`, `PropertyCopyController`, `OwnerCopyResponse`, `PropertyCopyResponse`, `UnitCopyResponse`, `TenantService`, `TenantRepository`, `TenantController`, `TenantRequest`, `TenantResponse`, `TenantSummaryResponse` | nghiệp vụ, truy cập dữ liệu, API (2b trở đi) |
| `entity` | `PaymentSchedule`, `ScheduleKind`, `RentTiming`, `Tenant` | thực thể (2b trở đi) |
| `exception` | | lỗi riêng (2b trở đi) |

Có `spring-boot-starter-data-jpa` (từ 2b việc 4; `ddl-auto: validate` chỉ kiểm các thực thể đã ánh xạ, `open-in-view: false`) và trình điều khiển PostgreSQL ở phạm vi `compile`. Bản sao dữ liệu của Tài sản vẫn dùng `JdbcTemplate`; thực thể mới dùng JPA, kế thừa `Auditable`, khóa lạc quan `@Version`.

## Bản sao chủ nhà, cơ sở, phòng và đồ đạc (Task 9, Task 10)

Leasing không gọi property-service; nó giữ bản sao dữ liệu cha, cập nhật từ sự kiện (Q-37, Q-45 mục 9).

### Bảng (`V1__property_copies.sql`)

Bốn bảng, mỗi bảng có bốn cột kiểm toán (người ghi luôn là `system`) và một cột `version` cho đúng một loại sự kiện. **Không có khóa ngoại** giữa chúng: tin của con có thể đến trước tin của cha. Task 9 tạo cả bốn; Task 10 bắt đầu ghi `unit_copy` và `unit_items_copy` mà không cần migration mới (hình bảng đã khớp).

`unit_items_copy.items` là mảng JSON `[{"name", "quantity", "condition"}]` (đúng thứ tự trong sự kiện), ghi bằng `EventJson.mapper()`. Danh sách rỗng ghi thành `[]` (không bỏ qua): nghĩa là phòng không còn đồ nào.

| Bảng | Cột chính | Chỉ mục |
|---|---|---|
| `owner_copy` | `id` (khóa), `name`, `kind`, `active`, `version` | |
| `property_copy` | `id`, `owner_id`, `name`, `kind`, `address` (có thể rỗng), `active`, `version` | `property_copy_owner_idx(owner_id)` |
| `unit_copy` | `id`, `property_id`, `owner_id`, `code`, `name`, `kind`, `listed_rent_vnd`, `active`, `version` | `unit_copy_property_idx(property_id, code)` |
| `unit_items_copy` | `unit_id` (khóa), `items` (jsonb), `version` | |

### Hàng đợi và sự kiện nghe

`MessagingConfig.PROPERTY_COPY_QUEUE = "leasing.property-copy"`, khai bằng `ConsumerQueues.declare`, kèm `leasing.property-copy.dlq`. Một hàng đợi cho cả bốn loại (một luồng nhận, ít hàng đợi phải theo dõi). Hàng đợi đã có trên broker được thêm liên kết mới khi dịch vụ khởi động, không cần xóa. Gắn với:

| Routing key | Việc | Phương thức |
|---|---|---|
| `property.owner.upserted.v1` | ghi `owner_copy` | `PropertyCopyService.applyOwner` |
| `property.property.upserted.v1` | ghi `property_copy` | `applyProperty` |
| `property.unit.upserted.v1` | ghi `unit_copy` | `applyUnit` |
| `property.unit-items.replaced.v1` | thay `unit_items_copy` của phòng | `applyUnitItems` |

`PropertyCopyListener.onMessage` đọc phong bì bằng `EventJson.mapper()` và rẽ theo `type` của phong bì (không theo routing key của tin, vì tin phát lại từ hàng đợi lỗi mang routing key khác) qua một bảng `type` → nhánh xử lý, rồi gọi trong `IdempotentConsumer.runOnce(eventId, "leasing.property-copy", ...)` (dấu đã xử lý và lệnh ghi chung một giao dịch). **Thêm routing key vào `MessagingConfig` thì phải thêm nhánh vào bảng đó:** `PropertyCopyListenerBindingsTest` đọc mọi liên kết tới `leasing.property-copy` trong ngữ cảnh và thất bại nếu khóa nào không có nhánh (hoặc nhánh nào không có khóa); không có test này, tin của khóa thiếu nhánh rơi vào "loại lạ", được xác nhận và mất.

**Gỡ một routing key khỏi `MessagingConfig` không gỡ liên kết trên broker.** `RabbitAdmin` chỉ khai thêm, không xóa liên kết đã có: hàng đợi bền `leasing.property-copy` vẫn nhận tin của khóa cũ. Nếu nhánh của khóa đó cũng bị bỏ, tin của nó thành "loại lạ": ghi log `WARN`, được xác nhận và mất. Khi gỡ một khóa, gỡ tay liên kết trên broker (trang quản trị RabbitMQ → Exchanges → `bmy.events` → Bindings → "Unbind" dòng tới `leasing.property-copy`, hoặc `rabbitmqadmin delete binding source=bmy.events destination=leasing.property-copy destination_type=queue properties_key=<khóa>`) cùng lúc triển khai bản mới.

**Phiên bản theo từng cặp (đối tượng, loại sự kiện).** `UnitUpserted` và `UnitItemsReplaced` dùng chung dãy `unit.version` của property-service nhưng mỗi loại so với cột `version` của bảng mình ghi: `unit_copy.version` cho phòng, `unit_items_copy.version` cho đồ đạc. Ví dụ: `UnitUpserted` v2 tới trước `UnitItemsReplaced` v1 thì giữ cả hai; `UnitItemsReplaced` v0 sau v1 bị bỏ dù phòng đang ở v4, `UnitUpserted` v3 sau v4 bị bỏ dù đồ đạc chỉ ở v1.

| Tình huống | Xử lý |
|---|---|
| Sự kiện trùng (cùng `eventId`) | `runOnce` thấy dấu trong `processed_event`, không làm gì (cả sau khi dịch vụ khởi động lại: dấu nằm trong database) |
| Hàng đợi `leasing.property-copy` bị xóa | khai lại khi dịch vụ khởi động (và khi listener kết nối lại: container của Spring AMQP tự gọi `RabbitAdmin.initialize()` khi thấy thiếu hàng đợi); tin gửi lúc không có hàng đợi đã mất, nạp lại bằng "phát lại toàn bộ" của property-service |
| Tin cũ hơn bản đang giữ (`aggregateVersion` nhỏ hơn) | không ghi (số dòng của câu upsert là 0) |
| Cùng số phiên bản (phát lại, hay sự kiện khác cùng số) | ghi đè |
| Tin của con đến trước tin của cha | ghi bình thường; `ownerName` của cơ sở, `propertyName`/`ownerName` của phòng là `null` tới khi cha về (nối trái lúc đọc, không cần phát lại tin của con) |
| Đồ đạc đến trước phòng | ghi `unit_items_copy`; `GET /v1/units/{id}` vẫn 404 tới khi `UnitUpserted` về, rồi trả kèm đồ đạc |
| `UnitItemsReplaced` có `items` rỗng | ghi `[]` (xóa hết đồ) |
| `UnitItemsReplaced` thiếu `items` (`null`) | tin sai dạng: ném lỗi, thử 3 lần rồi sang hàng đợi lỗi; không ghi |
| `type` lạ trên hàng đợi này | log `WARN` "Bỏ qua tin loại lạ ...", bỏ qua, không lỗi, không vào hàng đợi lỗi |
| Tin hỏng (không phải JSON, không có `type`, thân sai dạng) | log `WARN` "Không đọc được tin trên leasing.property-copy (messageId=..., routingKey=...): <tên lớp ngoại lệ>" mỗi lần, ném lỗi; thử 3 lần rồi sang `leasing.property-copy.dlq`; tin sau vẫn được xử lý. Dòng này chỉ có tên lớp ngoại lệ, không có thông điệp: lỗi phân tích JSON chép một mẩu thân tin vào thông điệp |
| Lỗi khi ghi (database chết, vi phạm ràng buộc) | thử 3 lần rồi sang hàng đợi lỗi. Dòng `ERROR` của thư viện ("Bỏ tin sang hàng đợi lỗi ...") chỉ có hàng đợi, `messageId`, routing key và chuỗi tên lớp ngoại lệ kèm `SQLState`, tên ràng buộc; không có "Failing row contains (...)" của PostgreSQL (`OwnerPropertyCopyTest.databaseFailureGoesToDlqWithoutRowDataInLog`) |

So phiên bản nằm trong một câu lệnh, không đọc rồi ghi: `insert ... on conflict (id) do update set ... where <bảng>.version <= excluded.version`. Hai tin song song của cùng đối tượng không vượt nhau; nghĩa giống `VersionGuard.isStale`.

### API

Chỉ `ADMIN`, `STAFF` (chặn mặc định của thư viện); vai trò khác nhận 403 `FORBIDDEN`.

| Đường | Trả về |
|---|---|
| `GET /v1/owners/{id}` | `{id, name, kind, active}` |
| `GET /v1/properties/{id}` | `{id, ownerId, ownerName, name, kind, address, active}`; `ownerName` là `null` khi chưa có bản sao chủ nhà |
| `GET /v1/units/{id}` | `{id, propertyId, propertyName, ownerId, ownerName, code, name, kind, listedRentVnd, active, items: [{name, quantity, condition}]}`; tên cha `null` khi chưa có bản sao cha; `items` rỗng khi chưa có đồ đạc; phòng ngừng dùng vẫn đọc được (`active: false`) |

### Mã lỗi

| `code` | HTTP | Khi nào |
|---|---|---|
| `OWNER_NOT_FOUND` | 404 | "Chưa có chủ nhà này trong dữ liệu Cho thuê" |
| `PROPERTY_NOT_FOUND` | 404 | "Chưa có cơ sở này trong dữ liệu Cho thuê" |
| `UNIT_NOT_FOUND` | 404 | "Chưa có phòng này trong dữ liệu Cho thuê" (cả khi đồ đạc đã về mà phòng chưa) |

Thiếu bản sao có thể do sự kiện chưa tới hoặc property-service chưa có đối tượng đó; dịch vụ ra đời sau nạp dữ liệu bằng "phát lại toàn bộ" của property-service.

 sau khi bỏ khoảng trắng, dấu chấm, gạch (lưu bản đã bỏ); `email` đúng dạng; `dateOfBirth` trong quá khứ. Chuỗi rỗng của trường tùy chọn lưu là null. `TENANT_NOT_FOUND` (404). Hiện `idPhotos` luôn `[]` và `idPhotoCount` luôn 0 (việc 5 nối thật). Sửa khách chưa phát sự kiện (việc 10). Thân yêu cầu không vào log (`TenantApiTest.createdTenantIsNotInAnyLogLine`).

## Lịch đóng tiền (kế hoạch 2b, việc 3)

Lõi ngày và tiền của mọi phép tính hóa đơn: Java thuần, không Spring, không database. Nguồn: Q-01…Q-04 và Q-11 của `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md`.

### `PaymentSchedule` (gói `entity`)

`record PaymentSchedule(ScheduleKind kind, Integer dueDay, RentTiming timing, int issueDay)`; hàm dựng ném `IllegalArgumentException` khi sai:

| Trường | Giá trị hợp lệ |
|---|---|
| `kind` | `FIXED_DAY` (ngày cố định, tháng tiền thuê là tháng dương lịch) hoặc `START_DAY` (theo ngày bắt đầu); bắt buộc |
| `dueDay` | `FIXED_DAY`: 1–28, hoặc `0` (`END_OF_MONTH`) = ngày cuối tháng. `START_DAY`: phải là `null` |
| `timing` | `PREPAID` hoặc `POSTPAID`; bắt buộc |
| `issueDay` | 1–28, cho cả hai kiểu (Q-02: lưu ngày phát hành, không lưu "số ngày trước hạn") |

`PaymentSchedule.DEFAULT` = ngày cố định, ngày 5, trả trước, phát hành ngày 26. `suggestedIssueDay(start)`: ngày bắt đầu − 9, nhỏ hơn 1 thì cộng 28, ngày 29–31 tính như 28 (bắt đầu 16 → 7; 5 → 24; 31 → 19). Chỉ là đề xuất cho giao diện khi chọn `START_DAY`.

### Bốn tổ hợp (Q-01)

| Kiểu lịch | Trả | Tháng tiền thuê | Hạn đóng của tháng `m` |
|---|---|---|---|
| `FIXED_DAY` | `PREPAID` | tháng dương lịch | ngày `dueDay` đầu tiên không trước `m.from` (tức ngày `dueDay` của chính tháng đó) |
| `FIXED_DAY` | `POSTPAID` | tháng dương lịch | ngày `dueDay` đầu tiên sau `m.to` (tức ngày `dueDay` của tháng sau) |
| `START_DAY` | `PREPAID` | `start + k tháng` … `start + (k+1) tháng − 1 ngày` | `m.from` |
| `START_DAY` | `POSTPAID` | như trên | `next(m).from` |

Với `START_DAY`, tháng thứ k luôn tính từ ngày bắt đầu gốc (`start.plusMonths(k)`, không cộng nối tiếp), tháng thiếu ngày thì lấy ngày cuối tháng (Q-03). Bắt đầu 31/01/2027: 31/01–27/02, 28/02–30/03, 31/03–29/04, 30/04–30/05, 31/05–29/06; hạn trả trước 31/01, 28/02, 31/03, 30/04, 31/05. Không tháng nào mất, không tháng nào có hai hạn.

### `RentCalendar` (gói `service`)

`new RentCalendar(schedule, contractStart)`:

- `monthContaining(d)`: tháng tiền thuê chứa `d`, kiểu `RentMonth(index, from, to)`; `index` = 0 cho tháng chứa ngày bắt đầu, tăng một mỗi tháng (âm với ngày trước đó). `RentMonth.days()` đếm cả hai đầu.
- `next(m)`: tháng tiền thuê kế tiếp (`next(m).from == m.to + 1`).
- `dueDateFor(m)`, `issueDateFor(due)`, `periodMonthFor(issue, readingDay)` (tĩnh): ba bước ánh xạ của Q-04.

### Ba bước ánh xạ (Q-04)

1. **Tháng tiền thuê → hạn đóng** (`dueDateFor`): theo bảng bốn tổ hợp.
2. **Hạn đóng → ngày phát hành** (`issueDateFor`): ngày gần nhất mang số `issueDay`, không sau hạn. Hạn 05/03/2027, phát hành ngày 26 → 26/02/2027.
3. **Ngày phát hành → kỳ** (`periodMonthFor`): tháng của kỳ có ngày đọc gần nhất không sau ngày phát hành (`readingDay` 1–28). Phát hành 07/12, đọc ngày 25 → kỳ 2026-11; 25/11 → 2026-11; 24/11 → 2026-10.

Ví dụ (kỳ 11, đọc 25/11):

| Lịch | Tháng tiền thuê | Hạn | Phát hành | Kỳ |
|---|---|---|---|---|
| Mặc định (ngày 5, trả trước, phát hành 26) | 01/12–31/12 | 05/12 | 26/11 | 2026-11 |
| Ngày 5, trả sau, phát hành 26 | 01/11–30/11 | 05/12 | 26/11 | 2026-11 |
| Theo ngày bắt đầu 16, trả trước, phát hành 7 | 16/12–15/01 | 16/12 | 07/12 | 2026-11 |

### `Proration` (gói `service`, Q-11)

- `prorate(monthlyVnd, days, daysInMonth)` = `monthlyVnd × days ÷ daysInMonth`, nhân trước chia sau, làm tròn một lần ở phép chia, nửa lên: tính `(monthly × days × 2 + dim) ÷ (2 × dim)` trên `long` với `Math.multiplyExact`/`addExact`, tràn thì tính lại bằng `BigInteger`. `days == daysInMonth` trả đúng `monthlyVnd`. Ném `IllegalArgumentException` khi `days` < 1 hoặc > `daysInMonth`, `daysInMonth` < 1, hay tiền âm. "Tháng" là tháng dương lịch, hoặc tháng tiền thuê (`RentMonth.days()`) với `START_DAY`.
- `daysInclusive(from, to)`: số ngày đếm cả hai đầu; `to` trước `from` thì ném `IllegalArgumentException`.
- Ví dụ: 7 000 000 × 22 ÷ 31 = 4 967 742 (P.401); 6 500 000 × 15 ÷ 30 = 3 250 000 (P.304); 6 000 000 × 14 ÷ 28 = 3 000 000; 300 000 × 10 ÷ 31 = 96 774.

## Đưa vào chạy trên cụm đã có dữ liệu

Leasing-service ra đời sau property-service (hoặc mất hàng đợi `leasing.property-copy`) thì chưa có bản sao nào: `GET /v1/units/{id}` trả 404 `UNIT_NOT_FOUND` cho phòng có từ trước. Nạp bù bằng `POST /api/property/v1/admin/republish` (ADMIN, 202): property-service phát lại chủ nhà, cơ sở, phòng, đồ đạc; bản sao đầy lên trong vài giây, và chạy lại bao nhiêu lần cũng được (tin cũ hơn hay bằng bản đang giữ không làm hỏng gì). Hàng đợi tự khai khi dịch vụ khởi động, nên không cần thao tác nào khác trước khi phát lại.

`infra/smoke.sh` (bước 12, 13) chứng minh đúng kịch bản này trên cụm thật: dừng leasing-service, xóa hai hàng đợi, tạo cơ sở và phòng mới, bật lại (404), phát lại (200 kèm đồ đạc). Xem `docs/dich-vu/ha-tang.md`, mục "Kiểm tra từ đầu đến cuối".
