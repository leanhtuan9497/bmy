# Kế hoạch 1: Nền hạ tầng, thư viện chung, property-service và gateway

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dựng bộ khung chạy được từ đầu đến cuối: đăng nhập qua Keycloak, gọi qua gateway, tạo chủ nhà → cơ sở → phòng trong property-service, và sự kiện tương ứng đến được RabbitMQ một cách không mất, không trùng.

**Architecture:** Một kho mã Maven nhiều module. Thư viện chung cung cấp ba thứ mọi dịch vụ sau này dùng lại: định nghĩa sự kiện, bảng chờ gửi (outbox) kèm tiến trình đẩy sang RabbitMQ, và bộ chống xử lý trùng (inbox). property-service là dịch vụ đầu tiên dùng chúng. Gateway kiểm tra mã đăng nhập và định tuyến.

**Tech Stack:** Java 25, Spring Boot (bản ổn định mới nhất, xác định ở Task 1), Maven, PostgreSQL, Flyway, RabbitMQ, Keycloak, Spring Cloud Gateway, MinIO, Testcontainers, JUnit 5, AssertJ, Docker Compose, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md`

## Vị trí trong chuỗi kế hoạch

Spec gồm nhiều dịch vụ độc lập, nên phần backend của phần 1 chia thành các kế hoạch riêng, mỗi kế hoạch cho ra phần mềm chạy và kiểm thử được:

1. **Kế hoạch 1 (tài liệu này):** nền, thư viện chung, property-service, gateway.
2. **Kế hoạch 2:** leasing-service (khách thuê, hợp đồng, lịch chiếm chỗ, phí, chỉ số, bàn giao, tính kỳ).
3. **Kế hoạch 3:** finance-service (hóa đơn, thanh toán, đối soát, cọc, chi phí, sổ cái).
4. **Kế hoạch 4:** notification-service (gửi tin, lịch nhắc, việc cần chú ý).
5. **Kế hoạch 5:** maintenance-service (phần 1b).
6. **Kế hoạch 6:** giao diện web.
7. **Kế hoạch triển khai:** đưa lên máy chủ thật, HTTPS, sao lưu, triển khai tự động. Không phụ thuộc thứ tự trên; viết khi có máy chủ, nên xong trước khi nhập dữ liệu thật.

CI (tự động kiểm thử và đóng ảnh) nằm ngay trong kế hoạch này ở Task 11, để mọi kế hoạch sau đều được kiểm tra tự động.

Kế hoạch 2 trở đi được viết sau khi kế hoạch trước xây xong, để dựa trên tên và quy ước thật trong mã.

## Global Constraints

- Ngôn ngữ backend: Java 25. Công cụ dựng: Maven. Một kho mã chung.
- Gói gốc: `vn.bmy`. Mỗi dịch vụ: `vn.bmy.<tên>` (ví dụ `vn.bmy.property`).
- Mỗi dịch vụ một database và một tài khoản PostgreSQL riêng; không dịch vụ nào đọc database của dịch vụ khác. Thay đổi cấu trúc chỉ qua Flyway.
- Các dịch vụ không gọi HTTP lẫn nhau trong luồng nghiệp vụ; phối hợp chỉ qua sự kiện trên RabbitMQ.
- Sự kiện được ghi vào bảng chờ gửi trong cùng giao dịch với dữ liệu nghiệp vụ. Bên nhận phải chịu được sự kiện trùng.
- Sự kiện là JSON có số phiên bản, khai báo trong module `libs/events`. Mỗi sự kiện mang mã và số phiên bản của đối tượng nó nói về; bên nhận bỏ qua sự kiện có số phiên bản nhỏ hơn bản đang giữ (spec mục 6.5).
- Sự kiện loại "được tạo, sửa" mang toàn bộ trạng thái hiện tại. Dịch vụ giữ dữ liệu gốc có thao tác phát lại toàn bộ cho dịch vụ ra đời sau.
- Bên nhận lỗi thì thử lại 3 lần rồi chuyển sự kiện sang hàng đợi lỗi; không được thử lại vô hạn.
- Tiền: đồng Việt Nam, kiểu `long`, không có phần lẻ.
- Múi giờ nghiệp vụ: `Asia/Ho_Chi_Minh`. Ngày nghiệp vụ dùng `LocalDate`; mốc thời gian kỹ thuật dùng `Instant`.
- Khóa chính: `UUID`.
- Mọi bảng nghiệp vụ có `created_at`, `created_by`, `updated_at`, `updated_by`.
- Vai trò: `ADMIN` (mọi quyền), `STAFF` (mọi cơ sở, làm việc hằng ngày; không sửa cấu hình). Trong kế hoạch này, cấu hình là chủ nhà, cơ sở, phòng; danh mục đồ đạc của phòng là việc hằng ngày, `STAFF` sửa được. `OWNER_VIEWER` và `TENANT` khai báo sẵn trong Keycloak, chưa dùng.
- Đường dẫn: bên ngoài gọi `/api/<dịch vụ>/v1/...`; gateway bỏ tiền tố `/api/<dịch vụ>`; dịch vụ phục vụ `/v1/...`. Nhóm `/public/**` dành cho chức năng của khách, không cần đăng nhập.
- Lỗi trả về theo `application/problem+json` (RFC 9457), có trường `code` ổn định.
- Văn bản tiếng Việt có dấu phải đi và về nguyên vẹn (UTF-8 ở mọi tầng).
- Kiểm thử tích hợp dùng PostgreSQL và RabbitMQ thật trong container (Testcontainers), không dùng H2.
- Các đoạn mã mẫu trong kế hoạch viết theo kiểu Spring Boot 3. Nếu bản ổn định mới nhất là Spring Boot 4, người xây đổi tên gói, starter và chú thích kiểm thử cho đúng bản đó (Jackson, `@AutoConfigureMockMvc`, `WebTestClient`, starter của Gateway, Testcontainers); tên test và các khẳng định giữ nguyên.

## Review Focus

1. **Mã phòng trùng trong cùng một cơ sở:** người dùng tạo `P.101` hai lần. Mong đợi: lần hai bị từ chối với 409 và `code = UNIT_CODE_DUPLICATE`, không phải lỗi 500. (Test ở Task 8.)
2. **RabbitMQ ngừng chạy khi đang ghi dữ liệu:** yêu cầu tạo chủ nhà vẫn thành công; sự kiện nằm trong bảng chờ gửi và được đẩy đi khi RabbitMQ chạy lại. (Test ở Task 4.)
3. **Tiến trình đẩy sự kiện chết giữa chừng:** sự kiện đã đẩy nhưng chưa kịp đánh dấu sẽ được đẩy lại. Mong đợi: bên nhận chỉ xử lý một lần. (Test ở Task 5.)
4. **Ngừng dùng chủ nhà hoặc cơ sở còn phòng đang hoạt động:** mong đợi từ chối với 409 và `code = HAS_ACTIVE_CHILDREN`, dữ liệu không đổi. (Test ở Task 7 và 8.)
5. **Mã đăng nhập hết hạn, sai chữ ký, hoặc nhân viên cố sửa cấu hình:** mong đợi 401 cho hai trường hợp đầu ở cả gateway lẫn dịch vụ, và 403 cho trường hợp sau ở dịch vụ (gateway không kiểm tra vai trò). (Test ở Task 6 và 9.)
6. **Một sự kiện hỏng làm kẹt cả hàng đợi:** bên nhận gặp sự kiện luôn gây lỗi. Mong đợi: sau 3 lần thử, sự kiện nằm ở hàng đợi lỗi và sự kiện kế tiếp vẫn được xử lý. (Test ở Task 5.)
7. **Sự kiện đến sai thứ tự:** bản sửa cũ đến sau bản sửa mới. Mong đợi: bên nhận giữ bản mới. (Test ở Task 5.)

---

## Bố cục tệp

```
pom.xml                              POM cha: phiên bản, quản lý phụ thuộc, danh sách module
.gitignore
README.md                            cách chạy toàn bộ trên máy
infra/
  docker-compose.yml                 postgres, rabbitmq, keycloak, minio, các dịch vụ
  postgres/init.sql                  tạo database và tài khoản cho từng dịch vụ
  keycloak/bmy-realm.json            realm, vai trò, client, người dùng thử
  smoke.sh                           kiểm tra từ đầu đến cuối qua gateway
libs/events/                         bản ghi sự kiện và phong bì
libs/common/                         outbox, inbox, hàng đợi lỗi, bảo mật, kiểm toán, lỗi
services/property-service/           chủ nhà, cơ sở, phòng, đồ đạc
services/gateway/                    định tuyến và kiểm tra đăng nhập
```

Trong mỗi dịch vụ, mã chia theo nghiệp vụ, không chia theo tầng: `vn.bmy.property.owner`, `vn.bmy.property.property`, `vn.bmy.property.unit`. Mỗi gói chứa thực thể, kho dữ liệu, dịch vụ nghiệp vụ, bộ điều khiển và kiểu dữ liệu vào ra của riêng nó.

---

### Task 1: Khung kho mã và POM cha

**Files:**
- Create: `pom.xml`, `.gitignore`, `libs/events/pom.xml`, `libs/common/pom.xml`, `services/property-service/pom.xml`, `services/gateway/pom.xml`
- Create: `services/property-service/src/main/java/vn/bmy/property/PropertyServiceApplication.java`
- Test: `services/property-service/src/test/java/vn/bmy/property/ContextLoadsTest.java`

**Interfaces:**
- Produces: toạ độ Maven `vn.bmy:bmy-parent`, `vn.bmy:bmy-events`, `vn.bmy:bmy-common`, `vn.bmy:property-service`, `vn.bmy:gateway`; lớp cơ sở kiểm thử `vn.bmy.common.test.IntegrationTestBase` (ở `libs/common`, phân loại `tests`) khởi động container PostgreSQL và RabbitMQ dùng chung và nối cấu hình Spring vào chúng. Trước mỗi test, nó xóa các dòng trong `outbox_event` và `processed_event` (nếu bảng đã có) và làm rỗng `TestQueue`, để test không thấy dữ liệu của test khác. Trong kiểm thử, tiến trình đẩy sự kiện theo lịch bị tắt (`bmy.outbox.relay-enabled=false`); test tự gọi `relayOnce()`.

- [ ] **Step 1: Khởi tạo git và xác định phiên bản**

Chạy `git init`, tạo nhánh `main`. Tra phiên bản Spring Boot ổn định mới nhất hỗ trợ Java 25 và phiên bản Spring Cloud tương ứng tại https://start.spring.io và tài liệu Spring; ghi hai số phiên bản vào `README.md` mục "Phiên bản". Không dùng bản milestone hay snapshot. Ghi thêm vào README bản Testcontainers và WireMock tương thích với bản Spring Boot đó.

- [ ] **Step 2: Viết test thất bại**

```java
class ContextLoadsTest extends IntegrationTestBase {
    @Test
    void contextLoads() { }
}
```

- [ ] **Step 3: Chạy để thấy thất bại**

Run: `mvn -q -pl services/property-service -am verify`
Expected: FAIL vì chưa có POM hoặc lớp ứng dụng.

- [ ] **Step 4: Viết POM cha, các POM con, lớp ứng dụng và `IntegrationTestBase`**

POM cha kế thừa `spring-boot-starter-parent`, đặt `java.version` = 25, mã hóa UTF-8, nhập BOM của Spring Cloud và Testcontainers, khai báo bốn module theo thứ tự `libs/events`, `libs/common`, `services/property-service`, `services/gateway`. POM cha đặt thuộc tính `surefire.failIfNoSpecifiedTests` = `false`, để lệnh `-pl <module> -am -Dtest=X` không hỏng ở các module phía trước không có test tên X. `IntegrationTestBase` dùng container tĩnh dùng chung cho cả lượt chạy và `@DynamicPropertySource` cho `spring.datasource.*` và `spring.rabbitmq.*`. `.gitignore` loại `target/`, tệp IDE và `.env`.

- [ ] **Step 5: Chạy để thấy đạt**

Run: `mvn -q verify`
Expected: BUILD SUCCESS, `ContextLoadsTest` đạt.

- [ ] **Step 6: Commit**

```bash
git add -A
git commit -m "chore: khung kho mã Maven nhiều module"
```

---

### Task 2: Hạ tầng chạy trên máy

**Files:**
- Create: `infra/docker-compose.yml`, `infra/postgres/init.sql`, `infra/keycloak/bmy-realm.json`, `infra/.env.example`

**Interfaces:**
- Produces:
  - PostgreSQL cổng 5432; database và tài khoản cùng tên: `property_db`, `leasing_db`, `finance_db`, `notification_db`, `maintenance_db`, `keycloak_db`.
  - RabbitMQ cổng 5672, trang quản trị 15672; exchange kiểu topic tên `bmy.events` (do ứng dụng khai báo, không tạo tay).
  - Keycloak cổng 8081 trên máy (cổng 8080 trong mạng Docker, tên máy `keycloak`), realm `bmy`. Issuer cố định là `http://localhost:8081/realms/bmy` dù gọi từ đâu: đặt `KC_HOSTNAME=http://localhost:8081` và `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true` (tên biến theo bản Keycloak đang dùng; kiểm tra lại trong tài liệu của bản đó). Dịch vụ chạy trong Docker lấy khóa ký ở `http://keycloak:8080/realms/bmy/protocol/openid-connect/certs` và chỉ so chuỗi issuer, không gọi `localhost`; vai trò realm `ADMIN`, `STAFF`, `OWNER_VIEWER`, `TENANT`; client công khai `bmy-web` (bật cấp quyền bằng mật khẩu, chỉ để thử trên máy); người dùng thử `admin@bmy.test` (vai trò `ADMIN`) và `staff@bmy.test` (vai trò `STAFF`), mật khẩu lấy từ `.env`; mỗi người dùng thử có đủ họ, tên, email đã xác minh và không có việc bắt buộc nào chờ làm, nếu không Keycloak từ chối cấp mã. Tệp realm này chỉ dùng trên máy phát triển và CI; realm cho máy chủ thật do kế hoạch triển khai tạo, không có client cấp quyền bằng mật khẩu và không có người dùng thử.
  - MinIO cổng 9000, bucket `bmy-files`.

- [ ] **Step 1: Viết `docker-compose.yml`, `init.sql`, tệp realm và `.env.example`**

Mọi mật khẩu đọc từ `infra/.env` (không đưa vào git); `.env.example` liệt kê tên biến với giá trị giữ chỗ. Mỗi dịch vụ hạ tầng có `healthcheck`, giới hạn bộ nhớ (`mem_limit`) và biến `TZ=Asia/Ho_Chi_Minh`. Keycloak nhập realm khi khởi động.

- [ ] **Step 2: Kiểm chứng**

Run:
```bash
cp infra/.env.example infra/.env   # rồi điền mật khẩu
docker compose -f infra/docker-compose.yml up -d --wait
docker compose -f infra/docker-compose.yml exec postgres psql -U postgres -c "\l"
curl -s http://localhost:8081/realms/bmy/.well-known/openid-configuration
```
Expected: lệnh `up --wait` kết thúc với mọi container `healthy`; danh sách database có đủ sáu tên ở trên; lệnh `curl` trả JSON có `"issuer":"http://localhost:8081/realms/bmy"`.

- [ ] **Step 3: Kiểm chứng lấy mã đăng nhập**

Run:
```bash
curl -s -X POST http://localhost:8081/realms/bmy/protocol/openid-connect/token \
  -d grant_type=password -d client_id=bmy-web \
  --data-urlencode "username=admin@bmy.test" --data-urlencode "password=$ADMIN_PASSWORD"
```
Expected: JSON có `access_token`; giải mã phần thân thấy `realm_access.roles` chứa `ADMIN`.

- [ ] **Step 4: Commit**

```bash
git add infra
git commit -m "chore: hạ tầng chạy trên máy bằng Docker Compose"
```

---

### Task 3: Module sự kiện

**Files:**
- Create: `libs/events/src/main/java/vn/bmy/events/EventEnvelope.java`, `EventJson.java`
- Create: `libs/events/src/main/java/vn/bmy/events/property/OwnerUpserted.java`, `PropertyUpserted.java`, `UnitUpserted.java`, `UnitItemsReplaced.java`
- Create: `libs/events/src/main/java/vn/bmy/events/RoutingKeys.java`
- Test: `libs/events/src/test/java/vn/bmy/events/EventJsonTest.java`

**Interfaces:**
- Produces:
  - `record EventEnvelope<T>(UUID eventId, String type, int version, Instant occurredAt, UUID aggregateId, long aggregateVersion, T payload)` — `version` là phiên bản của định dạng sự kiện; `aggregateId` và `aggregateVersion` là mã và số phiên bản của đối tượng (chủ nhà, cơ sở, phòng), tăng thêm một sau mỗi lần sửa.
  - `record OwnerUpserted(UUID ownerId, String name, String kind, boolean active)` với `kind` là `SELF` hoặc `EXTERNAL`
  - `record PropertyUpserted(UUID propertyId, UUID ownerId, String name, String kind, String address, boolean active)` với `kind` là `APARTMENT_BUILDING` hoặc `VILLA`
  - `record UnitUpserted(UUID unitId, UUID propertyId, UUID ownerId, String code, String name, String kind, long listedRentVnd, boolean active)` với `kind` là `ROOM` hoặc `WHOLE_VILLA`
  - `record UnitItemsReplaced(UUID unitId, List<Item> items)` với `record Item(String name, int quantity, String condition)`; `aggregateId` là mã phòng, `aggregateVersion` là số phiên bản của phòng
  - `RoutingKeys.OWNER_UPSERTED = "property.owner.upserted.v1"`, `PROPERTY_UPSERTED = "property.property.upserted.v1"`, `UNIT_UPSERTED = "property.unit.upserted.v1"`, `UNIT_ITEMS_REPLACED = "property.unit-items.replaced.v1"`, `EXCHANGE = "bmy.events"`, `DEAD_LETTER_EXCHANGE = "bmy.events.dlx"`
  - `EventJson.mapper()` trả `ObjectMapper` dùng chung cho mọi sự kiện.

- [ ] **Step 1: Viết test thất bại**

```java
class EventJsonTest {
    @Test
    void envelopeRoundTripsVietnameseText() throws Exception {
        var payload = new UnitUpserted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "P.101", "Phòng 101 tầng trệt", "ROOM", 5_500_000L, true);
        var env = new EventEnvelope<>(UUID.randomUUID(), RoutingKeys.UNIT_UPSERTED, 1,
                Instant.parse("2026-11-25T03:00:00Z"), payload.unitId(), 3L, payload);
        String json = EventJson.mapper().writeValueAsString(env);
        var back = EventJson.mapper().readValue(json,
                new TypeReference<EventEnvelope<UnitUpserted>>() {});
        assertThat(back).isEqualTo(env);
        assertThat(json).contains("\"occurredAt\":\"2026-11-25T03:00:00Z\"");
        assertThat(json).contains("Phòng 101 tầng trệt");
        assertThat(json).contains("\"aggregateVersion\":3");
    }

    @Test
    void unknownFieldsAreIgnored() throws Exception {
        String json = "{\"ownerId\":\"" + UUID.randomUUID() + "\",\"name\":\"A\",\"kind\":\"SELF\",\"active\":true,\"extra\":1}";
        assertThatCode(() -> EventJson.mapper().readValue(json, OwnerUpserted.class)).doesNotThrowAnyException();
    }
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `mvn -q -pl libs/events test`
Expected: FAIL, lỗi biên dịch vì chưa có các lớp.

- [ ] **Step 3: Viết các bản ghi, `RoutingKeys` và `EventJson`**

`EventJson.mapper()` ghi `Instant` dạng chuỗi ISO-8601, bỏ qua trường lạ khi đọc (để bên nhận cũ không vỡ khi bên phát thêm trường).

- [ ] **Step 4: Chạy để thấy đạt**

Run: `mvn -q -pl libs/events test`
Expected: PASS, 2 test.

- [ ] **Step 5: Commit**

```bash
git add libs/events
git commit -m "feat(events): phong bì sự kiện và sự kiện của property"
```

---

### Task 4: Bảng chờ gửi và tiến trình đẩy sự kiện

**Files:**
- Create: `libs/common/src/main/java/vn/bmy/common/outbox/OutboxPublisher.java`, `OutboxRelay.java`, `OutboxCleanup.java`, `OutboxAutoConfiguration.java`
- Create: `libs/common/src/main/java/vn/bmy/common/db/CommonMigrationAutoConfiguration.java`
- Create: `libs/common/src/test/java/vn/bmy/common/TestApplication.java` (ứng dụng Spring Boot thử của `libs/common`, chứa cả các bộ điều khiển thử dùng ở Task 6)
- Create (phân loại `tests`): `libs/common/src/test/java/vn/bmy/common/test/TestQueue.java`
- Create: `libs/common/src/main/resources/db/common/V0_1__outbox.sql`
- Create: `libs/common/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
- Test: `libs/common/src/test/java/vn/bmy/common/outbox/OutboxIntegrationTest.java`

**Interfaces:**
- Consumes: `EventEnvelope`, `EventJson`, `RoutingKeys.EXCHANGE` từ Task 3; `IntegrationTestBase` từ Task 1.
- Produces:
  - `OutboxPublisher.publish(String routingKey, int version, UUID aggregateId, long aggregateVersion, Object payload): UUID` — phải được gọi bên trong một giao dịch đang mở (`Propagation.MANDATORY`); trả `eventId`.
  - Bảng `outbox_event(id uuid pk, seq bigint generated always as identity, routing_key text, payload jsonb, occurred_at timestamptz, sent_at timestamptz null)`. Truy cập bằng `JdbcTemplate`, không dùng thực thể JPA, để dịch vụ không phải khai báo quét thực thể ngoài gói của nó.
  - `OutboxRelay(JdbcTemplate, RabbitTemplate, TransactionTemplate)` và `OutboxRelay.relayOnce(): int` — đẩy các dòng chưa gửi theo thứ tự `seq`, trả số dòng đã đẩy. Được gọi theo lịch, chu kỳ đọc từ `bmy.outbox.relay-interval` (mặc định `1s`); tắt bằng `bmy.outbox.relay-enabled=false`.
  - `OutboxCleanup`: mỗi ngày xóa các dòng đã gửi quá 7 ngày.
  - Số đo: `bmy.outbox.pending` (số dòng chưa gửi) và `bmy.outbox.oldest.pending.seconds` (tuổi dòng chưa gửi lâu nhất), để kế hoạch triển khai đặt cảnh báo.
  - Bảng dùng chung được tạo bởi một lượt Flyway riêng của `libs/common` (thư mục `db/common`, bảng lịch sử `flyway_common_history`), chạy trước lượt Flyway của dịch vụ. Dịch vụ không khai báo gì thêm, và việc thêm bảng dùng chung sau này không đụng số phiên bản migration của dịch vụ.
  - Tin nhắn RabbitMQ: exchange `bmy.events`, routing key của sự kiện, thân là JSON của `EventEnvelope`, thuộc tính `messageId` = `eventId`, chế độ bền.

- [ ] **Step 1: Viết test thất bại**

```java
class OutboxIntegrationTest extends IntegrationTestBase {
    @Autowired OutboxPublisher publisher;
    @Autowired OutboxRelay relay;
    @Autowired TransactionTemplate tx;
    @Autowired TestQueue queue; // hàng đợi thử gắn vào bmy.events với khóa "#"

    @Test
    void committedEventIsDelivered() {
        var payload = new OwnerUpserted(UUID.randomUUID(), "Chủ nhà A", "SELF", true);
        UUID id = tx.execute(s -> publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, payload.ownerId(), 1L, payload));
        assertThat(relay.relayOnce()).isEqualTo(1);
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.messageId()).isEqualTo(id.toString());
        assertThat(msg.routingKey()).isEqualTo("property.owner.upserted.v1");
        assertThat(msg.body()).contains("Chủ nhà A");
        assertThat(relay.relayOnce()).isZero();
    }

    @Test
    void rolledBackEventIsNeverDelivered() {
        tx.executeWithoutResult(s -> {
            publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, UUID.randomUUID(), 1L, new OwnerUpserted(UUID.randomUUID(), "B", "SELF", true));
            s.setRollbackOnly();
        });
        assertThat(relay.relayOnce()).isZero();
        assertThat(queue.receive(Duration.ofSeconds(1))).isNull();
    }

    @Test
    void publishOutsideTransactionIsRejected() {
        assertThatThrownBy(() -> publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, UUID.randomUUID(), 1L,
                new OwnerUpserted(UUID.randomUUID(), "C", "SELF", true)))
            .isInstanceOf(IllegalTransactionStateException.class);
    }

    @Test
    void brokerDownKeepsEventAndDeliversAfterRecovery() {
        tx.execute(s -> publisher.publish(RoutingKeys.OWNER_UPSERTED, 1, UUID.randomUUID(), 1L,
                new OwnerUpserted(UUID.randomUUID(), "D", "SELF", true)));
        // relayToDeadBroker: một OutboxRelay dựng trong test, dùng RabbitTemplate trỏ tới một cổng không có ai nghe
        assertThat(relayToDeadBroker.relayOnce()).isZero();      // không ném lỗi ra ngoài
        assertThat(pendingGauge()).isEqualTo(1.0);               // số đo bmy.outbox.pending
        assertThat(relay.relayOnce()).isEqualTo(1);              // RabbitMQ thật: sự kiện vẫn còn và được đẩy đi
        assertThat(pendingGauge()).isEqualTo(0.0);
    }

    @Test
    void eventsAreRelayedInInsertOrder() {
        // phát 5 sự kiện tên "1".."5" trong 5 giao dịch nối tiếp; relayOnce() == 5; queue nhận đúng thứ tự "1".."5"
    }
}
```

`TestQueue` là lớp hỗ trợ kiểm thử đặt trong `libs/common` phân loại `tests`: `receive(Duration): ReceivedMessage` với `record ReceivedMessage(String messageId, String routingKey, String body)`, trả `null` khi hết giờ.

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `mvn -q -pl libs/common -am verify -Dtest=OutboxIntegrationTest`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Viết bảng, thực thể, `OutboxPublisher`, `OutboxRelay` và tự cấu hình**

`relayOnce` chọn tối đa 100 dòng chưa gửi bằng `FOR UPDATE SKIP LOCKED` để hai bản chạy song song không đẩy cùng một dòng. Mỗi dòng: đẩy với xác nhận từ RabbitMQ (publisher confirm), nhận xác nhận rồi mới ghi `sent_at`. Lỗi kết nối: ghi log mức cảnh báo, trả số đã đẩy được, không ném lỗi. Tự cấu hình khai báo exchange `bmy.events` kiểu topic, bền. Test "RabbitMQ ngừng chạy" không dừng container dùng chung (dừng rồi bật lại sẽ đổi cổng và làm hỏng các test khác); nó dùng một `OutboxRelay` thứ hai trỏ tới cổng chết.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `mvn -q -pl libs/common -am verify -Dtest=OutboxIntegrationTest`
Expected: PASS, 5 test.

- [ ] **Step 5: Commit**

```bash
git add libs/common
git commit -m "feat(common): bảng chờ gửi và tiến trình đẩy sự kiện"
```

---

### Task 5: Bên nhận: chống trùng, đúng thứ tự và hàng đợi lỗi

**Files:**
- Create: `libs/common/src/main/java/vn/bmy/common/inbox/IdempotentConsumer.java`, `VersionGuard.java`, `ConsumerQueues.java`, `ConsumerAutoConfiguration.java`, `InboxCleanup.java`
- Create: `libs/common/src/main/resources/db/common/V0_2__processed_event.sql`
- Test: `libs/common/src/test/java/vn/bmy/common/inbox/IdempotentConsumerTest.java`, `VersionGuardTest.java`, `DeadLetterIntegrationTest.java`

**Interfaces:**
- Consumes: `IntegrationTestBase`.
- Produces:
  - `IdempotentConsumer.runOnce(UUID eventId, String consumerName, Runnable action): boolean` — chạy `action` và ghi dấu trong cùng một giao dịch; trả `true` nếu đã chạy, `false` nếu sự kiện này đã được `consumerName` xử lý trước đó.
  - Bảng `processed_event(event_id uuid, consumer text, processed_at timestamptz, primary key(event_id, consumer))`, truy cập bằng `JdbcTemplate`. `InboxCleanup` mỗi ngày xóa dấu quá 30 ngày.
  - `VersionGuard.isStale(long incomingVersion, Long storedVersion): boolean` — `true` khi `storedVersion` khác `null` và `incomingVersion < storedVersion`. Bằng nhau không phải là cũ (đó là sự kiện phát lại, ghi đè vô hại). Mọi bên nhận giữ bản sao phải lưu `aggregateVersion` cùng bản sao và gọi hàm này trước khi ghi.
  - `ConsumerQueues.declare(String queueName, String... routingKeys): Declarables` — hàng đợi bền `queueName` gắn vào `bmy.events` theo các khóa; hàng đợi lỗi bền `<queueName>.dlq` gắn vào exchange `bmy.events.dlx`; tin bị từ chối ở `queueName` đi sang `<queueName>.dlq`. Quy ước đặt tên: `<dịch vụ>.<mục đích>`, ví dụ `leasing.unit-copy`.
  - Bean `bmyListenerContainerFactory`: mỗi tin được thử tối đa 3 lần (chờ `bmy.consumer.retry-initial`, mặc định `1s`, mỗi lần gấp 5), sau đó từ chối không đưa lại hàng đợi. Mọi `@RabbitListener` trong dự án dùng factory này.

- [ ] **Step 1: Viết test thất bại**

```java
class IdempotentConsumerTest extends IntegrationTestBase {
    @Autowired IdempotentConsumer consumer;

    @Test
    void sameEventRunsOncePerConsumer() {
        UUID id = UUID.randomUUID();
        var count = new AtomicInteger();
        assertThat(consumer.runOnce(id, "leasing.unit-copy", count::incrementAndGet)).isTrue();
        assertThat(consumer.runOnce(id, "leasing.unit-copy", count::incrementAndGet)).isFalse();
        assertThat(consumer.runOnce(id, "finance.unit-copy", count::incrementAndGet)).isTrue();
        assertThat(count).hasValue(2);
    }

    @Test
    void failedActionLeavesNoMarkSoRedeliveryRetries() {
        UUID id = UUID.randomUUID();
        assertThatThrownBy(() -> consumer.runOnce(id, "c", () -> { throw new IllegalStateException("x"); }))
            .isInstanceOf(IllegalStateException.class);
        assertThat(consumer.runOnce(id, "c", () -> { })).isTrue();
    }

    @Test
    void concurrentDeliveriesRunActionOnce() throws Exception {
        UUID id = UUID.randomUUID();
        var count = new AtomicInteger();
        var pool = Executors.newFixedThreadPool(8);
        var tasks = IntStream.range(0, 8).<Callable<Boolean>>mapToObj(i ->
                () -> consumer.runOnce(id, "c", count::incrementAndGet)).toList();
        long ran = pool.invokeAll(tasks).stream().filter(f -> {
            try { return f.get(); } catch (Exception e) { return false; }
        }).count();
        assertThat(ran).isEqualTo(1);
        assertThat(count).hasValue(1);
    }
}
```

```java
class VersionGuardTest {
    @Test void olderThanStoredIsStale()   { assertThat(VersionGuard.isStale(2, 3L)).isTrue(); }
    @Test void sameAsStoredIsNotStale()   { assertThat(VersionGuard.isStale(3, 3L)).isFalse(); }
    @Test void newerThanStoredIsNotStale(){ assertThat(VersionGuard.isStale(4, 3L)).isFalse(); }
    @Test void nothingStoredIsNotStale()  { assertThat(VersionGuard.isStale(1, null)).isFalse(); }
}
```

```java
class DeadLetterIntegrationTest extends IntegrationTestBase {
    // TestApplication khai báo ConsumerQueues.declare("test.copy", "test.#") và một @RabbitListener trên "test.copy":
    // thân "boom" thì ném lỗi, thân khác thì ghi vào danh sách `seen`. bmy.consumer.retry-initial = 10ms.

    @Test void poisonMessageGoesToDlqAndNextMessageIsProcessed() {
        send("test.a", "boom");
        send("test.a", "ok");
        await().atMost(Duration.ofSeconds(10)).until(() -> seen.contains("ok"));
        await().atMost(Duration.ofSeconds(10)).until(() -> messageCount("test.copy.dlq") == 1);
        assertThat(messageCount("test.copy")).isZero();
        assertThat(attemptsFor("boom")).isEqualTo(3);
    }
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `mvn -q -pl libs/common -am verify -Dtest='IdempotentConsumerTest,VersionGuardTest,DeadLetterIntegrationTest'`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Viết bảng, `IdempotentConsumer`, `VersionGuard`, `ConsumerQueues` và factory**

Chèn dấu trước bằng `INSERT ... ON CONFLICT DO NOTHING` rồi kiểm tra số dòng bị ảnh hưởng; bằng 0 thì trả `false` mà không chạy `action`. Giao dịch bọc cả việc chèn dấu lẫn `action`, nên `action` ném lỗi thì dấu cũng bị hủy.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `mvn -q -pl libs/common -am verify -Dtest='IdempotentConsumerTest,VersionGuardTest,DeadLetterIntegrationTest'`
Expected: PASS, 8 test.

- [ ] **Step 5: Commit**

```bash
git add libs/common
git commit -m "feat(common): bên nhận chống trùng, đúng thứ tự, có hàng đợi lỗi"
```

---

### Task 6: Bảo mật, kiểm toán và định dạng lỗi dùng chung

**Files:**
- Create: `libs/common/src/main/java/vn/bmy/common/security/SecurityAutoConfiguration.java`, `KeycloakRoleConverter.java`, `CurrentUser.java`
- Create: `libs/common/src/main/java/vn/bmy/common/audit/Auditable.java`, `AuditAutoConfiguration.java`
- Create: `libs/common/src/main/java/vn/bmy/common/error/DomainException.java`, `ProblemHandler.java`
- Test: `libs/common/src/test/java/vn/bmy/common/security/SecurityIntegrationTest.java`

**Interfaces:**
- Produces:
  - Mọi đường dẫn yêu cầu đăng nhập, trừ `/actuator/health/**` và `/public/**`.
  - Vai trò lấy từ `realm_access.roles` của mã đăng nhập, ánh xạ thành quyền `ROLE_<tên>`.
  - `CurrentUser.id(): String` (claim `sub`), `CurrentUser.name(): String` (claim `preferred_username`).
  - `@MappedSuperclass Auditable` với `createdAt`, `createdBy`, `updatedAt`, `updatedBy`, tự điền; `createdBy` và `updatedBy` lấy từ `CurrentUser.id()`, giá trị `system` khi không có người dùng.
  - `DomainException(HttpStatus status, String code, String message)`; `ProblemHandler` chuyển nó thành `application/problem+json` có trường `code`. Lỗi kiểm tra đầu vào trả 400 với `code = VALIDATION_FAILED` và danh sách `errors[{field, message}]`.
  - Cấu hình bắt buộc ở mỗi dịch vụ: `spring.security.oauth2.resourceserver.jwt.issuer-uri` (đọc từ `BMY_ISSUER_URI`, dùng để so chuỗi issuer trong mã) và `jwk-set-uri` (đọc từ `BMY_JWK_SET_URI`, nơi lấy khóa ký). Hai địa chỉ tách nhau vì trong Docker, issuer là `localhost:8081` còn khóa phải lấy qua `keycloak:8080`.
  - Hỗ trợ kiểm thử (phân loại `tests`): `TestJwt.withRoles(String... roles): RequestPostProcessor` (claim `sub` = `test-user`) và `TestJwt.withSubjectAndRoles(String sub, String... roles): RequestPostProcessor`.

- [ ] **Step 1: Viết test thất bại**

```java
@AutoConfigureMockMvc
class SecurityIntegrationTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;   // ứng dụng thử có GET /v1/ping (mọi người đã đăng nhập),
                              // POST /v1/config (@PreAuthorize hasRole ADMIN), GET /public/hello

    @Test void noTokenIs401() throws Exception {
        mvc.perform(get("/v1/ping")).andExpect(status().isUnauthorized());
    }
    @Test void staffCanRead() throws Exception {
        mvc.perform(get("/v1/ping").with(TestJwt.withRoles("STAFF"))).andExpect(status().isOk());
    }
    @Test void staffCannotChangeConfig() throws Exception {
        mvc.perform(post("/v1/config").with(TestJwt.withRoles("STAFF"))).andExpect(status().isForbidden());
    }
    @Test void adminCanChangeConfig() throws Exception {
        mvc.perform(post("/v1/config").with(TestJwt.withRoles("ADMIN"))).andExpect(status().isOk());
    }
    @Test void publicPathNeedsNoToken() throws Exception {
        mvc.perform(get("/public/hello")).andExpect(status().isOk());
    }
    @Test void healthNeedsNoToken() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
    @Test void domainExceptionBecomesProblemJson() throws Exception {
        mvc.perform(get("/v1/boom").with(TestJwt.withRoles("ADMIN")))   // ném DomainException(CONFLICT, "X_CODE", "lý do")
           .andExpect(status().isConflict())
           .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
           .andExpect(jsonPath("$.code").value("X_CODE"))
           .andExpect(jsonPath("$.detail").value("lý do"));
    }
}
```

Thêm một test đơn vị `KeycloakRoleConverterTest`: mã có `realm_access.roles = ["ADMIN","STAFF"]` cho ra đúng hai quyền `ROLE_ADMIN`, `ROLE_STAFF`; mã không có `realm_access` cho ra danh sách rỗng, không ném lỗi.

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `mvn -q -pl libs/common -am verify -Dtest='Security*,KeycloakRoleConverterTest'`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Viết cấu hình bảo mật, kiểm toán, lỗi và `TestJwt`**

Bật kiểm tra quyền ở mức phương thức. Kiểm tra chữ ký, hạn và issuer của mã do thư viện resource server của Spring đảm nhiệm qua `jwk-set-uri` và `issuer-uri`; không tự viết. Các bộ điều khiển thử (`/v1/ping`, `/v1/config`, `/v1/boom`, `/public/hello`) nằm trong `TestApplication` tạo ở Task 4.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `mvn -q -pl libs/common -am verify`
Expected: PASS, toàn bộ test của `libs/common`.

- [ ] **Step 5: Commit**

```bash
git add libs/common
git commit -m "feat(common): bảo mật, kiểm toán và định dạng lỗi"
```

---

### Task 7: property-service — chủ nhà

**Files:**
- Create: `services/property-service/src/main/java/vn/bmy/property/owner/Owner.java`, `OwnerKind.java`, `OwnerRepository.java`, `OwnerService.java`, `OwnerController.java`, `OwnerRequest.java`, `OwnerResponse.java`
- Create: `services/property-service/src/main/resources/db/migration/V1__owner.sql`, `application.yml`
- Test: `services/property-service/src/test/java/vn/bmy/property/owner/OwnerApiTest.java`

**Interfaces:**
- Consumes: `OutboxPublisher.publish`, `RoutingKeys.OWNER_UPSERTED`, `OwnerUpserted`, `Auditable`, `DomainException`, `TestJwt`, `TestQueue`, `OutboxRelay.relayOnce`.
- Produces:
  - `POST /v1/owners` (ADMIN) → 201, thân `OwnerResponse`
  - `GET /v1/owners` (ADMIN, STAFF) → 200, danh sách; tham số `active` tùy chọn
  - `GET /v1/owners/{id}` (ADMIN, STAFF) → 200 hoặc 404 `OWNER_NOT_FOUND`
  - `PUT /v1/owners/{id}` (ADMIN) → 200
  - Tài khoản ngân hàng của chủ nhà chỉ trả về cho `ADMIN`; với `STAFF` ba trường `bank*` là `null`.
  - `POST /v1/owners/{id}/deactivate` (ADMIN) → 200; 409 `HAS_ACTIVE_CHILDREN` nếu còn cơ sở đang hoạt động
  - `record OwnerRequest(@NotBlank @Size(max=200) String name, @NotNull OwnerKind kind, String phone, String email, String bankName, String bankAccountNumber, String bankAccountHolder)`
  - `record OwnerResponse(UUID id, String name, OwnerKind kind, String phone, String email, String bankName, String bankAccountNumber, String bankAccountHolder, boolean active)`
  - `enum OwnerKind { SELF, EXTERNAL }`
  - Mỗi lần tạo, sửa, ngừng dùng: phát `OwnerUpserted` trong cùng giao dịch, với `aggregateId` = mã chủ nhà và `aggregateVersion` = số phiên bản của bản ghi sau khi lưu (cột `version bigint`, tăng một mỗi lần sửa).
  - Danh sách trả tối đa 200 dòng, sắp theo tên; chưa phân trang vì số chủ nhà, cơ sở, phòng còn nhỏ.
  - `OwnerService.requireActive(UUID ownerId): Owner` — ném 404 `OWNER_NOT_FOUND` hoặc 409 `OWNER_INACTIVE`.

- [ ] **Step 1: Viết test thất bại**

```java
@AutoConfigureMockMvc
class OwnerApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;

    static final String BODY = """
        {"name":"Lê Anh Tuấn","kind":"SELF","phone":"0900000000",
         "bankName":"Ngân hàng X","bankAccountNumber":"123","bankAccountHolder":"LE ANH TUAN"}""";

    @Test void adminCreatesOwnerAndEventIsPublished() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(BODY))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.id").isNotEmpty())
           .andExpect(jsonPath("$.name").value("Lê Anh Tuấn"))
           .andExpect(jsonPath("$.active").value(true));
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.routingKey()).isEqualTo("property.owner.upserted.v1");
        assertThat(msg.body()).contains("Lê Anh Tuấn").contains("\"kind\":\"SELF\"");
    }
    @Test void staffCannotCreate() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
    }
    @Test void staffCanList() throws Exception {
        mvc.perform(get("/v1/owners").with(TestJwt.withRoles("STAFF"))).andExpect(status().isOk());
    }
    @Test void blankNameIs400WithFieldError() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\" \",\"kind\":\"SELF\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.errors[0].field").value("name"));
    }
    @Test void unknownIdIs404() throws Exception {
        mvc.perform(get("/v1/owners/" + UUID.randomUUID()).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("OWNER_NOT_FOUND"));
    }
    @Test void staffDoesNotSeeBankAccount() throws Exception {
        // ADMIN tạo chủ nhà theo BODY; STAFF GET /v1/owners/{id} → bankAccountNumber, bankName, bankAccountHolder đều null; ADMIN GET thấy "123"
    }
    @Test void eachUpdateIncreasesAggregateVersion() throws Exception {
        // tạo rồi PUT hai lần → ba sự kiện có aggregateVersion tăng dần, aggregateId = id của chủ nhà
    }
    @Test void failedValidationPublishesNoEvent() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"kind\":\"SELF\"}"));
        assertThat(relay.relayOnce()).isZero();
    }
    @Test void auditFieldsAreFilled() throws Exception {
        String json = mvc.perform(post("/v1/owners").with(TestJwt.withSubjectAndRoles("user-1", "ADMIN"))
                .contentType(APPLICATION_JSON).content(BODY)).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(json, "$.id"));
        Owner saved = owners.findById(id).orElseThrow();   // @Autowired OwnerRepository owners
        assertThat(saved.getCreatedBy()).isEqualTo("user-1");
        assertThat(saved.getUpdatedBy()).isEqualTo("user-1");
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isAfterOrEqualTo(saved.getCreatedAt());
    }
}
```

Test "ngừng dùng chủ nhà còn cơ sở đang hoạt động → 409 `HAS_ACTIVE_CHILDREN`" được thêm ở Task 8, khi đã có cơ sở.

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `mvn -q -pl services/property-service -am verify -Dtest=OwnerApiTest`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Viết migration, thực thể, dịch vụ nghiệp vụ, bộ điều khiển**

Bảng `owner(id uuid pk, name text not null, kind text not null, phone text, email text, bank_name text, bank_account_number text, bank_account_holder text, active boolean not null default true, version bigint not null default 0, + bốn cột kiểm toán)`. `application.yml`: tên ứng dụng `property-service`, cổng 8101, database `property_db`, `issuer-uri` đọc từ `BMY_ISSUER_URI`, `jwk-set-uri` đọc từ `BMY_JWK_SET_URI`. Mỗi phương thức ghi của `OwnerService` là `@Transactional`, lưu và đẩy thay đổi xuống database (flush) để có số phiên bản mới, rồi gọi `OutboxPublisher.publish(RoutingKeys.OWNER_UPSERTED, 1, id, version, ...)`.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `mvn -q -pl services/property-service -am verify -Dtest=OwnerApiTest`
Expected: PASS, 9 test.

- [ ] **Step 5: Commit**

```bash
git add services/property-service
git commit -m "feat(property): quản lý chủ nhà"
```

---

### Task 8: property-service — cơ sở, phòng và đồ đạc

**Files:**
- Create: `services/property-service/src/main/java/vn/bmy/property/property/Property.java`, `PropertyKind.java`, `PropertyRepository.java`, `PropertyService.java`, `PropertyController.java`, `PropertyRequest.java`, `PropertyResponse.java`
- Create: `services/property-service/src/main/java/vn/bmy/property/unit/Unit.java`, `UnitKind.java`, `UnitItem.java`, `UnitRepository.java`, `UnitService.java`, `UnitController.java`, `UnitRequest.java`, `UnitResponse.java`, `UnitItemRequest.java`
- Create: `services/property-service/src/main/java/vn/bmy/property/admin/RepublishController.java`, `RepublishService.java`
- Create: `services/property-service/src/main/resources/db/migration/V2__property_unit.sql`
- Modify: `services/property-service/src/main/java/vn/bmy/property/owner/OwnerService.java` (kiểm tra cơ sở đang hoạt động khi ngừng dùng)
- Test: `services/property-service/src/test/java/vn/bmy/property/property/PropertyApiTest.java`, `services/property-service/src/test/java/vn/bmy/property/unit/UnitApiTest.java`, `services/property-service/src/test/java/vn/bmy/property/admin/RepublishApiTest.java`

**Interfaces:**
- Consumes: `OwnerService.requireActive`, `OutboxPublisher.publish`, `RoutingKeys.PROPERTY_UPSERTED`, `RoutingKeys.UNIT_UPSERTED`, `PropertyUpserted`, `UnitUpserted`.
- Produces:
  - `POST /v1/properties` (ADMIN), `GET /v1/properties` (ADMIN, STAFF; lọc `ownerId`, `active`), `GET /v1/properties/{id}`, `PUT /v1/properties/{id}` (ADMIN), `POST /v1/properties/{id}/deactivate` (ADMIN)
  - `POST /v1/properties/{propertyId}/units` (ADMIN), `GET /v1/properties/{propertyId}/units` (ADMIN, STAFF), `GET /v1/units/{id}`, `PUT /v1/units/{id}` (ADMIN), `POST /v1/units/{id}/deactivate` (ADMIN)
  - `PUT /v1/units/{id}/items` (ADMIN, STAFF) thay toàn bộ danh sách đồ đạc, tăng số phiên bản của phòng và phát `UnitItemsReplaced`; `GET /v1/units/{id}/items` (ADMIN, STAFF)
  - `record PropertyRequest(@NotNull UUID ownerId, @NotBlank @Size(max=200) String name, @NotNull PropertyKind kind, String address)`
  - `record PropertyResponse(UUID id, UUID ownerId, String name, PropertyKind kind, String address, boolean active)`
  - `enum PropertyKind { APARTMENT_BUILDING, VILLA }`
  - `record UnitRequest(@NotBlank @Size(max=30) String code, @NotBlank @Size(max=200) String name, @NotNull UnitKind kind, Integer floor, BigDecimal areaM2, @PositiveOrZero long listedRentVnd)`
  - `record UnitResponse(UUID id, UUID propertyId, UUID ownerId, String code, String name, UnitKind kind, Integer floor, BigDecimal areaM2, long listedRentVnd, boolean active)`
  - `enum UnitKind { ROOM, WHOLE_VILLA }`
  - `record UnitItemRequest(@NotBlank String name, @Positive int quantity, String condition)`
  - `POST /v1/admin/republish` (ADMIN) → 202, thân `{"owners":n,"properties":n,"units":n}`: phát lại `OwnerUpserted`, `PropertyUpserted`, `UnitUpserted` và `UnitItemsReplaced` cho mọi bản ghi, kể cả bản đã ngừng dùng, với số phiên bản hiện tại (không tăng). Dùng khi đưa một dịch vụ mới vào chạy.
  - Mã lỗi: `VILLA_ALREADY_HAS_UNIT` (409), `PROPERTY_NOT_FOUND` (404), `UNIT_NOT_FOUND` (404), `OWNER_INACTIVE` (409), `PROPERTY_INACTIVE` (409), `UNIT_CODE_DUPLICATE` (409), `HAS_ACTIVE_CHILDREN` (409), `UNIT_KIND_MISMATCH` (409).
  - Sự kiện: `PropertyUpserted` và `UnitUpserted` mỗi lần tạo, sửa, ngừng dùng. `UnitUpserted.ownerId` lấy từ cơ sở. Đổi chủ của một cơ sở tăng số phiên bản và phát lại `UnitUpserted` cho mọi phòng của nó. Mọi sự kiện mang `aggregateId` và `aggregateVersion` theo cùng cách như ở Task 7; `property` và `unit` có cột `version`.

Quy tắc nghiệp vụ theo spec mục 7.1: chủ nhà gắn ở cấp cơ sở; villa là một đơn vị cho thuê duy nhất.

- [ ] **Step 1: Viết test thất bại**

```java
// PropertyApiTest — các test chính
@Test void createUnderInactiveOwnerIs409()            // code OWNER_INACTIVE
@Test void createPublishesPropertyUpserted()          // routing key property.property.upserted.v1, body có ownerId
@Test void deactivateOwnerWithActivePropertyIs409()   // code HAS_ACTIVE_CHILDREN; GET owner vẫn active=true
@Test void deactivatePropertyWithActiveUnitIs409()    // code HAS_ACTIVE_CHILDREN; GET property vẫn active=true
@Test void changingOwnerRepublishesAllUnits()         // cơ sở có 3 phòng, đổi ownerId → nhận 1 PropertyUpserted + 3 UnitUpserted mang ownerId mới, aggregateVersion của mỗi phòng lớn hơn trước
@Test void createPublishesAddress()                   // sự kiện PropertyUpserted có address đúng, giữ nguyên dấu tiếng Việt
@Test void staffCannotCreateProperty()                // 403
```

```java
// UnitApiTest — các test chính
@Test void createRoomPublishesUnitUpsertedWithOwnerId() throws Exception {
    // cơ sở APARTMENT_BUILDING của chủ O; POST unit {"code":"P.101","name":"Phòng 101","kind":"ROOM","floor":1,"listedRentVnd":5500000}
    // 201; sự kiện có code "P.101", listedRentVnd 5500000, ownerId = O, propertyId đúng
}
@Test void duplicateCodeInSamePropertyIs409() throws Exception {
    // tạo P.101 hai lần trong cùng cơ sở → lần hai 409, code UNIT_CODE_DUPLICATE; cơ sở vẫn chỉ có 1 phòng
}
@Test void duplicateCodeDiffersOnlyByCaseOrSpacesIs409()   // "p.101 " trùng với "P.101"
@Test void sameCodeInDifferentPropertiesIsAllowed()        // 201 cả hai
@Test void concurrentDuplicateCreatesYieldOneUnit()        // 8 luồng cùng tạo P.201 → đúng 1 lần 201, 7 lần 409, không có 500
@Test void villaAllowsOnlyOneActiveWholeVillaUnit()        // cơ sở VILLA: phòng thứ hai → 409 VILLA_ALREADY_HAS_UNIT
@Test void concurrentVillaUnitCreatesYieldOneUnit()        // 8 luồng cùng tạo phòng cho một villa → đúng 1 lần 201, 7 lần 409, không có 500
@Test void villaRejectsRoomKind()                          // cơ sở VILLA + kind ROOM → 409 UNIT_KIND_MISMATCH
@Test void apartmentRejectsWholeVillaKind()                // 409 UNIT_KIND_MISMATCH
@Test void negativeRentIs400()                             // VALIDATION_FAILED, field listedRentVnd
@Test void createUnderInactivePropertyIs409()              // PROPERTY_INACTIVE
@Test void replaceItemsThenRead()                          // PUT 3 món → GET trả đúng 3 món; PUT danh sách rỗng → GET rỗng
@Test void staffCanReplaceItemsButCannotEditUnit()         // STAFF: PUT items → 200; PUT unit → 403
@Test void replaceItemsPublishesUnitItemsReplaced()        // routing key property.unit-items.replaced.v1, thân có đủ 3 món
@Test void deactivatedUnitPublishesActiveFalse()           // sự kiện có "active":false
```

```java
// RepublishApiTest
@Test void republishEmitsCurrentStateOfEverything()   // có 1 chủ, 1 cơ sở, 2 phòng (1 phòng đã ngừng dùng, 1 phòng có 2 món đồ); làm rỗng hàng đợi;
                                                      // POST /v1/admin/republish → 202 {"owners":1,"properties":1,"units":2};
                                                      // nhận 1 OwnerUpserted, 1 PropertyUpserted, 2 UnitUpserted (một cái active=false), 2 UnitItemsReplaced;
                                                      // aggregateVersion của từng sự kiện bằng số phiên bản đang lưu
@Test void staffCannotRepublish()                     // 403
```

Viết đầy đủ thân cho từng test theo đúng tên và khẳng định ghi ở chú thích, theo mẫu của `OwnerApiTest`.

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `mvn -q -pl services/property-service -am verify -Dtest='PropertyApiTest,UnitApiTest,RepublishApiTest'`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Viết migration, thực thể, dịch vụ nghiệp vụ, bộ điều khiển**

Bảng `property(id, owner_id uuid not null references owner, name, kind, address, active, + kiểm toán)`; `unit(id, property_id uuid not null references property, code text not null, code_normalized text not null, name, kind, floor int, area_m2 numeric(8,2), listed_rent_vnd bigint not null check (listed_rent_vnd >= 0), active, + kiểm toán)`; `unit_item(id, unit_id uuid not null references unit on delete cascade, name, quantity int check (quantity > 0), condition text, + kiểm toán)`. `property` và `unit` có thêm `version bigint not null default 0`.

Villa chỉ có một phòng đang dùng cũng đặt ở cơ sở dữ liệu: chỉ mục duy nhất trên `(property_id)` với điều kiện `kind = 'WHOLE_VILLA' and active`. Vi phạm chuyển thành `VILLA_ALREADY_HAS_UNIT`.

Chống trùng mã phòng đặt ở cơ sở dữ liệu: chỉ mục duy nhất trên `(property_id, code_normalized)`, với `code_normalized` = mã đã bỏ khoảng trắng hai đầu và đổi sang chữ hoa. Dịch vụ bắt lỗi vi phạm ràng buộc này và chuyển thành `UNIT_CODE_DUPLICATE`; không dựa vào việc kiểm tra trước rồi mới chèn, vì hai yêu cầu đồng thời sẽ lọt.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `mvn -q -pl services/property-service -am verify`
Expected: PASS, toàn bộ test của property-service.

- [ ] **Step 5: Commit**

```bash
git add services/property-service
git commit -m "feat(property): cơ sở, phòng và đồ đạc"
```

---

### Task 9: Gateway

**Files:**
- Create: `services/gateway/src/main/java/vn/bmy/gateway/GatewayApplication.java`, `SecurityConfig.java`
- Create: `services/gateway/src/main/resources/application.yml`
- Create: `services/gateway/src/main/java/vn/bmy/gateway/UpstreamErrorHandler.java`
- Test: `services/gateway/src/test/java/vn/bmy/gateway/GatewayRoutingTest.java`, `GatewayBackendDownTest.java`

**Interfaces:**
- Produces:
  - Cổng 8080.
  - Định tuyến: `/api/property/**` → property-service, bỏ hai đoạn đầu (`/api/property/v1/owners` thành `/v1/owners`). Địa chỉ đích đọc từ `BMY_PROPERTY_URL`.
  - Chỗ sẵn cho các dịch vụ sau, theo cùng quy tắc: `/api/leasing/**`, `/api/finance/**`, `/api/notification/**`, `/api/maintenance/**` (thêm route khi dịch vụ ra đời).
  - `/public/<dịch vụ>/**` → `/public/**` của dịch vụ đó, không yêu cầu đăng nhập.
  - Mọi đường dẫn `/api/**` yêu cầu mã đăng nhập hợp lệ của realm `bmy`; gateway chuyển tiếp nguyên tiêu đề `Authorization`.
  - CORS: cho phép nguồn đọc từ `BMY_WEB_ORIGIN`.

- [ ] **Step 1: Viết test thất bại**

```java
@SpringBootTest(webEnvironment = RANDOM_PORT)
class GatewayRoutingTest {
    // `backend`: property-service được giả bằng một máy chủ HTTP thử (WireMock, khai báo tĩnh trong lớp test) ghi lại yêu cầu nhận được;
    // mã đăng nhập thử được ký bằng khóa thử và gateway được cấu hình tin khóa đó.
    @Autowired WebTestClient client;

    @Test void noTokenIs401AndBackendNotCalled() {
        client.get().uri("/api/property/v1/owners").exchange().expectStatus().isUnauthorized();
        backend.verify(0, anyRequestedFor(anyUrl()));
    }
    @Test void expiredTokenIs401() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(expiredToken()))
              .exchange().expectStatus().isUnauthorized();
    }
    @Test void tokenSignedByOtherKeyIs401() {
        client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(tokenFromOtherKey()))
              .exchange().expectStatus().isUnauthorized();
    }
    @Test void validTokenIsForwardedWithPrefixStripped() {
        client.get().uri("/api/property/v1/owners?active=true").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isOk();
        backend.verify(getRequestedFor(urlEqualTo("/v1/owners?active=true"))
               .withHeader("Authorization", equalTo("Bearer " + validToken())));
    }
    @Test void publicPathNeedsNoToken() {
        client.get().uri("/public/property/ping").exchange().expectStatus().isOk();
        backend.verify(getRequestedFor(urlEqualTo("/public/ping")));
    }
    @Test void unknownServiceIs404() {
        client.get().uri("/api/nope/v1/x").headers(h -> h.setBearerAuth(validToken()))
              .exchange().expectStatus().isNotFound();
    }
}
```

```java
// GatewayBackendDownTest: lớp test riêng, BMY_PROPERTY_URL trỏ tới một cổng không có ai nghe (không dừng WireMock dùng chung)
@Test void backendDownIs503NotStackTrace() {
    client.get().uri("/api/property/v1/owners").headers(h -> h.setBearerAuth(validToken()))
          .exchange().expectStatus().isEqualTo(503)
          .expectHeader().contentTypeCompatibleWith("application/problem+json")
          .expectBody().jsonPath("$.code").isEqualTo("UPSTREAM_UNAVAILABLE")
                       .jsonPath("$.trace").doesNotExist();
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `mvn -q -pl services/gateway -am verify`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Viết ứng dụng gateway, cấu hình bảo mật và định tuyến**

Gateway không dùng `libs/common` (nó chạy trên nền phản ứng, khác nền của các dịch vụ). Gateway chỉ kiểm tra mã có hợp lệ; việc kiểm tra vai trò thuộc về từng dịch vụ. Gateway dùng cùng cặp `BMY_ISSUER_URI` và `BMY_JWK_SET_URI` như các dịch vụ. Mặc định gateway có thể trả 500 khi không nối được tới dịch vụ phía sau; `UpstreamErrorHandler` đổi lỗi kết nối và lỗi hết giờ thành 503 `UPSTREAM_UNAVAILABLE`.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `mvn -q -pl services/gateway -am verify`
Expected: PASS, 7 test.

- [ ] **Step 5: Commit**

```bash
git add services/gateway
git commit -m "feat(gateway): định tuyến và kiểm tra đăng nhập"
```

---

### Task 10: Đóng gói, theo dõi và kiểm tra từ đầu đến cuối

**Files:**
- Create: `services/property-service/Dockerfile`, `services/gateway/Dockerfile`
- Modify: `infra/docker-compose.yml` (thêm `property-service`, `gateway` và bộ thu thập OpenTelemetry kèm Grafana)
- Modify: `services/property-service/src/main/resources/application.yml`, `services/gateway/src/main/resources/application.yml` (bật xuất dấu vết, số đo, log có mã dấu vết)
- Create: `infra/smoke.sh`, `README.md`

**Interfaces:**
- Consumes: mọi thứ ở các task trước.
- Produces: lệnh `docker compose -f infra/docker-compose.yml up -d --build --wait` chạy toàn bộ; `infra/smoke.sh` thoát mã 0 khi luồng chính hoạt động.

- [ ] **Step 1: Viết `infra/smoke.sh` (đây là test của task này)**

Kịch bản, mỗi bước dừng với mã khác 0 và in lý do nếu sai:
1. Lấy mã đăng nhập cho `admin@bmy.test` từ Keycloak.
2. `POST /api/property/v1/owners` qua cổng 8080 với tên `Chủ nhà thử nghiệm` → mong 201, giữ `id`.
3. `POST /api/property/v1/properties` loại `APARTMENT_BUILDING` → mong 201.
4. `POST .../units` mã `P.101`, giá `5500000` → mong 201.
5. Lặp lại bước 4 → mong 409 và `code` bằng `UNIT_CODE_DUPLICATE`.
6. Gọi bước 2 không kèm mã đăng nhập → mong 401.
7. Lấy mã cho `staff@bmy.test`, gọi bước 2 → mong 403; gọi `GET /api/property/v1/owners` → mong 200 và thân chứa `Chủ nhà thử nghiệm`.
8. `POST /api/property/v1/admin/republish` bằng mã của quản trị → mong 202 và thân có `"units":1`.
9. Qua API quản trị của RabbitMQ: tạo một hàng đợi tạm gắn `bmy.events` với khóa `property.#` trước bước 2. Ngay sau bước 4 (trước bước 8), hàng đợi có đúng 3 tin với ba khóa `property.owner.upserted.v1`, `property.property.upserted.v1`, `property.unit.upserted.v1`. Sau bước 8, hàng đợi có thêm 4 tin: ba khóa trên và `property.unit-items.replaced.v1`.

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `bash infra/smoke.sh`
Expected: FAIL ở bước 2 vì các dịch vụ chưa nằm trong Compose.

- [ ] **Step 3: Viết Dockerfile, bổ sung Compose, bật theo dõi, viết README**

Dockerfile dựng nhiều giai đoạn, ảnh chạy chỉ có JRE, chạy bằng người dùng không phải root. Ngữ cảnh dựng là thư mục gốc của kho mã (vì cần `libs/`), nên trong Compose khai `build: { context: .., dockerfile: services/<tên>/Dockerfile }`. Mỗi dịch vụ đặt `TZ=Asia/Ho_Chi_Minh`, `mem_limit` và `-XX:MaxRAMPercentage=75`; `BMY_ISSUER_URI=http://localhost:8081/realms/bmy`, `BMY_JWK_SET_URI=http://keycloak:8080/realms/bmy/protocol/openid-connect/certs`. Trong Compose, các dịch vụ chờ PostgreSQL, RabbitMQ và Keycloak `healthy` rồi mới khởi động. Mỗi dòng log có mã dấu vết để lần một yêu cầu từ gateway sang dịch vụ. README gồm: phiên bản, yêu cầu máy, cách chạy, cách chạy test, bảng cổng, cách lấy mã đăng nhập thử.

- [ ] **Step 4: Chạy để thấy đạt**

Run:
```bash
docker compose -f infra/docker-compose.yml up -d --build --wait
bash infra/smoke.sh
mvn -q verify
```
Expected: `smoke.sh` in `OK` và thoát mã 0; `mvn verify` BUILD SUCCESS. Mở Grafana, tìm theo mã dấu vết của một yêu cầu trong `smoke.sh`: thấy hai chặng `gateway` và `property-service`.

- [ ] **Step 5: Commit**

```bash
git add -A
git commit -m "feat: đóng gói, theo dõi và kiểm tra từ đầu đến cuối"
```

---

### Task 11: CI — tự động kiểm thử, chạy thử cả cụm và đóng ảnh

Giả định kho mã nằm trên GitHub và dùng GitHub Actions **(đề xuất; nếu chủ dự án dùng GitLab hay nơi khác thì đổi tệp cấu hình, các bước giữ nguyên)**.

**Files:**
- Create: `.github/workflows/ci.yml`

**Interfaces:**
- Consumes: `mvn -B verify` (Task 1–9), hai Dockerfile, `infra/docker-compose.yml`, `infra/.env.example` và `infra/smoke.sh` (Task 2 và 10).
- Produces: hai kiểm tra bắt buộc tên `test` và `smoke` trên mọi pull request; khi gộp vào `main`, hai ảnh `ghcr.io/<chủ kho>/bmy-property-service` và `ghcr.io/<chủ kho>/bmy-gateway`, mỗi ảnh mang hai nhãn: mã commit đầy đủ và `main`. Tên chủ kho trong đường dẫn ảnh phải viết thường. Kế hoạch triển khai sau này kéo ảnh theo nhãn mã commit.

- [ ] **Step 1: Viết `ci.yml` với ba việc chạy nối tiếp**

Chạy khi có pull request và khi đẩy lên `main`. Các lượt chạy cũ của cùng một nhánh bị hủy khi có lượt mới.

1. `test`: máy `ubuntu-latest`, JDK Temurin 25, bật bộ nhớ đệm Maven, chạy `mvn -B verify`. Testcontainers dùng Docker có sẵn trên máy chạy, không cần cấu hình thêm.
2. `smoke` (sau `test`): chép `infra/.env.example` thành `infra/.env`, chạy `docker compose -f infra/docker-compose.yml up -d --build --wait` rồi `bash infra/smoke.sh`. Khi thất bại, in log của mọi container. Luôn kết thúc bằng `docker compose down -v`.
3. `images` (sau `smoke`, chỉ khi đẩy lên `main`): dựng và đẩy hai ảnh lên GitHub Container Registry bằng `GITHUB_TOKEN` với quyền `packages: write`. Các việc khác chỉ có quyền `contents: read`.

Không có mật khẩu hay khóa nào nằm trong tệp cấu hình; `infra/.env` thật không được đưa vào kho mã.

- [ ] **Step 2: Chứng minh CI bắt được lỗi**

Trên một nhánh thử, sửa một phép so sánh trong `OwnerApiTest` cho sai rồi mở pull request.
Run: `gh pr checks --watch`
Expected: việc `test` đỏ, `smoke` và `images` không chạy.

- [ ] **Step 3: Chứng minh CI xanh trên mã đúng**

Hoàn lại phép so sánh, đẩy lên cùng nhánh.
Run: `gh pr checks --watch`
Expected: `test` và `smoke` xanh; `images` bị bỏ qua vì chưa phải `main`. Sau khi gộp: `gh run watch` xanh cả ba việc, và trang Packages của kho mã có hai ảnh mang nhãn mã commit vừa gộp.

- [ ] **Step 4: Bật bảo vệ nhánh `main`**

Yêu cầu hai kiểm tra `test` và `smoke` xanh trước khi gộp. Đây là thao tác trên cài đặt kho mã, do chủ dự án làm hoặc cho phép.

- [ ] **Step 5: Commit**

```bash
git add .github/workflows/ci.yml
git commit -m "ci: kiểm thử, chạy thử cả cụm và đóng ảnh"
```

---

## Điều kế hoạch này chưa làm

- Triển khai lên máy chủ thật (phần CD): thuộc **Kế hoạch triển khai** riêng, viết khi đã có máy chủ và tên miền. Phạm vi: Compose cho môi trường thật kéo ảnh theo nhãn mã commit, máy chủ chuyển tiếp lo HTTPS, quản lý mật khẩu và khóa ngoài kho mã, sao lưu database hàng đêm kèm một lần thử khôi phục, bước triển khai tự động sau khi `main` xanh và cách quay về bản trước.

- Lưu tệp và ảnh lên MinIO: container đã có, nhưng mã tải lên thuộc Kế hoạch 2, nơi đầu tiên cần nó (ảnh giấy tờ, ảnh đồng hồ).
- Bên nhận sự kiện: `IdempotentConsumer`, `VersionGuard` và hàng đợi lỗi đã có và được kiểm thử, nhưng bên nhận thật đầu tiên là leasing-service ở Kế hoạch 2. Bước đầu của Kế hoạch 2 trên môi trường đã có dữ liệu là gọi `POST /v1/admin/republish` của property-service.
- Chặn ngừng dùng phòng đang có hợp đồng (spec mục 6.8): cần sự kiện hợp đồng từ leasing-service, nên property-service nghe sự kiện đó ở Kế hoạch 2.
- Cảnh báo khi sự kiện chờ gửi quá lâu hoặc hàng đợi lỗi có tin: số đo đã có ở kế hoạch này; ngưỡng và kênh báo đặt ở Kế hoạch triển khai.
- Phân quyền theo từng cơ sở và màn hình cho chủ nhà: ngoài phạm vi phần 1 theo spec mục 4.
