# CI (GitHub Actions)

Tệp: `.github/workflows/ci.yml`. Giả định kho mã nằm trên GitHub. Ba việc chạy nối tiếp; tên việc là tên kiểm tra bắt buộc của nhánh `main`, đừng đổi.

## Khi nào chạy

- Mọi pull request (`test`, `smoke`).
- Mỗi lần đẩy lên `main` (`test`, `smoke`, rồi `images`).
- Với pull request, lượt chạy cũ bị hủy khi có lượt mới. Trên `main` không hủy: các lượt xếp hàng chạy lần lượt (GitHub chỉ giữ một lượt chờ mỗi nhóm; lượt chờ cũ hơn bị thay bằng lượt mới), để mỗi commit được chạy trọn có ảnh gắn nhãn mã commit.
- Quyền mặc định của `GITHUB_TOKEN` là `contents: read`; chỉ `images` có thêm `packages: write`.

## Các việc

| Việc | Chạy khi | Làm gì |
|---|---|---|
| `test` | luôn | JDK Temurin 25, bộ đệm Maven, `./mvnw -B verify`. Testcontainers dùng Docker có sẵn trên máy chạy. |
| `smoke` | sau `test` | Sinh `infra/.env` từ `infra/.env.example`: mỗi dòng `...=CHANGE_ME` thành một mật khẩu ngẫu nhiên (`openssl rand -hex 16`), dòng khác giữ nguyên. Rồi `docker compose -f infra/docker-compose.yml up -d --build --wait`, `bash infra/smoke.sh` với `BMY_COMPOSE="docker compose -f infra/docker-compose.yml"` (kịch bản tự dừng và bật lại leasing-service nên cần chạy được `docker compose`; runner `ubuntu-latest` có sẵn). Từ kế hoạch 2b kịch bản đi tiếp đến khách thuê, tải ảnh lên MinIO bằng đường ký (cần cổng `localhost:9000`, Compose đã mở), hợp đồng nháp, hóa đơn đầu, kích hoạt và chặn ngừng dùng phòng (bước 14 đến 18); việc này không cần thêm công cụ (không dùng `jq`, `curl` có sẵn) hay đổi hạn 30 phút (cả kịch bản chạy khoảng một phút trên máy phát triển). Kế hoạch 2c thêm vòng tính tiền hằng tháng (bước 19 đến 23), kế hoạch 2d thêm trả phòng, quyết toán và kết thúc hợp đồng (bước 24 đến 28; tin của Tài chính gửi tay qua API quản trị RabbitMQ ở cổng 15672, Compose đã mở); bước 24 đến 28 dùng thêm `od` và `date -d` của coreutils, có sẵn trên `ubuntu-latest`, không thêm bước cài đặt nào. Kế hoạch 2e thêm nhập hợp đồng đang chạy, mẫu hợp đồng và sinh tệp hợp đồng (bước 29 đến 32); bước 31 dùng thêm `gzip` (dựng tệp DOCX mẫu thử, không cần `zip` hay `python3`) và `unzip` (đọc tệp sinh ra): `gzip` thuộc hệ cơ sở, `unzip` nằm trong danh sách gói của ảnh `ubuntu-latest` (chưa có lần CI nào chạy bước này; thiếu thì kịch bản dừng ngay từ đầu, nêu tên công cụ), nên vẫn không thêm bước cài đặt. Trên máy phát triển, hai lần chạy liên tiếp đến bước 28 trên cụm vừa dựng mất hơn ba phút (đo thô ngày 2026-11-30); đến bước 32, mỗi lần khoảng 2 phút 16 giây (đo thô ngày 2026-12-01, cụm vừa dựng), vẫn xa hạn 30 phút. Thất bại thì in log mọi container. Luôn kết thúc bằng `docker compose ... down -v`. |
| `images` | sau `smoke`, chỉ khi đẩy lên `main` | Dựng và đẩy lên `ghcr.io` ba ảnh `bmy-property-service`, `bmy-leasing-service` và `bmy-gateway` (tên chủ kho viết thường), mỗi ảnh hai nhãn: mã commit đầy đủ và `main`. Ngữ cảnh dựng là thư mục gốc, `-f services/<tên>/Dockerfile`. |

Không có mật khẩu, khóa hay token trong tệp. Mật khẩu của cụm thử sinh mới mỗi lượt và mất cùng máy chạy. `infra/.env.example` giữ nguyên `CHANGE_ME`.

Các action bên thứ ba ghim theo mã commit đầy đủ, phiên bản ghi trong chú thích (`actions/checkout` v7.0.1, `actions/setup-java` v6.3.0, `docker/login-action` v4.8.0). Muốn nâng: lấy mã bằng `git ls-remote https://github.com/<action> refs/tags/<phiên bản>`.

## Đọc lỗi

- `test` đỏ: mở bước "Dựng và chạy toàn bộ test", tìm `Tests run:` và `FAILURE`. Báo cáo chi tiết ở `target/surefire-reports` (chạy lại trên máy bằng `./mvnw -B verify`).
- `smoke` đỏ: bước "Chạy thử từ đầu đến cuối" in dòng `SAI: ...` nói bước nào hỏng; bước "In log mọi container" có log của Keycloak, RabbitMQ, ba dịch vụ... Nếu hỏng ở `up --wait`, tìm container `unhealthy` trong log. Tái hiện trên máy: các lệnh trong `docs/dich-vu/ha-tang.md`, mục "Chạy cả cụm".
- `images` đỏ: thường là quyền ghi gói (xem cài đặt Actions của kho mã, mục Workflow permissions) hoặc ảnh dựng lỗi; bước dựng chạy cùng Dockerfile với `smoke`.

## Bộ nhớ trên máy chạy

Tổng `mem_limit` của cụm là 5 GB (5 120 MiB: hạ tầng 3 584 MiB + ba dịch vụ 1 536 MiB); lúc chạy thật dùng ít hơn (khoảng 2 GB, xem `ha-tang.md`). Máy `ubuntu-latest` có 16 GB RAM với kho công khai, 7 GB với kho riêng (số này ghi theo hiểu biết, chưa tra lại trong tài liệu GitHub; nên kiểm ở lần chạy đầu). Vừa trong cả hai trường hợp. Nếu vẫn thiếu: bỏ trước `grafana`, `prometheus`, `tempo` (khoảng 0,9 GB). Các dịch vụ ứng dụng phụ thuộc `otel-collector` (`depends_on`), nên giữ bộ thu hoặc sửa phần phụ thuộc đó.

## Việc chủ dự án cần làm sau khi đẩy nhánh lên

Chưa làm được trong phiên dựng (không đẩy mã, không có `gh`). Làm theo thứ tự:

1. Đẩy nhánh và mở pull request. Mở tab Actions, xác nhận tên ba việc đúng `test`, `smoke`, `images`.
2. Chứng minh CI bắt được lỗi: trên nhánh thử, sửa một phép so sánh trong `OwnerApiTest` cho sai, đẩy lên, mở pull request.
   `gh pr checks --watch`: mong `test` đỏ, `smoke` và `images` không chạy.
3. Chứng minh CI xanh: hoàn lại phép so sánh, đẩy lên cùng nhánh.
   `gh pr checks --watch`: mong `test` và `smoke` xanh, `images` bị bỏ qua. Ghi lại thời gian của `smoke` và có bị thiếu RAM không.
4. Gộp vào `main`, rồi `gh run watch`: mong cả ba việc xanh. Trang Packages của kho mã có `bmy-property-service`, `bmy-leasing-service` và `bmy-gateway`, mỗi ảnh mang nhãn mã commit vừa gộp và nhãn `main`.
5. Bật bảo vệ nhánh `main` (Settings, Branches, Branch protection rule hoặc Rulesets): yêu cầu kiểm tra `test` và `smoke` xanh trước khi gộp. Bằng lệnh:
   ```bash
   gh api -X PUT repos/<chủ>/<kho>/branches/main/protection --input - <<'JSON'
   {"required_status_checks":{"strict":true,"contexts":["test","smoke"]},
    "enforce_admins":false,"required_pull_request_reviews":null,"restrictions":null}
   JSON
   ```
   (kho riêng cần gói GitHub hỗ trợ bảo vệ nhánh.)
6. Nếu ảnh mặc định là riêng tư: ở trang Packages, gắn gói với kho và cấp quyền cho máy chủ triển khai sau này.
