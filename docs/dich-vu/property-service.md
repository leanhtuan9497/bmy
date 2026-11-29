# property-service

Giữ dữ liệu gốc về chủ nhà, cơ sở, phòng và danh mục đồ đạc của phòng. Phát sự kiện cho các dịch vụ khác. Có phần **chủ nhà** (Task 7), **cơ sở, phòng, đồ đạc** và **phát lại toàn bộ** (Task 8), và từ kế hoạch 2b (việc 13) **bản sao hợp đồng** nhận từ leasing-service để chặn ngừng dùng phòng đang có hợp đồng (Q-47): lần đầu dịch vụ này là bên nhận sự kiện.

Gói gốc `vn.bmy.property`, cổng 8101, database `property_db`. Đường dẫn dịch vụ phục vụ là `/v1/...`; qua gateway là `/api/property/v1/...`.

## Cấu trúc mã

Chia gói theo tầng (từ 2026-11-29; trước đó chia theo nghiệp vụ `owner`, `property`, `unit`, `admin`, `error`). Mã nguồn ở `services/property-service/src/main/java/vn/bmy/property/`:

| Gói | Chứa |
|---|---|
| `vn.bmy.property` | `PropertyServiceApplication` |
| `controller` | bộ điều khiển REST: `OwnerController`, `PropertyController`, `UnitController`, `RepublishController` |
| `service` | dịch vụ nghiệp vụ (giao dịch, khóa, phát sự kiện): `OwnerService`, `PropertyService`, `UnitService`, `RepublishService`, `ContractCopyService` (áp sự kiện hợp đồng vào bản sao) |
| `repository` | kho Spring Data: `OwnerRepository`, `PropertyRepository`, `UnitRepository`; kho `JdbcTemplate`: `ContractCopyRepository` |
| `config` | `MessagingConfig` (hàng đợi `property.contract-copy`) |
| `listener` | `ContractCopyListener` (bên nhận `leasing.contract.upserted.v1`) |
| `entity` | thực thể JPA và enum: `Owner`, `OwnerKind`, `Property`, `PropertyKind`, `Unit`, `UnitKind`, `UnitItem` |
| `dto` | kiểu vào ra của API: `OwnerRequest`, `OwnerResponse`, `PropertyRequest`, `PropertyResponse`, `UnitRequest`, `UnitResponse` (kèm bản ghi lồng `UnitResponse.Item`), `UnitItemRequest` |

Hướng phụ thuộc: `controller` → `service` → `repository`, `entity`; `dto` và `entity` dùng lẫn nhau (thực thể nhận `…Request` trong hàm dựng và `apply`, `…Response.of` dựng từ thực thể). Các hàm dựng phản hồi `OwnerResponse.of`, `PropertyResponse.of`, `UnitResponse.of`, `UnitResponse.items` là `public` vì được gọi từ `controller` và `service`.

Test đặt cùng gói với lớp chính nó kiểm: test API (`OwnerApiTest`, `PropertyApiTest`, `UnitApiTest`, `RepublishApiTest`, `DeactivateWithContractApiTest`) ở `controller`; test cuộc đua và nhất quán ở mức dịch vụ (`OwnerConcurrencyTest`, `PropertyKindRaceTest`, `RepublishConsistencyTest`) ở `service`; test bên nhận (`ContractCopyListenerTest`, `ContractCopyListenerBindingsTest`) ở `listener`; `ContextLoadsTest` và bean test `EventSender` (gửi `ContractUpserted` thật lên `bmy.events`, như leasing-service sau khi đẩy outbox) ở gói gốc. Lớp nền test (`IntegrationTestBase`, `TestJwt`, `TestQueue`) lấy từ `libs/common` (`vn.bmy.common.test`). `src/test/resources/application.properties` đặt `bmy.consumer.retry-initial=10ms` để tin hỏng sang hàng đợi lỗi nhanh.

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
| `management.endpoints.web.exposure.include` | `health` (`/actuator/health`, không cần mã; healthcheck của Docker) |
| `management.tracing.sampling.probability` | `1.0` |
| `management.tracing.export.otlp.enabled`, `management.otlp.metrics.export.enabled` | biến `BMY_OTLP_ENABLED`, mặc định `false` |
| `management.opentelemetry.tracing.export.otlp.endpoint` / `management.otlp.metrics.export.url` | `${BMY_OTLP_URL}/v1/traces` / `/v1/metrics`, mặc định `http://localhost:4318` |

Trong Docker Compose, địa chỉ PostgreSQL và RabbitMQ đổi bằng `SPRING_DATASOURCE_URL`, `SPRING_RABBITMQ_*` (xem `ha-tang.md`). Dấu vết, số đo và mã dấu vết trong log: `ha-tang.md`, mục "Theo dõi".

## Chạy test

```bash
./mvnw -q -pl services/property-service -am verify
```

Cần Docker đang chạy (PostgreSQL và RabbitMQ thật qua Testcontainers).

- `OwnerApiTest` (14 test): 9 test của brief (tạo và sự kiện, STAFF không tạo được, STAFF liệt kê được, tên trống 400, id lạ 404, STAFF không thấy tài khoản ngân hàng, mỗi lần sửa tăng `aggregateVersion`, lỗi kiểm tra không phát sự kiện, trường kiểm toán) và 5 test thêm (ngừng dùng idempotent và phát một lần, STAFF không sửa hay ngừng dùng, sửa chủ nhà đã ngừng, lọc `active` và sắp theo tên, email sai).
- `OwnerConcurrencyTest` (2 test): ghi với phiên bản cũ bị khóa lạc quan chặn; thua cuộc đua thì API trả 409 `CONCURRENT_UPDATE`.
- `PropertyApiTest` (16 test): 7 test của brief (tạo dưới chủ đã ngừng 409, sự kiện khi tạo, ngừng chủ nhà còn cơ sở 409, ngừng cơ sở còn phòng 409, đổi chủ phát lại mọi phòng, địa chỉ tiếng Việt trong sự kiện, STAFF không tạo được) và 9 test thêm (chủ lạ 404, cơ sở lạ 404, ngừng chủ sau khi ngừng hết cơ sở, ngừng dùng idempotent và PUT không đổi gì không phát, đổi loại khi có phòng không hợp 409, đổi sang chủ đã ngừng 409, STAFF đọc được nhưng không sửa, lọc và sắp xếp danh sách, tên trống 400).
- `UnitApiTest` (22 test): 15 test của brief (tạo phòng và sự kiện, trùng mã, trùng mã khác hoa thường hay khoảng trắng, cùng mã ở hai cơ sở, 8 luồng tạo trùng mã, villa một đơn vị, 8 luồng tạo đơn vị cho villa, sai loại hai chiều, giá âm 400, cơ sở đã ngừng 409, thay và đọc đồ đạc, STAFF thay đồ đạc nhưng không sửa phòng, sự kiện đồ đạc, ngừng dùng phát `active=false`) và 7 test thêm (thay đồ đạc tăng phiên bản đúng 1 và danh sách giống hệt không làm gì, sửa sang mã trùng hay sai loại 409, mã được cắt khoảng trắng và danh sách sắp theo mã, phòng hay cơ sở lạ 404, STAFF không tạo hay ngừng phòng, món đồ sai 400, villa nhận đơn vị mới sau khi ngừng đơn vị cũ).
- `RepublishApiTest` (2 test): phát lại đủ và đúng số phiên bản; STAFF không gọi được.
- `RepublishConsistencyTest` (1 test): một lần đổi chủ xác nhận giữa lúc phát lại đọc cơ sở và lúc đọc phòng không làm phát lại ra `UnitUpserted` mang phiên bản mới của phòng với chủ cũ.
- `PropertyKindRaceTest` (1 test): đổi loại cơ sở chạy song song với tạo phòng (thứ tự ép bằng chốt và `pg_stat_activity`); một yêu cầu thành công, yêu cầu kia 409 `UNIT_KIND_MISMATCH`, không có phòng khác loại cơ sở.
- `ReactivateApiTest` (11 test): dùng lại chủ nhà, cơ sở, phòng (Q-46): sự kiện `active=true` và phiên bản +1; đối tượng đang dùng (chủ nhà, cơ sở, phòng) thì 200, không sự kiện, phiên bản giữ nguyên; `PARENT_INACTIVE`, `VILLA_ALREADY_HAS_UNIT`; không dây chuyền; STAFF 403; id lạ 404.
- `UnitReactivateRaceTest` (3 test): 8 luồng dùng lại 8 đơn vị của một villa chỉ để lại một; dùng lại phòng song song với ngừng dùng cơ sở không để phòng đang dùng dưới cơ sở đã ngừng; hai lần dùng lại cùng một phòng (lần đầu dừng sau khóa cơ sở, lần sau chạy hết) đều 200, đúng một `UnitUpserted`, phiên bản 2.
- `ContractCopyListenerTest` (7 test): hợp đồng `ACTIVE` được chép đúng năm cột và bốn cột kiểm toán (người ghi `system`), không cột nào khác; bản cũ hơn bị bỏ; cùng phiên bản thì ghi đè (gửi bản sau khi bản trước đã được ghi); cùng `eventId` chỉ xử lý một lần; hợp đồng của phòng chưa có ở đây vẫn được chép; hợp đồng `ACTIVE` trên phòng đã ngừng: chép, một dòng `WARN` có mã hợp đồng và mã phòng (không tên, không điện thoại khách), số đo tăng 1, phòng vẫn ngừng; hợp đồng nháp trên phòng đó thì không cảnh báo, không đếm; tin không phải JSON được thử 3 lần rồi sang `property.contract-copy.dlq`, không chặn tin sau, log không chép thân tin.
- `ContractCopyListenerBindingsTest` (1 test): mọi routing key gắn vào `property.contract-copy` có nhánh xử lý và ngược lại.
- `UnitDeactivateContractRaceTest` (1 test): ngừng dùng phòng dừng ngay sau phép kiểm hợp đồng (gài lên `ContractCopyRepository.existsRunningOnUnit`), trong lúc đó tin `ACTIVE` của phòng tới; sau khi cả hai xong thì hoặc 409 `HAS_ACTIVE_CONTRACT`, hoặc phòng ngừng và có đúng một dòng `WARN` cùng counter tăng 1. Trước khi bên nhận khóa dòng phòng, test này đỏ (counter 0).
- `UnitDeactivateOwnerChangeRaceTest` (2 test): ngừng dùng phòng chạy song song với đổi chủ cơ sở, ép thứ tự bằng chốt. Test 1: ngừng dùng dừng ngay sau khi đọc cơ sở, trong lúc đó đổi chủ chạy. Test 2: đổi chủ dừng sau khi ép tăng phòng, ngừng dùng chờ khóa. Sau khi cả hai xong, `UnitUpserted` phiên bản cao nhất mang chủ hiện tại của cơ sở; bên thua nhận 409 `CONCURRENT_UPDATE` và không ghi gì; ngừng dùng 200 thì chủ trong phản hồi khớp chủ trong sự kiện nó phát. Test 1 đỏ khi cơ sở được đọc trước khi khóa phòng (phát chủ A ở phiên bản cao nhất).
- `DeactivateWithContractApiTest` (5 test): ngừng dùng phòng có hợp đồng `ACTIVE` hay `NOTICE_GIVEN`: 409 `HAS_ACTIVE_CONTRACT`, phòng giữ nguyên; `DRAFT`, `DEPOSIT_PENDING`, `ENDED`, `CANCELLED` không chặn; ngừng dùng cơ sở có phòng đang có hợp đồng: 409 (cả khi phòng đó đã ngừng); hợp đồng chuyển `ENDED` (phiên bản cao hơn) thì ngừng dùng phòng rồi cơ sở được.
- `ContextLoadsTest` (1 test).

Hai test 8 luồng cố ý vi phạm chỉ mục duy nhất. Log của Hibernate về vi phạm ràng buộc đã tắt mặc định (xem `libs-common.md`, mục "Log không chứa dữ liệu dòng"), nên không còn dòng `WARN ... SQLState: 23505`.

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
| `POST /v1/owners/{id}/deactivate` | ADMIN | 200. Đã ngừng rồi thì vẫn 200, không sự kiện mới, phiên bản giữ nguyên. Còn cơ sở đang dùng: 409 `HAS_ACTIVE_CHILDREN` |
| `POST /v1/owners/{id}/reactivate` | ADMIN | 200 (Q-46). Đang dùng rồi thì 200, không ghi, không sự kiện, phiên bản giữ nguyên. Có đổi: `active=true`, phiên bản +1, phát `OwnerUpserted`. 404 `OWNER_NOT_FOUND` |

Muốn ngừng dùng chủ nhà: ngừng hết cơ sở của họ trước (mà muốn ngừng cơ sở thì ngừng hết phòng trước).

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

### Những gì STAFF không thấy

Ba trường `bankName`, `bankAccountNumber`, `bankAccountHolder` chỉ trả cho ADMIN. Với STAFF chúng là `null`, ở cả `GET /v1/owners/{id}` lẫn danh sách.

### Mã lỗi

| `code` | HTTP | Khi nào |
|---|---|---|
| `VALIDATION_FAILED` | 400 | thân yêu cầu sai (kèm `errors[{field, message}]`) |
| `FORBIDDEN` | 403 | không đủ vai trò |
| `OWNER_NOT_FOUND` | 404 | không có chủ nhà với `id` này |
| `OWNER_INACTIVE` | 409 | tạo cơ sở, hoặc đổi cơ sở sang, một chủ nhà đã ngừng |
| `HAS_ACTIVE_CHILDREN` | 409 | ngừng dùng chủ nhà còn cơ sở đang dùng |
| `CONCURRENT_UPDATE` | 409 | hai người sửa cùng bản ghi cùng lúc; người đến sau tải lại rồi thử lại |

Các mã chung (401, 400 `MALFORMED_REQUEST`...) xem `libs-common.md`.

## Bảng `property` (`V2__property_unit.sql`)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | `uuid` khóa chính | |
| `owner_id` | `uuid` not null, khóa ngoại `owner` | chủ nhà gắn ở cấp cơ sở |
| `name` | `text` not null | |
| `kind` | `text` not null | `APARTMENT_BUILDING` hoặc `VILLA` (`check`) |
| `address` | `text` | |
| `active` | `boolean` not null, mặc định `true` | |
| `version` | `bigint` not null, mặc định 0 | khóa lạc quan; `aggregateVersion` của `PropertyUpserted` |
| bốn cột kiểm toán | | |

Chỉ mục: `property_owner_idx (owner_id)` cho lọc theo chủ và kiểm "chủ còn cơ sở đang dùng"; `property_name_idx (name)` cho danh sách sắp theo tên.

## Bảng `unit`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | `uuid` khóa chính | |
| `property_id` | `uuid` not null, khóa ngoại `property` | không đổi được sau khi tạo |
| `code` | `text` not null | mã như người dùng nhập, đã bỏ khoảng trắng hai đầu |
| `code_normalized` | `text` not null | `code` đổi sang chữ hoa (dịch vụ tính); dùng để chống trùng |
| `name` | `text` not null | |
| `kind` | `text` not null | `ROOM` hoặc `WHOLE_VILLA` (`check`) |
| `floor` | `int` | |
| `area_m2` | `numeric(8,2)` | |
| `listed_rent_vnd` | `bigint` not null, `check >= 0` | giá thuê niêm yết, đồng |
| `active` | `boolean` not null, mặc định `true` | |
| `version` | `bigint` not null, mặc định 0 | khóa lạc quan; `aggregateVersion` của `UnitUpserted` và `UnitItemsReplaced` |
| bốn cột kiểm toán | | |

Chỉ mục:

| Tên | Định nghĩa | Bảo đảm | Vi phạm thành |
|---|---|---|---|
| `unit_property_code_uq` | duy nhất `(property_id, code_normalized)` | không có hai phòng cùng mã trong một cơ sở, kể cả phòng đã ngừng; "p.101 " trùng "P.101". Cũng phục vụ danh sách phòng và kiểm "cơ sở còn phòng đang dùng" | 409 `UNIT_CODE_DUPLICATE` |
| `unit_villa_single_active_uq` | duy nhất `(property_id)` với điều kiện `kind = 'WHOLE_VILLA' and active` | mỗi villa có nhiều nhất một đơn vị đang dùng | 409 `VILLA_ALREADY_HAS_UNIT` |

Hai quy tắc này đặt ở database chứ không kiểm trước rồi mới chèn, vì hai yêu cầu đồng thời sẽ cùng lọt bước kiểm. Dịch vụ bắt lỗi vi phạm và nhận biết chỉ mục bằng tên ràng buộc mà PostgreSQL gửi về (`PSQLException.getServerErrorMessage().getConstraint()`, không phụ thuộc ngôn ngữ thông báo). Vì vậy driver PostgreSQL ở phạm vi `compile` trong `pom.xml`. Đổi tên hai chỉ mục thì phải đổi hằng số trong `UnitService`.

## Bảng `unit_item`

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `id` | `uuid` khóa chính | |
| `unit_id` | `uuid` not null, khóa ngoại `unit` `on delete cascade` | |
| `sort_order` | `int` not null, `check >= 0` | vị trí trong danh sách gửi lên (0, 1, 2...) |
| `name` | `text` not null | |
| `quantity` | `int` not null, `check > 0` | |
| `condition` | `text` | tình trạng, tự do |
| bốn cột kiểm toán | | |

Chỉ mục `unit_item_unit_idx (unit_id, sort_order)`: đọc đồ đạc của một phòng đúng thứ tự.

## Quy tắc nghiệp vụ

- Chủ nhà gắn ở cấp cơ sở. Phòng không lưu chủ; `ownerId` trong phản hồi và sự kiện của phòng lấy từ cơ sở.
- Loại phòng phải hợp loại cơ sở: tòa apartment chỉ có `ROOM`, villa chỉ có `WHOLE_VILLA` (sai: 409 `UNIT_KIND_MISMATCH`). Đổi loại cơ sở khi đã có phòng không hợp loại mới (kể cả phòng đã ngừng) cũng bị 409 `UNIT_KIND_MISMATCH`.
- **Villa cho thuê nguyên căn**: mỗi villa có nhiều nhất một đơn vị `WHOLE_VILLA` đang dùng. Ngừng đơn vị cũ thì tạo được đơn vị mới (mã phải khác).
- Tạo cơ sở cần chủ nhà còn dùng. Tạo phòng cần cơ sở còn dùng (409 `PROPERTY_INACTIVE`). Cơ sở và phòng đã ngừng dùng lại được qua `POST .../reactivate` (Q-46); không có xóa.
- Ngừng dùng: chủ nhà còn cơ sở đang dùng, hoặc cơ sở còn phòng đang dùng, thì 409 `HAS_ACTIVE_CHILDREN`. Phòng đang có hợp đồng, hoặc cơ sở có một phòng (kể cả đã ngừng) đang có hợp đồng, thì 409 `HAS_ACTIVE_CONTRACT` (Q-47; xem "Bản sao hợp đồng"). Với cơ sở, `HAS_ACTIVE_CONTRACT` được kiểm trước `HAS_ACTIVE_CHILDREN`, vì phải kết thúc hợp đồng trước mới ngừng dùng phòng được. Ngừng dùng phòng đã ngừng rồi thì 200 mà không kiểm hợp đồng.
- Chống lọt khi chạy song song: ngừng dùng chủ nhà hay cơ sở, và sửa cơ sở (`PUT`), khóa dòng của nó (`select ... for update`) rồi mới kiểm con; tạo cơ sở (và đổi chủ) giữ khóa chia sẻ trên dòng chủ nhà, tạo phòng giữ khóa chia sẻ trên dòng cơ sở (`select ... for share`). Nhờ vậy không thể vừa ngừng cơ sở vừa tạo phòng mới cho nó, cũng không thể vừa đổi loại cơ sở vừa tạo phòng theo loại cũ: bên đến sau chờ bên kia xác nhận rồi kiểm trên dữ liệu mới và nhận 409 `UNIT_KIND_MISMATCH`.
- **Dùng lại** (chỉ ADMIN, không dây chuyền): cơ sở đòi chủ nhà đang dùng, phòng đòi cơ sở đang dùng, nếu không 409 `PARENT_INACTIVE` (mã mới, chỉ ở đường dùng lại; tạo cơ sở và tạo phòng vẫn trả `OWNER_INACTIVE`, `PROPERTY_INACTIVE`). Phòng villa vẫn chịu chỉ mục `unit_villa_single_active_uq`: 409 `VILLA_ALREADY_HAS_UNIT`. Khóa: dùng lại cơ sở khóa dòng cơ sở `for update` rồi dòng chủ nhà `for share` (ngừng dùng chủ nhà song song phải chờ, rồi thấy cơ sở đang dùng); dùng lại phòng khóa dòng cơ sở `for share`, cùng khóa với tạo phòng, rồi khóa dòng phòng `for update` (xem "Khóa lạc quan") (ngừng dùng cơ sở song song phải chờ rồi thấy phòng đang dùng: 409 `HAS_ACTIVE_CHILDREN`; nếu cơ sở bị ngừng trước thì dùng lại phòng nhận 409 `PARENT_INACTIVE`).
- Sửa (`PUT`) được cả bản ghi đã ngừng dùng; không bật lại (dùng `reactivate`). `PUT` không đổi gì thì 200, không ghi, không sự kiện.

## API cơ sở

| Phương thức, đường dẫn | Vai trò | Kết quả |
|---|---|---|
| `POST /v1/properties` | ADMIN | 201, `PropertyResponse`. 404 `OWNER_NOT_FOUND`, 409 `OWNER_INACTIVE` |
| `GET /v1/properties?ownerId=&active=` | ADMIN, STAFF | 200, tối đa 200 dòng, sắp theo tên. Hai tham số đều tùy chọn |
| `GET /v1/properties/{id}` | ADMIN, STAFF | 200, hoặc 404 `PROPERTY_NOT_FOUND` |
| `PUT /v1/properties/{id}` | ADMIN | 200. Ghi đè mọi trường, kể cả `ownerId` (đổi chủ: chủ mới phải còn dùng). 409 `UNIT_KIND_MISMATCH` khi đổi loại không hợp phòng đang có |
| `POST /v1/properties/{id}/deactivate` | ADMIN | 200 (idempotent), hoặc 409 `HAS_ACTIVE_CONTRACT`, `HAS_ACTIVE_CHILDREN` |
| `POST /v1/properties/{id}/reactivate` | ADMIN | 200, `PropertyResponse` (đang dùng thì không sự kiện). 409 `PARENT_INACTIVE` khi chủ nhà đã ngừng. Không bật lại phòng của cơ sở |

`PropertyRequest`: `ownerId` (bắt buộc), `name` (bắt buộc, tối đa 200, cắt khoảng trắng), `kind` (bắt buộc, `APARTMENT_BUILDING`/`VILLA`), `address` (tùy chọn, tối đa 500; rỗng thành `null`).
`PropertyResponse`: `id, ownerId, name, kind, address, active`.

## API phòng và đồ đạc

| Phương thức, đường dẫn | Vai trò | Kết quả |
|---|---|---|
| `POST /v1/properties/{propertyId}/units` | ADMIN | 201, `UnitResponse`. 404 `PROPERTY_NOT_FOUND`, 409 `PROPERTY_INACTIVE`, `UNIT_KIND_MISMATCH`, `UNIT_CODE_DUPLICATE`, `VILLA_ALREADY_HAS_UNIT` |
| `GET /v1/properties/{propertyId}/units` | ADMIN, STAFF | 200, mọi phòng (cả đã ngừng), tối đa 200 dòng, sắp theo mã |
| `GET /v1/units/{id}` | ADMIN, STAFF | 200, hoặc 404 `UNIT_NOT_FOUND` |
| `PUT /v1/units/{id}` | ADMIN | 200. Đổi được mã (vẫn chống trùng), tên, loại (vẫn phải hợp cơ sở), tầng, diện tích, giá. Không đổi được cơ sở |
| `POST /v1/units/{id}/deactivate` | ADMIN | 200 (idempotent), hoặc 409 `HAS_ACTIVE_CONTRACT` |
| `POST /v1/units/{id}/reactivate` | ADMIN | 200, `UnitResponse` (idempotent). 409 `PARENT_INACTIVE` khi cơ sở đã ngừng, 409 `VILLA_ALREADY_HAS_UNIT` khi villa đã có đơn vị khác đang dùng |
| `PUT /v1/units/{id}/items` | **ADMIN, STAFF** | 200, danh sách đồ đạc mới. Thân là mảng `UnitItemRequest` (tối đa 200 món) thay **toàn bộ** danh mục; `[]` xóa hết |
| `GET /v1/units/{id}/items` | ADMIN, STAFF | 200, danh sách đồ đạc theo thứ tự đã gửi |

`UnitRequest`: `code` (bắt buộc, tối đa 30), `name` (bắt buộc, tối đa 200), `kind` (bắt buộc, `ROOM`/`WHOLE_VILLA`), `floor` (tùy chọn), `areaM2` (tùy chọn, không âm, tối đa 6 chữ số nguyên và 2 thập phân), `listedRentVnd` (không âm; bỏ trống là 0).
`UnitResponse`: `id, propertyId, ownerId, code, name, kind, floor, areaM2, listedRentVnd, active`.
`UnitItemRequest` và phần tử trả về: `name` (bắt buộc, tối đa 200), `quantity` (> 0), `condition` (tùy chọn, tối đa 500; rỗng thành `null`).

**STAFF sửa được gì:** chỉ danh mục đồ đạc của phòng (việc hằng ngày, spec mục 6.6). Chủ nhà, cơ sở, phòng và giá niêm yết là cấu hình, chỉ ADMIN ghi. STAFF đọc được mọi thứ trừ tài khoản ngân hàng của chủ nhà.

## Phát lại toàn bộ

| Phương thức, đường dẫn | Vai trò | Kết quả |
|---|---|---|
| `POST /v1/admin/republish` | ADMIN | 202, `{"owners":n,"properties":n,"units":n}` |

Trong một giao dịch, ghi vào bảng chờ gửi trạng thái hiện tại của mọi bản ghi, kể cả đã ngừng dùng, theo thứ tự: mọi `OwnerUpserted`, mọi `PropertyUpserted`, mọi `UnitUpserted`, rồi một `UnitItemsReplaced` cho **mỗi** phòng (phòng chưa có món nào thì danh sách rỗng). Mỗi sự kiện mang số phiên bản đang lưu, **không tăng**; bên nhận đã có bản sao cùng số thì ghi đè vô hại. Giao dịch chạy ở mức cô lập `REPEATABLE READ`, nên mọi câu đọc thấy cùng một ảnh chụp: chủ của phòng (lấy từ lần đọc cơ sở) luôn khớp với số phiên bản của phòng, kể cả khi có lần đổi chủ xác nhận giữa chừng. 202 nghĩa là sự kiện đã nằm trong bảng chờ; tiến trình đẩy gửi dần (100 tin mỗi lượt).

Khi nào dùng: khi đưa một dịch vụ mới nghe sự kiện của property-service vào chạy (ví dụ leasing-service lần đầu), sau khi hàng đợi của nó đã được khai báo; hoặc khi bản sao ở một dịch vụ bị lệch hay mất. Gọi nhiều lần không hại. Hiện đọc toàn bộ dữ liệu vào bộ nhớ trong một lần, hợp với quy mô vài trăm phòng.

## Mã lỗi của cơ sở và phòng

| `code` | HTTP | Khi nào |
|---|---|---|
| `PROPERTY_NOT_FOUND` | 404 | không có cơ sở với `id` này |
| `UNIT_NOT_FOUND` | 404 | không có phòng với `id` này |
| `PROPERTY_INACTIVE` | 409 | tạo phòng trong cơ sở đã ngừng |
| `UNIT_CODE_DUPLICATE` | 409 | mã phòng (sau khi bỏ khoảng trắng hai đầu, không phân biệt hoa thường) đã có trong cơ sở |
| `VILLA_ALREADY_HAS_UNIT` | 409 | villa đã có một đơn vị đang dùng |
| `UNIT_KIND_MISMATCH` | 409 | loại phòng không hợp loại cơ sở, hoặc đổi loại cơ sở không hợp phòng đang có |
| `HAS_ACTIVE_CHILDREN` | 409 | ngừng dùng cơ sở còn phòng đang dùng (hoặc chủ nhà còn cơ sở đang dùng) |
| `PARENT_INACTIVE` | 409 | dùng lại cơ sở khi chủ nhà đã ngừng, dùng lại phòng khi cơ sở đã ngừng |
| `HAS_ACTIVE_CONTRACT` | 409 | ngừng dùng phòng đang có hợp đồng ("Phòng đang có hợp đồng, chưa ngừng dùng được"), hoặc cơ sở có phòng như vậy ("Cơ sở còn phòng đang có hợp đồng") |
| `OWNER_NOT_FOUND`, `OWNER_INACTIVE` | 404, 409 | chủ nhà của cơ sở không có hoặc đã ngừng |
| `VALIDATION_FAILED` | 400 | thân yêu cầu sai |
| `CONCURRENT_UPDATE` | 409 | thua cuộc đua khóa lạc quan |

## Sự kiện phát ra

Mọi sự kiện có phiên bản định dạng 1, ghi vào bảng chờ gửi cùng giao dịch với dữ liệu, mang toàn bộ trạng thái hiện tại (xem `libs-events.md` cho các trường).

| Sự kiện, routing key | `aggregateId` | Phát khi | `aggregateVersion` |
|---|---|---|---|
| `OwnerUpserted`, `property.owner.upserted.v1` | mã chủ nhà | tạo, sửa có thay đổi, ngừng dùng | `owner.version` sau khi lưu |
| `PropertyUpserted`, `property.property.upserted.v1` | mã cơ sở | tạo, sửa có thay đổi (kể cả đổi chủ), ngừng dùng | `property.version` sau khi lưu |
| `UnitUpserted`, `property.unit.upserted.v1` | mã phòng | tạo, sửa có thay đổi, ngừng dùng; và cho **mọi** phòng của cơ sở (kể cả đã ngừng) khi cơ sở đổi chủ | `unit.version` sau khi lưu |
| `UnitItemsReplaced`, `property.unit-items.replaced.v1` | mã phòng | thay danh mục đồ đạc có thay đổi | `unit.version` sau khi lưu |

Số phiên bản: bản ghi mới có số **0**; mỗi lần ghi có thay đổi tăng đúng 1, không nhảy cóc. Không thay đổi thì không ghi, không sự kiện, số giữ nguyên. Phòng chỉ có một dãy số cho cả `UnitUpserted` lẫn `UnitItemsReplaced`: thay đồ đạc tăng số của phòng, nên `UnitUpserted` kế tiếp mang số lớn hơn.

**Bên nhận so số theo từng loại sự kiện.** Mỗi loại chỉ mang một phần trạng thái của phòng, nên bên nhận lưu số đã áp dụng riêng cho từng cặp (`aggregateId`, `type`) và gọi `VersionGuard.isStale` với đúng số đó. Ví dụ: thay đồ đạc (v1, `UnitItemsReplaced`), rồi sửa phòng (v2, `UnitUpserted`); RabbitMQ giao v2 trước. Bên nhận chỉ giữ một số cho mỗi phòng sẽ bỏ v1 vì "cũ hơn", và danh mục đồ đạc mất đến lần thay hay phát lại sau. Giữ số riêng cho `UnitUpserted` và cho `UnitItemsReplaced` thì cả hai đều được áp dụng. Dãy số tăng trong từng loại, nên quy tắc "bỏ bản cũ hơn" vẫn đúng trong mỗi loại.

Hai trường hợp các cột của phòng không đổi mà số phiên bản phải tăng: thay đồ đạc (đồ đạc là bảng khác) và cơ sở đổi chủ (chủ lưu ở cơ sở). Dịch vụ ép tăng bằng `EntityManager.lock(unit, PESSIMISTIC_FORCE_INCREMENT)`: Hibernate chạy ngay `update unit set version = version + 1 where id = ? and version = ?` và cập nhật số trong thực thể, nên sự kiện ghi sau đó mang số mới. Chỉ dùng trên thực thể không bẩn; thực thể vừa sửa cột mà còn ép tăng sẽ tăng 2. Bộ sưu tập `Unit.items` là phía `mappedBy`, đổi nó không làm Hibernate tăng số của phòng (đã kiểm bằng test).

Thân tin lấy từ cột `jsonb` của bảng chờ gửi nên có khoảng trắng sau dấu hai chấm; bên nhận đọc bằng bộ phân tích JSON, đừng so chuỗi.

## Bản sao hợp đồng (Q-47, kế hoạch 2b việc 13)

property-service nghe `ContractUpserted` (`leasing.contract.upserted.v1`, xem `libs-events.md` và Q-34) và giữ bản sao tối thiểu, chỉ để biết phòng nào đang có hợp đồng. Không chép dữ liệu khách thuê (tên, điện thoại, email), ngày tháng hay chủ nhà của sự kiện.

### Bảng `contract_copy` (`V3__contract_copy.sql`)

| Cột | Kiểu | Ghi chú |
|---|---|---|
| `contract_id` | `uuid` khóa chính | mã hợp đồng (`aggregateId`) |
| `unit_id` | `uuid` not null | không khóa ngoại tới `unit`: tin có thể đến cho phòng chưa có ở đây (Q-37) |
| `property_id` | `uuid` not null | không khóa ngoại tới `property` |
| `status` | `text` not null | `DRAFT`, `DEPOSIT_PENDING`, `ACTIVE`, `NOTICE_GIVEN`, `ENDED`, `CANCELLED` như leasing gửi; không ràng buộc `check` ở đây |
| `version` | `bigint` not null | `aggregateVersion` đã áp dụng |
| bốn cột kiểm toán | | người ghi `system` |

Chỉ mục `contract_copy_unit_idx (unit_id)` và `contract_copy_property_idx (property_id)` cho hai phép kiểm khi ngừng dùng.

### Hàng đợi và bên nhận

- Hàng đợi `property.contract-copy` (và `property.contract-copy.dlq`), khai bằng `ConsumerQueues.declare` trong `MessagingConfig`, gắn đúng một khóa `leasing.contract.upserted.v1`. Thêm khóa thì phải thêm nhánh trong `ContractCopyListener` (`ContractCopyListenerBindingsTest` kiểm hai chiều).
- `ContractCopyListener` rẽ theo `type` của phong bì (không theo routing key), đọc bằng `EventJson.mapper()`, bọc việc ghi trong `IdempotentConsumer.runOnce(eventId, "property.contract-copy", …)`. Loại lạ: log `WARN` rồi bỏ. Tin không đọc được: log `WARN` (chỉ `messageId`, routing key, `SafeExceptions.describe`), thử 3 lần rồi sang hàng đợi lỗi.
- Ghi bằng một câu `insert … on conflict (contract_id) do update … where contract_copy.version <= excluded.version` (`ContractCopyRepository.upsert`): cùng phiên bản thì ghi đè (phát lại), cũ hơn thì không ghi.
- "Đang có hợp đồng" = `status` ∈ {`ACTIVE`, `NOTICE_GIVEN`}. Hợp đồng nháp, chờ xử lý cọc, đã kết thúc, đã hủy không chặn.

### Hợp đồng có hiệu lực trên phòng đã ngừng

Ngừng dùng phòng kiểm bản sao tại thời điểm đó; bản sao có thể chậm vài giây so với Cho thuê, nên một hợp đồng kích hoạt song song có thể lọt (leasing-service cũng từ chối kích hoạt trên phòng đã ngừng theo bản sao của nó). Trường hợp lọt đó luôn bị bắt nhờ khóa dòng phòng ở cả hai phía (xem "Ngừng dùng và thứ tự khóa"): sau khi ghi bản `ACTIVE`, `ContractCopyService` đọc `unit.active` dưới khóa `for share` (`UnitRepository.findActiveForShare`), nên nếu một lần ngừng dùng đã qua phép kiểm mà chưa xác nhận, bên nhận chờ nó xác nhận rồi mới đọc. Khi phòng có ở đây và (sau khi chờ) đang ngừng dùng:

- vẫn ghi bản sao (cơ sở của phòng đó sẽ không ngừng dùng được);
- một dòng `WARN` `Hợp đồng có hiệu lực trên phòng đã ngừng dùng: hợp đồng <contractId>, phòng <unitId>` (không dữ liệu khách);
- tăng counter `bmy.property.contract.on.inactive.unit` (không thẻ). Nên đặt cảnh báo khi giá trị tăng (việc của kế hoạch triển khai);
- **không** tự dùng lại phòng. Người vận hành tự quyết: dùng lại phòng, hoặc kết thúc hợp đồng ở Cho thuê.

Tin cũ hơn bản đang giữ thì không cảnh báo. Tin cùng phiên bản (phát lại) trên phòng vẫn đang ngừng thì cảnh báo và đếm lại.

### Ngừng dùng và thứ tự khóa

- `UnitService.deactivate`, theo thứ tự:
  1. đọc phòng;
  2. khóa dòng phòng (`EntityManager.refresh(unit, PESSIMISTIC_WRITE)`; như dùng lại phòng);
  3. đọc cơ sở (`PropertyService.get`, câu mới, không khóa);
  4. khi phòng còn đang dùng thì kiểm `existsRunningOnUnit` (đọc thường, không khóa `contract_copy`);
  5. đổi trạng thái, ghi (kiểm `version`), phát `UnitUpserted` với chủ đọc ở bước 3.

  Không khóa dòng cơ sở.
- Hibernate làm `refresh` có khóa thành hai câu (phòng được đọc kèm `unit_item` bằng nối ngoài, nên khóa bằng câu thứ hai): một câu đọc không khóa, rồi `select … for no key update`. Vì vậy bước 2 không đọc lại phòng sau khi có khóa. Nếu phòng đổi giữa hai câu (một lần đổi chủ hay ngừng dùng khác đang giữ khóa), thực thể đã cũ, lệnh ghi không khớp `version` và trả 409 `CONCURRENT_UPDATE`, không ghi, không phát. Hai lần ngừng dùng cùng một phòng song song: lần sau thường nhận 409 `CONCURRENT_UPDATE`, như trước kế hoạch 2b.
- Cơ sở phải đọc **sau** khi giữ khóa dòng phòng. Đổi chủ ép tăng phiên bản phòng (giữ khóa dòng phòng) trước khi xác nhận. Đọc cơ sở trước khi khóa thì một lần đổi chủ có thể xác nhận giữa lúc đọc và lúc khóa: ngừng dùng thấy phòng ở phiên bản mới, rồi phát chủ cũ ở phiên bản cao nhất, và bên nhận giữ chủ cũ tới sự kiện phòng kế tiếp. Đọc sau khi khóa thì lần đổi chủ hoặc đã xác nhận (đọc thấy chủ mới), hoặc chưa ép tăng được phòng nên phải chờ; khi ta xác nhận, nó thua khóa lạc quan và nhận 409 `CONCURRENT_UPDATE` vì nó đọc phòng trước. Thực thể `Property` chưa có trong ngữ cảnh lưu trữ (`Unit` chỉ giữ `propertyId`), nên `get` là một câu SQL mới (`UnitDeactivateOwnerChangeRaceTest`).
- `ContractCopyService.applyContract` (bên nhận): ghi dòng `contract_copy` (khóa dòng đó tới hết giao dịch), rồi với bản `ACTIVE` khóa chia sẻ dòng `unit` (`for share`).
- Hai phía giành dòng `unit`; bên lấy trước thắng, bên kia chờ. Bên nhận trước: ngừng dùng chờ nó xác nhận, phép kiểm thấy hợp đồng, 409 `HAS_ACTIVE_CONTRACT`. Ngừng dùng trước: bên nhận chờ nó xác nhận, thấy phòng đã ngừng, cảnh báo và đếm. Không còn trường hợp "phòng ngừng + hợp đồng có hiệu lực + im lặng" (`UnitDeactivateContractRaceTest`).
- `PropertyService.deactivate`: khóa dòng cơ sở `for update` như trước, rồi kiểm `existsRunningOnProperty` (theo `property_id` của bản sao, nên gồm cả phòng đã ngừng), rồi `HAS_ACTIVE_CHILDREN`. Hợp đồng đang ghi dở (chưa xác nhận) không thấy được ở đây; khi đó mọi phòng của cơ sở đã ngừng, nên bên nhận sẽ cảnh báo và đếm.
- Thứ tự khóa cuối cùng, không vòng chờ:
  - ngừng dùng phòng: `unit` (`for no key update`), rồi đọc `property` và `contract_copy` không khóa;
  - dùng lại phòng, tạo phòng: `property` (`for share`) rồi `unit`;
  - đổi chủ cơ sở: `property` (`for update`), `owner` (`for share`), rồi từng `unit`;
  - ngừng dùng cơ sở: `property` (`for update`), các phòng và `contract_copy` chỉ đọc;
  - bên nhận hợp đồng: `processed_event`, `contract_copy`, rồi `unit` (`for share`).

  Không thao tác nào giữ `unit` rồi xin `property` hay `contract_copy`, nên không có vòng.

### Khi đưa vào chạy

Hàng đợi chỉ nhận tin phát sau khi nó được khai. Hợp đồng đã có ở Cho thuê trước đó chỉ tới bằng `POST /v1/admin/republish` của leasing-service (Q-38). Hiện kế hoạch 2b chạy cùng lúc cả hai dịch vụ nên chưa có dữ liệu cũ.

## Khóa lạc quan

Cột `version` (`@Version`) của `owner`, `property`, `unit` tăng 1 mỗi lần ghi thật. Hai giao dịch cùng sửa một bản ghi: giao dịch sau không khớp `version` và nhận `OptimisticLockingFailureException` (qua repository) hoặc `jakarta.persistence.OptimisticLockException` (khi `EntityManager.lock` ép tăng gặp số cũ); `ConcurrencyHandler` và `JpaOptimisticLockHandler` của `libs/common` đổi cả hai thành 409 `CONCURRENT_UPDATE` (dịch vụ không còn handler riêng; xem `docs/dich-vu/libs-common.md`, mục "Định dạng lỗi").

Ngừng dùng và dùng lại chủ nhà hay cơ sở dùng khóa dòng (`for update`), nên hai lần cùng thao tác song song không xung đột: lần sau chờ, thấy đã xong, trả 200 và không phát thêm sự kiện. Dùng lại phòng thì khác: sau khi giữ khóa chia sẻ trên cơ sở, nó đọc lại phòng rồi khóa dòng (`EntityManager.refresh(unit, PESSIMISTIC_WRITE)`), mà Hibernate đọc trước rồi mới khóa. Hai lần dùng lại cùng một phòng song song cho 200 với đúng một sự kiện (lần sau đọc lại sau khi lần trước đã xác nhận, thấy phòng đã dùng, trả 200 không ghi), hoặc 409 `CONCURRENT_UPDATE` cho bên thua (lần trước xác nhận giữa câu đọc và câu khóa); không bao giờ hai sự kiện. `UnitReactivateRaceTest.concurrentReactivationOfSameUnitIsBoth200WithOneEvent` ép thứ tự thứ nhất (lần sau xác nhận hẳn trước khi lần đầu đọc lại), nên luôn hai lần 200 và một sự kiện. Thứ tự khóa cơ sở rồi phòng trùng với đổi chủ cơ sở (cơ sở `for update`, chủ nhà `for share`, rồi từng phòng), nên không có vòng chờ. Ngừng dùng phòng (từ kế hoạch 2b việc 13) cũng khóa dòng phòng, nhưng `refresh` có khóa của Hibernate đọc phòng trước rồi mới khóa (xem "Bản sao hợp đồng", mục "Ngừng dùng và thứ tự khóa"): hai lần ngừng dùng song song thì lần sau thường 409 `CONCURRENT_UPDATE`. Sửa phòng vẫn dựa vào khóa lạc quan (409 `CONCURRENT_UPDATE` khi thua).
