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
- Hibernate ghi log `WARN ... SQLState: 23505` mỗi lần trùng mã hay villa đã có đơn vị (lỗi người dùng bình thường). Có thể hạ mức log `org.hibernate.orm.jdbc.error` nếu thấy ồn. (Đã tắt ở kế hoạch 2b, việc 1.)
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
**Còn treo:** Hibernate (`SqlExceptionHelper`) của property-service vẫn ghi thông báo PostgreSQL (kể cả `Detail: Key (...)=(...)`) ở mức `WARN`/`ERROR` khi vi phạm ràng buộc trên đường HTTP; cần quyết định tắt logger đó hay để nguyên trước khi có dữ liệu thật. (Đã sửa ở mục "Kế hoạch 2b, việc 1: tắt log dữ liệu dòng của Hibernate": logger `org.hibernate.orm.jdbc.error` tắt mặc định cho mọi dịch vụ.)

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
**Hệ quả phụ:** ~~hai lần ngừng dùng cùng một phòng song song nay đều 200 với một sự kiện~~ sai, xem mục sửa lần 2 ngay dưới: lần sau vẫn thường nhận 409 `CONCURRENT_UPDATE`.

## Kế hoạch 2b, việc 13, sửa sau rà soát lần 2 (2026-11-29)
**Lỗi:** bản sửa lần 1 đặt `refresh(unit, PESSIMISTIC_WRITE)` sau `properties.get` (đọc cơ sở không khóa). Nếu một lần đổi chủ (ép tăng phiên bản mọi phòng, phát `UnitUpserted` mang chủ B) xác nhận đúng giữa hai bước đó, ngừng dùng thấy phòng ở phiên bản mới rồi phát chủ A ở phiên bản cao nhất. Bên nhận giữ bản phiên bản cao hơn, nên chủ cũ nằm lại ở bản sao tới sự kiện phòng kế tiếp; phản hồi 200 cũng mang chủ cũ.
**Đã làm:** `UnitService.deactivate` đọc cơ sở sau khi khóa dòng phòng. `Property` chưa có trong ngữ cảnh lưu trữ (`Unit` chỉ giữ `propertyId`, không có quan hệ), nên `get` là một câu SQL mới, thấy dữ liệu đã xác nhận. Tài liệu: Javadoc `UnitService.deactivate`; `property-service.md` (thứ tự đọc và khóa của ngừng dùng phòng, mục "Khóa lạc quan", danh sách test).
**Phát hiện thêm khi gỡ lỗi (log SQL tạm):** Hibernate làm `refresh` có khóa trên `Unit` thành hai câu: đọc phòng nối ngoài `unit_item` (không khóa), rồi `select … for no key update`. Khóa có được lấy, nhưng thực thể không được đọc lại sau khi có khóa. Vì vậy, trong thứ tự người rà soát nêu (đổi chủ giữ khóa phòng, ngừng dùng chờ), ngừng dùng ra 409 `CONCURRENT_UPDATE` chứ không phát chủ cũ. Chủ cũ chỉ lọt khi đổi chủ xác nhận trọn giữa lúc đọc cơ sở và lúc đọc phòng, và test 1 ép đúng thứ tự đó. Câu "hai lần ngừng dùng song song đều 200" ở lần sửa 1 cũng sai vì lẽ này. Bản sửa hợp đồng của lần 1 vẫn đúng: phép kiểm `contract_copy` là câu mới, chạy sau khi đã có khóa.
**Cách chạy và kiểm:** viết test trước: `UnitDeactivateOwnerChangeRaceTest`, 2 test ép thứ tự bằng chốt (gài lên `PropertyService.get` và `OutboxPublisher.publish`, như `RepublishConsistencyTest`). Trên mã cũ, test 1 đỏ ngay lần đầu: `[chủ nhà trong UnitUpserted phiên bản cao nhất] expected: <B> but was: <A>`; test 2 xanh (409). Sau khi sửa: trong test 1, đổi chủ chờ khóa phòng rồi thua khóa lạc quan (409, cơ sở vẫn của A), còn ngừng dùng phát chủ A, đúng với chủ hiện tại. Bộ `UnitDeactivateOwnerChangeRaceTest`, `UnitDeactivateContractRaceTest`, `UnitReactivateRaceTest`, `PropertyKindRaceTest`, `RepublishConsistencyTest`, `DeactivateWithContractApiTest`: 13/13 xanh. Chạy trọn module: property-service 91 test xanh (89 + 2), sau khi `clean` riêng module.
**Còn treo:** Javadoc và tài liệu của `reactivate` nói nó "đọc lại phòng dưới khóa dòng". Theo phát hiện trên, việc đọc thật ra diễn ra trước khi có khóa. Test `concurrentReactivationOfSameUnitIsBoth200WithOneEvent` xanh vì lần kia xác nhận trước khi `refresh` chạy. Nếu lần kia còn giữ khóa thì lần sau sẽ 409 `CONCURRENT_UPDATE` (vẫn an toàn). Chưa sửa vì ngoài phạm vi việc 13.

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

## Kế hoạch 2b, việc 14: `smoke.sh` qua khách thuê, hợp đồng, kích hoạt; tài liệu tổng (2026-11-29)
**Đã làm:** `infra/smoke.sh` thêm bước 14 đến 18: 14 tạo khách `Nguyễn Văn Kiểm Thử`, đọc lại nguyên dấu; 15 xin đường tải ảnh giấy tờ, `PUT` JPEG nhỏ bằng `curl` với đúng các tiêu đề trả về (trừ `content-length`) lên MinIO, báo xong, khách có đúng 1 ảnh; 16 gắn hàng đợi tạm thêm `leasing.#`, tạo nháp trên `P.101` (5.500.000, bắt đầu mùng 10 tháng sau theo giờ Việt Nam, không ngày kết thúc), xem trước hóa đơn đầu: tổng bằng cọc cộng tiền thuê chia ngày, tính lại trong script bằng số nguyên `(giá × ngày × 2 + dim) / (2 × dim)`; 17 kích hoạt (200, `ACTIVE`), nháp thứ hai mùng 20 chồng ngày: 409 `OCCUPANCY_OVERLAP`, hàng đợi tạm có đúng 3 `leasing.contract.upserted.v1` (trong đó `ACTIVE`) và 1 `leasing.receivable.calculated.v1` (`FIRST`); 18 ngừng dùng `P.101` ở property-service: 409 `HAS_ACTIVE_CONTRACT`, phòng còn `active`. Bước 13 thêm việc đợi tin phát lại ra hết hàng đợi tạm. `drain_queue` giữ thân tin (`truncate` 50000) để kiểm nội dung. Tài liệu: `ha-tang.md`, `ci.md`, `leasing-service.md` (rà toàn tệp: đoạn mở đầu, migration V1 đến V7, bảng "Cấu trúc mã", danh sách test), `README.md`, `CLAUDE.md`. CI không đổi: bước mới chỉ cần `curl` và cổng MinIO 9000 (Compose đã mở), cả kịch bản chạy khoảng một phút.
**Cách chạy và kiểm:** cụm dựng lại từ đầu (`down -v`, `up -d --build --wait`): `OK`; chạy lần hai trên cùng cụm: `OK` (mỗi lần cơ sở và phòng mới, ngày tính từ hôm nay). Ba lần cố ý làm hỏng, mỗi lần chạy lại thấy đỏ đúng bước rồi hoàn lại (không commit): (1) `Proration.prorate` làm tròn xuống (bỏ phần `+ daysInMonth`): bước 16 đỏ, "mong totalVnd 9403226 ... nhận 9403225" (5.500.000 × 22 ÷ 31 = 3.903.225,8); (2) tắt `@RabbitListener` của `ContractCopyListener`: bước 18 đỏ, "mong HTTP 409 ... nhận 200" sau 30 giây (kịch bản hoàn lại phòng sau mỗi lần ngừng dùng lỡ); (3) `alter table occupancy drop constraint occupancy_no_overlap` trong database đang chạy: bước 17 đỏ, "mong HTTP 409, nhận 200" (nháp chồng ngày kích hoạt được). Sau đó dựng lại cụm từ đầu (ràng buộc có lại) và chạy hai lần `OK`.
**Test toàn kho:** `./mvnw -B clean verify` xanh: libs/events 6, libs/common 136, property-service 91, leasing-service 201, gateway 37 (tổng 471).
**Quyết định:**
- Bước 18 không đợi bản sao hợp đồng bằng đoán thời gian: property-service không có API đọc bản sao, nên script thử ngừng dùng, nếu được (200) thì `reactivate` rồi thử lại tới hạn `BMY_SMOKE_WAIT`.
- Ngày nghiệp vụ lấy bằng `date -u -d '+7 hours'` (UTC+7), không phụ thuộc múi giờ máy và không cần cơ sở dữ liệu múi giờ của Git Bash.
- Hàng đợi tạm chỉ gắn `leasing.#` ở bước 16, sau khi tin phát lại của property đã được đợi hết ở bước 13, nên bước 17 đếm đúng 4 tin.
**Khác với kế hoạch:** thêm việc đợi tin ở bước 13; số tin của bước 17 là 4 (ba hợp đồng, một bản tính) vì nháp thứ hai cũng phát `ContractUpserted`.

## Kế hoạch 2b, còn treo (2026-11-29)
Gom từ sổ theo dõi của việc thực hiện; không việc nào chặn 2c. Các mục "nên sửa" đã sửa ở mục "Kế hoạch 2b, đợt sửa sau rà soát toàn nhánh" (ở dưới) và đã bỏ khỏi danh sách này; mục M6 và các điểm cần chủ dự án quyết ở cuối danh sách đến từ rà soát toàn nhánh.
- **Việc 1:** `ConstraintLogRedactionTest` chỉ kiểm `Exception.class`.
- **Việc 3:** mở rộng phép quét `everyDayBelongsToExactlyOneRentMonth` để kiểm ngày phát hành và `periodMonthFor` tiến đúng một tháng mỗi tháng tiền thuê (đúng hiện nay chỉ vì `issueDay <= 28`); chú thích các nhánh dự phòng không bao giờ chạy trong `RentCalendar` (`FIXED_DAY`); `RentMonth.days` phụ thuộc `Proration`. Nhắc việc sau: ngày đóng của `START_DAY` lấy từ ngày bắt đầu hợp đồng, nên mọi nơi dựng `RentCalendar` phải truyền ngày bắt đầu của hợp đồng (Q-08).
- **Việc 4:** chú thích ở `TenantApiTest` (khoảng dòng 888) nhắc một ràng buộc yêu cầu không hề gọi; sắp xếp theo `search_text` thay vì `fullName` (collation); bỏ dấu phân cách trong `q` khi tìm điện thoại; danh sách khách trả dạng `PagedModel` (đã ghi). Cần kiểm ở rà soát cuối: lỗi `@Version` lúc flush của leasing có ra 409 qua trình xử lý chung của `libs/common` không (dự kiến có).
- **Việc 5:** `stat()` nằm trong giao dịch (nay còn giữ khóa dòng tệp trong lúc gọi kho); `expiresAt` tải xuống tính sau khi ký; thiếu test "kho lỗi khi xóa/dọn thì giữ bản ghi"; `FILE_LIMIT_REACHED` không khóa dòng.
- **Việc 6:** `new UUID(0,0)` làm `excludeId` trong `FeeService.create`; thông báo lỗi bậc thang của `validateRate` đọc rối; nhật ký ghi 9 DTO (thực tế 10); `java.util.ArrayList` viết đủ tên trong `ratesOf`; chưa test PUT khoản phí bỏ qua `defaultQuantity` ở kiểu không `FIXED`, nhánh ném lại lỗi ràng buộc khác, và giới hạn `readingDay`/`issueDay` ở mức database; thứ tự import ở `PropertySettingsService`.
- **Việc 7:** `ContractService.list` nhận `(page, size)` thay vì `Pageable`; `updateWithStaleVersionIs409` nên kiểm không có sự kiện; `drain()` chờ 500 ms mỗi lần (lớp test chậm); `Contract.rentAt` ném `IllegalArgumentException` trước giai đoạn đầu (nơi gọi dễ ra 500); thiếu test tìm hợp đồng theo điện thoại. Việc 10 cần nhớ: ghi đè phí kiểu xóa-chèn chỉ đúng với nháp. Ánh xạ 409 cho đua lúc flush chưa có test.
- **Việc 8:** xem trước với `activationDate` quá khứ dùng kỳ đã chốt tính đến bây giờ (ghi rõ hoặc từ chối ngày quá khứ); `ContractController` trả thẳng record `FirstInvoice`; hai ràng buộc `CHECK` không tên trên `billing_period`; chặn 1.200 tháng.
- **Việc 9:** `ReceivableEvents` đọc lại bản sao khách, phòng; chưa có chỉ mục `receivable_line(receivable_id)`.
- **Việc 10:** rút ngắn có thể để giai đoạn giá, đơn giá ghi đè mang ngày sau ngày kết thúc mới; sửa khách phát lại không khóa bi quan các hợp đồng (đua thì 409); R7 chặn gửi lại ghi đè của khoản phí đã ngừng (chưa ghi); thiếu test đổi `mode` ghi đè, đổi riêng số lượng, hợp đồng `NOTICE_GIVEN`; `ContractService` dài khoảng 650 dòng (tách `ContractChangeService`). Cho 2c và kế hoạch 3: T và `affectedReceivables` chưa loại bản tính đã hủy (nhất quán với `receivable_line_rent_no_overlap`; quyết khi có hủy).
- **Việc 11:** ngày gần `LocalDate.MAX` gây `DateTimeException` (500) ở kiểm khoảng lịch; thiếu test `freeFrom` qua từ hai dòng hữu hạn liền nhau; hồ kết nối Hikari của test giới hạn 5 là cách chữa dung lượng (về lâu dài tăng `max_connections` hoặc dùng chung ngữ cảnh); `spansFrom` tải mọi dòng lịch của phòng từ `from`; `OccupancyApiTest.cleanUp` để lại khách và bản sao; chưa kiểm `to` thiếu hoặc ngày sai dạng ở các đường lịch có ra 400 `problem+json` qua trình xử lý chung.
- **Việc 12:** `RepublishConsistencyTest` chỉ phủ hợp đồng (chưa phủ dòng của bản tính) và chưa thử đột biến với `READ COMMITTED`; spy qua `AopTestUtils` dễ vỡ; `republishTwice` chỉ so phiên bản; phát lại tải mọi bản ghi (N+1 đã ghi).
- **Việc 13:** dùng lại phòng song song cho bên thua 409 `CONCURRENT_UPDATE` thay vì 200 khi lần kia xác nhận giữa câu đọc và câu khóa của `refresh` (đã ghi đúng ở tài liệu; muốn luôn 200 thì đổi sang truy vấn JPQL `@Lock` không nối `unit_item`). Chỉ cảnh báo với `ACTIVE`, không với `NOTICE_GIVEN` thấy lần đầu trên phòng đã ngừng; phát lại cùng phiên bản cảnh báo và đếm lại; `awaitDrained` giả định listener chạy một luồng; hai lần ngừng dùng đồng thời cùng 200 và một sự kiện (đã chấp nhận, ghi tài liệu).
- **Việc 14 / cả kế hoạch:** `smoke.sh` chưa kiểm sửa hợp đồng đang chạy, lịch phòng, tệp đính kèm hay phát lại của leasing trên cụm thật (đã có test tích hợp); bước 18 dựa vào thử-và-hoàn-lại vì property-service chưa có API đọc bản sao hợp đồng.
- **M6 (cho 2c):** kích hoạt đọc "kỳ nào đã chốt" mà không khóa; khi có thao tác chốt kỳ, thao tác đó phải xếp hàng với kích hoạt trên cùng cơ sở.
- **Cần chủ dự án quyết (người rà soát không phán xét):** hợp đồng đang chạy giữ `ownerId` chép lúc kích hoạt khi cơ sở đổi chủ; ở 2b một hợp đồng hết hạn không gia hạn được (hợp đồng sau đã chiếm ngày) sẽ chặn phòng cho tới khi có báo trả phòng và quyết toán (2d); khoản phí có ngày ngừng ở tương lai không sửa, không thêm giá, không bỏ ngừng được (hệ quả của R7).

## Kế hoạch 2b, đợt sửa sau rà soát toàn nhánh (2026-11-29)
**Đã làm:**
- `PendingFileCleanup` xử lý mỗi tệp trong một giao dịch riêng (`TransactionTemplate`): khóa dòng và đọc lại bằng `StoredFileRepository.findStalePendingForUpdate` (còn `PENDING`, quá hạn), không còn thì bỏ qua; còn thì xóa tệp trên kho, xóa bản ghi, xác nhận. `FileService.complete` và `FileService.delete` tải tệp bằng `findForUpdate` (khóa dòng), nên chạy lần lượt với lượt dọn: tệp vừa gắn không bao giờ bị dọn, tệp đã bị dọn thì báo xong nhận 404. Kho lỗi vẫn giữ bản ghi và ghi `WARN` qua `SafeExceptions`.
- Gia hạn: ngày kết thúc mới trước hôm nay (đồng hồ `Clock`, giờ Việt Nam) nhận 409 `END_DATE_TOO_EARLY` "Ngày kết thúc mới không được trước hôm nay (dd/MM/yyyy)."; đúng hôm nay được. Rút ngắn hợp đồng đã qua ngày kết thúc: một 409 `END_DATE_TOO_EARLY` "Hợp đồng đã qua ngày kết thúc: gia hạn hoặc báo trả phòng." cho mọi ngày mới.
- Gom chỗ đổi `occupancy_no_overlap` thành 409 `OCCUPANCY_OVERLAP` về `exception.OccupancyOverlap.translate`, dùng ở `ActivationService.reserve` và `ContractService.moveEndDate` (hành vi không đổi).
- `ActivationApiTest`: sự kiện `ContractUpserted` sau kích hoạt mang `ownerId` (cả khi chủ trên bản sao phòng vừa đổi) và `propertyId`.
- Tài liệu: `leasing-service.md` (sửa khách có phát lại; mục "Tệp" và `PendingFileCleanup`; bảng gia hạn, rút ngắn; quy tắc hợp đồng hết hạn; số test), `property-service.md`, Javadoc `UnitService.reactivate` và chú thích `UnitReactivateRaceTest` (dùng lại phòng song song: 200 với một sự kiện, hoặc 409 `CONCURRENT_UPDATE` cho bên thua; không bao giờ hai sự kiện; test giữ nguyên khẳng định vì nó ép thứ tự lần sau xác nhận trước khi lần đầu đọc lại), `docs/man-hinh/16-contractdetail.md` (dời tiêu đề "Trạng thái API" xuống dưới danh sách lỗi, sửa dòng "Không đủ quyền": nhân viên nhận 403 ở giai đoạn giá, lịch, ghi đè phí; thêm lỗi gia hạn, rút ngắn hợp đồng đã hết hạn), `libs-common.md` (`jdbc.warn` vẫn bật, `SafeExceptionsTest` 4 test), chú thích `spring.factories`, hai chỗ nhỏ trong nhật ký này.
**Cách chạy và kiểm:** test viết trước, đỏ trên mã cũ: `FileApiTest.cleanupSkipsFileAttachedAfterItsListWasRead` (bản ghi là spy; danh sách cũ được trả rồi tệp được báo xong trước khi lượt dọn tới nó) "expected: 0 but was: 1" (tệp đã gắn bị xóa); `ContractChangeApiTest.extendOfExpiredContractMustReachToday` "Status expected:<409> but was:<200>"; `shortenOfExpiredContractIs409WithOneMessage` nhận thông báo cũ "Ngày kết thúc sớm nhất được phép là 04/12/2026…". Sau khi sửa: `./mvnw -B -pl services/leasing-service -am clean verify` xanh: libs/events 6, libs/common 136, leasing-service 204. property-service chỉ đổi Javadoc và chú thích test: `./mvnw -B -pl services/property-service -am clean verify` xanh, property-service 91.
**Quyết định:** lượt dọn giữ khóa dòng tệp trong lúc gọi kho xóa tệp (một lời gọi mỗi tệp); `complete` giữ khóa trong lúc `stat` (như trước đã nằm trong giao dịch). Đúng trước, nhanh sau. Gia hạn về đúng ngày kết thúc đã qua nhận 409, không phải "không đổi gì". Test của lượt dọn dùng `@MockitoSpyBean` trên repository (proxy JDK nên không gọi được phương thức thật; danh sách cũ đọc bằng `findAllById`).
**Khác với yêu cầu:** không.
**Còn treo:** xem "Kế hoạch 2b, còn treo" ở trên.

## Kế hoạch 2c, việc 1: dọn nợ của 2b theo Q-51…Q-54 (2026-11-30)
**Đã làm:**
- Kích hoạt mà bộ tính không ra dòng nào (trả sau, cọc 0, đúng hạn) không lưu `receivable` và không phát `ReceivableCalculated`; phản hồi `firstReceivable: null` (Q-51). Xem trước vẫn trả `FirstInvoice` rỗng.
- `ActivationService.activate` trả `ContractActivationResponse`, dựng trong chính giao dịch kích hoạt (`ContractService.view` chạy bên trong); `ContractController.activate` chỉ chuyển tiếp. Bỏ `ActivationService.firstReceivable` (M5).
- `TenantService.update`: 409 `TENANT_CONTACT_REQUIRED` khi khách có hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN` và yêu cầu bỏ trống cả điện thoại lẫn email (`ContractService.hasRunningContract`, `ContractRepository.existsByTenantIdAndStatusIn`; Q-52, M4).
- `FileService.delete(fileId, admin)`: tệp `contract-file` của hợp đồng không còn `DRAFT` đòi ADMIN, STAFF nhận 403 `FORBIDDEN` (cờ `admin` do `FileController` lấy từ `Authentication`); mỗi lần xóa ghi một dòng `INFO` có mã tệp, loại, chủ thể và người xóa, không có tên tệp hay khóa kho (Q-53).
- Giới hạn 6 ảnh đếm `ATTACHED` cộng `PENDING` có `created_at` trong vòng `bmy.files.upload-ttl` (`StoredFileRepository.countAttachedOrRecentPending`, thay `countByOwnerTypeAndOwnerIdAndKind`; đồng hồ là bean `Clock`) (Q-54).
- `TenantRepository.findForShare` (`@Lock(PESSIMISTIC_READ)`, `for share`) thay `existsById` trong `ContractService.terms`, dùng cho tạo và sửa nháp (M2).
**Cách chạy và kiểm:** test viết trước, đỏ trên mã cũ: `postpaidZeroDepositActivationCreatesNoReceivable` (`$.firstReceivable` không phải null), `activationResponseIsBuiltInsideTheTransaction` (view chạy trong giao dịch `ContractService.view`), `removingBothContactsOfTenantWithActiveContractIs409` (200 thay vì 409), `staffCannotDeleteAttachmentOfActiveContract` (204 thay vì 403), `deleteIsLoggedWithoutPersonalData`, `expiredPendingUploadsDoNotCountTowardLimit` (409 thay vì 201). Sau khi sửa: `./mvnw -B -pl services/leasing-service -am clean verify` xanh: libs/events 6, libs/common 136, leasing-service 213.
**Quyết định:** cờ vai trò đi từ controller vào service để service dễ kiểm; hợp đồng "còn hiệu lực" của Q-52 là `ACTIVE` và `NOTICE_GIVEN`, đúng điều kiện kích hoạt. M2 không có test riêng (đua giữa hai giao dịch); `TenantService.update` ghi dòng khách nên tự xếp hàng sau khóa chia sẻ.
**Khác với kế hoạch:** thêm `@AfterEach` dọn hợp đồng ở `TenantApiTest` và dọn `receivable`, `occupancy`, `contract` trước mỗi test (các test mới tạo hợp đồng). `ReceivableRepository.findByContractIdAndKindAndPeriodIdIsNull` không còn nơi dùng, giữ lại. Một lần chạy đầu của cả module có `OwnerPropertyCopyTest.sameVersionOverwrites` hết giờ (chập chờn đã ghi ở "Kế hoạch 2b, còn treo", việc 13); chạy lại xanh.
**Còn treo:** không thêm.

## Kế hoạch 2c, việc 2: sự kiện kỳ tính phí và hai sự kiện của Tài chính (2026-11-30)
**Đã làm:**
- `libs/events`: bản ghi `leasing.BillingPeriodUpserted` (`leasing.billing-period.upserted.v1`), `finance.InvoiceUpserted` (`finance.invoice.upserted.v1`) và `finance.DepositSettled` (`finance.deposit.settled.v1`), thêm ba hằng số vào `RoutingKeys` (Q-34, Q-35). Hai sự kiện Tài chính khai báo trước khi dịch vụ Tài chính ra đời.
- Test: `FinanceEventsJsonTest` (khứ hồi, đọc được `InvoiceUpserted` có trường lạ `totalVnd`, khóa định tuyến); `LeasingEventsJsonTest` thêm khứ hồi `BillingPeriodUpserted` (`receivableCount` và `closedAt` null giữ null) và kiểm đúng tập khóa của `tenant`, `residence`, `ReceivableCalculated.Line` (trả nợ "Việc 2" của 2b).
- Tài liệu: `docs/dich-vu/libs-events.md` (bảng mới, mục sự kiện của Tài chính); bỏ dòng "Việc 2" khỏi "Kế hoạch 2b, còn treo".
**Cách chạy và kiểm:** test viết trước, đỏ: lỗi biên dịch "cannot find symbol" (chưa có `InvoiceUpserted`, `DepositSettled`, `BillingPeriodUpserted`, `RoutingKeys.*`). Sau khi viết: `./mvnw -B -pl libs/events clean verify` xanh, 13 test.
**Quyết định:** `EventJson.mapper()` đã tắt `FAIL_ON_UNKNOWN_PROPERTIES` từ trước (test chứng minh), nên không đổi cấu hình mapper và không phải chạy lại các dịch vụ khác.
**Khác với kế hoạch:** không.
**Còn treo:** không thêm.

## Kế hoạch 2c, việc 3: bộ tính đơn giá (2026-11-30)
**Đã làm:**
- `TariffCalculator` và `TariffLine` (gói `service`, Java thuần): `tiered` (một dòng cho mỗi bậc có lượng dùng, mô tả "Điện bậc 1 (0–100)", "Điện bậc 3 (trên 200)"), `flat`, `fixed` (đơn giá × số lượng, Q-15) và `perHead`; hai kiểu sau nhân trước, làm tròn một lần qua `Proration.prorate` (Q-11), số lượng 0 trả `null`, mô tả thêm " (N/M ngày)" khi chia ngày.
- `TariffCalculatorTest` (10 test): bảng mẫu 112, 96, 141, 145, 262, 30, 230, 35 kWh; tách dòng theo bậc; đúng ngưỡng 100 và 200; lượng 0; nước 9 và 12 m³; phí cố định 15/30 và 3/30; hai xe; 50.000 × 3 người × 10 ÷ 31 = 48.387; từ chối lượng âm và bảng bậc sai dạng.
- Tài liệu: mục "Tính từng khoản" trong `docs/dich-vu/leasing-service.md`.
**Cách chạy và kiểm:** test viết trước, đỏ: lỗi biên dịch "cannot find symbol" (chưa có `TariffCalculator`). Sau khi viết: `./mvnw -B -pl services/leasing-service -am verify -Dtest=TariffCalculatorTest` xanh, 10 test.
**Quyết định:** `upTo` là mức cộng dồn; bậc 2 trở đi ghi từ mức trước + 1 (khớp bảng mẫu "101–200"), bậc cuối ghi "trên <mức trước>". Bộ tính tự kiểm dạng bảng bậc như `FeeService`, để lỗi dữ liệu không thành tiền sai.
**Khác với kế hoạch:** không.
**Còn treo:** không thêm.

## Kế hoạch 2c, việc 4: đồng hồ và lần đọc nhận phòng (2026-11-30)
**Đã làm:**
- `V8__meter.sql`: bảng `meter` (chỉ mục duy nhất từng phần `meter_unit_type_uq` trên `(unit_id, type) where active`) và `meter_reading` với đủ cột và ràng buộc của cả lần đọc nhận phòng lẫn lần đọc theo kỳ (`meter_reading_kind_ck`, `_replaced_ck`, `_anomaly_ck`, `_period_uq`, `_move_in_uq`), để việc 5 không phải đổi bảng; nới hai ràng buộc kiểm của `stored_file` cho loại `meter-photo` và chủ thể `METER_READING`.
- `Meter`, `MeterReading` (mới ánh xạ phần nhận phòng), `ReadingKind`; `MeterRepository`, `MeterReadingRepository`, `ReceivableRepository.existsByContractIdAndKind`; `MeterService`, `MeterController` và sáu DTO. API: danh sách đồng hồ của phòng kèm lần đọc gần nhất, thêm và ngừng dùng đồng hồ (ADMIN), `PUT /v1/contracts/{id}/move-in-readings` thay cả bộ lần đọc nhận phòng, xin đường tải ảnh của một lần đọc.
- `FileService`: loại `meter-photo` (`application.yml`: JPEG, PNG, HEIC, 10 MB), chủ thể `METER_READING` (`requireOwner` kiểm lần đọc có), `complete` gắn ảnh vào lần đọc và thay ảnh cũ, `remove` (phần xóa chung của `delete`), `deleteQuietly`.
- Tài liệu: mục "Đồng hồ và lần đọc" trong `docs/dich-vu/leasing-service.md`, bảng cấu trúc, cấu hình, số migration.
**Cách chạy và kiểm:** test viết trước, đỏ: cả 11 test lỗi `BadSqlGrammarException ... delete from meter_reading` (chưa có bảng). Sau khi viết: `./mvnw -B -pl services/leasing-service -am clean verify` xanh, 234 test (11 của `MeterApiTest`).
**Quyết định:**
- Ảnh gắn vào lần đọc lúc **báo xong**, không lúc xin đường: `photoFileId` chỉ trỏ tới tệp đã `ATTACHED`, ảnh cũ còn dùng được tới khi ảnh mới xong. Thay ảnh làm trong giao dịch của `complete`, khóa dòng lần đọc; khóa ngoại `photo_file_id` là `on delete set null` để xóa ảnh bằng `DELETE /v1/files/{id}` không vướng.
- `PUT` nhận `BigDecimal` rồi kiểm `@Digits(fraction = 0)`: Jackson mặc định cắt phần lẻ khi đọc số vào `Long`, nên `12.5` sẽ thành 12 mà không báo lỗi.
- Đồng hồ đã ngừng dùng của đúng phòng đó nhận 400 `METER_NOT_IN_UNIT` (không có mã riêng trong brief). Hợp đồng chỉ `ACTIVE` mới nhập được (không cho `NOTICE_GIVEN`), đúng brief.
- `MeterApiTest` kế thừa `LeasingFilesTestBase` cho cả lớp (một Spring context mới: cần cả MinIO lẫn đồng hồ cố định).
**Khác với kế hoạch:** không. `unit_id` của `meter` không có khóa ngoại (như mọi bảng trỏ bản sao phòng).
**Còn treo:** `GET` các lần đọc nhận phòng của một hợp đồng chưa có (giao diện đọc qua phản hồi của `PUT`); việc 5 thêm lần đọc theo kỳ và ánh xạ các cột kỳ của `MeterReading`.

## Kế hoạch 2c, việc 5: mở kỳ, nhập chỉ số, cảnh báo bất thường (2026-11-30)
**Đã làm:**
- `BillingPeriod.open`; `MeterReading` ánh xạ các cột kỳ (`period_id`, `replaced`, `old_final_value`, `new_start_value`, `usage`, `anomaly`, người và giờ xác nhận) với `period`, `record`, `assess`, `confirmAnomaly`. Không có migration mới.
- `BillingPeriodService` (danh sách, mở tay, `openIfDue`, xem kỳ), `PeriodOpener` (việc định kỳ, `bmy.leasing.period-open-cron`, mặc định 00:05), `ReadingService` (phòng phải đọc theo Q-22, mốc trước theo Q-55, lượng dùng và thay đồng hồ theo Q-18, cờ bất thường theo Q-19, xác nhận, tính lại kỳ sau), `BillingPeriodEvents` (nơi duy nhất dựng `BillingPeriodUpserted`); `BillingPeriodController` với năm đường; tám DTO; truy vấn mới ở `BillingPeriodRepository`, `MeterReadingRepository`, `ContractRepository`, `MeterRepository`, `PropertyCopyRepository`.
- `MeterService.replaceMoveIn` gọi `ReadingService.refreshOpenReadings` trong cùng giao dịch (phán quyết R3).
- Test: `BillingPeriodApiTest` (5), `PeriodReadingApiTest` (13), `PeriodOpenerTest` (4), bộ dựng dữ liệu `PeriodTestData`. `ActivationApiTest` và `FixedClock` thành `public` để `PeriodOpenerTest` (gói `service`) dùng chung đồng hồ, nên cả ba lớp mới cùng Spring context với `OccupancyApiTest`, `RepublishApiTest` (không thêm context). `src/test/resources/application.properties` tắt lịch mở kỳ (`-`).
- Tài liệu: mục "Kỳ và chỉ số" trong `docs/dich-vu/leasing-service.md` (cùng cấu hình, cấu trúc, số test), `docs/man-hinh/04-meter.md` (quy tắc giảm chỉ số, thay đồng hồ, bất thường, API của màn).
**Cách chạy và kiểm:** test viết trước. Đỏ (sau khi thêm `PeriodOpener` rỗng để biên dịch được): 21/22 hỏng, các test API nhận 404 ở `POST /v1/properties/{id}/periods`, ba test của `PeriodOpener` không mở kỳ nào. Lần xanh đầu lộ một lỗi thật: sửa chỉ số tăng phiên bản 2 (câu truy vấn của phép tính tự flush thực thể vừa sửa, rồi lượng dùng đổi flush lần nữa); sửa bằng cách tính trước rồi mới đổi thực thể. Sau đó `./mvnw -B -pl services/leasing-service -am clean verify` xanh, 256 test ở leasing-service.
**Quyết định:**
- Mốc trước: lần đọc kỳ N−1 của **cùng hợp đồng**, không thì lần đọc nhận phòng, không thì không có mốc (`usage` null, vẫn nhập được). Lịch sử bất thường: tối đa ba lần đọc kỳ trước có lượng dùng của cùng hợp đồng, cùng đồng hồ; so bằng số nguyên, đúng biên 50% không đánh dấu.
- `PUT` chỉ số là tạo hoặc sửa: không gửi `version` khi tạo, bắt buộc khi sửa; lệch hay thiếu: 409 `CONCURRENT_UPDATE`. Chỉ đổi ngày đọc thì giữ xác nhận bất thường; đổi chỉ số, lượng dùng hay cờ thì bỏ.
- Nhập chỉ số giữ khóa chia sẻ trên dòng kỳ (`for share`) để chốt kỳ (việc 8) chạy lần lượt với các lần nhập.
- Sửa chỉ số kỳ N (hay lần đọc nhận phòng) tính lại các lần đọc của cùng hợp đồng, cùng đồng hồ ở các kỳ còn mở sau đó; làm chỉ số kỳ sau thành nhỏ hơn mốc thì 400 `READING_DECREASED` thay vì để lượng dùng âm.
- Xác nhận bất thường không đòi kỳ còn mở; ghi `CurrentUser.id()` như cột kiểm toán.
- `READING_NOT_REQUIRED` (400) cho đồng hồ không phải đọc trong kỳ; `READING_NOT_ANOMALOUS` (409) khi xác nhận lần đọc không có cờ (hai mã không có trong brief).
- Phòng phải đọc chỉ xét hợp đồng `ACTIVE` (brief; `NOTICE_GIVEN` của Q-22 thêm ở 2d).
**Khác với kế hoạch:** phản hồi lần đọc có thêm `oldFinalValue`, `newStartValue` (giao diện cần để sửa lần đọc thay đồng hồ). `PUT` và xác nhận trả cả dòng đồng hồ `{meterId, type, previous, reading}`.
**Còn treo:** hai người mở hai tháng khác nhau cùng lúc cho cơ sở chưa có kỳ nào có thể cùng lọt (chỉ ràng buộc trùng tháng chặn); khóa cơ sở của việc 8 dùng lại được. Danh sách phòng phải đọc tính từ dữ liệu hiện tại, kể cả khi xem kỳ đã chốt. `BillingPeriodUpserted` chưa có trong phát lại toàn bộ (việc 11).

## Kế hoạch 2c, việc 6: khoản phát sinh (2026-11-30)
**Đã làm:**
- `V9__one_off_charge.sql` (bảng `one_off_charge`, bốn ràng buộc kiểm đặt tên: loại, số tiền khác 0, cọc bổ sung dương, số âm phải có lý do); `OneOffCharge`, `OneOffKind`, `OneOffChargeRepository`, `OneOffChargeService`, `OneOffChargeController`, `OneOffChargeRequest`, `OneOffChargeResponse`; thêm `BillingPeriodRepository.findFirstByPropertyIdAndStatusOrderByPeriodMonthDesc` (kỳ `OPEN` mới nhất).
- API: `POST /v1/contracts/{id}/one-off-charges`, `PUT` và `DELETE /v1/one-off-charges/{id}`, `GET /v1/periods/{id}/one-off-charges` (kèm mã phòng, họ tên khách). Mã lỗi mới `ONE_OFF_NOT_FOUND`, `NO_OPEN_PERIOD`.
- Tài liệu: mục "Khoản phát sinh" trong `docs/dich-vu/leasing-service.md`, bảng cấu trúc, số migration.
**Cách chạy và kiểm:** test viết trước, đỏ: 12/12 lỗi `BadSqlGrammarException ... delete from one_off_charge` (chưa có bảng). Sau khi viết: 12/12 xanh; `./mvnw -B -pl services/leasing-service -am verify` xanh, 271 test ở leasing-service. Lần chạy `clean verify` đầu bị chặn vì tệp jar của `libs/events` đang bị tiến trình khác giữ, nên chạy không `clean` ở thư mục `target` của leasing-service đã xóa.
**Quyết định:**
- Quy tắc "chỉ sửa, xóa khi kỳ còn mở" nằm ở một hàm duy nhất `OneOffChargeService.requireEditable` để việc 10 nới ra. Thêm, sửa và xóa đều lấy khóa chia sẻ trên dòng kỳ (`findForShare`) để chốt kỳ chạy lần lượt.
- Giá trị kiểm trong service (400 `VALIDATION_FAILED`), vì quy tắc phụ thuộc cả loại, dấu số tiền và lý do; DTO chỉ kiểm có mặt, độ dài diễn giải, `version` khi sửa. Sửa được cả loại khoản. `DELETE` nhận `version` là tham số bắt buộc.
- Khoản phát sinh không đổi dòng hợp đồng và chưa phát sự kiện (việc 8 đưa lên bản tính kỳ).
**Khác với kế hoạch:** không.
**Còn treo:** `PeriodTestData.cleanUp` xóa thêm `one_off_charge`; test ở các lớp khác chèn khoản phát sinh phải tự dọn nếu không dùng bộ dựng này.

## Kế hoạch 2c, việc 5, sửa sau rà soát (2026-11-30)
**Đã làm:** rà soát chỉ ra `refreshOpenReadings` (đường R3, sửa lần đọc nhận phòng) đổi `usage` của lần đọc kỳ mà không giữ khóa chia sẻ trên kỳ như `enter`: sửa nhận phòng qua bước "chưa có bản tính `PERIOD`", chốt kỳ đầu đọc lượng dùng cũ, tạo bản tính, xong; rồi R3 ghi lượng dùng mới vào lần đọc của kỳ đã chốt (lệch bản tính). Sửa: một hàm chung `ReadingService.recompute` cho cả R3 và dây chuyền sang kỳ sau (`refreshLater`): khóa kỳ của từng lần đọc bằng `findForShare` trước khi xét trạng thái, theo `period_month` tăng dần (`MeterReadingRepository.findPeriodReadingsOfContract` thay `findInOpenPeriods`, mọi kỳ, không tải kỳ nào trước khi khóa); kỳ đã chốt mà lần đọc sẽ đổi (kể cả thành âm): 409 `PERIOD_CLOSED`, cả giao dịch hủy; không đổi thì để yên. `refreshLater` chọn lần đọc kỳ sau theo vị trí trong danh sách đã sắp, không tải kỳ trước khóa.
**Cách chạy và kiểm:** ba test mới trong `PeriodReadingApiTest`: `editingReadingRecomputesLaterOpenPeriod` (kỳ 11 và 12 cùng mở; sửa kỳ 11 tính lại lượng dùng và cờ của kỳ 12; kỳ 12 thành âm: 400 `READING_DECREASED`, không đổi gì), `dateOnlyEditKeepsAnomalyConfirmation`, `moveInEditWhoseFirstPeriodIsClosedIs409` (kỳ đặt `CLOSED` bằng SQL, chưa có bản tính: 409, lần đọc nhận phòng và lần đọc kỳ không đổi). Đỏ: chỉ `moveInEditWhoseFirstPeriodIsClosedIs409` hỏng (`expected:<409> but was:<200>`); hai test kia mô tả hành vi đã có nên xanh ngay. Xanh: `PeriodReadingApiTest` 16, `MeterApiTest` 11, `BillingPeriodApiTest` 5. Toàn module: `clean` không chạy được vì tệp jar của `libs/events` đang bị tiến trình khác giữ (bản dựng song song của việc 6), nên chạy `./mvnw -B -pl services/leasing-service -am verify` (không `clean`): xanh, 271 test ở leasing-service (gồm 12 của `OneOffChargeApiTest`).
**Quyết định:** thứ tự khóa: dòng hợp đồng (sửa nhận phòng) hoặc kỳ vừa sửa (nhập chỉ số), rồi các kỳ tăng dần; chốt kỳ không khóa hợp đồng nên không có vòng chờ. Lần đọc kỳ đã chốt mà phép tính không làm đổi thì không lỗi (sửa nhận phòng vẫn được khi kỳ đầu đã chốt nhưng lượng dùng không đổi, ví dụ chỉ đổi ngày).
**Khác với kế hoạch:** không.

## Kế hoạch 2c, việc 7: bộ tính hóa đơn kỳ của một hợp đồng (2026-11-30)
**Đã làm:**
- `PeriodCalculator`, `PeriodInput` (cùng `MeterUsage`, `FeeCharge`, `OneOff`), `PeriodResult` (gói `service`, Java thuần): ngày phát hành và hạn đóng, tiền thuê theo lịch (Q-04, Q-12, thu bù mỗi tháng một dòng, không vượt ngày kết thúc), điện nước mỗi kỳ chưa lên hóa đơn một nhóm dòng bậc thang riêng (Q-16), phí cố định và theo đầu người theo tháng dương lịch có thu bù và chia ngày (Q-14, Q-15), đơn giá tại ngày đọc (Q-17), phát sinh, hợp đồng quá ngày kết thúc cho kết quả rỗng giữ con trỏ (Q-25). Dòng dùng `ReceivableLine.Value`; diễn giải tiền thuê giống hóa đơn đầu.
- `PeriodCalculatorTest` (18): bảng kỳ 11 của dữ liệu mẫu (P.203 6.799.500, P.102 6.248.000, P.304 6.744.000, P.305 6.906.000, villa 45.000.000), phí tháng sót do vào muộn (30.000 + 300.000), hai kỳ điện tách bậc (540.000 + 70.000), thu bù tiền thuê, Q-25, kết thúc giữa tháng, theo ngày bắt đầu 16, trả sau, gửi xe và khoản đã ngừng, giá đổi giữa kỳ, rỗng, lượng 0, và test tính chất 18 kỳ liên tiếp cho 80 tổ hợp.
- Tài liệu: mục "Hóa đơn kỳ" trong `docs/dich-vu/leasing-service.md` (quy tắc, bảng ví dụ), bảng cấu trúc, số test.
**Cách chạy và kiểm:** test viết trước; đỏ với `PeriodCalculator.calculate` chưa viết (ném `UnsupportedOperationException`): 18/18 lỗi. Lần chạy đầu sau khi viết: 17/18 xanh, test tính chất hỏng ở trả sau ngày cố định, bắt đầu 15/01, kết thúc 14/01/2027 (`expected: 2027-01-14 but was: 2026-12-31`); đó là hệ quả đúng của Q-25 (xem quyết định), nên sửa điều kiện của test, không sửa mã. Sau đó `./mvnw -B -pl services/leasing-service -am clean verify` xanh, 290 test ở leasing-service.
**Quyết định:**
- Hạn đóng của bản tính = hạn đóng đầu tiên của lịch không trước ngày phát hành; với theo ngày bắt đầu lấy ngày đầu tháng tiền thuê từ `RentCalendar` (không sửa `RentCalendar`; phần ngày cố định là một hàm nhỏ trong `PeriodCalculator`).
- Giá phí của tháng thu bù lấy tại ngày cuối tháng đó, của tháng hiện tại tại ngày đọc. Phí tháng tính khi tháng có ít nhất một ngày nằm trong [ngày bắt đầu, ngày kết thúc].
- Nhãn điện nước `"<tên khoản> kỳ MM/yyyy"` (ví dụ `Điện kỳ 11/2026 bậc 1 (0–100)`); chỉ số đi trong `readingFrom`/`readingTo` của dòng, không ghi vào diễn giải.
- Khoản phát sinh thành dòng `quantity` 1, đơn giá = số tiền, như dòng cọc của hóa đơn đầu.
**Khác với kế hoạch:** brief viết diễn giải điện nước kèm chỉ số ("Điện kỳ 11/2026: 4.182 → 4.327, bậc 1"); theo chỉ dẫn của người điều phối dùng nhãn không có chỉ số, chỉ số nằm ở cột riêng.
**Còn treo:** trả sau, ngày cố định, kết thúc giữa tháng trước ngày đọc của tháng đó (ví dụ kết thúc 14/01, đọc 25/01): phần tiền thuê cuối không vào hóa đơn kỳ nào (Q-25 bỏ qua hợp đồng); quyết toán ở 2d phải thu phần này.

## Kế hoạch 2c, việc 8: chốt kỳ, bản tính hóa đơn kỳ, khóa theo cơ sở (2026-11-30)
**Đã làm:**
- `V10__contract_billing_state.sql`: bảng `contract_billing_state` (con trỏ phí tháng, khóa và khóa ngoại đặt tên, xóa theo hợp đồng) và hai cột `receivable.rent_through_before`, `fees_through_before` (phán quyết R1) với `receivable_fees_through_before_ck`, `receivable_pointers_period_ck`. Thực thể `ContractBillingState`, `ContractBillingStateRepository`; `Receivable.period(...)` (bản tính kỳ kèm hai con trỏ đầu vào); `BillingPeriod.close`.
- `PropertyLock` (khóa tư vấn `pg_advisory_xact_lock(hashtextextended('leasing.property:' || id, 0))`, chỉ trong giao dịch), `PeriodInputAssembler` (gom `PeriodInput` từ database), `PeriodCloseService` và `POST /v1/periods/{id}/close` (`PeriodCloseRequest`, `PeriodCloseResponse`); `PeriodNotReadyException` + `PeriodNotReadyHandler` (409 `PERIOD_NOT_READY` kèm `errors[]`). Truy vấn mới: `BillingPeriodRepository.findPropertyId`, `findForUpdate`; `ContractRepository.findByPropertyIdAndStatusOrderById`; `ReceivableRepository.lastPeriodBilled`; `MeterReadingRepository.findPeriodReadingsBetween`; `OneOffChargeRepository.findBetween`.
- `ActivationService` lấy khóa cơ sở sau dòng bản sao phòng, trước khi tính hóa đơn đầu; `BillingPeriodService.open` và `openIfDue` lấy khóa cơ sở trước mọi bước kiểm (đóng lỗ hở của việc 5: hai tháng khác nhau mở cùng lúc cho cơ sở chưa có kỳ). `PeriodCalculator`: con trỏ phí ra = tháng sau hơn giữa con trỏ vào và tháng của kỳ (một dòng, test `feePointerNeverMovesBackwards`).
- Test: `PeriodCloseSampleDataTest` (2, đồng hồ cố định 25/11/2026 17:40, `FixedClock` công khai), `PeriodCloseApiTest` (11), `PeriodCloseRaceTest` (1); `PeriodTestData` thêm bộ dựng hợp đồng có giá và ngày kết thúc, bảng giá mẫu, bản tính kỳ và con trỏ phí chèn thẳng, nhập chỉ số, xác nhận bất thường, chốt kỳ; `cleanUp` xóa thêm `contract_billing_state`, `fee_rate`, `fee_item`.
- Tài liệu: mục mới "Chốt kỳ" trong `docs/dich-vu/leasing-service.md`; sửa "Kích hoạt" (khóa cơ sở, đồng thời với chốt kỳ), "Kỳ và chỉ số" (mở kỳ dưới khóa cơ sở), "Hóa đơn kỳ" (con trỏ phí không lùi), bảng cấu trúc, số migration, số test; `docs/man-hinh/03-billing.md` (API chốt kỳ, điều kiện chặn, lỗi).
**Cách chạy và kiểm:** test viết trước; đỏ: `PeriodCloseApiTest` 11/11, `PeriodCloseSampleDataTest` 2/2, `PeriodCloseRaceTest` 1/1 hỏng vì `POST /v1/periods/{id}/close` trả 404 (dữ liệu mẫu dựng xong tới bước chốt), `PeriodCalculatorTest.feePointerNeverMovesBackwards` hỏng (`expected: 2026-12 but was: 2026-11`). Sau khi viết: cả bốn lớp xanh ngay lần đầu; kỳ 11 của Apartment ra đúng 10 bản tính, tổng 67.004.500, từng phòng đúng cột "Tổng" của `du-lieu-mau.md` mục 5. Bỏ tạm lời gọi `PropertyLock` trong `ActivationService`: `PeriodCloseRaceTest` đỏ hai lần liền (tháng 12 không ở dòng `RENT` nào); trả lại: `PeriodCloseRaceTest` xanh 5 lần liên tiếp, `ActivationRaceTest` xanh. `./mvnw -B -pl services/leasing-service -am clean verify` xanh, 305 test ở leasing-service.
**Quyết định:**
- "Điện nước, khoản phát sinh đã lên hóa đơn" suy từ kỳ của bản tính `PERIOD` mới nhất của hợp đồng (M): bản tính kỳ N gom mọi lần đọc kỳ và khoản phát sinh của hợp đồng ở các kỳ sau M đến N. Không thêm cột trên `receivable_line`. Lý do: lần đọc lượng dùng 0, hay khoản điện bị hợp đồng bỏ hoặc đã ngừng, không ra dòng nào nhưng vẫn là "đã xét"; cách suy theo dòng sẽ xét lại chúng mãi và tính tiền nếu sau này bỏ ghi đè. Kỳ bị bỏ (Q-25, rỗng) không có bản tính nên mọi thứ của nó tích lại (Q-16).
- Con trỏ phí chỉ được ghi khi tạo bản tính (kết quả rỗng giữ nguyên hai con trỏ), đúng bước 3 của brief.
- Đơn giá điện nước của một lần đọc lấy tại ngày đọc của kỳ của lần đọc đó (`billing_period.reading_date`), không phải ngày đọc thật của lần đọc; ghi đè của hợp đồng thắng đơn giá cơ sở khi có hiệu lực tại ngày đó. Có hơn một khoản theo đồng hồ cùng loại thì lấy khoản đầu theo tên.
- Số người = 1 + số người ở cùng đang ghi trên hợp đồng (theo chỉ dẫn của người điều phối; Q-14 nói "tại ngày đọc", chưa có lịch sử người ở cùng).
- `PropertyLock` là lớp `final`, kiểm "đang trong giao dịch" bằng `TransactionSynchronizationManager` thay cho `@Transactional(MANDATORY)` (không cần proxy).
- `PERIOD_NOT_READY` cần `errors[]` mà `DomainException` của `libs/common` không mang, nên có một `@RestControllerAdvice` riêng đứng trước bộ xử lý chung, thay vì sửa thư viện chung.
**Khác với kế hoạch:** brief ghi `BillingPeriod close(UUID, long)`; `PeriodCloseService.close` trả `PeriodCloseResponse` vì phản hồi phải dựng trong giao dịch chốt. `ReceivableEvents` không phải sửa: nó đã đọc `periodId`, `periodMonth`, `issueImmediately` từ bản tính.
**Còn treo:** hợp đồng `NOTICE_GIVEN` (Q-23) chưa được chốt kỳ xét (2d). Chưa có test đua riêng cho hai lần mở hai tháng khác nhau (lỗ hở đã đóng bằng khóa cơ sở). Cách "đã lên hóa đơn" theo kỳ của bản tính mới nhất: việc 10 (tính lại một kỳ cũ) cần nhớ phạm vi kỳ của mỗi bản tính là (kỳ của bản tính `PERIOD` trước đó, kỳ của nó].

## Kế hoạch 2c, việc 9: nghe trạng thái hóa đơn của Tài chính (2026-11-30)
**Đã làm:**
- `V11__receivable_invoice_status.sql`: `receivable.invoice_status`, `issued_calc_no` (ràng buộc đặt tên: ba giá trị, >= 1, hai cột cùng null hoặc cùng có). `Receivable` ánh xạ hai cột chỉ đọc và có `isIssued()`.
- Hàng đợi `leasing.finance-invoice` (+ `.dlq`) gắn `finance.invoice.upserted.v1`; `FinanceInvoiceListener` theo mẫu `PropertyCopyListener`; `ReceivableRepository.recordInvoiceStatus` là một câu `update` có điều kiện (`issued_calc_no is null or <= :calcNo`), không nạp rồi lưu thực thể.
- Sửa test chập chờn `OwnerPropertyCopyTest.sameVersionOverwrites`: chờ bản đầu được ghi rồi mới gửi bản sau (như `ContractCopyListenerTest` của property-service). `UnitCopyTest` không có mẫu này. Bỏ ghi chú chập chờn khỏi "Kế hoạch 2b, còn treo".
- Test: `FinanceInvoiceListenerTest` (9), `FinanceInvoiceListenerBindingsTest` (1). Tài liệu: mục "Trạng thái hóa đơn từ Tài chính" trong `docs/dich-vu/leasing-service.md`.
**Cách chạy và kiểm:** test viết trước, đỏ vì chưa biên dịch được (thiếu `FinanceInvoiceListener`, `FINANCE_INVOICE_QUEUE`, `isIssued`); xanh sau khi viết mã. Cả module: 315 test xanh (`clean verify`).
**Sửa vòng 1 (phán quyết R4, sau rà soát):** hai sự kiện cùng `calcNo` giờ xếp theo `aggregateVersion` của phong bì, không theo thứ tự giao tin: `V12__receivable_invoice_version.sql` thêm `invoice_version` (thay ràng buộc cặp bằng ràng buộc ba cột), câu `update` chỉ ghi khi `calcNo` không vượt `calc_no` hiện hành và (`calcNo`, `version`) >= cặp đang lưu theo thứ tự từ điển. `calcNo` vượt hiện hành bị bỏ kèm một `WARN`, không phải lỗi. Test thêm: `lateDraftAfterIssuedForSameCalcNoIsIgnored`, `voidedThenLateIssuedSameCalcNoStaysVoided`, `higherAggregateVersionSameCalcNoOverwrites`, `newerCalcNoWinsRegardlessOfAggregateVersion`, `eventForCalcNoAboveCurrentIsIgnoredWithWarn`; các test cũ gửi `aggregateVersion` độc lập với `calcNo`. Tài liệu: bỏ chỗ nói nhầm `@Version` (không có), ghi bên nghe không đổi `updated_at/by`; `libs-events.md` ghi Tài chính phải tăng `aggregateVersion`.
**Quyết định:** trạng thái lạ, `receivableId` rỗng hoặc `calcNo` < 1 bị coi là tin hỏng (ném lỗi, sang hàng đợi lỗi) ngay lúc đọc, trước `runOnce`. Câu lệnh ghi trả 0 dòng thì kiểm `existsById` để phân biệt "cũ hơn" (im lặng) với "không có khoản phải thu" (WARN chỉ có mã).

## Kế hoạch 2c, việc 8, sửa sau rà soát (2026-11-30)
**Đã làm:** rà soát chỉ ra không test nào kiểm cách `PeriodInputAssembler` chọn khoản phí, đơn giá, số lượng và số người (các quy tắc này quyết số tiền, việc 10 dùng lại), và mã đã viết không theo lối test trước. Thêm năm test vào `PeriodCloseApiTest`, mỗi ca chốt kỳ 11 của một hợp đồng qua API, so từng dòng "loại, số lượng, đơn giá, số tiền" với số tính tay: `overrideRateAppliesOnlyFromItsEffectiveDate` (điện giá riêng 1.800 từ 01/11: 50 kWh = 90.000; nước giá riêng từ 26/11 không dùng: 5 m³ × 17.000; phí dịch vụ riêng 250.000 từ 31/10 và 200.000 từ 26/11: tháng 10 thu bù và tháng 11 đều 250.000; tổng 6.675.000), `excludedFeesGiveNoLines` (điện và phí dịch vụ bị bỏ: chỉ tiền thuê và nước, 6.085.000), `endedFeesStopFromTheirEndDate` (điện ngừng 25/11, phí dịch vụ ngừng 20/11, rác ngừng 26/11: không dòng điện; tháng 10 có cả hai phí, tháng 11 chỉ rác; 6.485.000), `fixedQuantityOverrideAndPerHeadFee` (gửi xe 2 × 100.000, phí dịch vụ số lượng 0 không dòng, rác 3 người × 20.000; 6.260.000), `failureOnALaterContractRollsBackTheWholeClose` (hợp đồng tính sau có sẵn bản tính kỳ 11 chèn thẳng nên lưu bản tính của nó vi phạm `receivable_contract_kind_period_uq` giữa lượt: 500, kỳ còn `OPEN` phiên bản 0, không bản tính mới, con trỏ phí của hợp đồng đầu vẫn 2026-10, không dòng nào trong bảng chờ gửi).
**Cách chạy và kiểm:** năm test xanh ngay với mã đã có: không lộ lỗi nào của bộ gom. Để chắc các test có tác dụng, sửa tạm bộ gom (bỏ kiểm "bị bỏ", bỏ kiểm "đã ngừng", số người = 1) rồi chạy: 3 test hỏng đúng chỗ (`endedFeesStopFromTheirEndDate` 6.885.000 thay vì 6.485.000, `excludedFeesGiveNoLines` 6.485.000 thay vì 6.085.000, `fixedQuantityOverrideAndPerHeadFee` 6.220.000 thay vì 6.260.000); trả lại mã. `PeriodCloseApiTest` 16, `PeriodCloseSampleDataTest` 2 xanh; `./mvnw -B -pl services/leasing-service -am clean verify` xanh, 320 test.
**Khác với kế hoạch:** không đổi mã chính.

## Kế hoạch 2c, việc 10: tính lại bằng tay và tự động, đánh dấu kỳ sau cần tính lại (2026-11-30)
**Đã làm:**
- `V13__receivable_recalc.sql`: `receivable.needs_recalc` (mặc định false), `receivable.last_reason` (ràng buộc `receivable_last_reason_ck`). `Receivable`: `sameAs`, `clearLines` + `recalculated` (thay cả bộ dòng, `calcNo` + 1, hủy khi rỗng, hết hủy khi có dòng lại), `markNeedsRecalc`, `clearNeedsRecalc`. `ReceivableEvents` đưa `last_reason` vào `reason`.
- `RecalculationService`: `recalculate` (bằng tay), `recalculateUnissued` (sáu thao tác hợp đồng), `lockForPeriodData` + `afterPeriodDataChange` (chỉ số, khoản phát sinh của kỳ đã chốt, lần đọc nhận phòng), `ofPeriod`. `ReceivableController`: `POST /v1/receivables/{id}/recalculate`, `GET /v1/periods/{id}/receivables`; DTO `RecalculateRequest`, `ReceivableResponse`. `PeriodInputAssembler.assembleAsOf` (gom "tại bản tính đó"); `FirstInvoiceCalculator.rentLine`, `depositLine` công khai cho tính lại hóa đơn đầu. Truy vấn mới: `ReceivableRepository.lockOfContract` (`for update`, "đã phát hành" đọc dưới khóa), `idsInOrder`, `findContractId`, `rentCalculatedThroughBefore`, `lastPeriodBilledBefore`, `findCovering`, `findByPeriodId`; `MeterReadingRepository.nextPeriodMonth`, `firstPeriodMonths`. Bỏ `findWithRentEndingOnOrAfter`, `existsByContractIdAndKind` (không còn ai dùng).
- `ContractService`: gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí, người ở cùng lấy `PropertyLock` sau khóa hợp đồng (gia hạn, rút ngắn: sau dòng bản sao phòng; rút ngắn trước khi đọc T), tự tính lại sau khi ghi, trả `ContractService.Change`; `RentPeriodAddedResponse` đổi tên thành `ContractChangeResponse`, dùng cho cả sáu đường. `ReadingService`: kỳ đã chốt sang `correctClosed`; `recompute` nhận `closedAllowed`; `refreshOpenReadings` thành `refreshAfterMoveIn`. `OneOffChargeService`: `requireEditable` thành `lockForEdit`. `MeterService`: bỏ `MOVE_IN_READING_LOCKED`, theo quy tắc tính lại.
- Test: `RecalculationApiTest` (8), `AutoRecalculationTest` (9), cùng context với chốt kỳ (đồng hồ 25/11/2026); `PeriodTestData.p203History` (P.203 dựng qua API tới hết kỳ 11), `markIssued`, `periodReceivableOf`, `firstReceivableOf`. Sửa test cũ theo hành vi mới: `ContractChangeApiTest` (thêm `rentPeriodRecalculatesUnissuedFirstReceivable`; test "liệt kê" giờ dùng hóa đơn đầu đã phát hành), `MeterApiTest`, `OneOffChargeApiTest`, `PeriodReadingApiTest`.
- Tài liệu: `docs/dich-vu/leasing-service.md` (mục mới "Tính lại"; sửa "Sửa hợp đồng đang chạy", "Đồng hồ và lần đọc", "Kỳ và chỉ số", "Khoản phát sinh", "Chốt kỳ", cấu trúc mã, số test); `docs/nghiep-vu/12-sua-sai-va-ghi-dao.md` (A1b, quy tắc, kiểm thử); `docs/man-hinh/03-billing.md`, `04-meter.md`, `16-contractdetail.md` (API).
**Cách chạy và kiểm:** test viết trước; đỏ: `RecalculationApiTest` 8/8 hỏng (đường chưa có: 404, `code` `NOT_FOUND`), `AutoRecalculationTest` 8 hỏng + 1 lỗi (409 `PERIOD_CLOSED` thay vì 200/403, thiếu `affectedReceivables`, 2xx thay vì 5xx, cột `needs_recalc` chưa có). Sau khi viết: hai lớp xanh lần đầu. `./mvnw -B -pl services/leasing-service -am clean verify` (`clean` chạy được) xanh, 342 test. `PeriodCloseRaceTest` và `ActivationRaceTest` xanh 3 lần liên tiếp.
**Quyết định:**
- "Khác trước" = cả bộ dòng theo thứ tự và tổng khác; giống hệt thì không ghi, không sự kiện, chỉ tắt `needs_recalc` nếu đang bật (ai đó đã tính lại nó).
- Bản tính đã phát hành mà một thay đổi làm khác đi được đánh dấu `needs_recalc` (không sự kiện) ngoài việc nằm trong `affectedReceivables`: chỉ số và khoản phát sinh không có chỗ trả `affectedReceivables`, cờ là cách duy nhất để màn biết; `GET /v1/periods/{id}/receivables` hiện cờ.
- T khi tính lại bản tính kỳ = muộn hơn giữa `rent_through_before` và `period_to` lớn nhất của dòng `RENT` thuộc các bản tính đứng trước nó: nếu một bản tính trước vừa được tính lại dài thêm (gia hạn mở thêm tháng), bản sau không thu chồng (`receivable_line_rent_no_overlap` sẽ chặn cả giao dịch). Không ghi lại `contract_billing_state` vì con trỏ phí ra chỉ phụ thuộc con trỏ vào và tháng của kỳ.
- Bản tính đã hủy vẫn giữ khoảng kỳ của nó (`lastPeriodBilled`, `lastPeriodBilledBefore` đều đếm nó): điện nước, khoản phát sinh của các kỳ nó phủ không trôi sang bản sau; đưa lại bằng cách tính lại nó.
- Sửa dữ liệu kỳ đã chốt: tính lại bản tính **phủ** kỳ đó (bản `PERIOD` đầu tiên từ kỳ đó trở đi), không nhất thiết của đúng kỳ đó (kỳ bị bỏ vì rỗng thì dữ liệu của nó lên bản sau). Kỳ đã chốt chỉ sửa chỉ số đã có, không nhập mới (409 `PERIOD_CLOSED`), và không kiểm "phòng phải đọc" (tính theo hợp đồng hiện tại). Sửa chỉ số đánh dấu bản tính phủ kỳ của lần đọc kế tiếp trên cùng đồng hồ (nếu khác bản vừa tính lại).
- Lần đọc nhận phòng: quy tắc phát hành xét bản tính phủ kỳ của lần đọc kỳ đầu tiên trên mỗi đồng hồ; luôn lấy khóa cơ sở (kể cả khi chưa có kỳ nào chốt).
- Quyền "đã phát hành thì chỉ ADMIN" kiểm trong service (đọc `ROLE_ADMIN` từ `SecurityContextHolder`), vì "đã phát hành" phải đọc dưới khóa; không dùng `@PreAuthorize`.
- `ReadingService` nhận `RecalculationService` qua `@Lazy` (vòng `RecalculationService` → `PeriodInputAssembler` → `ReadingService`).
**Khác với kế hoạch:** `recalculateUnissued` trả `List<Receivable>` (bản đã phát hành bị ảnh hưởng) thay vì `void`; `recalculate` (dịch vụ) trả `ReceivableResponse` dựng trong giao dịch. Theo phán quyết của người điều phối, thêm khoản phát sinh vẫn chỉ vào kỳ đang mở; test của brief `oneOffAddedToClosedPeriodRecalculates` thành `oneOffEditedInClosedPeriodRecalculates` (khoản thêm lúc kỳ 11 còn mở, sửa rồi xóa sau khi chốt). Thêm `staffCannotCorrectReadingUnderIssuedReceivable`, `moveInCorrectionFollowsIssuedRule` và test 404/quyền.
**Còn treo:** chưa có cách thêm một khoản phát sinh **mới** vào kỳ đã chốt (Q-21 nói "muốn đưa vào kỳ đã chốt thì tính lại bản tính kỳ đó"; brief nói "thêm hay sửa khoản phát sinh của kỳ đã chốt"; phán quyết giữ "thêm vào kỳ mở mới nhất"). Chưa có test đua giữa sửa dữ liệu kỳ đã chốt và chốt kỳ sau (thứ tự khóa bảo đảm). Xác nhận bất thường ở kỳ đã chốt không theo quy tắc phát hành (không đổi số tiền). `ContractService` dài hơn 700 dòng.

## Kế hoạch 2c, việc 10, sửa sau rà soát (2026-11-30)
**Đã làm:**
- Phán quyết R5(a), Q-30 "tính lại dùng lịch và khoảng ngày đã lưu": bản tính kỳ giữ đúng khoảng ngày của từng dòng `RENT` đã lưu và chỉ tính lại giá (như hóa đơn đầu, `FirstInvoiceCalculator.rentLine`, lịch đã lưu); điện nước, phí tháng, khoản phát sinh vẫn tính lại bằng `PeriodCalculator` (dòng tiền thuê của bộ tính bị bỏ). Lỗi rà soát chỉ ra: hợp đồng kết thúc giữa tháng, kỳ N−1 thu [đầu tháng, ngày kết thúc] và đã phát hành, gia hạn, chốt kỳ N (thu tiếp từ T), rồi quản trị tính lại N−1: bộ tính cũ thu lại trọn tháng, chồng dòng của kỳ N, vi phạm `receivable_line_rent_no_overlap` (500). Bỏ cách nâng T theo bản tính đứng trước và truy vấn `rentCalculatedThroughBefore`; `rent_through_before` còn lưu, vẫn đưa vào bộ tính nhưng không ảnh hưởng kết quả tính lại.
- `confirmAnomaly` theo quy tắc phát hành ở kỳ đã chốt (STAFF 403 khi bản tính phủ kỳ đã phát hành), thứ tự khóa kỳ → hợp đồng → khóa cơ sở và bản tính → lần đọc (`MeterReadingRepository.findRef` đọc mã, không nạp thực thể).
- Phán quyết R5(b), Q-21: `POST /v1/contracts/{id}/one-off-charges` nhận `periodId` tùy chọn (`OneOffChargeService.addToPeriod`): kỳ đã chốt theo quy tắc phát hành, rồi tự tính lại; hợp đồng không có bản tính ở kỳ đó: 409 `PERIOD_CLOSED`; kỳ của cơ sở khác: 400. `ReceivableRepository.existsByContractIdAndPeriodId`.
- Lặt vặt: bản đã phát hành mà tính ra giống hệt thì tắt `needs_recalc`; loại bản tính chưa tính lại được (quyết toán, 2d) bị đường tự động bỏ qua, đường bằng tay trả 409 `RECEIVABLE_KIND_NOT_SUPPORTED`.
- Test: `AutoRecalculationTest` +7 (`periodRecalcKeepsStoredRentRangeAfterExtension`, `retroactiveRentPeriodRepricesStoredRanges`, `confirmAnomalyInClosedPeriodFollowsIssuedRule`, `oneOffAddedToClosedPeriodRecalculates`, `oneOffAddedToClosedPeriodFollowsIssuedRule`, `oneOffAddedToPeriodOfAnotherPropertyOrSkippedPeriodIsRejected`, `needsRecalcClearedWhenIssuedReceivableIsIdenticalAgain`), `RecalculationApiTest` +1 (`settlementReceivableIsNotRecalculatedYet`). Tài liệu: `leasing-service.md` ("Tính lại", "Khoản phát sinh", "Kỳ và chỉ số", "Chốt kỳ", số test), `nghiep-vu/12-sua-sai-va-ghi-dao.md`.
**Cách chạy và kiểm:** test viết trước; đỏ: 7 hỏng (gia hạn nêu kỳ 11 đã phát hành trong `affectedReceivables` vì bộ tính thu lại trọn tháng 12; thêm vào kỳ đã chốt 409 thay vì 201/403/400; xác nhận bất thường 200 thay vì 403; cờ không tắt; quyết toán 500 thay vì 409). `retroactiveRentPeriodRepricesStoredRanges` xanh cả trên mã cũ (cùng kết quả bằng đường khác), giữ làm test hồi quy. Sau khi sửa: `RecalculationApiTest` 9, `AutoRecalculationTest` 16, `OneOffChargeApiTest` 13, `PeriodReadingApiTest` 16, `PeriodCloseApiTest` 16 xanh; `./mvnw -B -pl services/leasing-service -am clean verify` xanh, 350 test.
**Quyết định:** thêm vào kỳ đã chốt kiểm "hợp đồng có bản tính ở đúng kỳ đó" (409) trước quy tắc phát hành (403), vì kỳ bị bỏ không có gì để tính lại; quy tắc phát hành xét bản tính phủ kỳ (chính bản đó).

## Kế hoạch 2c, việc 11: phát lại kỳ, tóm tắt kỳ cho màn chốt kỳ (2026-11-30)
**Đã làm:**
- `RepublishService` phát thêm mọi kỳ (`BillingPeriodEvents.publish`, `aggregateVersion` = phiên bản hiện tại, không tăng) giữa hợp đồng và bản tính; `POST /v1/admin/republish` trả `{contracts, periods, receivables}`. Bản tính đã hủy vẫn phát lại (`voided: true`).
- `GET /v1/periods/{id}/summary`: `PeriodSummaryService`, `PeriodSummaryRepository` (`JdbcTemplate`, tổng cộng bằng SQL), `PeriodSummaryResponse`; thêm đường vào `BillingPeriodController`.
- Test: `RepublishApiTest` +1 (`republishIncludesPeriodsBeforeReceivables`), `PeriodSummaryApiTest` (3). Dữ liệu mẫu kỳ 11 tách thành `SamplePeriod11` (test, gói `controller`) để `PeriodCloseSampleDataTest` và `PeriodSummaryApiTest` dùng chung; lời khẳng định của `PeriodCloseSampleDataTest` không đổi.
- Tài liệu: `docs/dich-vu/leasing-service.md` ("Phát lại toàn bộ", mục mới "Tóm tắt kỳ", cấu trúc mã, số test), `docs/man-hinh/03-billing.md`.
**Cách chạy và kiểm:** test viết trước, đỏ: 6 hỏng (đường `/summary` 404, thiếu `$.periods` trong phản hồi phát lại). Sau khi viết: xanh. `./mvnw -B -pl services/leasing-service -am clean verify` (`clean` chạy được) xanh, 354 test.
**Quyết định:** kỳ đã chốt tính `readingProgress` từ lần đọc đã lưu, `required` = `entered` (chốt được chỉ khi đủ chỉ số); kỳ mở tính theo phòng phải đọc hiện tại. `byType` xếp theo thứ tự cố định, loại lạ (nếu có) xếp cuối.
**Giới hạn đã biết:** `skipped[]` luôn rỗng vì danh sách hợp đồng bị bỏ qua không lưu sau khi chốt (chỉ có trong phản hồi lần chốt); không thêm bảng. Ở kỳ đã chốt, `required` không phản ánh đồng hồ phải đọc nhưng chưa có lần đọc (không xảy ra với kỳ chốt bằng API, vì chốt đòi đủ chỉ số).

## Kế hoạch 2c, việc 12: `smoke.sh` qua đồng hồ, kỳ, chốt kỳ, tính lại; tài liệu tổng (2026-11-30)
**Đã làm:** `infra/smoke.sh` thêm bước 19 đến 23 (vòng tính tiền hằng tháng trên cụm thật): 19 cài đặt cơ sở (ngày đọc = hôm nay, tối đa 20), ba khoản (điện bậc thang 100 × 2.000, 100 × 2.500, còn lại × 3.000; nước 17.000; phí dịch vụ cố định 300.000), phòng `P.102` ở property-service, hai đồng hồ; 20 hợp đồng nháp bắt đầu đúng ngày đọc của tháng này, kích hoạt, lần đọc nhận phòng điện 1.000 và nước 500; 21 mở kỳ tháng này, chỉ số điện thấp hơn mốc: 400 `READING_DECREASED`, rồi điện 1.160 và nước 511; 22 mở kỳ tháng sau và thử chốt nó: 409 `PREVIOUS_PERIOD_OPEN`, chốt kỳ này: 200, hợp đồng của bước 17 bị bỏ qua `NOTHING_TO_CHARGE`, hàng đợi tạm nhận `billing-period.upserted` (`CLOSED`) và `receivable.calculated` (`PERIOD`), tổng bản tính bằng số script tự tính; 23 sửa điện kỳ đã chốt 1.160 thành 1.170: `calcNo` 2, tổng mới, thêm một `ReceivableCalculated`. Cập nhật `README.md`, `docs/dich-vu/ha-tang.md` (mục "Kiểm tra từ đầu đến cuối"), `docs/dich-vu/leasing-service.md` (rà toàn tệp: phần mở đầu, danh sách 13 migration, bảng cấu trúc mã, danh sách test theo lớp và tổng), `CLAUDE.md` (2c xong, kế tiếp 2d).
**Kịch bản dùng phòng mới `P.102`, không dùng `P.101` như brief:** hợp đồng của bước 17 bắt đầu mùng 10 tháng sau nên chưa phải đọc chỉ số trong kỳ tháng này (phòng phải đọc cần hợp đồng `ACTIVE` bắt đầu không sau ngày đọc), và lần đọc nhận phòng chỉ nhận ngày từ 7 ngày trước ngày bắt đầu đến hôm nay. Nên mỗi lần chạy: cơ sở đặt ngày đọc bằng ngày hôm nay (tối đa 20, để ngày đọc của tháng này không sau hôm nay và không sau ngày phát hành 26, vì thế tiền thuê tháng sau luôn thuộc kỳ này), hợp đồng `P.102` bắt đầu đúng ngày đọc đó. Chạy ngày nào cũng được; mỗi lần có cơ sở mới nên kỳ đầu luôn hợp lệ.
**Đã kiểm trên bản tính (số script tự tính, không lấy từ phản hồi):** tổng, từng loại dòng (điện 350.000 trên hai dòng, nước 187.000, phí dịch vụ chia ngày `(300.000 × ngày × 2 + số ngày của tháng) / (2 × số ngày của tháng)`, đúng một dòng tiền thuê 6.000.000), `calcNo`, ngày phát hành (26 tháng này) và hạn (5 tháng sau); tóm tắt kỳ cùng tổng; sau sửa: điện 375.000, `calcNo` 2, tổng mới.
**Cách chạy và kiểm:** `down -v`, `up -d --build --wait` (dựng lại mọi ảnh), rồi `bash infra/smoke.sh`: `OK`; chạy lần hai trên cùng cụm: `OK`. Lần chạy đầu của kịch bản mới đỏ ở bước 22 với 500 `INTERNAL_ERROR`: lỗi thật (xem dưới). Ba lần cố ý làm hỏng, mỗi lần chỉ dựng lại `leasing-service`, sửa tạm, chạy, `git checkout` hoàn lại (không commit): (a) `if (false && previous.isPresent() ...)` ở `PeriodCloseService.close`: bước 22 đỏ, "mong code PREVIOUS_PERIOD_OPEN" nhận `PERIOD_NOT_READY` (chốt kỳ sau không còn bị chặn vì kỳ trước mở; nó chỉ còn bị chặn vì thiếu chỉ số); (b) `TariffCalculator.tiered` tính một giá (giá bậc 1): bước 22 đỏ, "mong totalVnd 6647000 ... nhận 6617000" (điện 320.000 thay vì 350.000); (c) bỏ `recalculation.afterPeriodDataChange` ở `ReadingService.correctClosed`: bước 23 đỏ, "mong calcNo 2" nhận `calcNo` 1, tổng giữ 6.647.000.
**Test toàn kho:** `./mvnw -B clean verify` xanh (`clean` chạy được, không có tệp bị khóa): libs/events 13, libs/common 136, property-service 91, leasing-service 354, gateway 37 (tổng 631).
**Lỗi thật tìm thấy:** lần đọc nhận phòng cùng ngày với lần đọc của kỳ (hợp đồng bắt đầu đúng ngày đọc, đọc ngay hôm đó) làm dòng điện nước có `period_from` = ngày sau mốc sau `period_to` = ngày đọc, vi phạm `receivable_line_period_ck` ở `PeriodInputAssembler` (khoảng dòng 177, `baseline.date().plusDays(1)`): chốt kỳ trả 500. Các test tích hợp không có ca này (luôn có ít nhất một ngày giữa hai lần đọc). Không sửa mã trong việc này (ngoài phạm vi); `smoke.sh` ghi lần đọc nhận phòng ngày liền trước ngày bắt đầu; ghi ở "Kế hoạch 2c, còn treo" (FIX-CANDIDATE) và `leasing-service.md`.
**Quyết định:** ngày đọc tối đa 20 (không 28) để luôn không sau ngày phát hành 26, nên tiền thuê tháng sau luôn thuộc kỳ này và kịch bản khẳng định đúng một dòng tiền thuê thay vì "không hoặc một". Kịch bản mở thêm kỳ tháng sau (hợp lệ: ngay sau kỳ mới nhất) để chứng minh `PREVIOUS_PERIOD_OPEN` trên cụm thật; kỳ đó ở lại mở. Hàng đợi tạm bỏ các tin Tài sản tới sau bước 17 trước khi đếm tin của leasing. Tài liệu `README.md`, `ha-tang.md`, `leasing-service.md`, `CLAUDE.md` chỉ sửa bằng công cụ Edit; phần cuối của nhật ký này thêm bằng một lệnh `cat >>` (chỉ nối, đã kiểm UTF-8 nguyên vẹn).
**CI:** `.github/workflows/ci.yml` việc `smoke` không cần đổi: nó đã dựng cả cụm bằng `docker compose up -d --build --wait`, tạo `infra/.env` ngẫu nhiên và chạy `bash infra/smoke.sh` với `BMY_COMPOSE`; các bước mới chỉ dùng cổng đã có (gateway, Keycloak, RabbitMQ quản trị, MinIO) và `date`, `curl`, `grep`, `sed` của máy chủ Ubuntu.

## Kế hoạch 2c, đợt sửa sau rà soát toàn nhánh (2026-11-30)
**Đã làm:**
- Chốt kỳ 500 khi mốc của dòng điện nước cùng ngày hay sau ngày đọc (lần đọc nhận phòng đúng ngày đọc, lần đọc nhận phòng ghi sau lần đọc kỳ, lần đọc kỳ trước nhập muộn): `PeriodInputAssembler` kẹp "từ ngày" về ngày đọc (`from` = nhỏ hơn giữa ngày sau mốc và ngày đọc). `infra/smoke.sh` bỏ cách tránh: lần đọc nhận phòng ghi đúng ngày bắt đầu (cũng là ngày đọc của kỳ; luôn trong cửa sổ vì ngày đọc không sau hôm nay), chỉ kiểm cú pháp (`bash -n`), không chạy cụm. Bỏ đoạn "Giới hạn đã biết" ở `leasing-service.md`; `ha-tang.md` bước 20 theo đó.
- **Phán quyết R6** (Q-25, Q-30): tính lại bản tính kỳ giữ các dòng `RENT` đã lưu (tính lại giá) rồi nối thêm các dòng `RENT` của bộ tính chạy từ T hiện tại của hợp đồng (`rentCalculatedThrough`), với lịch đã lưu và kỳ của bản tính. `assembleAsOf` đưa T hiện tại thay `rent_through_before`. Gia hạn trước khi phát hành thì nháp kỳ 12 có tháng 1; đã phát hành thì bị đánh dấu, kỳ sau thu.
- Tính lại không áp bước Q-25 của lúc chốt: `PeriodCalculator.calculate(in, skipExpiredUnhandled)`; chốt kỳ truyền `true` (hàm một tham số giữ nguyên), tính lại truyền `false`. Rút ngắn về trước ngày đọc của một kỳ đã chốt sớm không còn làm mất điện nước và phí của bản tính đó.
- Lượng dùng trên dòng điện nước (chốt và tính lại) tính lại từ chỉ số đã lưu và mốc hiện tại bằng `ReadingService.usage` (cả thay đồng hồ), không lấy `usage` đã lưu. Chỉ số nhỏ hơn mốc: `ReadingBelowBaselineException` (mới, gói `exception`); chốt kỳ tính hết các hợp đồng trước khi ghi và nêu phòng trong `PERIOD_NOT_READY` ("Chỉ số điện kỳ MM/yyyy nhỏ hơn mốc trước"), tính lại trả 400 `READING_DECREASED` nêu mã phòng. `requireReady` thành `readinessErrors` + `notReady`.
- `PUT /v1/contracts/{id}/move-in-readings` chỉ quản lý đồng hồ đang dùng: mốc của đồng hồ đã ngừng không bị xóa, không cần gửi, gửi đúng như lưu thì nhận (không đổi gì), khác thì 400 `METER_NOT_IN_UNIT`. Quy tắc phát hành chỉ xét các đồng hồ đổi mốc (`MeterReadingRepository.firstPeriodMonthsOfMeters` thay `firstPeriodMonths`), nên nhân viên đặt được mốc cho đồng hồ mới dưới bản tính đã phát hành của đồng hồ cũ; gửi lại nguyên bộ không kiểm quyền, không tính lại. Bỏ mốc làm lượng dùng của lần đọc ở kỳ đã chốt thành null: 409 `MOVE_IN_READING_IN_USE` (`ReadingService.refreshAfterMoveIn`; `recompute` trả kỳ đã khóa).
- Mở tay kỳ (`BillingPeriodService.open`, nhận thêm bean `Clock`): kỳ sau tháng hiện tại + 1 thì 400 `VALIDATION_FAILED` nêu kỳ muộn nhất, ở mọi lần mở; không có cận dưới.
- Javadoc `OneOffChargeService` (lớp và `add`) nói `periodId` và thêm vào kỳ đã chốt; `docs/man-hinh/23-tenants.md` bỏ "ảnh giấy tờ (số ảnh luôn 0)" khỏi danh sách "Chưa có".
- Tài liệu: `leasing-service.md` ("Đồng hồ và lần đọc", "Kỳ và chỉ số", "Hóa đơn kỳ", "Chốt kỳ", "Tính lại", gói `exception`, danh sách test và tổng), `nghiep-vu/05-gia-han-va-tang-gia.md`, `nghiep-vu/12-sua-sai-va-ghi-dao.md`, `ha-tang.md`.
**Cách chạy và kiểm:** test viết trước. Đỏ (`-Dtest=PeriodCloseApiTest,BillingPeriodApiTest,AutoRecalculationTest`): 10 hỏng, đúng lý do: hai ca mốc cùng ngày và sau ngày đọc 500 (`receivable_line_period_ck`); lượng dùng đã lưu lệch lên hóa đơn (điện 70, nước 99); chỉ số nhỏ hơn mốc vẫn chốt được (200 thay vì 409); rút ngắn làm bản tính kỳ 12 chỉ còn dòng tiền thuê; nháp kỳ 12 không có tháng 1 sau gia hạn; bản kỳ 12 (và kỳ 11 của `periodRecalcKeepsStoredRentRangeAfterExtension`) đã phát hành không bị nêu trong `affectedReceivables`; nhân viên đặt mốc đồng hồ mới 403; mở tay 02/2027 được 201. `PeriodCalculatorTest.recalculationDoesNotApplyTheExpiredUnhandledSkip` viết sau khi thêm hàm hai tham số (đỏ chỉ ở mức biên dịch). Xanh: `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 13, libs/common 136, leasing-service 364 (354 + 10). `PeriodCloseRaceTest` và `ActivationRaceTest` chạy 3 lần mỗi lớp: xanh cả 3.
**Thay đổi test cũ:** chỉ `periodRecalcKeepsStoredRentRangeAfterExtension`: theo R6, gia hạn làm bản tính kỳ 11 đã phát hành (01/12–15/12) "sẽ nối 16/12–31/12" nên nó bị đánh dấu và nêu trong `affectedReceivables` (trước: 0); sau khi kỳ 12 thu 16/12–31/12 và quản trị tính lại kỳ 11, cờ tắt (khẳng định thêm). Khoảng ngày và số tiền của cả hai bản tính không đổi.
**Quyết định:** chốt kỳ tính đầu vào của mọi hợp đồng trước khi ghi gì (đầu vào của một hợp đồng chỉ đọc dữ liệu của nó), để lỗi "nhỏ hơn mốc" nằm cùng danh sách `PERIOD_NOT_READY`. Lượng dùng đã lưu vẫn quyết lần đọc có lên dòng không (null: chưa có mốc). `replaceMoveIn` gọi `lockForPeriodData` hai lần (lần đầu chỉ khóa, lần sau xét quyền khi đã biết đồng hồ đổi mốc); lần sau không lấy khóa mới. Không thêm migration, không đổi thứ tự khóa.

## Kế hoạch 2c, còn treo (2026-11-30)
Gom từ sổ theo dõi của người điều phối (từng việc và các phán quyết) và từ rà soát toàn nhánh; không việc nào chặn 2d. Hai mục từng đánh dấu ứng viên sửa (bỏ điện nước khi tính lại sau rút ngắn; mốc cùng ngày làm chốt kỳ 500) đã sửa ở "Kế hoạch 2c, đợt sửa sau rà soát toàn nhánh".

### Phán quyết của người điều phối
- **R1:** bản tính kỳ lưu hai con trỏ đầu vào (`rent_through_before`, `fees_through_before`) để tính lại không phải suy ngược; sai thì tốn hai cột.
- **R2:** bất biến của `PeriodCloseRaceTest`: sau khi kích hoạt và chốt kỳ chạy đua, tháng tiền thuê tiếp theo nằm trong đúng một dòng `RENT` (hóa đơn đầu hoặc bản tính kỳ, không bao giờ cả hai, không bao giờ không có).
- **R3:** sửa lần đọc nhận phòng khi lần đọc kỳ đầu đã có thì tính lại lượng dùng và cờ bất thường của nó trong cùng giao dịch; việc 10 mở đường này cả cho kỳ đã chốt. Trước đợt sửa sau rà soát toàn nhánh, chốt kỳ lấy nguyên lượng dùng đã lưu (không tự tính lại như sổ theo dõi từng ghi); từ đợt đó, chốt kỳ và tính lại tính lượng dùng từ chỉ số và mốc hiện tại, nên lượng dùng đã lưu lệch không còn lên hóa đơn.
- **R4:** hai sự kiện hóa đơn cùng `calcNo` xếp theo `aggregateVersion` của phong bì (cột `receivable.invoice_version`), và sự kiện có `calcNo` lớn hơn bản tính hiện hành bị bỏ kèm cảnh báo; Tài chính (kế hoạch 3) phải gửi `aggregateVersion` tăng dần cho mỗi hóa đơn.
- **R5:** tính lại bản tính kỳ giữ đúng khoảng ngày của dòng `RENT` đã lưu và chỉ tính lại giá; `POST` khoản phát sinh nhận `periodId` của kỳ đã chốt (Q-21, chủ dự án duyệt), theo quy tắc "đã phát hành thì chỉ ADMIN".
- **R6** (rà soát toàn nhánh): tính lại bản tính kỳ giữ dòng tiền thuê đã lưu và nối thêm các tháng bộ tính trả ra từ T hiện tại của hợp đồng, với lịch đã lưu và kỳ của bản tính (Q-25: gia hạn trước khi phát hành thì nháp có tháng 1); bắt đầu từ T + 1 nên không chồng bản tính nào.

### Việc 1
- `FileService.delete` đọc trạng thái hợp đồng không khóa (đua rất nhỏ với kích hoạt); nhật ký xóa tệp ghi trước khi giao dịch xác nhận; `ReceivableRepository.findByContractIdAndKindAndPeriodIdIsNull` không có nơi dùng; kiểm liên lạc của `TenantService` đua với kích hoạt (không khóa).

### Việc 2
- Javadoc của `InvoiceUpserted` và `libs-events.md` ghi "bốn trường", brief ghi "ba trường"; chưa có test trường lạ cho `DepositSettled`.

### Việc 3
- `monthly()` trả null khi số lượng 0 trước khi kiểm số ngày; hậu tố ` (N/M ngày)` ở dòng phí là chữ khách nhìn thấy (căn lại tài liệu màn hình); test thiếu các ca 128, 133, 118, 156, 101 và đúng 201 ở bậc 3; chưa có test tràn số; bậc cuối mở duy nhất ghi "(trên 0)"; `flat` nhận đơn giá 0 còn `tiered` từ chối.

### Việc 4
- Thứ tự khóa khác nhau giữa báo xong ảnh mới và `DELETE` ảnh cũ (hiếm: bế tắc, 500); test giá trị sai chỉ kiểm mã trạng thái. (Đã xong ở việc 12: danh sách test và tổng ở `leasing-service.md` có `MeterApiTest`.)

### Việc 5
- Phòng phải đọc của kỳ đã chốt dựng lại từ hợp đồng hiện tại (việc 11 đã xử lý ở tóm tắt); thiếu `version` khi sửa trả 409 thay vì 400; chưa có test chỉ đổi ngày đọc mà giữ xác nhận; Javadoc và chú thích của `MeterService` cũ về cách tính lại. Câu "271 test, `clean verify`" trong `leasing-service.md` (`clean` khi đó không chạy được) đã thay bằng số của lần chạy `clean verify` thật ở việc 12.

### Việc 6
- Danh sách test và tổng ở `leasing-service.md` thiếu `OneOffChargeApiTest` (đã xong ở việc 12); `unitCode`, `tenantName` null trong phản hồi `POST`/`PUT`; kiểm `description` bằng biểu thức chính quy.

### Việc 7
- Test tính chất chưa khẳng định KHI NÀO một dòng thuê được tính (kỳ được gán không sau kỳ đang chốt); lời Javadoc về số tiền chưa có test; `PeriodInput` không đối chiếu `readingDate` với `periodMonth` và `readingDay`; test còn viết `Tuple` đủ tên.
- Chuyển tiếp: (b) quyết toán (2d) phải thu tiền thuê từ T + 1 đến ngày trả, kể cả phần cuối của tháng trả sau mà Q-25 đã bỏ qua; (c) hợp đồng nhập từ dữ liệu cũ (2e) phải gieo cả hai con trỏ (T và con trỏ phí).

### Việc 8
- Khoản phí tải lại cho từng hợp đồng (N+1); lý do bỏ qua theo Q-25 viết hai nơi (`PeriodCloseService` và bộ tính); chưa có test hủy giữa chừng khi chốt (đã thêm một ở vòng sửa); test `PERIOD_NOT_READY` chưa kiểm loại nội dung và `instance`; chưa có test đua mở hai tháng khác nhau; test tháng thu bù không phân biệt "giá ngày cuối tháng" với "giá ngày đọc" (cả hai ra 250.000); chưa có test ghi đè phí tháng chưa hiệu lực phải lùi về giá cơ sở.
- Chuyển tiếp cho 2d: `lastPeriodBilled` đã đếm cả bản đã hủy (quy tắc "bản tính của kỳ P phủ (kỳ của bản tính `PERIOD` trước nó, P]" đã giữ ở việc 10).

### Việc 9
- Bên nghe không đổi `updated_at`, `updated_by` (đã ghi ở tài liệu); `leasing-service.md` từng ghi `@Version` trên `Receivable` (không có; đã sửa); `FinanceInvoiceListener.apply` trả `boolean` không dùng.
- Chuyển tiếp cho kế hoạch 3: Tài chính phải gửi `aggregateVersion` tăng dần cho mỗi hóa đơn (R4); tên sự kiện Tài chính chốt ở kế hoạch 3.

### Việc 10
- `affectedReceivables` có thể liệt kê cả bản trôi từ thay đổi trước (ghi vào tài liệu); cờ kỳ sau bật cả khi chỉ đổi ngày đọc; STAFF sửa được lượng dùng của lần đọc kỳ sau đã phát hành (chỉ đánh dấu cờ), ghi vào `docs/nghiep-vu/12`; lần đọc nhận phòng kiểm quyền trước khi kiểm giá trị; vòng phụ thuộc `ReadingService` và `RecalculationService` giải bằng `@Lazy`; chưa có test đua sửa kỳ đã chốt với chốt kỳ; chưa có test với một bản tính đã hủy nằm giữa hai bản khác; chưa có test tách lịch đã lưu khỏi lịch hiện tại khi tính lại bản tính kỳ; thêm khoản phát sinh vào kỳ có bản tính đã hủy làm bản đó hết hủy (chưa xem xét kỹ).
- Chuyển tiếp: tính lại bản tính quyết toán (`SETTLEMENT`) trả 409 `RECEIVABLE_KIND_NOT_SUPPORTED`, làm ở 2d.

### Việc 11
- Chưa có test tóm tắt với bản đã hủy hay không phải `PERIOD` đứng cạnh bản còn sống; `summarize()` chạy ba câu truy vấn ở mức cô lập mặc định (`byType` có thể không cộng đúng tổng khi tính lại chạy song song; nên `REPEATABLE_READ`); phát lại bản tính đã hủy chưa có test trực tiếp; kỳ đã chốt có `required` bằng `entered`; `skipped[]` luôn rỗng sau khi chốt.

### Rà soát toàn nhánh (để lại, không sửa ở đợt sửa)
- Lần đọc có lượng dùng > 0 mà không có khoản phí theo đồng hồ hay đơn giá áp dụng tại ngày đọc thì không ra dòng nào, không cảnh báo, rồi được coi là đã lên hóa đơn (đề xuất: đưa vào `PERIOD_NOT_READY` hoặc thêm `warnings[]` ở phản hồi chốt kỳ).
- Mốc trước của lần đọc kỳ chỉ nhìn tháng N−1 rồi lùi về lần đọc nhận phòng (an toàn hơn: lần đọc kỳ gần nhất trước đó của cùng hợp đồng, cùng đồng hồ).
- `PUT move-in-readings` dùng phiên bản hợp đồng làm mốc chống ghi đè nhưng không tăng nó (hai lần `PUT` liên tiếp cùng phiên bản đều thành công).
- Khóa chéo hiếm giữa `FileService.linkMeterPhoto` và `MeterService.replaceMoveIn`.
- Giai đoạn giá lùi ngày rơi giữa một khoảng đã tính (sau khi đổi kiểu lịch) chỉ được áp giá tại ngày đầu của dòng đã lưu.
- Thông báo 409 khi thêm khoản phát sinh vào kỳ đã chốt mà hợp đồng không có bản tính đúng kỳ đó chỉ sang "kỳ đang mở", dù có bản tính của kỳ sau phủ kỳ ấy.
- Chưa có chỉ mục dẫn đầu bằng `period_id` trên `receivable` và `meter_reading`.
- Cho kế hoạch 3: Tài chính phải nhận được "hủy rồi sống lại" của một bản tính, và tăng `aggregateVersion` đều qua cả lần hủy và thay hóa đơn.
- Cho 2d: quyết toán thu tiền thuê từ T + 1.
- Cho 2e: hợp đồng kích hoạt muộn hoặc nhập từ ngoài cần chỉ số mở đầu và phải đặt sẵn hai con trỏ.
- Người rà soát không phán xét, chủ dự án cần biết: chốt kỳ sớm trước ngày đọc ở cơ sở không có đồng hồ; đổi ngày đọc của cơ sở sau khi đã có kỳ làm đổi cách gán tháng tiền thuê (không thu trùng); sửa phí hay đơn giá ở cấp cơ sở không tự tính lại bản nháp; nhân viên xóa được ảnh đồng hồ của kỳ đã chốt hoặc đã phát hành; tổng bản tính có thể âm do điều chỉnh.
- Ghi thêm ở đợt sửa: theo R6, bản tính đã phát hành bị đánh dấu vì "sẽ nối thêm" các ngày mà một bản tính chưa phát hành đứng sau nó thu ngay trong cùng lượt tự tính lại thì vẫn giữ cờ cho tới khi quản trị tính lại nó (khi đó giống hệt, cờ tắt).

### Để lại có chủ ý (theo kế hoạch 2c)
- 2d: đoạn điện nước cuối của quyết toán, tính lại `SETTLEMENT`. 2e: số dư và chỉ số mở đầu của hợp đồng nhập. Kế hoạch 3: hạn đóng khi phát hành trễ, nút phát hành, tên sự kiện của Tài chính.

## Kế hoạch 2d, việc 1: báo trả phòng, sửa và hủy báo trả (2026-11-30)
**Đã làm:**
- `V14__contract_notice.sql`: cột `contract.notice_given_on`, ràng buộc `contract_notice_ck` (ngày ra và ngày báo cùng có hoặc cùng trống), `contract_move_out_ck` (ngày ra không trước ngày bắt đầu).
- `MoveOutService` (gói `service`): `giveNotice` (`ACTIVE` → `NOTICE_GIVEN`), `changeNotice`, `cancelNotice` (về `ACTIVE`, Q-27). Ba đường ở `ContractController`: `POST /v1/contracts/{id}/notice`, `PUT /v1/contracts/{id}/notice`, `POST /v1/contracts/{id}/notice/cancel` (ADMIN, STAFF), trả `ContractChangeResponse`. `MoveOutNoticeRequest` (dto); hủy dùng lại `ContractCancelRequest`. `Contract`: `noticeGivenOn`, `giveNotice`, `changeNotice`, `cancelNotice`; `ContractResponse` thêm `noticeGivenOn`. `ReceivableRepository.existsByContractIdAndKind`.
- `ContractService`: `lockForChange`, `requireActive`, `lockUnitAndProperty`, `recalculate`, `commit` thành hàm gói; tách `occupancyOf` và `flushOccupancy` ra khỏi `moveEndDate` (gia hạn, rút ngắn đi qua chúng, thứ tự câu lệnh như cũ). Không đổi hành vi thao tác cũ.
- Dòng lịch: E = ngày kết thúc, X = ngày ra; có E và X sau E thì `[start, X]` (Q-26, chịu chống chồng), còn lại giữ thời hạn hợp đồng; sửa tính lại `[start, max(E, X)]`; hủy về `[start, E]`. Báo trả không đổi E.
- Tài liệu: `docs/dich-vu/leasing-service.md` (mục mới "Báo trả phòng", bảng `contract`, hợp đồng đầy đủ, cấu trúc mã, danh sách test và tổng), `docs/man-hinh/33-moveoutnotice.md`.
**Cách chạy và kiểm:** test viết trước (`MoveOutNoticeApiTest`, 17). Đỏ (`-Dtest=MoveOutNoticeApiTest`): 17 hỏng, đều vì đường chưa có (404 thay vì 200/400/409). Xanh sau khi viết. `./mvnw -B -pl services/leasing-service -am clean verify` (`clean` chạy được): libs/events 13, libs/common 136, leasing-service 381 (364 + 17).
**Quyết định:** `noticeGivenOn` bỏ trống khi sửa thì giữ ngày đã lưu (khi báo mới thì hôm nay). Không so ngày ra với ngày báo (ghi muộn một lần khách đã đi là hợp lệ). Kiểm `SETTLEMENT` bằng câu đọc không khóa dưới khóa dòng hợp đồng: bản tính quyết toán chỉ được tạo trong giao dịch giữ cùng khóa đó (việc sau), nên không đua. Cả ba thao tác lấy khóa `unit_copy` và khóa cơ sở khi có thay đổi, kể cả khi dòng lịch không đổi. `noticeGivenOn` không vào sự kiện (thân `ContractUpserted` không đổi). Tự tính lại (Q-30) được gọi nhưng hiện không đổi gì: báo trả không đổi dữ liệu mà tính lại đọc; quy tắc Q-23 đến ở việc 2.
**Còn treo:** chốt kỳ hiện chỉ lấy hợp đồng `ACTIVE`, nên hợp đồng `NOTICE_GIVEN` bị bỏ hẳn khỏi kỳ cho tới việc 2 (Q-23). Màn Báo trả phòng có "lý do" và "ghi chú" mà API chưa lưu (brief không có).

## Kế hoạch 2d, việc 2: chốt kỳ với hợp đồng đã báo trả, phòng đổi khách trong kỳ, đọc lần đọc nhận phòng (2026-11-30)
**Đã làm:**
- `PeriodCalculator.effectiveEnd` (ngày ra nếu đã báo trả, kể cả sau ngày kết thúc; không thì ngày kết thúc) và `goesToSettlement` (Q-23: T ≥ X hoặc X trước ngày phát hành của bản tính kỳ theo lịch hiện tại, dùng chung hàm ngày phát hành của bộ tính). `PeriodInputAssembler` là nơi duy nhất đặt `PeriodInput.endDate` bằng `effectiveEnd`, nên chốt kỳ và tính lại giống nhau.
- `PeriodCloseService`: xét `ACTIVE` và `NOTICE_GIVEN` (`ContractRepository.findByPropertyIdAndStatusInOrderById`); hợp đồng `goesToSettlement` bị bỏ qua trước khi gom đầu vào, `skipped` lý do mới `MOVE_OUT_SETTLEMENT`, con trỏ giữ nguyên; `EXPIRED_UNHANDLED` chỉ với `ACTIVE`. Chặn chốt thêm lý do "chỉ số là của khách trước".
- Hợp đồng đang ở tại ngày đọc (Q-22): `ContractRepository.findOccupying` (`ACTIVE`/`NOTICE_GIVEN`, bắt đầu không sau, ngày ra null hoặc không trước ngày đọc), dùng ở `ReadingService.requiredUnits`. `ReadingService.isStale`: lần đọc đã lưu mang hợp đồng khác là của khách trước, coi như chưa đọc ở màn kỳ (`PeriodMeterResponse.staleReading`, `staleReadingVersion`), `missingReadings`, chặn chốt, tóm tắt kỳ. `enter` luôn dùng hợp đồng đang ở: ghi đè lần đọc cũ (phiên bản của dòng cũ) và gắn lại hợp đồng (`MeterReading.belongTo`, cột `contract_id` thôi `updatable = false`, bỏ xác nhận bất thường cũ).
- `GET /v1/contracts/{id}/move-in-readings` (`MeterService.moveInReadingsOf`, `MoveInReadingResponse`).
- Tài liệu: `docs/dich-vu/leasing-service.md` (Đồng hồ và lần đọc, Kỳ và chỉ số, Hóa đơn kỳ quy tắc 8, 9, Chốt kỳ, Tính lại, Báo trả phòng, Tóm tắt kỳ, danh sách test và tổng), `docs/man-hinh/03-billing.md`, `04-meter.md`. Bỏ các mục đã xong ở "Kế hoạch 2c, còn treo" (`NOTICE_GIVEN` ở chốt kỳ và kỳ phải đọc, `GET` lần đọc nhận phòng, phòng đổi khách trong kỳ mở). Mục "Còn treo" của việc 1 về `NOTICE_GIVEN` ở chốt kỳ đã xong ở việc này.
**Cách chạy và kiểm:** test viết trước: `PeriodCalculatorTest` +2, `PeriodCloseNoticeApiTest` (7, mới), `PeriodReadingApiTest` +2, `MeterApiTest` +1. Đỏ: biên dịch hỏng (hai hàm mới), rồi với hàm giả ném lỗi: 2 lỗi ở bộ tính, 7/7 hỏng ở chốt kỳ (P.201 không có trong kỳ, `READING_NOT_REQUIRED`, không có `skipped`, không tính lại), 2 hỏng ở chỉ số (thiếu `staleReading`, lần đọc khách cũ vẫn hiện), 1 hỏng ở đồng hồ (405). Xanh sau khi viết. `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 13, libs/common 136, leasing-service 393 (381 + 12). `PeriodCloseRaceTest` chạy riêng 3 lần, xanh cả 3.
**Quyết định:** ngày ra sau ngày kết thúc thì ngày ra là ngày kết thúc hiệu dụng (brief viết "ngày sớm hơn", nhưng ví dụ Q-23 P.201 ra 10/12 với kết thúc 30/11 thu 01/12–10/12). Q-23 chỉ quyết lúc chốt; tính lại bản tính đã có của hợp đồng vừa báo trả chia phí tháng đến ngày ra (tiền thuê: xem vòng sửa 1). `GET` lần đọc nhận phòng của nháp, đã hủy: 409 `CONTRACT_NOT_ACTIVE`. Màn kỳ trả thêm `staleReadingVersion` (brief không có) để giao diện gửi được `version` khi nhập lại. Không migration, không khóa mới. Test dựng hợp đồng đã qua ngày kết thúc bằng cách kích hoạt với kết thúc 31/12 rồi lùi ngày kết thúc và dòng lịch bằng SQL (kích hoạt hợp đồng đã hết hạn bị chặn); lịch sử P.201 đánh dấu hóa đơn đầu và kỳ 10 đã phát hành, vì bản tính kỳ 10 chèn bằng SQL mà chưa phát hành thì báo trả tự tính lại nó và nối tháng 11 vào (R6).
**Còn treo:** Ảnh của lần đọc khách trước vẫn gắn với dòng bị ghi đè cho tới khi chụp ảnh mới. `GET` lần đọc nhận phòng không trả mã lần đọc (đúng brief), nên giao diện chưa tải ảnh nhận phòng từ đó được.

## Kế hoạch 2d, việc 3: biên bản bàn giao, khóa, phụ lục, so sánh (2026-11-30)
**Đã làm:**
- `V15__handover.sql`: bảng `handover` (`handover_main_uq` duy nhất `(contract_id, kind)` cho dòng không có `parent_id`; `handover_lock_ck`: khóa thì có `locked_at` và có chữ ký hoặc ghi chú khóa không trống) và `handover_item` (xóa theo biên bản).
- Thực thể `Handover`, `HandoverItem`, `HandoverKind`, `HandoverStatus`; `HandoverRepository`; `UnitItemsCopyRepository.find` (đọc `unit_items_copy.items`); `HandoverService`, `HandoverController`; dto `HandoverCreateRequest`, `HandoverUpdateRequest`, `HandoverItemRequest`, `HandoverLockRequest`, `HandoverAppendixRequest`, `HandoverResponse`, `HandoverCompareResponse`. Bảy đường: lập, sửa, khóa, phụ lục, `GET` một biên bản, `GET` danh sách của hợp đồng, so sánh.
- Biên bản không đổi dòng hợp đồng, không phát sự kiện, không khóa cơ sở. Mã lỗi mới: `HANDOVER_NOT_FOUND`, `HANDOVER_EXISTS`, `HANDOVER_LOCKED`, `HANDOVER_NOT_LOCKED`, `HANDOVER_LOCK_NOTE_REQUIRED`.
- Tài liệu: `docs/dich-vu/leasing-service.md` (mục "Biên bản bàn giao", cấu trúc mã, danh sách test và tổng), `docs/man-hinh/18-checkin.md`, `12-handover.md` (những gì API đã quyết).
**Cách chạy và kiểm:** test viết trước (`HandoverApiTest`, 21). Đỏ (`-Dtest=HandoverApiTest`): 21/21 lỗi `relation "handover" does not exist`. Xanh sau khi viết, sau khi sửa lỗi phiên bản (xem dưới). `./mvnw -B -pl services/leasing-service -am clean verify` (`clean` chạy được): 414 test, 0 hỏng. `PeriodTestData.cleanUp` xóa thêm bảng `handover` trước `contract`.
**Quyết định:** (1) Khóa chỉ bằng `lockNote` không trống; cột `signature_file_id` có sẵn nhưng chưa ai ghi, việc 4 thêm "có chữ ký" (chỉ dẫn của người điều phối). (2) Danh sách hạng mục là phía `mappedBy` nên đổi riêng nó không tăng `@Version`; thử ép `OPTIMISTIC_FORCE_INCREMENT` thì tăng đôi (một lần lúc ghi, một lần lúc kết thúc giao dịch) nên thay bằng cột `items_revision` đổi mỗi lần thay danh sách: phiên bản tăng đúng một. (3) Sửa và khóa biên bản đã có không xét trạng thái hợp đồng; chỉ lập mới xét. (4) So sánh một phía khi chỉ có một biên bản chính, 404 khi không có biên bản nào; trùng (khu vực, tên) ghép theo thứ tự. (5) Phụ lục của phụ lục: 400 `VALIDATION_FAILED`.
**Còn treo:** ảnh theo khu vực, chữ ký, chỉ số đồng hồ trên biên bản (việc 4). Hạng mục của biên bản trả phòng đã khóa chưa nối với khấu trừ ở quyết toán (việc sau). Màn phác nhận phòng chia theo khu vực, API lưu phẳng theo hạng mục (nêu ở `docs/man-hinh/18-checkin.md`).

## Kế hoạch 2d, việc 4: ảnh theo khu vực, chữ ký, chỉ số nhận và trả phòng của biên bản (2026-11-30)
**Đã làm:**
- `V16__handover_files_readings.sql`: nới ba ràng buộc có tên của `stored_file` (`stored_file_kind_check`, `stored_file_owner_type_check`, `stored_file_label_check`: V3 chỉ cho nhãn của tệp hợp đồng); `meter_reading.handover_id`; `meter_reading_kind_ck` thêm `MOVE_OUT`; `meter_reading_handover_ck`; chỉ mục duy nhất `meter_reading_move_out_uq` `(meter_id, contract_id)`; `handover.readings_revision`.
- Tệp: chủ thể `HANDOVER`, loại `handover-photo` (khu vực là nhãn 1 đến 100 ký tự, tối đa 60, đếm cả ảnh chờ còn hạn như Q-54) và `handover-signature` (PNG, 1 MB); `FileService` (kiểm biên bản nháp khi xin tải lên, khi báo xong và khi xóa; chữ ký mới thay cũ; báo xong sau khi khóa thì xóa tệp vừa tải rồi 409); `HandoverRepository.findForUpdate`; `POST /v1/handovers/{id}/photos`, `/signature`.
- Chỉ số: `PUT /v1/handovers/{id}/readings`. Nhận phòng đi qua đúng thân hàm của `PUT /v1/contracts/{id}/move-in-readings` (tách `MeterService.replaceMoveIn(contractId, request, handoverId)`, phiên bản hợp đồng bỏ qua khi gọi từ biên bản); trả phòng `MeterService.replaceMoveOutOfHandover` (lần đọc `MOVE_OUT`, mốc thấp nhất từ lần đọc kỳ mới nhất hoặc lần đọc nhận phòng, dùng lại `ReadingService.usage` để kiểm "không giảm" và thay đồng hồ). `MeterService.moveOutReading`. Khóa biên bản trả phòng đòi đủ lần đọc (409 `HANDOVER_INCOMPLETE`); khóa bằng chữ ký không cần ghi chú (phán quyết R1). `GET /v1/contracts/{id}/move-in-readings` thêm `id`; `GET` biên bản trả `photos` (gom theo khu vực), `signatureFileId`, `readings`.
- Tài liệu: `docs/dich-vu/leasing-service.md` (Tệp, Đồng hồ và lần đọc, Biên bản bàn giao, test và tổng), `docs/man-hinh/12-handover.md`, `18-checkin.md`, `31-handovermobile.md`.
**Cách chạy và kiểm:** test viết trước (`HandoverFilesApiTest` 10, `HandoverReadingsApiTest` 11). Đỏ: 19 trong 21 lỗi (đường chưa có: 404; test khóa trả phòng thiếu chỉ số nhận 200 thay vì 409; hai test khóa đúng hành vi cũ đã xanh sẵn). Xanh sau khi viết, sau khi sửa ba chỗ của chính test (chỉ số mẫu phải gửi cả bộ một PUT; JSON ảnh có hai tầng; đồng hồ cố định 04/12 làm ảnh chờ coi như quá hạn nên test giới hạn dùng 60 ảnh đã gắn). `./mvnw -B -pl services/leasing-service -am clean verify`: 439 test xanh.
**Quyết định:** (1) Chữ ký đổi phiên bản biên bản (ghi `signature_file_id`); không loại khỏi `@Version` vì khi báo xong đua với khóa, cập nhật cũ sẽ ghi đè mất chữ ký. Giao diện đọc lại biên bản trước khi khóa. (2) Bộ chỉ số nằm ở bảng khác nên có `readings_revision` để phiên bản tăng đúng một lần khi có ghi (như `items_revision`). (3) `GET` biên bản đọc chỉ số theo (hợp đồng, loại lần đọc), không theo `handover_id`: lần đọc nhận phòng nhập bằng đường của hợp đồng vẫn hiện; `handover_id` ghi nguồn. (4) Chỉ số ghi trên biên bản chính; phụ lục: 400. (5) Đồng hồ ngừng dùng gửi vào bộ trả phòng: 400 `METER_NOT_IN_UNIT`; lần đọc trả phòng của đồng hồ đã ngừng không bị xóa khi thay bộ. (6) Đổi ngày lập biên bản không tự đổi ngày đọc; gửi lại bộ chỉ số thì ngày đọc theo. Thứ tự khóa không đổi: tệp rồi biên bản (như tệp rồi lần đọc); nhận phòng khóa hợp đồng trước như cũ; trả phòng không khóa hợp đồng.
**Còn treo:** ảnh gắn theo hạng mục (màn 31 vẽ số ảnh theo hạng mục, API theo khu vực); quyết toán dùng `moveOutReading` để tính đoạn cuối (việc sau).

## Kế hoạch 2d, việc 4, vòng sửa 1 (2026-11-30)
**Đã làm:**
- Chết khóa ở tệp của biên bản: `complete` khóa tệp N rồi biên bản H rồi chữ ký cũ P, còn `delete` khóa P rồi H. Nay cả hai khóa **biên bản trước, tệp sau** (`FileService.lockHandoverOf`: `StoredFileRepository.findOwnerRef` đọc chủ thể bằng truy vấn giá trị, không nạp tệp; rồi `HandoverRepository.findForUpdate`; rồi tệp bằng truy vấn có khóa); xóa chữ ký cũ đi sau khi đã giữ H.
- Gửi đúp bộ chỉ số trả phòng: `HandoverService.replaceReadings` khóa dòng biên bản ngay đầu (hai lần gửi chạy lần lượt, lần sau 409 `CONCURRENT_UPDATE` do phiên bản) và dịch `meter_reading_move_out_uq` thành 409 `CONCURRENT_UPDATE` làm chỗ dựa cuối.
- Phán quyết R4: `MeterService.replaceMoveIn` nhận hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN` (cả đường hợp đồng lẫn đường biên bản nhận phòng).
- Tài liệu: `leasing-service.md` (thứ tự khóa tệp biên bản, readings, R4, test và tổng 443), `docs/man-hinh/18-checkin.md`, `docs/nghiep-vu/01-khach-moi-vao.md`.
**Cách chạy và kiểm:** test viết trước. Đỏ: `moveInReadingsAreAllowedWhenNoticeGiven` (409 thay vì 200) và `concurrentCheckOutReadingsNeverFailWith5xx` (vòng 0: có trả về 5xx); `signatureReplaceRacingWithDeleteOfPreviousNeverDeadlocks` xanh sẵn ở mã cũ (cuộc đua không tái hiện chắc chắn trong 15 vòng), giữ làm test hồi quy. Xanh sau sửa: `./mvnw -B -pl services/leasing-service -am clean verify` 443 test.
**Còn treo:** không.

## Kế hoạch 2d, việc 4, vòng sửa 2 (2026-11-30)
**Đã làm:**
- Sau R4, mốc nhận phòng sửa được khi hợp đồng đã báo trả, có thể vượt chỉ số trả phòng (lượng dùng âm ở quyết toán). `MeterService.requireMoveInFitsMoveOut`: khi đồng hồ có lần đọc `MOVE_OUT` và chưa có lần đọc kỳ nào, mốc mới lớn hơn chỉ số trả phòng (hoặc chỉ số cuối đồng hồ cũ khi thay đồng hồ) bị 400 `READING_DECREASED`; bỏ mốc bị 409 `MOVE_IN_READING_IN_USE`. Có lần đọc kỳ thì `refreshAfterMoveIn` giữ quy tắc sẵn có (cùng mã). Cả đường hợp đồng và đường biên bản nhận phòng.
- Chết khóa ảnh đồng hồ (có từ trước): `DELETE` ảnh khóa tệp rồi lần đọc (qua khóa ngoại), còn thay bộ lần đọc xóa lần đọc rồi mới khóa tệp, và `linkMeterPhoto` khóa lần đọc rồi tệp cũ. Nay luôn tệp trước, lần đọc sau: `FileService.lockForRemoval` (trước khi xóa lần đọc, ở `replaceMoveIn` và `replaceMoveOutOfHandover`), `linkMeterPhoto` khóa tệp cũ (đọc bằng `MeterReadingRepository.findPhotoFileId`) trước dòng lần đọc. `ReadingService` không đụng tệp nên không cần sửa.
- Tài liệu: `leasing-service.md` (thứ tự khóa ảnh đồng hồ, quy tắc mốc, test và tổng 463, đoạn "Test việc 4"), Javadoc `MeterService` nói hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN`.
**Cách chạy và kiểm:** test viết trước. Đỏ: `HandoverReadingsApiTest.moveInAboveMoveOutIsRejected` (200 thay vì 400) và `moveInIsComparedWithOldFinalValueOfReplacedMoveOut` (200 thay vì 400); `MeterPhotoLockOrderApiTest` (2) lỗi `could not obtain lock on row in relation "meter_reading"` (yêu cầu đã giữ dòng lần đọc khi còn chờ tệp). Test thứ tự khóa là xác định, không dựa vào cuộc đua: giữ khóa tệp ở kết nối riêng, yêu cầu chờ ở tệp, dòng lần đọc phải khóa được bằng `nowait`. Xanh: `./mvnw -B -pl services/leasing-service -am clean verify` 463 test.
**Còn treo:** `replaceMoveOutOfHandover` dùng chung mã khóa với `replaceMoveIn` nhưng chưa có test thứ tự khóa riêng.

## Kế hoạch 2d, việc 2, vòng sửa 1 (2026-11-30)
**Đã làm:**
- `PropertyCopyRepository.findActiveWithActiveContracts` lấy cả hợp đồng `NOTICE_GIVEN`: cơ sở chỉ còn hợp đồng đã báo trả vẫn được việc định kỳ mở kỳ (Q-10, Q-22, Q-23).
- Phán quyết R2 của người điều phối: `RecalculationService.clampToMoveOut` cắt dòng `RENT` đã lưu của bản tính kỳ về ngày ra X khi hợp đồng có ngày ra (dòng hẳn sau X bỏ; dòng chứa X cắt đến X, chia theo tháng tiền thuê của lịch đã lưu bằng `FirstInvoiceCalculator.rentLine`). Hóa đơn đầu không cắt; bản đã phát hành chỉ đánh dấu; phần nối thêm từ T (R6) vốn dừng ở ngày kết thúc hiệu dụng. Hủy báo trả nối lại các tháng.
- Tài liệu: `leasing-service.md` ("Tính lại", "Báo trả phòng", "Chốt kỳ", "Kỳ và chỉ số", danh sách test và tổng), `docs/nghiep-vu/06-tra-phong-va-xu-ly-coc.md`, `12-sua-sai-va-ghi-dao.md`.
**Cách chạy và kiểm:** test viết trước. `PeriodOpenerTest` +1 (đỏ: mở 1 thay vì 2). `PeriodCloseNoticeApiTest`: sửa `noticeAfterCloseRecalculatesUnissuedWithMoveOutAsEnd` (bỏ tháng 12, phí 200.000, `calcNo` 2, một sự kiện, T về 30/11; hủy báo trả nối lại tháng 12, `calcNo` 3) và thêm 3 (bản đã phát hành chỉ bị đánh dấu; dòng chứa X cắt 01/12–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.484; hóa đơn đầu không cắt khi ra đúng ngày bắt đầu). Đỏ: 2 hỏng (dòng tháng 12 còn nguyên); hai test bản đã phát hành và hóa đơn đầu xanh ngay (giữ hành vi). Xanh: `PeriodOpenerTest`, `PeriodCloseNoticeApiTest`, `AutoRecalculationTest`, `RecalculationApiTest`, `MoveOutNoticeApiTest`, `ContractChangeApiTest`; `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 13, libs/common 136, leasing-service 418 (414 + 4); `PeriodCloseRaceTest` riêng 3 lần, xanh cả 3.
**Đã kiểm các nơi đọc T** (T có thể lùi sau phép cắt, chỉ khi `NOTICE_GIVEN`, chỉ bản chưa phát hành): rút ngắn chỉ trên `ACTIVE`, và hủy báo trả nối lại T trong cùng giao dịch; chốt kỳ: sau cắt T ≤ X, T = X thì bỏ qua (Q-23), vòng tiền thuê không vượt X; sau hủy, tính lại theo thứ tự thời gian, ghi và flush từng bản, nối từ T + 1 nên không chạm `receivable_line_rent_no_overlap`; bỏ hay cắt dòng không chạm ràng buộc đó. (Đoạn kiểm này sai ở một ca, xem vòng sửa 2.)

## Kế hoạch 2d, việc 2, sửa vòng 2 (2026-11-30)
**R2 rút lại.** Rà soát lại tìm ra một ca làm mất hẳn tiền thuê: bản tính kỳ 11 (tháng 12) chưa phát hành, kỳ 12 (tháng 1) đã phát hành; báo trả ra 20/12 cắt kỳ 11 về 20/12, T vẫn 31/01 (lớn nhất trên mọi bản tính); hủy báo trả thì kỳ 11 nối từ 01/02 (không có gì thuộc kỳ của nó), kỳ 12 tính lại giống hệt nên tắt cờ: 21/12–31/12 không bao giờ được thu, không ai được báo. Ra 20/11 thì mất cả tháng 12. Cắt và hủy cũng để một tháng nằm trong hai dòng chia ngày.
**Phán quyết R3 (người điều phối, thay R2):** tính lại không bao giờ thu hẹp dòng tiền thuê đã lưu vì ngày ra, ở mọi loại bản tính, đã phát hành hay chưa; tiền thuê đã tính giữ nguyên (áp giá lại như R6 của 2c), quyết toán hiện gợi ý hoàn cho các ngày sau ngày ra (Q-24). Ngày kết thúc hiệu dụng vẫn ở bộ gom: phí tháng chia đến ngày ra (hủy báo trả thì trọn trở lại), không nối gì sau ngày ra. Bất biến: tiền thuê của hợp đồng là một khoảng liền từ ngày bắt đầu đến T, T không bao giờ lùi. Giữ nguyên sửa mở kỳ của vòng 1.
**Đã làm:** bỏ `RecalculationService.clampToMoveOut` và lời gọi của nó. Test viết trước: `PeriodCloseNoticeApiTest` sửa `noticeAfterCloseRecalculatesUnissuedWithMoveOutAsEnd` (tháng 12 giữ, phí 200.000, `calcNo` 2, một sự kiện; hủy: phí 300.000, `calcNo` 3, sự kiện thứ hai; T 31/12 suốt), thay test cắt dòng bằng `storedRentSpanningMoveOutIsNotTruncated`, thêm hồi quy `cancelNoticeLeavesNoRentGapWhenLaterReceivableIsIssued`. Đỏ trên mã có phép cắt: 3 hỏng (tháng 12 bị bỏ; dòng bị cắt 01/12–10/12; khoảng hở: dòng sau 20/12 bắt đầu 01/01). Xanh sau khi bỏ. Tài liệu: `leasing-service.md` ("Tính lại", "Báo trả phòng", "Chốt kỳ"), `docs/nghiep-vu/06`, `12`.
**Cách chạy và kiểm:** `PeriodCloseNoticeApiTest` (11), `AutoRecalculationTest` (19), `RecalculationApiTest` (9), `MoveOutNoticeApiTest` (17), `PeriodOpenerTest` (5) xanh. `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 13, libs/common 136, leasing-service 440 (439 + 1). `PeriodCloseRaceTest` riêng 3 lần, xanh cả 3.

## Kế hoạch 2d, việc 5: bộ tính quyết toán (2026-11-30)
**Đã làm:**
- `SettlementCalculator`, `SettlementInput` (kèm `ManualLine`, kiểm dấu theo loại khi dựng), `SettlementResult` (kèm `RefundHint`): Java thuần, gói `service`. Tiền thuê T + 1…X theo tháng tiền thuê, không dừng ở ngày kết thúc (Q-26); gợi ý hoàn khi T > X, làm tròn từng tháng, không thành dòng (Q-24, R3); mỗi kỳ chưa lên hóa đơn và đoạn cuối một nhóm điện nước bậc riêng (Q-16), đoạn cuối ghi "… đến ngày trả dd/MM/yyyy"; phí đến tháng chứa X chia ngày; phát sinh rồi dòng nhập tay; tổng được âm; T mới = cuối dòng thuê lớn nhất (không thì giữ), con trỏ phí = tháng chứa X (không lùi).
- `PeriodCalculator`: tách thành hàm mức gói, không đổi hành vi, để bộ tính mới dùng lại: `rentLine`, `utility(usage, label, lines)`, `fees(startDate, endDate, feesChargedThrough, lastMonth, lastMonthPriceDate, heads, monthlyFees, lines)`, `amountLine`.
- Tài liệu: `docs/dich-vu/leasing-service.md` (mục mới "Quyết toán" với bảng ví dụ, cấu trúc mã, danh sách test và tổng).
**Cách chạy và kiểm:** test viết trước (`SettlementCalculatorTest`, 15). Đỏ (`-Dtest=SettlementCalculatorTest`): lỗi biên dịch, `SettlementInput`, `SettlementResult`, `SettlementCalculator` chưa có. Xanh sau khi viết, lần chạy đầu; `PeriodCalculatorTest` 22/22 giữ nguyên. `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 458 (443 + 15).
**Quyết định:** (1) Giá của tháng trong gợi ý hoàn là giá tại ngày đầu dòng đã thu của tháng đó (đầu tháng tiền thuê, hoặc ngày bắt đầu ở tháng đầu), khớp số đã thu. (2) Đơn giá phí của tháng chứa X lấy tại X (tương ứng "ngày đọc" của hóa đơn kỳ), tháng thu bù lấy tại ngày cuối tháng. (3) Con trỏ phí không lùi khi con trỏ vào đã sau tháng chứa X (brief ghi "tháng chứa X"; giữ bất biến của hóa đơn kỳ). (4) Nhãn đoạn cuối dùng ngày ra X, không dùng ngày của lần đọc trả phòng. (5) `settlementDate` chỉ được kiểm khác null; bộ tính không dùng (việc 7 đặt ngày phát hành, hạn đóng). (6) Sai dấu dòng nhập tay ném ngay ở `ManualLine`, việc 6 kiểm trước để trả 400.
**Còn treo:** việc 6 (bộ gom đầu vào) phải đưa mỗi lần đọc chưa lên hóa đơn đúng một lần, đoạn cuối bắt đầu từ lần đọc gần nhất (điểm chuyển tiếp của việc 2); bộ tính không tự kiểm chồng lần đọc.

## Kế hoạch 2d, việc 6: dòng nhập tay và xem trước quyết toán (2026-11-30)
**Đã làm:**
- `V17__settlement_line.sql`: bảng `settlement_line`. Có các ràng buộc loại, dấu theo loại, lý do, mô tả, `position` duy nhất theo hợp đồng; khóa ngoại `handover_item` để `on delete set null`. Thêm thực thể `SettlementLine`, enum `SettlementLineType`, `SettlementLineRepository`. `exception.Constraints` giữ tên ba ràng buộc.
- `SettlementInputAssembler` gom đầu vào:
  - Điện nước của các kỳ đã chốt chưa lên hóa đơn, mỗi lần đọc đúng một lần.
  - Đoạn cuối, mỗi lần đọc `MOVE_OUT` một đoạn. Đoạn bắt đầu từ lần đọc kỳ mới nhất trong các kỳ đã chốt, chưa có thì từ lần đọc nhận phòng. Đơn giá lấy tại ngày ra.
  - Khoản phát sinh chưa lên hóa đơn, dòng nhập tay, và các dòng `RENT` đã lưu sau X.
  - `PeriodInputAssembler` mở `fees` và `usagesOf` ở mức gói; hành vi không đổi.
- `SettlementService` và `SettlementController`:
  - `GET /v1/contracts/{id}/settlement`: xem trước tại chỗ, không ghi, không khóa. Đã có bản tính `SETTLEMENT` thì trả bản đã lưu.
  - Bốn `blockers` theo thứ tự cố định.
  - `POST`/`PUT`/`DELETE` dòng nhập tay. Khóa dòng hợp đồng trước (`findForUpdate`, lần nạp đầu; sửa, xóa đọc mã hợp đồng bằng truy vấn giá trị). Rồi kiểm `SETTLEMENT_CLOSED`, `CONTRACT_NOT_NOTICE_GIVEN`, phiên bản. Kiểm loại, dấu, lý do, hạng mục **trước** khi dựng `ManualLine`; sai thì 400 `SETTLEMENT_LINE_INVALID`.
- Phán quyết R5 trong bộ tính:
  - (a) `SettlementInput.paidRent` (`PaidRent`). Gợi ý hoàn tính theo giá trên từng dòng đã lưu, làm tròn một lần mỗi dòng. Các dòng phải phủ đúng X + 1…T.
  - (b) Kiểm các đoạn điện nước nối nhau theo từng đồng hồ.
  - (e) T không được trước ngày bắt đầu − 1.
  - (d) Thêm test.
- Tài liệu:
  - `docs/dich-vu/leasing-service.md`: mục mới; mục "Quyết toán" sửa quy tắc 2, 3 và bảng ví dụ (dòng "Đã thu qua hai tháng" 193.548, con trỏ phí ở hai dòng theo ngày bắt đầu, bảy ca mới); danh sách migration V14–V17; cấu trúc mã; số test.
  - Bản thiết kế 8.5 bước 4 và `docs/nghiep-vu/06-tra-phong-va-xu-ly-coc.md`: hai điều kiện chặn mới (đề xuất), quy tắc dòng nhập tay, gợi ý hoàn theo dòng đã lưu.
  - `docs/man-hinh/13-settlement.md`: dữ liệu xem trước, thao tác dòng nhập tay, điều kiện chặn.

**Cách chạy và kiểm:** test viết trước.
- Đỏ:
  - `SettlementCalculatorTest` lỗi biên dịch vì chưa có `SettlementInput.PaidRent`.
  - `SettlementPreviewApiTest`: 9/9 lỗi vì chưa có bảng `settlement_line`.
- Xanh: `SettlementCalculatorTest` 24/24, `PeriodCalculatorTest` 22/22, `SettlementPreviewApiTest` 9/9.
  - Sửa hai chỗ trong chính test: SQL hủy bản tính vướng `receivable_invoice_triple_ck`; đếm sự kiện đã tính cả sự kiện của kích hoạt.
- Chạy `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 481 test (463 + 9 + 9).
- Mẫu P.201 qua API: tổng 1.498.000, điện 540.000 + 70.000 = 610.000.

**Quyết định:**
1. Kiểm nối đoạn theo thứ tự đưa vào (thứ tự kỳ), không sắp theo `readingFrom` như phán quyết R5 viết. Lý do: sau khi thay đồng hồ, chỉ số mới nhỏ hơn chỉ số cũ, sắp theo chỉ số sẽ báo sai. Có test thay đồng hồ hợp lệ.
2. Đoạn cuối bắt đầu từ lần đọc kỳ mới nhất trong các kỳ **đã chốt**. Lần đọc ở kỳ đang mở đã có điều kiện chặn `OPEN_PERIOD_HAS_READING`.
3. Khoản phát sinh chưa lên hóa đơn lấy ở mọi kỳ sau kỳ đã lên hóa đơn, kể cả kỳ đang mở, để không bỏ sót khi kỳ đó sau này bỏ qua hợp đồng.
4. Lý do không bắt buộc với `DAMAGE` (bồi thường đã có biên bản), bắt buộc với ba loại còn lại.
5. Hạng mục gắn vào dòng phải thuộc một biên bản của chính hợp đồng (biên bản nhận phòng hay trả phòng đều được).
6. GET khi đã chốt trả bản tính đã lưu ở mọi trạng thái hợp đồng, `refundHint` null.
7. Dòng nhập tay ở lại khi hủy báo trả; báo trả lại thì hiện lại.

**Còn treo:**
- Hai điều kiện chặn mới (`MOVE_OUT_READING_MISSING`, `OPEN_PERIOD_HAS_READING`) đã ghi vào bản thiết kế 8.5 dưới dạng đề xuất; chủ dự án chưa duyệt.
- Khi một lần đọc kỳ ở giữa bị bỏ vì khoản phí ngừng rồi có lại, chuỗi đoạn bị đứt và xem trước sẽ báo lỗi 500. Trường hợp này hiếm.
- Một kỳ đã chốt không có lần đọc nào của hợp đồng làm mốc của kỳ sau rơi về lần đọc nhận phòng (quy tắc của 2c). Khi đó bộ tính phát hiện chuỗi đứt thay vì tính trùng.
- `OneOffChargeService` vẫn chỉ nhận hợp đồng `ACTIVE`, nên chưa thêm được khoản phát sinh cho hợp đồng đã báo trả. Dòng nhập tay `ADJUSTMENT` thay được cho việc này.

*Ghi chú thêm ở việc 7:* quyết định 7 ở trên ("dòng nhập tay ở lại khi hủy báo trả") đã được thay bằng phán quyết R7: hủy báo trả xóa mọi dòng nhập tay. Hai mục "còn treo" về chuỗi đứt gây lỗi 500 đã xử lý ở việc 7 (điều kiện chặn `READING_CHAIN_BROKEN`).

## Kế hoạch 2d, việc 7: chốt quyết toán, trả phòng về lịch trống, tính lại quyết toán (2026-11-30)

**Đã làm:**
- `V18__settlement_close.sql`:
  - `receivable.periods_billed_through_before` (kỳ đã lên hóa đơn lúc chốt).
  - Ràng buộc con trỏ của V10 đổi thành `receivable_pointers_kind_ck`, cho cả `PERIOD` lẫn `SETTLEMENT`.
  - `one_off_charge.settlement_receivable_id` (quyết toán nào đã thu khoản này).
- `POST /v1/contracts/{id}/settlement/close` `{version}` (`SettlementService.close`), một giao dịch:
  - Khóa hợp đồng (`findForUpdate`, lần nạp đầu) → `unit_copy` → `PropertyLock` → các bản tính. Biên bản đọc không khóa.
  - Dưới khóa, gom lại và kiểm lại mọi điều kiện chặn. Còn điều kiện nào: 409 `SETTLEMENT_NOT_READY` với `errors[{code, message}]` (`SettlementNotReadyException`, `SettlementNotReadyHandler`).
  - Lưu bản tính `SETTLEMENT` (`Receivable.settlement`) với ba con trỏ trước, kể cả khi không có dòng nào; bản tính này không bao giờ thành "hủy".
  - Đánh dấu các khoản phát sinh đã thu; con trỏ phí sang tháng chứa X; dòng lịch `[start, X]`; hợp đồng `DEPOSIT_PENDING`.
  - Phát `ContractUpserted` rồi `ReceivableCalculated` (`kind SETTLEMENT`, phiên bản 1).
- Phán quyết R6 mở rộng: `SettlementInputAssembler` trả `Assembly(input, problems, pointers, oneOffIds)` thay vì ném lỗi. Ba vấn đề mới thành điều kiện chặn của xem trước và 409 khi chốt: `READING_ORDER_INVALID` (chỉ số nhỏ hơn mốc; trước đây 400), `RATE_MISSING_AT_MOVE_OUT` (đoạn cuối có lượng dùng mà không có đơn giá tại X; trước đây đoạn bị bỏ lặng lẽ), `READING_CHAIN_BROKEN` (trước đây 500). `SettlementCalculator.chainProblem` là bản không ném của chốt chặn cũ, chốt chặn vẫn giữ.
- Tính lại quyết toán (`RecalculationService.recalculateSettlement`, thay 409 `RECEIVABLE_KIND_NOT_SUPPORTED`):
  - Chỉ ADMIN, bắt buộc lý do.
  - Dựng lại bằng `SettlementInputAssembler.reassemble` từ ba con trỏ đã lưu, đúng các khoản phát sinh đã thu, dòng nhập tay hiện tại.
  - Đường tự tính lại vẫn bỏ qua quyết toán.
  - Dòng nhập tay sau khi chốt: chỉ ADMIN (STAFF 403), bản tính quyết toán bị đánh dấu `needs_recalc` (`flagSettlement`).
- `MeterService.replaceMoveOutOfHandover` khóa dòng hợp đồng sau biên bản (H → C). Hợp đồng không còn `NOTICE_GIVEN` thì 409 `CONTRACT_NOT_NOTICE_GIVEN`. Việc này đóng lỗ ghi lệch giữa đường chỉ số nhận phòng và đường chỉ số trả phòng (minor (1) để lại của việc 4).
- Phán quyết R7: `MoveOutService.cancelNotice` xóa mọi dòng nhập tay dưới khóa hợp đồng. `requireOpenNotice` xét "quyết toán đã chốt" trước trạng thái, nên sửa, hủy báo trả sau khi chốt trả `SETTLEMENT_CLOSED`.
- `OneOffChargeService`: sửa, xóa khoản đã lên quyết toán: 409 `SETTLEMENT_CLOSED`.
- Lặt vặt theo rà soát việc 6:
  - `amountVnd` của dòng nhập tay giới hạn ±1.000.000.000.000.
  - Tổng của bộ tính và của `Receivable` cộng bằng `addExact`.
  - Test kiểm nguyên văn câu tiếng Việt của `MOVE_OUT_READING_MISSING`.
  - Thêm test: biên `OPEN_PERIOD_HAS_READING`, khoản phát sinh của kỳ mở trong xem trước, hạng mục của hợp đồng khác, R5(a) qua API.
- Tài liệu:
  - Bản thiết kế 8.5 bước 4: điều kiện chặn mới, đánh dấu khoản phát sinh, dòng nhập tay sau khi chốt, R7 (đều ghi là đề xuất).
  - `docs/nghiep-vu/06`: các điều trên. Sửa câu mâu thuẫn về lý do của bồi thường: bồi thường không bắt buộc lý do, ba loại kia bắt buộc.
  - `docs/man-hinh/13-settlement.md`: thao tác chốt và tính lại, quyền sửa dòng sau khi chốt, ba điều kiện chặn mới. Câu "Tài chính hoàn thêm phần này cùng với cọc" được ghi là đề xuất.
  - `docs/dich-vu/leasing-service.md`: mục mới "Chốt quyết toán và tính lại quyết toán", sửa mục việc 6 và mục "Tính lại", migration, cấu trúc mã, số test.

**Cách chạy và kiểm:** test viết trước.
- Đỏ: `SettlementCloseApiTest` 18/18 hỏng (404, chưa có đường chốt). `RecalculationApiTest` hỏng 2 (404 ở bước chốt). `SettlementPreviewApiTest` hỏng 2. `HandoverReadingsApiTest.moveInAndMoveOutWritesDoNotSkew` hỏng: cả hai lần ghi cùng được.
- Xanh:
  - `SettlementCloseApiTest` 18, `SettlementPreviewApiTest` 15, `RecalculationApiTest` 11, `HandoverReadingsApiTest` 17, `MoveOutNoticeApiTest` 17.
  - `SettlementRaceTest` 3: chạy 5 lần liên tiếp, đều xanh. Các test đua cũ (`PeriodCloseRaceTest`, `ActivationRaceTest`) vẫn xanh.
- Kiểm ngược: bỏ `PropertyLock.acquire` khỏi chốt thì `settlementRacingPeriodCloseBillsEachAmountOnce` đỏ (tiền thuê hoặc khoản phát sinh bị thu hai lần). Trả lại thì xanh.
- `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 511 test (481 + 30).

**Quyết định:**
1. Dòng nhập tay sau khi chốt làm theo kế hoạch (ADMIN sửa được, STAFF 403). Không đóng băng hẳn. Hợp đồng không còn `DEPOSIT_PENDING` (sau này `ENDED`) thì 409 `SETTLEMENT_CLOSED`.
2. Chốt hai lần: phiên bản cũ thì 409 `CONCURRENT_UPDATE`; phiên bản mới thì 409 `SETTLEMENT_CLOSED` (xét trước trạng thái).
3. Tính lại quyết toán dùng lại tiền thuê T + 1…X từ con trỏ đã lưu thay vì áp giá lại từng dòng đã lưu. Hai cách ra cùng khoảng ngày, vì lịch và ngày ra không đổi được sau khi chốt. Tính lại ngay sau khi chốt cho kết quả giống hệt: không ghi, `calcNo` giữ 1, không sự kiện (quy tắc "giống hệt" của Q-30).
4. Khoản phát sinh: chốt ghi dấu lên dòng khoản. Lần sửa khoản của kỳ mở chạy song song (đường này không khóa hợp đồng) gặp `@Version` và nhận 409. Không thêm khóa mới.
5. `RATE_MISSING_AT_MOVE_OUT` chỉ khi cơ sở có khoản tính theo đồng hồ đó mà hợp đồng không bỏ. Hợp đồng bỏ khoản (`EXCLUDED`) hay cơ sở không có khoản: không thu, không chặn.
6. Có vấn đề về chỉ số thì xem trước trả 200 với dòng rỗng, tổng 0, kèm điều kiện chặn; không tính một phần.

**Còn treo:**
- Các điều kiện chặn `READING_ORDER_INVALID`, `RATE_MISSING_AT_MOVE_OUT`, `READING_CHAIN_BROKEN` và phán quyết R7 là đề xuất của nhóm xây; chủ dự án chưa duyệt.
- Bản tính kỳ bị Tài chính hủy (`VOIDED`) vẫn tính là "chưa phát hành" cho điều kiện `PERIOD_RECEIVABLE_NOT_ISSUED`; giữ nguyên, để chủ dự án hoặc kế hoạch 3 quyết.
- Nhập chỉ số kỳ mở (không khóa hợp đồng) chạy song song với chốt quyết toán vẫn có một cửa sổ hẹp: lần đọc mới của kỳ mở (ngày đọc không sau X) có thể ghi vào sau khi chốt đã kiểm. Kỳ đó chốt sau không thu hợp đồng nữa, nhưng tính lại quyết toán sau khi kỳ đó chốt sẽ thấy lần đọc ấy. Không thêm khóa (luật "không thêm khóa").

## Kế hoạch 2d, việc 8: kết thúc hợp đồng khi cọc đã xử lý xong (2026-11-30)

**Đã làm:**
- `V19__contract_ended_on.sql`: `contract.ended_on date`, ràng buộc `contract_ended_on_ck` (có khi và chỉ khi `status = 'ENDED'`). `Contract.end(settledOn)`, `getEndedOn`; hợp đồng đầy đủ (`ContractResponse`) có thêm `endedOn`.
- `MessagingConfig`: gắn thêm `finance.deposit.settled.v1` vào hàng đợi có sẵn `leasing.finance-invoice` (không mở hàng đợi mới).
- `FinanceInvoiceListener`: bảng `type` → nhánh có thêm nhánh `DepositSettled`. Phần đọc tin thành chung cho hai loại (kiểu phong bì, điều kiện hợp lệ, câu báo lỗi). Tin hỏng, thiếu `contractId` hay `settledOn`: ném lỗi, thử 3 lần rồi sang `leasing.finance-invoice.dlq`.
- `MoveOutService.endAfterDepositSettled(contractId, settledOn)`, chạy trong giao dịch của `IdempotentConsumer.runOnce`: `ContractRepository.findForUpdate` (lần nạp đầu, không khóa gì khác); `DEPOSIT_PENDING` → `ENDED`, `ended_on`, `ContractService.commit` (phiên bản + 1, một `ContractUpserted`). Trả trạng thái trước tin để bên nghe ghi log: không có hợp đồng hay trạng thái khác thì `WARN` chỉ có mã; đã `ENDED` thì `INFO`; không lỗi.
- Tài liệu: `docs/dich-vu/leasing-service.md` (mục mới "Kết thúc hợp đồng khi cọc đã xử lý xong", bảng `contract`, hợp đồng đầy đủ, hàng đợi của mục "Trạng thái hóa đơn từ Tài chính", cấu trúc mã, số test), `docs/dich-vu/libs-events.md` (dòng `DepositSettled`), `docs/nghiep-vu/06-tra-phong-va-xu-ly-coc.md` (bước 9, quy tắc, kiểm thử).

**Cách chạy và kiểm:** test viết trước.
- Đỏ: `DepositSettledListenerTest` 8/8 hỏng: năm test chờ hết 15 giây (khóa chưa gắn, tin không tới; tin hỏng không sang hàng đợi lỗi), hai test lỗi SQL "column ended_on does not exist", `unknownContractIsIgnoredWithWarn` không thấy dòng `WARN`. `FinanceInvoiceListenerBindingsTest` hỏng: hàng đợi chỉ gắn `finance.invoice.upserted.v1`.
- Xanh: `DepositSettledListenerTest` 8, `FinanceInvoiceListenerBindingsTest` 1, `FinanceInvoiceListenerTest` 13 (nhánh hóa đơn không đổi hành vi), `HandoverApiTest` 21, `PeriodReadingApiTest` 18.
- `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 519 test (511 + 8), `BUILD SUCCESS`.

**Quyết định:**
1. Không so `aggregateVersion` của `DepositSettled`: đó là bộ đếm của Tài chính, và `ENDED` là trạng thái cuối nên mọi tin đến sau, cũ hay mới, đều không đổi gì (`ended_on` giữ ngày của tin đầu). Tin trùng do `runOnce` chặn.
2. Hợp đồng còn `NOTICE_GIVEN` (hay trạng thái khác, hay không có) thì bỏ qua kèm `WARN`, không thử lại, theo brief. Thứ tự ngược không xảy ra được trong kiến trúc hiện tại: Tài chính chỉ lập phiếu xử lý cọc sau khi nhận bản tính quyết toán, mà bản tính đó chỉ rời bảng chờ gửi sau khi giao dịch chốt đã xong (ghi chú ở `nghiep-vu/06`, mục kiểm thử).
3. Đặt thao tác ở `MoveOutService` (vòng đời trả phòng) và dùng `ContractService.commit` như các thao tác báo trả; không mở hàng đợi mới, không thêm lớp nghe mới.
4. Ràng buộc `contract_ended_on_ck` chặt hai chiều. Ba test cũ đặt `status = 'ENDED'` bằng SQL (`HandoverApiTest` hai chỗ, `PeriodReadingApiTest` một chỗ) nay ghi thêm `ended_on`.

**Còn treo:**
- Nhập dữ liệu cũ (2e) phải ghi `ended_on` cho hợp đồng đã kết thúc.
- Cách xử lý tin lạ (bỏ qua kèm cảnh báo) là mặc định của nhóm xây theo brief; chủ dự án chưa duyệt riêng.

## Kế hoạch 2d, việc 7, vòng sửa 1 (2026-11-30)

Rà soát `b75769c`: hai Important và vài minor. Phán quyết kèm theo: dòng nhập tay sau khi chốt theo brief (ADMIN sửa, đánh dấu cần tính lại); Q-30 giữ (tính lại giống hệt thì không ghi, `calcNo` giữ nguyên); R8 mới.

**Đã làm:**
- **Important 1, dữ liệu quyết toán đã dùng bị sửa sau khi chốt:**
  - Trước đây, sửa chỉ số của kỳ dồn vào quyết toán (kỳ bị bỏ qua) không qua cổng quyền nào. Sửa lần đọc kỳ làm mốc của đoạn cuối cũng vậy. Cả hai không đánh dấu gì, vì `findCovering` chỉ biết bản tính `PERIOD`.
  - Nay `RecalculationService.lockForPeriodData` và `afterPeriodDataChange` coi quyết toán là bản tính "phủ" kỳ M khi M sau `periods_billed_through_before`, hoặc M là kỳ mốc của đoạn cuối (`MeterReadingRepository.finalSegmentBaselineMonths`).
  - Quyết toán đã phát hành thì nhân viên 403. Sau khi ghi, quyết toán chỉ bị đánh dấu `needs_recalc`, không tự tính lại.
- **Important 2, ghi vào kỳ mở chạy cùng lúc với chốt:**
  - Chốt khóa ghi các dòng kỳ đang mở của cơ sở (`BillingPeriodRepository.lockOpenOfProperty`, `for no key update`, tháng tăng dần), ngay sau khóa cơ sở và trước khóa bản tính.
  - Lần ghi đang giữ khóa chia sẻ (nhập chỉ số, sửa khoản phát sinh) xác nhận trước, rồi chốt mới đọc.
  - Lần ghi đến sau thì chờ đến khi chốt xong.
- **Phán quyết R8:** hợp đồng `ENDED` thì tính lại quyết toán trả 409 `SETTLEMENT_CLOSED`. Dòng nhập tay vốn đã vậy.
- **Minor:**
  - `findBetween` bỏ khoản đã lên quyết toán.
  - GET quyết toán đã chốt trả `needsRecalc`.
  - `SettlementRaceTest` đòi cả hai thứ tự đều xảy ra.
- **Tài liệu:** bản thiết kế 8.5 bước 4 (sửa dữ liệu đã dùng, R8), `nghiep-vu/06`, `man-hinh/13` (nhắc tính lại, R8), `leasing-service.md`.

**Kiểm trước khi thêm khóa** (đọc mã): không đường nào giữ khóa chia sẻ của kỳ **đang mở** mà chờ dòng hợp đồng, `unit_copy` hay khóa cơ sở.
- `ReadingService.enter`: kỳ chia sẻ, rồi đồng hồ, phòng phải đọc, lần đọc (chỉ đọc). Sau đó chèn hoặc sửa lần đọc, rồi `refreshLater`, lấy khóa chia sẻ các kỳ sau theo tháng tăng dần.
- `confirmAnomaly`, nhánh kỳ mở: kỳ chia sẻ, rồi dòng lần đọc.
- `OneOffChargeService.add` và `addToPeriod`, nhánh kỳ mở: đọc hợp đồng không khóa (`findById`), rồi chèn.
- `lockForEdit`, nhánh kỳ mở: không khóa gì thêm.
- Khóa ngoại khi chèn lần đọc, khoản phát sinh lấy `for key share` trên dòng hợp đồng và dòng kỳ. `findForUpdate` của hợp đồng là `for no key update` (phương ngữ PostgreSQL của Hibernate 7.4, đã xem mã nguồn). Hai khóa này không chặn nhau.
- Các đường của kỳ **đã chốt** giữ khóa chia sẻ trên dòng kỳ đã chốt, không nằm trong tập chốt khóa. Mở kỳ lấy khóa cơ sở.
- Khóa các kỳ mở theo tháng tăng dần, cùng chiều với `refreshLater`, nên không thành vòng.

**Cách chạy và kiểm:** test viết trước.
- Đỏ:
  - `staffCannotCorrectReadingOfIssuedSettlement`: 200 thay vì 403.
  - `staffCorrectionUnderUnissuedSettlementFlagsIt`: không có `$.needsRecalc`.
  - `correctingFinalSegmentBaselineFlagsSettlement`: cờ vẫn false.
  - `closeWaitsForOpenPeriodWriterAndSeesItsReading`: chốt xong ngay, không chờ.
  - `closeWaitsForOpenPeriodOneOffEditAndBillsTheCommittedAmount`: 409 `CONCURRENT_UPDATE`.
  - `oneOffOfOpenPeriodIsBilledOnceBySettlement`: `findBetween` còn trả khoản đã lên quyết toán.
  - `settlementOfEndedContractIsNotRecalculated`: 200 thay vì 409.
- Xanh:
  - `SettlementCloseApiTest` 23, `RecalculationApiTest` 12, `SettlementPreviewApiTest` 15, `OneOffChargeApiTest` 13, `PeriodReadingApiTest` 18, `AutoRecalculationTest` 19, `PeriodCloseApiTest` 21.
  - `SettlementRaceTest` chạy 5 lần: mỗi lần quyết toán thắng 10 lượt, chốt kỳ thắng 10 lượt. Các test đua cũ vẫn xanh.
- Kiểm ngược: bỏ khóa cơ sở và khóa kỳ mở thì `settlementRacingPeriodCloseBillsEachAmountOnce` đỏ ngay lượt 1.
- `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 525 test (519 + 6).

**Quyết định:**
1. Thứ tự hai yêu cầu trong `SettlementRaceTest` do độ trễ 15 ms quyết, không còn ngẫu nhiên. Hai yêu cầu vẫn chạy chồng nhau và lần kiểm ngược vẫn bắt được lỗi; đổi lại, test chắc chắn có cả hai thứ tự.
2. Quyết toán bị đánh dấu mỗi khi dữ liệu nó phủ đổi, không so trước "có khác không". Đây là cách các `flagMonths` của 2c vẫn làm.

**Còn treo:**
- Đổi giá hay ngừng khoản phí của cơ sở (`FeeService`) và ghi đè phí không đánh dấu quyết toán đã chốt. 2c cũng chưa đánh dấu bản tính kỳ ở các đường này.
- Quy tắc đánh dấu, cổng quyền và R8 là đề xuất của nhóm xây; chủ dự án chưa duyệt.

## Kế hoạch 2d, việc 9: `smoke.sh` qua báo trả, biên bản, quyết toán, kết thúc hợp đồng; tài liệu tổng (2026-11-30)

**Đã làm:**
- `infra/smoke.sh` bước 24 đến 28 trên hợp đồng `P.102` của bước 20 đến 23, ngày ra X = hôm nay (giờ Việt Nam):
  - 24: báo trả (`NOTICE_GIVEN`, `moveOutDate`, `noticeGivenOn`). Tin `ContractUpserted` mang `moveOutDate`. Bản tính kỳ chưa phát hành tự tính lại: phí tháng này chia đến X, tiền thuê tháng sau giữ nguyên (R3). Nó có `calcNo` 3 và một `ReceivableCalculated`; riêng ngày cuối tháng thì phí không đổi, `calcNo` giữ 2 và không có tin.
  - 25: biên bản trả phòng. Chỉ số thấp hơn chỉ số kỳ bị từ chối 400 `READING_DECREASED`. Rồi điện 1.250, nước 514, khóa với ghi chú "Khách không ký".
  - 26: xem trước có đúng một điều kiện chặn `PERIOD_RECEIVABLE_NOT_ISSUED`, và phòng chưa trống từ X + 1. Gửi `finance.invoice.upserted.v1` `ISSUED` rồi chờ hết chặn. Tổng 211.000 (điện đoạn cuối 160.000, nước 51.000), không có dòng tiền thuê hay phí. Gợi ý hoàn đến cuối tháng sau, số ngày và số tiền do kịch bản tự tính theo từng dòng tiền thuê đã lưu.
  - 27: dòng `DAMAGE` "Rèm cửa rách" 350.000; chốt ra `DEPOSIT_PENDING`, tổng 561.000, phát hành và đến hạn hôm nay. Đúng hai tin (`DEPOSIT_PENDING`, `ReceivableCalculated` `kind SETTLEMENT`). Phòng trống từ X + 1, ngày X còn bận.
  - 28: gửi `finance.deposit.settled.v1` rồi chờ `ENDED` có hạn. Quá hạn thì in số tin của `leasing.finance-invoice.dlq` và các dòng log liên quan của leasing-service. Sau đó `endedOn`, một `ContractUpserted` `ENDED`, và ngừng dùng `P.102` ở property-service được (200).
- Tin của Tài chính gửi qua API quản trị của RabbitMQ:
  - Phong bì `EventEnvelope` đầy đủ, `eventId` mới mỗi lần sinh bằng `od` (không cần `uuidgen`), `message_id` = `eventId`.
  - Kịch bản đòi `"routed":true`.
  - Tài khoản đọc qua `env_value` có sẵn; kịch bản không in mật khẩu nào.
- Mã (test trước): `MoveOutService.endAfterDepositSettled` ghi `WARN` (chỉ có mã) khi `settledOn` trước ngày ra, sau hôm nay, hoặc khi bản tính quyết toán còn `needs_recalc`; vẫn kết thúc như thường. Bản tính quyết toán đọc không khóa, không thêm khóa nào. `DepositSettledListenerTest.brokenMessageGoesToDlq` kết thúc bằng một tin chốt được áp (hàng đợi vẫn chạy). Không đụng chốt quyết toán, tính lại, khóa hay các bộ tính.
- Tài liệu:
  - `leasing-service.md`: đoạn đầu, trạng thái hợp đồng, 19 migration, danh sách test và tổng 529, thứ tự khóa đầy đủ, cảnh báo khi kết thúc; số test cũ lệch ở vài mục được sửa.
  - `nghiep-vu/06`: dòng test "cọc đã xử lý xong đến sớm" viết lại theo R9, thêm quy tắc cảnh báo.
  - Bản thiết kế: 8.2 sửa sai (R3), 8.5 bước 3 (R3, R5, gợi ý hoàn), 8.5 bước 6 (chỉ từ `DEPOSIT_PENDING`, tin lạ bỏ qua kèm cảnh báo, lưu `ended_on`, yêu cầu cho kế hoạch 3), đều ghi là mặc định của nhóm xây, chủ dự án chưa duyệt.
  - `ha-tang.md`, `ci.md`, `README.md`, `CLAUDE.md`.

**Cách chạy và kiểm:**
- Test viết trước. Đỏ (`-Dtest=DepositSettledListenerTest`): `settledBeforeMoveOutDateEndsWithWarn`, `settledInTheFutureEndsWithWarn`, `settledWhileSettlementNeedsRecalcEndsWithWarn` hết hạn chờ dòng `WARN` (`ConditionTimeoutException`). `brokenMessageGoesToDlq` (thêm bước chứng minh hàng đợi còn chạy) và `settledOnMoveOutDateOrTodayHasNoDateWarn` xanh ngay, đúng như mong đợi. Xanh sau khi sửa: 12/12.
- `./mvnw -B clean verify` toàn kho, xanh: `libs/events` 13, `libs/common` 136, property-service 91, leasing-service 529 (525 + 4), gateway 37.
- `smoke.sh` in `OK` năm lần:
  - hai lần liên tiếp trên cụm vừa dựng (dự án riêng `-p bmy2d`, rồi `down -v`);
  - hai lần trên cụm `bmy` đã có dữ liệu;
  - một lần nữa với bản cuối của kịch bản (sau khi sửa chú thích đầu tệp và hàm `dlq_depth`) trên cụm `bmy2d` dựng lại từ đầu, rồi `down -v`.
- Hai bản sao tạm của kịch bản trong thư mục tạm, chỉ đổi X, đều in `OK`:
  - X = hôm qua: phí chia lại, `calcNo` 3, phần hoàn của dòng hóa đơn đầu khác 0, phòng trống từ hôm nay;
  - X = ngày bắt đầu 20/11: trường hợp của ngày chạy 1 đến 20, khi hợp đồng bắt đầu hôm nay.
- Cố ý làm hỏng ba chỗ, mỗi lần chỉ dựng lại leasing-service rồi hoàn lại bằng `git checkout`:
  - bỏ điều kiện chặn "bản tính kỳ chưa phát hành": bước 26 đỏ ("mong điều kiện chặn PERIOD_RECEIVABLE_NOT_ISSUED", `blockers: []`);
  - bỏ `occupancy.cover` khi chốt: bước 27 đỏ (`available: false`, dòng lịch `to: null`);
  - tắt nhánh `DepositSettled` của bên nghe: bước 28 đỏ sau 30 giây, in hàng đợi lỗi 0 tin và dòng log "Bỏ qua cọc đã xử lý xong ...".
- Sau đó ảnh leasing-service của dự án `bmy` được dựng lại từ mã sạch.

**Quyết định:**
1. **Bước 0 đến 23 chạy được mọi ngày trong tháng; không sửa.**
   - Ngày đọc = hôm nay tối đa 20, nên luôn không sau hôm nay và trước ngày phát hành 26.
   - Ngày 1 đến 20 thì hợp đồng `P.102` bắt đầu đúng hôm nay; kích hoạt, lần đọc nhận phòng và chỉ số kỳ cùng ngày đều hợp lệ (cửa sổ "7 ngày trước đến hôm nay").
   - Lỗi "mốc cùng ngày" của 2c đã sửa ở đợt sửa toàn nhánh 2c.
   - Bước 24 đến 28 tính mọi số từ X; với ngày chạy 1 đến 20, X trùng ngày bắt đầu (Q-28, hợp lệ), đã chạy qua bằng bản sao tạm.
   - Giới hạn còn lại: chạy vắt qua nửa đêm giờ Việt Nam thì ngày "hôm nay" của kịch bản và của dịch vụ có thể lệch.
2. **Nhánh "T trước X" không có trong kịch bản.** Quyết toán thu thêm tiền thuê chỉ khi T trước X, nhưng ở đây T luôn là cuối tháng sau. Nhánh này có test của bộ tính (`SettlementCalculatorTest`) và test API.
3. **Bước 28 không phân biệt `DEPOSIT_PENDING` với `ENDED` ở property-service.** Property-service chỉ chặn ngừng dùng với `ACTIVE`, `NOTICE_GIVEN` (Q-47; `nghiep-vu/06` ghi "ngừng dùng được khi đã sang chờ xử lý cọc"). Trạng thái `ENDED` vì vậy được kiểm ở leasing-service.
4. **Cảnh báo ngày không có giá trị ngày.** Theo yêu cầu "chỉ có mã", dòng log không ghi ngày; người vận hành tra ngày trên hợp đồng.

**Khác brief:** brief ghi "`CLAUDE.md`: 2d xong"; theo lời người điều phối, `CLAUDE.md` chỉ ghi 2d đã xây trên nhánh `ke-hoach-2d` và chờ rà soát cuối, gộp.

## Kế hoạch 2d, đợt sửa sau rà soát toàn nhánh (2026-11-30)

Rà soát cả nhánh `ke-hoach-2d` (982cc62..7fd4f9a) không thấy lỗi nghiêm trọng, nêu bốn điểm quan trọng (I1 đến I4) và các minor. Đợt này sửa I1 đến I4 và các minor nhỏ; phần để lại ghi ở "Kế hoạch 2d, còn treo".

- **I1, phán quyết R10 (hủy báo trả bỏ lại biên bản và chỉ số trả phòng).** Trước đây lần báo trả sau dùng lại chỉ số cũ, hoặc kẹt hẳn: chỉ số cũ thấp hơn chỉ số kỳ mới (`READING_ORDER_INVALID`), biên bản cũ đã khóa nên không sửa được, biên bản chính thứ hai thì `HANDOVER_EXISTS`. Nay:
  - `MoveOutService.cancelNotice` trả 409 `NOTICE_HAS_LOCKED_HANDOVER` (mã mới; `HANDOVER_LOCKED` nói về sửa biên bản, không hợp nghĩa) khi biên bản trả phòng chính đã khóa. Nó giữ dòng hợp đồng nên đọc trạng thái biên bản bằng truy vấn giá trị không khóa (`HandoverRepository.findMainStatus`).
  - `HandoverService.lock` khóa dòng biên bản (`findForUpdate`) rồi, với biên bản chính trả phòng, dòng hợp đồng (`findForUpdate`, lần nạp đầu) và đòi `NOTICE_GIVEN` (409 `CONTRACT_NOT_NOTICE_GIVEN`). Hai đường gặp nhau ở dòng hợp đồng, nên không thể còn biên bản trả phòng đã khóa trên hợp đồng đã hủy báo trả. Nhận phòng và phụ lục khóa như cũ.
  - Hủy được thì `MeterService.removeMoveOutReadings` bỏ mọi lần đọc `MOVE_OUT` của hợp đồng và ảnh của chúng (tệp rồi lần đọc), sau bước tính lại. Biên bản trả phòng nháp giữ nguyên để lần báo trả sau dùng lại (sửa ngày lập, nhập lại chỉ số).
- **I2, phán quyết R11.** Xem trước quyết toán có thêm `warnings[]` (cùng dạng `blockers[]`, không chặn chốt) với `PERIOD_RECEIVABLE_NEEDS_RECALC`, nêu tháng của các bản tính kỳ bị đánh dấu cần tính lại (`ReceivableRepository.periodMonthsNeedingRecalc`). Chủ dự án quyết có thành điều kiện chặn không.
- **I3.** `OPEN_PERIOD_HAS_READING` chặn với **mọi** lần đọc của hợp đồng ở kỳ đang mở, bỏ điều kiện "ngày đọc không sau X" (`findOpenPeriodMonthsWithReadingNotAfter` thành `findOpenPeriodMonthsWithReading`). Lần đọc sau X lọt qua thì khi kỳ đó chốt, tính lại quyết toán đếm nó thêm một lần.
- **I4.** `libs/common` `ConcurrencyHandler` đổi `PessimisticLockingFailureException` (gồm `CannotAcquireLockException`: khóa chết, hết chờ khóa) thành 409 `CONCURRENT_UPDATE` thay vì 500, kèm một dòng `WARN` không có SQL.
- **Minor:**
  - Các hàm của `ContractService` mà `MoveOutService` gọi nay `public` (trước là mức gói, qua proxy CGLIB).
  - Sửa Javadoc mồ côi ở `FileService` (`lockForRemoval`, `deleteQuietly`).
  - Tên ràng buộc `meter_reading_move_out_uq`, `handover_main_uq` vào `exception.Constraints` (`METER_READING_MOVE_OUT`, `HANDOVER_MAIN`).
  - `requireAllMoveOutReadings` dùng hợp đồng đã khóa, bỏ `findById` thừa.
  - Ghi giới hạn độ dài trường của biên bản vào `leasing-service.md`.
  - `man-hinh/13`: khoản phát sinh chỉ thêm được khi hợp đồng `ACTIVE`, sau khi báo trả dùng dòng điều chỉnh; thêm câu hỏi cho chủ dự án.
  - `smoke.sh`: `|| true` sau `compose logs` ở đường lỗi của bước 28, để luôn in "SAI: bước 28"; cuối lần chạy so ngày Việt Nam với ngày chốt lúc đầu, khác thì báo "chạy lại" (và mọi lỗi sau nửa đêm có thêm dòng nhắc đó).
  - Sửa câu cũ "vẫn bỏ qua quyết toán" ở mục tính lại quyết toán của `leasing-service.md`.

**Test (viết trước, đã chạy đỏ):**
- `libs/common` `ConcurrencyHandlerIntegrationTest` thêm `deadlockIs409`, `pessimisticLockFailureIs409` (đỏ: 500).
- `SettlementCloseApiTest` thêm 5 test, đỏ trước khi sửa:
  - `cancelNoticeClearsMoveOutReadingsAndReNoticeStartsClean`: hủy, kỳ 12 chốt với 5.500, 420, báo trả lại, thiếu chỉ số chứ không phải chỉ số cũ, nhập lại 5.520, 421 trên biên bản cũ, khóa, đoạn cuối 5.500 → 5.520 và 420 → 421, chốt được.
  - `cancelNoticeWithLockedCheckOutHandoverIs409`: không đổi gì, không sự kiện.
  - `lockingCheckOutHandoverRequiresNoticeGiven`: nhận phòng vẫn khóa được.
  - `lockingCheckOutWaitsForContractRowAndSeesCancelledNotice`: kết nối riêng giữ dòng hợp đồng và đưa về `ACTIVE`; khóa biên bản phải chờ, rồi 409.
  - `openPeriodReadingAfterMoveOutBlocksUntilThePeriodCloses`: kỳ 11 mở có lần đọc 25/11, X = 10/11. Chặn; chốt kỳ 11 (bỏ qua hợp đồng); chốt quyết toán được; quản trị tính lại ngay: `calcNo` 1, cùng tổng, không sự kiện.
- `SettlementCloseApiTest`, sửa test cũ:
  - `checkOutReadingsAfterNoticeCancelAre409` nay kiểm lần đọc trả phòng đã bị bỏ.
  - `cancellingNoticeDeletesManualLines` dùng biên bản nháp.
- `SettlementPreviewApiTest`: `openPeriodReadingBlocksOnlyUpToMoveOutDate` thành `anyOpenPeriodReadingOfTheContractBlocks` (X + 1 nay chặn); `warnings` rỗng ở `previewOfP201` và ở quyết toán đã chốt.
- `PeriodCloseNoticeApiTest.settlementPreviewWarnsAboutPeriodReceivableNeedingRecalc`: kỳ 11 phát hành với phí 300.000, báo trả ra 28/11; cảnh báo nêu 11/2026, không có điều kiện chặn mới.
- `HandoverFilesApiTest.cancellingNoticeDeletesMoveOutReadingAndItsPhoto`: MinIO thật; ảnh đồng hồ của lần đọc trả phòng mất cả bản ghi lẫn tệp trên kho.

**Cách kiểm:** `./mvnw -B clean verify` toàn kho xanh (5:23 phút): libs/events 13, libs/common 138 (136 + 2), property-service 91, leasing-service 536 (529 + 7), gateway 37. Dựng ảnh và cả cụm với tên dự án riêng (`docker compose -p bmy2dfix -f infra/docker-compose.yml up -d --build --wait`), `BMY_COMPOSE='docker compose -p bmy2dfix -f infra/docker-compose.yml' bash infra/smoke.sh` in `OK` qua bước 28, rồi `down -v`.

## Kế hoạch 2d, còn treo (2026-11-30)

Gom từ sổ theo dõi của người điều phối (từng việc, phán quyết R1 đến R11, các lượt rà soát kể cả rà soát toàn nhánh) và mục "Còn treo" của từng việc; đợt sửa sau rà soát toàn nhánh đã bỏ các mục nó sửa. Không mục nào được chủ dự án duyệt; chỉ ghi sự thật.

### Phán quyết của người điều phối (mặc định của nhóm xây, chủ dự án chưa duyệt)
- **R1:** khóa biên bản ở việc 3 chỉ nhận ghi chú; việc 4 thêm "có chữ ký" làm cách thứ hai.
- **R2** (đã bị R3 thay): tính lại cắt dòng tiền thuê về ngày ra.
- **R3:** tính lại không bao giờ thu hẹp dòng tiền thuê đã lưu vì ngày ra.
  - Quyết toán hiện gợi ý hoàn; người vận hành quyết (Q-24).
  - Phí tháng chưa phát hành vẫn chia đến ngày ra.
  - Nếu chủ dự án muốn tự cắt nháp, làm một bản cắt phần đuôi về sau.
- **R4:** lần đọc nhận phòng ghi được trên hợp đồng `ACTIVE` và `NOTICE_GIVEN`.
- **R5:** bộ tính quyết toán có các phần sau:
  - gợi ý hoàn theo giá ghi trên từng dòng tiền thuê đã lưu;
  - kiểm chuỗi đoạn điện nước;
  - dòng nhập tay kiểm ở dịch vụ, có ràng buộc dấu trong database.
- **R6:** dữ liệu chỉ số không tính được là điều kiện chặn khi xem trước và 409 khi chốt, không bao giờ 500 (`READING_CHAIN_BROKEN`, `READING_ORDER_INVALID`, `RATE_MISSING_AT_MOVE_OUT`).
- **R7:** hủy báo trả xóa mọi dòng nhập tay của quyết toán.
- **R8:** hợp đồng `ENDED` thì quyết toán không tính lại được nữa (409 `SETTLEMENT_CLOSED`).
- **R9:** tin `DepositSettled` đến sớm hay lạ (hợp đồng không có, hay không ở `DEPOSIT_PENDING`) bị bỏ qua kèm `WARN`, không vào hàng đợi lỗi.
  - Chủ dự án có thể muốn hàng đợi lỗi cho `NOTICE_GIVEN` hay hợp đồng chưa có.
  - **Yêu cầu cho kế hoạch 3:** "phát lại toàn bộ" của Tài chính phải phát lại `DepositSettled` cho mọi cọc đã xử lý.
- **R10** (đợt sửa sau rà soát toàn nhánh): biên bản trả phòng chính đã khóa thì không hủy được báo trả (409 `NOTICE_HAS_LOCKED_HANDOVER`); khóa biên bản trả phòng chính đòi hợp đồng `NOTICE_GIVEN`; hủy được thì bỏ mọi lần đọc trả phòng và ảnh của chúng, biên bản trả phòng nháp được giữ để dùng lại.
- **R11** (đợt sửa sau rà soát toàn nhánh): bản tính kỳ bị đánh dấu cần tính lại không chặn chốt quyết toán; xem trước chỉ cảnh báo `PERIOD_RECEIVABLE_NEEDS_RECALC` trong `warnings[]`.

### Câu hỏi cho chủ dự án
- Các điều kiện chặn thêm ngoài Q-29 là đề xuất của nhóm xây: `MOVE_OUT_READING_MISSING`, `OPEN_PERIOD_HAS_READING` (việc 6; từ đợt sửa sau rà soát toàn nhánh chặn với mọi lần đọc của hợp đồng ở kỳ mở, bất kể ngày đọc), `READING_ORDER_INVALID`, `RATE_MISSING_AT_MOVE_OUT`, `READING_CHAIN_BROKEN` (việc 7).
- **R11:** cảnh báo `PERIOD_RECEIVABLE_NEEDS_RECALC` (hóa đơn kỳ đã phát hành cần tính lại, ví dụ phí tháng 11 trọn 300.000 mà ra 28/11 thì đúng là 280.000) có nên thành điều kiện chặn chốt quyết toán không. Hiện chỉ cảnh báo; nếu không ai xử lý, khách bị thu thừa phần phí sau ngày ra.
- **R10:** khách đã ký biên bản trả phòng rồi đổi ý ở lại: hiện phải chốt quyết toán rồi làm hợp đồng mới. Chủ dự án có muốn một đường "mở lại biên bản" cho quản trị không.
- Khoản phát sinh chỉ thêm được khi hợp đồng `ACTIVE`; sau khi báo trả, khoản mới phải nhập thành dòng điều chỉnh của quyết toán (`man-hinh/13`). Có cần cho thêm khoản phát sinh trên hợp đồng đã báo trả không.
- Khoản phát sinh quyết toán đã thu được đánh dấu `settlement_receivable_id` (việc 7) và không sửa, xóa được nữa.
- Bản tính kỳ bị Tài chính hủy (`VOIDED`) vẫn tính là "chưa phát hành" cho điều kiện `PERIOD_RECEIVABLE_NOT_ISSUED`. Để chủ dự án hoặc kế hoạch 3 quyết.
- Dòng nhập tay sau khi chốt: theo brief, quản trị sửa được rồi tính lại; nhân viên 403. Tính lại giống hệt thì `calcNo` giữ (Q-30).
- Ô "lý do" và "ghi chú" của màn Báo trả phòng chưa được lưu (việc 1). Cần quyết trước khi làm giao diện.
- Hợp đồng `NOTICE_GIVEN` có X ≤ E < hôm nay không còn chặn kích hoạt hợp đồng mới trên phòng trước khi quyết toán (việc 1). Điều này khớp bổ sung của Q-25; chủ dự án nên biết.
- Cảnh báo khi kết thúc (việc 9): ngày xử lý cọc trước ngày ra hay sau hôm nay, và quyết toán còn cần tính lại, chỉ ghi log; hợp đồng vẫn kết thúc.

### Sự kiện, dữ liệu và kế hoạch sau
- `ContractUpserted` chưa mang `endedOn` và `noticeGivenOn`. Cần `endedOn` trước khi có maintenance-service (link báo sự cố hết hạn 30 ngày sau kết thúc); `noticeGivenOn` cho bên nào cần đối chiếu ngày báo (Thông báo, báo cáo).
- `ended_on` giữ ngày của tin `DepositSettled` đầu tiên. Nếu kế hoạch 3 cho ghi đảo việc xử lý cọc, cần quy tắc cho ngày này.
- Nhập dữ liệu cũ (2e):
  - phải ghi `ended_on` cho hợp đồng `ENDED`, vì `contract_ended_on_ck` chặt hai chiều;
  - phải ghi `notice_given_on` cho hợp đồng có ngày ra (`contract_notice_ck`);
  - phải gieo T và con trỏ phí.
- Đổi giá hay ngừng khoản phí của cơ sở và ghi đè phí không đánh dấu quyết toán đã chốt (2c cũng chưa đánh dấu bản tính kỳ ở các đường này).
- Cửa sổ "nhập chỉ số kỳ mở song song với chốt quyết toán" của việc 7 đã đóng ở vòng sửa 1: chốt khóa các dòng kỳ đang mở.

### Ứng viên sửa (FIX-CANDIDATE) và minor để lại
- **Việc 1:** phép kiểm "có đổi" viết hai nơi. (Hàm gói của `ContractService` gọi qua proxy: đã sửa ở đợt sửa sau rà soát toàn nhánh.)
- **Việc 2:**
  - Kỳ đã chốt dựng lại phòng thiếu hay cũ theo hợp đồng hôm nay (chỉ hiển thị).
  - Lần đọc cũ bị ghi đè còn giữ ảnh của khách trước.
  - Tên test `effectiveEndIsEarlierOfEndDateAndMoveOut`, `firstInvoiceIsNotClampedByMoveOut` còn nói "kẹp".
  - Chưa có test tích hợp cho lần đọc đúng ngày X.
- **Việc 3:**
  - N+1 khi đọc hạng mục và phụ lục.
  - Chưa có test sửa biên bản đồng thời.
  - Database không đóng băng biên bản `LOCKED` trước SQL trực tiếp.
- **Việc 4 (FIX-CANDIDATE):**
  - `ReadingService` không so lần đọc kỳ với lần đọc trả phòng đã có.
  - Cửa sổ khóa chéo của `linkMeterPhoto` vẫn còn (rất hẹp), nhưng nay trả 409 `CONCURRENT_UPDATE` thay vì 500 (đợt sửa sau rà soát toàn nhánh).
  - Phần lệch ghi của "PUT nhận phòng" với "PUT chỉ số trả phòng" đã sửa ở việc 7.
- **Việc 4, minor khác:**
  - Ngày đọc của biên bản không theo khi đổi `performed_on`.
  - Chỉ số nhận phòng vẫn sửa được qua `PUT` của hợp đồng sau khi biên bản nhận phòng đã khóa.
  - Thiếu test cổng "đã phát hành" qua đường biên bản.
  - Test `signatureReplaceRacingWithDeleteOfPreviousNeverDeadlocks` không bắt được lỗi cũ, chỉ giữ như phép kiểm bất biến.
- **Việc 5:** `PeriodCalculator.rentLine` trùng `FirstInvoiceCalculator.rentLine`; `totalVnd` cộng thường thay vì `addExact` ở `PeriodCalculator`.
- **Việc 6:**
  - Sửa hạng mục biên bản thay toàn bộ mã hạng mục, nên dòng `DAMAGE` mất liên kết.
  - Mẫu số của gợi ý hoàn dùng `RentCalendar` hiện tại.
  - Dòng `FIRST` có `unit_price_vnd` null có thể gây 500 (chưa kiểm). `FirstInvoiceCalculator.rentLine` hiện luôn ghi đơn giá. Bản sao tạm của `smoke.sh` với X = hôm qua đã đi qua gợi ý hoàn từ một dòng `FIRST`.
- **Việc 7:**
  - Thêm khoản phát sinh đọc hợp đồng `ACTIVE` không khóa.
  - Đổi phí, đơn giá sau khi chốt không đánh dấu quyết toán.
  - `SettlementService` có 17 phụ thuộc (nên tách `SettlementCloseService`).
  - Phòng của test đua không có đồng hồ.
- **Việc 8:**
  - Tin `DepositSettled` không so `aggregateVersion` (vì `ENDED` là trạng thái cuối).
  - `contract_ended_on_ck` chặt hai chiều; nới một chiều nếu cần.

### Rà soát toàn nhánh 2d (để lại, không sửa ở đợt sửa)
- **Quyết toán bị đánh dấu thừa:** `RecalculationService.settlementCovering` gom mốc đoạn cuối theo tháng (`finalSegmentBaselineMonths`) rồi áp cho mọi dữ liệu của tháng đó, kể cả khoản phát sinh và lần đọc của đồng hồ khác; nên khóa mốc theo đồng hồ và chỉ áp cho lần đọc. Hậu quả: quyết toán bị đánh dấu "cần tính lại" khi không cần, và nhân viên bị 403 với dữ liệu quyết toán không dùng (an toàn nhưng phiền).
- **Tương tác với R8:** quyết toán bị đánh dấu cần tính lại mà Tài chính đã xử lý cọc xong thì hợp đồng vẫn `ENDED` (chỉ `WARN`), và sau `ENDED` không tính lại được nữa; số chênh phải xử lý ở Tài chính (ghi đảo, kế hoạch 3).
- **`ContractUpserted` thiếu `endedOn` và `noticeGivenOn`** (mục "Sự kiện, dữ liệu và kế hoạch sau").
- Các điểm nhỏ của lượt rà soát toàn nhánh để lại cho sau (đã sửa trong đợt này: M1 cách nói khoản phát sinh ở `man-hinh/13`, M6 và M8 ở `smoke.sh`, M10 tên ràng buộc vào `Constraints`):
  - **M2.** `OneOffChargeService.add` đọc trạng thái `ACTIVE` của hợp đồng mà không khóa. Nếu báo trả và chốt quyết toán cùng xong giữa lúc đọc và lúc lấy khóa chia sẻ của kỳ, khoản phát sinh rơi vào hợp đồng `DEPOSIT_PENDING` và không bao giờ được tính. Khe rất hẹp; cách sửa là đọc lại trạng thái sau khi có khóa kỳ.
  - **M3.** Một đoạn chỉ số của kỳ bị bỏ qua vì không có giá áp dụng tại ngày đọc (`PeriodInputAssembler.usagesOf`) làm đoạn sau đứt chuỗi; màn xem trước báo `READING_CHAIN_BROKEN` và bảo sửa chỉ số, trong khi nguyên nhân là thiếu giá. Suy ra từ đọc mã, chưa có test.
  - **M4.** Đồng hồ thêm vào phòng sau khi biên bản trả phòng đã khóa làm quyết toán báo `MOVE_OUT_READING_MISSING` mà không còn đường nhập chỉ số; lối ra duy nhất là ngừng dùng đồng hồ đó.
  - **M5.** `smoke.sh` chưa từng chạy thật vào ngày 1 đến 20 của tháng. Những ngày đó chỉ số nhận phòng, chỉ số kỳ, chỉ số trả phòng và ngày trả rơi cùng một ngày; đọc mã thì kịch bản và dịch vụ khớp nhau, bằng chứng thật đầu tiên là một lần CI chạy đầu tháng.
  - **M7.** Bước cuối của `smoke.sh` (ngừng dùng P.102 trả 200) không thể đỏ vì bước 28: property-service đã cho ngừng dùng phòng từ `DEPOSIT_PENDING`. Trạng thái `ENDED` được kiểm riêng ở leasing-service.
  - **M9.** Các test sẵn có của `DepositSettledListenerTest` dùng `settledOn` 10/12 so với "hôm nay" cố định 04/12 nên nay in thêm dòng `WARN` "ngày ở tương lai"; chỉ là nhiễu ở đầu ra test.
- Từ lượt rà soát lại đợt sửa cuối (không có lỗi nghiêm trọng hay quan trọng):
  - Điều kiện chặn `OPEN_PERIOD_HAS_READING` chỉ gỡ được bằng chốt kỳ đó, vì chưa có API xóa lần đọc kỳ; chốt kỳ lại cần chỉ số của mọi phòng khác, nên quyết toán có thể phải chờ. Câu "hoặc xóa chỉ số nếu nhập nhầm" đã bỏ khỏi thông điệp.
  - Hủy báo trả xóa đối tượng trong kho tệp ngay trong giao dịch database: lỗi giữa chừng thì dòng dữ liệu được khôi phục nhưng ảnh đã xóa thì mất, và kho tệp chậm sẽ giữ khóa cơ sở lâu hơn (cùng kiểu với các đường thay chỉ số sẵn có).
  - Cảnh báo `PERIOD_RECEIVABLE_NEEDS_RECALC` không lọc khoản phải thu đã hủy và luôn nói "đã phát hành", nên có thể hiện một cảnh báo hơi sai, không chặn (suy ra từ đọc mã, chưa có test).
  - `smoke.sh` chạy vắt qua 00:00 giờ Việt Nam báo "chạy lại" dù mọi bước đều qua.
  - Sửa ngày trả (không hủy) khi biên bản trả phòng đã khóa vẫn được phép. Nếu ngày trả dời qua ngày đọc của một kỳ sau và người vận hành nhập chỉ số kỳ cao hơn chỉ số trả phòng đã khóa, quyết toán báo `READING_ORDER_INVALID`; lối ra là dời ngày trả về hoặc sửa chỉ số kỳ.

### Để lại có chủ ý (theo kế hoạch 2d)
- 2e: nhập hợp đồng và chỉ số mở đầu.
- Kế hoạch 3: phiếu xử lý cọc, hoàn cọc, ghi đảo hóa đơn đầu khi hủy trước khi vào ở, tên sự kiện của Tài chính.
- Kế hoạch 4: việc cần chú ý.

## Kế hoạch 2e, việc 1: số dư mở đầu và sự kiện `OpeningBalanceUpserted` (2026-12-01)

Q-32, Q-34. **Đã làm:**
- `libs/events`: bản ghi `OpeningBalanceUpserted` (`contractId, unitId, propertyId, ownerId, depositHeldVnd, openingDebtVnd, debtDescription, rentPaidThrough, status, tenantName`) và hằng `RoutingKeys.OPENING_BALANCE_UPSERTED` (`leasing.opening-balance.upserted.v1`).
- `V20__opening_balance.sql`: bảng `opening_balance` (khóa chính là mã hợp đồng, bộ đếm `version` riêng) với các ràng buộc đặt tên `opening_balance_deposit_ck`, `opening_balance_debt_ck`, `opening_balance_debt_description_ck`, `opening_balance_status_ck`; cùng migration thêm `contract.imported boolean not null default false` (không tách V21 vì hai thay đổi đi liền nhau và chưa có dữ liệu thật).
- `OpeningBalance`, `OpeningBalanceStatus`, `OpeningBalanceRepository`, `OpeningBalanceEvents` (đọc tên khách từ `tenant` trong cùng giao dịch, như `ContractEvents`); `Contract.imported` và `markImported()`; `ContractResponse.imported`; ba hằng mới ở `Constraints`.

**Quyết định:** `tenantName` là dữ liệu cá nhân duy nhất trong sự kiện (Q-34 cho phép). `ContractUpserted` không đổi.

**Còn treo:** chưa có API nhập, sửa, hủy số dư (các việc 2 đến 4); chưa có người nghe ở Tài chính (kế hoạch 3).

## Kế hoạch 2e, việc 2: nhập một hợp đồng đang chạy (2026-12-01)

8.1b, Q-09, Q-31, Q-33, Q-39. **Đã làm:**
- `POST /v1/contracts/import` (chỉ ADMIN) và `ContractImportService`: một giao dịch, khóa `unit_copy` → (khóa chia sẻ dòng khách) → khóa cơ sở; hợp đồng `ACTIVE`, `imported`, cọc = cọc đang giữ; giai đoạn giá, người ở cùng, tạm trú, ghi đè phí; dòng lịch; lần đọc `MOVE_IN` mở đầu; `contract_billing_state`; `opening_balance`; đúng hai tin (`ContractUpserted`, `OpeningBalanceUpserted`), không bản tính `FIRST`.
- DTO `ContractImportRequest`, `OpeningBalanceRequest` (diễn giải tối đa 500 ký tự, 400), `OpeningBalanceResponse`, `ContractImportResponse`; `ContractResponse` thêm `openingBalance` (null ở hợp đồng thường), `GET /v1/contracts/{id}` trả nó.
- Dùng lại thay vì chép: `ContractService.terms(...)` (tách bản theo tham số), `feeOverrides` (nới thành package-private), `requireValidResidence` và `requireRentMonthStart` (tách từ `changeResidence`, `addRentPeriod`); `ActivationService.reserve` (nới) và `requireNoExpiredContract` (tách); `MeterService.validateOpeningReadings`, `recordOpeningReadings` (mới).
- Theo rà soát việc 1 và phán quyết R1: `OpeningBalanceEvents.publish` tự `saveAndFlush` số dư trước khi đọc phiên bản (không phụ thuộc người gọi flush; số dư mới không còn lỗi phiên bản rỗng). **Phiên bản số dư bắt đầu từ 0** như hợp đồng: tin của lần nhập mang 0, sửa 1, hủy 2; bên nhận phải coi 0 là phiên bản đầu hợp lệ.
- `PeriodTestData.cleanUp` xóa `opening_balance` trước `contract`.

**Kiểm:** viết test trước; lần chạy đỏ: `ContractImportApiTest` 20/21 hỏng (405, chưa có đường), `OpeningBalanceEventsTest` 2 test mới hỏng (phiên bản cũ "0" thay vì "1"; `NullPointerException` ở phiên bản rỗng). Xanh: 21 + 7; trọn module `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 564 test (541 + 23), libs/events 14, libs/common 138.

**Quyết định (mặc định của nhóm xây, chờ chủ dự án duyệt):**
- Mốc tiền thuê đã trả bằng `startDate − 1` được phép; thông báo lỗi nêu hai ngày hợp lệ gần nhất trong `detail` (như `RENT_PERIOD_NOT_MONTH_START`), không thêm trường riêng.
- Ngày bắt đầu tương lai: 400 `VALIDATION_FAILED` (không thêm mã riêng).
- Con trỏ phí mặc định khi cơ sở chỉ có kỳ đã chốt: tháng của kỳ mới nhất. Con trỏ gửi lên phải từ tháng liền trước tháng bắt đầu đến tháng hiện tại.
- Giai đoạn giá sau giai đoạn đầu phải bắt đầu ở ngày đầu một tháng tiền thuê (cùng quy tắc với thêm giai đoạn giá).

**Còn treo:** T chưa nối vào bộ tính (việc 3); sửa, hủy số dư, phát lại, biên bản bổ sung (việc 4); chưa chặn mốc tiền thuê đã trả nằm sau ngày kết thúc hợp đồng.

## Kế hoạch 2e, việc 3: hợp đồng nhập trong chốt kỳ và quyết toán, biên bản bổ sung (2026-12-01)

Q-31, Q-33, Q-12, Q-51; bản thiết kế 8.1b (thêm trước khi sửa mã các điều chốt của việc 2 và 3, ghi là mặc định của nhóm xây). **Đã làm:**
- **T ở một chỗ:** `ReceivableRepository.rentCalculatedThrough` thành phương thức mặc định = ngày lớn hơn giữa `maxRentLineTo` (truy vấn cũ) và `openingRentPaidThrough` (mốc của số dư `ACTIVE`). Đã rà mọi nơi gọi: `PeriodInputAssembler.assemble` và `assembleAsOf`, `PeriodCloseService` (`goesToSettlement` và cột `rent_through_before` lấy từ đầu vào đã gom), `ContractService.shorten`, `SettlementInputAssembler.assemble` (con trỏ lưu trên bản tính quyết toán); không nơi nào tính T cách khác. `findRentLinesEndingAfter` chỉ đọc dòng cho gợi ý hoàn.
- **Gợi ý hoàn:** `SettlementInput` thêm thành phần cuối `rentPaidOutsideThrough` (hàm dựng 14 tham số cũ giữ lại, truyền null; mốc sau T bị từ chối). `SettlementCalculator.refundHint`: ngày có dòng đã lưu theo giá dòng (R5 của 2d); ngày không dòng nào phủ và không sau mốc theo giá hợp đồng tại đầu tháng tiền thuê (không trước ngày bắt đầu), chia theo số ngày của tháng tiền thuê, làm tròn mỗi tháng; còn hở thì vẫn `IllegalStateException`.
- **Biên bản nhận phòng bổ sung:** `V21__handover_supplementary.sql` (cột `supplementary`, ràng buộc `handover_supplementary_ck`, `handover_supplementary_note_ck`); `HandoverCreateRequest` thêm `notes`; nhận phòng trên hợp đồng nhập là bổ sung, ghi chú bắt buộc khi lập và sửa (400 `SUPPLEMENTARY_NOTE_REQUIRED`), chỉ số 409 `HANDOVER_SUPPLEMENTARY_NO_READINGS`, phản hồi `readings` rỗng; `HandoverResponse.supplementary`.
- **Phán quyết của người điều phối (rà soát việc 2), mặc định của nhóm xây, chờ chủ dự án duyệt:** R2 mốc không sau ngày kết thúc (400 `RENT_PAID_THROUGH_AFTER_END`; kiểm ở `ContractImportService.requireRentPaidThrough(schedule, start, end, paidThrough)`, tĩnh, phạm vi gói, để việc 4 dùng lại với lịch hiện tại); R3 khách phải có điện thoại hoặc email (409 `CONTRACT_INCOMPLETE`, Q-52); R4 ngày đọc chỉ số mở đầu không sau ngày đọc của kỳ mở sớm nhất mà hợp đồng phải đọc (400 `OPENING_READING_AFTER_PERIOD`; truy vấn cột `BillingPeriodRepository.earliestOpenReadingDateFrom`); R5 con trỏ phí gửi lên không trước mặc định (400 `FEES_CHARGED_THROUGH_TOO_EARLY`; mặc định đọc tháng bằng `latestPeriodMonth`, không nạp thực thể kỳ); R6 `PUT /move-in-readings` trên hợp đồng nhập chỉ quản trị (403), đủ đồng hồ (400 `OPENING_READING_REQUIRED`), ngày theo R4.
- **Đồng hồ test dời được:** `vn.bmy.leasing.config.MutableTestClock` (một Spring context mới, dùng chung cho mọi test 2e cần dời ngày; mỗi test đặt lại ngày). Không dùng lại đồng hồ cố định cũ được vì P.202 cần nhập ngày 20/09 (con trỏ phí mặc định theo tháng hiện tại) rồi nhập chỉ số ngày 25/09 (không sau hôm nay).
- `PeriodTestData.importContract`, `openingReading`; tên khách P.202 trong test theo dữ liệu mẫu: "Phạm Quốc Bảo".

**Kiểm:** viết test trước. Đỏ: lần đầu không biên dịch (`SettlementInput` thiếu thành phần mới); sau khi thêm riêng thành phần đó: `ContractImportApiTest` 8 hỏng, `HandoverApiTest` 3, `SettlementCalculatorTest` 3 lỗi, và với T tắt tạm (mốc số dư không đưa vào T) `ImportedContractBillingApiTest` 14/14 hỏng: P.202 kỳ 9 thu tiền thuê tháng 6 đến tháng 10 (30.000.000) thay vì chỉ tháng 10, gợi ý hoàn 500 (`IllegalStateException`), báo trả trước mốc vẫn có hóa đơn kỳ, rút ngắn trước mốc 200. Xanh: trọn module `./mvnw -B -pl services/leasing-service -am clean verify`: leasing-service 597 test (564 + 33: `ImportedContractBillingApiTest` 14, `ContractImportApiTest` 10, `SettlementCalculatorTest` 6, `HandoverApiTest` 3), libs/events 14, libs/common 138.

**Quyết định (mặc định của nhóm xây, chờ chủ dự án duyệt):**
- Mốc "tiền thuê đã trả đến" bằng đúng ngày kết thúc giữa tháng là hợp lệ (tháng tiền thuê cuối dừng ở ngày kết thúc).
- Giá cho ngày đã trả ngoài hệ thống là giá hợp đồng tại đầu tháng tiền thuê (không trước ngày bắt đầu), làm tròn mỗi tháng tiền thuê.
- Ghi chú lúc lập dùng trường `notes` (cùng tên với thân sửa), không phải `note`; biên bản thường cũng lưu được ghi chú lúc lập.
- Biên bản bổ sung trả `readings` rỗng (không hiện chỉ số mở đầu như chỉ số của biên bản); phụ lục của biên bản bổ sung không mang cờ bổ sung.
- `SUPPLEMENTARY_NOTE_REQUIRED` kiểm trước `HANDOVER_EXISTS`.

**Khác kế hoạch:** đề bài nói trường `note`; dùng `notes` như thân sửa đã có. Test đua nhập với kích hoạt (phán quyết của người điều phối): không dựng được ca mà Q-25 đổi kết quả khi đua (hợp đồng vừa nhập hay vừa kích hoạt đều có ngày kết thúc không trước hôm nay, nên không bên nào là "đã hết hạn chưa xử lý"); test kiểm cả hai được, không khóa chéo, hai dòng lịch.

**Còn treo:** hai trường hợp biên của con trỏ phí mặc định (kỳ mở đã cũ; kỳ đầu mở tay cho tháng hiện tại) ghi ở `leasing-service.md`; sửa, hủy số dư và phát lại (việc 4).

## Kế hoạch 2e, việc 4: sửa số dư mở đầu, hủy hợp đồng nhập, phát lại số dư mở đầu (2026-12-01)

**Đã làm:** `PUT /v1/contracts/{id}/opening-balance` và `POST /v1/contracts/{id}/import/cancel` (ADMIN; `ContractImportService.editOpeningBalance`, `cancelImport`; DTO `OpeningBalanceEditRequest`); `RepublishService` phát thêm mọi số dư mở đầu (cả bản đã hủy), kết quả có `openingBalances`; `HandoverService.lock` khóa dòng hợp đồng với mọi biên bản và từ chối hợp đồng đã hủy; `MeterService.moveInPhotos`, `removeMoveInReadings`; repository: `ReceivableRepository.existsByContractId`, `HandoverRepository.findIdsByContractId`, `StoredFileRepository.findIdsByOwners`, `MeterReadingRepository.earliestPeriodReadingDate`; `Contract.changeDeposit`. Mã lỗi mới `CONTRACT_NOT_IMPORTED`, `OPENING_BALANCE_LOCKED`, `IMPORT_HAS_LOCKED_HANDOVER`. Không có migration. Cùng commit, theo rà soát việc 3 (người điều phối): phán quyết R8 (thông báo `RENT_PAID_THROUGH_NOT_MONTH_END` hướng dẫn chọn cuối tháng đang dở và chỉ ghi phần chưa trả vào nợ; sửa tài liệu 8.1b, `nghiep-vu/02`, `man-hinh/17`, `leasing-service.md`; dữ liệu mẫu "nợ 36.000.000, chưa đóng tháng nào" thành nợ không phải tiền thuê; test công thức đúng), m1 (hạn ngày đọc khi sửa chỉ số mở đầu tính cả lần đọc kỳ đã chốt của hợp đồng), m2, m3, m4 (thông báo `HANDOVER_SUPPLEMENTARY_NO_READINGS` nêu màn Nhập hợp đồng), test đua gia hạn hợp đồng hết hạn với nhập cùng phòng.

**Kiểm:** test viết trước. Đỏ: lần đầu biên dịch hỏng (`RepublishService.Result.openingBalances()` chưa có); thêm thành phần (luôn 0) rồi chạy sáu lớp: `OpeningBalanceApiTest` 22/22 hỏng (404: chưa có đường), `ContractImportApiTest.rentPaidThroughMidMonthIs400` (thông báo chưa có hướng dẫn R8), `HandoverApiTest.supplementaryCheckInRejectsReadings` (thông báo cũ), `ImportedContractBillingApiTest.openingReadingCannotBeRedatedAfterClosedReadingThatUsesIt` (200 thay vì 400), `RepublishConsistencyTest` mới (404). Các test m2, m3, công thức R8 và đua gia hạn với nhập xanh ngay (ghim hành vi đã đúng). Test xóa tệp trên MinIO viết sau khi có mã (ghim). Xanh: `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 14, libs/common 138, leasing-service 625 (597 + 28). Ba test đua chạy thêm một lần riêng, xanh.

**Quyết định kỹ thuật (mặc định của nhóm xây, chờ chủ dự án duyệt):**
- "Chưa có bản tính nào" gồm mọi loại, kể cả bản đã hủy (`existsByContractId`), đọc dưới khóa cơ sở.
- Sửa: `version` là của số dư; mốc và con trỏ phí chỉ kiểm khi đổi; con trỏ phí bỏ trống là giữ; chỉ con trỏ phí đổi vẫn ép tăng phiên bản số dư và phát một tin (Q-41). Cọc đổi: `ContractService.commit` phát `ContractUpserted` dù thân tin không mang cọc (theo quy ước đổi lịch, ghi đè phí).
- Hủy: `version` là của hợp đồng; khóa các dòng biên bản **trước** dòng hợp đồng (thứ tự chung biên bản → hợp đồng). Khác bản giao việc (đọc biên bản không khóa sau khi giữ hợp đồng): cách đó khóa chéo với khóa biên bản, vì xóa biên bản nháp cần khóa dòng biên bản mà khóa biên bản giờ lấy biên bản rồi hợp đồng. Lần đọc kỳ và khoản phát sinh của hợp đồng bị hủy (nếu đã nhập ở kỳ đang mở) được giữ.
- Thành công của hủy trả hợp đồng đầy đủ (`ContractResponse`), không kèm `feesChargedThrough`.

**Khác kế hoạch:** thứ tự khóa của hủy như trên. `smoke.sh` không gọi phát lại của leasing nên không sửa.

**Còn treo:** khoản phát sinh của hợp đồng nhập bị hủy ở kỳ đang mở được giữ mà không lên bản tính nào (có thể nên chặn hủy hoặc xóa kèm; chờ người điều phối); phán quyết R8 sửa ví dụ của Q-31: tài liệu quyết định chưa sửa theo chỉ đạo của người điều phối, người điều phối hỏi chủ dự án.

## Kế hoạch 2e, việc 5: bộ điền mẫu DOCX và số tiền bằng chữ (2026-12-01)

**Đã làm:** hai lớp Java thuần ở gói `service`: `DocxTemplate` (`placeholders`, `unfillablePlaceholders`, `inspect`, `fill`) và `VietnameseAmountWords.of(long)`; ngoại lệ `exception.DocxTemplateException` (lớp con của `IllegalArgumentException`, `reason()` với mười mã: `NOT_ZIP`, `MISSING_DOCUMENT`, `MACRO_ENABLED`, `TOO_MANY_ENTRIES`, `TOO_LARGE`, `UNSAFE_ENTRY_NAME`, `DUPLICATE_ENTRY`, `DOCTYPE`, `INVALID_XML`, `UNSUPPORTED_ENCODING`). Không thêm thư viện, không API, không migration. Chi tiết: `docs/dich-vu/leasing-service.md`, mục "Bộ điền mẫu DOCX và số tiền bằng chữ".

**Kiểm:** test viết trước; mẫu thử dựng bằng mã trong test (zip có `[Content_Types].xml`, `word/document.xml`, `word/header1.xml`, `word/footer1.xml`, ảnh byte ngẫu nhiên nén `STORED`), không đưa tệp nhị phân vào kho. Đỏ: biên dịch hỏng (`DocxTemplate`, `DocxTemplateException`, `VietnameseAmountWords` chưa có). Xanh: `DocxTemplateTest` 18, `VietnameseAmountWordsTest` 32; `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 14, libs/common 138, leasing-service 675 (625 + 50). Tệp sinh ra chỉ được kiểm về cấu trúc (đọc lại zip, phân tích lại mọi phần XML, duyệt tiêu đề cục bộ: không data descriptor, không zip64); **chưa mở bằng Word**.

**Quyết định kỹ thuật (mặc định của nhóm xây, chờ chủ dự án duyệt):**
- Chỗ điền bị tách qua nhiều `w:t` được điền khi giữa chúng chỉ có ranh giới đoạn chữ, `w:proofErr`, dấu trang, dấu vùng, chữ đã xóa khi theo dõi thay đổi, hoặc vỏ trong suốt (`w:hyperlink`, `w:sdt`, `w:ins`...). Vắt qua `w:tab`, `w:br`, mã trường, hình vẽ, phần tử lạ, hoặc nằm trong `mc:AlternateContent`/`w:ruby`: không điền, chữ để nguyên, báo trong `unfillable` để việc 6 từ chối mẫu lúc tải lên.
- `\t` trong giá trị thành `w:tab` (kế hoạch chỉ nói `\n` thành `w:br`); ký tự XML không cho phép trong giá trị: `IllegalArgumentException` nêu tên trường.
- Thiếu giá trị được kiểm cho mọi tên chỗ điền, kể cả tên chỉ có ở chỗ không điền được.
- Mọi phần `.xml`, `.rels` đều được phân tích (từ chối `DOCTYPE`, XML hỏng), không chỉ phần có chỗ điền. Thêm mã `DUPLICATE_ENTRY` (zip có hai mục trùng tên không ghi lại được) và `UNSUPPORTED_ENCODING` (phần chứa chỗ điền không UTF-8).
- Phần XML đã sửa: giữ nguyên byte khai báo XML (cả `standalone`) và khoảng trắng sau nó; bộ biến đổi của JDK có thể đổi thứ tự thuộc tính (khai báo không gian tên vẫn đủ) và ghi ký tự ngoài mặt phẳng cơ bản thành tham chiếu số. Phần không có chỗ điền được sửa chép nguyên byte.
- Zip ghi lại không có data descriptor: kích thước nén tính trước bằng cùng bộ nén của `ZipOutputStream`.
- Số tiền bằng chữ dùng "linh" (không "lẻ"), "nghìn" (không "ngàn"), "tỷ"; trên 999 tỷ đọc lặp ("một nghìn tỷ").

**Khác kế hoạch:** thêm `unfillablePlaceholders`, `inspect` và lớp ngoại lệ ở gói `exception` (theo quy ước gói theo tầng); `\t` thành `w:tab`; thêm các test `invalidCharacterInValueIsRejected`, `placeholderAcrossTabBreakOrFieldIsReportedAndLeftUntouched`, `placeholderInsideUnsupportedElementIsReported`, `rejectsUnsafeEntryNames`, `rejectsMalformedXml`.

**Còn treo:** chưa mở tệp sinh ra bằng Word (cần một lần thử tay với mẫu thật của chủ dự án, việc 7 hoặc chủ dự án); chỗ điền trong chú thích cuối trang, hộp chú thích, thuộc tính tài liệu không được tìm.

## Kế hoạch 2e, việc 4, vòng sửa 1: khoản phát sinh và biên bản khi hủy hợp đồng nhập (2026-12-01)

**Đã làm:** phán quyết R9 (người điều phối chấp nhận thứ tự khóa biên bản trước hợp đồng khi hủy). Phán quyết R10: `cancelImport` sau khóa cơ sở khóa ghi các dòng kỳ đang mở theo tháng (`lockOpenOfProperty`), rồi còn khoản phát sinh của hợp đồng thì 409 `IMPORT_HAS_CHARGES` (`OneOffChargeRepository.existsByContractId`); `OneOffChargeService.add` (kỳ đang mở) đọc lại trạng thái hợp đồng bằng `ContractRepository.findStatus` sau khi lấy khóa chia sẻ dòng kỳ, hợp đồng không còn `ACTIVE` thì 409 `CONTRACT_NOT_ACTIVE` (trước đây chèn khoản lên hợp đồng vừa hủy). Minor 1: hủy đọc lại danh sách biên bản sau khi khóa hợp đồng, khác danh sách đã khóa thì 409 `CONCURRENT_UPDATE`; `HandoverService.create` nạp hợp đồng bằng `findForUpdate` (lúc đó chưa giữ khóa biên bản nào, sau đó chỉ chèn biên bản mới). Minor 2: `changeDeposit` gọi sau lối ra "không đổi gì". Tài liệu: đếm lại số test từng lớp ở `leasing-service.md`; "chưa có bản tính" khác "chưa có kỳ nào tính tới"; lần đọc kỳ của hợp đồng bị hủy được giữ (quy tắc lần đọc của khách trước); ghi chú cho kế hoạch 3 về tin số dư thân giống hệt.

**Kiểm:** test viết trước. Đỏ (`OpeningBalanceApiTest`, 28 chạy, 5 hỏng): hủy khi còn khoản phát sinh trả 200; hủy không chờ kết nối đang giữ khóa chia sẻ dòng kỳ ("Hủy phải chờ… nhưng đã xong"); thêm khoản sau khi chờ dòng kỳ trên hợp đồng đã hủy trả 201; đua thêm khoản với hủy cho kết quả ngoài hai kết quả hợp lệ; đua lập biên bản với hủy để lại biên bản trên hợp đồng đã hủy. `editWithOldBalanceVersionAfterFeesOnlyEditIs409` xanh ngay (ghim). Xanh: `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 14, libs/common 138, leasing-service 681 (675 + 6). Số test từng lớp ở `leasing-service.md` đếm lại từ báo cáo surefire (57 lớp, tổng khớp 681); các số cũ đã lệch: `PeriodCloseNoticeApiTest` 12, `SettlementCloseApiTest` 28, `HandoverFilesApiTest` 13, `RepublishConsistencyTest` 2, `ContractImportApiTest` 32, `ImportedContractBillingApiTest` 17.

**Quyết định kỹ thuật (mặc định của nhóm xây, chờ chủ dự án duyệt):** hủy chặn thay vì xóa kèm khoản phát sinh (người vận hành xóa khoản của kỳ đang mở trước); kiểm lại trạng thái hợp đồng chỉ ở đường thêm vào kỳ đang mở (đường thêm vào kỳ đã chốt khóa dòng hợp đồng sẵn).

**Còn treo (cho kế hoạch 3):** sửa chỉ con trỏ phí phát `OpeningBalanceUpserted` phiên bản cao hơn với thân giống hệt; Tài chính không được ghi đảo rồi ghi lại khi số tiền không đổi.

## Kế hoạch 2e, việc 5, vòng sửa 1: bộ điền mẫu DOCX an toàn hơn và tuyến tính (2026-12-01)

**Đã làm (theo rà soát của b96983e, không có lỗi nghiêm trọng, bốn lỗi quan trọng, các lỗi nhỏ):**
- I1: từ chối quan hệ ra ngoài không phải liên kết (`EXTERNAL_RELATIONSHIP`: mẫu đính kèm, ảnh liên kết, khung, tài liệu con, liên kết OLE) và nội dung chủ động (`ACTIVE_CONTENT`: quan hệ `oleObject`, `package`, `control`, `aFChunk`; loại nội dung `oleObject`/`activeX`; trường DDE, DDEAUTO, INCLUDEPICTURE, INCLUDETEXT, IMPORT trong `w:instrText` gom theo trường, kể cả trường lồng, và `w:fldSimple/@w:instr`, ở mọi phần XML).
- I2: `NOT_DOCUMENT` khi `_rels/.rels` không trỏ phần chính tới `word/document.xml` hoặc loại nội dung của nó (Override trước, Default `xml` sau) không phải tài liệu Word (`.dotx` đổi đuôi, phần chính đặt chỗ khác).
- I3: kiểm ranh giới bằng tìm nhị phân, điền bằng hai con trỏ; đoạn 50.000 đoạn chữ `{{a}}` (có hoặc không có `w:tab`): trước 6,5 đến 7,8 s và 35 s, sau khoảng 0,4 s.
- I4: mọi phần XML đọc luồng (SAX) một lượt; chỉ phần được tìm chỗ điền được dựng cây DOM, tối đa 5 MB mỗi phần (`TOO_LARGE`).
- M1: mỗi phần một bộ đọc mới (không `reset()`), bộ báo lỗi và bộ giải thực thể luôn đặt. M2: chữ trong `w:del`/`w:moveFrom` không bị lưới an toàn báo. M3: tên mục so không phân biệt hoa thường (trùng tên, `[Content_Types].xml`, `word/document.xml`, phần vba). M4: chỉ `DocxTemplateException` thoát ra với đầu vào hỏng; `jdk.xml.maxElementDepth` 100 và `jdk.xml.elementAttributeLimit` đặt tường minh. M5: tập `malformed` trong `Inspection`. M6: `fill` ném `UNFILLABLE_PLACEHOLDER` khi mẫu có chỗ không điền được hoặc sai dạng. M7: thêm test. M8: tài liệu.

**Kiểm:** test viết trước. Đỏ: biên dịch hỏng (mã lý do và `malformed()` chưa có); thêm riêng mã lý do và `malformed` luôn rỗng rồi chạy: `DocxTemplateTest` 39 test, 14 hỏng (hai test thời gian quá 5 s: 6,5 s và 34,6 s; các test I1, I2, I4, M2, M3, M5, M6). Các test khác của M7 xanh ngay (ghim hành vi đã đúng), kể cả `deeplyNestedXmlIsInvalidNotStackOverflow` (JDK đang chạy đã giới hạn độ sâu; nay đặt tường minh). Xanh: `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 14, libs/common 138, leasing-service 710 (681 + 29: `DocxTemplateTest` 18 lên 39, `VietnameseAmountWordsTest` 32 lên 40). Không có dòng `[Fatal Error]` trong nhật ký chạy. Tệp ra vẫn chỉ được kiểm về cấu trúc (nay thêm đọc lại bằng `ZipFile` theo thư mục trung tâm, kiểm kích thước và CRC); **chưa mở bằng Word**.

**Quyết định kỹ thuật (mặc định của nhóm xây theo phán quyết của người điều phối, chờ chủ dự án duyệt):** danh sách quan hệ và trường bị cấm như trên; độ sâu tối đa 100 tầng; phần được tìm chỗ điền tối đa 5 MB.

**Còn treo:** tài liệu Word tạo từ mẫu riêng trên máy người soạn thường có quan hệ `attachedTemplate` ra ngoài và sẽ bị từ chối (người soạn gỡ mẫu đính kèm rồi lưu lại; có thể cân nhắc bỏ quan hệ này thay vì từ chối); chưa mở tệp sinh ra bằng Word.

## Kế hoạch 2e, việc 6: mẫu hợp đồng của cơ sở và sinh tệp hợp đồng (2026-12-01)

**Đã làm:** loại tệp `contract-template`, chủ là cơ sở (`FileOwnerType.PROPERTY`, `V22__contract_template.sql`: nới ba ràng buộc có tên của `stored_file`, thêm `stored_file_template_owner_ck` và chỉ mục duy nhất có điều kiện `stored_file_contract_template_uq`); `POST /v1/properties/{id}/contract-template` (chỉ ADMIN, `.docx`, 2 MB), báo xong và xóa qua đường tệp chung (mẫu: chỉ ADMIN, STAFF 403), `GET /v1/properties/{id}/contract-template`, `GET /v1/contract-template/fields`, `POST /v1/contracts/{id}/document`. Lúc báo xong: `PropertyLock` của cơ sở rồi khóa dòng tệp, đọc tệp trên kho, `ContractTemplateCheck` (lỗi tệp, chỗ điền sai dạng, không điền được, trường lạ → 422 `TEMPLATE_INVALID` kèm `reason`, `fields`, câu hướng dẫn tiếng Việt cho từng mã lý do, tệp bị xóa khỏi kho, bản ghi không gắn); hợp lệ thì xóa mẫu cũ rồi gắn mẫu mới. Sinh tệp: giao dịch chỉ đọc không khóa, rồi đọc mẫu và điền ngoài giao dịch trong `FillPermits` (semaphore, mặc định 2 chỗ, chờ 5 giây, quá thì 503 `DOCUMENT_BUSY`); 23 trường từ một danh sách duy nhất (`ContractTemplateFields`), không giá trị nào null, bỏ ký tự XML cấm; phí lấy bằng `PeriodInputAssembler.Fees` của bộ tính kỳ. `libs/common`: thêm `FileStorage.read(key, maxBytes)`.

**Kiểm:** test viết trước. Đỏ: `libs/common` biên dịch hỏng (`read` chưa có); leasing biên dịch hỏng (`ContractTemplateFields`, `FillPermits` chưa có); sau khi có hai lớp thuần, `ContractDocumentApiTest` 17 test: 16 hỏng, 1 lỗi (404 ở mọi đường mới). Bỏ tạm khóa cơ sở thì `concurrentCompletesLeaveExactlyOneTemplate` hỏng (một lượt 500 vì chỉ mục duy nhất), trả lại khóa thì xanh. Xanh: `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 14, libs/common 139 (+1 `readReturnsBytesUpToLimit`), leasing-service 734 (710 + 24: `ContractDocumentApiTest` 17, `ContractTemplateFieldsTest` 4, `FillPermitsTest` 3). Gateway: đã đọc `RouteConfig`, `UpstreamErrorHandler`, `gateway.md`; không đệm, không ghi thân; không sửa.

**Quyết định kỹ thuật (mặc định của nhóm xây, chờ chủ dự án duyệt):** danh sách 23 trường, cách đọc tiền, ngày, câu lịch đóng tiền và dòng phí là **đề xuất của nhóm xây, chờ mẫu thật và duyệt của chủ dự án**; giá thuê in là giá tại ngày bắt đầu; phí in đơn giá tại ngày sau hơn giữa hôm nay và ngày bắt đầu, phí cố định số lượng 0 không ghi; tên tệp gốc lưu ở `label`; khóa hai lượt tải mẫu bằng `PropertyLock` (không thêm khóa mới); mẫu bị từ chối giữ bản ghi `PENDING` cho lượt dọn (như `FILE_MISMATCH`); sinh tệp dùng mẫu hiện hành lúc sinh; `GET` mẫu đọc lại tệp trên kho để liệt kê trường.

**Khác kế hoạch:** brief ghi `DocxTemplate.placeholders`; dùng `inspect` (theo bàn giao việc 5). `FileStorage` chưa có cách đọc nội dung tệp nên thêm `read` vào `libs/common`. Thêm mã `DOCUMENT_BUSY`, lý do `MALFORMED_PLACEHOLDER`, `UNKNOWN_FIELD`, `FILL_FAILED`.

**Còn treo:** chưa ai mở tệp sinh ra bằng Word; chưa có mẫu phụ lục gia hạn; xóa tệp trên kho nằm trong giao dịch (đã biết từ trước).

## Kế hoạch 2e, việc 5, vòng sửa 2: bộ nhớ, quét theo loại nội dung, danh sách trường cho phép, chi tiết lỗi (2026-12-01)

**Đã làm (theo rà soát lại 778f349: I2, I3, M1–M8 xác nhận; I4 và I1 còn mở, kèm các lỗi nhỏ):**
- I4: thân, đầu trang, chân trang **cộng lại** tối đa 5 MB và 200.000 phần tử XML (đếm ở lượt đọc luồng, trước khi dựng cây; `TOO_LARGE`); cây DOM dựng thẳng (tắt `defer-node-expansion`); đoạn không có `{` không dựng gì; lưới an toàn một lượt cho cả phần; danh sách trong đoạn cấp lười.
- I1a: quét mọi phần có tên `.xml`/`.rels` **hoặc** loại nội dung chứa `xml`, dù tên gì; phần có loại nội dung đầu trang/chân trang được tìm chỗ điền dù tên gì.
- I1b: mã trường theo **danh sách cho phép** (PAGE, NUMPAGES, SECTIONPAGES, SECTION, DATE, TIME, CREATEDATE, SAVEDATE, PRINTDATE, TOC, TC, REF, PAGEREF, NOTEREF, SEQ, STYLEREF, HYPERLINK, FORMTEXT, FORMCHECKBOX, FORMDROPDOWN, SYMBOL, EQ, QUOTE, công thức `=`); trường lồng trong mã trường bị từ chối, không ngoại lệ (lồng trong kết quả như TOC thì được); `w:instrText` trong `mc:AlternateContent` bị từ chối; đích của trường HYPERLINK theo luật lược đồ.
- Lỗi nhỏ: `TargetMode` sau `strip()`, chỉ vắng hoặc `Internal` là trong tệp; đích có lược đồ, `\\` hay `//` là ra ngoài; liên kết ra ngoài chỉ `http`, `https`, `mailto`, `tel`; `w:mailMerge` bị từ chối; `malformed` bắt `{{{a}}}`, `{{ {{a}} }}`, `{{}}`, tên quá 64 ký tự (ngoặc đứng lẻ vẫn được); `DocxTemplateException.detailKind()`/`detail()`; `ContractTemplateCheck` chọn lời nhắn theo chi tiết (mẫu đính kèm, ảnh liên kết, liên kết sai lược đồ, quan hệ khác, biểu đồ và gói nhúng, tên trường với Alt+F9, trường lồng, trộn thư); JDK không nhận thuộc tính `jdk.xml.*` thì lớp hỏng khi nạp (lỗi nội bộ), không thành `INVALID_XML`.

**Kiểm:** test viết trước. Đỏ: biên dịch hỏng (`DetailKind`, `setParserProperty` chưa có); thêm riêng `DetailKind`/`detail()` (luôn `NONE`) và `setParserProperty` không bọc lỗi rồi chạy: `DocxTemplateTest` 53 test, 13 hỏng; `ContractTemplateCheckTest` mới 10 test, 8 hỏng. Strict, ranh giới độ sâu, `w:t` rỗng trong chỗ điền xanh ngay (ghim). Xanh: `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 14, libs/common 139, leasing-service 758 (734 + 24: `DocxTemplateTest` 39 lên 53, `ContractTemplateCheckTest` mới 10). Các test của việc 6 (`ContractDocumentApiTest`) giữ xanh, không sửa. Đo bộ nhớ bằng JVM riêng: trường hợp xấu nhất được nhận (66.600 đoạn đều có chỗ điền, sát 200.000 phần tử; hoặc 40.000 đoạn dài, 5,1 MB) xong với `-Xmx128m`, hỏng với `-Xmx96m`; trước khi tắt `defer-node-expansion` thì trường hợp 66.600 đoạn hỏng với `-Xmx128m` (xong với `-Xmx160m`). Một đoạn 100.000 chỗ điền: 0,35–0,6 s.

**Quyết định kỹ thuật (mặc định của nhóm xây theo phán quyết của người điều phối, chờ chủ dự án duyệt):** danh sách trường cho phép và không có ngoại lệ cho trường lồng; giới hạn 5 MB và 200.000 phần tử cộng lại; ngoặc đứng lẻ là chữ thường; test tuyến tính dùng `w:t` trần để 100.000 chỗ điền nằm dưới 200.000 phần tử.

**Còn treo:** mẫu có biểu đồ Word hay đối tượng nhúng bị từ chối; số trang đặt trong hộp chữ (Word dùng `mc:AlternateContent`) bị từ chối; ảnh SVG có `DOCTYPE` bị từ chối; hai lượt điền cùng lúc ở trường hợp xấu nhất cần tới khoảng 256 MB trong heap 384 MB; chưa mở tệp sinh ra bằng Word.

## Kế hoạch 2e, việc 6, vòng sửa 1: kiểm mẫu ngoài khóa cơ sở, dòng phí, giới hạn phần tử, bộ điền mẫu chặt hơn (2026-12-01)

**Đã làm (theo rà soát của 81c1615, không có lỗi nghiêm trọng, hai lỗi quan trọng, các lỗi nhỏ; và rà soát lại của fe103a8):**
- I1: báo xong mẫu hợp đồng chạy hai bước. Bước kiểm không giao dịch, không giữ khóa: `stat`, rồi trong `FillPermits` đọc tệp và `ContractTemplateCheck`; không hợp lệ thì xóa tệp, 422, bản ghi còn `PENDING`. Bước gắn là một giao dịch ngắn: `PropertyLock` → khóa dòng tệp → còn `PENDING` không → `stat` lại → xóa bản ghi mẫu cũ → gắn; tệp của mẫu cũ chỉ xóa trên kho sau khi giao dịch xác nhận. Loại tệp khác giữ nguyên một giao dịch (nay qua `TransactionTemplate`).
- I2: test mọi nhánh của dòng phí (một giá `đồng/kWh`, `đồng/m³`, đầu người, cố định `× 2`, ghi đè chưa tới ngày hiệu lực, khoản đã ngừng, bậc thang chưa có giá, hợp đồng bắt đầu sau hôm nay).
- R12: giới hạn phần tử của `DocxTemplate` hạ từ 200.000 xuống 100.000; các test tuyến tính dùng 90.000 `w:t` (hoặc 45.000 kèm `w:tab`); thêm test sát giới hạn (100.000 nhận, 100.001 từ chối).
- `DocxTemplate` (rà soát lại fe103a8): phần chỉ được quét khi loại nội dung là XML thật (`application/xml`, `text/xml`, `+xml`), không còn từ chối nhầm phông nhúng, `printerSettings`, bảng tính nhúng của biểu đồ; mục thư mục có dữ liệu hay khai là phần văn bản: `UNSAFE_ENTRY_NAME`; `HYPERLINK` kiểm mọi đối số không phải công tắc (bỏ đối số của `\o`, `\t`, `\l`, `\m`; chữ trong ngoặc kép không là công tắc), mã trường sau `separate` được nối và kiểm lại ở `end`; `w:delInstrText` là mã trường; `detail()` làm sạch và cắt 64 ký tự ngay ở nguồn; lỗi gõ `{{ten}` và `{ten}}` là sai dạng.
- Nhỏ: ngày lấy giá phí không sau ngày kết thúc của hợp đồng (m1); câu lịch "hạn đóng vào ngày cuối mỗi tháng", "vào ngày cuối của tháng kế tiếp" (m3); sinh tệp khi tệp mẫu mất thì tìm lại mẫu hiện hành một lần (m4); `stored_file_contract_template_uq` thành 409 `CONCURRENT_UPDATE` (m6); tài liệu nói đúng: lỗi kho tệp vẫn có thể 5xx (m7); câu 409 khi sinh không lặp và nói "nhờ quản trị tải mẫu mới ở màn Cài đặt", không có đường dẫn API, chép lại tối đa 10 mục mỗi mục 80 ký tự đã làm sạch (m8); tên tệp từ chối ký tự C1 và định dạng ẩn (m10); thêm test m11; câu cho thẻ Developer, trường không tên (Accept All Changes), ảnh SVG; danh sách từ chối nhầm đã biết ở màn Cài đặt.

**Kiểm:** test viết trước. Đỏ: biên dịch hỏng (`FillPermits.queueLength`, `ContractTemplateCheck.clean`, `FileService.templateConflict`, `Constraints.CONTRACT_TEMPLATE_CURRENT`, `DocxTemplate.hyperlinkTargets`, `DocxTemplateException.MAX_DETAIL_LENGTH`). Có khung tối thiểu: `ContractDocumentApiTest` 27 test, 4 hỏng 1 lỗi (kiểm mẫu không qua `FillPermits`, khóa không được nhả khi kiểm, ngày lấy giá của hợp đồng đã hết hạn, câu 409, tên tệp có ký tự định dạng ẩn); `ContractTemplateCheckTest` 5 hỏng; `ContractTemplateFieldsTest` 1; `FileServiceTemplateConflictTest` 1; `DocxTemplateTest` 1 (giới hạn 100.000). Chạy `DocxTemplateTest` trên `DocxTemplate` của fe103a8: 8 hỏng, 1 lỗi (phông nhúng `INVALID_XML`, biểu đồ, thư mục, `HYPERLINK`, mã sau `separate`, `delInstrText`, `detail()`, lỗi gõ, giới hạn). Xanh: `./mvnw -B -pl services/leasing-service -am clean verify`: libs/events 14, libs/common 139, leasing-service 782 (758 + 24: `ContractDocumentApiTest` 17 lên 27, `ContractTemplateCheckTest` 10 lên 14, `DocxTemplateTest` 53 lên 61, `FileServiceTemplateConflictTest` 2 mới).

**Quyết định kỹ thuật (mặc định của nhóm xây, chờ chủ dự án duyệt):** bước kiểm của tải mẫu dùng chung chỗ với sinh tệp (`FillPermits`); tệp cũ xóa trên kho sau khi xác nhận (lỗi kho để lại tệp mồ côi, có `WARN`); lỗi gõ ngoặc là sai dạng.

**Câu hỏi cho chủ dự án (chưa quyết):** (1) hợp đồng nhập in giá thuê tại ngày bắt đầu hay giá đang áp dụng; (2) dòng phí theo đầu người chỉ in đơn giá, không in số người; (3) mỗi lần sinh tệp dùng mẫu hiện hành của cơ sở, kể cả cho hợp đồng ký theo mẫu cũ.

**Còn treo:** chưa mở tệp sinh ra bằng Word; chưa đo lại heap với giới hạn 100.000 (ước khoảng một nửa của 128 MB).

## Kế hoạch 2e, việc 7: `smoke.sh` qua nhập hợp đồng, sửa và hủy số dư mở đầu, mẫu và sinh tệp hợp đồng; tài liệu tổng (2026-12-01)

**Đã làm:**
- `infra/smoke.sh` bước 29 đến 32 trên phòng `P.201` của cơ sở thứ hai (bước 12, 13; mới mỗi lần chạy, chưa có kỳ nào, phòng không đồng hồ):
  - 29: khách `Trần Thị Ánh Nguyệt` có điện thoại (R3), một phí dịch vụ cố định cho cơ sở; nhập hợp đồng bắt đầu ngày 1 tháng trước, giá 6.000.000, lịch mặc định, mốc cuối tháng này, cọc 6.000.000, nợ 1.500.000 là tiền điện nước (R8: không phải tiền thuê). Nhân viên 403, quản trị 201; hợp đồng `ACTIVE`, `imported`, phiên bản 0; số dư phiên bản 0, đủ số, diễn giải nguyên dấu; con trỏ phí mặc định là tháng trước. Đúng hai tin: `ContractUpserted` phiên bản 0 `ACTIVE`, `OpeningBalanceUpserted` `aggregateVersion` 0 với mã hợp đồng, cọc, nợ, mốc, `ACTIVE`, tên khách nguyên dấu.
  - 30: sửa nợ thành 2.000.000: 200, số dư phiên bản 1, hợp đồng giữ phiên bản 0; đúng một tin `aggregateVersion` 1. Gửi lại y hệt: 200, phiên bản giữ 1, không tin nào.
  - 31: mẫu có `{{truong_khong_co}}`: 422 `TEMPLATE_INVALID`, `UNKNOWN_FIELD`. Mẫu thử (17 trong 23 trường, tên tệp `Mẫu hợp đồng thử.docx`): 200; `GET` mẫu đúng tệp, tên nguyên dấu. Sinh tệp với `Accept` mặc định: 200, kiểu DOCX, `Cache-Control: no-store`, `filename*=UTF-8''hop-dong-P.201-<ngày bắt đầu>.docx`; `unzip -t` qua; `word/document.xml` có tên khách có dấu, "Giá thuê: 6.000.000 đồng (Sáu triệu đồng)", câu lịch đóng tiền, dòng phí, tên chủ nhà, không còn `{{`.
  - 32: hủy: 200, hợp đồng và số dư `CANCELLED`, số dư phiên bản 2; đúng hai tin (`ContractUpserted` `CANCELLED` phiên bản 1, số dư `aggregateVersion` 2 `CANCELLED`); sinh tệp cho hợp đồng đã hủy 409 `CONTRACT_CANCELLED`; nhập lại cùng phòng: 201, số dư phiên bản 0, hai tin.
- Tệp DOCX của mẫu thử dựng tại chỗ bằng hàm `zip_deflate` của kịch bản: dữ liệu nén và CRC-32 lấy từ `gzip -n`, đầu mục zip viết bằng `printf`. Không có tệp nhị phân trong kho.
- Hàm `put_upload` (PUT lên kho với mọi tiêu đề của vé trừ `content-length`) tách từ bước 15 và dùng lại ở bước 31. Kiểm phong bì từng tin bằng `envelopes_of`/`expect_envelope`. Biến `BMY_SMOKE_SAVE_DIR` (tùy chọn) giữ lại mẫu thử và tệp sinh ra.
- Tài liệu: `leasing-service.md` (đoạn đầu, bảng cấu trúc mã thêm các lớp còn thiếu, thứ tự khóa của 2e trong thứ tự đầy đủ, dòng thứ tự khóa của hủy thêm dòng kỳ `OPEN`, giới hạn 100.000 phần tử ở "Hạn của mẫu", số test từng lớp đếm lại, đoạn `smoke.sh`), `nghiep-vu/02` (kiểm thử đã có, ghi chú R8 ở điểm 3, điểm còn mở sau 2e), `ha-tang.md`, `ci.md`, `README.md`, `CLAUDE.md`, mục "Kế hoạch 2e, còn treo" dưới đây.

**Cách chạy và kiểm:**
- `./mvnw -B clean verify` toàn kho, xanh: `libs/events` 14, `libs/common` 139, property-service 91, leasing-service 782, gateway 37. Property-service và gateway dựng lại lần đầu từ khi `FileStorage.read` được thêm vào `libs/common`: vẫn biên dịch và xanh.
- Cụm riêng `-p bmy2e` dựng mới (`up -d --build --wait`), `smoke.sh` in `OK` hai lần liên tiếp (mỗi lần khoảng 2 phút 16 giây), ngày chạy 01/12/2026 (trường hợp đầu tháng: hợp đồng P.102 và ngày ra cùng ngày 1, hợp đồng nhập bắt đầu 01/11), rồi `down -v`. Lần thứ hai đặt `BMY_SMOKE_SAVE_DIR` để giữ mẫu thử và tệp sinh ra trong thư mục làm việc không đưa vào kho.
- Cố ý làm hỏng bốn chỗ (mỗi lần một bản sao tạm của kịch bản, chạy trên cùng cụm):
  - bước 29 đòi `aggregateVersion` 1 cho tin nhập: bước 29 đỏ, in phong bì thật (phiên bản 0);
  - bước 31 đòi tên khách không dấu "Tran Thi Anh Nguyet": bước 31 đỏ, in `word/document.xml`;
  - bỏ lần tải mẫu thử: bước 31 đỏ (xem mẫu của cơ sở: 404 `TEMPLATE_NOT_FOUND`, vì mẫu có trường lạ đã bị từ chối);
  - bước 32 đòi số dư phiên bản 1 sau khi hủy: bước 32 đỏ.

**Quyết định (khác brief):**
1. **Dựng DOCX bằng `gzip`, không bằng `zip` hay `python3`.** Git Bash trên máy phát triển không có `zip`, và `python3` ở đó là lối tắt tới Microsoft Store (không chạy). Brief cho phép dùng tệp mẫu có sẵn trong `infra/` khi thiếu `zip`; người điều phối cấm đưa tệp nhị phân vào kho. `gzip` có trong Git Bash và trên `ubuntu-latest`, nên kịch bản chỉ có một đường dựng, chạy giống nhau ở hai nơi. Thiếu `gzip` hay `unzip` thì kịch bản dừng ngay từ đầu, nêu tên công cụ.
2. **Dùng cơ sở thứ hai và phòng `P.201`** thay vì một cơ sở mới: cơ sở này mới mỗi lần chạy, chưa có kỳ nào và không có đồng hồ, nên R4 không chạm và sửa, hủy luôn trước mọi bản tính.
3. **Thêm vài phép kiểm ngoài brief:** sinh tệp cho hợp đồng đã hủy 409 `CONTRACT_CANCELLED`; nhập lại phát lại đúng hai tin phiên bản 0.

**Còn treo:** chưa có lần CI nào chạy bước 29 đến 32 (`unzip` trên `ubuntu-latest` theo danh sách gói của ảnh, chưa thấy tận mắt); **chưa ai mở tệp sinh ra bằng Word**.

## Kế hoạch 2e, đợt sửa sau rà soát toàn nhánh (2026-12-03)

Lượt rà soát toàn nhánh (gốc `da57d72`, đầu `4502b4f`): không có điểm nghiêm trọng; năm điểm quan trọng I1 đến I5 và một loạt điểm rẻ. Một commit sửa, test viết trước (đỏ ghi ở báo cáo của đợt sửa trong thư mục làm việc của người điều phối).

**Đã làm:**
1. **I1 / phán quyết R13, giới hạn số chỗ điền và chữ điền vào.** Người rà soát dựng một mẫu 13 KB nén có 290.000 lần `{{cac_khoan_phi}}` trong một `w:t` (`word/document.xml` 4,93 MB, 2 phần tử chính): qua được `inspect`, rồi `fill` với giá trị năm dòng hết bộ nhớ ở `-Xmx384m` (100.000 lần cần khoảng 362 MB). `DocxTemplate` nay đếm mọi lần xuất hiện (điền được, không điền được, sai dạng) khi dựng đoạn, chung cho thân, đầu trang, chân trang; lần thứ 2.001: `TOO_LARGE`, chi tiết `2000`, ngay ở `inspect` (mẫu của người rà soát bị từ chối trong 20 đến 45 ms). `fill` cộng độ dài giá trị theo mọi lần xuất hiện (xuống dòng, tab tính 32) và từ chối quá 2.000.000 (`TOO_LARGE`, chi tiết `2000000`) trước khi sửa cây. Test heap thật: `acceptedWorstCasesFitInASmallHeap` chạy `DocxTemplateHeapProbe` trong một JVM con (`ProcessBuilder`, `java.home`, đường dẫn lớp của test) với `-Xmx96m` và đòi mã thoát 0; đo trên máy phát triển, cả bộ ca chạy xong ở 48 MB, hết bộ nhớ ở 40 MB. `FillPermits.call(what, work)`: `Error` ném ra trong `work` thì trả chỗ, log `ERROR` "Lỗi nghiêm trọng {lớp} khi {what}" (chỉ mã), 503 `DOCUMENT_RESOURCES_EXHAUSTED`; `ContractDocumentService` (xem mẫu, sinh tệp) và `FileService` (kiểm mẫu) truyền mô tả có mã. Câu hướng dẫn của `TOO_LARGE` có câu riêng cho 2.000 chỗ điền và cho 2.000.000 chữ; lúc sinh tệp, lỗi `DocxTemplateException` mà kiểm lại vẫn qua thì `reason` là lý do của chính lỗi đó (không còn `FILL_FAILED`).
2. **I3, tệp sinh ra còn `{{…}}`.** (a) `isSearched` chuẩn hóa loại nội dung như `isXmlPart`: đầu trang khai `…header+xml; charset=utf-8` được tìm và điền. (b) Lượt đọc luồng soát chữ của mọi phần XML không được tìm (chú thích, nhận xét, khối dựng sẵn, thuộc tính tài liệu...), chữ `m:t` của công thức, mã trường (`w:instrText`, `w:delInstrText`, `w:fldSimple@w:instr`, sau danh sách cho phép) và `w:t` ngoài mọi `w:p`: có dạng chỗ điền thì `UNFILLABLE_PLACEHOLDER` (chi tiết: tên phần, hay `oMath`, `instrText`, `t`), ngay lúc tải lên. Chữ soát theo khúc 8.192 ký tự cộng 256 ký tự cuối của khúc trước, xóa ở ranh giới `w:p`. (c) Quan hệ `header`, `footer`, `footnotes`, `endnotes`, `comments` trong tệp phải trỏ tới phần XML có trong tệp, không thì `NOT_DOCUMENT` (chi tiết: đích). Câu hướng dẫn: "Mẫu có chỗ điền nằm trong <chú thích cuối trang (footnote) / nhận xét / công thức / mã trường / chữ ngoài đoạn văn / phần …>, nơi hệ thống không điền; chỗ điền chỉ đặt được trong thân văn bản, đầu trang, chân trang, ô bảng, hộp chữ."
3. **Điểm rẻ:** `HYPERLINK` `\m` không có đối số, chữ không trong ngoặc bắt đầu bằng `\\` là đích; "200.000" cũ trong `DocxTemplateException` thành 100.000 kèm các giới hạn mới; `HandoverService.update` nạp biên bản bằng `findForUpdate` (sau đó không khóa gì thêm, không ai gọi nó khi đang giữ khóa hợp đồng); kho lỗi khi đọc mẫu thành 503 `STORAGE_UNAVAILABLE` (xem mẫu, sinh tệp, kiểm mẫu; không có mã sẵn cho lỗi kho ở `FileService`, nên thêm mã mới); ngày lấy đơn giá phí lùi cả về `moveOutDate` và `endedOn`; `smoke.sh` bước 29 chờ đúng một `property.unit.upserted.v1` của bước 28 (có hạn chờ) thay cho `sleep 3; drain_queue`, bước 30 "không tin nào" chờ 8 giây và ghi rõ không chứng minh được gì, phiên bản hợp đồng đọc từ trường `version` mức ngoài cùng (bỏ khối `openingBalance`), ống `tail | head` thay bằng tệp tạm (SIGPIPE dưới `pipefail`).
4. **I2:** chỉ tài liệu (`nghiep-vu/02`, `man-hinh/17`) và câu hỏi cho chủ dự án. **I4, I5:** tài liệu theo sổ theo dõi; test khẳng định heap; test sửa, hủy số dư mở đầu sau kỳ bỏ qua hợp đồng `NOTHING_TO_CHARGE`.

**Test mới hay đổi:** `DocxTemplateTest` 61 → 69 (giới hạn 2.000 chỗ điền, giới hạn chữ điền vào, chỗ điền ở phần không được tìm, chỗ điền ở công thức, mã trường, `w:t` ngoài đoạn, đầu trang loại có tham số, đích quan hệ phần chữ, `HYPERLINK` `\m` và UNC, "sau khi điền không phần nào còn `{{tên}}`"; `worstAcceptedCaseFitsInModestHeap` thay bằng `acceptedWorstCasesFitInASmallHeap`; hai test tuyến tính dùng tối đa 2.000 chỗ điền trong 90.000 `w:t`; `largeDeflatedPartIsWrittenCorrectly` 1.900 chỗ điền; giới hạn thời gian 3 s của hai phép từ chối sớm nới lên 20 s, đo 14 ms và 26 ms); `ContractTemplateCheckTest` 14 → 16; `ContractDocumentApiTest` 27 → 31 (`OWNER_VIEWER`, `TENANT` 403; kho lỗi 503; chữ điền vào quá giới hạn 409 `TOO_LARGE`; chỗ điền trong chú thích 422); `ContractDocumentServiceTest` mới (3, kho giả); `FillPermitsTest` 3 → 4; `HandoverApiTest` 24 → 25 (giữ khóa dòng biên bản, lần sửa không đổi gì phải chờ); `OpeningBalanceApiTest` 28 → 29. Chờ chỗ trong test các lớp tệp 1 giây (`LeasingFilesTestBase`). leasing-service 782 → 802.

**Cách kiểm:** `./mvnw -B clean verify` toàn kho ngày 2026-12-03: xanh, libs/events 14, libs/common 139, property-service 91, leasing-service 802, gateway 37. Cụm dựng lại (`docker compose -p bmy2efix ... up -d --build --wait`), `infra/smoke.sh` chạy hai lần liền, cả hai in `OK` (2 phút 29 giây và 2 phút 24 giây), rồi `down -v`.

**Chỗ khác yêu cầu:** test heap dùng `-Xmx96m` (yêu cầu gợi ý 128m): đo được 48 MB là đủ, 96 MB chừa gấp đôi mà vẫn đủ nhỏ để bắt hồi quy cỡ của lỗi cũ (362 MB). Chỗ điền sai dạng trong phần không được tìm, và lỗi gõ thiếu một ngoặc, cũng tính là dạng chỗ điền (như ở thân). Mẫu có chỗ điền trong `word/main.xml` làm mồi (phần chính đặt sai chỗ) nay bị từ chối `UNFILLABLE_PLACEHOLDER` trước khi tới phép kiểm `NOT_DOCUMENT`; test của trường hợp đó đổi thân mồi thành chữ không có chỗ điền.

## Kế hoạch 2e, còn treo (2026-12-01)

Gom từ sổ theo dõi của người điều phối (phán quyết R1 đến R13, các lượt rà soát) và mục "Còn treo" của từng việc. Không mục nào được chủ dự án duyệt; chỉ ghi sự thật. Lượt rà soát lại chung của vòng sửa việc 5 và 6 (commit `4d4b33b`) đã xong: mọi điểm quan trọng đã xử lý, không có điểm nghiêm trọng hay quan trọng mới; việc 5 và 6 đóng. Lượt rà soát toàn nhánh (gốc `da57d72`, đầu `4502b4f`): không có điểm nghiêm trọng, năm điểm quan trọng I1 đến I5, "sẵn sàng sau một đợt sửa"; đợt sửa đó ở mục "Kế hoạch 2e, đợt sửa sau rà soát toàn nhánh" ngay trên. Mục này đã cập nhật sau đợt sửa (2026-12-03).

### Cần chủ dự án xác nhận trước: R8 sửa ví dụ đã duyệt của Q-31
- **R8:** ví dụ của Q-31 mà chủ dự án đã duyệt, "khách trả đến 15/09: nhập mốc 31/08 + nợ 3.000.000", **thu tiền thuê hai lần**: hệ thống thu tiền thuê từ mốc + 1, nên kỳ 9 thu cả tháng 9 (6.000.000) trong khi nợ mở đầu đã có 3.000.000 của nửa sau tháng 9; khách bị đòi 9.000.000.
- Cách hệ thống làm theo R8: mốc là **ngày cuối của tháng tiền thuê đang trả dở** (30/09), nợ mở đầu chỉ là **phần chưa trả của tháng đó** (3.000.000 cho 16–30/09); chưa trả tháng nào thì mốc là ngày liền trước ngày bắt đầu và không ghi tiền thuê vào nợ. Thông báo lỗi của `RENT_PAID_THROUGH_NOT_MONTH_END`, bản thiết kế 8.1b, `nghiep-vu/02`, `man-hinh/17` và `leasing-service.md` đã theo cách này, ghi là chờ chủ dự án xác nhận.
- **Tài liệu quyết định (`docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md`) vẫn mang ví dụ cũ**, chưa sửa vì là chỗ chủ dự án đã duyệt. Cần chủ dự án xác nhận để sửa nó.

### Phán quyết của người điều phối (mặc định của nhóm xây, chủ dự án chưa duyệt)
- **R1:** phiên bản số dư mở đầu bắt đầu từ 0 (`@Version` thường như hợp đồng): nhập 0, sửa đầu 1, hủy sau đó 2; bên nhận phải coi 0 là phiên bản đầu hợp lệ.
- **R2:** mốc tiền thuê đã trả không sau ngày kết thúc khi hợp đồng có ngày kết thúc (400 `RENT_PAID_THROUGH_AFTER_END`); hợp đồng không thời hạn không có cận trên.
- **R3:** nhập đòi khách có điện thoại hoặc email như kích hoạt (409 `CONTRACT_INCOMPLETE`, Q-52).
- **R4:** ngày đọc chỉ số mở đầu không sau ngày đọc của kỳ `OPEN` sớm nhất mà hợp đồng phải đọc (400 `OPENING_READING_AFTER_PERIOD`).
- **R5:** `feesChargedThrough` gửi lên không trước giá trị mặc định (không thu lùi phí; 400 `FEES_CHARGED_THROUGH_TOO_EARLY`), không sau tháng hiện tại.
- **R6:** sửa chỉ số mở đầu qua `PUT .../move-in-readings` của hợp đồng nhập: chỉ quản trị, không để đồng hồ đang dùng nào thiếu chỉ số, theo R4.
- **R7:** mốc tiền thuê bằng đúng ngày kết thúc vẫn hợp lệ dù ngày đó giữa tháng tiền thuê.
- **R8:** xem mục trên.
- **R9:** hủy hợp đồng nhập khóa các biên bản của hợp đồng trước dòng hợp đồng; khóa biên bản khóa dòng hợp đồng với mọi biên bản và từ chối hợp đồng `CANCELLED`.
- **R10:** hủy hợp đồng nhập khóa các dòng kỳ `OPEN` của cơ sở sau khóa cơ sở và từ chối khi hợp đồng còn khoản phát sinh (409 `IMPORT_HAS_CHARGES`; người vận hành xóa khoản trước); lần đọc kỳ của hợp đồng đã hủy được giữ.
- **R11:** mẫu có quan hệ `attachedTemplate` ra ngoài bị từ chối (`EXTERNAL_RELATIONSHIP`), lời nhắn chỉ cách gỡ trong Word; tự bỏ quan hệ thay vì từ chối là việc chủ dự án quyết.
- **R12:** bộ điền mẫu nhận tối đa 100.000 phần tử XML trong thân, đầu trang, chân trang (hạ từ 200.000 để hai lượt điền cùng lúc vừa heap 384 MB); bước kiểm khi tải mẫu lên đi qua `FillPermits`.
- **R13** (rà soát toàn nhánh, I1): bộ điền mẫu nhận tối đa 2.000 chỗ điền (mọi lần xuất hiện, kể cả chỗ không điền được và chỗ sai dạng) trong thân, đầu trang, chân trang cộng lại; quá thì `TOO_LARGE` ngay khi soát, nên bị từ chối lúc tải lên. Lý do: một mẫu 13 KB với 290.000 lần `{{cac_khoan_phi}}` trong một `w:t` qua được bước soát và làm lượt điền hết bộ nhớ ở `-Xmx384m`. Kèm theo (đợt sửa, không phải phán quyết riêng): giới hạn chữ điền vào 2.000.000 đơn vị (xuống dòng, tab tính 32) lúc điền.

### Câu hỏi cho chủ dự án
- **Nhập sau khi kỳ hiện tại của cơ sở đã chốt** (rà soát toàn nhánh, I2; giới hạn đã biết, chỉ ghi tài liệu, không sửa mã): tháng tiền thuê đầu tiên sau mốc thuộc một kỳ đã chốt, nên bị thu trễ một kỳ cùng tháng sau (lịch mặc định: kỳ 9 chốt 26/09, nhập 28/09 đã trả đến 30/09: tiền thuê tháng 10 lên hóa đơn kỳ 10, hạn 05/11, thay vì hạn 05/10); điện nước từ chỉ số mở đầu cũ hơn kỳ đã chốt dồn hai tháng vào một kỳ, giá bậc thang sai. Chọn: (a) cảnh báo trên màn Nhập hợp đồng, (b) chặn nhập tới khi mở kỳ sau, hay (c) chấp nhận như hiện nay. Đã ghi ở `nghiep-vu/02` (quy tắc, ngoại lệ, điểm còn mở) và `man-hinh/17` ("Nhập trước khi chốt kỳ").
- `feesChargedThrough` không được sau tháng hiện tại (R5): khách đã trả phí trước nhiều tháng (ví dụ trả cả năm) không nhập được con trỏ phí xa hơn tháng này; giữ trần hay cho nhập xa hơn.
- Tệp hợp đồng của hợp đồng nhập (và mọi hợp đồng có giai đoạn giá sau) in giá thuê tại ngày bắt đầu hay giá đang áp dụng. Hiện in giá tại ngày bắt đầu.
- Dòng phí theo đầu người (`PER_HEAD`) trong tệp hợp đồng chỉ in đơn giá, không in số người.
- Mỗi lần sinh tệp dùng mẫu hiện hành của cơ sở, kể cả cho hợp đồng đã ký theo mẫu cũ.
- Mẫu có `attachedTemplate`: từ chối (hiện tại, R11) hay tự bỏ quan hệ đó rồi nhận.
- Cách đọc số tiền bằng chữ: "linh" (không "lẻ"), "nghìn" (không "ngàn"), "tư" sau hàng chục từ 2.
- Danh sách 23 trường của mẫu là đề xuất của nhóm xây; chốt lại khi chủ dự án gửi mẫu hợp đồng thật.
- Mặc định của `feesChargedThrough`: tháng liền trước kỳ `OPEN` sớm nhất; không có kỳ mở mà có kỳ đã chốt thì tháng của kỳ mới nhất; chưa có kỳ nào thì tháng liền trước tháng hiện tại. Hai trường hợp biên: cơ sở còn một kỳ mở đã cũ thì kỳ đó thu phí từ tháng của nó trở đi; cơ sở chưa có kỳ nào mà kỳ đầu được mở tay cho tháng hiện tại thì theo mặc định tháng đó không thu phí (phải nhập tay tháng sớm hơn).
- Biên bản nhận phòng bổ sung không nhận chỉ số (chỉ số mở đầu sửa qua đường nhận phòng của hợp đồng, R6).
- Gợi ý hoàn ở quyết toán cho các ngày đã trả ngoài hệ thống (không có dòng tiền thuê đã lưu) tính theo giá hợp đồng tại đầu tháng tiền thuê chứa chúng, chia theo số ngày của tháng tiền thuê.

### Kiểm mẫu từ chối nhầm (biết trước, đã ghi ở `leasing-service.md` và `man-hinh/11-settings.md`)
- Số trang đặt trong hộp chữ (Word lưu trong `mc:AlternateContent`).
- Trường `IF`, và mọi trường ngoài danh sách cho phép.
- Công thức có trường lồng (`= { NUMPAGES } - 1`).
- Biểu đồ Word và đối tượng nhúng (quan hệ `package`).
- Ảnh SVG có `DOCTYPE`.
- Tài liệu có mẫu đính kèm ngoài (`attachedTemplate`, R11).
- Quy tắc lỗi gõ: `{{ten}` hay `{ten}}` ở bất kỳ đâu trong chữ thường cũng chặn mẫu.
- Từ đợt sửa sau rà soát toàn nhánh (cố ý, để không bao giờ ra hợp đồng còn `{{…}}`): dạng chỗ điền ở chú thích cuối trang, cuối tài liệu, nhận xét, khối dựng sẵn, thuộc tính tài liệu (tiêu đề...), công thức, mã trường (`QUOTE "{{…}}"`) chặn mẫu; chữ có dạng cặp ngoặc kép-kép trong các phần đó (ví dụ ký hiệu tập hợp `{{1}, {2}}`, dữ liệu `customXml`) cũng chặn mẫu dù người soạn không định đặt chỗ điền. Quan hệ tới đầu trang, chân trang, chú thích, nhận xét trỏ tới phần không có hay không phải XML: `NOT_DOCUMENT` (Word không lưu như vậy).

### Đã sửa ở đợt sửa sau rà soát toàn nhánh (2026-12-03)
- I1 / R13: giới hạn 2.000 chỗ điền, giới hạn chữ điền vào, test heap bằng JVM con `-Xmx96m` (đo: chạy xong ở 48 MB, hết bộ nhớ ở 40 MB), `Error` trong `FillPermits` thành 503 `DOCUMENT_RESOURCES_EXHAUSTED` (log `ERROR` chỉ có mã), câu hướng dẫn cho `TOO_LARGE`.
- I3: loại nội dung có tham số của đầu trang, chân trang; dạng chỗ điền ở phần không được tìm, công thức, mã trường, `w:t` ngoài đoạn bị từ chối lúc tải lên; quan hệ tới phần chữ phải trỏ tới phần XML có trong tệp; test "sau khi điền không phần nào còn `{{tên}}`".
- I2: chỉ tài liệu và câu hỏi cho chủ dự án (mục trên).
- I4: mục này và các chỗ lệch trong `leasing-service.md`, `README.md`, `man-hinh/16`, `nghiep-vu/02`, `CLAUDE.md`.
- I5: test heap khẳng định giới hạn (thay bản chỉ in số đo); test sửa, hủy số dư mở đầu sau một kỳ đã chốt bỏ qua hợp đồng vì không có gì để thu, kỳ sau thu từ mốc đã sửa đúng một lần.
- Ứng viên rẻ: `HandoverService.update` nạp biên bản bằng `findForUpdate` (test giữ khóa tất định); `HYPERLINK` `\m` không có đối số, đường dẫn mạng `\\srv\...` không trong ngoặc là đích; chữ "200.000" cũ trong `DocxTemplateException`; kho lỗi khi đọc mẫu (xem mẫu, sinh tệp, kiểm mẫu) thành 503 `STORAGE_UNAVAILABLE`; ngày lấy đơn giá phí lùi cả về ngày trả phòng và `endedOn`; `OWNER_VIEWER`, `TENANT` 403 ở sinh tệp; chờ chỗ 1 giây trong test các lớp tệp; nới giới hạn thời gian 3 giây; `smoke.sh` bước 29 chờ đúng tin thay cho `sleep 3`, bước 30 chờ 8 giây, phiên bản hợp đồng đọc đúng trường, bỏ ống `tail | head`.

### Ứng viên sửa (FIX-CANDIDATE) và minor để lại
- **Test giữ khóa** có thể kiểm việc chờ qua `pg_stat_activity` (`wait_event_type = 'Lock'`) thay cho "chưa xong sau 1,5 giây"; chưa làm.
- **Hủy hợp đồng nhập:** chưa có test tất định cho nhánh "danh sách biên bản đọc lại khác" (409 `CONCURRENT_UPDATE` khi biên bản mới chen vào giữa hai lần đọc); khó dựng tất định mà không thêm móc vào mã.
- **`completeTemplate`:** chưa có phép kiểm (hay `afterCommit`) bảo đảm bước kiểm chạy ngoài mọi giao dịch; hiện chỉ đúng vì bộ điều khiển không mở giao dịch.
- **Việc 3:** gợi ý hoàn cho quãng trả ngoài hệ thống dùng ranh giới tháng của lịch hiện tại; `SUPPLEMENTARY_NOTE_REQUIRED` kiểm trước `HANDOVER_EXISTS`; `MutableTestClock.withZone` trả bản chụp đứng yên.
- **Việc 4:** các test đua là xác suất, mỗi lần chạy một vòng; xóa tệp trên kho nằm trong giao dịch database (như các đường sẵn có).
- **Cơ sở dữ liệu:** khóa ngoại `opening_balance` → `contract` không có `on delete cascade`, nên phải dọn `opening_balance` trước `contract`. `PeriodTestData.cleanUp`, `OpeningBalanceEventsTest`, `RepublishConsistencyTest` làm đúng; các lớp test cũ tự xóa `contract` (`ActivationApiTest`, `ContractDraftApiTest`, `ContractChangeApiTest`, `OccupancyApiTest`, `RepublishApiTest`...) không dọn `opening_balance`; bộ test hiện vẫn xanh, nhưng các lớp đó sẽ hỏng ở bước dọn nếu một hợp đồng nhập còn sót lại từ lớp chạy trước (chưa sửa); hai ràng buộc kiểm của biên bản bổ sung và `stored_file_template_owner_ck` chưa đăng ký trong `exception.Constraints` (vi phạm ra 500 thay vì mã ổn định; chỉ xảy ra khi mã sai, không do người dùng).
- **Dữ liệu cá nhân:** `debtDescription` là chữ tự do, có thể chứa dữ liệu cá nhân; nó đi trong `OpeningBalanceUpserted` sang Tài chính và nằm trong `outbox_event`.
- **Việc 6:** `GET .../contract-template` đọc lại và phân tích tệp mỗi lần xem, trong `FillPermits` (nên lưu danh sách trường lúc báo xong); tệp mẫu cũ xóa trên kho sau khi xác nhận, lỗi kho để lại tệp mồ côi (có `WARN`); tìm lại mẫu khi tệp mẫu vừa bị thay (m4) không có test tất định; chưa có mẫu phụ lục gia hạn (màn Chi tiết hợp đồng còn nút "phụ lục gia hạn từ mẫu"); chưa đo heap nền của dịch vụ khi có tải (bộ điền đã đo riêng: ≤ 48 MB mỗi lượt).
- **Hủy hợp đồng nhập:** lần đọc kỳ đã nhập cho hợp đồng ở kỳ đang mở được giữ, thành "của khách trước" với hợp đồng sau (phải nhập lại).
- **Từ lượt rà soát lại đợt sửa cuối (commit `ef87513`, không có lỗi nghiêm trọng hay quan trọng):**
  - `FillPermits` bắt mọi `Error` (cả `LinkageError`, `AssertionError`) và báo là "cạn tài nguyên", log chỉ có tên lớp nên một `StackOverflowError` hay lỗi nạp lớp trong bộ điền không chẩn đoán được từ log. Nên chỉ bắt `VirtualMachineError` và đưa ngoại lệ vào log. Kế hoạch triển khai cần quyết `-XX:+ExitOnOutOfMemoryError` kèm chính sách khởi động lại: sau một lần cạn bộ nhớ thật, luồng khác có thể đã hỏng.
  - Chỗ điền vẫn có thể còn nguyên văn trong tệp sinh ra, mẫu không bị từ chối, khi nó nằm ở: chữ DrawingML `a:t` trong thân văn bản; thuộc tính (`v:textpath@string` của WordArt cũ, `w:lvlText@w:val` của nhãn đánh số, `w:default@w:val` của trường biểu mẫu); chữ trần ngay dưới `w:p` hoặc `w:r`; phần glossary có tên không phải XML. Không ảnh hưởng an toàn, chỉ là hợp đồng in ra `{{…}}`.
  - Test bộ nhớ bằng JVM con đọc hết đầu ra trước khi chờ có hạn, nên nếu JVM con treo thì hạn 5 phút không có tác dụng (chỉ còn hạn 30 phút của CI). Test này chưa từng chạy trên CI Linux.
  - `propertyLockAndFileRowAreNotHeldDuringValidation` phải xong các phép kiểm khóa trong 1 giây chờ lượt; máy CI chậm thì đỏ (không qua giả). Nới thời gian chờ chung lên 3 giây là đủ.
  - Kho tệp: xóa tệp sau khi từ chối mẫu mà lỗi thì 422 bị che bằng 500; `storage.stat` lúc báo xong chưa được ánh xạ; "tệp lớn hơn kích thước đã ghi" báo 503 tạm thời dù là lỗi vĩnh viễn; `S3Client` chưa đặt thời hạn gọi, kho treo thì một lượt điền bị giữ đến khi SDK tự bỏ.
  - Giới hạn 2.000.000 đơn vị chữ lúc điền phụ thuộc dữ liệu: một mẫu qua được lúc tải lên vẫn có thể bị từ chối với riêng một hợp đồng có danh sách phí rất dài lặp nhiều lần (ước lượng cần khoảng 740 lần lặp với 30 dòng phí; chưa đo).

### Cho kế hoạch 3 (Tài chính)
- Phiên bản 0 là phiên bản đầu hợp lệ của `OpeningBalanceUpserted` (R1).
- Sửa chỉ con trỏ phí phát `OpeningBalanceUpserted` phiên bản cao hơn với thân giống hệt bản trước: Tài chính không được ghi đảo rồi ghi lại khi số tiền không đổi.
- Sửa cọc của số dư mở đầu phát cả `ContractUpserted` (phiên bản hợp đồng tăng) với thân có thể giống hệt bản trước ở mọi trường Tài chính đọc; bên nhận không được coi đó là thay đổi số tiền.
- `OpeningBalanceUpserted` không mang ngày hiệu lực (ngày ghi sổ mở đầu); Tài chính phải tự chọn (ví dụ ngày bắt đầu dùng hệ thống, hay ngày nhận tin).
- `ContractUpserted` không mang cờ `imported`; Tài chính biết hợp đồng nhập qua việc có `OpeningBalanceUpserted` (và không có bản tính `FIRST`).
- Hợp đồng nhập có chuyển trạng thái `ACTIVE` → `CANCELLED` (hủy hợp đồng nhập), hợp đồng thường không bao giờ đi đường này; bên nhận phải chấp nhận.
- Từ kế hoạch 2d: "phát lại toàn bộ" của Tài chính phải phát lại `DepositSettled` cho mọi cọc đã xử lý.
- Bút toán mở sổ, hóa đơn "nợ mở sổ", ghi đảo khi sửa hay hủy (các dòng kiểm thử còn lại của `nghiep-vu/02`).

### Tệp hợp đồng sinh ra
- **Chưa ai mở một tệp sinh ra bằng Word** (hay LibreOffice, Word trên điện thoại). Các test và `smoke.sh` bước 31 chỉ kiểm cấu trúc zip và chữ trong `word/document.xml`. Việc 7 để lại một mẫu thử và một tệp sinh từ nó (dữ liệu thử, không có dữ liệu thật) trong thư mục làm việc không đưa vào kho, để chủ dự án mở thử; cần một lần thử với mẫu thật.

### Để lại có chủ ý (theo kế hoạch 2e)
- Phía Tài chính của số dư mở đầu: kế hoạch 3.
- Nhập hàng loạt từ tệp; tiến độ nhập của cơ sở (suy ra ở giao diện).
- Nhập hợp đồng đã hết hạn hoặc đã kết thúc.
- Lặp dòng bảng trong mẫu DOCX; chuyển PDF; lưu tệp đã sinh.
- Các điểm của "Kế hoạch 2d, còn treo" không thuộc phạm vi 2e.
