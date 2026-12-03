# BMY: hệ thống quản lý cho thuê lưu trú

Hệ thống tự xây để vận hành nhà cho thuê: hiện có một tòa apartment 12 phòng (chỉ thuê dài hạn) và một villa 3 phòng ngủ (thuê nguyên căn, cả ngắn hạn lẫn dài hạn), dự kiến tăng nhiều. Về sau nhận vận hành cho chủ nhà khác, họ chỉ cần xem doanh thu.

Trao đổi với người dùng và viết tài liệu bằng tiếng Việt.

## Trạng thái

Đã xong thiết kế, 33 màn phác giao diện, tài liệu từng màn hình và từng nghiệp vụ. **Kế hoạch 1 đã xây xong** (nền, `libs/events`, `libs/common`, `property-service`, `gateway`, Docker Compose, CI). **Kế hoạch 2a đã xây xong** (củng cố thư viện chung, `FileStorage`, dùng lại chủ nhà/cơ sở/phòng, khung `leasing-service` với bản sao phòng từ sự kiện, `smoke.sh` qua cả cụm). **Kế hoạch 2b đã xây xong** (khách thuê và ảnh giấy tờ, cài đặt cơ sở và phí, hợp đồng nháp, hóa đơn đầu, kích hoạt chống chồng lịch, sửa hợp đồng đang chạy, tệp đính kèm, lịch phòng, phát lại, property-service chặn ngừng dùng phòng có hợp đồng, `smoke.sh` đến bước 18). **Kế hoạch 2c đã xây xong** (bộ tính từng khoản, đồng hồ và lần đọc, mở kỳ và nhập chỉ số, khoản phát sinh, bộ tính hóa đơn kỳ, chốt kỳ, nghe trạng thái hóa đơn của Tài chính, tính lại bằng tay và tự động, tóm tắt kỳ, phát lại kỳ, `smoke.sh` đến bước 23). **Kế hoạch 2d đã xây xong** (báo trả, sửa và hủy báo trả, chốt kỳ với hợp đồng đã báo trả, biên bản bàn giao với ảnh, chữ ký, chỉ số, phụ lục, bộ tính, xem trước và chốt quyết toán, tính lại quyết toán, kết thúc hợp đồng khi cọc đã xử lý xong, `smoke.sh` đến bước 28). **Kế hoạch 2e đã xây trên nhánh `ke-hoach-2e`, chờ rà soát cuối và gộp vào `main`** (số dư mở đầu và sự kiện của nó, nhập hợp đồng đang chạy, hợp đồng nhập trong chốt kỳ và quyết toán, biên bản nhận phòng bổ sung, sửa và hủy số dư mở đầu, phát lại, bộ điền mẫu DOCX và số tiền bằng chữ, mẫu hợp đồng của cơ sở và sinh tệp hợp đồng, `smoke.sh` đến bước 32). Điểm còn treo: cuối `docs/nhat-ky-xay-dung.md`, mục "Kế hoạch 2e, còn treo" (và "Kế hoạch 2d, còn treo", "Kế hoạch 2c, còn treo", "Kế hoạch 2b, còn treo", "Kế hoạch 2a, Task 12").

Chạy trên máy: cần JDK 25 và Docker; dùng `./mvnw` (không cần cài Maven). `./mvnw -B verify` chạy toàn bộ test (cần Docker cho Testcontainers). Dựng cả cụm và kiểm từ đầu đến cuối: xem `README.md`.

## Đọc trước khi làm

| Tài liệu | Nội dung |
|---|---|
| `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md` | Bản thiết kế: mục tiêu, kiến trúc, mô hình dữ liệu, luồng nghiệp vụ. Nguồn sự thật khi có mâu thuẫn. |
| `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md` | 50 quyết định cho dịch vụ Cho thuê (Q-01…Q-50). Mười quyết định ở bảng mục 1 (11 mục Q) chủ dự án đã duyệt ngày 2026-11-29; 39 mục còn lại là mặc định của nhóm xây. Đã chép vào bản thiết kế và `docs/nghiep-vu/`. Thắng bản thiết kế ở chỗ hai bên khác nhau. Cuối tệp có cách chia kế hoạch 2 thành 2a…2e. |
| `docs/superpowers/plans/2026-11-29-ke-hoach-2b-khach-thue-hop-dong-hoa-don-dau.md` | Kế hoạch 2b (14 việc): khách thuê, ảnh giấy tờ, cài đặt cơ sở và phí, hợp đồng, kích hoạt chống chồng lịch, hóa đơn đầu, sự kiện hợp đồng, property-service chặn ngừng dùng phòng có hợp đồng. Đã thực hiện xong. |
| `docs/superpowers/plans/2026-11-30-ke-hoach-2c-dong-ho-ky-tinh-tien-hang-thang.md` | Kế hoạch 2c (12 việc): dọn nợ 2b theo Q-51…Q-54, đồng hồ và lần đọc, mở và chốt kỳ, khoản phát sinh, bộ tính hóa đơn kỳ, nghe trạng thái hóa đơn của Tài chính, tính lại. Đã thực hiện xong. |
| `docs/superpowers/plans/2026-11-30-ke-hoach-2d-tra-phong-quyet-toan-bien-ban.md` | Kế hoạch 2d (9 việc): báo trả phòng, chốt kỳ với hợp đồng đã báo trả, biên bản bàn giao, bộ tính và chốt quyết toán, nghe "cọc đã xử lý xong". Đã thực hiện xong. |
| `docs/superpowers/plans/2026-12-01-ke-hoach-2e-nhap-hop-dong-dang-chay-mau-hop-dong.md` | Kế hoạch 2e (7 việc): bảng và sự kiện số dư mở đầu, nhập hợp đồng đang chạy, hợp đồng nhập trong chốt kỳ và quyết toán, sửa và hủy trước kỳ đầu, bộ điền mẫu DOCX, mẫu hợp đồng của cơ sở và sinh tệp. Chủ dự án duyệt ngày 2026-12-01 (kể cả cách sinh DOCX không dùng thư viện ngoài; danh sách trường điền sẵn chỉnh lại khi có mẫu thật). Đã xây xong trên nhánh `ke-hoach-2e`, chờ rà soát cuối và gộp. |
| `docs/superpowers/plans/2026-11-25-ke-hoach-1-nen-va-property-service.md` | Kế hoạch 1 (11 việc): nền, thư viện chung, property-service, gateway, CI. |
| `docs/superpowers/plans/2026-11-29-ke-hoach-2a-cung-co-thu-vien-va-khung-leasing.md` | Kế hoạch 2a (12 việc): củng cố thư viện chung, lưu tệp qua S3, "dùng lại" ở property-service, khung leasing-service và bản sao dữ liệu Tài sản. Đã thực hiện xong. |
| `docs/research/2026-11-25-nghien-cuu-van-hanh-cho-thue-luu-tru.md` | Nghiên cứu vận hành và phần mềm cùng loại; lý do đằng sau nhiều quyết định. |
| `docs/architecture/kien-truc-he-thong.html` | Sơ đồ kiến trúc và các luồng chính. Mở bằng trình duyệt. |
| `README.md` | Phiên bản, yêu cầu máy, cách chạy cả cụm, cách chạy test, bảng cổng. |
| `docs/dich-vu/` | Tài liệu của mã đã xây: `ha-tang.md`, `libs-events.md`, `libs-common.md`, `property-service.md`, `gateway.md`, `leasing-service.md`, `ci.md`. Đọc trước khi sửa hoặc dùng lại phần tương ứng. |
| `docs/nhat-ky-xay-dung.md` | Nhật ký xây dựng: mỗi việc đã làm gì, cách kiểm, quyết định kỹ thuật, chỗ khác kế hoạch, việc còn treo. |
| `docs/ui-mockups/` | Mã nguồn 33 màn phác (tệp `.dc.html`, chỉ số trong `canvas.json`). |
| `docs/man-hinh/` | Mỗi màn hình một tệp: mục đích, dữ liệu hiển thị, thao tác, quy tắc, trạng thái lỗi. `du-lieu-mau.md` là kịch bản số liệu chung của mọi màn phác. |
| `docs/nghiep-vu/` | Mỗi nghiệp vụ một tệp: các bước, trạng thái, quy tắc, sự kiện, ngoại lệ, kiểm thử cần có. |

Bản xem trực tuyến (riêng tư, cần chủ dự án cấp quyền):
- Giao diện: https://claude.ai/artifact/8M45WHpGXYdx7cdSEaFChJ
- Kiến trúc: https://claude.ai/artifact/5BRJxGmBzn2aP32WUa2u2L

## Quyết định đã chốt (không mở lại nếu chủ dự án không yêu cầu)

- Tự xây, không mua phần mềm có sẵn.
- Backend Java, **microservice thật ngay từ đầu**; frontend React + TypeScript.
- Mỗi cơ sở thuộc về một chủ nhà ngay từ đầu, để sau này vận hành hộ chủ khác.
- Cách tính phí (điện, nước, dịch vụ...) cấu hình được theo cơ sở và theo hợp đồng.
- Mọi khoản thu về **một** tài khoản ngân hàng của chủ dự án.
- Dài hạn: thu cọc trước, cọc bằng một tháng tiền thuê, tiền thuê đóng hằng tháng. Ngắn hạn: cọc trước hoặc trả đủ.
- **Lịch đóng tiền là cài đặt**, mặc định ở cơ sở và sửa riêng được trên từng hợp đồng: ngày đóng cố định hoặc theo ngày bắt đầu hợp đồng, trả trước hoặc trả sau (bản thiết kế 7.2b). Không gắn cứng ngày đóng hay kiểu trả trong mã.
- **Không dùng bên trung gian báo tiền về** (SePay, Casso...) ở giai đoạn này. QR tự sinh theo chuẩn VietQR; tiền về được ghi nhận bằng nạp tệp sao kê hoặc ghi tay. Nguồn giao dịch nằm sau một interface để cắm nguồn tự động sau.
- Có chức năng báo sự cố và bảo trì (maintenance-service); có thể làm ứng dụng cho người thuê sau này.

## Kiến trúc tóm tắt

- Java 25, Spring Boot bản ổn định mới nhất, Maven nhiều module, gói gốc `vn.bmy`.
- Dịch vụ: `gateway`, `property-service`, `leasing-service`, `finance-service`, `notification-service`, `maintenance-service`. Đăng nhập qua Keycloak (vai trò `ADMIN`, `STAFF`, `OWNER_VIEWER`, `TENANT`).
- PostgreSQL: mỗi dịch vụ một database và một tài khoản riêng; thay đổi cấu trúc chỉ qua Flyway.
- **Các dịch vụ không gọi HTTP lẫn nhau**, chỉ trao đổi sự kiện qua RabbitMQ (exchange `bmy.events`). Sự kiện ghi vào bảng chờ gửi (outbox) cùng giao dịch với dữ liệu; bên nhận phải chịu được sự kiện trùng.
- Mỗi sự kiện mang mã và số phiên bản của đối tượng; bên nhận bỏ qua bản cũ hơn bản đang giữ. Sự kiện lỗi sau 3 lần thử thì sang hàng đợi lỗi. Dịch vụ giữ dữ liệu gốc có thao tác "phát lại toàn bộ" cho dịch vụ ra đời sau.
- Leasing tính "khách nợ gì và vì sao", kể cả các khoản của hóa đơn đầu; Finance giữ hóa đơn, thanh toán và sổ cái ghi kép chỉ thêm, không sửa.
- Chạy bằng Docker Compose trên một máy chủ; chưa dùng Kubernetes.

## Tài liệu phải đi cùng thay đổi

Chủ dự án yêu cầu mỗi màn hình và mỗi nghiệp vụ có tài liệu để bảo trì. Trong cùng một commit:

- Sửa hoặc thêm một màn hình (bản phác hay mã giao diện): sửa tệp tương ứng trong `docs/man-hinh/`, theo khung `docs/man-hinh/MAU-TAI-LIEU.md`. Màn mới thì thêm vào `docs/man-hinh/README.md`.
- Sửa một quy tắc hay một luồng nghiệp vụ: sửa bản thiết kế trước, rồi tệp tương ứng trong `docs/nghiep-vu/`.
- Số liệu trên màn phác lấy từ `docs/man-hinh/du-lieu-mau.md`; cần số mới thì thêm vào tệp đó trước.
- Sửa hoặc thêm mã: cập nhật tệp tương ứng trong `docs/dich-vu/` (API, bảng, sự kiện, cấu hình, mã lỗi) và thêm một mục vào `docs/nhat-ky-xay-dung.md`. Dịch vụ mới thì thêm tệp mới trong `docs/dich-vu/`.

## Quy ước

- **Cấu trúc gói của mỗi dịch vụ chia theo tầng** (chủ dự án yêu cầu ngày 2026-11-29; không chia theo nghiệp vụ). Trong `vn.bmy.<dịch vụ>`: `controller` (REST), `service` (nghiệp vụ), `repository` (Spring Data), `entity` (thực thể JPA và enum của nó), `dto` (`…Request`, `…Response`), `exception` (bộ xử lý lỗi, ngoại lệ riêng), `config` (`@Configuration`, `@ConfigurationProperties`), `listener` (bên nhận sự kiện), `mapper` (chỉ tạo khi có lớp chuyển đổi); lớp `…Application` ở gói gốc. Test đặt cùng tên gói với lớp nó kiểm. Thư viện `libs/common` và `libs/events` chia theo khả năng (`outbox`, `inbox`, `security`…), giữ nguyên. Kế hoạch 1 viết theo cấu trúc cũ; mã đã được chuyển.
- Trước khi chọn một quy ước mà người đọc mã thấy ngay (cây thư mục, cách đặt tên), nêu quy ước và nguồn của nó cho chủ dự án, không tự chọn lặng lẽ.

- Tiền: đồng Việt Nam, kiểu `long`, không có phần lẻ.
- Múi giờ nghiệp vụ `Asia/Ho_Chi_Minh`; ngày nghiệp vụ dùng `LocalDate`, mốc kỹ thuật dùng `Instant`.
- Khóa chính `UUID`; mọi bảng nghiệp vụ có `created_at`, `created_by`, `updated_at`, `updated_by`.
- Đường dẫn ngoài: `/api/<dịch vụ>/v1/...` (gateway bỏ tiền tố `/api/<dịch vụ>`); `/public/**` cho chức năng của khách, không cần đăng nhập.
- Lỗi trả về `application/problem+json`, có trường `code` ổn định.
- Kiểm thử tích hợp dùng PostgreSQL và RabbitMQ thật qua Testcontainers, không dùng H2. Viết test trước.
- Văn bản tiếng Việt có dấu phải nguyên vẹn ở mọi tầng (UTF-8).

## Thứ tự xây

1. Nền, thư viện chung, property-service, gateway, CI *(đã có kế hoạch)*
2. leasing-service
3. finance-service
4. notification-service
5. maintenance-service
6. Giao diện web
7. Triển khai lên máy chủ thật (viết khi có máy chủ; xong trước khi nhập dữ liệu thật)

Kế hoạch 2 trở đi viết sau khi kế hoạch trước xây xong, để dựa trên tên và quy ước thật trong mã.

## Điểm còn mở

- CI (`.github/workflows/ci.yml`) đã chạy xanh cả ba việc `test`, `smoke`, `images` trên `main` ngày 2026-11-29 (commit `9f35d81`). Còn lại, theo `docs/dich-vu/ci.md`: chứng minh CI đỏ khi test hỏng, và bật bảo vệ nhánh `main` (chủ dự án làm trong cài đặt kho mã).
- Kho lưu tệp: theo Q-42, máy phát triển và CI dùng bản cộng đồng `pgsty/minio` (ảnh MinIO chính thức không còn kéo được), mã đi qua `FileStorage` của `libs/common` (giao thức S3, xem `docs/dich-vu/libs-common.md`, mục "Lưu tệp"). Kho cho máy chủ thật chọn ở kế hoạch triển khai (nói S3, ký được đường dẫn, sao lưu hằng đêm được; mỗi dịch vụ một tài khoản chỉ đụng tiền tố của mình).
- Lớp bảo mật chung chưa kiểm `aud` của mã. Chặn mặc định theo vai trò đã có trên mọi đường dẫn: chỉ `ADMIN`, `STAFF` qua được, trừ `/public/**`, `/actuator/health/**` và các đường một dịch vụ mở riêng (xem `docs/dich-vu/libs-common.md`). Cân nhắc kiểm `aud` trước khi dùng thật vai trò `OWNER_VIEWER` và `TENANT` (phần 3, ứng dụng khách thuê).
- Tài liệu quyết định ngày 2026-11-29: mười quyết định đầu tệp đã được chủ dự án duyệt; 39 mục Q còn lại do nhóm xây chọn mặc định, chủ dự án chưa duyệt từng mục. Nhóm J (Q-51…Q-55, thêm ngày 2026-11-30 sau kế hoạch 2b) đã được chủ dự án duyệt ngày 2026-11-30; cuối nhóm J có ba điểm còn để chủ dự án quyết.
- Bổ sung cho Q-25 (chủ dự án duyệt 2026-11-29): không kích hoạt được hợp đồng mới trên phòng còn hợp đồng "đã hết hạn, chưa xử lý" (kế hoạch 2b, việc 9). Lịch phòng vẫn hiện phòng đó "trống" sau ngày kết thúc; màn Lịch phòng nên đánh dấu riêng (chưa vẽ).
- Kế hoạch 2d có mười một phán quyết của người điều phối (R1…R11: tính lại không thu hẹp tiền thuê đã lưu, các điều kiện chặn thêm của quyết toán, hủy báo trả xóa dòng nhập tay và chỉ số trả phòng, không hủy báo trả khi biên bản trả phòng đã khóa, cảnh báo hóa đơn kỳ cần tính lại ở màn quyết toán, tin "cọc đã xử lý xong" đến sớm bị bỏ kèm cảnh báo…) là mặc định của nhóm xây, chủ dự án chưa duyệt; danh sách và câu hỏi ở `docs/nhat-ky-xay-dung.md`, mục "Kế hoạch 2d, còn treo".
- Kế hoạch 2e có mười ba phán quyết của người điều phối (R1…R13: phiên bản số dư mở đầu bắt đầu từ 0, mốc tiền thuê không sau ngày kết thúc, khách phải có điện thoại hoặc email, hạn ngày đọc chỉ số mở đầu, cận dưới con trỏ phí, hủy hợp đồng nhập chặn khi còn khoản phát sinh, mẫu có `attachedTemplate` bị từ chối, giới hạn 100.000 phần tử, giới hạn 2.000 chỗ điền trong mẫu…) là mặc định của nhóm xây, chủ dự án chưa duyệt. **R8 cần chủ dự án:** ví dụ của Q-31 (đã duyệt) "mốc 31/08 + nợ 3.000.000" làm thu tiền thuê hai lần; hệ thống làm theo cách sửa, tài liệu quyết định chưa sửa. Danh sách, câu hỏi và các chỗ kiểm mẫu từ chối nhầm ở `docs/nhat-ky-xay-dung.md`, mục "Kế hoạch 2e, còn treo".
- Mẫu hợp đồng: cơ chế tải mẫu DOCX của cơ sở và sinh tệp hợp đồng đã xây (kế hoạch 2e); vẫn cần mẫu hợp đồng thật của chủ dự án để chốt danh sách trường, và chưa ai mở một tệp sinh ra bằng Word.
- Màn phác chưa theo hết các quyết định: màn Nhập hợp đồng chưa có khối lịch đóng tiền (Q-09), chưa có số lượng xe (Q-15), dòng gợi ý hoàn và phạt ở quyết toán (Q-24), hóa đơn của hợp đồng có lịch riêng ở màn chốt kỳ (Q-05).
- Các chỗ sửa ngày 2026-11-28 trong bản thiết kế (mục 6.3, 6.5, 6.6, 6.8, 7.2, 7.4, 8.1, 8.5, 10, 12) là đề xuất sau một vòng rà soát, chủ dự án chưa duyệt riêng.
- Bảng sự kiện ở mục 6.5 và các quy tắc của Cho thuê đã được chép từ tài liệu quyết định vào bản thiết kế và `docs/nghiep-vu/` ngày 2026-11-29 (chưa ai đọc lại toàn văn bằng mắt). Tên sự kiện phía Tài chính giữ tên cũ, chốt ở kế hoạch 3.
- Các màn phác chưa được xem lại bằng mắt sau đợt sửa 2026-11-28 (mới qua kiểm tra cơ học: liên kết, ràng buộc dữ liệu, cú pháp).
- Tên ngân hàng và một tệp sao kê mẫu: cần trước kế hoạch 3 để viết bộ đọc tệp.
- Nơi đặt kho mã và CI: kế hoạch 1 đang giả định GitHub và GitHub Actions.
- Pháp lý chưa xác minh, cần hỏi kế toán hoặc luật sư: ngưỡng thuế cho thuê 2026, hóa đơn điện tử, cách tính giá điện cho người thuê theo Nghị định 133/2026, quy định giữ tiền hộ chủ nhà.
