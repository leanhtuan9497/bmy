# Nhật ký xây dựng

## Task 1: Khung kho mã và POM cha (2026-11-28)

**Đã làm:**
- Maven Wrapper (`mvnw`, `mvnw.cmd`, `.mvn/wrapper/maven-wrapper.properties`), Maven 3.9.16, kiểu `only-script` (không có tệp jar trong kho).
- POM cha `vn.bmy:bmy-parent` kế thừa `spring-boot-starter-parent` 4.2.0, `java.version` 25, UTF-8. Nhập BOM Spring Cloud 2026.0.0 và Testcontainers 2.0.5. Quản lý bản cho `bmy-events`, `bmy-common` (cả jar `tests`) và WireMock.
- Bốn module theo thứ tự: `libs/events` (`bmy-events`), `libs/common` (`bmy-common`), `services/property-service` (`property-service`), `services/gateway` (`gateway`). `libs/events`, `libs/common` (phần chính) và `gateway` chưa có mã.
- `PropertyServiceApplication` và test `ContextLoadsTest`.
- `vn.bmy.common.test.IntegrationTestBase` trong `libs/common/src/test`, xuất thành jar phân loại `tests`.
- `README.md` với mục "Phiên bản".

Bố cục:
```
pom.xml                      POM cha
libs/events/                 định nghĩa sự kiện (chưa có mã)
libs/common/                 thư viện chung; src/test chứa IntegrationTestBase
services/property-service/   dịch vụ đầu tiên
services/gateway/            gateway (chưa có mã)
```

**Cách chạy và kiểm:**
- Trước tiên: `export JAVA_HOME="$HOME/.jdks/jdk-25.0.5.1+2"; export PATH="$JAVA_HOME/bin:$PATH"`. Cần Docker đang chạy.
- `./mvnw -q verify`: BUILD SUCCESS, `ContextLoadsTest` 1/1 đạt, không có cảnh báo của JVM.
- Chạy hẹp một test: `./mvnw -q -pl services/property-service -am verify -Dtest=ContextLoadsTest`.
- Trên Windows ngoài Git Bash: `mvnw.cmd ...`.

**Quyết định:**
- Phiên bản và lý do: xem `README.md`, mục "Phiên bản".
- `IntegrationTestBase`:
  - Container PostgreSQL và RabbitMQ là tĩnh, khởi động song song một lần trong khối `static`, dùng chung cho mọi lớp test trong cùng JVM. Không dùng `@Testcontainers`/`@Container`, vì cách đó dừng container sau mỗi lớp.
  - Chỉ có `@SpringBootTest` không kèm lớp ứng dụng: Spring tự tìm `@SpringBootConfiguration` theo gói của lớp test con. Nhờ vậy dùng được cho cả `property-service` và ứng dụng test sau này trong `libs/common`.
  - `bmy.outbox.relay-enabled=false` đặt qua `@DynamicPropertySource`, không qua `@SpringBootTest(properties=...)`, để lớp con khai báo lại `@SpringBootTest` cũng không làm mất.
  - Trước mỗi test xóa dòng của `outbox_event` và `processed_event` nếu bảng có (kiểm bằng `to_regclass`).
  - Dùng lớp container của Testcontainers 2 ở gói mới (`org.testcontainers.postgresql`, `org.testcontainers.rabbitmq`); gói cũ `org.testcontainers.containers` đã lỗi thời.
- Jar `tests` không kéo theo phụ thuộc phạm vi `test` của `libs/common`. Dịch vụ dùng `IntegrationTestBase` phải tự khai `spring-boot-starter-test`, `testcontainers-postgresql`, `testcontainers-rabbitmq` ở phạm vi `test`.
- Surefire ở POM cha: `-javaagent` Mockito (JDK 25 cảnh báo việc Mockito tự gắn agent), `--enable-native-access=ALL-UNNAMED` (JNA của Testcontainers), `-Xshare:off` (cảnh báo CDS khi agent nối vào bootclasspath). Giá trị lấy từ mục tiêu `dependency:properties`. Thuộc tính rỗng `argLine` để `@{argLine}` luôn thay được.
- Spring Boot 4 tách starter theo công nghệ: `property-service` dùng `spring-boot-starter-webmvc` (thay `spring-boot-starter-web`), `spring-boot-starter-jdbc`, `spring-boot-starter-amqp`. Gateway dùng `spring-cloud-starter-gateway-server-webflux`.
- `gateway` chưa khai `spring-boot-maven-plugin`, vì chưa có lớp ứng dụng (đóng gói sẽ lỗi). Task gateway thêm.
- `.gitattributes` thêm `*.cmd text eol=crlf` để `mvnw.cmd` giữ CRLF trên Windows.

**Khác với kế hoạch:**
- Không chạy `git init` và không tạo nhánh `main`: kho đã có, làm trên nhánh `ke-hoach-1`.
- `.gitignore` đã có sẵn và đủ (`target/`, tệp IDE, `.env`), không sửa.
- Thêm Maven Wrapper (máy không có `mvn`).
- `IntegrationTestBase` chưa làm rỗng `TestQueue`: lớp này chưa có, Task 4 tạo và thêm bước làm rỗng.

**Còn treo:**
- Nhánh "xóa dòng outbox/inbox" của `IntegrationTestBase` chưa được test nào chạm tới, vì chưa có bảng. Task 4 sẽ dùng.
- Ảnh container của Docker Compose (Task 2) nên cùng bản với ảnh trong test: `postgres:18-alpine`, `rabbitmq:4.4-management-alpine`.

## Task 2: Hạ tầng chạy trên máy (2026-11-28)

**Đã làm:** `infra/docker-compose.yml` chạy PostgreSQL 18, RabbitMQ 4.4, Keycloak 26.8.2 và MinIO; `infra/postgres/init.sql` (+ `init.sh`) tạo sáu tài khoản và sáu database; `infra/keycloak/bmy-realm.json` nhập realm `bmy`; `infra/.env.example` liệt kê biến. Tài liệu: `docs/dich-vu/ha-tang.md`.

**Cách chạy và kiểm:**
```bash
cp infra/.env.example infra/.env        # điền mật khẩu
docker compose -f infra/docker-compose.yml up -d --wait   # mọi container healthy
docker compose -f infra/docker-compose.yml exec postgres psql -U postgres -c "\l"   # đủ sáu database
curl -s http://localhost:8081/realms/bmy/.well-known/openid-configuration            # "issuer":"http://localhost:8081/realms/bmy"
```
Lấy mã đăng nhập: xem `docs/dich-vu/ha-tang.md`.

**Quyết định:**
- Keycloak `26.8.2`, `start-dev --import-realm` (HTTP, chỉ máy phát triển và CI). Tên máy: `KC_HOSTNAME=http://localhost:8081` (URL đầy đủ, kiểu hostname v2) và `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true`. Kết quả: `issuer` luôn là `http://localhost:8081/realms/bmy`; `jwks_uri` trả về theo nơi gọi (`http://keycloak:8080/...` trong mạng Docker).
- Mật khẩu người dùng thử không nằm trong tệp realm: tệp dùng `${BMY_ADMIN_PASSWORD}`, `${BMY_STAFF_PASSWORD}`; Keycloak thay bằng biến môi trường của container khi nhập.
- MinIO: `minio/minio` không còn trên Docker Hub (không tồn tại) và quay.io trả 401. Dùng bản fork cộng đồng `pgsty/minio:RELEASE.2026-08-04T00-00-00Z`, cùng cổng và biến môi trường. Bucket `bmy-files` tạo bằng `mkdir /data/bmy-files` trong entrypoint (không cần `mc`, vì `minio/mc` cũng không còn).
- PostgreSQL: Docker chỉ chạy `.sql` thuần, không thay biến môi trường, nên `init.sh` bọc `init.sql` và truyền mật khẩu qua biến psql (`:'property_pw'`). Mỗi database bị thu quyền `CONNECT` của `PUBLIC`, chỉ chủ của nó vào được.
- Volume PostgreSQL gắn ở `/var/lib/postgresql` (bản 18 đổi vị trí dữ liệu).
- Ảnh PostgreSQL và RabbitMQ cùng bản với Testcontainers.

**Khác với kế hoạch:** thêm `infra/postgres/init.sh` (ngoài danh sách tệp của brief) và cổng 9001 cho giao diện quản trị MinIO.

**Còn treo:** chủ dự án chọn kho lưu tệp cho máy chủ thật (MinIO ở đây là bản fork cộng đồng, chỉ dùng trên máy phát triển); cũng ghi ở mục Task 10.

## Task 3: Module sự kiện (2026-11-28)
**Đã làm:** `libs/events`: `EventEnvelope`, `EventJson`, `RoutingKeys`, bốn bản ghi sự kiện của property (`OwnerUpserted`, `PropertyUpserted`, `UnitUpserted`, `UnitItemsReplaced`), `EventJsonTest` (2 test). Tài liệu: `docs/dich-vu/libs-events.md`.
**Cách chạy và kiểm:** `./mvnw -pl libs/events test`, mong đợi 2 test đạt.
**Quyết định:**
- Spring Boot 4.2.0 dùng Jackson 3: `EventJson.mapper()` trả `tools.jackson.databind.ObjectMapper` (tạo bằng `JsonMapper.builder()`); phụ thuộc `tools.jackson.core:jackson-databind` do BOM quản lý. Jackson 3 có sẵn java.time và mặc định ghi `Instant` dạng ISO-8601; chỉ tắt `FAIL_ON_UNKNOWN_PROPERTIES`. Ngoại lệ là unchecked.
- Module không phụ thuộc Spring; chỉ `spring-boot-starter-test` (phạm vi test) để có JUnit, AssertJ và `mockito-core` cho `argLine` của surefire.
**Khác với kế hoạch:** Chỉ đổi gói import sang Jackson 3 (`tools.jackson.*`) trong test.
**Còn treo:** Không.

## Task 4: Bảng chờ gửi và tiến trình đẩy sự kiện (2026-11-28)
**Đã làm:**
- `libs/common`: bảng `outbox_event` (`db/common/V0_1__outbox.sql`), `OutboxPublisher`, `OutboxRelay`, `OutboxCleanup`, `OutboxProperties`, `OutboxAutoConfiguration` (exchange `bmy.events`, lịch đẩy, hai số đo `bmy.outbox.pending`, `bmy.outbox.oldest.pending.seconds`).
- Lượt Flyway chung `CommonMigrationAutoConfiguration` (thư mục `db/common`, bảng lịch sử `flyway_common_history`), chạy trước Flyway của dịch vụ.
- Hỗ trợ kiểm thử: `TestQueue` (jar `tests`); `IntegrationTestBase` nạp `TestQueue` và làm rỗng nó trước mỗi test. `TestApplication` (ứng dụng thử của `libs/common`) có migration `V1` riêng để kiểm trường hợp dịch vụ có migration.
- Test: `OutboxIntegrationTest` (5), `CommonMigrationIntegrationTest` (2), `OutboxCleanupIntegrationTest` (1).
- `property-service` phụ thuộc `bmy-common`; `ContextLoadsTest` chạy với tự cấu hình outbox và lượt Flyway chung (trường hợp dịch vụ chưa có migration).
- Tài liệu: `docs/dich-vu/libs-common.md`.

**Cách chạy và kiểm:**
- `./mvnw -q -pl libs/common -am verify -Dtest=OutboxIntegrationTest`: 5 test đạt.
- `./mvnw -q verify`: toàn kho đạt (`EventJsonTest` 2, `CommonMigrationIntegrationTest` 2, `OutboxCleanupIntegrationTest` 1, `OutboxIntegrationTest` 5, `ContextLoadsTest` 1).
- Đã chạy thêm với thứ tự test ngẫu nhiên (`-Djunit.jupiter.testmethod.order.default='org.junit.jupiter.api.MethodOrderer$Random'`, ba seed) và chạy lớp test hai lần trong một JVM (lớp con tạm): đều đạt, không test nào dựa vào dữ liệu hay tin còn sót của test khác.

**Quyết định:**
- Spring Boot 4.2: `spring-boot-starter-amqp` là máy khách AMQP 1.0 (`spring-amqp-client`, protonj2), không có `RabbitTemplate`. RabbitMQ cổ điển ở `spring-boot-starter-rabbitmq` (gói `org.springframework.boot.rabbitmq.autoconfigure`). Thư viện chung và `property-service` dùng starter này.
- Tên lớp tự cấu hình của Boot 4.2 dùng trong `after`/`before`: `org.springframework.boot.jdbc.autoconfigure.*`, `org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration`, `org.springframework.boot.rabbitmq.autoconfigure.RabbitAutoConfiguration`, `org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration`. Flyway 12.11 cần thêm `flyway-database-postgresql`.
- Lượt Flyway chung: bean `CommonMigration` (không phải kiểu `Flyway`, để không thay Flyway của dịch vụ) chạy `migrate()` khi khởi tạo. Thứ tự được giữ hai cách: khai là bước khởi tạo database qua `DatabaseInitializerDetector` (thứ tự -100, trước bộ dò Flyway của Boot ở 0), và `FlywayConfigurationCustomizer` của thư viện nhận `CommonMigration` làm tham số.
- Flyway của dịch vụ được đặt `baselineOnMigrate=true`, `baselineVersion=0`. Đã thử bỏ: lượt của dịch vụ lỗi `Found non-empty schema(s) "public" but no schema history table`, vì schema đã có bảng chung.
- Publisher confirm kiểu `CORRELATED`: thư viện bật trên `CachingConnectionFactory` của Boot bằng một `BeanPostProcessor` nếu dịch vụ chưa bật, để dịch vụ không khai thêm. `OutboxRelay` kiểm điều này ngay khi dựng và báo lỗi rõ nếu thiếu.
- `relayOnce` chạy cả lô trong một giao dịch, gửi theo `seq` trong số các dòng đã xác nhận lúc đọc, dừng ở tin lỗi đầu tiên để các dòng sau trong lô không vượt lên trước; chờ xác nhận tối đa 10 giây mỗi tin. Không bảo đảm thứ tự `seq` giữa các giao dịch song song (kể cả một bản chạy): `seq` cấp lúc chèn, dòng chỉ thấy khi xác nhận, nên giao dịch xác nhận trước có thể đi trước dù `seq` lớn hơn. Thứ tự theo từng đối tượng chỉ giữ khi bên ghi khóa đối tượng; bên nhận phải dựa vào `aggregateVersion`. Test `eventsAreRelayedInInsertOrder` chỉ kiểm giao dịch nối tiếp. `sent_at = now()` (giờ bắt đầu giao dịch).
- Lịch đẩy dùng `SchedulingConfigurer.addFixedDelayTask(Runnable, Duration)` với `Duration` do Boot gắn từ `bmy.outbox.relay-interval`, thay cho `@Scheduled(fixedDelayString)`, để nhận đúng dạng `1s`.
- Số đo đăng ký bằng bean `MeterBinder`; giá trị đọc trực tiếp từ database mỗi lần lấy.
- `TestQueue`: hàng đợi độc quyền, không bền, **không** auto-delete (`receive()` tạo rồi hủy consumer; auto-delete làm hàng đợi mất sau lần nhận đầu). Nạp bằng `@Import(TestQueue.Config.class)` trên `IntegrationTestBase`; Spring đọc được `@Import` trên lớp cha của test.
- Jar `tests` chỉ gói `vn/bmy/common/test/**`: `TestApplication`, test và migration thử của thư viện không lọt sang dịch vụ.

**Khác với kế hoạch:**
- Bước 3 của brief nói "thực thể"; làm theo khối Interfaces: không có thực thể JPA, dùng `JdbcTemplate` (Ruling R6).
- Thêm `OutboxProperties.java`, `META-INF/spring.factories` (bộ dò khởi tạo database), migration thử `src/test/resources/db/migration/V1__test_service_table.sql`, `CommonMigrationIntegrationTest` và `OutboxCleanupIntegrationTest` (ngoài danh sách tệp).
- `services/property-service/pom.xml`: thay `spring-boot-starter-amqp` bằng `spring-boot-starter-rabbitmq`, thêm `bmy-common`.
- Thêm thuộc tính `bmy.outbox.cleanup-cron` (brief chỉ nói "mỗi ngày").

**Còn treo:**
- Log tiếng Việt khi chạy test trên Windows hiện sai dấu trong đầu ra của Maven (mã trang của console Windows). Dữ liệu không bị ảnh hưởng: tin và database đúng UTF-8, test khẳng định "Chủ nhà A" đạt. Chưa kiểm log trong container Linux; xem lại ở task Dockerfile.
- Chưa có test cho lịch đẩy tự động (test tắt lịch, tự gọi `relayOnce()`).

## Task 5: Bên nhận: chống trùng, đúng thứ tự và hàng đợi lỗi (2026-11-28)
**Đã làm:**
- `libs/common`, gói `vn.bmy.common.inbox`: bảng `processed_event` (`db/common/V0_2__processed_event.sql`), `IdempotentConsumer`, `VersionGuard`, `ConsumerQueues`, `InboxCleanup`, `ConsumerProperties`, `ConsumerAutoConfiguration` (bean `bmyListenerContainerFactory`, làm luôn factory mặc định của `@RabbitListener`).
- Ứng dụng thử: `ConsumerQueues.declare("test.copy", "test.#")` trong `TestApplication`, bên nhận thử `TestCopyListener`, `src/test/resources/application.properties` (`bmy.consumer.retry-initial=10ms`).
- Test: `IdempotentConsumerTest` (3), `VersionGuardTest` (4), `DeadLetterIntegrationTest` (1), `InboxCleanupIntegrationTest` (1).
- Tài liệu: phần bên nhận trong `docs/dich-vu/libs-common.md`; sửa quy tắc phiên bản trong `docs/dich-vu/libs-events.md` (bỏ bản *nhỏ hơn*, không phải "nhỏ hơn hoặc bằng").

**Cách chạy và kiểm:**
- `./mvnw -q -pl libs/common -am verify -Dtest='IdempotentConsumerTest,VersionGuardTest,DeadLetterIntegrationTest' -Dsurefire.failIfNoSpecifiedTests=false`: 8 test đạt.
- `./mvnw verify`: toàn kho đạt (`EventJsonTest` 2, `libs/common` 17, `ContextLoadsTest` 1).

**Quyết định:**
- Thử lại kiểu stateless của Spring AMQP 4.2 (`RetryInterceptorBuilder.stateless()`), nay dựa trên `org.springframework.core.retry` của Spring Framework 7.1, không cần Spring Retry. `maxRetries(2)` = 3 lần gọi tổng cộng (test đếm đúng 3). Chờ `retry-initial`, gấp 5, trần = `retry-initial` × 25 (không chạm tới với 3 lần).
- Hết lượt: bộ phục hồi riêng ghi log `ERROR` (hàng đợi, `messageId`, routing key, nguyên nhân) rồi ném `AmqpRejectAndDontRequeueException`; RabbitMQ chuyển tin qua `x-dead-letter-exchange` sang `.dlq`. Không dùng `RepublishMessageRecoverer` (gửi lại kèm stack trace trong tiêu đề): brief yêu cầu từ chối không đưa lại, và từ chối giữ được tiêu đề `x-death` (hàng đợi, routing key gốc, lý do) mà không cần gửi thêm tin. Nguyên nhân lỗi tìm trong log theo `messageId`.
- `defaultRequeueRejected=false` trên factory: lỗi ngoài vòng thử (tin không chuyển đổi được) cũng không bị đưa lại mãi.
- Factory dựng qua `SimpleRabbitListenerContainerFactoryConfigurer` của Boot (giữ cài đặt `spring.rabbitmq.listener.simple.*`), rồi đè advice chain. Một `RabbitListenerConfigurer` đặt `bmyListenerContainerFactory` làm factory mặc định, để `@RabbitListener` quên ghi `containerFactory` vẫn có thử lại và hàng đợi lỗi; `TestCopyListener` cố ý không ghi `containerFactory` để kiểm điều này.
- Hàng đợi lỗi: exchange `bmy.events.dlx` kiểu direct; hàng đợi chính đặt `x-dead-letter-routing-key = tên hàng đợi`, `.dlq` gắn với khóa đó. Hàng đợi kiểu classic, bền.
- `IdempotentConsumer` dùng `TransactionTemplate` (lan truyền REQUIRED) và `insert ... on conflict do nothing`: ở mức READ COMMITTED, lệnh chèn trùng khóa chờ giao dịch trước; trước xác nhận thì trả 0 dòng (không ném lỗi), trước hủy thì chèn được.
- Đã kiểm bằng một test thử tạm (không giữ lại): tin trong `.dlq` giữ `messageId`, có `x-death` với `routing-keys` gốc, `queue`, `reason=rejected`; tổng thời gian 3 lần với `10ms` khoảng 120 ms.

**Khác với kế hoạch:**
- Thêm `ConsumerProperties.java`, `TestCopyListener.java`, `InboxCleanupIntegrationTest.java`, `src/test/resources/application.properties` (ngoài danh sách tệp). Thêm thuộc tính `bmy.consumer.cleanup-cron`.
- Thêm `-Dsurefire.failIfNoSpecifiedTests=false` vào lệnh chạy hẹp: với `-am`, module `libs/events` không có test khớp tên.
- Sửa `docs/dich-vu/libs-events.md` (lỗi tài liệu từ Task 3).

**Còn treo:**
- Phát lại hàng đợi lỗi bằng nút "Move messages" cần plugin shovel; `infra/docker-compose.yml` chưa bật. Hiện phải bật tay (`rabbitmq-plugins enable rabbitmq_shovel rabbitmq_shovel_management`). Xem lại ở task triển khai, cùng với cảnh báo khi `.dlq` có tin.
- Khi một tin hỏng đang chờ thử lại, các tin sau trong cùng hàng đợi chờ theo (tối đa khoảng 6 giây với mặc định), vì mỗi hàng đợi một luồng nhận.

## Task 6: Bảo mật, kiểm toán và định dạng lỗi dùng chung (2026-11-28)
**Đã làm:**
- `libs/common`, gói `vn.bmy.common.security`: `SecurityAutoConfiguration` (chuỗi lọc bảo mật, `@EnableMethodSecurity`), `KeycloakRoleConverter`, `CurrentUser`.
- Gói `vn.bmy.common.audit`: `Auditable` (`@MappedSuperclass`, bốn cột kiểm toán), `AuditAutoConfiguration` (Spring Data JPA auditing).
- Gói `vn.bmy.common.error`: `DomainException`, `ProblemHandler`, `Problems` (mã lỗi, dựng và ghi problem+json), `ProblemAutoConfiguration`.
- Hỗ trợ kiểm thử: `TestJwt` (jar `tests`); `IntegrationTestBase` đặt hai địa chỉ bảo mật giả.
- Ứng dụng thử: các đường dẫn thử trong `TestApplication.TestEndpoints`; thực thể thử `AuditedThing` (bảng thêm vào migration `V1` thử).
- Test: `SecurityIntegrationTest` (14), `ProblemHandlerIntegrationTest` (8), `SecurityAutoConfigurationTest` (4), `KeycloakRoleConverterTest` (4), `CurrentUserTest` (4), `AuditIntegrationTest` (3).
- Tài liệu: các phần bảo mật, kiểm toán, định dạng lỗi, `TestJwt` trong `docs/dich-vu/libs-common.md`.

**Cách chạy và kiểm:**
- `./mvnw -q -pl libs/common -am verify -Dtest='Security*,KeycloakRoleConverterTest'`: đạt (22 test: `SecurityIntegrationTest` 14, `SecurityAutoConfigurationTest` 4, `KeycloakRoleConverterTest` 4).
- `./mvnw -q verify`: toàn kho đạt (`EventJsonTest` 2, `libs/common` 54, `ContextLoadsTest` 1).

**Quyết định:**
- Phụ thuộc mới của `bmy-common`: `spring-boot-starter-webmvc`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-validation` (bắt buộc, lan sang dịch vụ: dịch vụ nào dùng thư viện cũng được bảo mật). `spring-boot-starter-data-jpa` là `optional`: không lan sang dịch vụ; dịch vụ có thực thể tự khai, khi đó `AuditAutoConfiguration` tự bật (`@ConditionalOnClass` JPA + `@ConditionalOnBean(EntityManagerFactory)`). Phạm vi test: `spring-boot-starter-webmvc-test`, `spring-boot-starter-security-oauth2-resource-server-test`, `spring-boot-starter-actuator`.
- Spring Boot 4.2: `@AutoConfigureMockMvc` ở `org.springframework.boot.webmvc.test.autoconfigure`; lớp tự cấu hình bảo mật ở `org.springframework.boot.security.autoconfigure.web.servlet.ServletWebSecurityAutoConfiguration`, resource server ở `org.springframework.boot.security.oauth2.server.resource.autoconfigure.*`; Hibernate ở `org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration`.
- Bộ giải mã JWT là của Spring Boot: có `jwk-set-uri` thì dựng `NimbusJwtDecoder.withJwkSetUri` và thêm `JwtIssuerValidator(issuer-uri)` (đã xem mã của `JwtDecoderConfiguration` 4.2.0). Khóa chỉ tải khi có mã đầu tiên, nên lúc khởi động không gọi Keycloak; test dùng địa chỉ `.invalid`.
- Thiếu `issuer-uri` hoặc `jwk-set-uri`: bean `bmySecurityFilterChain` ném lỗi nêu tên thuộc tính và biến môi trường, ứng dụng không khởi động. Không có chế độ chạy không bảo mật. Đọc từ `OAuth2ResourceServerProperties` (đúng giá trị Boot dùng).
- Chuỗi lọc của thư viện chạy trước `ServletWebSecurityAutoConfiguration`, `OAuth2ResourceServerWebSecurityAutoConfiguration`, `ManagementWebSecurityAutoConfiguration` để các chuỗi mặc định lùi lại. Chỉ bật khi ứng dụng là servlet (`@ConditionalOnWebApplication(type = SERVLET)`).
- Stateless, tắt CSRF: mã đi trong tiêu đề `Authorization`, không có cookie phiên.
- 401/403 của bộ lọc: gọi `BearerTokenAuthenticationEntryPoint`/`BearerTokenAccessDeniedHandler` của Spring (giữ `WWW-Authenticate`) rồi ghi thân problem+json bằng `Problems.write`. 403 từ `@PreAuthorize` được ném trong bộ điều khiển nên `ProblemHandler` bắt: khách chưa đăng nhập thì 401, đã đăng nhập thì 403.
- `ProblemHandler` kế thừa `ResponseEntityExceptionHandler`: lỗi chuẩn của Spring MVC thành problem+json; thêm `code` theo mã HTTP (`MALFORMED_REQUEST` cho mọi 400 không phải lỗi kiểm tra) và lời tiếng Việt; `instance` = đường dẫn. Lỗi không lường trước: 500 `INTERNAL_ERROR`, lời chung chung, nguyên nhân ghi log `ERROR`. Spring 7 không đặt `type` mặc định; thân của bộ lọc cũng bỏ `type` cho cùng dạng.
- `CurrentUser.id()`/`name()` trả `"system"` khi không có người dùng (thay vì `null` hay ném lỗi), đúng quy tắc người ghi của kiểm toán.
- Kiểm toán dùng `DateTimeProvider` trả `Instant.now()` (không dựa vào múi giờ của máy để đổi `LocalDateTime`).

**Khác với kế hoạch:**
- Thêm `Problems.java`, `ProblemAutoConfiguration.java` (ngoài danh sách tệp), cùng các test ngoài brief: `SecurityAutoConfigurationTest`, `CurrentUserTest`, `ProblemHandlerIntegrationTest`, `AuditIntegrationTest`, và 7 test thêm trong `SecurityIntegrationTest`.
- Thêm bảng `audited_thing` vào migration `V1` thử thay vì `V2`: `CommonMigrationIntegrationTest` khẳng định lịch sử của dịch vụ đúng bằng `0`, `1`.
- `TestApplication` nay khởi động cả Hibernate (JPA có trên classpath test vì là phụ thuộc `optional`).

**Còn treo:**
- Thông điệp của bộ kiểm tra (`errors[].message`) đang là tiếng Anh mặc định của Hibernate Validator (ví dụ `must not be blank`). Muốn tiếng Việt thì thêm `ValidationMessages_vi.properties` hoặc ghi `message` trên từng ràng buộc; chưa làm.
- Dịch vụ có JPA sẽ thấy cảnh báo `spring.jpa.open-in-view is enabled by default`. Nên đặt `spring.jpa.open-in-view=false` trong `application.yml` của dịch vụ (Task 7).
- (Đã xử lý sau review) Test với mã JWT ký thật: xem "Sửa sau review".

**Sửa sau review:** thêm `RealTokenIntegrationTest` (7 test): mã JWT ký bằng khóa RSA thử đi qua bộ lọc, bộ giải mã của Spring Boot và `JwtAuthenticationConverter` thật; khóa công khai phục vụ từ `HttpServer` của JDK trên cổng ngẫu nhiên. Kiểm vai trò ADMIN/STAFF, sai `iss`, hết hạn, sai khóa. Không phải sửa mã chính. Hai địa chỉ giả của `IntegrationTestBase` chuyển từ `@DynamicPropertySource` sang `@SpringBootTest(properties = ...)` để lớp test con đè được (trước đó `@DynamicPropertySource` của lớp cha thắng). Ghi nhận thêm: khi không tải được bộ khóa (Keycloak không tới được), Spring ném `AuthenticationServiceException` ra ngoài bộ lọc (thành 500, thân không phải problem+json); chưa xử lý.

## Task 7: property-service, chủ nhà (2026-11-28)
**Đã làm:** API chủ nhà (`POST/GET/PUT /v1/owners`, `GET /v1/owners/{id}`, `POST /v1/owners/{id}/deactivate`); thực thể `Owner` (kế thừa `Auditable`, khóa lạc quan `version`); migration `V1__owner.sql`; `application.yml`; phát `OwnerUpserted` qua bảng chờ gửi khi tạo, sửa, ngừng dùng; `OwnerService.requireActive`; `ConcurrencyHandler` (409 `CONCURRENT_UPDATE`). STAFF không thấy ba trường ngân hàng (cả danh sách). Tài liệu: `docs/dich-vu/property-service.md`.
**Cách chạy và kiểm:** `./mvnw -q -pl services/property-service -am verify`: 17 test đạt (`OwnerApiTest` 14, `OwnerConcurrencyTest` 2, `ContextLoadsTest` 1). Cần Docker.
**Quyết định:**
- `aggregateVersion` = cột `version` sau `flush`. Chủ nhà mới có số 0. Dùng `@Version` thường (không ép tăng): mỗi lần ghi thật tăng đúng 1. `PUT` không đổi nội dung và `deactivate` lần hai là không làm gì (không ghi, không sự kiện). Hai lần ngừng dùng song song: lần sau thua khóa lạc quan, 409, chỉ một sự kiện. *(Task 8 đổi: nay ngừng dùng khóa dòng `for update`, lần sau chờ khóa rồi trả 200, không phát sự kiện.)*
- `deactivate` trên chủ nhà đã ngừng: 200, không sự kiện. `PUT` chủ nhà đã ngừng được phép, không bật lại.
- `ConcurrencyHandler` riêng của dịch vụ, `@Order(HIGHEST_PRECEDENCE)`, vì `ProblemHandler` của thư viện có `@ExceptionHandler(Exception.class)` sẽ bắt trước và trả 500.
- Thông điệp kiểm tra đặt tiếng Việt trực tiếp trên `OwnerRequest`, không dựng gói i18n. Giải quyết một phần mục "còn treo" của Task 6 cho dịch vụ này.
- `spring.jpa.open-in-view=false`, `ddl-auto=validate`.
**Khác với kế hoạch:**
- Hai khẳng định của brief `msg.body()).contains("\"kind\":\"SELF\"")` đổi thành đọc JSON (`payload.kind`), vì cột outbox là `jsonb` nên thân tin có khoảng trắng (`"kind": "SELF"`). Ý nghĩa giữ nguyên.
- Thêm 7 test ngoài brief và `ConcurrencyHandler`; `OwnerApiTest` xóa bảng `owner` trước mỗi test.
- Kiểm `HAS_ACTIVE_CHILDREN` chưa làm (đúng brief: Task 8).
**Còn treo:** thân tin trên RabbitMQ có khoảng trắng do `jsonb` (vô hại cho bên nhận JSON; nếu muốn thân gọn thì sửa `OutboxRelay` gửi lại JSON nén). Tiếng Việt cho thông điệp kiểm tra của các dịch vụ khác vẫn để dịch vụ tự ghi.

## Task 8: property-service, cơ sở, phòng và đồ đạc (2026-11-28)
**Đã làm:** API cơ sở (`/v1/properties`), phòng (`/v1/properties/{propertyId}/units`, `/v1/units/{id}`), đồ đạc (`PUT/GET /v1/units/{id}/items`, STAFF được thay) và phát lại toàn bộ (`POST /v1/admin/republish`, 202). Migration `V2__property_unit.sql` (bảng `property`, `unit`, `unit_item`). Phát `PropertyUpserted`, `UnitUpserted`, `UnitItemsReplaced` qua bảng chờ gửi. Đổi chủ cơ sở phát lại `UnitUpserted` cho mọi phòng. `OwnerService.deactivate` từ chối khi chủ còn cơ sở đang dùng (409 `HAS_ACTIVE_CHILDREN`). Tài liệu: `docs/dich-vu/property-service.md`.
**Cách chạy và kiểm:** `./mvnw -q -pl services/property-service -am verify`: 57 test đạt (`OwnerApiTest` 14, `OwnerConcurrencyTest` 2, `PropertyApiTest` 16, `UnitApiTest` 22, `RepublishApiTest` 2, `ContextLoadsTest` 1). Cần Docker. `./mvnw -q verify` toàn kho đạt.
**Quyết định:**
- Chống trùng mã phòng và "villa chỉ một đơn vị đang dùng" bằng hai chỉ mục duy nhất (`unit_property_code_uq`, `unit_villa_single_active_uq`). Lỗi vi phạm được nhận biết bằng tên ràng buộc trong `PSQLException` (không đọc thông báo, vì thông báo đổi theo ngôn ngữ của PostgreSQL). Vì vậy driver PostgreSQL chuyển từ phạm vi `runtime` sang `compile`. Hai test 8 luồng cho đúng 1 lần 201, 7 lần 409.
- Thay đồ đạc và đổi chủ cơ sở cần tăng số phiên bản của phòng dù các cột của phòng không đổi. Dùng `EntityManager.lock(unit, PESSIMISTIC_FORCE_INCREMENT)` trên thực thể không bẩn: tăng đúng 1, ngay lập tức, số mới có trong thực thể trước khi ghi sự kiện. Đã thử dựa vào bộ sưu tập `items` (phía `mappedBy`) để Hibernate tự tăng: không tăng (test đỏ, phiên bản vẫn 0), nên bỏ.
- Chống lọt khi chạy song song giữa "ngừng dùng cha" và "tạo con": ngừng dùng chủ nhà hay cơ sở khóa dòng (`for update`) rồi mới kiểm con; `OwnerService.requireActive` và `PropertyService.requireActive` khóa chia sẻ (`for share`). `requireActive` của chủ nhà bỏ `readOnly` vì PostgreSQL không cho `for share` trong giao dịch chỉ đọc.
- `ConcurrencyHandler` bắt thêm `jakarta.persistence.OptimisticLockException` (lỗi của `EntityManager.lock` không qua repository nên Spring không đổi tên).
- Đồ đạc giữ thứ tự gửi lên bằng cột `sort_order`. So danh sách mới với danh sách đang có; giống hệt thì không ghi, không sự kiện.
- `Owner`, `Property`, `Unit` có `toEvent()` để dịch vụ và phát lại dựng sự kiện cùng một cách.
- Phát lại phát `UnitItemsReplaced` cho mọi phòng, kể cả phòng chưa có đồ (danh sách rỗng).
**Khác với kế hoạch:**
- Thêm cột `unit_item.sort_order` (không có trong brief) để đọc lại đúng thứ tự.
- `pom.xml` của property-service: driver PostgreSQL phạm vi `compile`.
- Sửa thêm `Owner.java` (`toEvent()`), `OwnerRepository.java` (hai truy vấn có khóa), `ConcurrencyHandler.java`; `OwnerApiTest` xóa cả `unit_item`, `unit`, `property` trước mỗi test (khóa ngoại).
- Phản hồi đồ đạc là bản ghi lồng `UnitResponse.Item` (không tạo tệp riêng).
- Test ngoài brief: 9 trong `PropertyApiTest`, 7 trong `UnitApiTest`. Brief dự đoán bước đỏ là lỗi biên dịch; vì test chỉ gọi HTTP nên đỏ là lỗi chạy (bảng `unit_item` chưa có).
**Còn treo:**
- Ngừng dùng phòng chưa kiểm hợp đồng đang chạy (cần bản sao hợp đồng từ leasing-service, kế hoạch 2).
- Phát lại đọc toàn bộ vào bộ nhớ trong một giao dịch và nạp đồ đạc từng phòng một; đủ cho vài trăm phòng, cần chia lô nếu lớn hơn nhiều.
- Hibernate ghi log `WARN ... SQLState: 23505` mỗi lần trùng mã hay villa đã có đơn vị (lỗi người dùng bình thường). Có thể hạ mức log `org.hibernate.orm.jdbc.error` nếu thấy ồn.  (Đã tắt ở kế hoạch 2b, việc 1.)
**Sửa sau review:** `UnitUpserted` và `UnitItemsReplaced` dùng chung dãy số của phòng, mỗi loại mang một phần trạng thái. Bổ sung quy tắc cho bên nhận: lưu số đã áp dụng riêng cho từng cặp (`aggregateId`, loại sự kiện) rồi so với đúng số đó. Nếu chỉ giữ một số cho mỗi phòng, `UnitUpserted` v2 đến trước sẽ làm `UnitItemsReplaced` v1 bị bỏ. Ghi trong `property-service.md`, `libs-events.md`, `libs-common.md` và Javadoc của `EventEnvelope`, `VersionGuard`. Không đổi hành vi.

## Task 9: Gateway (2026-11-28)
**Đã làm:** gateway Spring Cloud Gateway (WebFlux) cổng 8080: route `/api/<dịch vụ>/**` (bỏ hai đoạn đầu) và `/public/<dịch vụ>/**` (thành `/public/**`) cho `property` và bốn dịch vụ sắp có; kiểm mã JWT (chữ ký, hạn, issuer) cho mọi đường dẫn trừ `/public/**` và `/actuator/health/**`; CORS từ `BMY_WEB_ORIGIN`; lỗi problem+json (`UNAUTHENTICATED`, `ROUTE_NOT_FOUND`, `UPSTREAM_UNAVAILABLE`, `INTERNAL_ERROR`); hết giờ kết nối 2 giây, chờ phản hồi 30 giây. Tài liệu: `docs/dich-vu/gateway.md`.
**Cách chạy và kiểm:** `./mvnw -q -pl services/gateway verify`: 23 test đạt (`GatewayRoutingTest` 16, `GatewayBackendDownTest` 2, `GatewayTimeoutTest` 1, `GatewayStartupTest` 4). Không cần Docker.
**Quyết định:**
- Route dựng bằng mã (`RouteConfig`) từ bảng `bmy.gateway.services` trong `application.yml`, không khai route trong YAML: để dịch vụ chưa có địa chỉ thì không có route (404 `ROUTE_NOT_FOUND`) mà gateway vẫn khởi động. Thêm dịch vụ chỉ là thêm một dòng cấu hình. `property` bắt buộc: thiếu `BMY_PROPERTY_URL` thì không khởi động.
- Hai chuỗi bảo mật: chuỗi mở (`/public/**`, `/actuator/health/**`) không bật resource server, nên tiêu đề `Authorization` trên đường công khai đi nguyên tới dịch vụ mà gateway không kiểm (nếu bật, mã hỏng trên đường công khai sẽ thành 401 ở gateway).
- Kiểm mã dùng bộ giải mã của Spring Boot dựng từ `issuer-uri` và `jwk-set-uri`, như dịch vụ. Hai biến có mặc định rỗng trong YAML để kiểm của `SecurityConfig` báo lỗi tiếng Việt nêu tên biến (thay cho lỗi "Could not resolve placeholder").
- 401 giữ tiêu đề `WWW-Authenticate` của Spring: gọi `BearerTokenServerAuthenticationEntryPoint` trên phản hồi bọc bỏ bước kết thúc, rồi ghi thân problem+json.
- CORS làm trong chuỗi bảo mật (`CorsConfigurationSource`), không dùng `globalcors` của Gateway, để yêu cầu thăm dò được trả lời trước bước kiểm mã. Không có nguồn nào thì mọi yêu cầu gọi chéo bị 403.
- `UpstreamErrorHandler` là `ErrorWebExceptionHandler` thứ tự `-2`. Nhận ra lỗi phía sau qua chuỗi nguyên nhân (`ConnectException`, `UnknownHostException`, `PrematureCloseException`, các loại `TimeoutException`) và qua `ResponseStatusException` 504/503 (Gateway gói hết giờ chờ phản hồi thành 504).
- Gói problem+json riêng (`ProblemWriter`) cùng dạng với `libs/common`, dùng Jackson 3 `JsonMapper.shared()`.
- Spring Boot 4.2: `WebTestClient` cần `@AutoConfigureWebTestClient` (gói `org.springframework.boot.webtestclient.autoconfigure`, artifact `spring-boot-starter-webflux-test`); `@SpringBootTest` không tự tạo nữa.
- WireMock 3.13.2 bản `standalone` chạy được với Netty và Jackson 3 của gateway, không phải thay.
- Thêm `spring-boot-starter-actuator` (chỉ mở `health`).
**Khác với kế hoạch:**
- Thêm tệp ngoài brief: `RouteConfig`, `GatewayProperties`, `ProblemWriter` (main); `TestTokens`, `GatewayTimeoutTest`, `GatewayStartupTest` (test).
- Brief dự đoán 7 test; có 23 (16 test ngoài brief, kể cả sai issuer, CORS, hết giờ, khởi động thiếu biến).
- Lớp test thêm `@AutoConfigureWebTestClient` (Spring Boot 4).
**Còn treo:**
- ~~Chưa có gateway trong Docker Compose và chưa có Dockerfile~~ *(Task 10 đã giải quyết: `services/gateway/Dockerfile`, gateway trong `infra/docker-compose.yml`.)*
- Khi dừng WireMock cuối lớp test, Reactor Netty ghi `WARN ... PrematureCloseException` cho các kết nối đang nằm trong vùng chờ; vô hại.
- Bộ lọc CORS của Spring trả 403 thân rỗng (không phải problem+json) cho nguồn không được phép.

## Task 10: Đóng gói, theo dõi và kiểm tra từ đầu đến cuối (2026-11-28)
**Đã làm:** Dockerfile hai giai đoạn cho `property-service` và `gateway` (ảnh chạy chỉ có JRE 25, người dùng không phải root, `TZ=Asia/Ho_Chi_Minh`, `-XX:MaxRAMPercentage=75`); `.dockerignore` ở thư mục gốc. Compose tách hai tệp: `infra/docker-compose.infra.yml` (hạ tầng và bộ theo dõi) và `infra/docker-compose.yml` (`include` tệp hạ tầng, thêm hai dịch vụ). Bộ theo dõi: bộ thu OpenTelemetry, Tempo (dấu vết), Prometheus (số đo), Grafana. Hai dịch vụ xuất dấu vết và số đo qua OTLP; log có `[traceId-spanId]`. Kịch bản `infra/smoke.sh`. `README.md` đầy đủ. Tài liệu: `ha-tang.md` (viết lại), thêm mục cấu hình theo dõi trong `property-service.md` và `gateway.md`.
**Cách chạy và kiểm:**
- `docker compose -f infra/docker-compose.yml up -d --build --wait`: mọi container `Healthy`.
- `bash infra/smoke.sh`: in `OK`, thoát 0, cả trên cụm sạch (bước 8 `"units":1`, bước 9 đúng 4 tin) lẫn khi chạy lại ngay sau đó (kiểm theo số đếm phát lại trả về).
- Lấy mã dấu vết từ dòng log `23505` của property-service, `curl http://localhost:3200/api/traces/<mã>` (hoặc qua Grafana): có chặng của `gateway` và `property-service`.
- `./mvnw -q verify`: đạt (events 2, common 61, property-service 57, gateway 23 test).
**Quyết định:**
- Spring Boot 4.2: dùng `spring-boot-starter-opentelemetry` (Micrometer Tracing cầu nối OpenTelemetry, bộ xuất OTLP, Micrometer OTLP). Tên thuộc tính lấy từ siêu dữ liệu trong jar: `management.opentelemetry.tracing.export.otlp.endpoint`, `management.tracing.export.otlp.enabled`, `management.otlp.metrics.export.url`/`enabled`. Xuất chỉ bật khi `BMY_OTLP_ENABLED=true`, để test và IDE không gửi đi đâu (đã kiểm: log `verify` không có lỗi nối 4318).
- Lấy mẫu 100% dấu vết: lượng yêu cầu nhỏ. Xem lại khi lên máy chủ thật.
- Gateway: `spring.reactor.context-propagation: auto` để log WebFlux có mã dấu vết; Spring Cloud Gateway tự gửi `traceparent` sang dịch vụ, không phải viết mã.
- Log để ở `docker compose logs`, không thêm Loki: giữ bộ theo dõi nhỏ. Số đo đi Prometheus bằng OTLP (`--web.enable-otlp-receiver`), không cần cấu hình đi lấy.
- Bộ thu 0.166: tên bộ xuất mới `otlp_grpc`, `otlp_http` (tên cũ `otlp`, `otlphttp` còn chạy nhưng báo lỗi thời).
- Tempo 2.10.10 (không lên 3.x, kiến trúc mới), lưu trong `/tmp` của container, giữ 24 giờ: ảnh không có shell và chạy bằng uid 10001 nên volume có tên sẽ thuộc root.
- Chỉ chạy hạ tầng bằng tệp riêng (`docker-compose.infra.yml`) thay cho profile: để lệnh `up` của brief chạy toàn bộ mà không cần cờ `--profile`.
- Dockerfile: bộ đệm Maven bằng `--mount=type=cache` của BuildKit; chép cả `services/` vì Maven đọc pom của mọi module trong danh sách. Tách jar thành lớp bằng `-Djarmode=tools extract --layers`. `-DskipTests` biên dịch cả test nhưng không chạy.
- Ảnh Temurin Alpine đã là UTF-8 (kiểm bằng `-XshowSettings:properties`); vẫn đặt rõ `-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8`. Dòng log tiếng Việt trong container đúng byte UTF-8 (kiểm bằng `grep` chuỗi có dấu). Lỗi dấu trên màn hình Windows (Task 4) là của bảng điều khiển Windows, không phải của dịch vụ.
- Gateway chạy với `--enable-native-access=ALL-UNNAMED` (Netty nạp thư viện gốc, JDK 25 cảnh báo).
- Grafana vào thẳng không đăng nhập (vai trò Admin cho khách vô danh), vì cổng chỉ mở trên 127.0.0.1 và chỉ dùng trên máy phát triển. `mem_limit` 384m (đo ~235 MB lúc chạy).
- `smoke.sh` không cần jq: tách trường JSON bằng `grep`/`sed`; thân yêu cầu gửi qua tệp (`--data-binary @tệp`) để chữ có dấu giữ nguyên byte trong Git Bash. Khai báo lại exchange `bmy.events` (giống hệt ứng dụng) trước khi gắn hàng đợi tạm. Hàng đợi tạm phải bền vì RabbitMQ 4.4 cấm hàng đợi không bền, không độc quyền; có `x-expires` 10 phút.
- Theo các nhận xét để lại từ review trước: mọi cổng hạ tầng mở trên `127.0.0.1`; MinIO ghim theo digest; `ha-tang.md` nói rõ đổi mật khẩu phải `down -v`.
**Khác với kế hoạch:**
- Thêm tệp ngoài brief: `.dockerignore`, `infra/docker-compose.infra.yml`, `infra/otel/collector.yaml`, `infra/tempo/tempo.yaml`, `infra/grafana/datasources.yaml`; sửa `pom.xml` của hai dịch vụ (starter OpenTelemetry; property-service thêm actuator vì healthcheck cần `/actuator/health`).
- Thêm Tempo và Prometheus bên cạnh bộ thu và Grafana (Grafana cần nơi lưu dấu vết và số đo).
- Bước 8, 9 của `smoke.sh` kiểm đúng nguyên văn brief trên cụm sạch; trên cụm đã có dữ liệu kiểm theo số đếm phát lại trả về.
- Bước đỏ: brief dự đoán thất bại ở bước 2; đúng vậy (`không gọi được http://localhost:8080/...`), khi hạ tầng chạy mà chưa có dịch vụ.
**Còn treo:**
- Chọn kho lưu tệp cho máy chủ thật (MinIO bản fork cộng đồng chỉ dùng trên máy phát triển).
- Tempo lưu dấu vết của mọi lần healthcheck (mỗi dịch vụ 10 giây một lần); có thể lọc bằng `ObservationPredicate` nếu thấy ồn.
- Dấu vết chưa có chặng cho truy vấn SQL và cho việc đẩy sự kiện lên RabbitMQ (tiến trình đẩy chạy ngoài yêu cầu nên là dấu vết riêng).
- Grafana chưa có bảng điều khiển dựng sẵn; dùng Explore.
- Cấu hình theo dõi cho máy chủ thật (đăng nhập Grafana, tỉ lệ lấy mẫu, nơi lưu lâu dài) để kế hoạch triển khai.

## Task 11: CI, kiểm thử, chạy thử cả cụm và đóng ảnh (2026-11-28)
**Đã làm:** `.github/workflows/ci.yml` với ba việc `test`, `smoke`, `images`; tài liệu `docs/dich-vu/ci.md`.
**Cách chạy và kiểm:** chưa chạy được trên GitHub (không đẩy mã, không có `gh`). Đã kiểm trên máy: tệp YAML đọc được (ba việc, `smoke` cần `test`, `images` cần `smoke` và chỉ chạy khi đẩy lên `main`); `./mvnw -B verify` xanh (57 test property-service, 23 test gateway); chạy đúng bước sinh `.env` trích từ chính tệp workflow, rồi `docker compose -p bmyci -f infra/docker-compose.yml up -d --build --wait`, `bash infra/smoke.sh` (in `OK`), `down -v`. `infra/.env` cũ đã sao lưu và khôi phục (so băm SHA-256 trùng); cụm đang dừng.
**Quyết định:**
- Mật khẩu cụm thử do workflow sinh ngẫu nhiên (`openssl rand -hex 16`) từ `infra/.env.example`, thay vì sửa tệp mẫu: tệp mẫu vẫn nói rõ "phải đổi", không có mật khẩu nào trong kho mã.
- Action ghim theo mã commit đầy đủ (tra bằng `git ls-remote`): checkout v7.0.1, setup-java v6.3.0, docker/login-action v4.8.0. Đóng ảnh bằng `docker build` và `docker push` thay vì thêm hai action nữa.
- Chạy thử cục bộ dùng tên dự án `bmyci` để không đụng volume dữ liệu phát triển `bmy_*`.
- Tổng `mem_limit` 4,5 GB (4 608 MiB), vừa máy 7 GB; xem `docs/dich-vu/ci.md`. *(Sửa sau rà soát toàn nhánh: trước ghi nhầm 4,6 GB.)*
- Lúc thử phát hiện lỗi trong bước kiểm của chính workflow: dòng chú thích đầu `.env.example` có chữ `CHANGE_ME`, nên kiểm "còn CHANGE_ME" phải tìm `=CHANGE_ME`. Đã sửa.
**Khác với kế hoạch:** Bước 2 đến 4 của brief (CI đỏ trên test hỏng, CI xanh, bảo vệ nhánh) chưa làm; thay bằng kiểm cục bộ và danh sách việc trong `docs/dich-vu/ci.md`.
**Còn treo:**
- Chủ dự án làm sau khi đẩy nhánh: chứng minh `test` đỏ khi sửa sai `OwnerApiTest`, chứng minh xanh, kiểm hai ảnh trên ghcr.io, bật bảo vệ nhánh `main` yêu cầu `test` và `smoke` (lệnh ở `docs/dich-vu/ci.md`). Chưa có gì trong số này được xác nhận.
- Số RAM máy chạy GitHub chưa tra lại trong tài liệu GitHub; kiểm ở lần chạy `smoke` đầu.
- Chưa chạy workflow thật, nên chưa biết thời gian chạy và các lỗi riêng của môi trường GitHub.

## Sửa sau rà soát toàn nhánh (2026-11-28)
**Đã làm:**
- property-service, đổi loại cơ sở song song với tạo phòng: `PropertyService.update` nay nạp cơ sở bằng `findLockedById` (`for update`). Trước đó nạp không khóa, kiểm "có phòng khác loại" rồi ghi; tạo phòng chỉ giữ `for share` và không tăng phiên bản cơ sở, nên lệnh `UPDATE` chờ khóa rồi vẫn thành công và để lại villa có phòng `ROOM`. Test mới `PropertyKindRaceTest`: thứ tự ép bằng chốt và `pg_stat_activity`; một yêu cầu 201, yêu cầu kia 409 `UNIT_KIND_MISMATCH`, không có phòng khác loại cơ sở.
- property-service, phát lại toàn bộ: `RepublishService.republishAll()` chạy ở `REPEATABLE READ` (không `readOnly`, vì ghi bảng chờ gửi). Trước đó ở READ COMMITTED, một lần đổi chủ xác nhận giữa câu đọc cơ sở và câu đọc phòng làm phát `UnitUpserted` ở phiên bản mới của phòng mà mang chủ cũ. Test mới `RepublishConsistencyTest` chèn lần đổi chủ đúng chỗ đó (gài vào `OutboxPublisher`).
- gateway: thêm test hồi quy cho 4 mẹo đường dẫn trên route công khai, gửi bằng socket thô (400 thân rỗng của tường lửa Spring Security, dịch vụ không bị gọi), một test đối chứng, và một test tiêu đề chuyển tiếp (`Forwarded`/`X-Forwarded-*` của client bị gỡ, `Host` là máy đích). Không phải sửa mã gateway.
- CI: `cancel-in-progress` chỉ bật cho pull request; trên `main` các lượt không bị hủy giữa chừng.
- `infra/smoke.sh`: `json_string`/`json_number` thêm `|| true` sau `grep`, để trường thiếu cho chuỗi rỗng và dòng `SAI: ...` được in (trước đó script thoát lặng lẽ mã 1).
- Tài liệu: `gateway.md` (tiêu đề chuyển tiếp, `trusted-proxies`, 503 không có nghĩa lệnh ghi chưa xảy ra, 400 thân rỗng của tường lửa); `libs-common.md` (phạm vi driver PostgreSQL); tổng `mem_limit` thống nhất 4,5 GB (4 608 MiB) ở `ci.md`, `ha-tang.md`, `README.md`; `property-service.md` (tiêu đề "Những gì STAFF không thấy", khóa khi sửa cơ sở, mức cô lập của phát lại, hai test mới); `libs-events.md` (sự kiện của các đối tượng khác nhau không có thứ tự với nhau); sửa các mục Task 2, 7, 9, 11 của nhật ký này.
**Cách chạy và kiểm:** `./mvnw -q verify` toàn kho đạt. Chi tiết đỏ/xanh của từng mục: báo cáo của đợt sửa.
**Quyết định:** Test cuộc đua dùng `@MockitoSpyBean` và gài trên đối tượng gốc bên trong proxy giao dịch (`AopTestUtils.getUltimateTargetObject`); gài qua proxy thì chính lời gài chạy qua bộ chặn giao dịch (`OutboxPublisher` đòi `MANDATORY` và ném lỗi).
**Khác với kế hoạch:** Không.
**Còn treo:** Trên `main`, GitHub chỉ giữ một lượt chờ cho mỗi nhóm `concurrency`: đẩy ba commit liên tiếp thì lượt chờ ở giữa vẫn bị thay bằng lượt mới nhất, nên commit đó không có ảnh riêng. Muốn mọi commit đều có ảnh thì phải bỏ hẳn `concurrency` cho `push` lên `main`.

## Còn treo sau kế hoạch 1 (tổng hợp, 2026-11-28)

Gom từ các vòng rà soát của từng việc và vòng rà soát toàn nhánh. Những mục này đã được cân nhắc và để lại có chủ ý.

**Làm ở đầu kế hoạch 2, trước bên nhận sự kiện đầu tiên (củng cố thư viện chung):**
- Tách điều kiện bật của phần bên nhận: hiện `IdempotentConsumer` và factory hàng đợi lỗi cùng phụ thuộc một điều kiện; dịch vụ đặt `spring.rabbitmq.listener.type=direct` sẽ mất cả hai mà không có báo lỗi.
- Hàng đợi lỗi chưa có đường phát lại dùng được: nút "Move messages" cần plugin shovel (Compose chưa bật), và chưa có số đo độ sâu hàng đợi lỗi.
- Tiến trình đẩy sự kiện: thêm `mandatory` và hàm nhận tin bị trả về, để sự kiện không có hàng đợi nào nhận được ghi log và đếm, không mất lặng lẽ; cho tiến trình đẩy một bộ lập lịch riêng, vì hiện nó dùng chung một luồng với mọi việc định kỳ khác.
- Một dòng bảng chờ gửi luôn bị RabbitMQ từ chối sẽ chặn mọi dòng sau nó; hiện chỉ lộ ra qua số đo. Cần đếm số lần thử hoặc cảnh báo.
- Chuyển `ConcurrencyHandler` (409 `CONCURRENT_UPDATE`) từ property-service vào `libs/common` để dịch vụ sau dùng chung.
- Keycloak không tới được: yêu cầu nhận 500 không theo `application/problem+json`; nên là 503. Lỗi đi qua `/error` của máy chủ cũng chưa theo định dạng chung.
- Viết test đầu cuối cho "sự kiện gửi lại chỉ xử lý một lần" và "sự kiện sai thứ tự giữ bản mới" với bên nhận thật đầu tiên; hiện mới có test ở mức thư viện.
- Gateway chuyển mọi đường dẫn dưới `/api/<dịch vụ>/**`, kể cả `/actuator/**`; nên thu hẹp còn `/api/<dịch vụ>/v*/**`.
- Bên nhận không được giả định bản sao của đối tượng cha đã có (sự kiện phòng có thể đến trước sự kiện cơ sở).

**Cần chủ dự án quyết:**
- Kho lưu tệp cho máy phát triển và máy chủ thật (đang dùng tạm `pgsty/minio`).
- Có cần thao tác "dùng lại" cho chủ nhà, cơ sở, phòng đã ngừng dùng không.
- Chống ghi đè khi hai người cùng sửa một bản ghi: hiện chỉ bắt được trong khoảng rất ngắn lúc ghi; muốn bắt cả khi một người mở biểu mẫu lâu thì yêu cầu phải mang số phiên bản.
- Mỗi commit trên `main` có cần một ảnh riêng không (xem mục trên).
- Chặn mặc định theo vai trò hoặc kiểm `aud`, trước khi vai trò `OWNER_VIEWER` và `TENANT` dùng thật.

**Để kế hoạch triển khai:**
- Cơ sở dữ liệu ngừng quá khoảng 6 giây thì mọi sự kiện đang xử lý rơi vào hàng đợi lỗi; cân nhắc thử lại lâu hơn cho lỗi kết nối và đặt cảnh báo.
- Tiến trình đẩy giữ giao dịch trong lúc chờ mạng (xác nhận tối đa 10 giây, nối tối đa 60 giây).
- Máy chủ chuyển tiếp đặt trước gateway cần `trusted-proxies`; kiểm tra sẵn sàng (readiness) nên bỏ RabbitMQ, vì dịch vụ vẫn phục vụ được khi RabbitMQ ngừng.
- Grafana đang cho vào không cần đăng nhập; dấu vết mất khi tắt cụm; ứng dụng chờ bộ thu thập khởi động.
- Giới hạn 512 MB với `MaxRAMPercentage=75` để lại khoảng 128 MB ngoài heap; theo dõi khi chạy thật.

**Nhỏ, sửa khi tiện:** thông báo kiểm tra đầu vào của `libs/common` còn tiếng Anh; danh sách cắt ở 200 dòng không báo; một số test chưa có (hai luồng cùng ngừng dùng, PUT phòng không đổi gì, thay đồ đạc đồng thời); log test còn cảnh báo của Hibernate (23505) và chữ tiếng Việt vỡ dấu trên console Windows; `argLine` của surefire không có ngoặc kép quanh đường dẫn.

**Cập nhật 2026-11-29:** nhánh đã gộp vào `main` (commit `9f35d81`) và đẩy lên GitHub. Lượt CI đầu tiên trên `main` xanh cả ba việc `test`, `smoke`, `images`. Chưa làm: chứng minh CI đỏ khi test hỏng, bật bảo vệ nhánh `main`.

## Chuẩn hóa cấu trúc gói theo tầng (2026-11-29)
**Đã làm:** đổi gói của property-service và gateway từ chia theo nghiệp vụ sang chia theo tầng, theo yêu cầu của chủ dự án. Tái cấu trúc thuần túy: chuyển tệp bằng `git mv`, sửa `package` và `import`, không đổi logic, tên bảng, migration, đường dẫn API, khóa định tuyến hay tên thuộc tính cấu hình. `libs/common` và `libs/events` giữ nguyên (chia theo khả năng).

| Gói cũ | Lớp | Gói mới |
|---|---|---|
| `vn.bmy.property.owner`, `.property`, `.unit`, `.admin` | `OwnerController`, `PropertyController`, `UnitController`, `RepublishController` | `vn.bmy.property.controller` |
| như trên | `OwnerService`, `PropertyService`, `UnitService`, `RepublishService` | `vn.bmy.property.service` |
| `vn.bmy.property.owner`, `.property`, `.unit` | `OwnerRepository`, `PropertyRepository`, `UnitRepository` | `vn.bmy.property.repository` |
| như trên | `Owner`, `OwnerKind`, `Property`, `PropertyKind`, `Unit`, `UnitKind`, `UnitItem` | `vn.bmy.property.entity` |
| như trên | `OwnerRequest`, `OwnerResponse`, `PropertyRequest`, `PropertyResponse`, `UnitRequest`, `UnitResponse`, `UnitItemRequest` | `vn.bmy.property.dto` |
| `vn.bmy.property.error` | `ConcurrencyHandler` | `vn.bmy.property.exception` |
| `vn.bmy.property` | `PropertyServiceApplication` | giữ nguyên |
| test `vn.bmy.property.owner`, `.property`, `.unit`, `.admin` | `OwnerApiTest`, `PropertyApiTest`, `UnitApiTest`, `RepublishApiTest` | `vn.bmy.property.controller` (test) |
| như trên | `OwnerConcurrencyTest`, `PropertyKindRaceTest`, `RepublishConsistencyTest` | `vn.bmy.property.service` (test) |
| `vn.bmy.gateway` | `RouteConfig`, `SecurityConfig`, `GatewayProperties` | `vn.bmy.gateway.config` |
| `vn.bmy.gateway` | `UpstreamErrorHandler`, `ProblemWriter` | `vn.bmy.gateway.exception` |

`GatewayApplication`, `ContextLoadsTest` và các test của gateway giữ ở gói gốc. Tài liệu: mục "Cấu trúc mã" mới trong `docs/dich-vu/property-service.md` và `docs/dich-vu/gateway.md`.
**Cách chạy và kiểm:** `./mvnw -q -B verify` trước và sau khi đổi, cùng số test, không test nào bị bỏ qua: `libs/common` 61, `libs/events` 2, `gateway` 29, `property-service` 59. Cần Docker.
**Quyết định:**
- Mở `public` vừa đủ cho các thành viên trước dùng được nhờ chung gói, nay khác gói: `OwnerResponse.of`, `PropertyResponse.of`, `UnitResponse.of`, `UnitResponse.items` (gọi từ `controller` và `service`); lớp `ProblemWriter` cùng `ProblemWriter.write`, `ProblemWriter.UNAUTHENTICATED`, `ProblemWriter.FORBIDDEN` (gọi từ `SecurityConfig`). Các thành viên khác giữ nguyên phạm vi: `ROUTE_NOT_FOUND`, `UPSTREAM_UNAVAILABLE`, `INTERNAL_ERROR` của `ProblemWriter` chỉ dùng trong `exception`; hàm dựng và `toValue` của `UnitItem` chỉ dùng từ `Unit` (cùng gói `entity`); `RouteConfig`, `SecurityConfig`, `UpstreamErrorHandler` vẫn là lớp phạm vi gói (Spring quét được).
- Không có tham chiếu tên gói bằng chuỗi nào cần sửa: `@SpringBootApplication` ở gói gốc quét được mọi gói con; không có `@EntityScan`, `@EnableJpaRepositories`, `@ComponentScan`, cấu hình log theo gói, hay tên lớp chính trong Dockerfile, `infra/`, CI; `AutoConfiguration.imports` chỉ thuộc `libs/common`.
- `dto` và `entity` phụ thuộc lẫn nhau (thực thể nhận `…Request`, `…Response.of` đọc thực thể), như trước khi đổi. Không tách vì việc này chỉ chuyển gói.
**Khác với kế hoạch:** kế hoạch 1 chọn chia gói theo nghiệp vụ (`owner`, `property`, `unit`, `admin`, `error`); đổi sang chia theo tầng theo yêu cầu của chủ dự án. Kế hoạch và bản thiết kế trong `docs/superpowers/` vẫn nêu cấu trúc cũ (tài liệu lịch sử, không sửa ở đây); các mục Task 7 đến Task 11 của nhật ký này cũng nêu tên tệp theo vị trí lúc đó.
**Còn treo:** kế hoạch 2 trở đi (leasing-service và các dịch vụ sau) nên theo cùng cấu trúc tầng này. Việc chuyển `ConcurrencyHandler` vào `libs/common` (mục "Còn treo sau kế hoạch 1") không đổi.

## Kế hoạch 2a, Task 1: Bên nhận: tách điều kiện bật, số đo hàng đợi lỗi, plugin shovel (2026-11-29)
**Đã làm:** Tách tự cấu hình bên nhận của `libs/common` (Q-45 mục 1 và 2) thành hai lớp bật độc lập: `ConsumerAutoConfiguration` chỉ còn `IdempotentConsumer` và `InboxCleanup`, bật khi có `JdbcTemplate` và `TransactionTemplate`, không phụ thuộc gì của RabbitMQ; `ListenerContainerAutoConfiguration` (mới, sau `RabbitAutoConfiguration`, bật khi có `ConnectionFactory`) giữ `bmyListenerContainerFactory` (thử lại 3 lần rồi sang hàng đợi lỗi, không đổi hành vi), `RabbitListenerConfigurer` đặt factory mặc định, và `DeadLetterMetrics` (mới). Đặt `spring.rabbitmq.listener.type` khác `simple` thì ứng dụng không khởi động, có thông báo rõ. `DeadLetterMetrics` đăng ký gauge `bmy.consumer.dlq.depth{queue=<tên>.dlq}` cho mọi hàng đợi `.dlq` trong các bean `Declarables`, đọc bằng `AmqpAdmin.getQueueInfo`, `NaN` kèm log `WARN` khi không đọc được. Compose bật plugin shovel qua tệp `infra/rabbitmq/enabled_plugins` gắn chỉ đọc vào `/etc/rabbitmq/enabled_plugins`, nên nút "Move messages" dùng được để phát lại hàng đợi lỗi. Hằng số `LISTENER_CONTAINER_FACTORY` giữ ở `ConsumerAutoConfiguration`, giá trị không đổi.
**Cách chạy và kiểm:** `./mvnw -q -pl libs/common -am verify -Dtest='ListenerContainerAutoConfigurationTest,DeadLetterMetricsIntegrationTest,DeadLetterIntegrationTest'` (5 test, cần Docker); `./mvnw -q -B verify` toàn kho. Plugin: `docker compose -f infra/docker-compose.infra.yml up -d --wait rabbitmq` rồi `docker compose -f infra/docker-compose.infra.yml exec rabbitmq rabbitmq-plugins list -e` có `rabbitmq_shovel` và `rabbitmq_shovel_management` (đã kiểm với tên dự án riêng `-p bmy2a`, rồi gỡ); trang hàng đợi hiện biểu mẫu "Move messages" thay cho lời nhắc bật plugin.
**Quyết định:** Kiểm kiểu listener bằng chính thuộc tính `RabbitProperties.getListener().getType()`, không dựa vào việc thiếu `SimpleRabbitListenerContainerFactoryConfigurer`: Spring Boot 4.2 dựng configurer kiểu simple với mọi kiểu listener (chỉ factory của Boot phụ thuộc kiểu; đã đọc mã byte của `RabbitAnnotationDrivenConfiguration`). Thiếu configurer vẫn được coi là lỗi cấu hình như trên.
**Khác với kế hoạch:** Brief nói "không có configurer (kiểu `direct`) thì ném lỗi"; làm theo kiểu đó thì test `directListenerTypeFailsStartupWithClearMessage` không đạt (ứng dụng khởi động bình thường), nên đổi sang đọc thuộc tính như trên. Cũng vì vậy, mô tả của Q-45 mục 1 ("đặt `direct` sẽ mất cả `IdempotentConsumer` lẫn factory") không đúng với Boot 4.2: trước khi sửa, đặt `direct` thì cả hai vẫn có, factory của thư viện (kiểu simple) vẫn là factory mặc định, và thuộc tính `direct` bị bỏ qua lặng lẽ; nay thì báo lỗi khi khởi động.
**Còn treo:** Không.

## Kế hoạch 2a, Task 2: Tiến trình đẩy: `mandatory`, đếm lần thử, bộ lập lịch riêng (2026-11-29)
**Đã làm:** Củng cố `OutboxRelay` của `libs/common` (Q-45 mục 3 và 4). Migration chung `V0_3__outbox_attempts.sql` thêm hai cột `attempts int not null default 0` và `last_error text null` vào `outbox_event`. Mỗi lần gửi một dòng thất bại (lỗi gửi, bị từ chối, hết giờ xác nhận), trong cùng giao dịch của lượt: `attempts + 1`, `last_error` (tối đa 1000 ký tự), log `ERROR` có `eventId`, routing key, số lần thử mới; lượt dừng như cũ, dòng lỗi không bị bỏ qua. Tin gửi với cờ `mandatory`; tin không có hàng đợi nào nhận (đọc ở `CorrelationData.getReturned()` sau khi có xác nhận) được log `WARN`, đếm vào counter `bmy.outbox.returned{routing_key}` và vẫn ghi `sent_at`. Gauge mới `bmy.outbox.max.attempts`. Hàm dựng mới `OutboxRelay(JdbcTemplate, RabbitTemplate, TransactionTemplate, MeterRegistry)` đòi publisher confirm `CORRELATED` và publisher returns (thiếu thì `IllegalStateException` nêu `spring.rabbitmq.publisher-returns=true`), rồi bật `mandatory` trên template. Tự cấu hình: `BeanPostProcessor` (đổi tên thành `bmyOutboxPublisherConfirmsAndReturns`) bật thêm publisher returns trên `CachingConnectionFactory`; bean `OutboxRelay` dùng `RabbitTemplate` riêng dựng từ `ConnectionFactory`, template dùng chung của Boot không đổi; lịch đẩy chạy trên `ThreadPoolTaskScheduler` riêng một luồng (tiền tố `bmy-outbox-relay-`), không phải bean `TaskScheduler`, gói trong `OutboxAutoConfiguration.OutboxRelaySchedule` (`SmartLifecycle`): bắt đầu khi ngữ cảnh dựng xong, dừng khi ngữ cảnh đóng, chờ lượt đang chạy tối đa 15 giây.
**Cách chạy và kiểm:** `./mvnw -q -pl libs/common -am verify -Dtest='Outbox*'` (9 test: `OutboxIntegrationTest` 5, `OutboxRelayFailureIntegrationTest` 2, `OutboxRelayScheduleIntegrationTest` 1, `OutboxCleanupIntegrationTest` 1; cần Docker); `./mvnw -q -B verify` toàn kho. Đã kiểm `OutboxRelayScheduleIntegrationTest` đỏ khi lịch đẩy còn chạy trên bộ lập lịch mặc định (`SchedulingConfigurer`), xanh với bộ lập lịch riêng.
**Quyết định:**
- Tin bị trả về vẫn ghi `sent_at` (người viết kế hoạch chọn): không có bên nhận là trạng thái hợp lệ, dịch vụ ra đời sau nạp bằng phát lại toàn bộ; giữ dòng lại thì nó chặn mọi dòng sau mãi mãi.
- Không giới hạn số lần thử: dòng lỗi vẫn chặn các dòng sau (giữ thứ tự, không mất sự kiện), nhưng nay lộ ra qua `bmy.outbox.max.attempts`, `last_error` và log `ERROR`.
- `OutboxRelay` đặt một `ReturnsCallback` rỗng trên template riêng của nó: tin trả về đã được xử lý qua `CorrelationData`; không có callback thì `RabbitTemplate` ghi thêm cảnh báo "Returned message but no callback available" cho cùng tin. (Spring AMQP 4.2 vẫn bật `mandatory` khi không có callback nếu `CorrelationData` có `id`; đã đọc mã byte của `RabbitTemplate.send`.)
- Bộ lập lịch là `SmartLifecycle` pha mặc định (cuối cùng khi bắt đầu, đầu tiên khi dừng), nên dừng trước `CachingConnectionFactory` và database; chờ tối đa 15 giây, lâu hơn 10 giây chờ xác nhận.
- `OutboxRelayScheduleIntegrationTest` có `@DirtiesContext`: ngữ cảnh của nó bật lịch đẩy trên cùng database với mọi test khác, không được để lại trong bộ nhớ đệm.
**Khác với kế hoạch:**
- Brief dự liệu đúng: giá trị `bmy.outbox.relay-enabled=false` trong `@DynamicPropertySource` của `IntegrationTestBase` thắng giá trị `true` trong `@DynamicPropertySource` của lớp con (test lịch vẫn đỏ sau khi đã có bộ lập lịch riêng; chỉ chuyển thuộc tính, không đổi gì khác, thì xanh). Đã chuyển `bmy.outbox.relay-enabled=false` sang `@SpringBootTest(properties = ...)` của `IntegrationTestBase`, như hai thuộc tính bảo mật; test xanh.
- Test `unroutableEventIsLoggedCountedAndMarkedSent` chỉ gỡ liên kết `#` của `TestQueue` thuộc ngữ cảnh đang chạy. `TestQueue` của ngữ cảnh khác trong bộ nhớ đệm không cản: Spring Framework 7 tạm dừng ngữ cảnh khi chuyển ngữ cảnh, `CachingConnectionFactory` (một `SmartLifecycle`) đóng kết nối, RabbitMQ xóa hàng đợi độc quyền. Đã kiểm bằng `rabbitmqctl list_bindings` khi chạy sau `ProblemHandlerIntegrationTest`.
**Còn treo:** Không. (Mục "Tiến trình đẩy: thêm `mandatory`..." và "Một dòng bảng chờ gửi luôn bị RabbitMQ từ chối..." của phần "Còn treo sau kế hoạch 1" đã xong ở task này.)

## Kế hoạch 2a, Task 3: Định dạng lỗi: xung đột ghi và đường `/error` (2026-11-29)
**Đã làm:** (Q-45 mục 5 và nửa sau mục 6.) `ConcurrencyHandler` chuyển từ property-service vào `libs/common` (gói `error`), kèm `JpaOptimisticLockHandler` cho `jakarta.persistence.OptimisticLockException` (chỉ đăng ký khi có lớp JPA). `Problems.CONCURRENT_UPDATE` và `Problems.concurrentUpdate()` (409). Mới `ProblemErrorController` (ánh xạ `${server.error.path:/error}`): lỗi qua lượt chuyển `/error` của bộ chứa servlet ra problem+json có `code = Problems.codeFor(status)`, `detail` tiếng Việt chung, `instance` là đường dẫn gốc; `BasicErrorController` lùi lại. `ProblemAutoConfiguration` chạy trước `ErrorMvcAutoConfiguration` và đăng ký các bean mới. Chuỗi lọc bảo mật cho phép `DispatcherType.ERROR` (`permitAll`, đứng đầu). Xóa `ConcurrencyHandler` của property-service (gói `exception` của dịch vụ nay trống, bỏ khỏi tài liệu). Đường thử `/v1/stale`, `/v1/stale-jpa`, `/public/send-error` trong `TestApplication`. Tài liệu: `docs/dich-vu/libs-common.md` (mã `CONCURRENT_UPDATE`, mục "Xung đột ghi" và "Đường /error"), `docs/dich-vu/property-service.md`.
**Cách chạy và kiểm:** `./mvnw -q -pl libs/common -am verify -Dtest='ConcurrencyHandlerIntegrationTest,ErrorPathIntegrationTest,ProblemHandlerIntegrationTest,SecurityIntegrationTest'`; `./mvnw -B -pl services/property-service -am clean verify` (59 test, gồm `OwnerConcurrencyTest`); `./mvnw -q -B verify` toàn kho. Đỏ trước khi sửa: 409 thành 404/500 (chưa có handler), lỗi `/error` thành 401 (lượt chuyển `ERROR` bị đòi đăng nhập).
**Quyết định:**
- Bean `ProblemErrorController` đặt tên `problemErrorController` (tên mặc định của `@Controller` được quét): ứng dụng thử quét gói `vn.bmy.common` nên nếu khác tên sẽ có hai bean cùng ánh xạ `/error` (lỗi "Ambiguous mapping"). Ứng dụng thật quét gói của dịch vụ nên không gặp.
- `ProblemErrorController` ghi thẳng bằng `Problems.write`, không trả `ResponseEntity`, để không phụ thuộc đàm phán nội dung theo tiêu đề `Accept`.
**Khác với kế hoạch:** Thử đầu tiên dùng `@RequestMapping` ở mức lớp thay `@Controller` để tránh bị quét; Spring MVC 7 không nhận lớp đó là bộ điều khiển (đường `/error` trả 404 do `ProblemHandler`), nên quay lại `@Controller` kèm cách đặt tên bean như trên.
**Còn treo:** Không. (Mục chuyển `ConcurrencyHandler` vào `libs/common` của "Còn treo sau kế hoạch 1" đã xong.)

## Kế hoạch 2a, Task 4: Bảo mật: chặn mặc định theo vai trò, 503 khi không tới được Keycloak (2026-11-29)
**Đã làm:** (Q-40 và nửa đầu Q-45 mục 6.) Chuỗi lọc chung `bmySecurityFilterChain` đổi thứ tự luật: lượt chuyển `ERROR` cho qua; `/actuator/health/**`, `/public/**` cho qua; luật của mọi bean `BmyAuthorizationRules` (theo `@Order`); `/v1/**` → `hasAnyRole("ADMIN", "STAFF")`; còn lại → đã đăng nhập. Interface mới `BmyAuthorizationRules` (cách duy nhất để mở một đường `/v1/**` cho `OWNER_VIEWER`, `TENANT`). Bộ lọc mã Bearer được gắn `AuthenticationFailureHandler` qua `withObjectPostProcessor`: `AuthenticationServiceException` (không tải được khóa ký) → 503 `AUTH_UNAVAILABLE` problem+json, log `WARN` kèm nguyên nhân; lỗi xác thực khác → entry point 401 như cũ. `Problems.AUTH_UNAVAILABLE`, `Problems.authUnavailable()`. Test: `SignedTestTokens` (khóa RSA thử, hàm ký, máy chủ khóa `JwkServer`, tách từ `RealTokenIntegrationTest`), `AuthUnavailableIntegrationTest` (3), thêm 6 test vào `SecurityIntegrationTest` và 4 test mã thật vào `RealTokenIntegrationTest`; `TestApplication` có `GET /v1/owner-view/ping` và bean `ownerViewRules` mở nó cho `OWNER_VIEWER`. Tài liệu: `docs/dich-vu/libs-common.md` (thứ tự luật, cách mở đường, mục 503, mã `AUTH_UNAVAILABLE`), `CLAUDE.md` (bỏ "chặn mặc định" khỏi điểm còn mở, giữ "chưa kiểm `aud`").
**Cách chạy và kiểm:** `./mvnw -q -pl libs/common -am verify -Dtest='SecurityIntegrationTest,AuthUnavailableIntegrationTest,RealTokenIntegrationTest'` (34 test); `./mvnw -B clean verify` toàn kho. Đỏ trước khi sửa: mã `OWNER_VIEWER`, `TENANT`, không vai trò nhận 200 trên `/v1/ping` (cả `TestJwt` lẫn mã ký thật); `/v1/owner-view/ping` cho `STAFF` 200; mã hợp lệ khi `jwk-set-uri` trỏ cổng đóng ném `AuthenticationServiceException` ra khỏi chuỗi lọc (máy chủ thật trả 500).
**Rà test gọi `/v1/**` bằng mã không có `ADMIN`/`STAFF`:** không có test nào của `libs/common` hay property-service phải sửa (mọi lời gọi `/v1/**` có mã đều dùng `ADMIN` hoặc `STAFF`; mọi API của property-service đã có `@PreAuthorize` với hai vai trò này).
**Quyết định:**
- (Bản đầu, đã thay ở "Sửa sau review") Ngoài `/v1/**` (actuator trừ health, đường lạ) chỉ đòi đăng nhập, như thứ tự luật của brief.
- 503 bắt mọi `AuthenticationServiceException` từ bộ lọc Bearer, gồm cả bộ khóa hỏng (Spring đổi `JwtException` không phải `BadJwtException` thành lỗi này); mã sai dạng, sai chữ ký, hết hạn, sai issuer là `BadJwtException` → 401. Mã gửi tới `/public/**` lúc Keycloak chết cũng 503 (bộ lọc kiểm mã trước luật đường dẫn).
- Log `WARN` có kèm ngoại lệ (cả chuỗi nguyên nhân), mỗi yêu cầu một dòng khi Keycloak chết.
**Khác với kế hoạch:** Không. Cách gắn bằng `withObjectPostProcessor` chạy đúng như brief: `OAuth2ResourceServerConfigurer.configure` đặt entry point cho bộ lọc rồi mới gọi `postProcess`, nên bộ xử lý lỗi của thư viện không bị ghi đè (đã đọc mã nguồn 7.1.2 và kiểm bằng test). `ObjectPostProcessor` là lớp ẩn danh có kiểu `ObjectPostProcessor<BearerTokenAuthenticationFilter>` (`postProcess` là phương thức generic nên không viết bằng lambda được; bộ hậu xử lý gộp của Spring chọn đối tượng theo kiểu tham số này, nên nó không chạm `JwtAuthenticationProvider` cũng đi qua `postProcess`).
**Còn treo:** Chưa kiểm `aud` (giữ trong `CLAUDE.md`). (Mục "Keycloak không tới được..." và "Chặn mặc định theo vai trò..." của "Còn treo sau kế hoạch 1" đã xong ở Task 3 và task này, trừ phần `aud`.)
**Sửa sau review:** Theo phán quyết của người điều phối về một phát hiện của reviewer, chặn mặc định nay phủ **mọi đường dẫn**, không chỉ `/v1/**`. Lý do: ngoài `/v1/**`, mã hợp lệ nào cũng qua (cả `TENANT`, `OWNER_VIEWER`, mã không vai trò), nên một bộ điều khiển `/v2/**` sau này hay một đường actuator mới mở (như `prometheus`) sẽ hở cho `TENANT` nếu quên `@PreAuthorize`, đúng lỗi mà Q-40 muốn chặn. Luật cuối cùng, sau các bean `BmyAuthorizationRules`, là `anyRequest().hasAnyRole("ADMIN", "STAFF")`; bỏ luật `/v1/**` riêng (một luật, không hai). Đường mở giữ nguyên: `/public/**`, `/actuator/health/**`, lượt chuyển `ERROR`. Test: `pathOutsideV1NeedsOnlyAuthentication` thay bằng `pathOutsideV1IsDeniedByDefaultToo` (`/v2/ping`, `/actuator/info`: `TENANT` và mã không vai trò bị 403 `FORBIDDEN`, `STAFF` 200 trên `/v2/ping`), thêm cùng trường hợp với mã ký thật ở `RealTokenIntegrationTest`, và `v1MatcherEdgesAreDeniedForTenant` (`/v1`, `/v1/ping/` → 403). `TestApplication` có thêm `GET /v2/ping`. Đỏ trước khi sửa: hai test `pathOutsideV1IsDeniedByDefaultToo` nhận 200; test biên đạt ngay (giữ làm test chống thoái lui). `./mvnw -q -B clean verify` toàn kho xanh: events 2, libs/common 87, property-service 59, gateway 29; không test nào của property-service hay gateway phải sửa.

## Kế hoạch 2a, Task 5: Gateway chỉ chuyển đường có phiên bản (2026-11-29)
**Đã làm:** (Q-45 mục 8.) Route `<tên>-api` của `RouteConfig` đổi mẫu từ `/api/<tên>/**` sang `/api/<tên>/{version:v[0-9]+}/**`, vẫn `stripPrefix(2)`; route `-public` giữ nguyên. Đường khác dưới `/api/<tên>/` (như `/api/property/actuator/health`) không còn tới dịch vụ: 404 `ROUTE_NOT_FOUND` khi có mã, 401 khi không. Đã rà kho: `infra/smoke.sh`, README và tài liệu chỉ gọi gateway qua `/api/property/v1/...`.
**Cách chạy và kiểm:** `./mvnw -q -pl services/gateway verify` (37 test, không cần Docker). Thêm 8 test vào `GatewayRoutingTest` (30 test): 4 của brief, một test không mã → 401, và 3 mẹo đường dẫn (`/api/property/v1/../actuator/env` và hai biến thể mã hóa) gửi bằng socket thô, đều 400 do tường lửa, dịch vụ không bị gọi.
**Quyết định:** Không đổi gì ở bảo mật: chuỗi cần mã vẫn khớp mọi thứ, nên đường không có route vẫn đòi mã trước (401 trước 404).
**Khác với kế hoạch:** Không.
**Còn treo:** Không.

## Kế hoạch 2a, Task 6: Lưu tệp qua giao thức S3 (`FileStorage`) (2026-11-29)
**Đã làm:** (Q-42, Q-43.) Gói mới `vn.bmy.common.files` trong `libs/common`: interface `FileStorage` (khóa mới `<prefix>/<loại>/<uuid>`, ký đường `PUT` kèm `Content-Type` và `Content-Length`, ký đường `GET`, `stat`, `delete`), cài đặt `S3FileStorage` (AWS SDK cho Java v2, path-style; `S3Client` nối `endpoint`, `S3Presigner` ký theo `public-endpoint`), `FilesProperties` (`bmy.files.*`, `toString` che khóa bí mật), `UploadPolicy` (giới hạn kiểu và kích thước theo loại tệp; mã `FILE_KIND_UNKNOWN`, `FILE_TYPE_NOT_ALLOWED`, `FILE_SIZE_INVALID`, `FILE_TOO_LARGE` thêm vào `Problems`), `PresignedUpload`, `StoredFile`, `FileStorageAutoConfiguration` (bật khi có lớp `S3Client` và `bmy.files.endpoint`; thiếu `access-key`, `secret-key`, `prefix` thì không khởi động, lỗi nêu tên thuộc tính). POM cha nhập BOM `software.amazon.awssdk:bom` 2.59.11 (bản mới nhất trên Maven Central, tra 2026-11-29; ghi trong `README.md`); `libs/common` khai `software.amazon.awssdk:s3` **optional**, loại `netty-nio-client`. Tài liệu: mục "Lưu tệp" trong `docs/dich-vu/libs-common.md`, `ha-tang.md`, `CLAUDE.md` (điểm còn mở về kho tệp).
**Cách chạy và kiểm:** `./mvnw -q -pl libs/common -am verify -Dtest='UploadPolicyTest,S3FileStorageIntegrationTest,FileStorageAutoConfigurationTest'` (21 test, cần Docker); `./mvnw -B clean verify` toàn kho: events 2, libs/common 108, property-service 59, gateway 37. `./mvnw -pl services/property-service dependency:tree -Dincludes=software.amazon.awssdk` rỗng: dịch vụ không dùng tệp không kéo SDK. Thử ngược (đã hoàn lại): bỏ `contentType`/`contentLength` khỏi yêu cầu ký thì `uploadWithOtherSizeIsRejectedByStore` và `uploadWithOtherContentTypeIsRejectedByStore` đỏ (kho nhận 200), tức chính chữ ký là thứ chặn.
**Quyết định:**
- Hai tiền đề của brief đúng với SDK 2.59.11 và `pgsty/minio` đang ghim: `S3Presigner.presignPutObject` ký `content-type` và `content-length` khi `PutObjectRequest` có hai trường này (không cần `overrideConfiguration`), và MinIO trả 403 khi `PUT` khác kích thước hay kiểu đã ký, không để lại tệp. Không có tiêu đề checksum nào bị ký thêm: `headers` đúng hai mục `content-type`, `content-length` (khẳng định trong test).
- `presignUpload` ném `IllegalStateException` nếu chữ ký thiếu `content-type` hay `content-length`: một bản SDK sau đổi cách ký sẽ lỗi ngay thay vì lặng lẽ để kho nhận tệp sai.
- Mọi phương thức nhận khóa từ chối khóa ngoài `<prefix>/` hoặc chứa `..` (`IllegalArgumentException`): dịch vụ không đụng tệp của dịch vụ khác (6.8). `newKey` chỉ nhận tên loại gồm chữ thường, số, gạch ngang.
- `expiresAt` lấy từ `PresignedPutObjectRequest.expiration()` của SDK, không tự cộng.
- Thông điệp `FILE_TOO_LARGE` in giới hạn theo MB khi chẵn MiB (`10MB` của `DataSize` = 10 MiB → "10 MB"), không thì KB, byte.
- Máy khách HTTP đồng bộ mặc định của SDK 2.59 là `apache5-client` (không phải `apache-client`); để nguyên.
- Thêm ngoài brief, để báo cáo đủ những gì người cầm đường làm được: `uploadUrlCannotWriteOtherKey`, `uploadUrlCanBeReusedUntilExpiryForSameKeySizeAndType`, `downloadUrlLivesForDownloadTtl`, `secretKeyIsNotInToString`; thêm khẳng định vào test đầu (đúng hai tiêu đề đã ký, `X-Amz-Credential` mang mã tài khoản, khóa bí mật không có trong đường, tiêu đề, log). Tổng 21 test thay vì 17 của brief.
**Khác với kế hoạch:** Không đổi cơ chế (các tiền đề về SDK và kho đúng). Chỉ thêm test như trên; `UploadPolicy` kiểm kích thước <= 0 sau kiểu tệp, đúng thứ tự brief không quy định.
**Còn treo:**
- Đường tải lên **dùng lại được** trong 15 phút (S3 không có đường dùng một lần), ghi đè đúng khóa đó với đúng kích thước và kiểu. Bên dùng (leasing, 2b) nên khớp `stat` lúc giao diện báo xong và chấp nhận rằng tệp có thể bị thay bằng tệp cùng cỡ, cùng kiểu trong hạn ấy; hoặc chép sang khóa mới khi gắn nếu cần bất biến.
- Mã tài khoản kho (`access-key`, không phải khóa bí mật) lộ trong mọi đường đã ký (`X-Amz-Credential`), là cách ký SigV4. Máy chủ thật: mỗi dịch vụ một tài khoản, quyền hẹp trong tiền tố (kế hoạch triển khai).
- Kho chỉ kiểm `Content-Type` khai trong tiêu đề, không kiểm nội dung tệp thật là ảnh hay PDF.
- Chọn kho cho máy chủ thật: kế hoạch triển khai (Q-42).
**Sửa sau review:** (vòng 1; phán quyết của người điều phối thắng brief ở chỗ đổi API.)
- *Giới hạn tệp áp khi ký.* `S3FileStorage` giữ một `UploadPolicy` dựng từ `bmy.files.kinds`; `presignUpload` đọc loại từ khóa rồi tự gọi `check` trước khi ký, nên không ký được đường cho loại lạ, kiểu ngoài danh sách (ví dụ `text/html`) hay tệp vượt giới hạn dù dịch vụ quên gọi `check` (trước đây ký được tới 5 GB, kiểu bất kỳ). Kiểu được ký là kiểu đã chuẩn hóa (`UploadPolicy.normalize`: bỏ khoảng trắng, chữ thường), nên `StoredFile.contentType` luôn nằm trong danh sách cho phép. `check` vẫn công khai để dịch vụ trả 400 sớm.
- *Dạng khóa.* Mọi phương thức nhận khóa so với `^<prefix>/<loại>/<uuid>$` (loại `[a-z0-9][a-z0-9-]*`, UUID chữ thường 36 ký tự) thay cho kiểm "bắt đầu bằng `<prefix>/`, không có `..`". Test không container mới `S3FileStorageTest` (11): tiền tố khác, `leasing-x/…` với tiền tố `leasing`, `..`, sai dạng (cả bốn phương thức); `newKey("../x")`, `newKey("A")`...; bốn lời từ chối của chính sách do `presignUpload` tự ném; kiểu được ký đã chuẩn hóa.
- *Ghi một lần.* Kiểm trước trên container: `pgsty/minio` đang ghim **có** tôn trọng `If-None-Match: *` khi `PUT` qua đường đã ký (lần hai 412). Vì vậy chữ ký nay gồm `ifNoneMatch("*")`, `if-none-match` nằm trong danh sách tiêu đề bắt buộc phải được ký, `headers` của `PresignedUpload` có ba mục (`content-type`, `content-length`, `if-none-match`); giao diện gửi `If-None-Match: *`. Test `uploadUrlCanBeReusedUntilExpiryForSameKeySizeAndType` thay bằng `uploadUrlIsWriteOnce` (200 rồi 412, tệp giữ bản đầu), thêm `existingFileCannotBeOverwrittenByNewSignature` (đường ký mới cho khóa đã có tệp: 412) và `droppingIfNoneMatchHeaderIsRejected`. Khác dự đoán: bỏ tiêu đề đã ký thì MinIO trả **400** `AccessDenied` ("There were headers present in the request which were not signed"), không phải 403; test khẳng định đúng mã đó và không có tệp. Mục "Còn treo" về đường dùng lại được ở trên đã đóng.
- *Kiểm cấu hình lúc khởi động.* Loại thiếu `max-size` (hay không dương) hoặc `content-types` rỗng, tên loại không hợp lệ, tiền tố không khớp `[a-z0-9-]+`: không khởi động, lỗi nêu tên thuộc tính (trước đây loại thiếu `max-size` thành giới hạn 0 byte). Thêm 3 test vào `FileStorageAutoConfigurationTest` (7).
- Lệnh: `./mvnw -B -pl libs/common -am clean verify -Dtest='UploadPolicyTest,S3FileStorageIntegrationTest,FileStorageAutoConfigurationTest,S3FileStorageTest'` (37 test); `./mvnw -q -B clean verify` toàn kho: events 2, libs/common 124, property-service 59, gateway 37. Đỏ trước khi sửa: 13 lỗi (412/403 nhận 200, bốn lời từ chối không ném, kiểu ký giữ nguyên `" IMAGE/JPEG "`, ba lỗi cấu hình không chặn); các test cô lập khóa đạt ngay vì phần kiểm đã có, chỉ thiếu test.
- Còn lại cho bên dùng (ghi trong `libs-common.md`): sinh khóa ở dịch vụ bằng `newKey`, không ký khóa do giao diện gửi; `stat` và khớp lúc báo xong; dọn bản ghi "chờ" quá 24 giờ; CORS của kho phải cho phép tiêu đề `If-None-Match`.

## Kế hoạch 2a, Task 7: Dùng lại chủ nhà, cơ sở, phòng (2026-11-29)
**Đã làm:** (Q-46.) Ba đường `POST /v1/owners/{id}/reactivate`, `/v1/properties/{id}/reactivate`, `/v1/units/{id}/reactivate`, chỉ `ADMIN`, trả 200 với `OwnerResponse`, `PropertyResponse`, `UnitResponse`. Thực thể có `reactivate()`; dịch vụ `OwnerService.reactivate`, `PropertyService.reactivate`, `UnitService.reactivate`. Đang dùng rồi: 200, không ghi, không sự kiện, phiên bản giữ nguyên. Có đổi: `active=true`, phiên bản +1, phát `OwnerUpserted`, `PropertyUpserted`, `UnitUpserted` (mang `ownerId` của cơ sở). Không dây chuyền. Mã mới `PARENT_INACTIVE` (409): "Chủ nhà của cơ sở đang ngừng dùng", "Cơ sở của phòng đang ngừng dùng". Villa đã có đơn vị khác đang dùng: `VILLA_ALREADY_HAS_UNIT` (nhận diện bằng tên chỉ mục `unit_villa_single_active_uq`, cùng `translate` với tạo phòng). Sửa bản thiết kế 7.1 (đoạn "Dùng lại"), `docs/nghiep-vu/10-tai-san-va-chu-nha.md`, `docs/dich-vu/property-service.md`, bỏ điểm còn mở trong `CLAUDE.md`.
**Cách chạy và kiểm:** `./mvnw -q -pl services/property-service -am verify -Dtest='ReactivateApiTest,UnitReactivateRaceTest'` (9 + 2 test); `./mvnw -B -pl services/property-service -am clean verify`: 70 test (59 cũ + 11).
**Quyết định:**
- Khóa: dùng lại chủ nhà `for update` (như ngừng dùng). Dùng lại cơ sở: `for update` dòng cơ sở rồi `for share` dòng chủ nhà (`OwnerService.requireShared`, không đòi còn dùng để dịch vụ tự trả `PARENT_INACTIVE`), nên ngừng dùng chủ nhà song song phải chờ rồi thấy cơ sở đang dùng. Dùng lại phòng: `for share` dòng cơ sở qua `PropertyService.requireParentActive`, cùng khóa với tạo phòng, nên ngừng dùng cơ sở (giữ `for update`) song song phải chờ rồi thấy phòng đang dùng (409 `HAS_ACTIVE_CHILDREN`); ngược lại cơ sở đã ngừng thì dùng lại phòng nhận `PARENT_INACTIVE`. Không bao giờ có phòng đang dùng dưới cơ sở đã ngừng. Test hai luồng `reactivateUnitRacingPropertyDeactivationNeverLeavesActiveUnitUnderInactiveProperty` theo kiểu `PropertyKindRaceTest`.
- Phòng không khóa trước dòng phòng (như `deactivate`); hai lần dùng lại cùng một phòng song song được khóa lạc quan chặn (409 `CONCURRENT_UPDATE`).
- `requireParentActive` là phương thức riêng chứ không dùng lại `requireActive`, vì `requireActive` trả `PROPERTY_INACTIVE` (không đổi mã cũ).
- Không có bước dùng lại nào dùng ép tăng phiên bản: `active` đổi nên thực thể bẩn, phiên bản tăng đúng 1.
**Khác với kế hoạch:** Không. Bản thiết kế 7.1 không có câu "Không có đường bật lại" nên thêm đoạn "Dùng lại" thay vì sửa câu. Thêm một test ngoài brief (cuộc đua dùng lại phòng với ngừng dùng cơ sở).
**Còn treo:** Màn hình `docs/man-hinh/21-propertyedit.md` đã ghi "Ngừng dùng phòng, hoặc dùng lại"; chưa có mã giao diện nên không sửa. Chưa có dùng lại dây chuyền (không cần theo Q-46).

## Kế hoạch 2a, Task 8: Khung leasing-service (2026-11-29)
**Đã làm:** Module `services/leasing-service` (artifact `vn.bmy:leasing-service`, thêm vào POM cha sau `property-service`): `LeasingServiceApplication`, `application.yml` (cổng 8102, `leasing_db`, theo dõi và bảo mật như property-service), `Dockerfile` (chép của property-service), `ContextLoadsTest`, `src/test/resources/application.properties` (`bmy.consumer.retry-initial=10ms`). POM bỏ `spring-boot-starter-data-jpa` và `ddl-auto`, driver PostgreSQL phạm vi `runtime`, thêm `awaitility` (test). Compose: khối `leasing-service` (`mem_limit: 512m`, không mở cổng, healthcheck), gateway nhận `BMY_LEASING_URL`. CI: vòng `images` thêm `leasing-service`; việc `smoke` không đổi vì dựng cả Compose. Tài liệu: `leasing-service.md` mới; `ha-tang.md`, `gateway.md`, `ci.md`, `README.md` sửa (bảng dịch vụ, cổng, biến; tổng `mem_limit` 5 GB = 5 120 MiB: hạ tầng 3 584 + ba dịch vụ 1 536, đã cộng lại từ `docker compose config`).
**Cách chạy và kiểm:** `./mvnw -B -pl services/leasing-service -am clean verify`: libs/common 124 test, leasing-service 1 (`ContextLoadsTest`). Cụm dựng riêng `docker compose -p bmy2a ... up -d --build --wait`: mọi container `healthy`; `GET /api/leasing/v1/khong-co` với mã admin trả 404 `NOT_FOUND` từ leasing-service; `infra/smoke.sh` in `OK`; log có `Started LeasingServiceApplication`, lượt Flyway chung áp 3 migration, lượt của dịch vụ "No migrations found". Đã `down -v` cụm `bmy2a`. `docker build -f services/leasing-service/Dockerfile .` thành công.
**Quyết định:** Chưa có JPA ở 2a (bản sao dùng `JdbcTemplate`); không tạo gói rỗng. Cổng 8102 (kế 8101).
**Khác với kế hoạch:** Không.
**Còn treo:** `images` chưa chạy trên GitHub (như cả CI). Cụm Compose của gateway không `depends_on` leasing-service: gateway chỉ bắt buộc property.

## Kế hoạch 2a, Task 9: Bản sao chủ nhà và cơ sở (2026-11-29)
**Đã làm:** Bên nhận sự kiện đầu tiên của hệ thống. Migration `V1__property_copies.sql` (bốn bảng bản sao, không khóa ngoại, mỗi bảng một cột `version`); `MessagingConfig` khai hàng đợi `leasing.property-copy` (+ `.dlq`) gắn `OWNER_UPSERTED`, `PROPERTY_UPSERTED`; `PropertyCopyListener` (rẽ theo `type` của phong bì), `PropertyCopyService`, `OwnerCopyRepository`, `PropertyCopyRepository` (`JdbcTemplate`); `PropertyCopyController` với `GET /v1/owners/{id}`, `GET /v1/properties/{id}`; mã `OWNER_NOT_FOUND`, `PROPERTY_NOT_FOUND`. Bean test `EventSender`. Tài liệu: `docs/dich-vu/leasing-service.md`.
**Cách chạy và kiểm:** `./mvnw -q -pl services/leasing-service -am verify -Dtest=OwnerPropertyCopyTest` (12 test); `./mvnw -B -pl services/leasing-service -am clean verify`: libs/common 124, leasing-service 13 (`ContextLoadsTest` 1 + `OwnerPropertyCopyTest` 12).
**Quyết định:**
- Một hàng đợi cho cả bốn loại sự kiện của Tài sản (Task 10 thêm hai khóa).
- So phiên bản bằng một câu `insert ... on conflict do update ... where version <= excluded.version` thay vì `VersionGuard` (đọc rồi ghi): nguyên tử, cùng nghĩa (nhỏ hơn thì bỏ, bằng thì ghi đè).
- `type` lạ: `WARN` và bỏ qua, không đưa vào hàng đợi lỗi (tin vẫn được xác nhận). Tin hỏng ném lỗi để thư viện thử 3 lần rồi chuyển sang hàng đợi lỗi.
- Mỗi lần không đọc được tin, listener tự ghi một dòng `WARN` có `messageId`; test đếm đúng 3 dòng để chứng minh 3 lần thử (dòng `WARN` của Spring AMQP chỉ ghi một lần sau lần cuối).
- `EventSender` là `@Component` trong thư mục test (nằm trong gói được quét), dùng chung cho Task 10.
**Khác với kế hoạch:** Không đổi cơ chế. Thêm ba test ngoài brief: `duplicateEventIsProcessedOnce` (gửi lại cùng `eventId` sau khi sửa tay dòng; dòng giữ nguyên, `processed_event` một dấu) và `malformedMessageGoesToDlqAfterThreeAttemptsAndDoesNotBlockNext` và `envelopeWithWrongPayloadGoesToDlq` (tổng 12 thay vì 9). Bước RED chạy bằng cách tạm dời mã chính ra khỏi cây (test chỉ dùng lớp test nên không lỗi biên dịch): 12 test lỗi vì bảng `unit_items_copy` chưa có.
**Còn treo:** Phòng, đồ đạc (Task 10). Tin hỏng làm luồng nhận đứng khoảng 0,06 giây với `retry-initial=10ms` trong test, khoảng 6 giây với mặc định (đã nêu ở `libs-common.md`). Test dùng `OutputCaptureExtension` để đếm lần thử: nếu đổi câu log trong listener phải đổi test.

## Kế hoạch 2a, Task 10: Bản sao phòng và đồ đạc, phiên bản theo từng loại sự kiện (2026-11-29)
**Đã làm:** `MessagingConfig` gắn thêm `UNIT_UPSERTED`, `UNIT_ITEMS_REPLACED` vào `leasing.property-copy`. `UnitCopyRepository.upsert` (ghi `unit_copy`) và `UnitItemsCopyRepository.upsert` (ghi `unit_items_copy.items` thành `jsonb` bằng `EventJson.mapper()`), mỗi cái một câu `insert ... on conflict do update ... where <bảng>.version <= excluded.version` so với cột `version` của riêng bảng mình: quy tắc theo cặp (đối tượng, loại sự kiện). `PropertyCopyService.applyUnit`, `applyUnitItems` (thiếu `items` thì ném lỗi, tin sang hàng đợi lỗi). `GET /v1/units/{id}` trả `UnitCopyResponse` (nối trái `property_copy`, `owner_copy`, `unit_items_copy`); mã mới `UNIT_NOT_FOUND`. Hai việc từ rà soát Task 9: (a) listener rẽ qua bảng `type` → nhánh thay cho `switch`, có `handledTypes()`; test mới `PropertyCopyListenerBindingsTest` đọc mọi liên kết tới `leasing.property-copy` trong ngữ cảnh và thất bại khi khóa nào không có nhánh (hoặc ngược lại); `type` lạ thật sự vẫn `WARN` và bỏ qua. (b) Dòng log "Không đọc được tin" chỉ còn hàng đợi, `messageId`, `routingKey` và tên lớp ngoại lệ, không còn `cause.toString()` (lỗi phân tích JSON chép mẩu thân tin). `EventSender.sendRaw` trả `messageId`. Không cần migration mới: `unit_copy`, `unit_items_copy` của `V1` đã đúng hình.
**Cách chạy và kiểm:** `./mvnw -q -pl services/leasing-service -am verify -Dtest='UnitCopyTest,OwnerPropertyCopyTest,PropertyCopyListenerBindingsTest'`; `./mvnw -B -pl services/leasing-service -am clean verify`: libs/common 124, leasing-service 23 (`ContextLoadsTest` 1, `OwnerPropertyCopyTest` 12, `UnitCopyTest` 9, `PropertyCopyListenerBindingsTest` 1).
**Quyết định:**
- Đồ đạc đến trước phòng được giữ; `GET` vẫn 404 tới khi phòng về. Danh sách rỗng ghi `[]`, không bỏ qua. `items` là `null` là tin sai dạng (không ghi thành "không có đồ").
- Bảng nhánh thay `switch` để test so được tập khóa đã gắn với tập nhánh thật (không có danh sách thứ hai phải giữ khớp tay).
- Test đếm lần thử khớp cả `messageId` của đúng tin hỏng (không chỉ tiền tố câu log) và khẳng định dòng log không chứa mẩu nào của thân tin.
**Khác với kế hoạch:** Bước RED của `UnitCopyTest` không phải lỗi biên dịch như brief đoán (test chỉ dùng lớp đã có: `RoutingKeys`, sự kiện, `EventSender`) mà là 8 test thất bại lúc chạy (bản sao không được ghi; GET 404/hết giờ chờ). RED của `PropertyCopyListenerBindingsTest`: lỗi biên dịch (`handledTypes()` chưa có), rồi thất bại khẳng định khi bảng nhánh chỉ có hai loại mà hàng đợi gắn bốn. Thêm ba test ngoài brief: `olderEventOfEachTypeIsIgnoredIndependentlyOfTheOtherType`, `itemsWithoutListGoToDlq`, `ownerViewerCannotReadUnit` (`UnitCopyTest` 9 thay vì 6), và `PropertyCopyListenerBindingsTest`.
**Còn treo:** Thân tin vẫn lọt vào log ở hai chỗ ngoài listener: bộ thu hồi `ListenerContainerAutoConfiguration.rejectAndLog` (`libs/common`) ghi `cause` kèm vết ngăn xếp, và `ConditionalRejectingErrorHandler` của Spring AMQP ghi `WARN` kèm chuỗi nguyên nhân; thông điệp của Jackson chứa mẩu thân (ví dụ `Unrecognized token 'đây'`, `String value ('không phải đối tượng')`). Cần sửa ở `libs/common` trước khi có dữ liệu thật.

## Kế hoạch 2a, Task 11: Test đầu cuối của bên nhận bản sao (2026-11-29)
**Đã làm:** Chỉ thêm test, không đổi mã chính. `CopyEndToEndTest` (6 test) chạy trên `PropertyCopyListener` thật, broker và database thật: `sameEventDeliveredAgainAfterRestartIsIgnored` (cùng `eventId` gửi lại sau khi listener dừng rồi chạy lại: dòng đã sửa tay giữ nguyên, `processed_event` một dấu), `outOfOrderUpdatesKeepNewest` (v2 "Mới" rồi v1 "Cũ": giữ "Mới", v2), `republishOlderThanCopyKeepsCopy` (bản sao phòng v3 giá 7 000 000; phát lại ảnh chụp v2 giá 6 000 000: giữ v3, cả đồ đạc), `republishEqualToCopyIsHarmless` (phát lại đúng v3: `GET /v1/units/{id}` y như trước, hàng đợi lỗi rỗng), `queueDeletedWhileDownIsRecoveredByRepublish` (xóa `leasing.property-copy` lúc listener dừng, tin gửi lúc đó mất, khởi động lại khai lại hàng đợi, `GET` 404 `UNIT_NOT_FOUND`, phát lại trạng thái hiện tại thì 200), `poisonMessageGoesToDlqAndNextEventIsApplied` (tin không phải JSON sang `.dlq`, tin hợp lệ sau nó được ghi, gauge `bmy.consumer.dlq.depth{queue=leasing.property-copy.dlq}` = 1). "Phát lại" trong test gửi chủ nhà, cơ sở, phòng, đồ đạc theo đúng thứ tự và số phiên bản của `RepublishService` (property-service), mỗi sự kiện một `eventId` mới. **Hai mục Review Focus của kế hoạch 1 ("sự kiện gửi lại chỉ xử lý một lần", "sai thứ tự giữ bản mới") nay đã kiểm đầu cuối trên bên nhận thật**, không chỉ ở mức thư viện.
**Cách chạy và kiểm:** `./mvnw -q -pl services/leasing-service -am verify -Dtest=CopyEndToEndTest` (6 test), chạy 5 lần liền đều xanh; `./mvnw -B clean verify` toàn kho: libs/events 2, libs/common 124, property-service 70, gateway 37, leasing-service 29 (`ContextLoadsTest` 1, `OwnerPropertyCopyTest` 12, `UnitCopyTest` 9, `PropertyCopyListenerBindingsTest` 1, `CopyEndToEndTest` 6). Kiểm test bắt được lỗi bằng đột biến tạm (đã hoàn lại): bỏ `runOnce` trong listener và bỏ điều kiện `where version <= excluded.version` của chủ nhà, phòng thì 3 test đỏ (`sameEventDeliveredAgainAfterRestartIsIgnored`, `outOfOrderUpdatesKeepNewest`, `republishOlderThanCopyKeepsCopy`).
**Quyết định:**
- "Dịch vụ khởi động lại" mô hình bằng `RabbitListenerEndpointRegistry.stop()`/`start()` cộng `RabbitAdmin.initialize()` (đúng phương thức RabbitAdmin chạy khi mở kết nối lúc khởi động thật), không dừng container PostgreSQL/RabbitMQ dùng chung và không `@DirtiesContext`. Trung thực vì mọi trạng thái chống trùng và phiên bản nằm trong database (`processed_event`, cột `version`), không có gì trong bộ nhớ mà một tiến trình mới sẽ mất; tin gửi lại đến như một lần giao mới trên kênh mới.
- `@AfterEach` luôn khai lại hàng đợi và chạy lại listener: ngữ cảnh dùng chung với các lớp test khác, test hỏng giữa chừng không được để lại hàng đợi đã xóa.
**Khác với kế hoạch:** Tiền đề "listener dừng rồi chạy lại không khai lại hàng đợi" không đúng với Spring AMQP 4.2: `SimpleMessageListenerContainer` (`autoDeclare` mặc định bật) khi consumer khởi động thấy hàng đợi của nó không còn thì tự gọi `RabbitAdmin.initialize()` (đã thử: bỏ dòng `rabbitAdmin.initialize()` trong test, test vẫn xanh, log có "Auto-declaring" trên luồng `…ntContainer#0-…`). Test vẫn gọi `rabbitAdmin.initialize()` như brief; khẳng định không đổi. Hệ quả cho vận hành: hàng đợi bị xóa sẽ được khai lại cả khi listener tự kết nối lại, không cần khởi động lại dịch vụ, nhưng tin gửi trong khoảng không có hàng đợi vẫn mất và phải phát lại.
**Còn treo:** Không.

## Kế hoạch 2a, Task 12: `smoke.sh` qua cả cụm, bản sao ở leasing-service và nạp bù bằng phát lại (2026-11-29)
**Đã làm:** `infra/smoke.sh` giữ nguyên bước 1 đến 9 (bước 4 lưu thêm `UNIT_ID`), thêm: bước 1b (kiểm `BMY_COMPOSE` thấy container `leasing-service`, nếu không thì dừng ngay với lời nhắc đặt biến), bước 10 (chờ có hạn `BMY_SMOKE_WAIT` đến khi `GET /api/leasing/v1/units/{id}` trả 200, kiểm `code`, `listedRentVnd`, `ownerName` nguyên dấu, `propertyName`), bước 11 (staff 200, không mã 401, `/api/leasing/actuator/health` 404 `ROUTE_NOT_FOUND`), bước 12 ("dịch vụ ra đời sau": dừng leasing-service, xóa `leasing.property-copy` và `.dlq` qua API RabbitMQ, tạo cơ sở thứ hai, phòng `P.201`, đồ đạc `Giường đơn`, bật lại, bản sao chưa có: 404 `UNIT_NOT_FOUND`), bước 13 (phát lại 202, chờ có hạn đến khi `P.201` có bản sao kèm đồ đạc và tên cơ sở thứ hai). Biến `BMY_COMPOSE` (mặc định `docker compose -f infra/docker-compose.yml`). Việc `smoke` của CI đặt `BMY_COMPOSE` tường minh. Tài liệu: `ha-tang.md`, `ci.md`, `leasing-service.md`, `README.md`, `CLAUDE.md`.
**Cách chạy và kiểm:** cụm riêng `docker compose -p bmy2a ...` với `BMY_COMPOSE='docker compose -p bmy2a -f infra/docker-compose.yml'`. Đỏ khi leasing-service dừng: `SAI: bước 10 ... nhận 503 ... UPSTREAM_UNAVAILABLE`. Cụm sạch (`down -v` rồi `up`): `OK`; chạy lại ngay trên cùng cụm: `OK` (số đếm phát lại `{"owners":2,"properties":3,"units":3}`, 11 tin). Hai lỗi cố ý (bỏ lời gọi phát lại ở bước 13; bước 10 trỏ vào id không tồn tại) đều dừng mã 1 với 404 `UNIT_NOT_FOUND`. Chuỗi lệnh của việc `smoke` chạy lại dưới tên `bmy2a`: `OK`. Đã `down -v` cụm `bmy2a`.
**Quyết định:**
- Bước 12 đợi tin của cơ sở, phòng, đồ đạc mới ra khỏi bảng chờ gửi (qua hàng đợi tạm của kịch bản) trước khi bật lại leasing-service; không thì tin có thể đến hàng đợi vừa khai lại và phép kiểm "chưa có bản sao" thành ngẫu nhiên.
- Hàm `compose` chạy `$BMY_COMPOSE` qua `eval` (đường dẫn mặc định có dấu nháy); mọi lệnh có `--wait-timeout 120`, không treo. `EXIT` trap bật lại leasing-service nếu kịch bản bị ngắt lúc nó đang dừng.
- Kiểm `ps -aq` (kể cả container đang dừng), vì bản đầu dùng `ps -q` báo sai khi leasing-service đã dừng sẵn.
- Dữ liệu thử (chủ nhà, cơ sở, phòng) vẫn ở lại cụm như các lần trước (mỗi lần cơ sở mới, tên có hậu tố); chỉ hàng đợi tạm bị xóa.
**Khác với kế hoạch:** thêm bước 1b và cơ chế bật lại leasing-service khi bị ngắt; việc CI đặt `BMY_COMPOSE` tường minh dù mặc định đã khớp (tên dự án lấy từ `name: bmy` trong tệp Compose).
**Còn treo sau kế hoạch 2a (kết thúc kế hoạch):**
- **Đã giao:** thư viện chung củng cố (bên nhận có điều kiện bật, số đo hàng đợi lỗi, `mandatory`, định dạng lỗi, chặn mặc định theo vai trò, gateway chỉ chuyển đường có phiên bản), `FileStorage` S3, dùng lại chủ nhà/cơ sở/phòng, khung `leasing-service` với bản sao chủ nhà, cơ sở, phòng, đồ đạc (so phiên bản theo từng loại), test đầu cuối và `smoke.sh` qua cả cụm.
- Thân tin lọt vào log ở `libs/common` (`rejectAndLog` và `ConditionalRejectingErrorHandler` của Spring AMQP, qua thông điệp của Jackson): sửa trước khi có dữ liệu thật.
- Chưa kiểm `aud` của mã đăng nhập (trước khi `OWNER_VIEWER`, `TENANT` dùng thật).
- Kho tệp cho máy chủ thật (đang `pgsty/minio` cộng đồng) và tài khoản kho riêng cho từng dịch vụ.
- Cảnh báo theo `bmy.consumer.dlq.depth`, `bmy.outbox.max.attempts`, `bmy.outbox.returned`: số đo có, ngưỡng và kênh báo ở kế hoạch triển khai. Phát lại hàng đợi lỗi dùng "Move messages" của plugin shovel.
- Chưa chứng minh CI đỏ khi test hỏng, chưa bật bảo vệ nhánh `main`; việc `images` cho `leasing-service` chưa thấy chạy trên `main` sau kế hoạch này.
- Chưa có danh sách bản sao (lọc phòng theo cơ sở, phòng trống): 2b thêm khi màn tạo hợp đồng cần. Chống ghi đè theo `version` trong thân yêu cầu (Q-41) chưa làm.
- Các điểm mở của dịch vụ Cho thuê (`docs/nghiep-vu/README.md`) vẫn cần chốt cho 2b trở đi.

## Sửa sau rà soát toàn nhánh (2a) (2026-11-29)
**Đã làm:**
- **I1, dữ liệu không vào log qua đường lỗi của bên nhận.** Lớp mới `vn.bmy.common.logging.SafeExceptions`: `describe` cho chuỗi tên lớp ngoại lệ từ ngoài vào trong (kèm `SQLState` và tên ràng buộc khi là `SQLException`, tên ràng buộc đọc bằng phản chiếu từ `PSQLException`), `redacted` cho bản sao giữ tên lớp và vết gọi nhưng bỏ thông điệp. `ListenerContainerAutoConfiguration`: bước hết lượt thử ghi một dòng `ERROR` (hàng đợi, `messageId`, routing key, `nguyên nhân=<chuỗi lớp>`), không stack trace, không thông điệp; factory đặt error handler riêng thay `ConditionalRejectingErrorHandler` (im lặng khi lỗi đã qua bước hết lượt thử, một dòng `WARN` cùng dạng cho lỗi ngoài vòng thử lại). Rà thêm: `ProblemHandler` (lỗi 500 ghi tên lớp và vết gọi qua `SafeExceptions.redacted`, không thông điệp: một vi phạm ràng buộc trên đường HTTP cũng chép dòng dữ liệu); các chỗ khác (`OutboxRelay`, `DeadLetterMetrics`, `OutboxAutoConfiguration`, listener của leasing) in lỗi kết nối hoặc chỉ tên lớp, giữ nguyên.
- **I2.** `S3FileStorageIntegrationTest`: "dùng được trong hạn" kiểm trên đường hạn dài (`X-Amz-Expires=600`); phía hết hạn (tải lên, tải xuống) ký hạn 3 giây và chờ 6 giây.
- **M1.** `UnitService.reactivate`: sau khóa chia sẻ trên cơ sở, `entityManager.refresh(unit, PESSIMISTIC_WRITE)`; hai lần dùng lại cùng một phòng đều 200, một sự kiện. Thứ tự khóa cơ sở rồi phòng trùng với đổi chủ cơ sở, không tạo vòng.
- **M2** `docs/nghiep-vu/10-tai-san-va-chu-nha.md`: sơ đồ trạng thái khớp mã (cơ sở có trạng thái), thêm bước dùng lại. **M3** `CopyEndToEndTest`: `try/finally` khi khai lại hàng đợi. **M4** Javadoc `IntegrationTestBase` và `libs-common.md`: không tắt `spring.test.context.cache.pause`. **M5** `infra/smoke.sh`: kiểm `BMY_COMPOSE` thành bước 0, chạy trước mọi lời gọi tới cụm; chỉ đọc stdout; stderr của `docker compose` vào tệp tạm và được in khi bước 0, dừng hay bật lại ở bước 12 thất bại. **M6** `leasing-service.md`: gỡ khóa khỏi `MessagingConfig` phải gỡ tay liên kết trên broker. **M7** Javadoc `PresignedUpload` liệt kê `if-none-match`. **M8** chú thích route trong `application.yml` của gateway. **M9** test: `GET /error` ẩn danh 401; dùng lại cơ sở, phòng đang dùng 200 không sự kiện; `OutboxRelay.truncateError` cắt `last_error` còn 1000 ký tự. **M10** `SecurityAutoConfiguration`: một dòng `WARN` có lớp nguyên nhân gốc, không stack trace. **M11** Javadoc `OwnerService.requireActive` đặt đúng chỗ.
**Cách chạy và kiểm:** test viết trước, đỏ trên mã cũ: `DeadLetterIntegrationTest.failingListenerLogsNoMessageContentButStaysDiagnosable`, `OwnerPropertyCopyTest` (`databaseFailureGoesToDlqWithoutRowDataInLog`, khẳng định thêm ở `malformedMessage...`), `ProblemHandlerIntegrationTest.unexpectedErrorLogsClassAndStackTraceButNotMessage`, `AuthUnavailableIntegrationTest.unreachableKeycloakLogsOneLineWithRootCauseClass`, `UnitReactivateRaceTest.concurrentReactivationOfSameUnitIsBoth200WithOneEvent` (cũ: 409 `CONCURRENT_UPDATE`). `S3FileStorageIntegrationTest` chạy riêng 20 lần liền: 20/20 xanh. `smoke.sh`: `bash -n`; chạy với `BMY_COMPOSE` sai (không cụm): dừng ở bước 0 kèm lời của Docker. `./mvnw -q -B clean verify` toàn kho xanh: libs/events 2, libs/common 133, property-service 73, gateway 37, leasing-service 30.
**Quyết định:** chuỗi lớp ngoại lệ thay thông điệp ở mọi log lỗi của thư viện có thể mang dữ liệu; lỗi 500 vẫn có vết gọi để chẩn đoán. Kiểm `BMY_COMPOSE` dời lên trước bước 1 để chạy được mà không cần cụm.
**Khác với kế hoạch:** `ProblemHandler` không có trong danh sách rà soát nhưng cùng lỗi (rà thêm theo I1). Bước 1b của `smoke.sh` đổi tên thành bước 0.
**Còn treo:** Hibernate (`SqlExceptionHelper`) của property-service vẫn ghi thông báo PostgreSQL (kể cả `Detail: Key (...)=(...)`) ở mức `WARN`/`ERROR` khi vi phạm ràng buộc trên đường HTTP; cần quyết định tắt logger đó hay để nguyên trước khi có dữ liệu thật.

**Ghi chú của người điều phối (2026-11-29), sau vòng rà lại đợt sửa:** mọi mục của đợt sửa đã được xác nhận. Còn một chỗ cùng loại chưa sửa, phải làm ở việc đầu tiên của kế hoạch 2b: Hibernate (`SqlExceptionHelper`) ở property-service ghi thông báo vi phạm ràng buộc của PostgreSQL kèm dữ liệu của dòng vào log. Hai điểm nhỏ để lại: test hai luồng của "dùng lại phòng" chưa chứng minh được chính khóa dòng (chỉ chứng minh việc đọc lại sau khóa cơ sở); nhánh lấy tên ràng buộc trong `SafeExceptions` chưa có test.

## Kế hoạch 2b, việc 1: tắt log dữ liệu dòng của Hibernate (2026-11-29)
**Đã làm:** `libs/common` thêm `vn.bmy.common.logging.QuietSqlLoggingPostProcessor` (`EnvironmentPostProcessor`, đăng ký trong `META-INF/spring.factories`): nguồn thuộc tính `bmyLoggingDefaults`, thêm cuối (ưu tiên thấp nhất), đặt `logging.level.org.hibernate.orm.jdbc.error=OFF`. Gỡ điểm mở "Dữ liệu trong log" khỏi `CLAUDE.md`. Tài liệu: `libs-common.md` (mục "Log không chứa dữ liệu dòng"), `property-service.md`.
**Cách chạy và kiểm:** test viết trước. Đỏ trên mã cũ: `ConstraintLogRedactionTest` 2/2 đỏ (log có `duplicate key ... "unit_property_code_uq"`, `null value in column "name"`... qua `org.hibernate.orm.jdbc.error`). Sau khi làm: `QuietSqlLoggingPostProcessorTest` 2, `SafeExceptionsTest` thêm 1, `ConstraintLogRedactionTest` 2 xanh; `./mvnw -B clean verify -pl libs/common,services/property-service -am`: property-service 75 test xanh.
**Quyết định:** đặt mức cho logger `org.hibernate.orm.jdbc.error`, không phải tên lớp `SqlExceptionHelper` như kế hoạch viết: ở Hibernate 7 lớp đó ghi qua logger `org.hibernate.orm.jdbc.error` nên đặt theo tên lớp không có tác dụng (xác nhận qua log thật). Giao diện `EnvironmentPostProcessor` của Spring Boot 4.2.0 nằm ở `org.springframework.boot` (bản cũ `org.springframework.boot.env` đã bỏ).
**Khác với kế hoạch:** tên logger như trên. Test not-null chèn bằng SQL gốc qua `EntityManager` (không qua `Owner`, vì `Owner` nhận `name` từ yêu cầu đã kiểm), phiên Hibernate vẫn là đường ghi log.
**Còn treo:** không.

## Kế hoạch 2b, việc 2: sự kiện của Cho thuê trong libs/events (2026-11-29)
**Đã làm:** `vn.bmy.events.leasing.ContractUpserted` (kèm `Tenant`, `Residence`) và `ReceivableCalculated` (kèm `Line`), hằng số `RoutingKeys.CONTRACT_UPSERTED`, `RECEIVABLE_CALCULATED`, theo Q-34. Tài liệu: `libs-events.md` (mục sự kiện của leasing-service).
**Cách chạy và kiểm:** test viết trước, đỏ (lớp chưa có, lỗi biên dịch). Sau khi làm: `LeasingEventsJsonTest` 4 test (khứ hồi qua `EventEnvelope`, `endDate` null, dấu tiếng Việt và ngày `2026-12-10`, tập khóa cấp một của `ContractUpserted`, routing key) xanh; `./mvnw -q -pl libs/events clean verify`.
**Quyết định:** không có.
**Khác với kế hoạch:** không.
**Còn treo:** không.

## Kế hoạch 2b, việc 3: lịch đóng tiền, tháng tiền thuê và phép chia ngày (2026-11-29)
**Đã làm:** leasing-service, Java thuần (không Spring, không database): gói `entity` có `PaymentSchedule` (record, hàm dựng kiểm tổ hợp; `DEFAULT` = ngày cố định, ngày 5, trả trước, phát hành 26; `suggestedIssueDay`), `ScheduleKind` (`FIXED_DAY`, `START_DAY`), `RentTiming` (`PREPAID`, `POSTPAID`); gói `service` có `RentMonth` (record, `days()`), `RentCalendar` (`monthContaining`, `next`, `dueDateFor`, `issueDateFor`, `periodMonthFor`) và `Proration` (`prorate`, `daysInclusive`). Theo Q-01…Q-04, Q-11. Tài liệu: `leasing-service.md` (mục "Lịch đóng tiền": bảng bốn tổ hợp, ba bước ánh xạ kèm ví dụ).
**Cách chạy và kiểm:** test viết trước, đỏ (lỗi biên dịch: các lớp chưa có). Sau khi làm: `./mvnw -pl services/leasing-service -am verify -Dtest='RentCalendarTest,ProrationTest,PaymentScheduleTest' -Dsurefire.failIfNoSpecifiedTests=false`: `PaymentScheduleTest` 4, `ProrationTest` 6, `RentCalendarTest` 9 xanh. `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 49 test xanh. Mọi số trong test lấy từ ví dụ của tài liệu quyết định (P.401 4 967 742, P.304 3 250 000, tháng 2/2027 3 000 000, Q-23, Q-24, Q-29; ba ví dụ kỳ 11 của Q-04; hạn 05/03/2027 → 26/02; dãy bắt đầu 31/01/2027 của Q-03). `everyDayBelongsToExactlyOneRentMonth` quét 800 ngày cho bốn lịch (cả hai kiểu, cả trả trước và trả sau) × bốn ngày bắt đầu (29, 30, 31/01/2027 và 31/12/2027, qua tháng 2 năm nhuận 2028): mỗi ngày ở đúng một tháng tiền thuê, các tháng nối liền, hạn đóng rơi vào các tháng dương lịch liên tiếp.
**Quyết định:**
- `prorate` tính `(monthly × days × 2 + dim) ÷ (2 × dim)` bằng `Math.multiplyExact`/`addExact`; tràn `long` thì tính lại bằng `BigInteger` (kết quả vẫn phải vừa `long`). Test của brief (900 tỷ × 30 ÷ 31) không tràn, nên thêm `fallsBackToExactArithmeticWhenLongWouldOverflow` để nhánh `BigInteger` có test.
- `prorate` cũng từ chối `daysInMonth` < 1 và tiền âm; `daysInclusive` từ chối `to` trước `from`; `periodMonthFor` từ chối ngày đọc ngoài 1–28 (Q-10). `dueDay = 0` có hằng `PaymentSchedule.END_OF_MONTH`.
- `RentMonth.index` = 0 cho tháng chứa ngày bắt đầu (cả hai kiểu lịch), âm với ngày trước đó; `next` dựng lại từ `index + 1` nên `START_DAY` luôn tính từ ngày bắt đầu gốc.
**Khác với kế hoạch:** thêm test ngoài brief: `PaymentScheduleTest.defaultIsFixedDay5PrepaidIssue26`, `acceptsValidCombinations`; `ProrationTest.fallsBackToExactArithmeticWhenLongWouldOverflow`, `daysInclusiveCountsBothEnds`; `RentCalendarTest.startDayPostpaidDueIsStartOfNextRentMonth`.
**Còn treo:** không.

## Kế hoạch 2b, việc 4: JPA trong leasing-service và khách thuê (2026-11-29)
**Đã làm:** leasing-service thêm `spring-boot-starter-data-jpa` (`ddl-auto: validate`, `open-in-view: false`), driver PostgreSQL sang `compile`. Migration `V2__tenant.sql` (chỉ bảng `tenant`, theo R1; `stored_file` thuộc việc 5). `Tenant` (`extends Auditable`, `@Version`), `TenantRepository`, `TenantService`, `TenantController` (`/v1/tenants`), `TenantRequest`, `TenantResponse`, `TenantSummaryResponse`. Tài liệu: `leasing-service.md` (mục "Khách thuê"), `man-hinh/23-tenants.md` (mục "Trạng thái API").
**Cách chạy và kiểm:** `TenantApiTest` 9 test (tạo và dấu tiếng Việt, tìm không dấu/hoa thường/điện thoại, 409 bản cũ, sửa không đổi giữ phiên bản, 400 điện thoại, 404, 403, 401, log không có số giấy tờ và ngày sinh kể cả khi 400). `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 58 test xanh (49 cũ, bản sao dùng `JdbcTemplate` vẫn chạy với JPA).
**Quyết định:**
- `PUT` mang `version` trong thân; `TenantService.update` so sánh với phiên bản đang lưu và trả 409 `CONCURRENT_UPDATE` (Q-41). `version` bắt buộc chỉ khi sửa, bằng nhóm kiểm `TenantRequest.OnUpdate`.
- Trang trả bằng `PagedModel` (cấu trúc JSON ổn định, tránh cảnh báo của Spring Data khi tuần tự hóa `PageImpl`): `{content, page{size, number, totalElements, totalPages}}`.
- Số điện thoại lưu đã bỏ khoảng trắng, dấu chấm, gạch; `search_text` tính từ bản đó.
- `idPhotos` = `[]`, `idPhotoCount` = 0 đến việc 5 (R2).
**Khác với kế hoạch:** tên tệp migration `V2__tenant.sql` (R1). Test viết sau mã chứ không trước (nhìn thấy đỏ ở lần chạy đầu chỉ là lỗi JDK 21 trên máy, không phải đỏ của test).
**Còn treo:** không.

## Kế hoạch 2b, việc 5: tệp ảnh giấy tờ qua đường ký, dọn tệp chờ (2026-11-29)
**Đã làm:** leasing-service dùng `FileStorage` của `libs/common`: `V3__stored_file.sql`, `StoredFile`, `FileStatus`, `FileOwnerType`, `StoredFileRepository`, `FileService` (`requestUpload`, `complete`, `downloadUrl`, `delete`, `attachedOf`, `attachedCounts`), `PendingFileCleanup` (`runOnce`), `FileController` và bốn DTO; `TenantResponse.idPhotos` và `TenantSummaryResponse.idPhotoCount` nối số thật (chỉ `ATTACHED`). `pom.xml` thêm `software.amazon.awssdk:s3` (loại `netty-nio-client`); `application.yml` thêm khối `bmy.files`; Compose đặt `BMY_FILES_*` cho `leasing-service` và cho nó chờ `minio`; `.env.example` chỉ thêm lời chú (dùng chung `MINIO_ROOT_*`). Tài liệu: `leasing-service.md` (mục "Tệp"), `ha-tang.md`.
**Cách chạy và kiểm:** test viết trước. Đỏ: `FileApiTest` không biên dịch (`PendingFileCleanup` chưa có). Sau khi làm: `FileApiTest` 16 test xanh trên `pgsty/minio` thật; `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 74 test xanh. Dựng lại `docker compose -f infra/docker-compose.yml up -d --build --wait leasing-service`: `leasing-service` `Healthy` (Flyway áp V3, `ddl-auto: validate` qua).
**Quyết định:**
- Cấu hình kho trong test: `src/test/resources/application.properties` đặt `bmy.files.*` hợp lệ trỏ `http://localhost:1` (lúc khởi động không gọi kho), nên mọi test cũ vẫn chạy với `IntegrationTestBase`; `LeasingFilesTestBase` ghi đè bằng `@DynamicPropertySource` (context riêng).
- `content_type` bản ghi lấy từ tiêu đề `content-type` thư viện đã ký (kiểu đã chuẩn hóa), nên so với `stat` không lệch vì hoa/thường.
- `delete` trong một giao dịch: xóa bản ghi, flush, rồi xóa tệp; kho lỗi thì bản ghi quay lại.
- Hạn `expiresAt` của đường tải xuống tính ở controller bằng `download-ttl`; `FileService.downloadUrl` vẫn trả `URI` như brief.
- Chủ thể `CONTRACT` chưa hỗ trợ (`IllegalArgumentException` ở `requireOwner`, chỗ mở rộng cho việc 11); chưa có đường nào đi tới nhánh đó.
**Khác với kế hoạch:** thêm `FileResponse` (kết quả báo xong), `attachedCounts` (đếm gộp cho danh sách khách), test `completeWithMismatchedSizeDeletesObjectAndKeepsPending`, `completeTwiceChangesNothing`, `pendingPhotoIsNotCountedOnTenant`, `onlyAdminAndStaffMayUseFileEndpoints`, `unknownFileIs404`.
**Còn treo:** kiểm `FILE_LIMIT_REACHED` không chống được hai yêu cầu đồng thời cùng vượt 6 (không khóa dòng); mức rủi ro thấp (nhân viên thao tác tay), ghi nhận.

## Kế hoạch 2b, việc 6: cài đặt cơ sở và cấu hình phí (2026-11-29)
**Đã làm:** `V4__settings_fee.sql` (R1: V2, V3 đã có) với `property_settings`, `fee_item`, `fee_rate` (chưa có `contract_fee_override_id`, R3; `fee_item_id` đang `not null`, việc 7 nới). `PaymentScheduleColumns` (`@Embeddable` bốn cột lịch, dùng lại ở việc 7), `PropertySettings`, `FeeItem`, `FeeRate`, `FeeTier`, `FeeKind`, `MeterType`, ba repository, `PropertySettingsService`, `FeeService`, hai controller, chín DTO, bean `Clock` giờ Việt Nam (`ClockConfig`), `PropertyCopyService.requireProperty`. Tài liệu: `leasing-service.md` (mục mới, và sửa câu "không có phần JPA"), `man-hinh/11-settings.md` (mục "Trạng thái API").
**Cách chạy và kiểm:** test viết trước, đỏ ở biên dịch (chưa có `FeeRate`, `FeeService`). `PropertySettingsApiTest` 8 và `FeeApiTest` 10 test xanh; đồng hồ cố định 25/11/2026 trong `FeeApiTest`. `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 92 test xanh (74 cũ).
**Quyết định:**
- `version` của `PUT settings` bỏ trống khi cơ sở chưa có dòng (đang dùng mặc định), bắt buộc khi đã có; so sánh rõ ràng như `TenantService` (Q-41). `GET` cũng 404 khi cơ sở chưa có trong bản sao.
- Tổ hợp lịch sai bắt từ `IllegalArgumentException` của `PaymentSchedule` thành 400 `SCHEDULE_INVALID` ở `PaymentScheduleRequest.toSchedule()`, dùng lại được cho hợp đồng.
- `FeeRate` dùng `@GeneratedValue` (id rỗng khi mới) vì không có `@Version`: nếu gán id trước thì Spring Data coi là bản cũ và `@CreatedDate` không được điền.
- (Sửa vòng 1, R7) Danh sách mặc định ẩn khoản có `ended_on` không sau hôm nay (giờ Việt Nam); khoản sẽ ngừng ngày sau vẫn hiện kèm `endedOn`. Khoản đã có `ended_on` vẫn không sửa được (`FEE_ENDED`) và chỉ mục tên vẫn `where ended_on is null`.
- (Sửa vòng 1) Vi phạm ràng buộc được nhận theo tên qua `vn.bmy.leasing.exception.Constraints` (`nameOf`, `is`); chỉ ba tên đã biết đổi thành mã nghiệp vụ, còn lại ném lại. `ConstraintsTest` 3 test.
- Thêm mã lỗi `FEE_RATE_INVALID` và `FEE_KIND_INVALID` (400) ngoài danh sách của brief.
**Khác với kế hoạch:** migration là V4 chứ không phải V3 (R1); thêm hai mã lỗi trên; thêm test `putWithoutChangesKeepsVersion`, `meterTypeRequiredOnlyForMeteredKinds`, `unknownPropertyOrFeeIs404`.
**Còn treo:** không.

## Kế hoạch 2b, việc 7: hợp đồng nháp, giai đoạn giá, ghi đè phí, sự kiện hợp đồng (2026-11-29)
**Đã làm:** `V5__contract.sql` (R1) với `contract`, `contract_occupant`, `rent_period`, `contract_fee_override`, và phần của `fee_rate` (R3): cột `contract_fee_override_id` (khóa ngoại, xóa theo ghi đè), `fee_item_id` nới thành có thể null, `fee_rate_owner_ck` (đúng một trong hai chủ), `fee_rate_override_date_uq`. Thực thể `Contract`, `Occupant`, `RentPeriod`, `ContractFeeOverride`, enum `ContractStatus`, `ResidenceStatus`, `FeeOverrideMode`; `ContractRepository`; `ContractService` (`createDraft`, `updateDraft`, `cancelDraft`, `get`, `view`, `list`, `rentAt`), `ContractEvents` (nơi duy nhất dựng `ContractUpserted`); `ContractController` (`/v1/contracts`); DTO `ContractDraftRequest`, `ScheduleRequest`, `OccupantRequest`, `FeeOverrideRequest`, `ContractCancelRequest`, `ContractResponse`, `ContractFeeResponse`, `ContractSummaryResponse`. Sửa nhỏ: `FeeRate` (cột `fee_item_id` bỏ `nullable = false`, thêm `forOverride`), `FeeService.validateRate` từ `private` thành mức gói (dùng lại cho đơn giá ghi đè, không đổi thân), `UnitCopyRepository.findAllById` (đọc bản sao phòng một lượt cho danh sách; `findById` dùng chung câu lệnh). Tài liệu: `leasing-service.md` (mục "Hợp đồng nháp", bảng `fee_rate`, cấu trúc mã), `libs-events.md`, `man-hinh/09-contract.md` và `15-contracts.md` (mục "Trạng thái API", mô hình lịch Q-01/Q-02).
**Cách chạy và kiểm:** test viết trước. Đỏ: `ContractEventsTest` không biên dịch (`Contract`, `Occupant` chưa có); riêng `ContractDraftApiTest` (bỏ tạm lớp kia ra) 19/19 lỗi `relation "contract" does not exist`. Sau khi làm: `ContractDraftApiTest` 20 test, `ContractEventsTest` 3 test xanh. Thử đột biến: đặt cờ `feesCustomized` sau lần flush giữa chừng thì `ownAndChildChangesTogetherBumpVersionByExactlyOne` đỏ (phiên bản 2 thay vì 1). `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 119 test xanh (96 cũ).
**Quyết định:**
- Ép tăng phiên bản bằng `PESSIMISTIC_FORCE_INCREMENT` (như `UnitService.replaceItems` của property-service), không `OPTIMISTIC_FORCE_INCREMENT` như mục "Global Constraints" ghi: bản lạc quan chỉ tăng lúc xác nhận nên sự kiện sẽ mang số cũ. Chỉ ép khi dòng hợp đồng không đổi.
- Đổi ghi đè phí trên nháp thì thay cả danh sách: xóa, flush, chèn (ràng buộc duy nhất `(contract_id, fee_item_id)`; Hibernate mặc định xóa sau chèn). Mọi cột của hợp đồng, kể cả `fees_customized`, được đặt trước lần flush đó để dòng hợp đồng chỉ ghi một lần.
- Lịch mặc định đọc thẳng `PropertySettingsRepository` (chưa có dòng thì `PropertySettings.defaults`), không qua `PropertySettingsService.get`: hàm đó 404 khi bản sao cơ sở chưa về, mà nháp vẫn phải tạo được khi chỉ có bản sao phòng.
- `ScheduleRequest` riêng cho hợp đồng: `issueDay` bỏ trống được với `START_DAY` (lấy `suggestedIssueDay(startDate)`); `FIXED_DAY` vẫn bắt buộc. Tổ hợp sai đi qua `PaymentScheduleRequest.toSchedule()` (cùng mã `SCHEDULE_INVALID`).
- Ghi đè `OVERRIDE` nhận `quantity` (chỉ kiểu `FIXED`) và/hoặc `rates[]` (mỗi đơn giá có ngày hiệu lực, Q-17); `EXCLUDED` không nhận gì thêm. Thêm mã `FEE_OVERRIDE_INVALID` (400) cho các tổ hợp sai.
- Bản xem `fees` lấy đơn giá tại ngày bắt đầu hợp đồng hoặc hôm nay (ngày nào sau hơn), ưu tiên đơn giá ghi đè đã có hiệu lực.
- Phản hồi của `POST`, `PUT`, `cancel` đọc lại hợp đồng trong giao dịch chỉ đọc (`ContractService.view`), vì `open-in-view: false` không cho đọc bộ sưu tập lười sau khi giao dịch ghi đóng.
- Danh sách lọc một trạng thái hoặc mọi trạng thái; tham số tùy chọn truyền bằng cờ và giá trị thay (`anyProperty`, `new UUID(0, 0)`), tránh `:p is null` mà PostgreSQL không suy được kiểu.
- `ContractDraftApiTest` xóa `contract` trước và sau mỗi test, vì các lớp test khác xóa `tenant`, `fee_item` (khóa ngoại của hợp đồng chặn).
**Khác với kế hoạch:** migration V5 chứ không phải V4 (R1; kế hoạch 2b việc 8, 9 ghi `V5__occupancy_receivable.sql`, nay phải là số kế tiếp còn trống). Thêm mã `FEE_OVERRIDE_INVALID`; thêm test `createDraftWithoutPropertySettingsUsesBuiltInDefault`, `invalidFeeOverrideIs400`, `ownAndChildChangesTogetherBumpVersionByExactlyOne`, `otherRolesAre403`. Bảng con có bốn cột kiểm toán (quy ước của `CLAUDE.md`) dù brief chỉ ghi cho `rent_period`.
**Còn treo:** ghi đè "đổi kiểu tính" (7.3) chưa có trong mô hình (ghi ở `man-hinh/09-contract.md`). Sửa nháp đúng lúc một khoản phí vừa ngừng mà nháp còn ghi đè khoản đó thì bị 400 `FEE_NOT_IN_PROPERTY` cho tới khi bỏ ghi đè ấy khỏi thân; chấp nhận vì nháp chưa có hiệu lực.

## Kế hoạch 2b, việc 8: bộ tính hóa đơn đầu và xem trước (2026-11-29)
**Đã làm:** `V6__billing_period.sql` (R1, chỉ bảng `billing_period`), thực thể `BillingPeriod` (chỉ getter; 2c ghi), enum `PeriodStatus`, `BillingPeriodRepository.findPeriodMonths`. Gói `service`: `ClosedPeriods`, `FirstInvoice` (record kết quả), `FirstInvoiceCalculator` (Java thuần, Q-13), `FirstInvoicePreviewService`. `ContractController` thêm `GET /v1/contracts/{id}/first-invoice-preview?activationDate=`. Tài liệu: `leasing-service.md` (mục "Hóa đơn đầu" kèm bảng ví dụ, bảng `billing_period`, đường xem trước, cấu trúc mã, danh sách test), `nghiep-vu/01-khach-moi-vao.md` (hai câu làm rõ, xem dưới).
**Cách chạy và kiểm:** test viết trước. Đỏ lần một: không biên dịch (chưa có `FirstInvoice`, `FirstInvoiceCalculator`). Đỏ lần hai, với `ClosedPeriods`, `FirstInvoice` thật và bộ tính ném `UnsupportedOperationException`: `FirstInvoiceCalculatorTest` 16/16 lỗi `UnsupportedOperationException`, `FirstInvoicePreviewApiTest` 8/8 lỗi `relation "billing_period" does not exist`. Sau khi làm: 24/24 xanh. Mọi số tiền trong test tính tay theo Q-11 (ví dụ 6.000.000 × 22 ÷ 31 = 4.258.064,52 → 4.258.065; 7.000.000 × 15 ÷ 31 = 3.387.096,77 → 3.387.097). `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 143 test xanh (119 cũ).
**Quyết định:**
- Chữ ký `calculate(schedule, readingDay, startDate, endDate /* null được */, depositVnd, rentAt, activationDate, closedPeriods)` theo người điều phối. Một hàm `rentLine` cho mọi kiểu: chia `prorate(giá, số ngày của dòng, RentMonth.days())`; với `FIXED_DAY` tháng tiền thuê là tháng dương lịch, với `START_DAY` dòng đầu luôn trọn tháng trừ khi `endDate` nằm trong tháng. Bắt đầu ngày 1 thì một dòng trọn tháng, không có hậu tố "(N/M ngày)". Dòng chia ra 0 đồng vẫn được giữ.
- Trả sau: "tháng đã kết thúc trước ngày kích hoạt" so `RentMonth.to` (cuối tháng tiền thuê) với `activationDate`, không so ngày kết thúc hợp đồng.
- Chặn vòng lặp trả trước ở 1 200 tháng (`IllegalStateException`), phòng `ClosedPeriods` báo mọi kỳ đã chốt với hợp đồng không thời hạn.
- Xem trước đọc ngày đọc thẳng `PropertySettingsRepository` (chưa có dòng thì 25), như việc 7, để nháp xem được khi bản sao cơ sở chưa về; nạp các kỳ `CLOSED` của cơ sở một lần rồi đưa `Set::contains` làm `ClosedPeriods`.
- Đường xem trước trả thẳng record `FirstInvoice` (không thêm DTO trùng hình). Không phải nháp: 409 `CONTRACT_NOT_DRAFT` (thử bằng hợp đồng đã hủy; `previewOfActiveContractIs409` để việc 9, R4).
- `billing_period` thêm hai kiểm tra ngoài brief: `period_month` đúng dạng `YYYY-MM`, và `closed_at` có giá trị khi và chỉ khi `CLOSED`.
**Khác với kế hoạch:** migration `V6__billing_period.sql` chứ không phải `V5__occupancy_receivable.sql` (V5 đã dùng cho hợp đồng; R1); việc 9 thêm migration riêng của mình. Thêm test ngoài brief: `postpaidLateActivationStopsAtFirstEndedMonthWhosePeriodIsOpen`, `startDayPrepaidEndingInsideFirstMonthProratesByRentMonth`, và ở API `activationDateParamAndClosedPeriodOfThisPropertyOnly`, `readingDayComesFromPropertySettings`, `previewOfCancelledContractIs409`, `previewOfUnknownContractIs404`, `invalidActivationDateIs400`, `previewNeedsAdminOrStaff`. Test tính chất chạy 1 736 tổ hợp (brief ghi 200) và khẳng định có tổ hợp chạm nhánh "thêm tháng" của trả trước và nhánh "thu tháng đã kết thúc" của trả sau.
**Còn treo:** chưa có đường mở hay chốt kỳ (2c), nên trên cụm thật `billing_period` rỗng và xem trước luôn coi mọi kỳ là chưa chốt.

## Kế hoạch 2b, việc 9: kích hoạt hợp đồng, chống chồng lịch, hóa đơn đầu (2026-11-29)
**Đã làm:** `V7__occupancy_receivable.sql` (R1): `create extension if not exists btree_gist`, bảng `occupancy` (`occupancy_no_overlap`), `receivable` (`receivable_contract_kind_period_uq` `nulls not distinct`), `receivable_line` (`receivable_line_rent_no_overlap`). Thực thể `Occupancy`, `Receivable`, `ReceivableLine`, enum `ReceivableKind`; `OccupancyRepository`, `ReceivableRepository`; `ContractRepository.findForUpdate`, `existsByUnitIdAndStatusAndEndDateBeforeAndIdNot`; `UnitCopyRepository.findByIdForUpdate`; `Contract.activate`. `ActivationService` (`activate`, `firstReceivable`), `ReceivableEvents` (nơi duy nhất dựng `ReceivableCalculated`). `FirstInvoicePreviewService.calculate(contract, activationDate)` tách ra từ `preview`, dùng chung cho kích hoạt. `ContractController` thêm `POST /v1/contracts/{id}/activate`; DTO `ContractActivateRequest`, `ContractActivationResponse`, `FirstReceivableResponse`. Tài liệu: `leasing-service.md` (mục "Kích hoạt", cấu trúc mã, danh sách test), `ha-tang.md` (extension), `man-hinh/09-contract.md` (điều kiện kích hoạt, lỗi, trạng thái API).
**Cách chạy và kiểm:** test viết trước. Đỏ: `ActivationApiTest` 17/17 lỗi `relation "receivable" does not exist` (dọn bảng trong `@BeforeEach`), `ActivationRaceTest` và `FirstInvoicePreviewApiTest` cũng đỏ vì cùng lý do. Sau khi làm: 17 + 1 + 9 xanh ngay lượt đầu. `ActivationRaceTest` (20 lượt mỗi lần) chạy 5 lần liên tiếp đều xanh. `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 162 test xanh (143 cũ); không có dòng `WARN`/`ERROR` nào từ ba lớp test mới. Trên cụm Compose: tài khoản `leasing_db` (không phải siêu người dùng) tạo được `btree_gist` (thử trong giao dịch rồi `rollback`), nên không sửa `init.sql`.
**Quyết định:**
- Thứ tự: khóa hợp đồng `for update`, so phiên bản, nháp, bản sao phòng (khóa dòng) có và đang dùng, khách có điện thoại hoặc email và có giai đoạn giá, hợp đồng hết hạn chưa xử lý, chèn dòng lịch (flush ngay để database quyết chồng ngày), đổi trạng thái, tính và lưu bản tính, flush, phát `ContractUpserted` rồi `ReceivableCalculated`.
- Tuần tự hóa kích hoạt trên cùng phòng bằng khóa dòng `unit_copy` (`for update of u`), không khóa "các hợp đồng `ACTIVE` của phòng" như brief gợi ý: khi phòng chưa có hợp đồng đang chạy thì không có dòng nào để khóa, hai kích hoạt (một hợp đồng đã qua ngày kết thúc, một bắt đầu sau đó, lịch không chồng) cùng vượt được kiểm Q-25. Dòng bản sao phòng luôn có. Không dùng khóa tư vấn (`pg_advisory_xact_lock`): khóa dòng thấy được trong `pg_locks` theo bảng, không cần quy ước băm khóa. Hệ quả: `UnitUpserted` của phòng chờ kích hoạt xong; việc 10 (gia hạn) nên lấy cùng khóa.
- Chồng ngày chỉ do ràng buộc quyết; vi phạm nhận bằng tên (`Constraints.is(e, "occupancy_no_overlap")`), ném `DomainException` 409 nên giao dịch hủy trọn, phản hồi vẫn là 409 sạch (`overlappingActivationIs409AndLeavesNoTrace` kiểm: hợp đồng vẫn `DRAFT` phiên bản 0, không dòng lịch, không bản tính, không sự kiện).
- `occupancy.during` ánh xạ là chuỗi dạng chữ của PostgreSQL với `@ColumnTransformer(write = "cast(? as daterange)")`, `columnDefinition = "daterange"` (để `ddl-auto: validate` chấp nhận); không thời hạn ghi `infinity` như brief.
- Phiên bản hợp đồng +1 nhờ đổi `status` (dòng bẩn), không ép tăng (R8). `ReceivableCalculated`: `aggregateId` = mã bản tính, `aggregateVersion` = `calcNo` 1.
- Phản hồi: `ContractActivationResponse` = `ContractResponse` trải phẳng (`@JsonUnwrapped`) + `FirstReceivableResponse`; đọc lại trong giao dịch chỉ đọc như các đường khác.
- Bản sao phòng không có: cùng 409 `UNIT_INACTIVE` (brief gộp "có và active").
**Khác với kế hoạch:** migration V7 (R1), không phải `V5__occupancy_receivable.sql`. `receivable_line` có bốn cột kiểm toán (quy ước `CLAUDE.md`) dù brief không ghi. Thêm ngoài brief: khóa ngoại `receivable.contract_id` → `contract`, `receivable.period_id` → `billing_period`; kiểm tra `receivable_period_ck` (chỉ `PERIOD` có kỳ), `receivable_schedule_ck`, `receivable_line_period_ck`, `receivable_line_rent_period_ck` (dòng tiền thuê phải có khoảng ngày, để `daterange(null, null)` không thành vô hạn), `occupancy_source_uq` (tên cho `unique` của `source_id`), `during` không rỗng và có cận dưới. Test thêm: `activationCopiesPropertyAndOwnerFromUnitCopy`, `unknownContractIs404`, `missingVersionIs400`, `activationNeedsAdminOrStaff`, `expiredContractOnAnotherUnitDoesNotBlock`. `backToBackContractsAreAllowed` dùng năm 2027 (30/11/2027 và 01/12/2027): với đồng hồ 04/12/2026, hợp đồng kết thúc 30/11/2026 đã là "hết hạn chưa xử lý" và chặn hợp đồng sau. `FirstInvoicePreviewApiTest` dọn `receivable`, `occupancy` trước `contract`.
**Còn treo:** chưa có đường kiểm lịch phòng trước khi kích hoạt (dòng kiểm tra lịch trên màn 09, nêu hợp đồng bị chồng). Chưa nghe sự kiện hóa đơn của Tài chính (kế hoạch 3), nên mọi bản tính coi là chưa phát hành.

## Kế hoạch 2b, việc 9, sửa sau rà soát (2026-11-29)
**Đã làm:** (1) `ActivationRaceTest` chạy trên đồng hồ thật với ngày hợp đồng hằng số năm 2027: từ 01/07/2027, khi hợp đồng a (đến 30/06/2027) thắng, b nhận `UNIT_HAS_EXPIRED_CONTRACT` thay vì `OCCUPANCY_OVERLAP` và test đỏ tùy luồng nào thắng. Thêm đồng hồ cố định 04/12/2026 (`@Import(FixedClock)`, như `ActivationApiTest`). Đã soát `ActivationApiTest`, `FirstInvoicePreviewApiTest`: cả hai đã dùng đồng hồ cố định. (2) Phán quyết R9: kích hoạt từ chối nháp có `end_date` trước hôm nay (bean `Clock`) bằng 409 `CONTRACT_ALREADY_EXPIRED`, "Hợp đồng đã qua ngày kết thúc. Sửa ngày kết thúc trước khi kích hoạt.", kiểm ngay sau trạng thái nháp; kết thúc đúng hôm nay vẫn được. Lý do: kích hoạt nó sẽ tạo đúng tình trạng "đã hết hạn, chưa xử lý" mà phần bổ sung của Q-25 chặn; hợp đồng đã xong thuộc đường nhập của kế hoạch sau. Tài liệu: `leasing-service.md` (luồng, mã lỗi, test), `man-hinh/09-contract.md`.
**Cách chạy và kiểm:** test `activatingDraftThatAlreadyEndedIs409` viết trước, đỏ `Status expected:<409> but was:<200>`. Hai test cũ (`activationOnUnitWithExpiredUnhandledContractIs409`, `expiredContractOnAnotherUnitDoesNotBlock`) kích hoạt thẳng một nháp kết thúc hôm qua, nay không được nữa: chuyển sang kích hoạt khi còn hạn rồi ghi thẳng `end_date` và `during` (mô phỏng thời gian trôi). Sau khi sửa: `ActivationApiTest` 18/18, `ActivationRaceTest` 3 lần liên tiếp xanh, `./mvnw -B -pl services/leasing-service -am clean verify` 163 test xanh.

## Kế hoạch 2b, việc 10: gia hạn, rút ngắn, giai đoạn giá, tạm trú, phát lại khi sửa khách (2026-11-29)
**Đã làm:** bảy đường sửa hợp đồng đang chạy trong `ContractController`/`ContractService`: `POST /extend`, `POST /shorten`, `POST /rent-periods` (ADMIN, 201, kèm `affectedReceivables`), `PUT /payment-schedule` (ADMIN), `PUT /fee-overrides` (ADMIN), `PUT /occupants`, `PUT /residence`. DTO `ExtendRequest`, `ShortenRequest`, `RentPeriodRequest`, `RentPeriodAddedResponse`, `ContractScheduleRequest`, `FeeOverridesRequest`, `OccupantsRequest`, `ResidenceRequest`. Thực thể: `Contract.changeEndDate`, `hasRentPeriodFrom`, `addRentPeriod`, `changeSchedule`, `changeResidence`, `removeFeeOverrides`; `ContractFeeOverride.conflictingRateDate`, `differsFrom`, `revise` (cột `quantity` thành sửa được); `Occupancy.cover`. Repository: `OccupancyRepository.findBySourceId`, `ReceivableRepository.rentCalculatedThrough` (T), `findWithRentEndingOnOrAfter`, `ContractRepository.findByTenantIdAndStatusNotInOrderById`. `TenantService.update` gọi `ContractService.republishForTenant` khi họ tên, điện thoại hoặc email đổi (Q-34). Không có migration mới. Tài liệu: `leasing-service.md` (mục "Sửa hợp đồng đang chạy", cấu trúc mã), `man-hinh/16-contractdetail.md` (thao tác, quyền theo Q-39, lỗi, trạng thái API, bỏ hai điểm còn mở đã quyết), `man-hinh/23-tenants.md` (trạng thái API).
**Cách chạy và kiểm:** test viết trước. Đỏ: `ContractChangeApiTest` 20/20 (`Status expected:<200> but was:<404>`, các đường chưa có), `TenantContractEventsTest` 2/3 (`Expected size: 2 but was: 0`; `tenantEditOfBirthDateOnlyPublishesNothing` xanh từ đầu, vì khi chưa có gì thì cũng không phát gì). Sau khi làm: 20 + 3 xanh ngay lượt đầu. `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 186 test xanh (163 cũ + 23 mới); không có dòng `WARN`/`ERROR` từ hai lớp test mới.
**Quyết định:**
- Mọi thao tác tải hợp đồng bằng `findForUpdate` rồi so phiên bản (Q-41); sai trạng thái: 409 `CONTRACT_NOT_ACTIVE` (mã mới), kể cả nháp và hợp đồng đã hủy. Người ở cùng và tạm trú nhận `ACTIVE`, `NOTICE_GIVEN`; năm đường còn lại chỉ `ACTIVE`. Yêu cầu không đổi gì: 200, không ghi, không sự kiện.
- Gia hạn, rút ngắn khóa dòng hợp đồng rồi dòng `unit_copy`, đúng thứ tự của kích hoạt, để chạy lần lượt với kích hoạt trên cùng phòng; chồng ngày do `occupancy_no_overlap` quyết lúc flush (không `select` trước), vi phạm thì 409 `OCCUPANCY_OVERLAP` và giao dịch hủy trọn. Đoạn nhận lỗi ràng buộc chép từ `ActivationService.reserve` (tám dòng) thay vì tách lớp chung, để không đụng `ActivationService` đang được rà soát. Hợp đồng `ACTIVE` đã qua ngày kết thúc (Q-25) gia hạn được (R9).
- Rút ngắn: ngày sớm nhất = muộn nhất trong (hôm nay, ngày bắt đầu, T); thêm "ngày bắt đầu" vì hợp đồng chưa bắt đầu, trả sau, chưa có dòng tiền thuê thì hôm nay sớm hơn ngày bắt đầu và ràng buộc `contract_dates_ck` sẽ từ chối. Ngày mới sau ngày cũ ở `/shorten` (hay trước ngày cũ ở `/extend`): 400 `VALIDATION_FAILED`, câu báo chỉ sang đường kia.
- Giai đoạn giá: kiểm trong thời hạn (400 `RENT_PERIOD_OUT_OF_RANGE`) rồi trùng ngày (409) rồi đầu tháng tiền thuê (400), để ngày bắt đầu của hợp đồng `FIXED_DAY` giữa tháng báo "trùng" chứ không báo "không phải đầu tháng". `affectedReceivables` liệt kê bản tính có dòng `RENT` kết thúc từ ngày áp dụng trở đi; không tính lại.
- Ghi đè phí trên hợp đồng đang chạy (phán quyết mang từ rà soát việc 7, Q-17): không xóa rồi chèn lại như nháp. Khoản bỏ khỏi danh sách: xóa ghi đè. Khoản còn, cùng `mode`: giữ dòng (cùng `id`), đặt `quantity` mới, chỉ thêm đơn giá có ngày hiệu lực chưa có; đơn giá đã lưu giữ nguyên kể cả khi yêu cầu không nhắc tới. Đơn giá trùng ngày mà khác giá: 409 `FEE_RATE_DATE_DUPLICATE` (đơn giá đã lưu không sửa, như của cơ sở). Đổi `mode`: thay cả ghi đè (`EXCLUDED` không có đơn giá nên không mất lịch sử nào có nghĩa).
- Phiên bản (R8): tách `bumpVersionIfRowClean` (ép `PESSIMISTIC_FORCE_INCREMENT` khi dòng hợp đồng không bẩn) và `commit` (ép nếu cần, flush, phát) trong `ContractService`; `updateDraft` dùng lại cùng hàm, không có cơ chế thứ hai. Phát lại khi sửa khách đi qua `commit(contract, false)` cho từng hợp đồng (theo mã) trong cùng giao dịch.
- Lịch trên hợp đồng đang chạy với `START_DAY`: tháng tiền thuê vẫn tính từ ngày bắt đầu hợp đồng, không có trường riêng; `issueDay` bỏ trống thì lấy ngày đề xuất theo ngày bắt đầu, như nháp.
- Tạm trú: `REGISTERED` đòi ngày không sau hôm nay; `NOT_REGISTERED` mà gửi ngày: 400 (không lặng lẽ bỏ ngày).
**Khác với kế hoạch:** test thêm ngoài brief: `extendRules`, `extendHandlesExpiredUnhandledContract`, `rentPeriodDateRules`, `activeFeeOverridesKeepPastRates`, `unchangedRequestsWriteAndPublishNothing`, `unknownContractIs404`. `everyChangeBumpsVersionByOneAndPublishesOnce` chạy sáu thao tác gia hạn, rút ngắn, giai đoạn giá, lịch, người ở cùng, tạm trú; ghi đè phí kiểm phiên bản riêng ở `activeFeeOverridesKeepPastRates`. `ContractService` nay khoảng 650 dòng (nháp và hợp đồng đang chạy chung một lớp như brief ghi).
**Còn treo:** khối gia hạn trên màn 16 chưa có đường kiểm trước lịch phòng. Gia hạn kèm giá mới là hai lệnh (gia hạn, rồi thêm giai đoạn giá), không cùng một giao dịch. Chưa cho xóa hay sửa một đơn giá ghi đè đã lưu nhầm trên hợp đồng đang chạy.

## Kế hoạch 2b, việc 13: property-service giữ bản sao hợp đồng, chặn ngừng dùng phòng đang có hợp đồng (2026-11-29)
**Đã làm:** property-service thành bên nhận sự kiện lần đầu (Q-47). `V3__contract_copy.sql`: bảng `contract_copy` (`contract_id` khóa chính, `unit_id`, `property_id`, `status`, `version`, bốn cột kiểm toán; chỉ mục theo `unit_id` và `property_id`; không khóa ngoại). `config/MessagingConfig` khai `property.contract-copy` (+ `.dlq`) gắn `leasing.contract.upserted.v1`. `listener/ContractCopyListener` chép cách làm của `PropertyCopyListener` ở leasing-service (rẽ theo `type`, bảng khóa → nhánh, `IdempotentConsumer.runOnce`, log tin hỏng bằng `SafeExceptions.describe`). `repository/ContractCopyRepository` (`JdbcTemplate`): `upsert` một câu có điều kiện phiên bản, `existsRunningOnUnit`, `existsRunningOnProperty`. `service/ContractCopyService.applyContract`: ghi bản sao; nếu đã ghi, trạng thái `ACTIVE` và phòng có ở đây mà đang ngừng thì log `WARN` (chỉ mã hợp đồng, mã phòng) và tăng counter `bmy.property.contract.on.inactive.unit`; không tự đảo. `UnitRepository.existsByIdAndActiveFalse`. `UnitService.deactivate`, `PropertyService.deactivate`: 409 `HAS_ACTIVE_CONTRACT` khi có hợp đồng `ACTIVE` hay `NOTICE_GIVEN`. Test: `EventSender` (bean test), `src/test/resources/application.properties` (`bmy.consumer.retry-initial=10ms`). Tài liệu: `dich-vu/property-service.md` (mục mới "Bản sao hợp đồng", API, mã lỗi, quy tắc, cấu trúc mã, test), `nghiep-vu/10-tai-san-va-chu-nha.md`, `man-hinh/21-propertyedit.md`.
**Cách chạy và kiểm:** test viết trước. Đỏ: lượt đầu không biên dịch được (`ContractCopyListenerBindingsTest`: `package vn.bmy.property.config does not exist`); tạm để riêng tệp đó thì `ContractCopyListenerTest` 7/7 và `DeactivateWithContractApiTest` 5/5 lỗi `relation "contract_copy" does not exist`. Sau khi làm: 7 + 5 + 1 xanh ngay lượt đầu. `./mvnw -pl services/property-service -am clean verify`: property-service 88 test xanh (75 cũ + 13 mới; libs/common 136); không có dòng `WARN`/`ERROR` nào ngoài các dòng test cố ý gây ra (tin hỏng, hợp đồng trên phòng đã ngừng).
**Quyết định:**
- Ngừng dùng cơ sở kiểm `HAS_ACTIVE_CONTRACT` trước `HAS_ACTIVE_CHILDREN` (sau khóa dòng cơ sở như cũ), và kiểm theo `property_id` của bản sao nên gồm cả phòng đã ngừng (trường hợp lọt của Q-47). Báo hợp đồng trước vì phải kết thúc hợp đồng thì mới ngừng dùng phòng được.
- ~~`UnitService.deactivate` không khóa dòng phòng~~: sai, đã sửa ở mục "việc 13, sửa sau rà soát" ngay dưới (không khóa thì cuộc đua để lại phòng ngừng + hợp đồng có hiệu lực mà không cảnh báo). Phòng đã ngừng rồi thì vẫn 200 không kiểm (idempotent như trước).
- Áp sự kiện nằm ở `service/ContractCopyService` (brief chỉ ghi listener, repository, config), theo mẫu `PropertyCopyService` của leasing-service và quy ước chia tầng: log và số đo là nghiệp vụ, không để trong listener.
- Cảnh báo chỉ khi lệnh ghi thật sự ghi (tin cũ hơn thì không); tin phát lại cùng phiên bản trên phòng vẫn ngừng thì cảnh báo lại. Chỉ `ACTIVE` gây cảnh báo (Q-47: "hợp đồng có hiệu lực"), `NOTICE_GIVEN` thì không.
**Khác với kế hoạch:** thêm `ContractCopyService`, `EventSender`, `application.properties` của test, `UnitRepository.existsByIdAndActiveFalse`. `activeContractOnInactiveUnitWarnsAndCounts` kiểm thêm: hợp đồng nháp trên phòng đã ngừng không cảnh báo, không đếm. `deactivatePropertyWithContractOnAUnitIs409` kiểm cả khi phòng đã ngừng.
**Còn treo:** hợp đồng có trước khi hàng đợi được khai chỉ tới bằng phát lại của leasing-service (Q-38). Màn 21 muốn nêu tên khách và ngày kết thúc trong câu báo thì giao diện phải hỏi Cho thuê (Tài sản không giữ).

## Kế hoạch 2b, việc 13, sửa sau rà soát (2026-11-29)
**Lỗi:** dưới READ COMMITTED, (1) ngừng dùng phòng kiểm `contract_copy`, chưa thấy gì; (2) bên nhận ghi bản `ACTIVE`; (3) bên nhận đọc `unit.active` = true vì ngừng dùng chưa xác nhận, nên không cảnh báo; (4) bên nhận xác nhận; (5) ngừng dùng xác nhận. Kết quả: phòng ngừng dùng, hợp đồng có hiệu lực, không log, không đếm, đúng trường hợp Q-47 đòi phải báo. Tài liệu (Javadoc `UnitService`, `property-service.md`, mục nhật ký trên) đã nói quá mức bảo đảm.
**Đã làm:** `UnitService.deactivate` đọc lại phòng dưới khóa dòng (`refresh(unit, PESSIMISTIC_WRITE)`, như `reactivate`) trước phép kiểm hợp đồng. `ContractCopyService.applyContract` sau lệnh ghi đọc `active` bằng `UnitRepository.findActiveForShare` (`select active from unit where id = ? for share`, truy vấn gốc), thay `existsByIdAndActiveFalse` (đã bỏ). Bên lấy khóa dòng phòng trước thắng: bên nhận trước thì ngừng dùng thấy hợp đồng, 409; ngừng dùng trước thì bên nhận chờ, thấy phòng ngừng, cảnh báo và đếm. Thứ tự khóa: ngừng dùng phòng chỉ khóa `unit`; dùng lại phòng `property` rồi `unit`; bên nhận `contract_copy` rồi `unit`. Không thao tác nào giữ `unit` rồi xin khóa khác, nên không có vòng. Thêm `UnitDeactivateContractRaceTest`. Tài liệu: `property-service.md` (hai mục của "Bản sao hợp đồng", thứ tự khóa cuối cùng, mục "Khóa lạc quan", danh sách test).
**Cách chạy và kiểm:** test viết trước, gài lên `ContractCopyRepository.existsRunningOnUnit` (gốc trong proxy, như `UnitReactivateRaceTest`): ngừng dùng dừng sau phép kiểm, gửi tin `ACTIVE`, chờ bản sao xuất hiện hoặc có phiên chờ khóa (`pg_stat_activity`), rồi thả. Thứ tự ép được, nên đỏ ngay lần chạy đầu trên mã cũ: `[phòng ngừng dùng + hợp đồng ACTIVE mà không đếm] expected: 1.0 but was: 0.0`. Sau khi sửa: test mới, `ContractCopyListenerTest`, `DeactivateWithContractApiTest`, `UnitReactivateRaceTest`, `PropertyKindRaceTest`, `OwnerConcurrencyTest`: 19/19 xanh. `./mvnw -pl services/property-service -am clean verify`: property-service 89 test xanh, hai lần liên tiếp. Lần chạy trọn module đầu tiên có `ContractCopyListenerTest.sameVersionOverwrites` đỏ một lần (hết 15 giây): test gửi liền hai tin cùng phiên bản và giả định chúng được áp đúng thứ tự gửi. Đã sửa test: chờ bản đầu được ghi rồi mới gửi bản sau. (Lần `clean` toàn cụm bị chặn vì một tiến trình khác giữ jar của `libs/events`; đã `clean` riêng property-service.)
**Hệ quả phụ:** hai lần ngừng dùng cùng một phòng song song nay đều 200 với một sự kiện (trước là một bên 409 `CONCURRENT_UPDATE`).

## Kế hoạch 2b, việc 11: tệp đính kèm của hợp đồng và lịch phòng (2026-11-29)
**Đã làm:** `POST /v1/contracts/{id}/attachments` (loại `contract-file`, nhãn `SIGNED_CONTRACT`, `APPENDIX`, `OTHER`) và `GET /v1/contracts/{id}/attachments` trong `ContractController`, dùng lại `FileService` và đường báo xong, tải xuống của việc 5; `FileService.requireOwner` có nhánh `CONTRACT` (404 `CONTRACT_NOT_FOUND`, 409 `CONTRACT_CANCELLED`). Ba đường chỉ đọc ở `OccupancyController`: `GET /v1/units/{id}/occupancy`, `GET /v1/properties/{id}/occupancy`, `GET /v1/units/{id}/availability`, qua `OccupancyService` và `OccupancyQueryRepository` (JDBC, toán tử `&&` của `daterange`). Không có migration mới.
**Cách chạy và kiểm:** test viết trước. Đỏ: `ContractAttachmentApiTest` 4/4 (`Status expected:<201> but was:<404>`, đường chưa có); `OccupancyApiTest` chưa có mã nên 404 ở mọi đường. Xanh: `ContractAttachmentApiTest` 4, `OccupancyApiTest` 7. `./mvnw -pl services/leasing-service -am clean verify`: leasing-service 197 test xanh.
**Quyết định:**
- Ngày trong yêu cầu và phản hồi là ngày bao gồm cả hai đầu; cận trên lưu `[start, end + 1)` đổi về `end` khi trả, không thời hạn thì `to` null. Hai đường `occupancy` bắt buộc `from` và `to`, tối đa 24 tháng (400 `RANGE_TOO_LONG`), `from > to` là 400 `VALIDATION_FAILED`; `availability` có `to` tùy chọn và không giới hạn khoảng.
- `freeFrom` = ngày đầu tiên không nhỏ hơn `from` mà không dòng lịch nào phủ, null khi một dòng không thời hạn phủ tới vô cùng. Tính bằng một lượt qua các dòng kết thúc từ `from` trở đi (các dòng không chồng nhau).
- PostgreSQL: `daterange` có cận trên `infinity` là cận hữu hạn, nên `upper_inf` là `false`; mã so `upper(during) = 'infinity'` (lần đầu dùng `upper_inf` ra `+999999999-12-31`, test `openEndedContractHasNullTo` bắt được).
- `tenantName` chỉ là họ tên. `attachedBy` là `created_by` của tệp. Không giới hạn số tệp mỗi hợp đồng. Phòng ngừng dùng không có trong lịch cơ sở; phòng không có dòng nào vẫn có mặt.
- Nhãn sai là 400 `VALIDATION_FAILED` (`@Pattern` trên chuỗi, không dùng enum để không phụ thuộc cách Jackson báo lỗi).
**Khác với kế hoạch:** thêm `OccupancyQueryRepository` (kho đọc JDBC, theo quy ước chia tầng) thay vì để `JdbcTemplate` trong dịch vụ. Hai lớp test mới làm thêm Spring context và gây `FATAL: sorry, too many clients already` ở `ActivationRaceTest` (mỗi context giữ nhóm kết nối 10 trên PostgreSQL 100 kết nối chung). Cách xử lý: `OccupancyApiTest` dùng chung `ActivationApiTest.FixedClock` (cùng context, nên hợp đồng của test bắt đầu từ 05/12/2026), và `src/test/resources/application.properties` đặt `spring.datasource.hikari.maximum-pool-size=5` cho test.
**Còn treo:** lịch phòng chưa nêu "nhân viên đang giữ phòng" ngoài hợp đồng (chưa có nguồn khác ngoài `CONTRACT`); `conflicts` của `availability` chưa kèm hợp đồng hay khách (giao diện gọi `occupancy` nếu cần). Hợp đồng `NOTICE_GIVEN` sẽ hiện trong lịch khi 2d thêm trạng thái.

## Kế hoạch 2b, việc 12: phát lại toàn bộ của Cho thuê (2026-11-29)
**Đã làm:** `POST /v1/admin/republish` (ADMIN, 202 `{contracts, receivables}`) qua `controller/RepublishController` và `service/RepublishService`, theo mẫu của property-service. Một giao dịch `REPEATABLE READ`: mọi hợp đồng (mọi trạng thái, theo mã) một `ContractUpserted` với `version` đang lưu, rồi mọi bản tính (theo mã) một `ReceivableCalculated` với `calcNo` đang lưu. Dựng sự kiện qua `ContractEvents.publish` và `ReceivableEvents.publish`, không dựng lần hai. Không migration mới. Tài liệu: `dich-vu/leasing-service.md` (mục mới "Phát lại toàn bộ", danh sách lớp và test).
**Cách chạy và kiểm:** test viết trước. Đỏ: lượt đầu không biên dịch (`cannot find symbol: class RepublishService` ở `RepublishConsistencyTest`). Xanh: `RepublishApiTest` 3, `RepublishConsistencyTest` 1. `./mvnw -pl services/leasing-service -am clean verify`: leasing-service 201 test xanh (197 cũ + 4).
**Quyết định:**
- "Bản tính hiện hành" là chính dòng `receivable` (mỗi bộ hợp đồng, loại, kỳ chỉ một dòng, `calcNo` là lần tính hiện hành), nên không cần truy vấn "lớn nhất".
- Kỳ và số dư mở đầu chưa có sự kiện; thêm vào đây ở 2c, 2e.
- `RepublishApiTest` dùng chung `ActivationApiTest.FixedClock` để không thêm Spring context (bài học việc 11).
- Không xử lý N+1 ngoài mức rẻ; ghi trong tài liệu cách thêm `default_batch_fetch_size` khi cần.
**Khác với kế hoạch:** không. `republishEmitsEveryContractAndCurrentReceivable` kiểm thêm `version`, `calc_no`, `updated_at` không đổi.
