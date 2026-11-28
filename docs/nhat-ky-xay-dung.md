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
