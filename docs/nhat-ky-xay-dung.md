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

**Còn treo:** Không.

## Task 3: Module sự kiện (2026-11-28)
**Đã làm:** `libs/events`: `EventEnvelope`, `EventJson`, `RoutingKeys`, bốn bản ghi sự kiện của property (`OwnerUpserted`, `PropertyUpserted`, `UnitUpserted`, `UnitItemsReplaced`), `EventJsonTest` (2 test). Tài liệu: `docs/dich-vu/libs-events.md`.
**Cách chạy và kiểm:** `./mvnw -pl libs/events test`, mong đợi 2 test đạt.
**Quyết định:**
- Spring Boot 4.2.0 dùng Jackson 3: `EventJson.mapper()` trả `tools.jackson.databind.ObjectMapper` (tạo bằng `JsonMapper.builder()`); phụ thuộc `tools.jackson.core:jackson-databind` do BOM quản lý. Jackson 3 có sẵn java.time và mặc định ghi `Instant` dạng ISO-8601; chỉ tắt `FAIL_ON_UNKNOWN_PROPERTIES`. Ngoại lệ là unchecked.
- Module không phụ thuộc Spring; chỉ `spring-boot-starter-test` (phạm vi test) để có JUnit, AssertJ và `mockito-core` cho `argLine` của surefire.
**Khác với kế hoạch:** Chỉ đổi gói import sang Jackson 3 (`tools.jackson.*`) trong test.
**Còn treo:** Không.
