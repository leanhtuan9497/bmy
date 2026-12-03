# BMY: hệ thống quản lý cho thuê lưu trú

Hệ thống tự xây để vận hành nhà cho thuê (apartment cho thuê dài hạn, villa cho thuê nguyên căn). Backend Java, các dịch vụ trao đổi sự kiện qua RabbitMQ; đi vào qua một gateway. Hiện có: thư viện chung, `property-service` (chủ nhà, cơ sở, phòng, đồ đạc), `leasing-service` (bản sao dữ liệu Tài sản, khách thuê và ảnh giấy tờ, cài đặt cơ sở và phí, hợp đồng nháp, hóa đơn đầu, kích hoạt chống chồng lịch, sửa hợp đồng đang chạy, tệp đính kèm, lịch phòng, phát lại, đồng hồ và lần đọc, mở kỳ và nhập chỉ số, khoản phát sinh, chốt kỳ với bản tính hằng tháng, tính lại và tóm tắt kỳ, báo trả phòng, biên bản bàn giao, quyết toán và kết thúc hợp đồng khi cọc đã xử lý xong; chưa có nhập dữ liệu cũ) và `gateway`.

## Phiên bản

Tra ngày 2026-11-28 trên Maven Central và start.spring.io. Chỉ dùng bản phát hành chính thức (không milestone, RC, snapshot).

| Thành phần | Bản | Lý do |
|---|---|---|
| Java | 25 | Chốt trong thiết kế. JDK dùng khi dựng: Temurin 25.0.5.1. |
| Maven | 3.9.16 (qua Maven Wrapper 3.3.4) | Bản 3.9.x mới nhất. Chạy bằng `./mvnw`, không cần cài Maven. |
| Spring Boot | 4.2.0 | Bản `release` mới nhất trên Maven Central và là bản mặc định của start.spring.io. Đã dựng và chạy test trên Java 25. |
| Spring Cloud | 2026.0.0 | start.spring.io ghép 2026.0.0 với Spring Boot `>=4.2.0-M1 and <4.3.0-M1`. BOM này khai báo `spring-boot.version` 4.2.0. Spring Cloud Gateway 5.1.0. |
| Testcontainers | 2.0.5 | Bản Spring Boot 4.2.0 quản lý (`testcontainers.version`), cũng là bản 2.x mới nhất. Tên artifact dạng `testcontainers-postgresql`, gói `org.testcontainers.postgresql`. |
| AWS SDK cho Java v2 | 2.59.11 (BOM `software.amazon.awssdk:bom`) | Tra ngày 2026-11-29 trên Maven Central (bản `release` mới nhất). Máy khách S3 của `FileStorage` trong `libs/common` (phụ thuộc `optional`); Spring Boot không quản lý. Máy khách HTTP đồng bộ mặc định là `apache5-client`; `netty-nio-client` bị loại. |
| WireMock | 3.13.2 (`org.wiremock:wiremock-standalone`) | Bản ổn định mới nhất; dòng 4.x vẫn là beta. Spring Boot không quản lý WireMock. Bản `standalone` đóng gói sẵn Jetty riêng nên không đụng Jetty 12 của Spring Boot. |

Ảnh container dùng trong kiểm thử: `postgres:18-alpine`, `rabbitmq:4.4-management-alpine`, `pgsty/minio` (cùng digest với Compose).

Ảnh trong Docker Compose:

| Ảnh | Dùng cho |
|---|---|
| `eclipse-temurin:25.0.5.1_2-jdk-alpine` / `-jre-alpine` | dựng / chạy các dịch vụ Java |
| `postgres:18-alpine`, `rabbitmq:4.4-management-alpine`, `quay.io/keycloak/keycloak:26.8.2` | hạ tầng |
| `pgsty/minio` (ghim theo digest của `RELEASE.2026-08-04T00-00-00Z`) | kho tệp S3 |
| `otel/opentelemetry-collector:0.166.0`, `grafana/tempo:2.10.10`, `prom/prometheus:v3.16.0`, `grafana/grafana:13.3.2` | theo dõi: bộ thu, dấu vết, số đo, giao diện |

## Yêu cầu máy

- Docker Desktop (hoặc Docker Engine) có Compose 2.20 trở lên. Đã chạy với Docker 29.8, Compose 5.5.
- Bộ nhớ: cả cụm hiện tại (hạ tầng, theo dõi, ba dịch vụ) có tổng giới hạn 5 GB (5 120 MiB); cấp cho Docker ít nhất 6 GB, máy nên có 16 GB. Khi đủ năm dịch vụ, tổng giới hạn khoảng 6,5 GB.
- JDK 25 để dựng và chạy test ngoài Docker (`JAVA_HOME` trỏ tới JDK 25). Không cần cài Maven.
- Bash, curl, coreutils (`od`, `date`, `head`, `tail`, `wc`), `gzip` và `unzip` để chạy `infra/smoke.sh` (trên Windows: Git Bash có sẵn tất cả; không cần `zip` hay `python3`). Đặt `BMY_SMOKE_SAVE_DIR=<thư mục>` thì bước 31 giữ lại mẫu thử và tệp hợp đồng sinh ra ở thư mục đó (để mở thử bằng Word); không đặt thì mọi tệp tạm bị xóa khi kịch bản kết thúc.

## Chạy toàn bộ

```bash
cp infra/.env.example infra/.env        # rồi thay mọi CHANGE_ME
docker compose -f infra/docker-compose.yml up -d --build --wait
bash infra/smoke.sh                      # in OK khi luồng chính chạy đúng, từ tạo chủ nhà đến kích hoạt hợp đồng, mở kỳ, chốt kỳ, sửa chỉ số kỳ đã chốt, rồi báo trả, biên bản trả phòng, chốt quyết toán và kết thúc hợp đồng, rồi nhập hợp đồng đang chạy, sửa số dư mở đầu, tải mẫu hợp đồng và sinh tệp hợp đồng, hủy và nhập lại (bước 32; dừng và bật lại leasing-service; cụm tên dự án khác: đặt BMY_COMPOSE; cần cổng MinIO 9000 và cổng quản trị RabbitMQ 15672 trên máy)
docker compose -f infra/docker-compose.yml down       # dừng, giữ dữ liệu
docker compose -f infra/docker-compose.yml down -v    # dừng và xóa dữ liệu
```

Lần dựng đầu tải Maven và thư viện vào bộ đệm của Docker, mất vài phút. Đổi mật khẩu trong `infra/.env` sau lần chạy đầu thì phải `down -v` (PostgreSQL và Keycloak chỉ đọc mật khẩu khi volume còn trống).

Chỉ chạy hạ tầng, rồi chạy dịch vụ từ IDE: xem `docs/dich-vu/ha-tang.md`, mục "Chỉ chạy hạ tầng".

## Chạy test

```bash
./mvnw -q verify                                         # toàn bộ; cần Docker cho Testcontainers
./mvnw -q -pl services/property-service -am verify       # một module
bash infra/smoke.sh                                      # từ đầu đến cuối, trên cụm đang chạy
```

Test tích hợp dùng PostgreSQL và RabbitMQ thật qua Testcontainers, không dùng H2. Test của gateway không cần Docker.

## Cổng

Mọi cổng chỉ mở trên `127.0.0.1`.

| Cổng | Thành phần | Ghi chú |
|---|---|---|
| 8080 | gateway | cổng vào duy nhất của API: `/api/<dịch vụ>/v1/...` |
| 8081 | Keycloak | realm `bmy`; bảng điều khiển tài khoản `KEYCLOAK_ADMIN` |
| 5432 | PostgreSQL | mỗi dịch vụ một database |
| 5672, 15672 | RabbitMQ | AMQP; giao diện quản trị |
| 9000, 9001 | MinIO | S3; giao diện |
| 3000 | Grafana | xem dấu vết (Tempo) và số đo (Prometheus), không cần đăng nhập |
| 3200 | Tempo | API tra dấu vết |
| 9090 | Prometheus | số đo |
| 4318 | bộ thu OpenTelemetry | OTLP qua HTTP, cho dịch vụ chạy từ IDE |

`property-service` (8101) và `leasing-service` (8102) không mở ra máy khi chạy trong Docker; gọi qua gateway.

## Lấy mã đăng nhập thử

Người dùng thử: `admin@bmy.test` (vai trò `ADMIN`) và `staff@bmy.test` (`STAFF`), mật khẩu là `BMY_ADMIN_PASSWORD`, `BMY_STAFF_PASSWORD` trong `infra/.env`.

```bash
set -a; . infra/.env; set +a
TOKEN=$(curl -s -X POST http://localhost:8081/realms/bmy/protocol/openid-connect/token \
  -d grant_type=password -d client_id=bmy-web \
  --data-urlencode "username=admin@bmy.test" --data-urlencode "password=$BMY_ADMIN_PASSWORD" \
  | sed 's/.*"access_token":"\([^"]*\)".*/\1/')
curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/property/v1/owners
```

Mã hết hạn sau 5 phút.

## Tài liệu

| Tài liệu | Nội dung |
|---|---|
| `CLAUDE.md` | tóm tắt dự án, quyết định đã chốt, quy ước |
| `docs/superpowers/specs/` | bản thiết kế (nguồn sự thật) |
| `docs/superpowers/plans/` | kế hoạch xây từng phần |
| `docs/dich-vu/` | tài liệu từng phần đã xây: `ha-tang.md` (Docker Compose, theo dõi, kiểm tra từ đầu đến cuối), `libs-events.md`, `libs-common.md`, `property-service.md`, `gateway.md`, `leasing-service.md` |
| `docs/nhat-ky-xay-dung.md` | nhật ký xây dựng: đã làm gì, quyết định, việc còn treo |
| `docs/research/`, `docs/architecture/`, `docs/ui-mockups/` | nghiên cứu, sơ đồ kiến trúc, giao diện phác |
