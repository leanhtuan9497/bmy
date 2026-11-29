# Kế hoạch 2a: Củng cố thư viện chung và khung leasing-service

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Làm cho thư viện chung đủ chắc để có bên nhận sự kiện thật đầu tiên, thêm thao tác "dùng lại" ở property-service, rồi dựng leasing-service với bản sao chủ nhà, cơ sở, phòng, đồ đạc được giữ đúng dù sự kiện trùng, sai thứ tự hay đến trước đối tượng cha.

**Architecture:** Nửa đầu sửa `libs/common` (bên nhận, tiến trình đẩy, định dạng lỗi, bảo mật, lưu tệp S3) và gateway, mỗi việc kèm test ở mức thư viện. Nửa sau thêm module `services/leasing-service`: một hàng đợi `leasing.property-copy` nghe bốn sự kiện của Tài sản, ghi bản sao bằng câu upsert có điều kiện phiên bản theo từng cặp (đối tượng, loại sự kiện), và một API đọc tối thiểu để kiểm chứng. Kết thúc bằng test đầu cuối trong leasing-service và `infra/smoke.sh` chạy qua cả cụm.

**Tech Stack:** Java 25, Spring Boot 4.2.0, Spring Cloud 2026.0.0 (Gateway 5.1), Maven (`./mvnw`), PostgreSQL 18, Flyway, RabbitMQ 4.4 (`spring-boot-starter-rabbitmq`), Keycloak 26.8.2, AWS SDK for Java v2 (S3), MinIO bản `pgsty/minio`, Testcontainers 2.0.5, JUnit 5, AssertJ, Awaitility, Docker Compose, GitHub Actions.

**Spec:** `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md`, cùng `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md` (tài liệu quyết định; thắng bản thiết kế ở chỗ hai bên khác nhau). Người làm đọc cả hai, và `docs/dich-vu/*.md` của phần mình sửa.

## Vị trí trong chuỗi kế hoạch

Theo mục 4 của tài liệu quyết định, leasing-service chia thành 2a đến 2e. Kế hoạch này là **2a**: mười việc của Q-45, thao tác dùng lại (Q-46), `FileStorage` (Q-42, Q-43), khung leasing-service và bản sao dữ liệu của Tài sản.

Ghi chú về phạm vi so với lời giao việc:

- Phát lại toàn bộ của Cho thuê (`POST /v1/admin/republish` của leasing-service, Q-38) thuộc 2b theo mục 4; ở 2a, `POST /v1/admin/republish` được gọi ở **property-service** để nạp bản sao cho leasing-service.
- Hai bản ghi sự kiện của Tài chính (Q-35) thuộc 2c. `ContractUpserted` và việc property-service chặn ngừng dùng phòng có hợp đồng (Q-47) thuộc 2b.
- Q-40 xếp "chặn mặc định theo vai trò" vào 2a và ghi rõ **chưa kiểm `aud`**; kế hoạch theo đúng vậy.
- Q-41 (API sửa nhận `version`) chỉ bắt buộc với API sửa của Cho thuê; 2a chưa có API sửa nào ở leasing-service, property-service không đổi.
- Bản ghi tệp "chờ" và việc xóa bản ghi chờ quá 24 giờ (Q-43) cần bảng của dịch vụ, nên làm ở 2b cùng ảnh giấy tờ. 2a chỉ có `FileStorage` và luật giới hạn trong thư viện.

## Global Constraints

- Java 25 (JDK Temurin 25), Spring Boot 4.2.0, Spring Cloud 2026.0.0, Maven qua `./mvnw` (không cần cài Maven). Một kho mã chung. Phiên bản thư viện mới (AWS SDK) ghi vào `README.md`, mục "Phiên bản", kèm ngày tra.
- Spring Boot 4.2: Jackson 3 (gói `tools.jackson.*`, `EventJson.mapper()` là `tools.jackson.databind.ObjectMapper`); RabbitMQ cổ điển ở `spring-boot-starter-rabbitmq` (không dùng `spring-boot-starter-amqp`); web servlet là `spring-boot-starter-webmvc`; `@AutoConfigureMockMvc` ở `org.springframework.boot.webmvc.test.autoconfigure`.
- Testcontainers 2: artifact `testcontainers-postgresql`, `testcontainers-rabbitmq`; gói `org.testcontainers.postgresql`, `org.testcontainers.rabbitmq`. Ảnh test: `postgres:18-alpine`, `rabbitmq:4.4-management-alpine`, `pgsty/minio@sha256:b6bfe7239bfc83fb90d31612d9704d86039dd714f7904b3f1ad68f211e602372` (cùng digest với Compose).
- Gói gốc `vn.bmy`. **Trong mỗi dịch vụ, mã chia theo tầng:** `vn.bmy.<dịch vụ>.controller`, `service`, `repository`, `entity`, `dto`, `exception`, `config`, `listener` (và `mapper` chỉ khi thật có lớp chuyển đổi); lớp `…Application` ở gói gốc. Test nằm cùng gói với lớp chính nó kiểm. `libs/common` và `libs/events` giữ cách chia theo khả năng (`outbox`, `inbox`, `security`, `audit`, `error`, `db`, thêm `files`).
- Mỗi dịch vụ một database và một tài khoản PostgreSQL riêng; thay đổi cấu trúc chỉ qua Flyway. Các dịch vụ không gọi HTTP lẫn nhau; phối hợp chỉ qua sự kiện trên exchange `bmy.events`.
- Sự kiện ghi vào bảng chờ gửi cùng giao dịch với dữ liệu. Bên nhận chịu được sự kiện trùng (`IdempotentConsumer`) và sai thứ tự (`aggregateVersion`).
- **Quy tắc phiên bản theo từng cặp (đối tượng, loại sự kiện):** bên nhận lưu số đã áp dụng riêng cho mỗi cặp (`aggregateId`, `type`), bỏ sự kiện có số **nhỏ hơn** số của đúng cặp đó; số **bằng** thì ghi đè (phát lại, vô hại). `UnitUpserted` và `UnitItemsReplaced` dùng chung dãy `unit.version` nhưng so riêng. Bên nhận không giả định bản sao cha đã có, không đặt khóa ngoại từ bản sao con sang bản sao cha (Q-37, Q-45 mục 9).
- Bên nhận lỗi thì thử 3 lần rồi sang `<hàng đợi>.dlq`; không thử lại vô hạn.
- Tiền: đồng, kiểu `long`. Múi giờ nghiệp vụ `Asia/Ho_Chi_Minh`; ngày nghiệp vụ `LocalDate`, mốc kỹ thuật `Instant`. Khóa chính `UUID`. Mọi bảng nghiệp vụ có `created_at`, `created_by`, `updated_at`, `updated_by`.
- Vai trò: `ADMIN` mọi quyền; `STAFF` việc hằng ngày, không sửa cấu hình. `OWNER_VIEWER`, `TENANT` chưa dùng; từ Task 4 mọi `/v1/**` của dịch vụ đòi `ADMIN` hoặc `STAFF` (Q-40).
- Đường dẫn ngoài `/api/<dịch vụ>/v<số>/...` (gateway bỏ `/api/<dịch vụ>`), `/public/<dịch vụ>/...` cho khách. Lỗi trả `application/problem+json` có `code` ổn định; `detail` tiếng Việt, không lộ chi tiết bên trong.
- Văn bản tiếng Việt có dấu nguyên vẹn ở mọi tầng (UTF-8).
- Kiểm thử tích hợp dùng PostgreSQL, RabbitMQ và kho S3 thật trong container, không H2, không giả lập S3. Viết test trước. Lệnh chạy hẹp: `./mvnw -q -pl <module> -am verify -Dtest=<Lớp>` (POM cha đã đặt `surefire.failIfNoSpecifiedTests=false`).
- Bài học của kế hoạch 1, áp dụng ở mọi task:
  - Không dùng `PESSIMISTIC_FORCE_INCREMENT` (hay `OPTIMISTIC_FORCE_INCREMENT`) trên thực thể đang bẩn: tăng 2. Chỉ ép tăng khi cột không đổi.
  - Thân tin đi qua cột `jsonb` nên có khoảng trắng; test khẳng định trên JSON đã phân tích (`EventJson.mapper().readTree`), không so chuỗi.
  - Số phiên bản của một đối tượng liền nhau (mỗi lần ghi có thay đổi tăng đúng 1); yêu cầu không đổi gì thì không ghi, không phát sự kiện, trả 200.
  - Nhận diện ràng buộc bị vi phạm bằng tên ràng buộc (`PSQLException.getServerErrorMessage().getConstraint()`), không đọc thông báo.
  - Thông báo lỗi cho người dùng (cả thông điệp kiểm tra đầu vào của mã mới) viết tiếng Việt.
- **Tài liệu đi cùng mỗi task, trong cùng commit:** một mục trong `docs/nhat-ky-xay-dung.md` (đã làm; cách chạy và kiểm; quyết định; khác với kế hoạch; còn treo) và tệp tương ứng trong `docs/dich-vu/` (API, bảng, sự kiện, cấu hình, mã lỗi). Dịch vụ mới có tệp `docs/dich-vu/leasing-service.md`. Đổi quy tắc nghiệp vụ thì sửa bản thiết kế trước, rồi `docs/nghiep-vu/` (Task 7).

## Review Focus

1. **Sự kiện phòng đến trước sự kiện cơ sở và chủ nhà** (sự kiện của các đối tượng khác nhau không có thứ tự). Mong đợi: bản sao phòng được ghi ngay, API đọc trả phòng với tên cơ sở, tên chủ là `null`; khi sự kiện cha đến, cùng API trả đủ tên mà không phải phát lại phòng. (Test `unitBeforePropertyAndOwnerIsKeptAndJoinedLater`, Task 10.)
2. **Cùng một sự kiện giao hai lần, lần sau sau khi dịch vụ khởi động lại** (tiến trình đẩy gửi lại sau sự cố). Mong đợi: lần hai không làm gì, dù bản sao đã bị đổi giữa hai lần. (Test `sameEventDeliveredAgainAfterRestartIsIgnored`, Task 11.)
3. **Phát lại toàn bộ chạy khi bản sao đã có bản mới hơn; hoặc `UnitUpserted` v2 đến trước `UnitItemsReplaced` v1.** Mong đợi: bản sao giữ bản mới hơn của từng loại; đồ đạc v1 vẫn được ghi vì nó so với số của riêng loại đồ đạc. (Test `republishOlderThanCopyKeepsCopy` Task 11; `unitUpsertedV2BeforeItemsV1KeepsBoth` Task 10.)
4. **Hàng đợi của bên nhận bị xóa trong khi bên phát vẫn chạy.** Mong đợi: bên phát không mất lặng lẽ: tin bị trả về được ghi log `WARN` và đếm ở `bmy.outbox.returned`; bên nhận khai lại hàng đợi khi khởi động lại và phát lại toàn bộ của property-service khôi phục bản sao. (Test `unroutableEventIsLoggedCountedAndMarkedSent` Task 2; `queueDeletedWhileDownIsRecoveredByRepublish` Task 11; bước 12, 13 của `smoke.sh` Task 12.)
5. **Tệp tải lên sai loại, quá cỡ, hoặc khác kích thước đã khai.** Mong đợi: sai loại hay quá cỡ bị từ chối trước khi ký đường dẫn (400 `FILE_TYPE_NOT_ALLOWED`, `FILE_TOO_LARGE`); tệp đẩy lên khác kích thước hoặc khác kiểu đã ký thì kho từ chối (403) và không có tệp nào nằm lại. (Test `UploadPolicyTest` và `uploadWithOtherSizeIsRejectedByStore`, `uploadWithOtherContentTypeIsRejectedByStore`, Task 6.)

---

## Bố cục tệp

```
libs/common/src/main/java/vn/bmy/common/
  inbox/      ConsumerAutoConfiguration (tách), ListenerContainerAutoConfiguration (mới), DeadLetterMetrics (mới)
  outbox/     OutboxRelay (mandatory, đếm lần thử), OutboxAutoConfiguration (bộ lập lịch riêng)
  error/      ConcurrencyHandler, JpaOptimisticLockHandler, ProblemErrorController (mới), Problems (mã mới)
  security/   SecurityAutoConfiguration (chặn mặc định, 503), BmyAuthorizationRules (mới)
  files/      FileStorage, S3FileStorage, FilesProperties, UploadPolicy, PresignedUpload, StoredFile,
              FileStorageAutoConfiguration (mới cả gói)
libs/common/src/main/resources/db/common/V0_3__outbox_attempts.sql
services/gateway/.../config/RouteConfig.java          chỉ chuyển /api/<tên>/v<số>/**
services/property-service/.../{controller,service,entity}  thao tác dùng lại
services/leasing-service/                              module mới
infra/rabbitmq/enabled_plugins                         bật shovel
infra/docker-compose.yml, infra/smoke.sh, .github/workflows/ci.yml
```

---

### Task 1: Bên nhận: tách điều kiện bật, số đo hàng đợi lỗi, plugin shovel

Q-45 mục 1 và 2. Hiện `ConsumerAutoConfiguration` phụ thuộc `SimpleRabbitListenerContainerFactoryConfigurer`, nên dịch vụ đặt `spring.rabbitmq.listener.type=direct` mất cả `IdempotentConsumer` lẫn factory hàng đợi lỗi mà không báo gì.

**Files:**
- Modify: `libs/common/src/main/java/vn/bmy/common/inbox/ConsumerAutoConfiguration.java` (chỉ còn `IdempotentConsumer`, `InboxCleanup`)
- Create: `libs/common/src/main/java/vn/bmy/common/inbox/ListenerContainerAutoConfiguration.java`, `DeadLetterMetrics.java`
- Modify: `libs/common/src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`
- Create: `infra/rabbitmq/enabled_plugins`; Modify: `infra/docker-compose.infra.yml` (gắn tệp vào `rabbitmq`)
- Test: `libs/common/src/test/java/vn/bmy/common/inbox/ListenerContainerAutoConfigurationTest.java`, `DeadLetterMetricsIntegrationTest.java`
- Docs: `docs/dich-vu/libs-common.md` (mục bên nhận: hai lớp tự cấu hình, số đo, cách phát lại bằng "Move messages" đã có sẵn plugin), `docs/dich-vu/ha-tang.md` (plugin), nhật ký.

**Interfaces:**
- Consumes: `ConsumerQueues.declare`, `ConsumerAutoConfiguration.LISTENER_CONTAINER_FACTORY` (giữ hằng số ở lớp cũ hay chuyển sang lớp mới đều được, nhưng giá trị vẫn là `"bmyListenerContainerFactory"`).
- Produces:
  - `ConsumerAutoConfiguration`: `@ConditionalOnBean({JdbcTemplate.class, TransactionTemplate.class})`, bean `IdempotentConsumer`, `InboxCleanup`. Không còn phụ thuộc gì của RabbitMQ.
  - `ListenerContainerAutoConfiguration`: `@ConditionalOnBean(ConnectionFactory.class)` (của Spring AMQP), sau `RabbitAutoConfiguration`. Bean `bmyListenerContainerFactory` (như cũ), `RabbitListenerConfigurer` (factory mặc định), `DeadLetterMetrics`. Khi `spring.rabbitmq.listener.type` khác `simple`, ứng dụng không khởi động, lỗi: `"bmy-common chỉ hỗ trợ spring.rabbitmq.listener.type=simple (đang đặt <giá trị>): factory thử lại và hàng đợi lỗi dựng trên SimpleRabbitListenerContainerFactory."`
  - `DeadLetterMetrics implements MeterBinder`: với mỗi `Queue` có tên kết thúc bằng `ConsumerQueues.DEAD_LETTER_SUFFIX` trong mọi bean `Declarables` của ngữ cảnh, đăng ký gauge `bmy.consumer.dlq.depth` thẻ `queue=<tên>`, giá trị = `AmqpAdmin.getQueueInfo(tên).getMessageCount()`, `NaN` khi không đọc được (ghi log `WARN`).

- [ ] **Step 1: Viết test thất bại**

```java
// ListenerContainerAutoConfigurationTest: ApplicationContextRunner, không container (CachingConnectionFactory không nối khi dựng).
// Cấu hình nạp: RabbitAutoConfiguration, ConsumerAutoConfiguration, ListenerContainerAutoConfiguration;
// withBean JdbcTemplate (mock) và TransactionTemplate (mock).
@Test void directListenerTypeFailsStartupWithClearMessage() {
    runner.withPropertyValues("spring.rabbitmq.listener.type=direct").run(ctx -> {
        assertThat(ctx).hasFailed();
        assertThat(ctx.getStartupFailure()).rootCause().hasMessageContaining("spring.rabbitmq.listener.type=simple");
    });
}
@Test void defaultTypeHasFactoryAndIdempotentConsumer() {
    runner.run(ctx -> {
        assertThat(ctx).hasBean("bmyListenerContainerFactory");
        assertThat(ctx).hasSingleBean(IdempotentConsumer.class);
    });
}
@Test void idempotentConsumerExistsWithoutRabbit() {
    // runner không nạp RabbitAutoConfiguration, ListenerContainerAutoConfiguration
    plainRunner.run(ctx -> {
        assertThat(ctx).hasSingleBean(IdempotentConsumer.class);
        assertThat(ctx).doesNotHaveBean("bmyListenerContainerFactory");
    });
}
```

```java
class DeadLetterMetricsIntegrationTest extends IntegrationTestBase {
    // TestApplication đã khai test.copy (+ test.copy.dlq); TestCopyListener ném lỗi khi thân là "boom".
    @Autowired MeterRegistry registry;
    @Test void dlqDepthGaugeFollowsQueue() {
        // làm rỗng test.copy và test.copy.dlq như DeadLetterIntegrationTest
        assertThat(registry.get("bmy.consumer.dlq.depth").tag("queue", "test.copy.dlq").gauge().value()).isZero();
        send("test.a", "boom");
        await().atMost(Duration.ofSeconds(10)).until(() ->
            registry.get("bmy.consumer.dlq.depth").tag("queue", "test.copy.dlq").gauge().value() == 1.0);
    }
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='ListenerContainerAutoConfigurationTest,DeadLetterMetricsIntegrationTest'`
Expected: FAIL, lỗi biên dịch (`ListenerContainerAutoConfiguration` chưa có).

- [ ] **Step 3: Tách tự cấu hình, thêm `DeadLetterMetrics`, bật shovel**

Factory lấy `ObjectProvider<SimpleRabbitListenerContainerFactoryConfigurer>`; không có (kiểu `direct`) thì ném lỗi trên, đọc giá trị kiểu từ `RabbitProperties.getListener().getType()`. `DeadLetterMetrics` nhận `ObjectProvider<Declarables>` và `AmqpAdmin`. `infra/rabbitmq/enabled_plugins` chứa đúng một dòng `[rabbitmq_management,rabbitmq_shovel,rabbitmq_shovel_management].`, gắn chỉ đọc vào `/etc/rabbitmq/enabled_plugins` của dịch vụ `rabbitmq`.

- [ ] **Step 4: Chạy để thấy đạt, rồi kiểm toàn kho và plugin**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='ListenerContainerAutoConfigurationTest,DeadLetterMetricsIntegrationTest,DeadLetterIntegrationTest'`
Expected: PASS, 5 test.
Run: `./mvnw -q verify`
Expected: BUILD SUCCESS.
Run: `docker compose -f infra/docker-compose.infra.yml up -d --wait rabbitmq && docker compose -f infra/docker-compose.infra.yml exec rabbitmq rabbitmq-plugins list -e`
Expected: danh sách có `rabbitmq_shovel` và `rabbitmq_shovel_management`; trang quản trị của một hàng đợi có mục "Move messages".

- [ ] **Step 5: Commit**

```bash
git add libs/common infra docs
git commit -m "feat(common): tách điều kiện bật bên nhận, số đo hàng đợi lỗi, bật shovel"
```

---

### Task 2: Tiến trình đẩy: `mandatory`, đếm lần thử, bộ lập lịch riêng

Q-45 mục 3 và 4. Hiện tin không có hàng đợi nào nhận bị RabbitMQ bỏ lặng lẽ; một dòng luôn lỗi chỉ lộ qua tuổi dòng chờ; tiến trình đẩy dùng chung một luồng với mọi việc định kỳ.

**Files:**
- Create: `libs/common/src/main/resources/db/common/V0_3__outbox_attempts.sql`
- Modify: `libs/common/src/main/java/vn/bmy/common/outbox/OutboxRelay.java`, `OutboxAutoConfiguration.java`
- Modify: `libs/common/src/test/java/vn/bmy/common/outbox/OutboxIntegrationTest.java` (dựng `OutboxRelay` theo chữ ký mới)
- Test: `libs/common/src/test/java/vn/bmy/common/outbox/OutboxRelayFailureIntegrationTest.java`, `OutboxRelayScheduleIntegrationTest.java`
- Docs: `docs/dich-vu/libs-common.md` (bảng `outbox_event` thêm hai cột; mục "Không bảo đảm" bỏ câu "không bật `mandatory`"; số đo mới; bộ lập lịch), nhật ký.

**Interfaces:**
- Consumes: bảng `outbox_event`, `TestQueue`, `IntegrationTestBase`.
- Produces:
  - Cột mới của `outbox_event`: `attempts int not null default 0`, `last_error text null`.
  - `OutboxRelay(JdbcTemplate jdbcTemplate, RabbitTemplate rabbitTemplate, TransactionTemplate transactionTemplate, MeterRegistry meterRegistry)`. Hàm dựng đòi `ConnectionFactory` của template có publisher confirm **và** publisher returns (ném `IllegalStateException` nêu `spring.rabbitmq.publisher-returns=true` nếu thiếu), rồi đặt `rabbitTemplate.setMandatory(true)`. `relayOnce(): int` giữ nghĩa cũ.
  - Mỗi lần gửi một dòng thất bại (lỗi gửi, bị từ chối, hết giờ xác nhận): trong cùng giao dịch của lượt, `attempts = attempts + 1`, `last_error = <lý do, tối đa 1000 ký tự>`; log mức `ERROR` có `eventId`, routing key, `attempts` mới; dừng lượt như cũ (không bỏ qua dòng lỗi).
  - Tin bị trả về (`CorrelationData.getReturned() != null` sau khi có xác nhận): log `WARN` "không có hàng đợi nào nhận sự kiện {eventId} ({routingKey})", tăng counter `bmy.outbox.returned` thẻ `routing_key`, **vẫn ghi `sent_at`** (người viết kế hoạch chọn: không có ai nghe là trạng thái hợp lệ, dịch vụ ra đời sau nạp bằng phát lại toàn bộ; nếu không ghi `sent_at` thì dòng chặn mọi dòng sau mãi mãi).
  - Gauge `bmy.outbox.max.attempts`: `max(attempts)` của dòng chưa gửi, 0 khi không có.
  - `OutboxAutoConfiguration`: `BeanPostProcessor` bật thêm `setPublisherReturns(true)` trên `CachingConnectionFactory` khi dịch vụ chưa bật; bean `OutboxRelay` dùng một `RabbitTemplate` **riêng** dựng từ `ConnectionFactory` (không đổi `RabbitTemplate` dùng chung của Boot). Lịch đẩy chạy trên `ThreadPoolTaskScheduler` riêng một luồng, tiền tố tên luồng `bmy-outbox-relay-`, không phải bean `TaskScheduler` (để không thay bộ lập lịch mặc định của Boot).

- [ ] **Step 1: Viết test thất bại**

```java
class OutboxRelayFailureIntegrationTest extends IntegrationTestBase {
    @Autowired OutboxRelay relay;  @Autowired OutboxPublisher publisher;  @Autowired TransactionTemplate tx;
    @Autowired JdbcTemplate jdbc;  @Autowired AmqpAdmin amqpAdmin;  @Autowired TestQueue queue;
    @Autowired MeterRegistry registry;

    @Test void failedSendCountsAttemptsAndKeepsOrder() {
        // relayToDeadBroker dựng như OutboxIntegrationTest: CachingConnectionFactory tới cổng không ai nghe,
        // bật confirm CORRELATED và publisher returns.
        UUID first = tx.execute(s -> publisher.publish("test.a.v1", 1, UUID.randomUUID(), 0, Map.of("n", 1)));
        UUID second = tx.execute(s -> publisher.publish("test.a.v1", 1, UUID.randomUUID(), 0, Map.of("n", 2)));
        relayToDeadBroker.relayOnce();
        relayToDeadBroker.relayOnce();
        assertThat(jdbc.queryForObject("select attempts from outbox_event where id = ?", Integer.class, first)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select last_error from outbox_event where id = ?", String.class, first)).isNotBlank();
        assertThat(jdbc.queryForObject("select attempts from outbox_event where id = ?", Integer.class, second)).isZero();
        assertThat(registry.get("bmy.outbox.max.attempts").gauge().value()).isEqualTo(2.0);
        assertThat(relay.relayOnce()).isEqualTo(2);           // broker thật: cả hai đi, đúng thứ tự
        assertThat(queue.receive(Duration.ofSeconds(5)).messageId()).isEqualTo(first.toString());
        assertThat(queue.receive(Duration.ofSeconds(5)).messageId()).isEqualTo(second.toString());
        assertThat(registry.get("bmy.outbox.max.attempts").gauge().value()).isZero();
    }

    @Test void unroutableEventIsLoggedCountedAndMarkedSent() {
        // Gỡ liên kết "#" của TestQueue (khôi phục trong finally); test.copy chỉ nhận test.#, nên khóa dưới không ai nhận.
        UUID id = tx.execute(s -> publisher.publish("khong.ai.nghe.v1", 1, UUID.randomUUID(), 0, Map.of()));
        double before = returnedCount("khong.ai.nghe.v1");
        assertThat(relay.relayOnce()).isEqualTo(1);
        assertThat(jdbc.queryForObject("select sent_at is not null from outbox_event where id = ?", Boolean.class, id)).isTrue();
        assertThat(returnedCount("khong.ai.nghe.v1")).isEqualTo(before + 1);
    }
}
```

```java
// Bật lịch đẩy cho lớp này: @DynamicPropertySource đặt bmy.outbox.relay-enabled=true (xem Step 4).
// Cấu hình test lồng thêm một @Scheduled(fixedDelay = 60_000) ngủ 30 giây: chiếm luồng duy nhất của bộ lập lịch mặc định.
class OutboxRelayScheduleIntegrationTest extends IntegrationTestBase {
    @Test void relayRunsWhileDefaultSchedulerIsBusy() {
        await().atMost(Duration.ofSeconds(5)).until(blocker::started);
        UUID id = tx.execute(s -> publisher.publish("test.lich.v1", 1, UUID.randomUUID(), 0, Map.of()));
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg).isNotNull();
        assertThat(msg.messageId()).isEqualTo(id.toString());
    }
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='OutboxRelayFailureIntegrationTest,OutboxRelayScheduleIntegrationTest'`
Expected: FAIL (lỗi biên dịch ở chữ ký `OutboxRelay`, cột `attempts` chưa có).

- [ ] **Step 3: Viết migration, sửa `OutboxRelay` và tự cấu hình**

`SELECT_PENDING` thêm `attempts`. Đọc lý do trả về từ `correlation.getReturned()` sau `getFuture().get(...)` (Spring AMQP gắn tin trả về vào `CorrelationData` trước khi hoàn thành xác nhận). Lịch đẩy: `scheduler.scheduleWithFixedDelay(task, relayInterval)` khi ngữ cảnh sẵn sàng; tắt scheduler khi ngữ cảnh đóng.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='Outbox*'`
Expected: PASS (`OutboxIntegrationTest` 5, hai lớp mới 3, `OutboxCleanupIntegrationTest` 1). Nếu `relayRunsWhileDefaultSchedulerIsBusy` không nhận tin vì giá trị `false` của `IntegrationTestBase` thắng `@DynamicPropertySource` của lớp con: chuyển `bmy.outbox.relay-enabled=false` của `IntegrationTestBase` vào `@SpringBootTest(properties = ...)` (như hai thuộc tính bảo mật) và ghi vào nhật ký.
Run: `./mvnw -q verify`
Expected: BUILD SUCCESS.

- [ ] **Step 5: Commit**

```bash
git add libs/common docs
git commit -m "feat(common): tiến trình đẩy bật mandatory, đếm lần thử, bộ lập lịch riêng"
```

---

### Task 3: Định dạng lỗi: xung đột ghi và đường `/error`

Q-45 mục 5 và nửa sau mục 6.

**Files:**
- Create: `libs/common/src/main/java/vn/bmy/common/error/ConcurrencyHandler.java`, `JpaOptimisticLockHandler.java`, `ProblemErrorController.java`
- Modify: `libs/common/src/main/java/vn/bmy/common/error/Problems.java`, `ProblemAutoConfiguration.java`
- Modify: `libs/common/src/main/java/vn/bmy/common/security/SecurityAutoConfiguration.java` (cho phép lượt chuyển `ERROR`)
- Modify: `libs/common/src/test/java/vn/bmy/common/TestApplication.java` (đường thử)
- Delete: `services/property-service/src/main/java/vn/bmy/property/exception/ConcurrencyHandler.java`
- Test: `libs/common/src/test/java/vn/bmy/common/error/ConcurrencyHandlerIntegrationTest.java`, `ErrorPathIntegrationTest.java`; hồi quy: `services/property-service/src/test/java/vn/bmy/property/service/OwnerConcurrencyTest.java`
- Docs: `docs/dich-vu/libs-common.md` (mã `CONCURRENT_UPDATE` thành mã của thư viện; mục "Đường /error"), `docs/dich-vu/property-service.md` (bỏ đoạn "Handler riêng"), nhật ký.

**Interfaces:**
- Produces:
  - `Problems.CONCURRENT_UPDATE = "CONCURRENT_UPDATE"`, `Problems.concurrentUpdate(): ProblemDetail` (409, "Dữ liệu vừa được người khác sửa. Vui lòng tải lại rồi thử lại.").
  - `ConcurrencyHandler` (`@RestControllerAdvice`, `@Order(Ordered.HIGHEST_PRECEDENCE)`): `OptimisticLockingFailureException` → 409 `CONCURRENT_UPDATE`, `instance` = đường dẫn.
  - `JpaOptimisticLockHandler` (cùng thứ tự): `jakarta.persistence.OptimisticLockException` → cùng kết quả. Chỉ đăng ký khi có lớp đó (`@ConditionalOnClass(name = "jakarta.persistence.OptimisticLockException")`), vì JPA là phụ thuộc `optional` của thư viện.
  - `ProblemErrorController implements ErrorController`, ánh xạ `${server.error.path:/error}`: đọc `jakarta.servlet.error.status_code` và `jakarta.servlet.error.request_uri`, trả problem+json với `code = Problems.codeFor(status)`, `detail` tiếng Việt chung, `instance` = đường dẫn gốc. Spring Boot lùi `BasicErrorController` khi đã có bean `ErrorController`.
  - Chuỗi lọc bảo mật: `dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()` đứng đầu (lượt chuyển lỗi không bị đòi đăng nhập lần nữa).

- [ ] **Step 1: Viết test thất bại**

```java
@AutoConfigureMockMvc
class ConcurrencyHandlerIntegrationTest extends IntegrationTestBase {
    // TestApplication.TestEndpoints thêm GET /v1/stale (ném OptimisticLockingFailureException)
    // và GET /v1/stale-jpa (ném jakarta.persistence.OptimisticLockException).
    @Test void springOptimisticLockIs409() throws Exception {
        mvc.perform(get("/v1/stale").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isConflict())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"))
           .andExpect(jsonPath("$.detail").value("Dữ liệu vừa được người khác sửa. Vui lòng tải lại rồi thử lại."))
           .andExpect(jsonPath("$.instance").value("/v1/stale"));
    }
    @Test void jpaOptimisticLockIs409() throws Exception { /* /v1/stale-jpa, cùng khẳng định code */ }
}
```

```java
// Máy chủ thật (cần lượt chuyển /error của Tomcat; MockMvc không chuyển).
// Lớp con khai lại @SpringBootTest nên phải chép hai thuộc tính bảo mật của IntegrationTestBase.
@SpringBootTest(webEnvironment = RANDOM_PORT, properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=http://keycloak.invalid/realms/bmy",
        "spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://keycloak.invalid/realms/bmy/protocol/openid-connect/certs"})
class ErrorPathIntegrationTest extends IntegrationTestBase {
    // TestApplication thêm GET /public/send-error?status=N: gọi response.sendError(N).
    // http: java.net.http.HttpClient tới http://localhost:<@LocalServerPort>, thân đọc dạng String UTF-8.
    @Test void sendErrorBecomesProblemJson() {
        var r = http.get("/public/send-error?status=418");
        assertThat(r.statusCode()).isEqualTo(418);
        assertThat(r.headers().firstValue("Content-Type")).hasValueSatisfying(v -> assertThat(v).startsWith("application/problem+json"));
        JsonNode body = EventJson.mapper().readTree(r.body());
        assertThat(body.get("code").asText()).isEqualTo("HTTP_418");
        assertThat(body.get("instance").asText()).isEqualTo("/public/send-error");
    }
    @Test void serviceUnavailableViaErrorPathHasCode() { /* status=503 → code SERVICE_UNAVAILABLE, detail tiếng Việt */ }
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='ConcurrencyHandlerIntegrationTest,ErrorPathIntegrationTest'`
Expected: FAIL (lỗi biên dịch hoặc 500 và thân JSON mặc định của Spring Boot).

- [ ] **Step 3: Viết hai handler, `ProblemErrorController`, xóa handler của property-service**

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='ConcurrencyHandlerIntegrationTest,ErrorPathIntegrationTest,ProblemHandlerIntegrationTest,SecurityIntegrationTest'`
Expected: PASS.
Run: `./mvnw -q -pl services/property-service -am verify`
Expected: PASS, gồm `OwnerConcurrencyTest` (409 `CONCURRENT_UPDATE` nay do thư viện trả).

- [ ] **Step 5: Commit**

```bash
git add libs/common services/property-service docs
git commit -m "feat(common): 409 CONCURRENT_UPDATE dùng chung, lỗi qua /error theo problem+json"
```

---

### Task 4: Bảo mật: chặn mặc định theo vai trò, 503 khi không tới được Keycloak

Q-40 và nửa đầu Q-45 mục 6.

**Files:**
- Modify: `libs/common/src/main/java/vn/bmy/common/security/SecurityAutoConfiguration.java`, `libs/common/src/main/java/vn/bmy/common/error/Problems.java`
- Create: `libs/common/src/main/java/vn/bmy/common/security/BmyAuthorizationRules.java`
- Create (test): `libs/common/src/test/java/vn/bmy/common/security/SignedTestTokens.java` (tách khóa RSA thử, máy chủ JWK và hàm ký mã từ `RealTokenIntegrationTest`; `RealTokenIntegrationTest` dùng lại)
- Modify: `libs/common/src/test/java/vn/bmy/common/TestApplication.java` (`GET /v1/owner-view/ping` và một bean `BmyAuthorizationRules` mở nó cho `OWNER_VIEWER`)
- Test: `libs/common/src/test/java/vn/bmy/common/security/SecurityIntegrationTest.java` (thêm), `AuthUnavailableIntegrationTest.java`
- Docs: `docs/dich-vu/libs-common.md` (mục "Bảo vệ một đường dẫn": mặc định mới, cách mở đường cho vai trò khác; mã `AUTH_UNAVAILABLE`), `CLAUDE.md` (bỏ điểm còn mở "chặn mặc định", giữ "chưa kiểm `aud`"), nhật ký.

**Interfaces:**
- Produces:
  - Thứ tự luật của `bmySecurityFilterChain`: lượt chuyển `ERROR` → cho qua; `/actuator/health/**`, `/public/**` → cho qua; luật của mọi bean `BmyAuthorizationRules` (theo `@Order`); `/v1/**` → `hasAnyRole("ADMIN", "STAFF")`; còn lại → đã đăng nhập.
  - `@FunctionalInterface public interface BmyAuthorizationRules { void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry requests); }` — cách duy nhất để mở một đường `/v1/**` cho `OWNER_VIEWER` hay `TENANT` (người viết kế hoạch chọn: một bean trong dịch vụ, để mỗi đường mở ra nằm ở một chỗ đọc được).
  - `Problems.AUTH_UNAVAILABLE = "AUTH_UNAVAILABLE"`, `Problems.authUnavailable()`: 503, "Không kiểm tra được đăng nhập lúc này. Vui lòng thử lại sau."
  - `BearerTokenAuthenticationFilter` được gắn `AuthenticationFailureHandler` (qua `withObjectPostProcessor`): `AuthenticationServiceException` → 503 `AUTH_UNAVAILABLE` (log `WARN` có nguyên nhân); lỗi xác thực khác → entry point 401 như cũ.

- [ ] **Step 1: Viết test thất bại**

```java
// SecurityIntegrationTest: thêm
@Test void ownerViewerIs403OnV1() throws Exception {
    mvc.perform(get("/v1/ping").with(TestJwt.withRoles("OWNER_VIEWER")))
       .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
}
@Test void tenantIs403OnV1()                    // withRoles("TENANT") → 403 FORBIDDEN
@Test void tokenWithoutRolesIs403OnV1()         // withRoles() → 403 FORBIDDEN
@Test void explicitlyOpenedPathAllowsOwnerViewer() // GET /v1/owner-view/ping: OWNER_VIEWER 200; STAFF 403 (luật mở chỉ cho OWNER_VIEWER)
@Test void publicAndHealthStayOpen()            // /public/hello và /actuator/health không mã → 200
```

```java
class AuthUnavailableIntegrationTest extends IntegrationTestBase {
    // jwk-set-uri trỏ tới http://127.0.0.1:<cổng vừa mở rồi đóng>/certs (@DynamicPropertySource).
    @Test void unreachableKeycloakIs503ProblemJson() throws Exception {
        mvc.perform(get("/v1/ping").header("Authorization", "Bearer " + SignedTestTokens.token(List.of("ADMIN"))))
           .andExpect(status().isServiceUnavailable())
           .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
           .andExpect(jsonPath("$.code").value("AUTH_UNAVAILABLE"))
           .andExpect(jsonPath("$.instance").value("/v1/ping"));
    }
    @Test void missingTokenIsStill401()  // không mã → 401 UNAUTHENTICATED (không gọi Keycloak)
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='SecurityIntegrationTest,AuthUnavailableIntegrationTest'`
Expected: FAIL: `ownerViewerIs403OnV1` nhận 200; `unreachableKeycloakIs503ProblemJson` nhận 500.

- [ ] **Step 3: Sửa chuỗi lọc, thêm `BmyAuthorizationRules`, `SignedTestTokens`**

Rà mọi test của `libs/common` và property-service đang gọi `/v1/**` với mã không có `ADMIN`/`STAFF`; sửa và ghi tên test đã sửa vào nhật ký.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl libs/common -am verify`
Expected: PASS toàn bộ test của thư viện (kể cả `RealTokenIntegrationTest` 7).
Run: `./mvnw -q verify`
Expected: BUILD SUCCESS.

- [ ] **Step 5: Commit**

```bash
git add libs/common services docs CLAUDE.md
git commit -m "feat(common): /v1/** chỉ cho ADMIN, STAFF; 503 AUTH_UNAVAILABLE khi không tới được Keycloak"
```

---

### Task 5: Gateway chỉ chuyển đường có phiên bản

Q-45 mục 8. Hiện `/api/property/actuator/...` cũng tới được dịch vụ.

**Files:**
- Modify: `services/gateway/src/main/java/vn/bmy/gateway/config/RouteConfig.java`
- Test: `services/gateway/src/test/java/vn/bmy/gateway/GatewayRoutingTest.java`
- Docs: `docs/dich-vu/gateway.md` (bảng định tuyến), nhật ký.

**Interfaces:**
- Produces: route `<tên>-api` khớp `/api/<tên>/{version:v[0-9]+}/**`, vẫn `stripPrefix(2)`. Route `<tên>-public` giữ nguyên `/public/<tên>/**`. Đường khác dưới `/api/<tên>/` → 404 `ROUTE_NOT_FOUND` (đã có token hợp lệ) hoặc 401 (không có).

- [ ] **Step 1: Viết test thất bại**

```java
@Test void actuatorBehindApiPrefixIsNotRouted() {
    client.get().uri("/api/property/actuator/health").headers(h -> h.setBearerAuth(validToken()))
          .exchange().expectStatus().isNotFound()
          .expectBody().jsonPath("$.code").isEqualTo("ROUTE_NOT_FOUND");
    backend.verify(0, anyRequestedFor(anyUrl()));
}
@Test void pathWithoutVersionIsNotRouted()   // /api/property/owners → 404 ROUTE_NOT_FOUND, backend không bị gọi
@Test void nonNumericVersionIsNotRouted()    // /api/property/vx/owners → 404 ROUTE_NOT_FOUND
@Test void otherVersionIsRouted()            // /api/property/v2/owners → backend nhận GET /v2/owners
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl services/gateway verify -Dtest=GatewayRoutingTest`
Expected: FAIL: ba test đầu nhận 200 (backend WireMock trả 200 mọi đường).

- [ ] **Step 3: Đổi mẫu đường của route `-api`**

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl services/gateway verify`
Expected: PASS, toàn bộ test của gateway (các test cũ dùng `/api/property/v1/...` không đổi).

- [ ] **Step 5: Commit**

```bash
git add services/gateway docs
git commit -m "fix(gateway): chỉ chuyển /api/<dịch vụ>/v<số>/**"
```

---

### Task 6: Lưu tệp qua giao thức S3 (`FileStorage`)

Q-42, Q-43; spec 6.4, 6.8, mục 9.

**Files:**
- Modify: `pom.xml` (thuộc tính `aws-sdk.version`, nhập BOM `software.amazon.awssdk:bom`), `libs/common/pom.xml` (`software.amazon.awssdk:s3` **optional**, loại `netty-nio-client`; test: `org.testcontainers:testcontainers`)
- Create: `libs/common/src/main/java/vn/bmy/common/files/FileStorage.java`, `S3FileStorage.java`, `FilesProperties.java`, `UploadPolicy.java`, `PresignedUpload.java`, `StoredFile.java`, `FileStorageAutoConfiguration.java`
- Modify: `AutoConfiguration.imports`, `README.md` (mục "Phiên bản": AWS SDK, ngày tra)
- Test: `libs/common/src/test/java/vn/bmy/common/files/S3FileStorageIntegrationTest.java`, `UploadPolicyTest.java`, `FileStorageAutoConfigurationTest.java`
- Docs: `docs/dich-vu/libs-common.md` (mục mới "Lưu tệp"), `CLAUDE.md` (điểm còn mở về kho tệp: máy phát triển và CI dùng `pgsty/minio` theo Q-42; kho của máy chủ thật để kế hoạch triển khai), nhật ký.

**Interfaces:**
- Produces (gói `vn.bmy.common.files`):

```java
public interface FileStorage {
    /** Khóa mới "<prefix>/<kind>/<uuid>"; không chứa tên người hay số giấy tờ. */
    String newKey(String kind);
    /** Ký đường PUT có kèm Content-Type và Content-Length, hạn bmy.files.upload-ttl. */
    PresignedUpload presignUpload(String key, String contentType, long sizeBytes);
    /** Ký đường GET, hạn bmy.files.download-ttl. */
    URI presignDownload(String key);
    /** Kích thước và kiểu của tệp trên kho; rỗng khi không có. */
    Optional<StoredFile> stat(String key);
    /** Xóa; không có tệp cũng không lỗi. */
    void delete(String key);
}
public record PresignedUpload(String key, URI url, Map<String, String> headers, Instant expiresAt) {}
public record StoredFile(String key, long sizeBytes, String contentType) {}
public final class UploadPolicy {
    public UploadPolicy(Map<String, FilesProperties.KindLimit> kinds) { ... }
    /** Ném DomainException 400 với code FILE_KIND_UNKNOWN, FILE_TYPE_NOT_ALLOWED, FILE_TOO_LARGE hoặc FILE_SIZE_INVALID. */
    public void check(String kind, String contentType, long sizeBytes);
}
@ConfigurationProperties("bmy.files")
public record FilesProperties(String endpoint, String publicEndpoint, @DefaultValue("us-east-1") String region,
        @DefaultValue("bmy-files") String bucket, String accessKey, String secretKey, String prefix,
        @DefaultValue("15m") Duration uploadTtl, @DefaultValue("10m") Duration downloadTtl,
        Map<String, KindLimit> kinds) {
    public record KindLimit(List<String> contentTypes, DataSize maxSize) {}
}
```

  - `S3FileStorage(FilesProperties properties)`: `S3Client` và `S3Presigner` path-style; client nối `endpoint`, presigner ký theo `publicEndpoint` (mặc định = `endpoint`). Người viết kế hoạch chọn thêm `publicEndpoint`: chữ ký S3 gồm tên máy, mà trong Docker dịch vụ nói với `minio:9000` còn trình duyệt tải lên `localhost:9000`.
  - `FileStorageAutoConfiguration`: chỉ bật khi có lớp `S3Client` và thuộc tính `bmy.files.endpoint`; thiếu `access-key`, `secret-key` hay `prefix` thì không khởi động, lỗi nêu tên thuộc tính. Bean `FileStorage`, `UploadPolicy`.
  - So kiểu tệp không phân biệt hoa thường. Thông điệp lỗi tiếng Việt nêu giới hạn, ví dụ "Tệp quá lớn: tối đa 10 MB".
  - Giới hạn theo Q-43 là cấu hình của dịch vụ (leasing khai ở 2b): ảnh `image/jpeg, image/png, image/heic` tối đa `10MB`; tệp hợp đồng `application/pdf, application/vnd.openxmlformats-officedocument.wordprocessingml.document` tối đa `20MB`.

- [ ] **Step 1: Viết test thất bại**

```java
class UploadPolicyTest {
    // kinds: "id-photo" → [image/jpeg, image/png, image/heic], 10MB; "contract-file" → [application/pdf, ...docx], 20MB
    @Test void jpegAtExactLimitIsAccepted()        // check("id-photo", "image/jpeg", 10 * 1024 * 1024) không ném
    @Test void oneByteOverLimitIsTooLarge()         // 10 MiB + 1 → DomainException code FILE_TOO_LARGE, status 400, message chứa "10 MB"
    @Test void gifIsNotAllowed()                    // "image/gif" → FILE_TYPE_NOT_ALLOWED
    @Test void contentTypeIsCaseInsensitive()       // "IMAGE/JPEG" được nhận
    @Test void unknownKindIsRejected()              // "selfie" → FILE_KIND_UNKNOWN
    @Test void zeroOrNegativeSizeIsInvalid()        // 0 và -1 → FILE_SIZE_INVALID
    @Test void pdfOf20MbIsAcceptedAsContractFile()  // "contract-file", "application/pdf", 20 MiB
}
```

```java
class S3FileStorageIntegrationTest {
    // Container tĩnh GenericContainer("pgsty/minio@sha256:b6bf...2372"), lệnh "server /data", cổng 9000,
    // chờ HTTP /minio/health/live; tạo bucket "bmy-files" bằng S3Client trong @BeforeAll.
    // storage = new S3FileStorage(props(prefix "test", uploadTtl 15m, downloadTtl 10m)).
    @Test void uploadThroughPresignedUrlThenStatAndDownload() throws Exception {
        String key = storage.newKey("id-photo");
        assertThat(key).matches("test/id-photo/[0-9a-f-]{36}");
        byte[] data = randomBytes(1024);
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", data.length);
        assertThat(put(up, "image/jpeg", data).statusCode()).isEqualTo(200);
        assertThat(storage.stat(key)).contains(new StoredFile(key, 1024, "image/jpeg"));
        assertThat(get(storage.presignDownload(key)).body()).isEqualTo(data);
    }
    @Test void uploadWithOtherSizeIsRejectedByStore() // ký 1024, gửi 1000 byte → 403; stat(key) rỗng
    @Test void uploadWithOtherContentTypeIsRejectedByStore() // ký image/jpeg, gửi Content-Type image/png → 403; stat rỗng
    @Test void expiredUploadUrlIsRejected()          // storage với uploadTtl 1s; chờ 2s rồi PUT → 403
    @Test void expiresAtMatchesTtl()                 // up.expiresAt() trong khoảng now+15m ± 5s
    @Test void deleteRemovesFileAndMissingDeleteIsQuiet() // delete → stat rỗng; delete lần hai không ném
    @Test void presignedUrlUsesPublicEndpoint()      // endpoint http://localhost:<p>, publicEndpoint http://127.0.0.1:<p>:
                                                     // url bắt đầu bằng publicEndpoint và PUT qua nó thành công
}
```

```java
class FileStorageAutoConfigurationTest {  // ApplicationContextRunner, không container
    @Test void noEndpointMeansNoBean()               // doesNotHaveBean(FileStorage.class)
    @Test void fullConfigCreatesStorageAndPolicy()   // hasSingleBean(FileStorage.class), hasSingleBean(UploadPolicy.class)
    @Test void missingAccessKeyFailsWithPropertyName() // startup failure message chứa "bmy.files.access-key"
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='UploadPolicyTest,S3FileStorageIntegrationTest,FileStorageAutoConfigurationTest'`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Thêm phụ thuộc, viết gói `files`**

`presignUpload` dựng `PutObjectRequest` có `contentType` và `contentLength`, ký bằng `S3Presigner.presignPutObject`; `headers` của kết quả là `signedHeaders` trừ `host` (giao diện phải gửi đúng các tiêu đề này). Nếu bản SDK không ký `content-length`, `uploadWithOtherSizeIsRejectedByStore` đỏ: khi đó thêm tiêu đề vào danh sách ký (ví dụ `overrideConfiguration` của yêu cầu) chứ không nới test.

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl libs/common -am verify -Dtest='UploadPolicyTest,S3FileStorageIntegrationTest,FileStorageAutoConfigurationTest'`
Expected: PASS, 17 test.
Run: `./mvnw -q verify`
Expected: BUILD SUCCESS; property-service không có `bmy.files.endpoint` nên không có bean `FileStorage` và không kéo AWS SDK (phụ thuộc `optional`).

- [ ] **Step 5: Commit**

```bash
git add pom.xml libs/common README.md CLAUDE.md docs
git commit -m "feat(common): FileStorage qua giao thức S3, đường ký có hạn và giới hạn tệp"
```

---

### Task 7: property-service: dùng lại chủ nhà, cơ sở, phòng

Q-46. Đây là đổi quy tắc nghiệp vụ, nên sửa bản thiết kế (7.1, câu "Không có đường bật lại") và tệp nghiệp vụ của Tài sản trong `docs/nghiep-vu/` trước.

**Files:**
- Modify: `services/property-service/src/main/java/vn/bmy/property/entity/Owner.java`, `Property.java`, `Unit.java` (thêm `reactivate()`)
- Modify: `services/property-service/src/main/java/vn/bmy/property/service/OwnerService.java`, `PropertyService.java`, `UnitService.java`
- Modify: `services/property-service/src/main/java/vn/bmy/property/controller/OwnerController.java`, `PropertyController.java`, `UnitController.java`
- Test: `services/property-service/src/test/java/vn/bmy/property/controller/ReactivateApiTest.java`, `services/property-service/src/test/java/vn/bmy/property/service/UnitReactivateRaceTest.java`
- Docs: `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md` (7.1), tệp Tài sản tương ứng trong `docs/nghiep-vu/` (nếu không có tệp riêng thì ghi vào `docs/nghiep-vu/README.md`, điểm còn mở về "dùng lại"), `docs/dich-vu/property-service.md` (ba API, mã `PARENT_INACTIVE`), `CLAUDE.md` (bỏ điểm còn mở "dùng lại"), nhật ký.

**Interfaces:**
- Consumes: `OwnerRepository.findLockedById`, `findSharedById`; `PropertyRepository.findLockedById`, `findSharedById`; `UnitService.translate` (đổi lỗi chỉ mục `unit_villa_single_active_uq` thành `VILLA_ALREADY_HAS_UNIT`); `OutboxPublisher.publish`.
- Produces:
  - `POST /v1/owners/{id}/reactivate`, `POST /v1/properties/{id}/reactivate`, `POST /v1/units/{id}/reactivate`, chỉ `ADMIN`; 200 với `OwnerResponse`, `PropertyResponse`, `UnitResponse`.
  - `OwnerService.reactivate(UUID id): Owner`, `PropertyService.reactivate(UUID id): Property`, `UnitService.reactivate(UUID id): UnitResponse`.
  - Đang dùng rồi: 200, không ghi, không sự kiện, phiên bản giữ nguyên. Có thay đổi: `active=true`, phiên bản +1, phát `…Upserted` như mọi lần sửa (`UnitUpserted` mang `ownerId` của cơ sở).
  - Cơ sở: khóa dòng cơ sở `for update`, khóa chủ nhà `for share`; chủ nhà đã ngừng → 409 `PARENT_INACTIVE` "Chủ nhà của cơ sở đang ngừng dùng". Phòng: khóa cơ sở `for share`; cơ sở đã ngừng → 409 `PARENT_INACTIVE` "Cơ sở của phòng đang ngừng dùng"; villa đã có đơn vị khác đang dùng → 409 `VILLA_ALREADY_HAS_UNIT` (chỉ mục duy nhất, nhận diện bằng tên ràng buộc). Không dùng lại dây chuyền: dùng lại cơ sở không bật lại phòng của nó.
  - Mã mới dùng `PARENT_INACTIVE` theo Q-46, dù tạo cơ sở và tạo phòng hiện trả `OWNER_INACTIVE`, `PROPERTY_INACTIVE` (không đổi mã cũ).

- [ ] **Step 1: Sửa bản thiết kế và tài liệu nghiệp vụ, rồi viết test thất bại**

```java
@AutoConfigureMockMvc
class ReactivateApiTest extends IntegrationTestBase {
    @Test void reactivateOwnerPublishesActiveTrueAndBumpsVersion() throws Exception {
        // tạo chủ (v0), ngừng (v1), drain(); POST /v1/owners/{id}/reactivate (ADMIN) → 200, $.active = true
        // đúng 1 tin property.owner.upserted.v1: payload.active = true, aggregateVersion = 2
    }
    @Test void reactivateActiveOwnerIs200WithoutEvent()          // phiên bản trong DB vẫn 0, drain() rỗng
    @Test void reactivatePropertyUnderInactiveOwnerIs409()       // code PARENT_INACTIVE; cơ sở vẫn active=false; không sự kiện
    @Test void reactivatePropertyPublishesAndDoesNotCascade()     // cơ sở có 1 phòng đã ngừng: sau dùng lại cơ sở, phòng vẫn active=false;
                                                                  // đúng 1 tin property.property.upserted.v1, active=true
    @Test void reactivateUnitUnderInactivePropertyIs409()        // PARENT_INACTIVE
    @Test void reactivateUnitPublishesUnitUpsertedWithOwner()    // payload.active = true, payload.ownerId = chủ của cơ sở
    @Test void reactivateVillaUnitWhileAnotherIsActiveIs409()    // villa: đơn vị A ngừng, tạo B; dùng lại A → VILLA_ALREADY_HAS_UNIT; A vẫn ngừng
    @Test void staffCannotReactivate()                           // ba đường đều 403 FORBIDDEN
    @Test void unknownIdsAre404()                                // OWNER_NOT_FOUND, PROPERTY_NOT_FOUND, UNIT_NOT_FOUND
}
```

```java
class UnitReactivateRaceTest extends IntegrationTestBase {
    @Test void concurrentReactivationOfVillaUnitsLeavesOneActive() {
        // villa có 8 đơn vị đã ngừng (mã V1..V8); 8 luồng cùng xuất phát, mỗi luồng dùng lại một đơn vị
        // → đúng 1 lần 200, 7 lần 409 VILLA_ALREADY_HAS_UNIT, không có 500; DB: đúng 1 đơn vị active
    }
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl services/property-service -am verify -Dtest='ReactivateApiTest,UnitReactivateRaceTest'`
Expected: FAIL (404 hoặc 405: đường chưa có).

- [ ] **Step 3: Viết `reactivate()` ở thực thể, dịch vụ và bộ điều khiển**

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl services/property-service -am verify`
Expected: PASS, toàn bộ test của property-service.

- [ ] **Step 5: Commit**

```bash
git add services/property-service docs CLAUDE.md
git commit -m "feat(property): dùng lại chủ nhà, cơ sở, phòng đã ngừng"
```

---

### Task 8: Khung leasing-service

Module chạy được, đóng ảnh, nằm trong Compose, có route ở gateway; chưa nghe sự kiện.

**Files:**
- Modify: `pom.xml` (thêm module `services/leasing-service` sau `services/property-service`)
- Create: `services/leasing-service/pom.xml` (như property-service, bỏ `spring-boot-starter-data-jpa`, driver PostgreSQL phạm vi `runtime`; thêm `awaitility` phạm vi test)
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/LeasingServiceApplication.java`
- Create: `services/leasing-service/src/main/resources/application.yml`
- Create: `services/leasing-service/Dockerfile` (chép của property-service, đổi tên module, `EXPOSE 8102`)
- Create: `services/leasing-service/src/test/resources/application.properties` (`bmy.consumer.retry-initial=10ms`)
- Modify: `infra/docker-compose.yml` (khối `leasing-service`; gateway thêm `BMY_LEASING_URL: http://leasing-service:8102`)
- Modify: `.github/workflows/ci.yml` (vòng `images`: `property-service leasing-service gateway`)
- Modify: `README.md` (bảng cổng, tổng bộ nhớ), `docs/dich-vu/ha-tang.md`, `docs/dich-vu/ci.md` (tổng `mem_limit` 5 GB = 5 120 MiB: hạ tầng 3 584 + ba dịch vụ 1 536)
- Create: `docs/dich-vu/leasing-service.md` (chạy, cấu hình, test); nhật ký
- Test: `services/leasing-service/src/test/java/vn/bmy/leasing/ContextLoadsTest.java`

**Interfaces:**
- Consumes: `bmy-common` (+ jar `tests`), `IntegrationTestBase`.
- Produces: artifact `vn.bmy:leasing-service`; cổng **8102** (người viết kế hoạch chọn, kế 8101 của property-service); database `leasing_db`, tài khoản `leasing_db`, mật khẩu `LEASING_DB_PASSWORD` (đã có trong `init.sql` và `.env.example`); `spring.application.name=leasing-service`; chưa có JPA ở 2a (bản sao dùng `JdbcTemplate`; 2b thêm JPA khi có thực thể); cấu hình theo dõi và bảo mật như `property-service`; container `leasing-service` `mem_limit: 512m`, không mở cổng ra máy, healthcheck `/actuator/health`; ảnh `ghcr.io/<chủ kho>/bmy-leasing-service`.

- [ ] **Step 1: Viết test thất bại**

```java
class ContextLoadsTest extends IntegrationTestBase {
    @Test void contextLoads() { }
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl services/leasing-service -am verify`
Expected: FAIL: module không có trong POM cha.

- [ ] **Step 3: Viết POM, lớp ứng dụng, cấu hình, Dockerfile, Compose, CI, tài liệu**

- [ ] **Step 4: Chạy để thấy đạt, rồi dựng cả cụm**

Run: `./mvnw -q -pl services/leasing-service -am verify`
Expected: PASS, `ContextLoadsTest` 1.
Run:
```bash
docker compose -f infra/docker-compose.yml up -d --build --wait
TOKEN=...   # mã admin, xem ha-tang.md
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/leasing/v1/khong-co
bash infra/smoke.sh
```
Expected: mọi container `healthy`; `curl` trả 404 với `"code":"NOT_FOUND"` (do leasing-service trả, chứng tỏ route tới dịch vụ; gateway sẽ trả `ROUTE_NOT_FOUND` nếu chưa có route); `smoke.sh` in `OK`. Log của leasing-service trong container có `Started LeasingServiceApplication`, Flyway báo "No migrations found" cho lượt của dịch vụ.

- [ ] **Step 5: Commit**

```bash
git add pom.xml services/leasing-service infra .github README.md docs
git commit -m "feat(leasing): khung leasing-service, Compose, route gateway, đóng ảnh"
```

---

### Task 9: Bản sao chủ nhà và cơ sở

Hàng đợi đầu tiên của leasing-service và hai bản sao cha.

**Files:**
- Create: `services/leasing-service/src/main/resources/db/migration/V1__property_copies.sql` (cả bốn bảng bản sao, để Task 10 không cần migration mới)
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/config/MessagingConfig.java`
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/listener/PropertyCopyListener.java`
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/service/PropertyCopyService.java`
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/repository/OwnerCopyRepository.java`, `PropertyCopyRepository.java`
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/controller/PropertyCopyController.java`
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/dto/OwnerCopyResponse.java`, `PropertyCopyResponse.java`
- Create (test): `services/leasing-service/src/test/java/vn/bmy/leasing/EventSender.java`
- Test: `services/leasing-service/src/test/java/vn/bmy/leasing/listener/OwnerPropertyCopyTest.java`
- Docs: `docs/dich-vu/leasing-service.md` (bảng, hàng đợi, sự kiện nghe, API, mã lỗi), nhật ký.

**Interfaces:**
- Consumes: `ConsumerQueues.declare`, `IdempotentConsumer.runOnce`, `EventJson.mapper()`, `RoutingKeys.OWNER_UPSERTED`, `RoutingKeys.PROPERTY_UPSERTED`, `OwnerUpserted`, `PropertyUpserted`, `EventEnvelope`.
- Produces:
  - Bảng (không khóa ngoại giữa chúng; mỗi bảng một cột `version` cho đúng một loại sự kiện; bốn cột kiểm toán, người ghi `system`):
    - `owner_copy(id uuid pk, name text not null, kind text not null, active boolean not null, version bigint not null, …kiểm toán)`
    - `property_copy(id uuid pk, owner_id uuid not null, name text not null, kind text not null, address text, active boolean not null, version bigint not null, …)`, chỉ mục `property_copy_owner_idx(owner_id)`
    - `unit_copy(id uuid pk, property_id uuid not null, owner_id uuid not null, code text not null, name text not null, kind text not null, listed_rent_vnd bigint not null, active boolean not null, version bigint not null, …)`, chỉ mục `unit_copy_property_idx(property_id, code)`
    - `unit_items_copy(unit_id uuid pk, items jsonb not null, version bigint not null, …)`
  - `MessagingConfig.PROPERTY_COPY_QUEUE = "leasing.property-copy"`; bean `Declarables propertyCopyQueues()` = `ConsumerQueues.declare(PROPERTY_COPY_QUEUE, OWNER_UPSERTED, PROPERTY_UPSERTED)` (Task 10 thêm hai khóa). Người viết kế hoạch chọn một hàng đợi cho cả bốn loại: một luồng nhận, ít hàng đợi phải theo dõi; `libs-common.md` lấy ví dụ `leasing.unit-copy`, nhưng không bắt buộc mỗi loại một hàng đợi.
  - `PropertyCopyListener.onMessage(Message message)`: đọc phong bì, rẽ theo `type` của phong bì (không theo routing key của tin), gọi trong `IdempotentConsumer.runOnce(eventId, PROPERTY_COPY_QUEUE, ...)`. `type` lạ: log `WARN`, bỏ qua (không lỗi).
  - `PropertyCopyService.applyOwner(EventEnvelope<OwnerUpserted> event): boolean`, `applyProperty(EventEnvelope<PropertyUpserted> event): boolean` — `true` khi đã ghi.
  - `OwnerCopyRepository.upsert(OwnerUpserted owner, long version): boolean`, `findById(UUID id): Optional<OwnerCopyResponse>`; `PropertyCopyRepository.upsert(PropertyUpserted property, long version): boolean`, `findById(UUID id): Optional<PropertyCopyResponse>` (nối trái `owner_copy` lấy `ownerName`). Dùng `JdbcTemplate`.
  - Câu upsert: `insert … on conflict (id) do update set … where <bảng>.version <= excluded.version`; số dòng 0 nghĩa là sự kiện cũ hơn. Đúng nghĩa `VersionGuard.isStale` (nhỏ hơn thì bỏ, bằng thì ghi đè) nhưng nguyên tử trong một câu (người viết kế hoạch chọn thay cho đọc-rồi-ghi).
  - `GET /v1/owners/{id}` → `OwnerCopyResponse(UUID id, String name, String kind, boolean active)`; `GET /v1/properties/{id}` → `PropertyCopyResponse(UUID id, UUID ownerId, String ownerName, String name, String kind, String address, boolean active)`. `ADMIN`, `STAFF`. Không có bản sao: 404 `OWNER_NOT_FOUND` "Chưa có chủ nhà này trong dữ liệu Cho thuê", `PROPERTY_NOT_FOUND` "Chưa có cơ sở này trong dữ liệu Cho thuê".
  - Test hỗ trợ `EventSender` (bean test): `<T> EventEnvelope<T> envelope(String type, UUID aggregateId, long version, T payload)` (eventId mới, `occurredAt` = bây giờ); `void send(EventEnvelope<?> envelope)` gửi lên `bmy.events` với routing key = `type`, `messageId` = `eventId`, thân `EventJson.mapper()` UTF-8; `void sendRaw(String routingKey, String body)`.

- [ ] **Step 1: Viết test thất bại**

```java
@AutoConfigureMockMvc
class OwnerPropertyCopyTest extends IntegrationTestBase {
    @Autowired EventSender sender;  @Autowired MockMvc mvc;  @Autowired JdbcTemplate jdbc;
    // @BeforeEach xóa owner_copy, property_copy, unit_copy, unit_items_copy.

    @Test void ownerEventCreatesCopyWithVietnameseName() throws Exception {
        UUID id = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.OWNER_UPSERTED, id, 0, new OwnerUpserted(id, "Chủ nhà Ánh Dương", "SELF", true)));
        await().atMost(Duration.ofSeconds(10)).until(() -> exists("owner_copy", id));
        mvc.perform(get("/v1/owners/" + id).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.name").value("Chủ nhà Ánh Dương"))
           .andExpect(jsonPath("$.active").value(true));
    }
    @Test void newerOwnerVersionReplacesCopy()         // v0 "A" rồi v1 "B" → name B, version 1
    @Test void olderOwnerVersionIsIgnored()            // v1 "B" rồi v0 "A", rồi một sự kiện chốt (chủ khác) để biết hàng đợi đã chạy qua → name B, version 1
    @Test void sameVersionOverwrites()                 // v1 "B" rồi v1 "B2" (sự kiện khác, cùng số) → name B2
    @Test void propertyBeforeOwnerIsStoredAndJoinedLater() // PropertyUpserted trước: GET property 200, ownerName null; sau OwnerUpserted: ownerName có giá trị
    @Test void propertyAddressKeepsVietnamese()        // address "12 Đường Thử, Phường Bến Nghé" về nguyên vẹn
    @Test void unknownTypeIsIgnoredNotDeadLettered()   // sendRaw(OWNER_UPSERTED, phong bì có type "property.owner.renamed.v9"), rồi sự kiện chốt
                                                       // → owner_copy không có dòng của nó; leasing.property-copy.dlq rỗng
    @Test void missingCopyIs404()                      // GET /v1/owners/{lạ} → 404 OWNER_NOT_FOUND; /v1/properties/{lạ} → PROPERTY_NOT_FOUND
    @Test void ownerViewerCannotRead()                 // OWNER_VIEWER → 403 FORBIDDEN
}
```

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl services/leasing-service -am verify -Dtest=OwnerPropertyCopyTest`
Expected: FAIL, lỗi biên dịch.

- [ ] **Step 3: Viết migration, cấu hình hàng đợi, bên nhận, kho, dịch vụ, bộ điều khiển**

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl services/leasing-service -am verify`
Expected: PASS (`ContextLoadsTest` 1, `OwnerPropertyCopyTest` 9).

- [ ] **Step 5: Commit**

```bash
git add services/leasing-service docs
git commit -m "feat(leasing): bản sao chủ nhà và cơ sở từ sự kiện của Tài sản"
```

---

### Task 10: Bản sao phòng và đồ đạc, phiên bản theo từng loại sự kiện

**Files:**
- Modify: `services/leasing-service/src/main/java/vn/bmy/leasing/config/MessagingConfig.java` (thêm `UNIT_UPSERTED`, `UNIT_ITEMS_REPLACED`)
- Modify: `services/leasing-service/src/main/java/vn/bmy/leasing/listener/PropertyCopyListener.java`, `service/PropertyCopyService.java`, `controller/PropertyCopyController.java`
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/repository/UnitCopyRepository.java`, `UnitItemsCopyRepository.java`
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/dto/UnitCopyResponse.java`
- Test: `services/leasing-service/src/test/java/vn/bmy/leasing/listener/UnitCopyTest.java`
- Docs: `docs/dich-vu/leasing-service.md`, nhật ký.

**Interfaces:**
- Consumes: bảng `unit_copy`, `unit_items_copy` (Task 9); `EventSender`; `UnitUpserted`, `UnitItemsReplaced`.
- Produces:
  - `PropertyCopyService.applyUnit(EventEnvelope<UnitUpserted> event): boolean`, `applyUnitItems(EventEnvelope<UnitItemsReplaced> event): boolean`.
  - `UnitCopyRepository.upsert(UnitUpserted unit, long version): boolean`; `UnitItemsCopyRepository.upsert(UnitItemsReplaced items, long version): boolean` — `items` ghi thành `jsonb` bằng `EventJson.mapper()`. Mỗi bảng so với cột `version` của riêng nó: đó là quy tắc theo cặp (đối tượng, loại sự kiện).
  - `GET /v1/units/{id}` (`ADMIN`, `STAFF`) → `UnitCopyResponse(UUID id, UUID propertyId, String propertyName, UUID ownerId, String ownerName, String code, String name, String kind, long listedRentVnd, boolean active, List<Item> items)` với `record Item(String name, int quantity, String condition)`; nối trái `property_copy`, `owner_copy`, `unit_items_copy` (chưa có đồ đạc → `items` rỗng). Chưa có bản sao phòng → 404 `UNIT_NOT_FOUND` "Chưa có phòng này trong dữ liệu Cho thuê". Đồ đạc đến trước phòng: vẫn 404 cho đến khi `UnitUpserted` đến (đồ đạc được giữ).

- [ ] **Step 1: Viết test thất bại**

```java
@AutoConfigureMockMvc
class UnitCopyTest extends IntegrationTestBase {
    @Test void unitBeforePropertyAndOwnerIsKeptAndJoinedLater() throws Exception {
        UUID owner = UUID.randomUUID(), property = UUID.randomUUID(), unit = UUID.randomUUID();
        sender.send(sender.envelope(RoutingKeys.UNIT_UPSERTED, unit, 0,
                new UnitUpserted(unit, property, owner, "P.101", "Phòng 101", "ROOM", 5_500_000L, true)));
        await().until(() -> exists("unit_copy", unit));
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.code").value("P.101"))
           .andExpect(jsonPath("$.propertyName").doesNotExist())   // null
           .andExpect(jsonPath("$.ownerName").doesNotExist())
           .andExpect(jsonPath("$.listedRentVnd").value(5500000));
        sender.send(propertyEvent(property, owner, "Tòa Bình Minh", 0));
        sender.send(ownerEvent(owner, "Chủ nhà Ánh Dương", 0));
        await().until(() -> exists("owner_copy", owner) && exists("property_copy", property));
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.propertyName").value("Tòa Bình Minh"))
           .andExpect(jsonPath("$.ownerName").value("Chủ nhà Ánh Dương"));
    }
    @Test void unitUpsertedV2BeforeItemsV1KeepsBoth() {
        // gửi UnitUpserted v2 (giá 6_000_000) rồi UnitItemsReplaced v1 (2 món: "Giường đôi" 1 "Mới", "Ghế gỗ" 2 null), rồi sự kiện chốt
        // → unit_copy.version = 2, giá 6000000; unit_items_copy.version = 1; GET trả đúng 2 món theo thứ tự, tiếng Việt nguyên vẹn
    }
    @Test void olderItemsAreIgnored()                // items v3 (1 món) rồi items v1 (3 món), chốt → còn 1 món, version 3
    @Test void emptyItemsListClearsItems()           // items v1 (2 món) rồi v2 [] → items rỗng
    @Test void itemsBeforeUnitAreKept()              // items v1 trước: GET 404 UNIT_NOT_FOUND; sau UnitUpserted v0: GET 200 kèm 2 món
    @Test void deactivatedUnitIsStillReadable()      // UnitUpserted active=false → GET 200, $.active = false
}
```

"Sự kiện chốt" là một sự kiện của đối tượng khác gửi sau cùng; hàng đợi có một luồng nhận, nên thấy nó được ghi nghĩa là các sự kiện trước đã xử lý xong. Viết thành hàm `awaitDrained()` trong lớp test.

- [ ] **Step 2: Chạy để thấy thất bại**

Run: `./mvnw -q -pl services/leasing-service -am verify -Dtest=UnitCopyTest`
Expected: FAIL (lỗi biên dịch: `UnitCopyRepository` chưa có).

- [ ] **Step 3: Thêm khóa vào hàng đợi, hai kho, hai nhánh của bên nhận, API đọc phòng**

Hàng đợi đang chạy được thêm liên kết khi khởi động, không cần xóa (`libs-common.md`, "ConsumerQueues").

- [ ] **Step 4: Chạy để thấy đạt**

Run: `./mvnw -q -pl services/leasing-service -am verify`
Expected: PASS (thêm `UnitCopyTest` 6).

- [ ] **Step 5: Commit**

```bash
git add services/leasing-service docs
git commit -m "feat(leasing): bản sao phòng và đồ đạc, so phiên bản theo từng loại sự kiện"
```

---

### Task 11: Test đầu cuối của bên nhận bản sao

Q-45 mục 7: hai mục Review Focus của kế hoạch 1 ("sự kiện gửi lại chỉ xử lý một lần", "sai thứ tự giữ bản mới") kiểm với bên nhận thật, cộng các lối hỏng của Review Focus 2–4 ở kế hoạch này. Không thêm mã chính; nếu một test đỏ thì sửa mã của Task 9–10 trong task này và ghi vào nhật ký.

**Files:**
- Test: `services/leasing-service/src/test/java/vn/bmy/leasing/listener/CopyEndToEndTest.java`
- Docs: `docs/dich-vu/leasing-service.md` (mục test), nhật ký (ghi rõ hai mục Review Focus của kế hoạch 1 nay đã kiểm đầu cuối).

**Interfaces:**
- Consumes: `EventSender`, `RabbitListenerEndpointRegistry`, `RabbitAdmin`, `AmqpAdmin`, `MeterRegistry`, bảng bản sao, `processed_event`.

- [ ] **Step 1: Viết test**

```java
@AutoConfigureMockMvc
class CopyEndToEndTest extends IntegrationTestBase {
    @Autowired RabbitListenerEndpointRegistry listeners;

    @Test void sameEventDeliveredAgainAfterRestartIsIgnored() {
        UUID owner = UUID.randomUUID();
        var event = sender.envelope(RoutingKeys.OWNER_UPSERTED, owner, 0, new OwnerUpserted(owner, "Chủ A", "SELF", true));
        sender.send(event);
        await().until(() -> "Chủ A".equals(ownerName(owner)));
        jdbc.update("update owner_copy set name = 'đã đánh dấu' where id = ?", owner);
        listeners.stop();  listeners.start();          // như dịch vụ khởi động lại
        sender.send(event);                            // cùng eventId: tiến trình đẩy gửi lại sau sự cố
        awaitDrained();
        assertThat(ownerName(owner)).isEqualTo("đã đánh dấu");
        assertThat(jdbc.queryForObject("select count(*) from processed_event where event_id = ?", Long.class, event.eventId())).isEqualTo(1);
    }
    @Test void outOfOrderUpdatesKeepNewest()        // OwnerUpserted v2 "Mới" rồi v1 "Cũ" (hai eventId khác), chốt → "Mới", version 2
    @Test void republishOlderThanCopyKeepsCopy()    // bản sao phòng ở v3 (giá 7_000_000); phát lại v2 (giá 6_000_000, eventId mới), chốt → giá 7000000, version 3
    @Test void republishEqualToCopyIsHarmless()     // phát lại đúng v3 cùng nội dung → không đổi, không lỗi, dlq rỗng
    @Test void queueDeletedWhileDownIsRecoveredByRepublish() {
        // listeners.stop(); amqpAdmin.deleteQueue("leasing.property-copy");
        // gửi UnitUpserted v0 của phòng X: không hàng đợi nào nhận (mất)
        // rabbitAdmin.initialize(); listeners.start();   // như dịch vụ khởi động lại: khai lại hàng đợi
        // GET /v1/units/X → 404 UNIT_NOT_FOUND
        // gửi lại trạng thái hiện tại của X (v0, eventId mới, như POST /v1/admin/republish của property-service) → GET 200
    }
    @Test void poisonMessageGoesToDlqAndNextEventIsApplied() {
        // sendRaw(OWNER_UPSERTED, "{không phải json") rồi một OwnerUpserted hợp lệ
        // → bản sao của sự kiện hợp lệ có; leasing.property-copy.dlq có 1 tin;
        //   gauge bmy.consumer.dlq.depth{queue=leasing.property-copy.dlq} = 1
    }
}
```

- [ ] **Step 2: Chạy test**

Run: `./mvnw -q -pl services/leasing-service -am verify -Dtest=CopyEndToEndTest`
Expected: PASS, 6 test. Nếu đỏ: sửa nguyên nhân ở Task 9–10, không nới khẳng định.

- [ ] **Step 3: Chạy toàn kho**

Run: `./mvnw -q verify`
Expected: BUILD SUCCESS.

- [ ] **Step 4: Commit**

```bash
git add services/leasing-service docs
git commit -m "test(leasing): đầu cuối cho sự kiện trùng, sai thứ tự, mất hàng đợi và tin hỏng"
```

---

### Task 12: `smoke.sh` qua cả cụm: bản sao ở leasing-service và nạp bù bằng phát lại

**Files:**
- Modify: `infra/smoke.sh`
- Docs: `docs/dich-vu/ha-tang.md` (mục "Kiểm tra từ đầu đến cuối": bước mới, biến `BMY_COMPOSE`), `docs/dich-vu/ci.md` (smoke cần quyền chạy `docker compose`), `docs/dich-vu/leasing-service.md` (mục "Đưa vào chạy trên cụm đã có dữ liệu"), `CLAUDE.md` (trạng thái: 2a xong), nhật ký (thêm mục "Còn treo sau kế hoạch 2a").

**Interfaces:**
- Consumes: API của property-service (Task 7), `GET /api/leasing/v1/units/{id}` (Task 10), route có phiên bản (Task 5).
- Produces: biến `BMY_COMPOSE` (mặc định `docker compose -f "$SCRIPT_DIR/docker-compose.yml"`; chạy cụm với `-p bmyci` thì đặt biến này cho khớp). Người viết kế hoạch chọn cho `smoke.sh` gọi `docker compose`, vì đó là cách duy nhất mô phỏng "dịch vụ ra đời sau" trên cụm thật.

- [ ] **Step 1: Viết các bước mới (đây là test của task)**

Sau bước 9 hiện có (giữ nguyên bước 1–9; bước 4 lưu thêm `UNIT_ID`):

10. Chờ tối đa `BMY_SMOKE_WAIT` giây đến khi `GET /api/leasing/v1/units/$UNIT_ID` (admin) trả 200; thân có `"code":"P.101"`, `"listedRentVnd":5500000`, `"ownerName":"Chủ nhà thử nghiệm"` (nguyên dấu), `propertyName` bắt đầu bằng `Tòa thử nghiệm`.
11. Cùng đường với mã `staff@bmy.test` → 200; không mã → 401; `GET /api/leasing/actuator/health` với mã admin → 404 `ROUTE_NOT_FOUND`.
12. "Dịch vụ ra đời sau": `$BMY_COMPOSE stop leasing-service`; xóa `leasing.property-copy` và `leasing.property-copy.dlq` qua API quản trị RabbitMQ; tạo cơ sở thứ hai và phòng `P.201` qua property-service, thay đồ đạc của nó bằng `[{"name":"Giường đơn","quantity":1}]`; `$BMY_COMPOSE up -d --wait leasing-service`; `GET /api/leasing/v1/units/$UNIT2_ID` → 404 `UNIT_NOT_FOUND`.
13. `POST /api/property/v1/admin/republish` → 202; chờ tối đa `BMY_SMOKE_WAIT` giây đến khi leasing trả 200 cho `P.201`, thân có `"Giường đơn"` và tên cơ sở thứ hai.

- [ ] **Step 2: Chạy để thấy thất bại**

Run:
```bash
docker compose -f infra/docker-compose.yml up -d --build --wait
docker compose -f infra/docker-compose.yml stop leasing-service
bash infra/smoke.sh
```
Expected: bước 1–9 đạt, rồi `SAI: bước 10 ...` (gateway trả 503 `UPSTREAM_UNAVAILABLE`, hết thời gian chờ). Sau đó `docker compose -f infra/docker-compose.yml up -d --wait leasing-service`.

- [ ] **Step 3: Chạy để thấy đạt, trên cụm sạch và cụm đã có dữ liệu**

Run:
```bash
docker compose -f infra/docker-compose.yml down -v
docker compose -f infra/docker-compose.yml up -d --build --wait
bash infra/smoke.sh      # cụm sạch
bash infra/smoke.sh      # chạy lại ngay: cụm đã có dữ liệu
./mvnw -q verify
```
Expected: cả hai lần in `OK`, thoát 0; `./mvnw verify` BUILD SUCCESS. Đẩy nhánh: việc `smoke` của CI xanh, việc `images` (trên `main`) có thêm `bmy-leasing-service`.

- [ ] **Step 4: Commit**

```bash
git add infra/smoke.sh docs CLAUDE.md
git commit -m "test(infra): smoke kiểm bản sao ở leasing-service và nạp bù bằng phát lại"
```

---

## Điều kế hoạch này chưa làm

- **Khách thuê, hợp đồng, lịch đóng tiền, phí, kích hoạt, hóa đơn đầu, `ContractUpserted`, phát lại toàn bộ của Cho thuê, property-service nghe hợp đồng để chặn ngừng dùng (Q-47):** kế hoạch 2b.
- **Bản ghi tệp "chờ", luồng xin đường tải lên và báo xong, xóa bản ghi chờ quá 24 giờ, giới hạn tệp của leasing-service trong cấu hình, ảnh giấy tờ chỉ cho `ADMIN`/`STAFF` (Q-43, Q-44):** 2b, dùng `FileStorage` của Task 6. Tài khoản kho riêng cho từng dịch vụ và kho của máy chủ thật: kế hoạch triển khai.
- **Đồng hồ, kỳ, bộ tính, hai bản ghi sự kiện của Tài chính (Q-35):** 2c. **Biên bản, quyết toán:** 2d. **Nhập hợp đồng, mẫu hợp đồng:** 2e.
- **Kiểm `aud` của mã đăng nhập:** Q-40 để lại; làm trước khi `OWNER_VIEWER`, `TENANT` dùng thật.
- **API quản trị phát lại hàng đợi lỗi:** không làm; dùng "Move messages" của plugin shovel (Task 1). Cảnh báo theo `bmy.consumer.dlq.depth`, `bmy.outbox.max.attempts`, `bmy.outbox.returned`: số đo có, ngưỡng và kênh báo ở kế hoạch triển khai.
- **Mỗi commit trên `main` một ảnh riêng** và các mục "để kế hoạch triển khai" trong nhật ký: không làm (Q-45).
- **Chống ghi đè theo `version` trong thân yêu cầu ở property-service (Q-41):** không bắt buộc; chưa làm.
- **Danh sách bản sao (lọc phòng theo cơ sở, phòng đang trống):** 2b thêm khi màn tạo hợp đồng cần.
