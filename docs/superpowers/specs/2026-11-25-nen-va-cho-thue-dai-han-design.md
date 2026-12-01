# Thiết kế: kiến trúc hệ thống và phần 1 (nền + cho thuê dài hạn)

Ngày: 2026-11-25
Trạng thái: chủ dự án đã duyệt ngày 2026-11-25 ("cũng tương đối rồi"). Còn hai điểm mở: tiền thuê đóng trước hay đóng sau (đang để đóng trước; cần chốt trước kế hoạch 2), và tên ngân hàng nhận tiền (cần trước kế hoạch 3).
Sửa ngày 2026-11-28 sau một vòng rà soát: thêm mục 6.8 và 7.2b, sửa 6.3, 6.5, 6.6, 7.2, 7.4, 8.1, 8.2, 8.5, 10, 11c và 12. Riêng việc "lịch đóng tiền là một cài đặt" (7.2b) chủ dự án đã chốt.

**Bổ sung ngày 2026-11-29:** tài liệu `2026-11-29-quyet-dinh-truoc-ke-hoach-2.md` (cùng thư mục) chốt 50 điểm còn mở của dịch vụ Cho thuê (Q-01 đến Q-50). Cùng ngày, chủ dự án đã duyệt mười quyết định trong bảng ở mục 1 của tài liệu đó (Q-02, Q-05, Q-07, Q-11, Q-16, Q-20, Q-21, Q-23, Q-24, Q-25, Q-39), và các câu mà tài liệu đó sửa đã được chép vào đây, ở các mục 6.5, 6.6, 6.7, 6.8, 7.2b, 7.3, 7.4, 8.1, 8.1b, 8.2, 8.4, 8.5, mỗi chỗ kèm mã Q. Tài liệu quyết định vẫn giữ phần chi tiết (lý do, ví dụ số, cái giá nếu đổi sau); nếu còn chỗ nào hai tài liệu khác nhau thì tài liệu quyết định thắng.
Tài liệu nghiên cứu đi kèm: `docs/research/2026-11-25-nghien-cuu-van-hanh-cho-thue-luu-tru.md`

Quy ước trong tài liệu: mục nào ghi **(đã chốt)** là do chủ dự án quyết định trong buổi trao đổi. Mục nào ghi **(đề xuất)** là lựa chọn của người viết, chủ dự án chưa xác nhận riêng từng mục và có thể sửa. Câu kèm mã Q lấy từ tài liệu quyết định ngày 2026-11-29: ghi **(chủ dự án duyệt 29/11)**, hoặc chỉ ghi mã Q mà không kèm nhãn nào, là quyết định chủ dự án đã duyệt, ngang mức đã chốt; ghi **(quyết định 29/11)** là mặc định do nhóm xây chọn, chủ dự án chưa duyệt riêng và chưa phản đối, ngang mức đề xuất.

---

## 1. Mục đích và lý do

Chủ dự án là kỹ sư phần mềm, đồng thời là chủ sở hữu tự vận hành các cơ sở cho thuê lưu trú. Hiện có:

- Một tòa apartment 12 phòng, cho thuê dài hạn.
- Một villa 3 phòng ngủ, cho thuê nguyên căn, cả ngắn hạn lẫn dài hạn.
- Tổng cộng khoảng 3–4 cơ sở, dự kiến tăng nhiều.

Mọi việc đang làm thủ công bởi một người, và người đó chưa có nhiều kinh nghiệm quản lý. Về sau, các chủ nhà khác sẽ gửi căn cho chủ dự án vận hành; những chủ nhà đó chỉ quan tâm doanh thu của họ.

Lý do tự xây thay vì mua: muốn sản phẩm phục vụ chính mình và tùy biến theo ý mình **(đã chốt)**.

Hệ thống có hai vai trò: thay việc thủ công hàng tháng, và đưa người vận hành vào một quy trình đúng ngay từ đầu (hợp đồng rõ, biên bản có ảnh, tiền bạc có sổ).

## 2. Toàn cảnh và thứ tự làm

Hệ thống gồm bốn phần, làm lần lượt **(đã chốt)**:

1. **Nền và cho thuê dài hạn** — tài liệu này thiết kế chi tiết phần này.
2. **Cho thuê ngắn hạn** — lịch đặt villa, giá theo đêm, dọn phòng có checklist và ảnh. Thanh toán: khách đặt cọc trước hoặc trả toàn bộ **(đã chốt)**.
3. **Chủ nhà** — sổ riêng từng chủ, phí quản lý, bảng kê hàng tháng, cổng xem.
4. **Kênh bán và tự động hóa** — đồng bộ Airbnb, Booking; nhắn tin tự động; khóa thông minh.

Kiến trúc ở mục 6 áp dụng cho cả bốn phần. Phần 2–4 sẽ có tài liệu thiết kế riêng. Giao diện của phần 1 được thiết kế sau khi tài liệu này được duyệt **(đã chốt)**.

## 3. Mục tiêu của phần 1

- Quản lý chủ nhà, cơ sở, phòng; mỗi phòng gắn với một chủ nhà, kể cả khi chủ là chính chủ dự án.
- Quản lý khách thuê, hợp đồng dài hạn, tiền cọc, gia hạn, kết thúc.
- Một phòng không bao giờ có hai hợp đồng hoặc booking chồng thời gian.
- Chu kỳ hàng tháng: nhập chỉ số điện nước, tạo hóa đơn cho mọi phòng, gửi cho khách, theo dõi công nợ.
- Cách tính từng khoản phí cấu hình được theo cơ sở và theo hợp đồng **(đã chốt: "có thể setting riêng")**.
- Thu tiền bằng chuyển khoản qua mã QR do hệ thống tự sinh; ghi nhận tiền về bằng cách nạp tệp sao kê ngân hàng hoặc ghi tay, chưa qua bên trung gian.
- Ghi chi phí theo phòng, cơ sở.
- Sổ cái ghi mọi dòng tiền, không sửa không xóa, để phần 3 đọc ra bảng kê cho chủ nhà.
- Biên bản nhận phòng và trả phòng có ảnh và chỉ số.
- Danh sách việc cần chú ý: hóa đơn quá hạn, hợp đồng sắp hết, cọc cần hoàn, tạm trú chưa đăng ký, đến ngày đọc đồng hồ.
- Dùng tốt trên điện thoại.
- Các bổ sung đã chốt ở mục 11b: tỷ lệ thu và tuổi nợ, lịch phòng dạng dòng thời gian, lịch nhắc đóng tiền cấu hình được, cảnh báo chỉ số bất thường, biên bản bàn giao có ký và khóa, tạo tệp hợp đồng từ mẫu.

## 4. Ngoài phạm vi phần 1

- Đặt phòng ngắn hạn, giá theo đêm, dọn phòng (phần 2). Riêng bảng lịch chiếm chỗ được thiết kế sẵn để nhận booking ngắn hạn.
- Bảng kê, phí quản lý, cổng xem cho chủ nhà (phần 3).
- Đồng bộ kênh bán, khóa thông minh (phần 4).
- Tài khoản đăng nhập cho khách thuê. Khách nhận hóa đơn qua đường link.
- Phân quyền nhân viên theo từng cơ sở. Phần 1 chỉ có quản trị và nhân viên (thấy mọi cơ sở).
- Hóa đơn điện tử theo quy định thuế, kê khai thuế.
- Kết nối tự động với VNeID. Hệ thống chỉ theo dõi trạng thái đã đăng ký hay chưa.
- Gửi tin tự động qua Zalo ZNS (điều kiện và chi phí chưa xác minh). Kênh gửi được thiết kế để thêm sau.
- Phí trễ hạn tự động. Nếu cần thì thêm một dòng thủ công vào hóa đơn.
- Ứng dụng điện thoại riêng, Kubernetes.

## 5. Những điều tuyệt đối không được xảy ra

- Hai hợp đồng hoặc booking chồng thời gian trên cùng một phòng.
- Một dòng tiền đã ghi bị sửa hoặc xóa. Sai thì ghi dòng đảo.
- Hóa đơn bị tạo trùng hoặc bị thiếu cho một phòng trong một kỳ.
- Một khoản tiền về bị ghi nhận hai lần.
- Sự kiện giữa các dịch vụ bị mất làm dữ liệu hai bên lệch nhau mà không ai biết.
- Tiền cọc bị tính là doanh thu.

## 6. Kiến trúc chung

### 6.1 Các hướng đã cân nhắc

| Hướng | Mô tả | Được | Mất |
|---|---|---|---|
| A | Một ứng dụng TypeScript trọn gói (Next.js + PostgreSQL) | Nhanh nhất cho một người, một codebase | Phải tách API nếu sau này cần app riêng |
| B | Backend API riêng, giao diện riêng | API sẵn cho app, cổng chủ nhà, tích hợp | Nhiều việc hơn ở giai đoạn đầu |
| C | Dựng trên nền có sẵn (Odoo, ERPNext, low-code) | Có sẵn kế toán, phân quyền | Tùy biến sâu đi ngược nền tảng, trái lý do tự xây |

Trong hướng B có hai cách triển khai: một ứng dụng chia module sẵn sàng tách (Spring Modulith), hoặc microservice thật ngay từ đầu.

**Đã chốt:** hướng B, backend Java, **microservice thật ngay từ đầu**, giao diện React và TypeScript. Người viết đã đề xuất hướng A, rồi đề xuất cách chia module trước khi tách, vì chỉ có một người làm; chủ dự án chọn microservice sau khi nghe đánh đổi. Thiết kế dưới đây theo lựa chọn đó và giữ số dịch vụ ít để giảm chi phí vận hành.

### 6.2 Nguyên tắc cắt dịch vụ

Ranh giới dịch vụ đi theo ranh giới giao dịch. Những thứ phải thay đổi cùng nhau nằm trong cùng một dịch vụ, để không có giao dịch phân tán:

- Hóa đơn, thanh toán, cọc, sổ cái → cùng dịch vụ Tài chính.
- Hợp đồng và lịch chiếm chỗ của phòng → cùng dịch vụ Cho thuê.

### 6.3 Các dịch vụ

| Dịch vụ | Trách nhiệm |
|---|---|
| `gateway` | Cổng vào duy nhất. Kiểm tra đăng nhập, định tuyến, mở nhóm đường công khai cho chức năng của khách (trang hóa đơn, báo sự cố). Chỉ kiểm tra mã đăng nhập có hợp lệ; kiểm tra vai trò thuộc về từng dịch vụ |
| `property-service` (Tài sản) | Chủ nhà, cơ sở, phòng, danh mục đồ đạc của phòng |
| `leasing-service` (Cho thuê) | Khách thuê, hợp đồng, lịch chiếm chỗ, cấu hình phí, chỉ số điện nước, biên bản bàn giao, tính các khoản phải thu mỗi kỳ. Phần 2 thêm booking ngắn hạn vào đây |
| `finance-service` (Tài chính) | Hóa đơn, thanh toán, đối soát chuyển khoản, cọc, chi phí, sổ cái |
| `notification-service` (Thông báo) | Gửi tin cho khách (email trước, Zalo sau), danh sách việc cần chú ý cho người vận hành |
| `maintenance-service` (Bảo trì) | Sự cố khách báo, giao việc, chi phí sửa, lịch sử theo phòng. Thuộc phần 1b (mục 11b) |
| Keycloak | Đăng nhập và vai trò. Dùng sản phẩm có sẵn, không tự viết |
| `web` | Giao diện React |

Phân vai giữa Cho thuê và Tài chính **(đề xuất)**: Cho thuê biết *khách nợ gì và vì sao* (giá thuê, bậc thang điện, số người ở) và phát ra danh sách khoản phải thu của từng hợp đồng cho từng kỳ. Tài chính biết *hóa đơn, thu tiền và sổ sách*, không biết quy tắc tính giá. Nhờ vậy phần 2 chỉ cần phát cùng loại sự kiện cho booking ngắn hạn mà Tài chính không phải sửa.

Báo cáo tổng hợp **(đề xuất)**: phần 1 không có dịch vụ báo cáo riêng. Tài chính cung cấp doanh thu và công nợ, Cho thuê cung cấp tỷ lệ lấp đầy, giao diện ghép lại.

### 6.4 Công nghệ (đề xuất, trừ mục ghi đã chốt)

- **Ngôn ngữ backend:** Java **(đã chốt)**, bản hỗ trợ dài hạn mới nhất (Java 25), Spring Boot bản ổn định mới nhất, Maven.
- **Kho mã:** một kho chung cho mọi dịch vụ, giao diện và hạ tầng.
- **Cổng:** Spring Cloud Gateway.
- **Cơ sở dữ liệu:** PostgreSQL. Một máy chủ, mỗi dịch vụ một database và một tài khoản riêng; không dịch vụ nào đọc database của dịch vụ khác. Thay đổi cấu trúc bằng Flyway.
- **Sự kiện:** RabbitMQ. Chọn thay Kafka vì nhẹ và dễ vận hành hơn ở quy mô này.
- **Tìm dịch vụ:** tên mạng của Docker, không dùng Eureka.
- **Tệp và ảnh:** kho lưu trữ tương thích S3 (MinIO khi phát triển). Giao diện tải lên trực tiếp bằng đường dẫn ký sẵn; dịch vụ chỉ lưu khóa tệp.
- **Theo dõi:** OpenTelemetry, kèm bộ Grafana để xem log, số đo và đường đi của yêu cầu.
- **Chạy thật:** Docker Compose trên một máy chủ thuê, phía trước là một máy chủ chuyển tiếp lo HTTPS. Sao lưu database hàng đêm ra kho lưu trữ.
- **CI/CD (đề xuất):** mỗi lần đẩy mã, hệ thống tự chạy kiểm thử, dựng cả cụm bằng Docker Compose để chạy thử, rồi đóng ảnh Docker của từng dịch vụ. Triển khai lên máy chủ thật là một kế hoạch riêng, làm khi có máy chủ.
- **Giao diện:** React và TypeScript **(đã chốt)**, Vite, cài được lên màn hình điện thoại. Thư viện giao diện chọn ở bước thiết kế giao diện.

### 6.5 Giao tiếp giữa các dịch vụ

- **Đồng bộ (HTTP):** chỉ từ giao diện qua cổng tới từng dịch vụ. Các dịch vụ không gọi HTTP lẫn nhau trong luồng nghiệp vụ.
- **Không đồng bộ (sự kiện):** mọi phối hợp giữa các dịch vụ đi qua RabbitMQ.
- **Không mất sự kiện:** dịch vụ ghi sự kiện vào bảng chờ gửi trong cùng giao dịch với dữ liệu nghiệp vụ; một tiến trình nền đẩy sang RabbitMQ và đánh dấu đã gửi.
- **Chịu được sự kiện trùng:** bên nhận lưu mã sự kiện đã xử lý; nhận lại thì bỏ qua.
- **Bản sao dữ liệu tham chiếu:** dịch vụ nào cần dữ liệu của dịch vụ khác thì giữ một bản sao tối thiểu, cập nhật qua sự kiện. Cho thuê, Tài chính, Thông báo và Bảo trì giữ bản sao phòng, cơ sở, chủ nhà (mã, tên, địa chỉ, thuộc chủ nào) từ Tài sản. Cho thuê giữ thêm danh mục đồ đạc của phòng để làm mẫu biên bản. Thông báo và Bảo trì giữ bản sao hợp đồng đang chạy (phòng, tên khách, điện thoại, email) từ Cho thuê. Tài chính giữ ảnh chụp tên khách và tên phòng trên từng hóa đơn tại thời điểm phát hành.
- **Định dạng sự kiện:** JSON có số phiên bản, khai báo trong một module dùng chung. Mỗi sự kiện mang mã của đối tượng nó nói về và số phiên bản của đối tượng đó, tăng dần sau mỗi lần sửa.
- **Thứ tự:** RabbitMQ không bảo đảm thứ tự. Bên nhận so số phiên bản của đối tượng: sự kiện cũ hơn bản đang giữ thì bỏ qua. Vì vậy sự kiện loại "được tạo, sửa" luôn mang toàn bộ trạng thái hiện tại, không mang phần thay đổi. Khi một đối tượng có nhiều loại sự kiện dùng chung một bộ đếm phiên bản và mỗi loại chỉ mang một phần trạng thái (ví dụ phòng có "phòng được tạo, sửa" và "đồ đạc của phòng được thay"), bên nhận lưu số phiên bản đã áp dụng riêng cho từng cặp (đối tượng, loại sự kiện) và so theo cặp đó; nếu chỉ giữ một mốc cho cả đối tượng thì sự kiện đến trễ của loại kia sẽ bị bỏ mất **(thêm 2026-11-28, phát hiện khi xây property-service)**.
- **Nạp bù cho dịch vụ ra đời sau:** sự kiện phát đi khi chưa có ai nghe sẽ không được giữ lại. Mỗi dịch vụ giữ dữ liệu gốc có một thao tác "phát lại toàn bộ" (chỉ quản trị gọi được), phát lại trạng thái hiện tại của mọi đối tượng. Khi đưa một dịch vụ mới vào chạy, bước đầu tiên là gọi thao tác này ở các dịch vụ nó nghe. Nhờ quy tắc thứ tự ở trên, phát lại nhiều lần không gây hại.
- **Sự kiện xử lý lỗi:** bên nhận thử lại vài lần, vẫn lỗi thì chuyển sự kiện sang hàng đợi lỗi riêng của nó và xử lý tiếp các sự kiện sau. Sự kiện trong hàng đợi lỗi không tự mất; người vận hành xem, sửa nguyên nhân rồi cho chạy lại.
- **Phát hiện lệch:** hệ thống đo số sự kiện đang chờ gửi, tuổi của sự kiện chờ lâu nhất và số sự kiện trong hàng đợi lỗi; vượt ngưỡng thì cảnh báo. Riêng tiền: sự kiện "kỳ được mở, chốt" của một kỳ đã chốt mang số bản tính Cho thuê đã tạo cho kỳ đó, đủ mọi hợp đồng được tính, bất kể lịch đóng tiền (Q-05); Tài chính so với số hóa đơn nháp của kỳ, lệch thì tạo việc cần chú ý.

Các sự kiện chính của phần 1. Bốn sự kiện của Cho thuê được gộp lại ngày 2026-11-29, mỗi sự kiện mang toàn bộ trạng thái của đối tượng nên phát lại được **(quyết định 29/11; Q-13, Q-32, Q-34, Q-36)**:

| Sự kiện | Phát từ | Ai nghe, để làm gì |
|---|---|---|
| Chủ nhà / cơ sở / phòng được tạo, sửa | Tài sản | Cho thuê, Tài chính, Thông báo, Bảo trì cập nhật bản sao |
| Đồ đạc của phòng được thay | Tài sản | Cho thuê cập nhật mẫu biên bản |
| Hợp đồng được tạo, sửa (`leasing.contract.upserted.v1`): phát từ lúc tạo nháp và ở mọi lần sửa, kể cả đổi trạng thái, gia hạn, thêm giai đoạn giá; mang trạng thái, ngày bắt đầu, ngày kết thúc, ngày ra, tên, điện thoại, email khách, số người ở, trạng thái tạm trú | Cho thuê | Thông báo, Bảo trì cập nhật bản sao; Tài sản biết phòng nào đang có hợp đồng để chặn việc ngừng dùng. Thông báo mở việc "đăng ký tạm trú" khi hợp đồng có hiệu lực mà tạm trú chưa đăng ký và đóng khi trường tạm trú đổi; mở việc "cọc chờ hoàn" khi hợp đồng sang "chờ xử lý cọc"; tự tính việc "hợp đồng sắp hết hạn" và "đã hết hạn, chưa xử lý" từ ngày kết thúc trong bản sao |
| Khoản phải thu đã tính (`leasing.receivable.calculated.v1`), một sự kiện cho mỗi bản tính, ba loại: hóa đơn đầu (phát khi kích hoạt), kỳ (phát khi chốt kỳ), quyết toán (phát khi chốt quyết toán); phát lại với số lần tính mới mỗi khi tính lại. Mang các dòng đã tính, ngày phát hành dự kiến, hạn đóng, cờ "phát hành ngay", cờ "hủy" | Cho thuê | Tài chính tạo hóa đơn từ các dòng nhận được: hóa đơn đầu (dòng cọc ghi vào "cọc đang giữ"; không có "yêu cầu thu cọc" như một chứng từ riêng), hóa đơn nháp của kỳ, hoặc hóa đơn cuối kèm phiếu xử lý cọc |
| Kỳ được mở, chốt (`leasing.billing-period.upserted.v1`): mang trạng thái của kỳ, ngày đọc, số bản tính đã tạo | Cho thuê | Thông báo mở và đóng việc "đọc đồng hồ", "chốt kỳ"; Tài chính so số bản tính với số hóa đơn nháp |
| Số dư mở đầu được tạo, sửa (`leasing.opening-balance.upserted.v1`): cọc đang giữ, số còn nợ kèm diễn giải, mốc tiền thuê đã trả đến, trạng thái hiệu lực hay đã hủy | Cho thuê | Tài chính ghi bút toán mở sổ cho hợp đồng nhập (8.1b); sửa hoặc hủy thì ghi đảo bản cũ rồi ghi bản mới |
| Cọc đã xử lý xong (đã hoàn, hoặc khách đã đóng đủ phần thiếu) | Tài chính | Cho thuê chuyển hợp đồng sang đã kết thúc; Thông báo đóng việc "cọc chờ hoàn" |
| Hóa đơn nháp đã tạo | Tài chính | Thông báo mở việc "hóa đơn chờ phát hành" |
| Hóa đơn đã phát hành | Tài chính | Thông báo gửi cho khách, đóng việc "hóa đơn chờ phát hành" |
| Hóa đơn đã thu đủ / quá hạn | Tài chính | Thông báo cập nhật việc cần chú ý, nhắc khách |
| Tiền về chưa khớp được | Tài chính | Thông báo tạo việc "cần đối soát" |

Tên cũ của bảng này ứng với tên mới như sau (Q-36): "Hợp đồng có hiệu lực, kèm các khoản của hóa đơn đầu", "Khoản phải thu của kỳ đã chốt" và "Quyết toán trả phòng đã chốt" nay là ba loại của "Khoản phải thu đã tính", đi cùng "Hợp đồng được tạo, sửa" mang trạng thái mới; "Tạm trú đã đăng ký" nay là trường tạm trú của "Hợp đồng được tạo, sửa" (Q-50); "Hợp đồng sắp hết hạn" bỏ, Thông báo tự tính; "Đến ngày đọc đồng hồ / kỳ đã chốt" nay là "Kỳ được mở, chốt". Cho thuê còn nghe trạng thái hóa đơn từ Tài chính (đã phát hành, đã ghi đảo) để biết bản tính nào đã phát hành (Q-35); tên và hình dạng các sự kiện của Tài chính chốt ở kế hoạch 3. Tên trường của từng sự kiện: bảng ở Q-34.

### 6.6 Đăng nhập và phân quyền

- Keycloak phát mã đăng nhập. Cổng và từng dịch vụ đều kiểm tra mã có hợp lệ; kiểm tra vai trò chỉ làm ở từng dịch vụ.
- Vai trò phần 1: quản trị (mọi quyền), nhân viên (mọi cơ sở, làm mọi việc hằng ngày, không sửa cấu hình và không ghi đảo sổ).
- "Cấu hình" gồm: chủ nhà, cơ sở, phòng và giá niêm yết, cấu hình phí và chu kỳ, lịch nhắc, mẫu hợp đồng, tài khoản nhận tiền. Nhân viên sửa được danh mục đồ đạc của phòng, vì đó là việc hằng ngày.
- Trong dịch vụ Cho thuê (Q-39, chủ dự án duyệt 29/11), nhân viên được: tạo và sửa khách thuê; tạo, sửa hợp đồng nháp (kể cả lịch đóng tiền và ghi đè phí trên nháp) và kích hoạt; gia hạn cùng giá, rút ngắn; mở kỳ, nhập chỉ số, nhập khoản phát sinh, chốt kỳ; tính lại bản tính **chưa** phát hành; báo trả, hủy báo trả, lập biên bản, tính và chốt quyết toán; đánh dấu tạm trú. Chỉ quản trị được: thêm giai đoạn giá (tăng, giảm giá); ghi đè phí hoặc sửa lịch đóng tiền của hợp đồng đã kích hoạt; nhập hợp đồng đang chạy và sửa, hủy số dư mở đầu; tính lại bản tính **đã** phát hành và quyết toán đã chốt; phát lại toàn bộ. Bảng đầy đủ ở Q-39.
- Vai trò chủ nhà (chỉ xem) và khách thuê được khai báo sẵn trong Keycloak nhưng chưa dùng; chủ nhà làm ở phần 3, khách thuê làm khi có ứng dụng cho người thuê. Phần 3 sẽ gắn tài khoản chủ nhà với bản ghi chủ nhà bằng mã người dùng của Keycloak.
- Mọi thao tác ghi lại ai làm, lúc nào (người tạo, người sửa cuối). Lịch sử từng lần sửa chưa có ở phần 1; riêng tiền thì sổ cái đã là lịch sử đầy đủ.

### 6.7 Quy ước chung

- **Tiền:** đồng Việt Nam, số nguyên, không có phần lẻ. Kết quả tính (bậc thang, chia ngày) làm tròn đến đồng: nhân trước chia sau, làm tròn một lần ở phép chia, từ 0,5 trở lên thì làm tròn lên; làm tròn từng dòng, tổng hóa đơn là tổng các dòng đã làm tròn (Q-11).
- **Thời gian:** múi giờ Việt Nam. Ngày của hợp đồng và kỳ hóa đơn là ngày lịch, không kèm giờ.
- **Ngôn ngữ:** giao diện quản trị tiếng Việt, mã nguồn chuẩn bị sẵn cho đa ngôn ngữ. Trang hóa đơn công khai hiển thị song ngữ Việt–Anh, vì khách thuê có thể là người nước ngoài.

### 6.8 Việc định kỳ, tệp và tài nguyên (đề xuất)

- **Việc định kỳ:** mỗi dịch vụ tự chạy việc định kỳ của mình (chuyển hóa đơn sang quá hạn ở Tài chính; nhắc đóng tiền và cảnh báo hợp đồng sắp hết hạn hoặc đã hết hạn mà chưa xử lý ở Thông báo, tính từ ngày kết thúc trong bản sao hợp đồng; mở kỳ vào ngày đọc đồng hồ ở Cho thuê). Cảnh báo hợp đồng sắp hết trước đây đặt ở Cho thuê, chuyển sang Thông báo ngày 2026-11-29 **(quyết định 29/11; Q-36)**. Việc chạy mỗi giờ và tự hỏi "hôm nay còn gì chưa làm", nên máy chủ tắt vài giờ rồi bật lại vẫn làm bù, và chạy hai lần không sinh trùng. Mọi container đặt múi giờ `Asia/Ho_Chi_Minh`.
- **Tệp:** một kho lưu trữ, mỗi dịch vụ một tiền tố và một tài khoản riêng; dịch vụ này không đọc tệp của dịch vụ khác. Tệp được sao lưu hàng đêm cùng database. Kho dùng cho máy chủ thật chọn ở kế hoạch triển khai.
- **Tải lên không cần đăng nhập** (ảnh báo sự cố): mỗi ảnh tối đa 5 MB, chỉ nhận ảnh JPEG, PNG, HEIC, tối đa 5 ảnh mỗi lần báo và 10 lần báo mỗi ngày cho một đường link. Đường link theo hợp đồng hết hiệu lực 30 ngày sau khi hợp đồng kết thúc.
- **Dọn dẹp:** sự kiện đã gửi xóa sau 7 ngày; dấu "đã xử lý" ở bên nhận xóa sau 30 ngày.
- **Ràng buộc qua nhiều dịch vụ:** không ngừng dùng được một phòng hoặc cơ sở đang có hợp đồng. Tài sản biết điều đó nhờ bản sao hợp đồng từ Cho thuê. Bản sao có thể chậm vài giây, nên Cho thuê cũng từ chối kích hoạt hợp đồng trên phòng đã ngừng dùng.
- **Máy chủ:** cả cụm (năm dịch vụ, cổng, Keycloak, PostgreSQL, RabbitMQ, kho tệp, bộ theo dõi) ước cần 6 đến 7,5 GB bộ nhớ; đây là ước lượng thô, chưa đo. Máy chủ tối thiểu 8 GB, nên dùng 16 GB. Mỗi container có giới hạn bộ nhớ.

## 7. Phần 1: mô hình dữ liệu

### 7.1 Tài sản

- **Chủ nhà:** tên, loại (chính chủ dự án hoặc chủ bên ngoài), liên hệ, tài khoản ngân hàng của chủ nhà. Tài khoản này để trả tiền cho chủ nhà ở phần 3; tài khoản thu tiền của khách cấu hình ở Tài chính (mục 8.3).
- **Cơ sở:** thuộc một chủ nhà; tên, loại (tòa apartment, villa), địa chỉ.
- **Phòng (đơn vị cho thuê):** thuộc một cơ sở; mã, tên, loại (phòng trong tòa nhà, nguyên villa), tầng, diện tích, giá thuê niêm yết, đang dùng hay ngừng.
- **Đồ đạc của phòng:** danh sách đơn giản (tên, số lượng, tình trạng), dùng làm mẫu cho biên bản bàn giao.

Villa là một đơn vị cho thuê duy nhất **(đã chốt: cho thuê nguyên căn)**. Chủ nhà gắn ở cấp cơ sở; mọi phòng trong một cơ sở thuộc cùng một chủ **(đề xuất)**.

**Dùng lại (Q-46, 2026-11-29):** chủ nhà, cơ sở và phòng đã ngừng dùng được bật lại, chỉ quản trị làm được, và phát sự kiện như mọi lần sửa; vẫn không có xóa. Dùng lại cơ sở đòi chủ nhà đang dùng; dùng lại phòng đòi cơ sở đang dùng; không dùng lại dây chuyền (dùng lại cơ sở không bật lại phòng của nó). Phòng villa vẫn chịu quy tắc một đơn vị đang dùng.

### 7.2 Cho thuê

- **Khách thuê:** họ tên, điện thoại, email, số giấy tờ, ảnh giấy tờ, ngày sinh, quốc tịch.
- **Hợp đồng:** một phòng, một khách đứng tên, danh sách người ở cùng, ngày bắt đầu, ngày kết thúc (có thể để trống nếu không thời hạn), số tiền cọc, điều khoản phí, tệp hợp đồng đã ký, trạng thái tạm trú (chưa, đã đăng ký, ngày đăng ký).
  - Trạng thái: nháp → có hiệu lực → đã báo kết thúc → chờ xử lý cọc → đã kết thúc; hoặc hủy khi còn nháp.
  - Lịch đóng tiền cấu hình được, mặc định ở cơ sở và sửa riêng được trên từng hợp đồng **(đã chốt 2026-11-28: "ngày đóng sẽ tự setting, ví dụ kể từ khi ký hợp đồng hoặc sẽ flexible")**. Xem 7.2b.
  - Cọc thu trước khi khách vào; với thuê dài hạn, cọc bằng một tháng tiền thuê và tiền thuê đóng theo từng tháng **(đã chốt)**. Hệ thống điền sẵn số cọc bằng một tháng tiền thuê và cho sửa trên từng hợp đồng.
- **Giá thuê theo giai đoạn:** giá thuê có ngày bắt đầu áp dụng, để tăng giá hoặc gia hạn không làm mất lịch sử.
- **Lịch chiếm chỗ:** mỗi dòng là một phòng, một khoảng ngày, và nguồn gốc (hợp đồng; sau này thêm booking, khóa bảo trì). Cơ sở dữ liệu có ràng buộc cấm hai dòng cùng phòng chồng khoảng ngày. Hợp đồng và dòng lịch của nó được ghi trong cùng một giao dịch.
- **Cấu hình phí:** xem 7.3.
- **Đồng hồ và chỉ số:** mỗi phòng có thể có đồng hồ điện, đồng hồ nước. Mỗi lần đọc ghi: đồng hồ, ngày đọc, chỉ số, ảnh, người đọc. Chỉ số mới không được nhỏ hơn chỉ số trước, trừ khi ghi rõ là thay đồng hồ.
- **Biên bản bàn giao:** loại (nhận phòng, trả phòng), danh sách đồ đạc kèm tình trạng, ảnh, chỉ số điện nước, ghi chú, xác nhận của khách.
- **Kỳ tính tiền:** mỗi cơ sở một kỳ mỗi tháng; trạng thái mở → đã chốt.

### 7.2b Lịch đóng tiền

Chủ dự án đã chốt ngày đóng tiền là một cài đặt, không gắn cứng. Cách tổ chức ban đầu là đề xuất của người viết; nó được sửa ngày 2026-11-29 theo tài liệu quyết định. Trong mục này, câu kèm Q-02, Q-05, Q-07, Q-16 đã được chủ dự án duyệt; câu kèm mã Q khác mang nhãn **(quyết định 29/11)**.

Mỗi hợp đồng có một lịch đóng tiền gồm ba lựa chọn. Cơ sở giữ bộ mặc định; khi tạo hợp đồng, hệ thống chép bộ mặc định vào hợp đồng và cho sửa.

| Giá trị | Lựa chọn | Mặc định của cơ sở |
|---|---|---|
| Kiểu lịch | **Ngày cố định:** hạn đóng là một ngày trong tháng (1–28, hoặc "ngày cuối tháng"), tháng tiền thuê là tháng dương lịch. **Theo ngày bắt đầu:** hạn đóng là ngày bắt đầu hợp đồng hằng tháng (vào ở ngày 16 thì hạn đóng là ngày 16), tháng tiền thuê tính từ ngày bắt đầu (16 tháng này đến 15 tháng sau) | Ngày cố định, ngày 5 |
| Tiền thuê | Trả trước (đóng cho tháng sắp ở) hoặc trả sau (đóng cho tháng đã ở) | Trả trước |
| Ngày phát hành | Một ngày trong tháng, từ 1 đến 28, dùng cho cả hai kiểu lịch. Hóa đơn có hạn đóng D được phát hành vào ngày gần nhất mang số đó mà không sau D | Ngày 26 |

- **Chỉ có hai kiểu lịch, mỗi kiểu nhân với trả trước hoặc trả sau, tổng bốn tổ hợp (quyết định 29/11; Q-01).** Bản trước coi "kiểu ngày đóng" và "tháng tiền thuê" là hai giá trị độc lập; nay chúng gộp thành một lựa chọn, vì hai tổ hợp còn lại cho ra hạn đóng nằm giữa tháng tiền thuê. Nhờ vậy mỗi hạn đóng ứng với đúng một tháng tiền thuê.
- **Lịch lưu ngày phát hành trong tháng, không lưu "số ngày trước hạn" (Q-02).** "Trước hạn 9 ngày" với hạn ngày 5 cho ra ngày 24 đến 27 tùy tháng, có tháng rơi trước cả ngày đọc đồng hồ; một ngày cố định thì mỗi tháng có đúng một ngày phát hành. Ví dụ: hạn 05/03/2027 phát hành 26/02/2027; hợp đồng đóng ngày 16 đặt ngày phát hành là 7 thì hạn 16/12 phát hành 07/12. Khi người dùng chọn kiểu "theo ngày bắt đầu", giao diện đề xuất sẵn ngày phát hành bằng ngày bắt đầu trừ 9 (nhỏ hơn 1 thì cộng 28).
- **Hợp đồng bắt đầu ngày 29, 30, 31 (quyết định 29/11; Q-03):** với kiểu "theo ngày bắt đầu", tháng tiền thuê thứ k bắt đầu ở ngày bắt đầu cộng k tháng, luôn tính từ ngày bắt đầu gốc; tháng nào thiếu ngày đó thì lấy ngày cuối tháng. Mỗi tháng tiền thuê thu trọn một tháng giá thuê, dù dài 28 hay 31 ngày.

Hệ quả:

- **Đọc đồng hồ vẫn theo cơ sở**, một ngày cho cả tòa (mặc định ngày 25, chỉ chọn 1–28), vì người vận hành đi đọc một lượt. Kỳ đọc đồng hồ và lịch đóng tiền là hai thứ tách nhau. Mọi cơ sở đều có kỳ, kể cả cơ sở không có đồng hồ như villa: kỳ đó không đòi chỉ số, người vận hành vẫn bấm chốt (quyết định 29/11; Q-10).
- **Tháng tiền thuê nào thuộc hóa đơn nào, kỳ nào (quyết định 29/11; Q-04)** tính được trước qua ba bước. Tháng tiền thuê → hạn đóng: trả trước là hạn đóng đầu tiên không trước ngày đầu của tháng tiền thuê, trả sau là hạn đóng đầu tiên sau ngày cuối của tháng tiền thuê. Hạn đóng → ngày phát hành theo bảng trên. Ngày phát hành → kỳ: kỳ gần nhất có ngày đọc không sau ngày phát hành. Vì ngày đọc và ngày phát hành đều cố định trong tháng, không kỳ nào có hai tháng tiền thuê và không tháng nào bị bỏ.
- **Mỗi hợp đồng mỗi kỳ vẫn chỉ một hóa đơn kỳ.** Hóa đơn của một hợp đồng được **tính khi chốt kỳ mà nó được gán vào**, và được **phát hành từ ngày phát hành của nó** (Q-05). Khi người vận hành chốt kỳ N, trong cùng giao dịch, Cho thuê tính bản tính kỳ N cho mọi hợp đồng được tính, bất kể lịch đóng tiền; không có việc định kỳ nào lập hóa đơn lẻ. Bản tính gồm tiền thuê của các tháng tiền thuê được gán vào kỳ N (hoặc kỳ trước mà chưa tính), điện nước của kỳ N và của các kỳ trước chưa lên hóa đơn, mỗi kỳ một nhóm dòng riêng (Q-16), và phí của các tháng dương lịch chưa tính (quyết định 29/11; Q-14).
- Mỗi bản tính mang ngày phát hành dự kiến và hạn đóng; Tài chính tạo hóa đơn nháp ngay. Nút "phát hành hàng loạt" chỉ phát hành các nháp đã tới ngày phát hành; phát hành sớm một hóa đơn thì làm từng cái, có hỏi xác nhận. Việc "hóa đơn chờ phát hành" chỉ đếm nháp đã tới ngày phát hành (Q-05).
- Khi mọi hợp đồng của một cơ sở dùng bộ mặc định, mọi hóa đơn đến ngày phát hành cùng lúc và luồng chạy đúng như mục 8.2. Khi có hợp đồng dùng lịch riêng, hóa đơn nháp của nó có từ lúc chốt kỳ và nằm chờ đến ngày phát hành của nó; màn chốt kỳ hiện các hóa đơn theo ngày phát hành. Chốt kỳ trễ thì hóa đơn phát hành trễ; không còn trường hợp "đến ngày phát hành mà chưa có kỳ nào chốt", vì hóa đơn chưa tồn tại cho đến khi kỳ chốt (Q-05).
- **Chống thu trùng (quyết định 29/11; Q-12):** mỗi dòng tiền thuê của một bản tính ghi khoảng ngày nó thu; cơ sở dữ liệu cấm hai dòng tiền thuê còn hiệu lực của cùng một hợp đồng chồng ngày. Mỗi bản tính thu tiếp từ ngày liền sau ngày cuối cùng đã tính, nên mỗi ngày ở được tính tiền thuê đúng một lần, kể cả giữa hóa đơn đầu, hóa đơn kỳ và quyết toán.
- **Sửa lịch đóng tiền của một hợp đồng đang chạy (quyết định 29/11; Q-08):** quản trị đổi được mọi giá trị, kể cả trả trước sang trả sau và kiểu lịch. Lịch mới chỉ áp dụng cho các bản tính chưa tạo; bản tính đã có, kể cả đã phát hành, giữ lịch đã lưu trong nó. Không khoảng ngày nào bị tính hai lần hay bỏ sót, vì tiền thuê luôn tính tiếp từ ngày cuối cùng đã tính: phần lệch tự thành một dòng tiền thuê chia theo ngày, ghi rõ khoảng ngày. Trước khi lưu, giao diện cho xem trước hóa đơn kế tiếp sẽ thu gì.
- Lịch nhắc đóng tiền (11b mục 3) tính theo hạn đóng của từng hóa đơn, nên không đổi.
- Dịch vụ Cho thuê giữ lịch đóng tiền và gửi hạn đóng kèm sự kiện "khoản phải thu đã tính"; Tài chính không tự suy ra hạn từ lịch. Ngoại lệ duy nhất là phát hành trễ (Q-07): lúc phát hành, Tài chính ghi hạn đóng là ngày muộn hơn giữa hạn nhận được và ngày phát hành cộng 3 ngày. Ví dụ kỳ 11 chốt trễ, phát hành 04/12: hạn là 07/12 thay vì 05/12. Hóa đơn thay thế sau khi tính lại theo cùng quy tắc.

Dữ liệu mẫu của các màn phác dùng bộ mặc định cho mọi hợp đồng.

Những câu hỏi mục này từng để mở (hóa đơn của hợp đồng có lịch riêng thuộc kỳ nào, hợp đồng bắt đầu ngày 29–31, chốt kỳ trễ, tổ hợp nào được phép, đổi trả trước sang trả sau giữa chừng, lịch của hợp đồng nhập ở 8.1b, quyết toán ở 8.5 với hợp đồng trả sau) đã có lời đáp ở các mục Q-01 đến Q-10, Q-12 và Q-29 của tài liệu quyết định ngày 2026-11-29; phần chính đã chép ở trên, chi tiết và ví dụ số nằm ở tài liệu đó.

### 7.3 Cấu hình phí

Mỗi khoản phí có một kiểu tính:

| Kiểu tính | Ví dụ | Cách tính |
|---|---|---|
| Theo đồng hồ, bậc thang | Điện theo biểu giá ngành điện | Lượng dùng chia vào các bậc, mỗi bậc một đơn giá |
| Theo đồng hồ, một giá | Nước theo khối | Lượng dùng nhân đơn giá |
| Theo đầu người | Nước khoán, rác | Số người ở nhân đơn giá |
| Cố định mỗi tháng | Internet, phí dịch vụ, gửi xe | Đơn giá nhân số lượng. Số lượng đặt trên từng hợp đồng; cơ sở cho mỗi khoản một số lượng mặc định (phí dịch vụ 1, gửi xe 0); số lượng 0 thì không có dòng **(quyết định 29/11; Q-15)** |
| Phát sinh một lần | Sửa chữa do khách, phụ thu | Nhập tay vào kỳ |

- Mọi đơn giá (bậc thang, một giá, theo đầu người, cố định) đều có ngày hiệu lực, cả ở cơ sở lẫn ở phần ghi đè của hợp đồng; đổi giá thì thêm đơn giá mới, không sửa đơn giá cũ. Một kỳ dùng đơn giá có hiệu lực tại ngày đọc cuối kỳ, không tách kỳ. Mỗi bản tính lưu đơn giá đã dùng; tính lại một kỳ cũ dùng đơn giá có hiệu lực tại ngày đọc của kỳ đó. Bỏ một khoản phí là "ngừng áp dụng từ ngày", không xóa; ghi đè của hợp đồng hết tác dụng theo **(quyết định 29/11; Q-17; bản trước chỉ cho bảng giá bậc thang có ngày hiệu lực)**.
- Khoản phát sinh thuộc một hợp đồng và một kỳ, có diễn giải, số tiền (được âm khi là giảm trừ, bắt buộc lý do) và mã sự cố tùy chọn. Có một loại phát sinh "cọc bổ sung" mà Tài chính ghi vào cọc đang giữ, không vào doanh thu (Q-21).
- Cấu hình mặc định đặt ở cấp cơ sở; từng hợp đồng có thể ghi đè (đổi kiểu tính, đổi đơn giá, bỏ khoản phí).
- Tiền thuê là một khoản riêng, lấy từ giá thuê theo giai đoạn.
- Hệ thống cho phép tách điện dùng chung thành một khoản phí dịch vụ riêng, đúng hướng quy định mới về giá điện. Hệ thống không tự kiểm tra tính hợp pháp của đơn giá; người vận hành chịu trách nhiệm về cấu hình.

### 7.4 Tài chính

- **Hóa đơn:** số hóa đơn, hợp đồng, phòng, chủ nhà, tên khách và tên phòng tại thời điểm phát hành, kỳ, các dòng, tổng, hạn đóng, mã công khai để tạo đường link.
  - Trạng thái: nháp → đã phát hành → thu một phần → đã thu đủ; quá hạn khi qua hạn mà chưa đủ. Hóa đơn nháp chưa sinh bút toán và có thể bị thay thế. Hóa đơn đã phát hành chỉ hủy được bằng cách ghi đảo, không xóa.
- **Dòng hóa đơn:** loại khoản, diễn giải, số lượng, đơn giá, thành tiền; với khoản theo đồng hồ thì kèm chỉ số đầu, chỉ số cuối.
- **Thanh toán:** số tiền, hình thức (chuyển khoản, tiền mặt), thời điểm, phân bổ vào hóa đơn nào.
- **Giao dịch ngân hàng:** dòng gốc đọc từ tệp sao kê (hoặc từ một nguồn tự động cắm thêm sau này), nguồn, mã giao dịch, số tiền, nội dung, trạng thái khớp.
- **Cọc:** theo hợp đồng; các biến động gồm nhận, trừ (kèm lý do), hoàn.
- **Chi phí:** số tiền, ngày, loại, gắn với phòng hoặc cơ sở (suy ra chủ nhà), ảnh chứng từ.
- **Sổ cái:** ghi kép, chỉ thêm. Mỗi bút toán gắn phòng, cơ sở, chủ nhà khi có. Các tài khoản tối thiểu: phải thu của khách, tiền mặt và ngân hàng, doanh thu, cọc đang giữ (nợ phải trả), tiền khách trả thừa (nợ phải trả), chi phí, và số dư mở sổ, là tài khoản đối ứng của bút toán mở sổ khi nhập hợp đồng đang chạy ở 8.1b **(quyết định 29/11; Q-32)**.
- **Số dư trả thừa:** theo hợp đồng. Tiền khách trả nhiều hơn số nợ được giữ ở đây và tự trừ vào hóa đơn kế tiếp khi phát hành; khi hợp đồng kết thúc thì hoàn cùng với cọc **(đề xuất)**. Mọi nghiệp vụ ở trên đều sinh bút toán trong cùng giao dịch.

## 8. Phần 1: các luồng nghiệp vụ

### 8.1 Khách mới vào

1. Tạo khách thuê, tạo hợp đồng nháp cho một phòng.
2. Kích hoạt hợp đồng: hệ thống ghi dòng lịch chiếm chỗ. Nếu chồng thời gian, cơ sở dữ liệu từ chối và người dùng thấy báo lỗi rõ ràng.
3. Cho thuê tính các khoản của hóa đơn đầu và gửi sang Tài chính bằng sự kiện "khoản phải thu đã tính" loại hóa đơn đầu, cùng lúc với sự kiện hợp đồng mang trạng thái "có hiệu lực"; Tài chính chỉ tạo hóa đơn từ các khoản đó, không tự tính. Hóa đơn đầu **(quyết định 29/11; Q-13)**:
   - Luôn có **dòng cọc**, một loại dòng riêng mà Tài chính ghi vào "cọc đang giữ"; không có "yêu cầu thu cọc" như một chứng từ riêng.
   - Hợp đồng trả trước: thêm tiền thuê của tháng tiền thuê chứa ngày bắt đầu (tháng dương lịch thì chia theo ngày, tháng tính từ ngày bắt đầu thì trọn tháng), cộng mọi tháng tiền thuê sau đó **mà kỳ được gán cho nó (7.2b) đã chốt lúc kích hoạt**. Ví dụ với bộ mặc định (đọc ngày 25, phát hành ngày 26), giá 7.000.000: vào 28/11 và kích hoạt 28/11, khi kỳ 11 đã chốt, thì hóa đơn đầu gồm cọc, ba ngày 28–30/11 và trọn tháng 12, vì kỳ 11 lẽ ra thu tháng 12 đã chốt rồi; cũng hợp đồng đó nhưng kích hoạt 20/11 thì hóa đơn đầu chỉ có cọc và ba ngày cuối tháng 11, tháng 12 vào hóa đơn kỳ 11.
   - Hợp đồng trả sau: chỉ có cọc, cộng các tháng tiền thuê đã kết thúc mà kỳ được gán đã chốt (chỉ xảy ra khi kích hoạt muộn).
   - Không có phí và điện nước; chúng vào hóa đơn kỳ.
   - Phát hành ngay khi Tài chính nhận, vì người vận hành đã xem các dòng trước khi bấm kích hoạt. Hạn đóng là ngày muộn hơn giữa ngày bắt đầu và ngày kích hoạt.

   Tháng không trọn tính theo số ngày ở chia số ngày của tháng đó, đếm cả ngày đầu lẫn ngày cuối (Q-11).
4. Lập biên bản nhận phòng: đồ đạc, ảnh, chỉ số điện nước đầu.
5. Việc "đăng ký tạm trú" xuất hiện trong danh sách cần chú ý cho đến khi được đánh dấu xong.

### 8.1b Đưa hợp đồng đang chạy vào hệ thống

Tòa 12 phòng đã có khách đang ở, nên cần một đường nhập riêng, không đi qua luồng khách mới **(đề xuất)**:

- Tạo hợp đồng với ngày bắt đầu thật trong quá khứ, kèm trạng thái mở đầu: số cọc đang giữ, chỉ số điện nước hiện tại, số còn nợ (nếu có), tiền thuê đã trả đến hết ngày nào.
- Hệ thống không thu lại cọc và không tạo hóa đơn đầu cho các hợp đồng này. Cho thuê phát sự kiện "số dư mở đầu được tạo, sửa" (6.5); Tài chính ghi bút toán mở sổ cho cọc đang giữ và số còn nợ, đối ứng với tài khoản "số dư mở sổ" (7.4), rồi hợp đồng tham gia chu kỳ hàng tháng từ kỳ kế tiếp. Số dư mở đầu sửa hoặc hủy được khi hợp đồng chưa có bản tính kỳ nào: Cho thuê phát lại sự kiện với phiên bản mới, Tài chính ghi đảo bản cũ rồi ghi bản mới **(quyết định 29/11; Q-32)**.
- Hợp đồng nhập có lịch đóng tiền riêng như mọi hợp đồng (7.2b), điền sẵn bộ mặc định của cơ sở. Mốc "tiền thuê đã trả đến" phải là ngày cuối của một tháng tiền thuê theo lịch đó; phần lệch người vận hành cộng vào số còn nợ mở đầu, kèm diễn giải **(quyết định 29/11; Q-09, Q-31)**. Chỉ quản trị được nhập (Q-39).
- Nhập bằng biểu mẫu từng hợp đồng là đủ cho 12 phòng; nhập hàng loạt từ tệp để lại cho người xây quyết định.
- Từ kỳ kế tiếp, hợp đồng nhập đi qua chốt kỳ, tính lại và quyết toán như mọi hợp đồng: tiền thuê thu tiếp từ ngày liền sau mốc "tiền thuê đã trả đến"; phí tháng tính từ tháng dương lịch của kỳ đầu tiên sau khi nhập, không tính lùi; điện nước kỳ đầu tính từ chỉ số mở đầu **(quyết định 29/11; Q-31, Q-33)**. Biên bản nhận phòng không bắt buộc, lập "bổ sung" sau được, ghi ngày lập thật và ghi chú **(quyết định 29/11; Q-33)**.

Các điều chốt khi xây (kế hoạch 2e, việc 2 và 3), **mặc định của nhóm xây, chờ chủ dự án duyệt**:

- **Mốc "tiền thuê đã trả đến":** bằng ngày liền trước ngày bắt đầu (chưa trả tháng nào), ngày cuối một tháng tiền thuê theo lịch của hợp đồng, hoặc đúng ngày kết thúc (tháng tiền thuê cuối dừng ở đó); không được sau ngày kết thúc khi hợp đồng có ngày kết thúc (phán quyết R2 của 2e); hợp đồng không thời hạn không có cận trên. Mốc này là T ban đầu: T của mọi hợp đồng là ngày lớn hơn giữa ngày cuối của dòng tiền thuê xa nhất đã tính và mốc này (khi số dư mở đầu còn hiệu lực), dùng chung cho chốt kỳ, tính lại, rút ngắn và quyết toán.
- **Con trỏ phí:** bỏ trống thì là tháng liền trước kỳ đang mở sớm nhất của cơ sở, hoặc tháng của kỳ mới nhất nếu cơ sở chỉ có kỳ đã chốt, hoặc tháng liền trước tháng hiện tại nếu cơ sở chưa có kỳ nào. Giá trị nhập tay không được trước giá trị mặc định đó (không thu lùi phí) và không sau tháng hiện tại (phán quyết R5 của 2e).
- **Chỉ số mở đầu:** ghi thành lần đọc nhận phòng, là mốc của kỳ đầu (Q-55). Ngày đọc không sau ngày đọc của kỳ đang mở sớm nhất mà hợp đồng phải đọc (phán quyết R4 của 2e). Sửa chỉ số mở đầu qua đường chỉ số nhận phòng chỉ quản trị làm được, vẫn phải đủ mọi đồng hồ đang dùng (phán quyết R6 của 2e).
- **Khách đứng tên** phải có điện thoại hoặc email như khi kích hoạt (Q-52; phán quyết R3 của 2e).
- **Biên bản nhận phòng bổ sung:** biên bản nhận phòng của hợp đồng nhập luôn là "bổ sung", bắt buộc ghi chú, không nhận chỉ số đồng hồ (chỉ số mở đầu là mốc tính tiền); hạng mục, ảnh, chữ ký, khóa và so sánh khi trả phòng như biên bản thường. Trả phòng không cần biên bản nhận phòng.
- **Gợi ý hoàn khi trả phòng trước mốc đã trả:** các ngày sau ngày ra đến T mà có dòng tiền thuê đã lưu thì tính theo giá trên dòng (phán quyết R5 của 2d); các ngày không có dòng nào phủ mà không sau mốc "tiền thuê đã trả đến" (tiền đã trả ngoài hệ thống) tính theo giá thuê của hợp đồng tại đầu tháng tiền thuê chứa chúng, chia theo số ngày của tháng tiền thuê, làm tròn một lần mỗi tháng. Gợi ý không thành dòng của quyết toán (phán quyết R3 của 2d).
- **Tháng tiền thuê mới trả một phần** (sửa ví dụ của Q-31 theo phán quyết R8 của nhóm xây, chờ chủ dự án xác nhận): hệ thống tự thu tiền thuê từ ngày liền sau mốc, nên tiền thuê đó không bao giờ được ghi thêm vào nợ mở đầu. Khách mới trả đến giữa một tháng tiền thuê thì mốc là **cuối** tháng tiền thuê đó và nợ mở đầu chỉ gồm phần chưa trả của tháng đó. Ví dụ giá 6.000.000, đã trả đến 15/09: mốc 30/09, nợ 16–30/09 = 6.000.000 × 15 ÷ 30 = 3.000.000; kỳ 9 thu tiền thuê tháng 10. (Cách cũ, mốc 31/08 cộng nợ 3.000.000, làm kỳ 9 thu cả tháng 9 lẫn khoản nợ: đòi 9.000.000 cho một tháng còn thiếu 3.000.000.) Chưa trả tháng nào: mốc là ngày liền trước ngày bắt đầu, nợ mở đầu không chứa tiền thuê.

Sửa và hủy số dư mở đầu (kế hoạch 2e, việc 4; Q-32), **mặc định của nhóm xây, chờ chủ dự án duyệt**:

- "Chưa có bản tính kỳ nào" được hiểu chặt hơn: hợp đồng **chưa có bản tính nào, mọi loại, kể cả bản đã hủy**, nên cũng chưa có dòng tiền thuê nào. Lý do: nâng mốc lên trên dòng tiền thuê đã lưu thì thu trùng; hạ xuống dưới thì để hở; hủy khi đã có bản tính thì T lùi về ngày bắt đầu và tính lại từ đầu.
- Chỉ sửa, hủy khi hợp đồng nhập đang có hiệu lực; đã báo trả thì hủy báo trả trước.
- Sửa kiểm như lúc nhập, theo lịch và ngày kết thúc **hiện tại** của hợp đồng, nhưng mốc "tiền thuê đã trả đến" và con trỏ phí chỉ bị kiểm khi giá trị đổi (đổi lịch sau khi nhập có thể làm mốc cũ không còn là cuối tháng tiền thuê; sửa riêng số nợ không bị chặn vì thế). Cọc của hợp đồng theo cọc đang giữ.
- Hủy: hợp đồng sang "đã hủy", bỏ dòng lịch (phòng nhập lại được ngay), chỉ số mở đầu và ảnh, biên bản nháp và tệp của nó, con trỏ phí; số dư sang "đã hủy". Có biên bản đã khóa (chứng cứ đã ký) thì không hủy được. Còn khoản phát sinh thì không hủy được, xóa khoản trước (phán quyết R10: khoản của hợp đồng đã hủy không lên hóa đơn nào). Lần đọc kỳ đã nhập ở kỳ đang mở được giữ; với hợp đồng sau trên phòng chúng là lần đọc của khách trước, phải nhập lại.
- Phát lại toàn bộ (Q-38) gồm mọi số dư mở đầu, cả bản đã hủy, với phiên bản đang lưu.

### 8.2 Chu kỳ hàng tháng

Mỗi cơ sở cấu hình ngày đọc đồng hồ (mặc định ngày 25) và một lịch đóng tiền mặc định (7.2b; mặc định phát hành ngày 26, hạn đóng ngày 5 tháng sau; "ngày 26" là một cài đặt lưu đúng như vậy, không suy ra từ "số ngày trước hạn", Q-02). Các bước dưới đây tả trường hợp mọi hợp đồng dùng bộ mặc định. Hợp đồng có lịch riêng đi qua bước 3 và 4 cùng lúc với mọi hợp đồng khác, khi kỳ chốt, còn bước 5 và 6 thì từ ngày phát hành của chính nó (Q-05).

1. Đến ngày đọc: Cho thuê mở kỳ, danh sách cần chú ý nhắc đọc đồng hồ. Người vận hành nhập chỉ số từng phòng trên điện thoại, kèm ảnh.
2. Người vận hành chốt kỳ. Hệ thống không cho chốt khi còn phòng đang có hợp đồng mà thiếu chỉ số bắt buộc. Kỳ chốt theo thứ tự: chốt kỳ N đòi kỳ N−1 đã chốt; chốt sớm hay muộn so với ngày đọc đã cài đều được **(quyết định 29/11; Q-10)**.
3. Trong cùng giao dịch với việc chốt, Cho thuê tính bản tính của mọi hợp đồng được tính, bất kể lịch đóng tiền (Q-05), và phát mỗi bản tính một sự kiện "khoản phải thu đã tính". Mỗi bản tính có một mã cố định, sinh một lần cho mỗi bộ (hợp đồng, loại, kỳ), loại là hóa đơn đầu, kỳ hoặc quyết toán; hai loại hóa đơn đầu và quyết toán để trống kỳ. Mỗi lần tính lại tăng số lần tính. Khóa xử lý ở Tài chính là (mã bản tính, số lần tính), tức (hợp đồng, loại, kỳ, số lần tính); mỗi khóa chỉ được xử lý một lần **(quyết định 29/11; Q-06; bản trước chỉ có khóa (hợp đồng, kỳ, số lần tính))**.
4. Tài chính tạo hóa đơn nháp. Người vận hành xem lại rồi phát hành hàng loạt các nháp đã tới ngày phát hành **(đề xuất: có bước xem lại trước khi gửi, vì sai chỉ số là nguồn tranh chấp chính)**.

Hợp đồng nào được tính: hợp đồng "có hiệu lực" hoặc "đã báo kết thúc" có ít nhất một khoản chưa tính (tháng tiền thuê được gán vào kỳ này trở về trước, điện nước của phòng, hoặc tháng phí) **(quyết định 29/11; Q-22)**, trừ hai trường hợp chủ dự án đã duyệt: hợp đồng đã báo trả phòng mà tiền thuê đã tính đến ngày ra, hoặc ngày ra trước ngày phát hành của hóa đơn kỳ đó, thì không có hóa đơn kỳ và mọi khoản còn lại dồn vào quyết toán (Q-23); hợp đồng đã qua ngày kết thúc mà chưa gia hạn, chưa báo trả thì bị kỳ bỏ qua (Q-25, xem 8.4).

Sửa sai **(đề xuất)**:

- **Trước khi phát hành:** người vận hành sửa chỉ số hoặc khoản phát sinh của một hợp đồng và bấm tính lại. Cho thuê phát sự kiện với số lần tính tăng thêm một; Tài chính thay hóa đơn nháp cũ bằng bản mới. Không cần mở lại cả kỳ. Khi một thao tác khác đổi dữ liệu của hợp đồng (giai đoạn giá, ghi đè phí, lịch, số người, gia hạn), Cho thuê tự tính lại mọi bản tính chưa phát hành của hợp đồng đó trong cùng giao dịch **(quyết định 29/11; Q-30)**. Tính lại không bao giờ thu hẹp dòng tiền thuê đã lưu vì ngày ra của hợp đồng đã báo trả; chỉ phí tháng chia đến ngày ra, còn các ngày tiền thuê sau ngày ra hiện thành gợi ý hoàn ở quyết toán (8.5 bước 3) (đề xuất, kế hoạch 2d, phán quyết R3: mặc định của nhóm xây, chủ dự án chưa duyệt).
- **Sau khi phát hành:** cũng thao tác tính lại đó, nhưng chỉ quản trị làm được (Q-39) và bắt buộc nhập lý do **(quyết định 29/11; Q-30)**. Tài chính ghi đảo hóa đơn đã phát hành và tạo hóa đơn nháp mới; tiền đã thu của hóa đơn cũ chuyển thành số dư trả thừa của hợp đồng và tự trừ vào hóa đơn mới.
- Tại mọi thời điểm, mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực.

Tính cho tháng không trọn **(đề xuất; cách đếm ngày và làm tròn theo Q-11, chủ dự án duyệt 29/11)**:

- Tiền thuê, phí cố định, phí theo đầu người: nhân với số ngày ở chia số ngày của tháng. Số ngày ở đếm cả ngày đầu lẫn ngày cuối; "tháng" là tháng dương lịch, hoặc tháng tiền thuê với kiểu lịch theo ngày bắt đầu. Ví dụ: 7.000.000 × 22 ÷ 31 = 4.967.741,94, làm tròn thành 4.967.742 ₫.
- Khoản theo đồng hồ: tính đúng lượng dùng thực tế. Ngưỡng các bậc thang không chia theo ngày. Khi nhiều kỳ dồn vào một lần thu (thu bù, quyết toán), mỗi kỳ là một nhóm dòng riêng, tính bậc thang riêng với ngưỡng đầy đủ; cách này không bao giờ làm khách trả nhiều hơn so với gộp (Q-16).
5. Thông báo gửi đường link hóa đơn cho khách có email. Với Zalo, phần 1 cung cấp nút sao chép tin nhắn và đường link để người vận hành tự gửi.
6. Qua hạn đóng: hóa đơn chuyển quá hạn, xuất hiện trong danh sách cần chú ý.

Nội dung một hóa đơn tháng: tiền thuê theo lịch đóng tiền của hợp đồng (trả trước thì là tháng sắp ở, trả sau thì là tháng vừa ở), cộng điện, nước của kỳ đọc đồng hồ vừa chốt và phí của tháng dương lịch chứa ngày đọc của kỳ đó, cùng các kỳ và các tháng trước nếu còn sót chưa tính (7.2b). Trả trước hay trả sau là một cài đặt (7.2b); mặc định trả trước là đề xuất của người viết.

### 8.3 Thu tiền

- Trang hóa đơn công khai (không cần đăng nhập, truy cập bằng mã ngẫu nhiên khó đoán) hiển thị các dòng, tổng, số còn nợ và mã QR chuyển khoản có sẵn số tiền và nội dung.
- Mọi khoản thu chuyển về một tài khoản ngân hàng của chủ dự án **(đã chốt)**. Dữ liệu cho phép mỗi cơ sở trỏ về một tài khoản nhận tiền riêng, để phần 3 không phải sửa nền **(đề xuất)**; phần 1 chỉ cấu hình và đối soát một tài khoản.
- Trước khi xây phần nạp sao kê, cần một tệp sao kê mẫu từ ngân hàng của chủ dự án để biết định dạng. Tên ngân hàng chưa được cung cấp.
- Nội dung chuyển khoản là mã hóa đơn ngắn, không dấu, không quá 19 ký tự.
- Không dùng bên trung gian báo biến động số dư ở giai đoạn này **(đã chốt; chủ dự án sẽ cân nhắc lại sau)**. Mã QR do hệ thống tự sinh theo chuẩn VietQR. Tiền về được đưa vào hệ thống bằng hai cách:
  - **Nạp tệp sao kê:** người vận hành tải tệp sao kê từ ngân hàng rồi nạp lên. Hệ thống đọc từng dòng tiền vào và chạy quy tắc khớp bên dưới. Định dạng tệp khác nhau theo ngân hàng, nên phần đọc tệp nằm sau một lớp trung gian, mỗi ngân hàng một bộ đọc; bộ đọc đầu tiên được viết khi biết tên ngân hàng **(đề xuất)**.
  - **Ghi tay:** người vận hành bấm ghi nhận đã thu cho một hóa đơn (chuyển khoản hoặc tiền mặt).
- Nguồn giao dịch ngân hàng là một lớp trung gian trong mã. Sau này có thể cắm thêm nguồn tự động (dịch vụ báo biến động số dư hoặc API trực tiếp của ngân hàng) mà không sửa logic khớp.
- Quy tắc khớp: nội dung chứa đúng một mã hóa đơn và số tiền bằng số còn nợ thì tự ghi nhận thanh toán. Mọi trường hợp khác (thiếu, thừa, không có mã, nhiều mã) vào hàng "cần đối soát" để người vận hành gán tay.
- Khi gán tay: trả thiếu thì hóa đơn chuyển "thu một phần"; trả thừa thì phần dư vào số dư trả thừa của hợp đồng; tiền không thuộc khách nào thì đánh dấu "không liên quan" và không sinh bút toán doanh thu.
- Mỗi giao dịch ngân hàng chỉ được xử lý một lần, nhận diện bằng số tham chiếu giao dịch trong sao kê; nếu sao kê không có số tham chiếu thì dùng tổ hợp ngày giờ, số tiền và nội dung. Nạp lại cùng một tệp, hoặc hai tệp có khoảng thời gian chồng nhau, không tạo ra khoản thu trùng.
- Một hóa đơn đã được ghi tay là đã thu, sau đó dòng sao kê tương ứng được nạp vào: dòng đó vào hàng "cần đối soát" để người vận hành xác nhận là cùng một khoản, không tự ghi thêm lần nữa.
- Thu tiền mặt: người vận hành ghi tay một khoản thanh toán.

### 8.4 Gia hạn và tăng giá

- Gia hạn: lùi ngày kết thúc của hợp đồng và dòng lịch tương ứng, vẫn chịu ràng buộc chống chồng.
- Tăng giá: thêm một giai đoạn giá thuê mới có ngày áp dụng. Ngày áp dụng phải là ngày đầu của một tháng tiền thuê của hợp đồng (ngày 1 với tháng dương lịch, ngày 16 với hợp đồng tính từ ngày 16), nên không tháng nào có hai giá. Chỉ quản trị thêm giai đoạn giá. Ngày áp dụng trong quá khứ được phép; hệ thống liệt kê các bản tính bị ảnh hưởng, không tự tính lại (Q-20).
- Tăng giá không tự thu thêm cọc. Muốn thu thì thêm một khoản phát sinh loại "cọc bổ sung" vào hóa đơn kế tiếp; Tài chính ghi nó vào cọc đang giữ, không vào doanh thu (Q-21).
- Hợp đồng còn 30 ngày là hết hạn: xuất hiện trong danh sách cần chú ý. Thông báo tự tính việc này từ ngày kết thúc trong bản sao hợp đồng **(quyết định 29/11; Q-36)**.
- Hợp đồng qua ngày kết thúc mà không gia hạn, không báo trả (Q-25): giữ trạng thái "có hiệu lực", không tự gia hạn, dòng lịch vẫn kết thúc ở ngày kết thúc. **Không tính tiền thuê sau ngày kết thúc**: từ ngày sau ngày kết thúc, hợp đồng bị kỳ bỏ qua, điện nước và phí tích lại. Việc cần chú ý chuyển từ "sắp hết hạn" sang "đã hết hạn, chưa xử lý" và ở lại cho đến khi người vận hành gia hạn hoặc báo trả với ngày ra thật; khi đó các khoản tích lại được thu ở hóa đơn kế tiếp hoặc ở quyết toán.
- Rút ngắn ngày kết thúc được, nhưng không sớm hơn hôm nay và không sớm hơn ngày cuối cùng đã tính tiền thuê; kết thúc sớm hơn nữa phải đi qua báo trả phòng **(quyết định 29/11; Q-26)**.

### 8.5 Khách trả phòng

1. Ghi nhận báo trả phòng và ngày ra.
2. Ngày ra: lập biên bản trả phòng, so với biên bản nhận phòng, đọc chỉ số cuối. Biên bản khóa sau khi khách ký; khách vắng mặt thì người vận hành khóa với ghi chú "khách không ký" **(quyết định 29/11; Q-29, Q-48)**.
3. Cho thuê tính quyết toán, một quy tắc cho cả hợp đồng trả trước lẫn trả sau **(quyết định 29/11; Q-29)**: tiền thuê từ ngày liền sau ngày cuối cùng đã tính đến ngày ra, chia theo ngày ở tháng không trọn; điện nước của mọi kỳ chưa lên hóa đơn và của đoạn từ lần đọc gần nhất đến chỉ số ngày ra, mỗi kỳ và đoạn cuối là một nhóm dòng riêng, tính bậc thang riêng (Q-16); phí của các tháng chưa tính đến tháng chứa ngày ra, chia theo ngày; các khoản bồi thường và dòng nhập tay.
   - Hợp đồng đã báo trả phòng mà tiền thuê đã tính đến ngày ra, hoặc ngày ra trước ngày phát hành của hóa đơn kỳ, thì không có hóa đơn kỳ đó; điện nước và phí của kỳ dồn vào quyết toán (Q-23).
   - Trả phòng trước hạn (Q-24): hệ thống **không** tự tính phạt và **không** tự hoàn tiền thuê đã thu cho những ngày không ở. Màn quyết toán hiện tiền thuê đã thu đến ngày nào, số ngày chưa ở và số tiền nếu chia theo ngày; người vận hành tự thêm dòng "hoàn" (số điền sẵn, sửa được) hoặc dòng "phạt", cả hai bắt buộc lý do. Không ràng buộc số ngày báo trước; hệ thống lưu ngày báo để đối chiếu.
   - Tiền thuê đã tính không bao giờ bị thu hẹp vì ngày ra: báo trả hay sửa ngày ra tự tính lại bản tính chưa phát hành, nhưng dòng tiền thuê đã có (kể cả các ngày sau ngày ra) giữ nguyên, chỉ phí tháng chia lại đến ngày ra; quyết toán hiện số gợi ý hoàn cho các ngày sau ngày ra, tính theo giá ghi trên từng dòng tiền thuê đã lưu, và người vận hành quyết định (đề xuất, kế hoạch 2d, phán quyết R3 và R5: mặc định của nhóm xây, chủ dự án chưa duyệt).
4. Người vận hành chốt quyết toán. Chốt bị chặn khi biên bản trả phòng chưa khóa, hoặc khi hợp đồng còn bản tính kỳ đã tạo mà chưa phát hành (người vận hành phát hành nó trước, sớm hơn ngày phát hành cũng được) **(quyết định 29/11; Q-29)**. Chốt cũng bị chặn khi phòng có đồng hồ đang dùng mà thiếu chỉ số trả phòng, hoặc khi kỳ đang mở của cơ sở đã có chỉ số của hợp đồng, bất kể ngày đọc (chốt kỳ đó trước, để chỉ số không bị bỏ rơi hay bị đếm hai lần khi tính lại quyết toán) (đề xuất, kế hoạch 2d việc 6 và đợt sửa sau rà soát toàn nhánh). Bản tính kỳ của hợp đồng đang bị đánh dấu "cần tính lại" (ví dụ hóa đơn kỳ đã phát hành với phí trọn tháng, rồi khách báo trả giữa tháng đó) **không** chặn chốt; màn quyết toán chỉ cảnh báo để người vận hành tính lại hóa đơn đó hoặc thêm dòng điều chỉnh (đề xuất, phán quyết R11: mặc định của nhóm xây; chủ dự án quyết có thành điều kiện chặn không). Chốt cũng bị chặn khi chỉ số không tính được: chỉ số trả phòng (hay chỉ số kỳ chưa lên hóa đơn) nhỏ hơn mốc trước của nó; đoạn cuối có lượng dùng mà khoản tính theo đồng hồ đó không có đơn giá tại ngày ra; các đoạn điện nước của một đồng hồ không nối nhau (đề xuất, kế hoạch 2d việc 7). Màn quyết toán liệt kê mọi điều kiện còn chặn trước khi người vận hành bấm chốt, và chốt kiểm lại tất cả. Trong cùng một giao dịch, Cho thuê đóng dòng lịch ở ngày ra (phòng trống từ hôm sau, không chờ hoàn cọc), chuyển hợp đồng sang "chờ xử lý cọc" và phát sự kiện "khoản phải thu đã tính" loại quyết toán cùng sự kiện hợp đồng mang trạng thái mới. Bản tính quyết toán được tạo cả khi không có dòng nào (Q-36). Sau khi chốt quyết toán, hợp đồng không còn bản tính kỳ nào; khoản phát sinh quyết toán đã thu được đánh dấu, không lên bản tính nào khác và không sửa được nữa (đề xuất, kế hoạch 2d việc 7). Dòng nhập tay sau khi chốt: chỉ quản trị sửa, rồi tính lại quyết toán kèm lý do (Q-30, Q-39). Sửa dữ liệu mà quyết toán đã dùng (chỉ số của các kỳ dồn vào quyết toán, mốc của đoạn cuối) theo cùng quy tắc với hóa đơn kỳ: quyết toán đã phát hành thì chỉ quản trị sửa được, và quyết toán chỉ bị đánh dấu "cần tính lại", không tự tính lại (đề xuất, kế hoạch 2d việc 7). Hợp đồng đã kết thúc (cọc đã xử lý xong) thì quyết toán không tính lại được nữa, dòng nhập tay cũng không sửa được (đề xuất, kế hoạch 2d việc 7, phán quyết R8).
   - Hủy báo trả phòng xóa mọi dòng nhập tay của quyết toán chưa chốt, để dòng hoàn tính cho ngày ra cũ không hiện lại ở lần báo trả sau (đề xuất, kế hoạch 2d việc 7, phán quyết R7; chờ chủ dự án duyệt).
   - Biên bản trả phòng đã khóa (khách đã trả phòng, biên bản là chứng cứ) thì **không hủy được** báo trả; khách ở tiếp thì chốt quyết toán rồi làm hợp đồng mới. Ngược lại, biên bản trả phòng chỉ khóa được khi hợp đồng còn "đã báo trả". Hủy được thì các chỉ số trả phòng (và ảnh đồng hồ của chúng) bị bỏ; biên bản trả phòng còn nháp được giữ (hạng mục, ảnh, chữ ký) để lần báo trả sau dùng lại: sửa ngày lập và nhập lại chỉ số. Nhờ vậy lần báo trả sau không bao giờ dùng chỉ số cũ thấp hơn chỉ số kỳ mới, cũng không kẹt vì biên bản cũ đã khóa (đề xuất, đợt sửa sau rà soát toàn nhánh 2d, phán quyết R10: mặc định của nhóm xây; chờ chủ dự án duyệt).
5. Tài chính tạo hóa đơn cuối, phát hành ngay khi nhận **(quyết định 29/11; Q-29)**, và phiếu xử lý cọc: cọc trừ số còn nợ và bồi thường, còn lại hoàn cho khách (hoặc khách đóng thêm nếu thiếu).
6. Người vận hành ghi nhận đã hoàn cọc (hoặc khách đóng đủ phần thiếu). Tài chính phát sự kiện "cọc đã xử lý xong"; Cho thuê nhận và chuyển hợp đồng sang đã kết thúc. Chỉ chuyển từ "chờ xử lý cọc"; ngày cọc xử lý xong được lưu trên hợp đồng (ngày kết thúc thật, giữ ngày của tin đầu). Tin cho hợp đồng không có hay ở trạng thái khác (kể cả "đã báo kết thúc", tức tin đến trước khi chốt quyết toán) bị bỏ qua kèm một dòng cảnh báo chỉ có mã, không lỗi, không thử lại; tin đến sau khi đã kết thúc không đổi gì. Ngày xử lý cọc trước ngày ra hay sau hôm nay, hoặc quyết toán còn đánh dấu cần tính lại: vẫn kết thúc, kèm cảnh báo (đề xuất, kế hoạch 2d việc 8, 9, phán quyết R9: mặc định của nhóm xây, chủ dự án chưa duyệt). Vì tin đến sớm bị bỏ, "phát lại toàn bộ" của Tài chính (kế hoạch 3) phải phát lại "cọc đã xử lý xong" cho mọi cọc đã xử lý.

### 8.6 Danh sách cần chú ý

Một màn hình gom mọi việc đang chờ: đến ngày đọc đồng hồ, kỳ chưa chốt, hóa đơn chờ phát hành, hóa đơn quá hạn, tiền về cần đối soát, hợp đồng sắp hết hạn, cọc chờ hoàn, tạm trú chưa đăng ký. Việc tự biến mất khi điều kiện không còn.

### 8.7 Tổng quan

Theo cơ sở và toàn bộ: số phòng đang thuê và đang trống, doanh thu đã thu trong tháng, công nợ, chi phí trong tháng.

## 9. Ràng buộc

- Một người phát triển và vận hành.
- Dùng được trên điện thoại tại hiện trường, kể cả khi mạng chậm.
- Dữ liệu cá nhân của khách (giấy tờ, ảnh) chỉ truy cập được khi đã đăng nhập; đường link ảnh có thời hạn.
- Trang hóa đơn công khai chỉ hiện tên khách, tên phòng và nội dung hóa đơn.

## 10. Những điểm pháp lý chưa xác minh

Các điểm này không chặn việc xây phần 1, nhưng chủ dự án nên hỏi kế toán hoặc luật sư:

- Ngưỡng và cách tính thuế cho thuê năm 2026 (các nguồn nêu 500 triệu và 1 tỷ đồng, mâu thuẫn nhau); thuế cho lưu trú ngắn ngày.
- Nghĩa vụ hóa đơn điện tử.
- Cách tính giá điện cho người thuê theo Nghị định 133/2026.
- Quy định về việc giữ tiền hộ chủ nhà (liên quan phần 3).
- Nghĩa vụ bảo vệ dữ liệu cá nhân khi lưu ảnh giấy tờ của khách.
- Quy định khai báo tạm trú cho khách thuê là người nước ngoài.

Cần tra cứu kỹ thuật trước khi dùng, người viết chưa xác minh:

- Giới hạn độ dài nội dung chuyển khoản trong mã VietQR. Con số 19 ký tự ở mục 8.3 chưa có nguồn.
- Ngân hàng có thêm chữ vào đầu hoặc cắt bớt nội dung chuyển khoản không; điều này quyết định quy tắc khớp "chứa đúng một mã hóa đơn" có chạy được không.
- Số hiệu "Nghị định 133/2026" ở trên: người viết chưa đối chiếu với văn bản gốc.

## 11. Thứ tự xây và phần để lại cho người xây

Kế hoạch xây đầu tiên chỉ gồm hạ tầng và các dịch vụ backend của phần 1, kiểm chứng qua API và kiểm thử tự động. Giao diện quản trị và trang hóa đơn công khai được xây sau khi có tài liệu thiết kế giao diện, bằng một kế hoạch riêng **(theo thứ tự chủ dự án đã chốt: thiết kế hệ thống trước, giao diện sau)**.

Để lại cho người xây:


- Cấu trúc bảng, kiểu dữ liệu, chỉ mục cụ thể.
- Hình dạng API và cách đặt tên.
- Thư viện phía giao diện (quản lý trạng thái, biểu mẫu, bảng).
- Chiến lược kiểm thử. Gợi ý: kiểm thử tích hợp với PostgreSQL và RabbitMQ thật chạy trong container, đặc biệt cho ràng buộc chống chồng lịch, tính bậc thang, khớp thanh toán và xử lý sự kiện trùng.
- Chi tiết Docker Compose, máy chủ chuyển tiếp, sao lưu.
- Cách sinh số hóa đơn và mã chuyển khoản, miễn là thỏa giới hạn 19 ký tự không dấu.
- Bố cục và luồng màn hình: sẽ có tài liệu thiết kế giao diện riêng.

## 11b. Bổ sung sau vòng nghiên cứu thứ tư (đã chốt cả tám mục)

Chủ dự án đã đồng ý cả tám mục dưới đây ("1 đến 8 đi"). Cách xếp vào các phần ở cuối mục là đề xuất của người viết.

| # | Đề xuất | Thuộc dịch vụ | Vì sao |
|---|---|---|---|
| 1 | Tổng quan có tỷ lệ thu và công nợ chia theo tuổi nợ (1–15, 16–30, trên 30 ngày) | Tài chính | Các nguồn coi đây là số cần thấy đầu tiên |
| 2 | Lịch phòng dạng dòng thời gian, xem được 1, 3, 6 tháng | Cho thuê | Khách ở dài cần nhìn nhiều tháng; dùng chung cho booking ngắn hạn ở phần 2 |
| 3 | Lịch nhắc đóng tiền cấu hình được: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày | Thông báo | Nhắc sớm và nhắc lại là cách thu đúng hạn được khuyên nhiều nhất |
| 4 | Cảnh báo chỉ số bất thường so với các kỳ trước, ngay khi nhập và khi xem lại hóa đơn | Cho thuê | Sai chỉ số là nguồn tranh chấp chính |
| 5 | Đọc chỉ số từ ảnh đồng hồ để đối chiếu với số nhập tay | Cho thuê | Một sản phẩm Việt Nam đã làm; giảm nhập sai. Cần thử độ chính xác trước |
| 6 | Biên bản bàn giao: ảnh theo từng khu vực có dấu thời gian, khách ký trên màn hình, khóa sau khi ký, so sánh nhận và trả cạnh nhau | Cho thuê | Là bằng chứng khi trừ cọc |
| 7 | Tạo tệp hợp đồng từ mẫu, điền sẵn thông tin khách và phòng | Cho thuê | Người dùng phần mềm khác phàn nàn phải làm tay từng phòng |
| 8 | Khách báo sự cố kèm ảnh qua đường link, theo dõi trạng thái xử lý | Bảo trì (`maintenance-service`) | Tính năng chung của mọi sản phẩm cùng loại; hiện chưa có trong bốn phần |

Cách xếp **(đề xuất)**:

- **Mục 1, 2, 3, 4, 6, 7:** thuộc phần 1, bổ sung vào mục tiêu ở mục 3.
- **Mục 5 (đọc chỉ số từ ảnh):** làm sau khi phần 1 chạy thật, bắt đầu bằng một đợt thử độ chính xác trên ảnh đồng hồ thật của tòa nhà. Số đọc từ ảnh chỉ dùng để đối chiếu; số người nhập là số chính thức.
- **Mục 8 (báo sự cố và bảo trì):** thành phần 1b, xây ngay sau phần 1 và trước phần 2, vì phần 2 (dọn phòng, bảo trì villa) dùng lại nó.

### Phần 1b: báo sự cố và bảo trì

- **Dịch vụ riêng:** `maintenance-service`. Nó không dùng chung giao dịch với hợp đồng hay tiền, nên tách ra không tạo giao dịch phân tán.
- **Khách báo sự cố:** qua một đường link riêng của từng hợp đồng, không cần đăng nhập. Khách chọn loại (điện, nước, máy lạnh, đồ đạc, khác), mô tả, đính kèm tối đa 5 ảnh.
- **Trạng thái:** mới nhận → đã giao → đang xử lý → đã xong; khách xem được trạng thái qua cùng đường link.
- **Người vận hành:** danh sách sự cố theo cơ sở và trạng thái, giao cho người xử lý (ghi tên và điện thoại, chưa cần tài khoản), ghi chi phí và ảnh sau khi sửa.
- **Chi phí sửa chữa:** khi đóng sự cố có chi phí, dịch vụ phát sự kiện để Tài chính ghi một khoản chi gắn với phòng. Nếu lỗi do khách, người vận hành thêm một khoản phát sinh vào kỳ tính tiền của hợp đồng.
- **Lịch sử theo phòng:** mọi sự cố của một phòng xem được ở một chỗ, để nhận ra hỏng lặp lại.
- **Việc cần chú ý:** sự cố mới và sự cố quá 3 ngày chưa xong xuất hiện trong danh sách chung.

### Hướng tới ứng dụng cho người thuê

Chủ dự án có thể làm ứng dụng cho người thuê trong tương lai. Phần 1 vẫn chưa có tài khoản cho khách, nhưng thiết kế giữ sẵn chỗ:

- Các chức năng dành cho khách (xem hóa đơn, báo sự cố, xem trạng thái) nằm trên một nhóm đường dẫn riêng ở cổng, tách khỏi nhóm của người vận hành.
- Mỗi khách thuê là một bản ghi riêng có số điện thoại, nên sau này gắn được với một tài khoản đăng nhập mà không phải đổi dữ liệu.
- Vai trò khách thuê đã khai báo sẵn trong Keycloak, bắt đầu dùng khi làm ứng dụng; các đường link công khai hiện tại vẫn dùng song song.

## 11c. Phác thảo giao diện

Bản phác 33 màn hình nằm ở https://claude.ai/artifact/8M45WHpGXYdx7cdSEaFChJ (riêng tư, chỉ chủ dự án mở được). Dữ liệu trong đó là mẫu, lấy từ một kịch bản chung ở `docs/man-hinh/du-lieu-mau.md`; mỗi màn có tài liệu riêng trong `docs/man-hinh/`, mỗi nghiệp vụ có tài liệu trong `docs/nghiep-vu/`; phong cách (màu, chữ) là đề xuất của người viết.

| # | Màn hình | Thiết bị | Dịch vụ cấp dữ liệu |
|---|---|---|---|
| 1 | Tổng quan và việc cần chú ý | Máy tính | Tài chính, Cho thuê, Thông báo |
| 2 | Cơ sở và phòng | Máy tính | Tài sản, Cho thuê, Tài chính |
| 3 | Chốt kỳ và hóa đơn nháp | Máy tính | Cho thuê, Tài chính |
| 4 | Đọc đồng hồ | Điện thoại | Cho thuê |
| 5 | Hóa đơn gửi khách (công khai) | Điện thoại | Tài chính |
| 6 | Lịch phòng | Máy tính | Cho thuê |
| 7 | Khách báo sự cố (công khai) | Điện thoại | Bảo trì |
| 8 | Sự cố và bảo trì | Máy tính | Bảo trì |
| 9 | Tạo hợp đồng | Máy tính | Cho thuê, Tài sản |
| 10 | Thu tiền và đối soát | Máy tính | Tài chính |
| 11 | Cài đặt phí, chu kỳ, lịch nhắc | Máy tính | Cho thuê, Thông báo, Tài chính |
| 12 | Biên bản trả phòng, so sánh nhận và trả | Máy tính | Cho thuê |
| 13 | Quyết toán trả phòng | Máy tính | Cho thuê, Tài chính |
| 14 | Chi phí | Máy tính | Tài chính |
| 15 | Danh sách hợp đồng | Máy tính | Cho thuê |
| 16 | Chi tiết hợp đồng, gia hạn và tăng giá | Máy tính | Cho thuê, Tài chính |
| 17 | Nhập hợp đồng đang chạy | Máy tính | Cho thuê, Tài chính |
| 18 | Biên bản nhận phòng | Máy tính | Cho thuê |
| 19 | Chi tiết hóa đơn (người vận hành) | Máy tính | Tài chính, Thông báo |
| 20 | Kết quả nạp sao kê | Máy tính | Tài chính |
| 21 | Sửa cơ sở, phòng và đồ đạc | Máy tính | Tài sản |
| 22 | Chủ nhà | Máy tính | Tài sản, Tài chính |
| 23 | Khách thuê | Máy tính | Cho thuê, Tài chính |
| 24 | Chi tiết sự cố | Máy tính | Bảo trì |
| 25 | Khách xem trạng thái sự cố (công khai) | Điện thoại | Bảo trì |
| 26 | Tổng quan | Điện thoại | Tài chính, Cho thuê, Thông báo |
| 27 | Thu tiền | Điện thoại | Tài chính |
| 28 | Ghi thu bằng tay (hộp thoại) | Cả hai | Tài chính |
| 29 | Sổ cái (chỉ xem, có bút toán ghi đảo) | Máy tính | Tài chính |
| 30 | Trạng thái lỗi và trống (mẫu dùng chung) | Máy tính | Mọi dịch vụ |
| 31 | Biên bản bàn giao | Điện thoại | Cho thuê |
| 32 | Ghi khoản chi (hộp thoại) | Cả hai | Tài chính |
| 33 | Báo trả phòng (hộp thoại) | Cả hai | Cho thuê |

Thanh điều hướng có 9 mục. "Sổ cái" mở từ mục Thu tiền và đối soát. "Khách thuê" là một thẻ trong mục Hợp đồng; "Chủ nhà" và "Sửa cơ sở" mở từ mục Cơ sở và phòng **(đề xuất)**. Màn đăng nhập do Keycloak cung cấp, không vẽ riêng.

Các màn hình cho biết API cần trả về những gì. Kế hoạch xây backend dùng bảng này để kiểm tra không thiếu dữ liệu cho màn nào.

## 12. Bố cục kho mã (đề xuất)

```
/services
  /gateway
  /property-service
  /leasing-service
  /finance-service
  /notification-service
  /maintenance-service
/libs
  /events        định nghĩa sự kiện dùng chung
  /common        bảng chờ gửi, chống trùng, hàng đợi lỗi, lưu tệp, bảo mật
/web             giao diện React
/infra           Docker Compose, Keycloak, RabbitMQ, PostgreSQL, theo dõi
/docs
```
