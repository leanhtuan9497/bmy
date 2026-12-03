# 11. Cài đặt phí, chu kỳ, lịch nhắc

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Settings.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị (sửa); nhân viên (chỉ xem) |
| Dịch vụ cấp dữ liệu | Cho thuê (phí, biểu giá, ngày đọc đồng hồ, lịch đóng tiền mặc định, mẫu hợp đồng), Thông báo (lịch nhắc, mẫu tin nhắn), Tài chính (tài khoản nhận tiền) |
| Nghiệp vụ liên quan | [Cấu hình phí và lịch nhắc](../nghiep-vu/11-cau-hinh-phi-va-lich-nhac.md), [Chu kỳ hàng tháng](../nghiep-vu/03-chu-ky-hang-thang.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Đặt các giá trị mặc định của một cơ sở: thu những khoản phí nào và tính ra sao, ngày đọc đồng hồ, lịch đóng tiền mặc định, nhắc đóng tiền vào những mốc nào, dùng mẫu văn bản nào. Mọi hợp đồng của cơ sở lấy mặc định từ đây; từng hợp đồng có thể ghi đè. Riêng lịch đóng tiền được chép vào hợp đồng lúc tạo, nên sửa ở đây chỉ áp cho hợp đồng mới. Sai ở màn này thì sai trên mọi hóa đơn của kỳ sau, nên chỉ quản trị được sửa.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Cài đặt" trên thanh điều hướng.
- Đi tới: không có liên kết ra ngoài. Các nút "Sửa", "Sửa mẫu", "Thêm khoản phí" mở biểu mẫu tại chỗ (chưa vẽ).

## Hiển thị

Giá trên màn là giá mẫu: xem mục 2 và 3 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Bộ chọn cơ sở | Bản sao cơ sở từ Tài sản | Apartment 12 phòng, Villa 3 phòng ngủ; cài đặt là của cơ sở đang chọn |
| Các khoản phí: tên, kiểu tính, đơn giá, ghi chú | Cho thuê: cấu hình phí cấp cơ sở | Bốn khoản: điện, nước, phí dịch vụ, gửi xe |
| Biểu giá điện bậc thang: bậc, từ, đến, đơn giá, ngày hiệu lực | Cho thuê: bảng giá bậc thang | Kèm dòng "Giá mẫu để minh họa, không phải biểu giá thật"; ngày hiệu lực để `[NGÀY]` |
| Mẫu văn bản: hợp đồng thuê, phụ lục gia hạn, tin nhắn nhắc đóng tiền | Cho thuê (hai mẫu đầu), Thông báo (mẫu tin nhắn) | Mỗi mẫu một nút "Sửa mẫu" |
| Đọc đồng hồ: ngày đọc trong tháng | Cho thuê: ngày đọc đồng hồ của cơ sở | Một ô, giá trị mẫu 25; chú thích "Một ngày cho cả cơ sở" |
| Lịch đóng tiền mặc định: kiểu lịch, ngày đóng, ngày phát hành trong tháng, tiền thuê | Cho thuê: lịch đóng tiền mặc định của cơ sở (mục 7.2b; Q-01, Q-02) | Giá trị mẫu: "Ngày cố định trong tháng, tiền thuê theo tháng dương lịch", ngày đóng 5, ngày phát hành 26, "Trả trước, cho tháng sắp ở". Lựa chọn còn lại của hai ô chọn: "Theo ngày bắt đầu hợp đồng, tiền thuê tính từ ngày đó", "Trả sau, cho tháng đã ở" |
| Dòng diễn giải lịch đóng tiền | Tính tại giao diện từ các ô ở trên | "Với cài đặt này: hạn đóng ngày 5 hằng tháng, hóa đơn phát hành ngày 26 tháng trước (hóa đơn hạn 05/12 phát hành 26/11)." |
| Chú thích phạm vi áp dụng | Chữ cố định | "Áp dụng cho hợp đồng mới. Từng hợp đồng sửa riêng được; hợp đồng đang chạy không tự đổi." |
| Lịch nhắc đóng tiền: bật hay tắt, trước hay sau hạn, số ngày, nội dung | Thông báo: lịch nhắc | Bốn mốc mặc định; số ngày là ô sửa được |
| Tài khoản nhận tiền: ngân hàng, số tài khoản | Tài chính: tài khoản nhận tiền | Một tài khoản cho mọi cơ sở ở phần 1 |

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn cơ sở | Chưa có thay đổi dở, hoặc đã xác nhận bỏ | Tải cài đặt của cơ sở đó | ADMIN, STAFF |
| Thêm, sửa khoản phí | Kiểu tính và đơn giá hợp lệ | Áp dụng từ kỳ chốt kế tiếp; không đổi hóa đơn đã phát hành | ADMIN |
| Sửa biểu giá điện | Các bậc liền nhau, không chồng, đơn giá dương | Tạo bảng giá mới có ngày hiệu lực; bảng cũ giữ lại (đề xuất) | ADMIN |
| Sửa ngày đọc đồng hồ | Số từ 1 đến 28 (đề xuất) | Áp dụng từ kỳ kế tiếp; áp cho cả cơ sở, không ghi đè theo hợp đồng | ADMIN |
| Chọn kiểu lịch | Luôn được | "Ngày cố định trong tháng": ô Ngày đóng nhập được, tháng tiền thuê là tháng dương lịch. "Theo ngày bắt đầu hợp đồng": ô Ngày đóng không dùng, vì mỗi hợp đồng lấy ngày bắt đầu của mình làm hạn đóng và làm đầu tháng tiền thuê (đề xuất: khóa ô) | ADMIN |
| Sửa ngày đóng | Kiểu ngày cố định; số từ 1 đến 28, hoặc "ngày cuối tháng" (mục 7.2b) | Cập nhật dòng diễn giải | ADMIN |
| Sửa ngày phát hành trong tháng | Số từ 1 đến 28 (Q-02) | Cập nhật dòng diễn giải | ADMIN |
| Chọn tiền thuê trả trước hoặc trả sau | Luôn được | Cập nhật dòng diễn giải | ADMIN |
| Lưu lịch đóng tiền mặc định | Giá trị hợp lệ | Lưu bộ mặc định của cơ sở. Chỉ hợp đồng tạo sau nhận bộ mới; hợp đồng đang chạy giữ lịch của mình (mục 7.2b) | ADMIN |
| Bật, tắt, sửa số ngày của một mốc nhắc | Số ngày từ 0 trở lên | Lưu lịch nhắc của cơ sở | ADMIN |
| Thêm mốc nhắc | Không trùng mốc đã có | Thêm một dòng mới | ADMIN |
| Sửa mẫu | Luôn được | Mở trình sửa mẫu (chưa vẽ). Mẫu hợp đồng thuê (kế hoạch 2e, việc 6): không sửa trên màn; người soạn sửa tệp `.docx` trong Word rồi tải lại, mẫu mới thay mẫu cũ (xem dòng dưới) | ADMIN |
| Tải mẫu hợp đồng lên (chưa vẽ) | Tệp `.docx`, tối đa 2 MB | Xin vé `POST /v1/properties/{id}/contract-template` (`fileName`, `contentType`, `sizeBytes`), tải thẳng lên kho, báo xong `POST /v1/files/{fileId}/complete`. Lúc báo xong hệ thống đọc tệp: tệp hỏng, có macro, gắn mẫu Word bên ngoài, có nội dung nhúng, chỗ điền sai dạng hay không điền được, trường hệ thống không biết thì 422 `TEMPLATE_INVALID` với câu hướng dẫn sửa trong Word, tệp không được gắn. Hợp lệ thì thay mẫu cũ (mẫu cũ bị xóa). Màn hiện tên tệp, ngày tải, người tải và các trường mẫu dùng (`GET /v1/properties/{id}/contract-template`), kèm danh sách trường có thể dùng (`GET /v1/contract-template/fields`: tên, mô tả, ví dụ) để người soạn chép | ADMIN (xem: ADMIN, STAFF) |
| Xóa mẫu hợp đồng (chưa vẽ) | Cơ sở đang có mẫu | `DELETE /v1/files/{fileId}`; sau đó sinh tệp hợp đồng của cơ sở nhận 409 `TEMPLATE_NOT_FOUND` | ADMIN |
| Lưu thay đổi | Có thay đổi và hợp lệ | Ghi vào từng dịch vụ sở hữu phần đó | ADMIN |

## Quy tắc và kiểm tra

- Năm kiểu tính: theo đồng hồ bậc thang, theo đồng hồ một giá, theo đầu người, cố định mỗi tháng, phát sinh một lần (mục 7.3).
- Bảng giá bậc thang có ngày hiệu lực, sửa được khi nhà nước đổi biểu giá (mục 7.3).
- Cấu hình mặc định ở cấp cơ sở; từng hợp đồng có thể ghi đè: đổi kiểu tính, đổi đơn giá, bỏ khoản phí (mục 7.3; quyết định đã chốt của dự án).
- Tiền thuê không nằm ở đây; nó lấy từ giá thuê theo giai đoạn của hợp đồng (mục 7.3).
- Hệ thống không tự kiểm tra tính hợp pháp của đơn giá; người vận hành chịu trách nhiệm (mục 7.3). Cách tính giá điện cho người thuê chưa được xác minh pháp lý (mục 10).
- Điện dùng chung có thể tách thành khoản phí dịch vụ riêng (mục 7.3). Dữ liệu mẫu gộp internet, rác, điện dùng chung vào "Phí dịch vụ".
- Đọc đồng hồ theo cơ sở, một ngày cho cả tòa, mặc định ngày 25; kỳ đọc đồng hồ và lịch đóng tiền là hai thứ tách nhau (mục 7.2b, 8.2).
- Lịch đóng tiền là một cài đặt (đã chốt 2026-11-28), gồm (mục 7.2b; Q-01, Q-02): kiểu lịch (ngày cố định 1–28 hoặc ngày cuối tháng, tiền thuê theo tháng dương lịch; hoặc theo ngày bắt đầu hợp đồng, tiền thuê tính từ ngày đó), tiền thuê trả trước hoặc trả sau, và ngày phát hành trong tháng (1–28; chủ dự án duyệt 2026-11-29). Chỉ có bốn tổ hợp: hai kiểu lịch nhân với trả trước hoặc trả sau. Mặc định: ngày cố định ngày 5, trả trước, phát hành ngày 26.
- Ngày đọc đồng hồ chỉ nhận 1–28 (Q-10).
- Cơ sở giữ bộ mặc định; khi tạo hợp đồng, hệ thống chép bộ đó vào hợp đồng và cho sửa riêng. Sửa bộ mặc định không đổi hợp đồng đang chạy (mục 7.2b).
- Lịch nhắc tính theo hạn đóng của từng hóa đơn, nên không phụ thuộc lịch đóng tiền của hợp đồng (mục 7.2b).
- Lịch nhắc cấu hình được: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày (mục 11b, dòng 3).
- Tạo tệp hợp đồng từ mẫu, điền sẵn thông tin khách và phòng (mục 11b, dòng 7).
- Mọi khoản thu về một tài khoản của chủ dự án. Dữ liệu cho phép mỗi cơ sở trỏ về một tài khoản riêng, nhưng phần 1 chỉ cấu hình và đối soát một tài khoản (mục 8.3).
- Phí, ngày đọc đồng hồ và lịch đóng tiền mặc định, lịch nhắc, mẫu hợp đồng, tài khoản nhận tiền đều là "cấu hình": chỉ quản trị sửa (mục 6.6).

## Trạng thái API (kế hoạch 2b, việc 6)

Đã có phía Cho thuê: cài đặt cơ sở (`GET`, `PUT /v1/properties/{id}/settings`) gồm ngày đọc đồng hồ 1–28 và lịch đóng tiền mặc định. Lịch lưu **ngày phát hành** (1–28, Q-02), không lưu "số ngày trước hạn"; chỉ nhận bốn tổ hợp (hai kiểu lịch nhân với trả trước hoặc trả sau, Q-01), tổ hợp sai trả 400 `SCHEDULE_INVALID`. Cơ sở chưa lưu cài đặt thì trả mặc định (đọc ngày 25, ngày cố định ngày 5, trả trước, phát hành 26) với `isDefault: true`. Cấu hình phí: khoản phí và đơn giá có ngày hiệu lực (`/v1/properties/{id}/fees`, `/v1/fees/{id}`), bỏ một khoản là "ngừng áp dụng từ ngày" (Q-17). Chỉ ADMIN sửa, STAFF chỉ xem (Q-39). Chi tiết: `docs/dich-vu/leasing-service.md`, mục "Cài đặt cơ sở và cấu hình phí". Kế hoạch 2e việc 6 thêm mẫu hợp đồng thuê của cơ sở (một mẫu hiện hành mỗi cơ sở; tải lên, xem, xóa; danh sách 23 trường điền sẵn), mục "Mẫu hợp đồng và sinh tệp hợp đồng" của `leasing-service.md`. Danh sách trường là đề xuất của nhóm xây, chờ mẫu thật và duyệt của chủ dự án. Chưa có: lịch nhắc, mẫu phụ lục gia hạn, mẫu tin nhắn, tài khoản nhận tiền; giao diện.

## Trạng thái lỗi và trống

- Cơ sở chưa có khoản phí nào: hiện lời báo trống và nút "Thêm khoản phí". Villa trong dữ liệu mẫu rơi vào trường hợp này, vì hóa đơn chỉ có tiền thuê.
- Nhập sai: ngày ngoài khoảng, bậc chồng nhau hoặc hở, đơn giá âm, số ngày nhắc không phải số thì báo dưới ô nhập và không lưu.
- Một dịch vụ không trả lời: khối của dịch vụ đó hiện lời báo và nút "Thử lại"; các khối khác vẫn sửa và lưu được (mẫu 6 ở [30-states.md](30-states.md)). Lưu thất bại một phần thì nói rõ phần nào đã lưu, phần nào chưa.
- Mẫu hợp đồng: cơ sở chưa có mẫu thì khối mẫu ghi "Chưa có mẫu hợp đồng" và nút "Tải mẫu lên" (`GET /v1/properties/{id}/contract-template` trả 404 `TEMPLATE_NOT_FOUND`). Tệp bị từ chối: hiện nguyên `detail` của 422 `TEMPLATE_INVALID` (câu hướng dẫn tiếng Việt) và, nếu có, danh sách `fields`; sai đuôi: 400 `VALIDATION_FAILED`; không phải DOCX: 400 `FILE_TYPE_NOT_ALLOWED`; quá 2 MB: 400 `FILE_TOO_LARGE`. Nhân viên tải lên, báo xong hay xóa mẫu: 403 `FORBIDDEN`. Nhiều người tải mẫu hay sinh hợp đồng cùng lúc: 503 `DOCUMENT_BUSY`, thử lại sau vài giây (tệp đã tải lên vẫn còn, chỉ cần bấm báo xong lại).
- Mẫu bị từ chối dù trông bình thường (biết trước, quy tắc an toàn của nhóm xây; câu báo nói cách sửa): số trang đặt trong hộp chữ (khối số trang dựng sẵn của Word dùng hộp chữ; đặt số trang ở đầu hay chân trang thường, không trong hộp chữ); trường `IF`; công thức có trường bên trong (ví dụ `= { NUMPAGES } - 1`); biểu đồ Word và đối tượng nhúng (dán lại dưới dạng ảnh); ảnh SVG có khai báo DOCTYPE (chèn ảnh PNG hoặc JPG thay cho SVG); tệp gắn với một mẫu Word bên ngoài (Developer → Document Template, xóa mẫu đính kèm; thẻ Developer bật ở File → Options → Customize Ribbon); mã trường bị xóa dở khi đang theo dõi thay đổi (Review → Accept All Changes rồi lưu). Phông nhúng (Embed fonts) và cài đặt máy in trong tệp thì được. Lỗi gõ chỗ điền `{{ten_khach}` hay `{ten_khach}}` bị báo là sai dạng.
- Mẫu bị từ chối vì chỗ điền đặt ở chỗ hệ thống không điền (đợt sửa cuối kế hoạch 2e): chú thích cuối trang, chú thích cuối tài liệu, nhận xét (comment), khối dựng sẵn (Quick Parts), thuộc tính tài liệu (tiêu đề trong File → Info), công thức (equation), mã trường (ví dụ `QUOTE "{{ten_khach}}"`). Câu báo nêu chỗ đó và nói "chỗ điền chỉ đặt được trong thân văn bản, đầu trang, chân trang, ô bảng, hộp chữ". Mẫu có quá 2.000 chỗ điền (kể cả chỗ sai dạng) bị từ chối `TOO_LARGE` với câu riêng (thường do dán lặp một đoạn). Kho tệp lỗi khi đọc mẫu: 503 `STORAGE_UNAVAILABLE` (báo xong lại sau ít phút); máy chủ thiếu tài nguyên: 503 `DOCUMENT_RESOURCES_EXHAUSTED`.
- Không đủ quyền: nhân viên thấy mọi giá trị ở dạng chỉ xem, không có nút "Lưu thay đổi"; gửi yêu cầu sửa thì nhận "Việc này cần quyền quản trị." (mẫu 7).

## Điểm còn mở

- Bản thiết kế chỉ nêu "mẫu hợp đồng". "Mẫu phụ lục gia hạn" và "Mẫu tin nhắn nhắc đóng tiền" là bổ sung của bản phác. (đề xuất)
- Mốc "sau hạn 7 ngày" trên bản phác ghi là báo cho người vận hành để gọi điện; lịch sử nhắc trong dữ liệu mẫu lại ghi như một lần nhắc khách. Cần chốt mốc này gửi cho ai.
- Bỏ dòng "Rác" thì màn không còn ví dụ nào của kiểu tính "theo đầu người". Kiểu này vẫn phải chọn được khi thêm khoản phí.
- Sửa biểu giá giữa kỳ thì kỳ đang mở tính theo bảng nào: bản thiết kế chưa nói. (đề xuất: theo bảng có hiệu lực tại ngày chốt kỳ)
- Bản phác chỉ hiện một ngày hiệu lực; chưa vẽ lịch sử các bảng giá và cách thêm bảng mới.
- Tài khoản nhận tiền hiện ở dạng chỉ xem, chưa có nút sửa. Vì là một tài khoản cho mọi cơ sở, khối này không đổi khi đổi cơ sở; có thể chuyển thành mục cài đặt chung. (đề xuất)
- Một nút "Lưu thay đổi" ghi vào ba dịch vụ. Không có giao dịch chung giữa các dịch vụ (mục 6.5), nên có thể lưu được phần này mà hỏng phần kia. (đề xuất: lưu riêng từng khối)
- Chưa vẽ các biểu mẫu: thêm và sửa khoản phí, sửa mẫu văn bản, và cài đặt của Villa.
- Với ngày đóng kiểu cố định, bản phác mới vẽ ô nhập số, chưa vẽ lựa chọn "ngày cuối tháng".
- Khi chọn "Theo ngày bắt đầu hợp đồng", bản phác chưa vẽ ô Ngày đóng bị khóa và dòng diễn giải đổi thế nào. (đề xuất: "Với cài đặt này: hạn đóng là ngày bắt đầu hợp đồng hằng tháng; ngày phát hành đề xuất cho từng hợp đồng là 9 ngày trước ngày bắt đầu.")
- Chưa có thao tác áp bộ mặc định mới cho các hợp đồng đang chạy chưa sửa riêng; xem [Cấu hình phí và lịch nhắc](../nghiep-vu/11-cau-hinh-phi-va-lich-nhac.md) điểm còn mở 12.
- Villa không có đồng hồ: khối "Đọc đồng hồ" có hiện không. (đề xuất: ẩn khi cơ sở không có khoản phí theo đồng hồ)
