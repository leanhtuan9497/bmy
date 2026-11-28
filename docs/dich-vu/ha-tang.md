# Hạ tầng chạy trên máy

Docker Compose cho máy phát triển và CI: `infra/docker-compose.yml`. Không dùng cho máy chủ thật (realm và mật khẩu khác, do kế hoạch triển khai làm).

## Dịch vụ và cổng

| Dịch vụ | Ảnh | Cổng trên máy | Ghi chú |
|---|---|---|---|
| postgres | `postgres:18-alpine` | 5432 | Sáu database và sáu tài khoản cùng tên: `property_db`, `leasing_db`, `finance_db`, `notification_db`, `maintenance_db`, `keycloak_db`. Tài khoản chỉ vào được database của mình. |
| rabbitmq | `rabbitmq:4.4-management-alpine` | 5672, 15672 (quản trị) | Exchange `bmy.events` do ứng dụng khai báo. |
| keycloak | `quay.io/keycloak/keycloak:26.8.2` | 8081 (trong mạng Docker: `keycloak:8080`) | Realm `bmy`, chế độ `start-dev`. |
| minio | `pgsty/minio:RELEASE.2026-08-04T00-00-00Z` | 9000 (S3), 9001 (giao diện) | Bucket `bmy-files`. Fork cộng đồng, vì `minio/minio` không còn trên Docker Hub. |

Mỗi dịch vụ có `healthcheck`, `mem_limit` và `TZ=Asia/Ho_Chi_Minh`.

## Biến môi trường (`infra/.env`, không đưa vào git)

Sao từ `infra/.env.example`. Biến: `POSTGRES_PASSWORD`, `<DỊCH_VỤ>_DB_PASSWORD` (property, leasing, finance, notification, maintenance, keycloak), `RABBITMQ_USER`, `RABBITMQ_PASSWORD`, `KEYCLOAK_ADMIN`, `KEYCLOAK_ADMIN_PASSWORD`, `BMY_ADMIN_PASSWORD`, `BMY_STAFF_PASSWORD`, `MINIO_ROOT_USER`, `MINIO_ROOT_PASSWORD` (tối thiểu 8 ký tự). Thiếu biến nào, `docker compose` báo lỗi ngay.

Dịch vụ ứng dụng nối vào PostgreSQL bằng `jdbc:postgresql://localhost:5432/<tên>_db`, tài khoản `<tên>_db` và mật khẩu `<TÊN>_DB_PASSWORD`.

## Chạy và dừng

```bash
cp infra/.env.example infra/.env     # rồi điền mật khẩu
docker compose -f infra/docker-compose.yml up -d --wait
docker compose -f infra/docker-compose.yml down        # dừng, giữ dữ liệu
docker compose -f infra/docker-compose.yml down -v     # dừng và xóa dữ liệu
```

`init.sql` chỉ chạy lần đầu khi volume PostgreSQL còn trống; đổi mật khẩu trong `.env` sau đó thì phải `down -v`. Cổng bận thì `up` báo lỗi; cổng nằm cố định trong tệp compose.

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

S3 tại http://localhost:9000, giao diện http://localhost:9001, tài khoản `MINIO_ROOT_USER`. Bucket `bmy-files` được tạo trong entrypoint (thư mục cấp một của `/data` là bucket).
