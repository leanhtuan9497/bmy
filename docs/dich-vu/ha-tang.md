# Hạ tầng chạy trên máy

Docker Compose cho máy phát triển và CI. Không dùng cho máy chủ thật (realm và mật khẩu khác, do kế hoạch triển khai làm).

| Tệp | Có gì |
|---|---|
| `infra/docker-compose.infra.yml` | hạ tầng: PostgreSQL, RabbitMQ, Keycloak, MinIO và bộ theo dõi (bộ thu OpenTelemetry, Tempo, Prometheus, Grafana) |
| `infra/docker-compose.yml` | cả cụm: `include` tệp hạ tầng, thêm `property-service`, `leasing-service` và `gateway` |

Cả hai tệp cùng tên dự án `bmy`, nên dùng chung container và volume.

## Dịch vụ và cổng

Mọi cổng chỉ mở trên `127.0.0.1`, không mở ra mạng ngoài.

| Dịch vụ | Ảnh | Cổng trên máy | Giới hạn bộ nhớ | Ghi chú |
|---|---|---|---|---|
| postgres | `postgres:18-alpine` | 5432 | 512m | Sáu database và sáu tài khoản cùng tên: `property_db`, `leasing_db`, `finance_db`, `notification_db`, `maintenance_db`, `keycloak_db`. Tài khoản chỉ vào được database của mình. |
| rabbitmq | `rabbitmq:4.4-management-alpine` | 5672, 15672 (quản trị) | 512m | Exchange `bmy.events` do ứng dụng khai báo. Plugin bật theo tệp `infra/rabbitmq/enabled_plugins` (gắn chỉ đọc vào `/etc/rabbitmq/enabled_plugins`): `rabbitmq_management`, `rabbitmq_shovel`, `rabbitmq_shovel_management`. Shovel cho nút "Move messages" trên trang hàng đợi, dùng để phát lại hàng đợi lỗi (xem `libs-common.md`). Kiểm: `docker compose -f infra/docker-compose.infra.yml exec rabbitmq rabbitmq-plugins list -e`. |
| keycloak | `quay.io/keycloak/keycloak:26.8.2` | 8081 (trong mạng Docker: `keycloak:8080`) | 1g | Realm `bmy`, chế độ `start-dev`. |
| minio | `pgsty/minio@sha256:b6bf...2372` (tag `RELEASE.2026-08-04T00-00-00Z`) | 9000 (S3), 9001 (giao diện) | 512m | Bucket `bmy-files`. Fork cộng đồng, vì `minio/minio` không còn trên Docker Hub; ghim theo digest vì tag của fork có thể bị đẩy lại. |
| otel-collector | `otel/opentelemetry-collector:0.166.0` | 4318 (OTLP HTTP) | 128m | Nhận dấu vết và số đo, chuyển đi. Cấu hình `infra/otel/collector.yaml`. |
| tempo | `grafana/tempo:2.10.10` | 3200 (API) | 256m | Lưu dấu vết 24 giờ trong container; mất khi container bị xóa. Cấu hình `infra/tempo/tempo.yaml`. |
| prometheus | `prom/prometheus:v3.16.0` | 9090 | 256m | Nhận số đo qua OTLP (`--web.enable-otlp-receiver`), giữ 7 ngày. |
| grafana | `grafana/grafana:13.3.2` | 3000 | 384m | Nguồn dữ liệu Tempo và Prometheus cài sẵn (`infra/grafana/datasources.yaml`). Vào thẳng không đăng nhập (chỉ máy phát triển). |
| property-service | dựng từ `services/property-service/Dockerfile` | không mở | 512m | Gọi qua gateway. |
| leasing-service | dựng từ `services/leasing-service/Dockerfile` | không mở | 512m | Gọi qua gateway. Cổng trong mạng Docker: 8102. |
| gateway | dựng từ `services/gateway/Dockerfile` | 8080 | 512m | Cổng vào duy nhất của API. |

Mỗi dịch vụ có `mem_limit` và `TZ=Asia/Ho_Chi_Minh`. Có `healthcheck` trừ bộ thu và Tempo (ảnh không có shell để chạy lệnh kiểm).

Tổng giới hạn bộ nhớ hiện tại là 5 GB (5 120 MiB: hạ tầng 3 584 MiB, ba dịch vụ 1 536 MiB; cộng từ `mem_limit` của hai tệp Compose). Khi đủ năm dịch vụ (mỗi dịch vụ 512m) khoảng 6,5 GB, trong khoảng 6 đến 7,5 GB mà thiết kế ước (mục 6.8). Đo lúc vừa chạy smoke: Keycloak ~650 MB, property-service ~310 MB, gateway ~230 MB, Grafana ~235 MB, các thành phần khác dưới 120 MB.

## Biến môi trường (`infra/.env`, không đưa vào git)

Sao từ `infra/.env.example`. Biến: `POSTGRES_PASSWORD`, `<DỊCH_VỤ>_DB_PASSWORD` (property, leasing, finance, notification, maintenance, keycloak), `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`, `BMY_ADMIN_PASSWORD`, `BMY_STAFF_PASSWORD`, `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD` (tối thiểu 8 ký tự). Thiếu biến nào, `docker compose` báo lỗi ngay. Tùy chọn: `BMY_WEB_ORIGIN` (nguồn CORS của gateway, mặc định `http://localhost:5173`).

Dịch vụ chạy từ IDE nối vào PostgreSQL bằng `jdbc:postgresql://localhost:5432/<tên>_db`, tài khoản `<tên>_db` và mật khẩu `<TÊN>_DB_PASSWORD`.

**Extension PostgreSQL.** `leasing_db` dùng `btree_gist` (ràng buộc loại trừ chống chồng lịch phòng và chống thu trùng tiền thuê, `leasing-service.md` mục "Kích hoạt"). Migration `V7__occupancy_receivable.sql` tự chạy `create extension if not exists btree_gist`: đây là extension tin cậy (PostgreSQL 13 trở lên) nên chủ database tạo được, không cần quyền siêu người dùng; `init.sql` không phải đổi và cụm đã có dữ liệu không cần lệnh tay. Đã kiểm ngày 2026-11-29 trên cụm Compose (`postgres:18-alpine`): tài khoản `leasing_db` (không phải siêu người dùng, là chủ `leasing_db`) chạy được lệnh này (`docker compose -f infra/docker-compose.yml exec postgres psql -U leasing_db -d leasing_db -c "begin" -c "create extension if not exists btree_gist" -c "rollback"`). Máy chủ thật dùng PostgreSQL khác bản 18 hoặc tài khoản không phải chủ database thì kiểm lại trước khi triển khai.

**Đổi mật khẩu.** `init.sql` của PostgreSQL và tệp realm của Keycloak chỉ được đọc lần đầu, khi volume còn trống. Đổi bất kỳ `*_DB_PASSWORD`, `BMY_ADMIN_PASSWORD` hay `BMY_STAFF_PASSWORD` trong `.env` sau đó thì phải `down -v` rồi chạy lại (mất dữ liệu trên máy).

## CI

Cụm này cũng chạy trong CI (việc `smoke`): mật khẩu sinh ngẫu nhiên từ `infra/.env.example`, xem `docs/dich-vu/ci.md`.

## Chạy cả cụm

```bash
cp infra/.env.example infra/.env     # rồi điền mật khẩu
docker compose -f infra/docker-compose.yml up -d --build --wait
bash infra/smoke.sh
docker compose -f infra/docker-compose.yml down        # dừng, giữ dữ liệu
docker compose -f infra/docker-compose.yml down -v     # dừng và xóa dữ liệu
```

`--wait` chờ mọi container `healthy` (hoặc đang chạy, với container không có healthcheck). Cổng bận thì `up` báo lỗi; cổng nằm cố định trong tệp compose.

### Chỉ chạy hạ tầng

Để chạy dịch vụ từ IDE (gỡ lỗi, sửa nhanh), chỉ khởi động tệp hạ tầng:

```bash
docker compose -f infra/docker-compose.infra.yml up -d --wait
```

Rồi chạy dịch vụ như trong `property-service.md` và `gateway.md`. Muốn dịch vụ chạy từ IDE cũng gửi dấu vết và số đo: đặt `BMY_OTLP_ENABLED=true` (bộ thu nghe ở `localhost:4318`). Đang chạy cả cụm mà muốn thay một dịch vụ bằng bản trong IDE: `docker compose -f infra/docker-compose.yml stop property-service`.

## Dịch vụ ứng dụng trong Compose

Dockerfile dựng hai giai đoạn, ngữ cảnh là thư mục gốc kho mã (cần pom gốc và `libs/`):

1. `eclipse-temurin:25.0.5.1_2-jdk-alpine`: `./mvnw -pl services/<tên> -am package -DskipTests` (biên dịch cả mã test, không chạy test; test chạy ở CI), rồi tách tệp jar thành các lớp (`-Djarmode=tools extract --layers`) để lớp thư viện ít đổi nằm dưới. Bộ đệm Maven là bộ đệm của BuildKit (`--mount=type=cache`), không nằm trong ảnh.
2. `eclipse-temurin:25.0.5.1_2-jre-alpine`: chỉ JRE, chạy bằng người dùng `bmy` (uid 10001), `TZ=Asia/Ho_Chi_Minh`, `java -XX:MaxRAMPercentage=75 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8 -jar app.jar`. Gateway thêm `--enable-native-access=ALL-UNNAMED` (Netty nạp thư viện gốc).

`.dockerignore` ở thư mục gốc loại `.env`, `.git`, `target/`, `.superpowers/`, `docs/`, `infra/`, `image.png` khỏi ngữ cảnh dựng. Ảnh không chứa bí mật; mật khẩu đi vào bằng biến môi trường lúc chạy.

Các dịch vụ ứng dụng chờ PostgreSQL, RabbitMQ và Keycloak (leasing-service chờ thêm MinIO) `healthy` rồi mới khởi động. Healthcheck gọi `/actuator/health` (bằng `wget` có sẵn trong ảnh Alpine). Biến môi trường:

| Biến | property-service, leasing-service | gateway |
|---|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://postgres:5432/<tên>_db` (`property_db`, `leasing_db`) | |
| `PROPERTY_DB_PASSWORD`, `LEASING_DB_PASSWORD` | mỗi dịch vụ lấy mật khẩu của mình từ `.env` | |
| `SPRING_RABBITMQ_HOST`, `_USERNAME`, `_PASSWORD` | `rabbitmq`, từ `.env` | |
| `BMY_ISSUER_URI` | `http://localhost:8081/realms/bmy` | như bên trái |
| `BMY_JWK_SET_URI` | `http://keycloak:8080/realms/bmy/protocol/openid-connect/certs` | như bên trái |
| `BMY_PROPERTY_URL` | | `http://property-service:8101` |
| `BMY_LEASING_URL` | | `http://leasing-service:8102` |
| `BMY_WEB_ORIGIN` | | từ `.env`, mặc định `http://localhost:5173` |
| `BMY_OTLP_ENABLED`, `BMY_OTLP_URL` | `true`, `http://otel-collector:4318` | như bên trái |
| `BMY_FILES_ENDPOINT`, `BMY_FILES_PUBLIC_ENDPOINT` | chỉ leasing-service: `http://minio:9000` (dịch vụ gọi kho) và `http://localhost:9000` (trình duyệt tải lên, chữ ký theo địa chỉ này) | |
| `BMY_FILES_ACCESS_KEY`, `BMY_FILES_SECRET_KEY` | chỉ leasing-service: lấy từ `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD` (máy phát triển dùng chung tài khoản; máy chủ thật mỗi dịch vụ một tài khoản) | |

Thêm dịch vụ mới vào Compose: chép khối `property-service` trong `docker-compose.yml`, đổi tên, database, cổng; thêm `BMY_<TÊN>_URL` cho gateway.

## Theo dõi

Mỗi dịch vụ Java có `spring-boot-starter-actuator` và `spring-boot-starter-opentelemetry` (Micrometer Tracing qua OpenTelemetry, xuất OTLP).

- **Dấu vết.** Mọi yêu cầu được lấy mẫu (`management.tracing.sampling.probability: 1.0`). Gateway gửi tiêu đề `traceparent` (W3C) sang dịch vụ, nên một yêu cầu qua gateway là một dấu vết có chặng của `gateway` và của `property-service`. Dịch vụ gửi tới bộ thu (`.../v1/traces`), bộ thu chuyển sang Tempo.
- **Số đo.** Micrometer đẩy số đo qua OTLP mỗi 30 giây (`.../v1/metrics`), bộ thu chuyển sang Prometheus. Nhãn `job` là tên dịch vụ. Ví dụ: `http_server_requests_*`, `bmy_outbox_pending`.
- **Log.** Vẫn là log của container (`docker compose logs`), không gom về đâu. Mỗi dòng log trong một yêu cầu có `[traceId-spanId]` sau tên luồng, ví dụ `[87c591eb0bd8934d746973cadaa7b8bd-685fa6456b4555e0]`; dòng ngoài yêu cầu (khởi động, việc định kỳ) để trống. Gateway bật `spring.reactor.context-propagation: auto` để log trong luồng phản ứng cũng có mã.
- **Bật, tắt.** Xuất chỉ bật khi `BMY_OTLP_ENABLED=true` (Compose đặt). Test và dịch vụ chạy từ IDE mặc định không gửi gì, nhưng log vẫn có mã dấu vết. Địa chỉ bộ thu: `BMY_OTLP_URL` (mặc định `http://localhost:4318`).

### Tìm một dấu vết

1. Lấy mã dấu vết: phần trước dấu `-` trong `[...]` của dòng log, ví dụ `docker compose -f infra/docker-compose.yml logs property-service | grep 23505`.
2. Grafana http://localhost:3000 → Explore → nguồn Tempo → loại truy vấn TraceQL, dán mã dấu vết. Hoặc tìm theo dịch vụ: `{resource.service.name="gateway"}`.
3. Không có trình duyệt: `curl http://localhost:3200/api/traces/<mã>` trả JSON; các giá trị `service.name` trong đó là `gateway` và `property-service`.

Trong Tempo còn có dấu vết của các lần healthcheck (`http get /actuator/health`, mỗi dịch vụ 10 giây một lần); lọc theo tên chặng nếu thấy ồn.

## Kiểm tra từ đầu đến cuối (`infra/smoke.sh`)

```bash
bash infra/smoke.sh
```

Cần bash, curl, `od` (coreutils, sinh mã sự kiện ở bước 26, 28; không cần jq hay uuidgen), `gzip` (dựng tệp DOCX mẫu thử ở bước 31) và `unzip` (đọc tệp hợp đồng sinh ra ở bước 31); thiếu `gzip` hay `unzip` thì kịch bản dừng ngay từ đầu, nêu tên công cụ thiếu. Chạy được trong Git Bash trên Windows và trên Linux. Đọc mật khẩu từ `infra/.env`. In `OK` và thoát mã 0 khi mọi bước đạt; bước sai thì in `SAI: ...` kèm mã HTTP và thân phản hồi, thoát mã 1.

Các bước 1 đến 9: lấy mã cho `admin@bmy.test`; tạo hàng đợi tạm `bmy-smoke-<thời điểm>` gắn `bmy.events` với khóa `property.#`; tạo chủ nhà `Chủ nhà thử nghiệm` (201), cơ sở `APARTMENT_BUILDING` (201), phòng `P.101` giá `5500000` (201); hàng đợi có đúng 3 tin (`property.owner.upserted.v1`, `property.property.upserted.v1`, `property.unit.upserted.v1`); tạo lại phòng (409 `UNIT_CODE_DUPLICATE`); không mã (401); `staff@bmy.test` tạo chủ nhà (403) và liệt kê (200, có tên chủ nhà); phát lại toàn bộ (202); hàng đợi có thêm các tin phát lại.

Bước 10 đến 13 (qua gateway, đường `/api/leasing/v1/...`): 10. chờ tối đa `BMY_SMOKE_WAIT` giây đến khi leasing-service trả 200 cho phòng `P.101` vừa tạo, với `code`, `listedRentVnd` `5500000`, `ownerName` `Chủ nhà thử nghiệm` (nguyên dấu), `propertyName` bắt đầu bằng `Tòa thử nghiệm`; 11. cùng đường với `staff@bmy.test` (200), không mã (401), `/api/leasing/actuator/health` (404 `ROUTE_NOT_FOUND`); 12. "dịch vụ ra đời sau": dừng leasing-service, xóa `leasing.property-copy` và `leasing.property-copy.dlq`, tạo cơ sở thứ hai, phòng `P.201` và đồ đạc `Giường đơn`, đợi tin ra khỏi bảng chờ gửi, bật lại leasing-service; bản sao chưa có (404 `UNIT_NOT_FOUND`); 13. phát lại toàn bộ (202), chờ tối đa `BMY_SMOKE_WAIT` giây đến khi `P.201` có bản sao kèm `Giường đơn` và tên cơ sở thứ hai. Bước 12 sai nếu hàng đợi không bị xóa hay tin tới sau khi bật lại (đó là lý do phải đợi tin ra trước); bước 13 sai nếu phát lại không nạp được bản sao.

Bước 13 còn đợi các tin phát lại ra hết hàng đợi tạm (đếm theo số đếm phát lại trả về), để bước 17 chỉ thấy tin của leasing-service.

Bước 14 đến 18 (hợp đồng, qua gateway; cần MinIO ở `localhost:9000` vì đường tải lên do chính leasing-service ký cho trình duyệt): 14. tạo khách thuê `Nguyễn Văn Kiểm Thử` (201), đọc lại, tên nguyên dấu; 15. xin đường tải ảnh giấy tờ, `PUT` một tệp JPEG nhỏ bằng `curl` với đúng các tiêu đề trả về (trừ `content-length`) và đúng kích thước đã khai: 200 từ MinIO, báo xong (200), đọc lại khách có đúng 1 ảnh; 16. gắn hàng đợi tạm thêm khóa `leasing.#`, tạo hợp đồng nháp trên `P.101` (giá `5500000`, bắt đầu ngày 10 tháng sau theo giờ Việt Nam, không ngày kết thúc), xem trước hóa đơn đầu: tổng phải bằng cọc cộng tiền thuê chia ngày, script tự tính lại bằng số nguyên theo số ngày thật của tháng đó (`(giá × ngày × 2 + số ngày của tháng) / (2 × số ngày của tháng)`, làm tròn nửa lên; cọc bằng giá thuê) và đúng hai dòng; 17. kích hoạt (200, `ACTIVE`, cùng tổng), tạo nháp thứ hai bắt đầu ngày 20 cùng tháng rồi kích hoạt: 409 `OCCUPANCY_OVERLAP`; hàng đợi tạm nhận đúng 4 tin: ba `leasing.contract.upserted.v1` (nháp thứ nhất tạo, kích hoạt, nháp thứ hai tạo; lần kích hoạt bị từ chối không phát gì), một `leasing.receivable.calculated.v1`, trong đó có tin `"status": "ACTIVE"` và `"kind": "FIRST"`; 18. ngừng dùng `P.101` ở property-service: 409 `HAS_ACTIVE_CONTRACT`. Bản sao hợp đồng tới property-service bất đồng bộ; nếu chưa tới thì lời gọi ngừng dùng thành công (200), nên bước này hoàn lại bằng `reactivate` rồi thử lại, tối đa `BMY_SMOKE_WAIT` giây, để không để phòng ở trạng thái ngừng dùng. Hết hạn mà vẫn 200 thì sai. Cuối cùng phòng phải còn `active`.

Bước 19 đến 23 (vòng tính tiền hằng tháng, kế hoạch 2c; dùng phòng mới `P.102` thay cho `P.101`, vì hợp đồng của bước 17 bắt đầu tháng sau nên chưa phải đọc chỉ số trong kỳ tháng này): 19. đặt cài đặt cơ sở (`PUT .../settings`: ngày đọc bằng ngày hôm nay, tối đa 20, lịch ngày 5, trả trước, phát hành 26; để ngày đọc của tháng này không sau hôm nay và tiền thuê tháng sau luôn thuộc kỳ này), tạo ba khoản (điện bậc thang 100 × 2.000, 100 × 2.500, còn lại × 3.000; nước 17.000 một giá; phí dịch vụ cố định 300.000), phòng `P.102` ở property-service, chờ bản sao ở leasing-service (và bỏ các tin Tài sản tới muộn trên hàng đợi tạm), tạo hai đồng hồ điện nước (201), liệt kê đúng hai; 20. hợp đồng nháp `P.102` bắt đầu đúng ngày đọc của tháng này (đã qua hoặc là hôm nay), 6.000.000, kích hoạt (200), nhập lần đọc nhận phòng điện 1.000, nước 500 ghi đúng ngày bắt đầu, cùng ngày với lần đọc của kỳ ở bước 21 (200, hai lần đọc `MOVE_IN`; dòng điện nước của bản tính có khoảng ngày một ngày); hàng đợi tạm nhận đúng ba tin (hai `leasing.contract.upserted.v1`, một `leasing.receivable.calculated.v1`); 21. mở kỳ tháng này (201, `OPEN`, đúng ngày đọc, một `leasing.billing-period.upserted.v1`), nhập điện thấp hơn lần đọc nhận phòng: 400 `READING_DECREASED`, rồi điện 1.160 (lượng 160) và nước 511 (lượng 11), kỳ không còn thiếu chỉ số hay bất thường chưa xác nhận; 22. mở kỳ kế tiếp rồi thử chốt nó khi kỳ này còn mở: 409 `PREVIOUS_PERIOD_OPEN`; chốt kỳ này (200, `CLOSED`, đúng một bản tính; hợp đồng của bước 17 bị bỏ qua `NOTHING_TO_CHARGE`); hàng đợi tạm nhận đúng ba tin (hai `leasing.billing-period.upserted.v1`, gồm kỳ kế tiếp mở và kỳ này chốt, một `leasing.receivable.calculated.v1`) trong đó có `"status": "CLOSED"` và `"kind": "PERIOD"`. Tổng bản tính do kịch bản tự tính bằng số nguyên và so với phản hồi, từng loại dòng một: điện 350.000 (100 × 2.000 + 60 × 2.500, hai dòng), nước 187.000, phí dịch vụ chia theo số ngày hợp đồng ở trong tháng đọc `(300.000 × ngày × 2 + số ngày của tháng) / (2 × số ngày của tháng)`, đúng một dòng tiền thuê 6.000.000 (tháng sau, trọn tháng; phần đầu tháng bắt đầu nằm ở hóa đơn đầu), `calcNo` 1, phát hành ngày 26 tháng này, hạn ngày 5 tháng sau; `GET .../summary` báo 1 bản tính cùng tổng đó; 23. sửa điện của kỳ đã chốt 1.160 thành 1.170 (200, lượng 170): bản tính có `calcNo` 2, tổng mới (điện 375.000) bằng số tính lại, tóm tắt kỳ cùng tổng, và hàng đợi tạm nhận thêm đúng một `leasing.receivable.calculated.v1` mang `calcNo` 2. Không có Tài chính nên bản tính chưa phát hành và ADMIN sửa được.

Bước 24 đến 28 (trả phòng, kế hoạch 2d; trên hợp đồng `P.102` của bước 20 đến 23, ngày ra X = hôm nay theo giờ Việt Nam): 24. báo trả (`POST .../notice`, 200, `NOTICE_GIVEN`, `moveOutDate` X, `noticeGivenOn` hôm nay); hàng đợi tạm nhận một `leasing.contract.upserted.v1` mang `"status": "NOTICE_GIVEN"` và `moveOutDate`, cộng một `leasing.receivable.calculated.v1` khi bản tính kỳ (chưa phát hành) đổi do phí tháng này chia lại đến X: khi đó `calcNo` 3, nếu hôm nay là ngày cuối tháng thì phí không đổi, bản tính giữ `calcNo` 2 và không có tin; tổng bản tính kịch bản tự tính, dòng tiền thuê tháng sau giữ nguyên 6.000.000 (phán quyết R3); 25. lập biên bản trả phòng (201, `DRAFT`, lập hôm nay), chỉ số điện thấp hơn chỉ số kỳ 1.170: 400 `READING_DECREASED`; rồi điện 1.250, nước 514 (200, hai lần đọc ngày hôm nay); khóa với ghi chú "Khách không ký" (200, `LOCKED`, ghi chú nguyên dấu); 26. xem trước quyết toán (200): đúng một điều kiện chặn `PERIOD_RECEIVABLE_NOT_ISSUED`; phòng chưa trống từ X + 1 (`GET /v1/units/{id}/availability?from=`, `available: false`); gửi `finance.invoice.upserted.v1` `ISSUED` cho bản tính kỳ (số lần tính hiện hành); chờ tối đa `BMY_SMOKE_WAIT` giây đến khi hết điều kiện chặn; tổng 211.000 (điện đoạn cuối 80 kWh 160.000, nước 3 m³ 51.000), không có dòng tiền thuê hay phí, cọc 6.000.000, gợi ý hoàn đến cuối tháng sau với số ngày X + 1…T và số tiền tính theo từng dòng tiền thuê đã lưu (dòng hóa đơn đầu chia ngày, dòng tháng sau trọn tháng); 27. thêm dòng `DAMAGE` "Rèm cửa rách" 350.000 (201, nguyên dấu), chốt quyết toán (200, `DEPOSIT_PENDING`, tổng 561.000, phát hành và đến hạn hôm nay); hàng đợi tạm nhận đúng hai tin (`ContractUpserted` `DEPOSIT_PENDING`, `ReceivableCalculated` `kind SETTLEMENT`); phòng trống từ X + 1, ngày X vẫn bận; 28. gửi `finance.deposit.settled.v1` (`settledOn` hôm nay), chờ tối đa `BMY_SMOKE_WAIT` giây đến khi hợp đồng `ENDED` với `endedOn` hôm nay (quá hạn thì in số tin của `leasing.finance-invoice.dlq` và các dòng log liên quan của leasing-service rồi mới báo sai); một `ContractUpserted` `ENDED`; ngừng dùng `P.102` ở property-service: 200 (bản sao hợp đồng đến bất đồng bộ: còn 409 `HAS_ACTIVE_CONTRACT` thì thử lại tới hạn chờ). Property-service đã cho ngừng dùng từ lúc hợp đồng `DEPOSIT_PENDING` (Q-47: chỉ `ACTIVE`, `NOTICE_GIVEN` chặn), nên bước này kiểm đường đi chứ không phân biệt hai trạng thái đó; trạng thái `ENDED` được kiểm ở leasing-service.

Tin của Tài chính (chưa có, kế hoạch 3) được gửi tay qua API quản trị của RabbitMQ (`POST /api/exchanges/%2F/bmy.events/publish`), với phong bì `EventEnvelope` đầy đủ (`eventId` mới mỗi lần, `type` = routing key, `version` 1, `occurredAt`, `aggregateId`, `aggregateVersion`, `payload`) và `message_id` = `eventId`; kịch bản đòi RabbitMQ trả `"routed":true`. Tài khoản RabbitMQ đọc từ `infra/.env` qua `env_value` như các bước trước, không in ra. Kịch bản tự tính mọi số tiền từ ngày chạy, nên chạy ngày nào cũng được: bước 19 đặt ngày đọc bằng hôm nay (tối đa 20), hợp đồng `P.102` bắt đầu đúng ngày đọc; ngày 1 đến 20 thì hợp đồng bắt đầu hôm nay và ngày ra trùng ngày bắt đầu (Q-28, vẫn hợp lệ). Ngày 2026-11-30 đã chạy thêm hai bản sao tạm của kịch bản với X = hôm qua và X = ngày bắt đầu (20/11) để đi qua nhánh "phí chia lại, `calcNo` 3, phần hoàn của dòng hóa đơn đầu khác 0": đều in `OK`. Nhánh "T trước X" (quyết toán thu thêm tiền thuê) không xảy ra trong kịch bản này (T luôn là cuối tháng sau); bộ tính có test riêng (`SettlementCalculatorTest`).

Bước 29 đến 32 (nhập hợp đồng đang chạy và mẫu hợp đồng, kế hoạch 2e; trên phòng `P.201` của cơ sở thứ hai ở bước 12, 13: cơ sở mới mỗi lần chạy, chưa có kỳ nào, phòng không có đồng hồ, nên không cần chỉ số mở đầu và sửa, hủy luôn chạy khi hợp đồng chưa có bản tính nào): 29. lấy hết tin Tài sản của bước 28: chờ (tối đa `WAIT_SECONDS`) đúng một `property.unit.upserted.v1` (phòng `P.102` ngừng dùng) rồi thêm 3 giây bắt tin thừa, thay cho "ngủ 3 giây rồi rút" trước đợt sửa cuối của kế hoạch 2e; tạo khách `Trần Thị Ánh Nguyệt` có điện thoại (Q-52, phán quyết R3), một phí dịch vụ cố định 300.000 cho cơ sở thứ hai; nhập hợp đồng (`POST /v1/contracts/import`) bắt đầu ngày 1 tháng trước, giá 6.000.000, lịch mặc định của cơ sở, tiền thuê đã trả đến cuối tháng này, cọc đang giữ 6.000.000, nợ mở đầu 1.500.000 diễn giải là tiền điện nước (không phải tiền thuê, phán quyết R8): `staff@bmy.test` 403, quản trị 201, hợp đồng `ACTIVE`, `imported`, phiên bản 0 (đọc trường `version` mức ngoài cùng sau khi bỏ khối `openingBalance`, không phải "trường `version` cuối cùng" như trước đợt sửa cuối, vì khối số dư cũng có `version`), số dư mở đầu phiên bản 0 đúng số và diễn giải nguyên dấu, con trỏ phí mặc định là tháng trước; hàng đợi tạm nhận đúng hai tin, `leasing.contract.upserted.v1` phiên bản 0 `ACTIVE` và `leasing.opening-balance.upserted.v1` với `aggregateVersion` 0, mã hợp đồng, cọc, nợ, mốc, `ACTIVE`, tên khách nguyên dấu; 30. sửa nợ thành 2.000.000 (`PUT .../opening-balance`, phiên bản 0): 200, số dư phiên bản 1, hợp đồng vẫn phiên bản 0 (cọc không đổi); đúng một tin số dư mở đầu `aggregateVersion` 1; gửi lại y hệt với phiên bản 1: 200, phiên bản giữ 1 (hợp đồng giữ 0), không tin nào trong 8 giây (rút hàng đợi mỗi nửa giây; 8 lượt đẩy của outbox; chỉ chứng minh không có tin nào tới trong khoảng đó, không chứng minh về sau); 31. dựng tại chỗ hai tệp DOCX tối thiểu (`[Content_Types].xml` đứng đầu, có `Override` cho `/word/document.xml` kiểu `…document.main+xml`; `_rels/.rels` trỏ `officeDocument` tới `word/document.xml`; mỗi chỗ điền nằm trọn trong một `<w:t>`); tệp zip được ghi bằng hàm `zip_deflate` của kịch bản: dữ liệu nén và CRC-32 lấy từ `gzip -n` (cắt bằng tệp tạm, không bằng ống `tail | head`, để `head` thôi đọc sớm không làm `tail` nhận SIGPIPE và làm hỏng kịch bản dưới `pipefail`), không mục thư mục, không trường thêm (Git Bash không có `zip`, `python3` trên Windows có thể chỉ là lối tắt tới Microsoft Store; `gzip` có ở cả hai nơi); mẫu có `{{truong_khong_co}}`: xin vé (đúng `sizeBytes`, kiểu DOCX), `PUT` với mọi tiêu đề vé trả về, báo xong: 422 `TEMPLATE_INVALID`, `reason` `UNKNOWN_FIELD`; mẫu thử dùng 17 trong 23 trường thật (`ten_khach`, `tien_thue_bang_chu`...) tên tệp `Mẫu hợp đồng thử.docx`: báo xong 200, `GET .../contract-template` trả đúng tệp, tên nguyên dấu, có `ten_khach`, `tien_thue_bang_chu`; sinh tệp (`POST .../document`, `Accept` mặc định của curl): 200, `Content-Type` DOCX, `Cache-Control: no-store`, `Content-Disposition` có `filename*=UTF-8''hop-dong-P.201-<ngày bắt đầu>.docx`, thân là zip qua được `unzip -t`, `word/document.xml` có "Bên thuê: Trần Thị Ánh Nguyệt", "Giá thuê: 6.000.000 đồng (Sáu triệu đồng)", câu lịch đóng tiền, dòng phí, tên chủ nhà, và không còn `{{`; 32. hủy hợp đồng nhập (`POST .../import/cancel`, phiên bản hợp đồng): 200, hợp đồng và số dư `CANCELLED`, số dư phiên bản 2; đúng hai tin (`ContractUpserted` `CANCELLED` phiên bản 1, số dư mở đầu `CANCELLED` `aggregateVersion` 2); sinh tệp cho hợp đồng đã hủy: 409 `CONTRACT_CANCELLED`; nhập lại cùng phòng, cùng thân: 201, hợp đồng mới, số dư phiên bản 0, hai tin. Đặt `BMY_SMOKE_SAVE_DIR=<thư mục có sẵn>` thì bước 31 chép mẫu thử (`mau-hop-dong-thu.docx`) và tệp sinh ra (`hop-dong-mau-thu.docx`) vào đó để mở bằng Word; mặc định không giữ gì (thư mục tạm bị xóa khi thoát). Tệp sinh ra mới chỉ được kiểm về cấu trúc và chữ, **chưa ai mở bằng Word**.

Chứng minh các bước 29 đến 32 đỏ được (ghi ở nhật ký, mục "Kế hoạch 2e, việc 7"; mỗi lần một bản sao tạm của kịch bản đổi một phép kiểm, chạy trên cụm vừa dựng): đòi `aggregateVersion` 1 cho tin nhập: bước 29 đỏ; đòi tên khách không dấu trong tệp sinh ra: bước 31 đỏ; bỏ lần tải mẫu thử: bước 31 đỏ (404 `TEMPLATE_NOT_FOUND` vì mẫu có trường lạ đã bị từ chối); đòi số dư phiên bản 1 sau khi hủy: bước 32 đỏ.

Chứng minh các bước 24 đến 28 đỏ được (ghi ở nhật ký, mục "Kế hoạch 2d, việc 9"; mỗi lần chỉ dựng lại `leasing-service`, sửa tạm, rồi hoàn lại bằng `git checkout`): bỏ điều kiện chặn "bản tính kỳ chưa phát hành" ở `SettlementService.blockers`: bước 26 đỏ; không thu ngắn dòng lịch khi chốt (`occupancy.cover` ở `SettlementService.close`): bước 27 đỏ (`available: false`, dòng lịch còn `to: null`); tắt nhánh `DepositSettled` của `FinanceInvoiceListener`: bước 28 đỏ sau 30 giây, in số tin hàng đợi lỗi (0) và dòng log "Bỏ qua cọc đã xử lý xong ...".

Chứng minh các bước 19 đến 23 đỏ được (ghi ở nhật ký, mục "Kế hoạch 2c, việc 12"; mỗi lần chỉ dựng lại `leasing-service`, sửa tạm, rồi hoàn lại bằng `git checkout`): bỏ điều kiện "kỳ trước phải đã chốt" ở `PeriodCloseService.close`: bước 22 đỏ (chốt kỳ kế tiếp nhận 409 `PERIOD_NOT_READY` thay vì `PREVIOUS_PERIOD_OPEN`); cho `TariffCalculator.tiered` tính một giá (giá bậc 1): bước 22 đỏ (tổng 6.617.000 thay vì 6.647.000); tắt `recalculation.afterPeriodDataChange` ở `ReadingService.correctClosed`: bước 23 đỏ (`calcNo` vẫn 1).

Chứng minh các bước 14 đến 18 đỏ được (ghi ở nhật ký, mục "Kế hoạch 2b, việc 14"): `prorate` làm tròn xuống cho ngày bắt đầu mùng 10 tháng 12 (5.500.000 × 22 ÷ 31 = 3.903.225,8): bước 16 đỏ; tắt `@RabbitListener` của `ContractCopyListener`: bước 18 đỏ; xóa ràng buộc `occupancy_no_overlap` trong database đang chạy: bước 17 đỏ (nháp chồng ngày kích hoạt được, 200).

**`BMY_COMPOSE`.** Bước 12, 13 gọi `docker compose` để dừng và bật lại leasing-service. Biến này là lệnh dùng cho việc đó, mặc định `docker compose -f infra/docker-compose.yml` (tên dự án lấy từ `name: bmy`). Cụm dựng với tên dự án khác thì đặt cho khớp, ví dụ `BMY_COMPOSE='docker compose -p bmy2a -f infra/docker-compose.yml' bash infra/smoke.sh`. Bước 0 (chạy trước mọi lời gọi tới cụm) kiểm container `leasing-service` có trong cụm đó; không thấy thì dừng ngay với lời nhắc, không treo. Phép kiểm chỉ đọc stdout của `docker compose ps`; stderr (cảnh báo, lỗi của Docker) ghi ra tệp tạm và được in kèm khi một bước dùng `BMY_COMPOSE` (bước 0, dừng và bật lại ở bước 12) thất bại. Mọi lệnh bật lại có hạn chờ 120 giây, và nếu kịch bản bị ngắt giữa bước 12 thì nó bật lại leasing-service trước khi thoát. Dữ liệu thử (chủ nhà, cơ sở, phòng) ở lại cụm sau mỗi lần chạy.

Chạy lại được nhiều lần: mỗi lần tạo cơ sở mới, nên `P.101`, `P.102` không trùng giữa các lần (hợp đồng của lần trước không chặn lần sau; `P.102` của mỗi lần kết thúc ở trạng thái ngừng dùng); đã chạy hai lần liên tiếp trên cụm vừa dựng (`down -v` rồi `up`) và hai lần trên cụm đã có dữ liệu, ngày 2026-11-30; ngày hợp đồng tính từ hôm nay nên chạy vào ngày nào cũng được. Trên cụm sạch (sau `down -v`) bước 8 kiểm đúng `"units":1` và bước 9 đúng 4 tin (ba khóa trên và `property.unit-items.replaced.v1`). Trên cụm đã có dữ liệu, kịch bản in ra số đếm phát lại trả về và kiểm đúng số tin theo từng khóa: chủ nhà, cơ sở, phòng mỗi bản một tin, thêm một tin đồ đạc cho mỗi phòng. Tiến trình đẩy chạy mỗi giây, nên kịch bản đợi tin tối đa 30 giây (`BMY_SMOKE_WAIT`) rồi đợi thêm 3 giây để bắt tin thừa. Hàng đợi tạm bị xóa khi kịch bản kết thúc (và tự hết hạn sau 10 phút nếu kịch bản bị ngắt).

Đổi địa chỉ: `BMY_GATEWAY_URL`, `BMY_KEYCLOAK_URL`, `BMY_RABBIT_API_URL`, `BMY_ENV_FILE`; đổi lệnh Compose: `BMY_COMPOSE`.

## Keycloak

- Realm `bmy` nhập từ `infra/keycloak/bmy-realm.json` khi khởi động (bỏ qua nếu realm đã có). Vai trò `ADMIN`, `STAFF`, `OWNER_VIEWER`, `TENANT`.
- Client công khai `bmy-web`, bật cấp quyền bằng mật khẩu, chỉ để thử trên máy.
- Người dùng thử `admin@bmy.test` (`ADMIN`) và `staff@bmy.test` (`STAFF`), đủ họ, tên, email đã xác minh, không có việc bắt buộc. Mật khẩu lấy từ `.env`: tệp realm chứa `${BMY_ADMIN_PASSWORD}` và `${BMY_STAFF_PASSWORD}`, Keycloak thay bằng biến môi trường của container khi nhập.
- Bảng điều khiển: http://localhost:8081, tài khoản `KEYCLOAK_ADMIN`.

### Issuer và địa chỉ lấy khóa ký

`KC_HOSTNAME=http://localhost:8081` cố định `issuer` là `http://localhost:8081/realms/bmy` dù gọi từ đâu, để chuỗi issuer trong mã khớp với mã đăng nhập do trình duyệt lấy. `KC_HOSTNAME_BACKCHANNEL_DYNAMIC=true` cho các đường nội bộ (như `jwks_uri`) theo địa chỉ đang gọi. Nên dịch vụ chạy trong Docker cấu hình:

- issuer: `http://localhost:8081/realms/bmy` (chỉ so chuỗi, không gọi);
- jwk-set-uri: `http://keycloak:8080/realms/bmy/protocol/openid-connect/certs`.

Dịch vụ chạy trực tiếp trên máy (không trong Docker) dùng `http://localhost:8081/realms/bmy/protocol/openid-connect/certs`.

### Lấy mã đăng nhập thử

```bash
set -a; . infra/.env; set +a
curl -s -X POST http://localhost:8081/realms/bmy/protocol/openid-connect/token \
  -d grant_type=password -d client_id=bmy-web \
  --data-urlencode "username=admin@bmy.test" --data-urlencode "password=$BMY_ADMIN_PASSWORD"
```
Trả JSON có `access_token`; thân mã có `realm_access.roles` chứa `ADMIN`.

## MinIO

S3 tại http://localhost:9000, giao diện http://localhost:9001, tài khoản `MINIO_ROOT_USER`. Bucket `bmy-files` được tạo trong entrypoint (thư mục cấp một của `/data` là bucket). Dịch vụ dùng kho qua `FileStorage` của `libs/common` (mục "Lưu tệp" trong `libs-common.md`); kiểm thử tích hợp dùng cùng ảnh, cùng digest qua Testcontainers.
