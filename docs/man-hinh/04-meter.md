# 4. Đọc đồng hồ

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Meter.dc.html` |
| Thiết bị | Điện thoại |
| Ai dùng | Quản trị, nhân viên (đứng tại phòng, trước đồng hồ) |
| Dịch vụ cấp dữ liệu | Cho thuê |
| Nghiệp vụ liên quan | [Chu kỳ hằng tháng](../nghiep-vu/03-chu-ky-hang-thang.md) |
| Thời điểm của dữ liệu mẫu | 25/11/2026 15:00 (đang đọc dở; xem `du-lieu-mau.md` mục 1 và 5) |

## Mục đích

Nhập chỉ số điện và nước của từng phòng trong ngày đọc đồng hồ, mỗi lần đọc kèm một ảnh. Màn này giúp tránh hai sai sót: gõ nhầm số, và bỏ sót phòng. Lượng dùng và số của kỳ trước hiện ngay cạnh ô nhập để người đọc thấy số bất thường khi còn đứng trước đồng hồ.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Đồng hồ" trên thanh dưới của các màn điện thoại; việc "đến ngày đọc đồng hồ" ở Tổng quan (điện thoại).
- Đi tới: Tổng quan (điện thoại) qua "‹ Tổng quan"; phòng trước hoặc phòng kế tiếp trong cùng màn.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Bộ chọn cơ sở, tên kỳ, ngày đọc | Cho thuê: kỳ tính tiền của cơ sở (7.2) | |
| Tiến độ "đã nhập / tổng số phòng" và thanh tiến độ | Cho thuê: số phòng đang có hợp đồng và số phòng đã đủ chỉ số của kỳ | Tổng là số phòng có khách, không phải số phòng của tòa |
| Phòng đang nhập, khách đứng tên, số người | Cho thuê: hợp đồng | |
| Chỉ số kỳ trước của từng đồng hồ | Cho thuê: lần đọc gần nhất (7.2 "Đồng hồ và chỉ số") | |
| Ô chỉ số mới | Người dùng nhập | Bàn phím số |
| "Dùng trong kỳ" và lượng dùng kỳ trước | Tính tại chỗ: chỉ số mới trừ chỉ số trước | Đây là chỗ cảnh báo bất thường (11b mục 4) |
| Trạng thái ảnh: "Chụp ảnh" hoặc "Đã có ảnh" | Cho thuê: ảnh của lần đọc | |
| "Số đọc từ ảnh" và kết quả so với số nhập | Cho thuê, tính năng đọc số từ ảnh | Gắn nhãn "Thử nghiệm · làm sau phần 1" |
| Lưới các phòng trong kỳ | Cho thuê | Ba kiểu: đã nhập, đang nhập, chưa nhập |

Số liệu mẫu: `du-lieu-mau.md` mục 5, bảng "Chỉ số dùng trên màn".

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn cơ sở | Luôn được | Nạp danh sách phòng của kỳ đang mở ở cơ sở đó | ADMIN, STAFF |
| Nhập chỉ số | Kỳ còn mở | Tính lượng dùng, so với kỳ trước | ADMIN, STAFF |
| Chụp ảnh | Luôn được | Mở máy ảnh, lưu ảnh kèm lần đọc | ADMIN, STAFF |
| Lưu và sang phòng kế | Đủ chỉ số và ảnh của các đồng hồ bắt buộc | Ghi lần đọc (đồng hồ, ngày, chỉ số, ảnh, người đọc), chuyển sang phòng chưa nhập kế tiếp | ADMIN, STAFF |
| Phòng trước | Không ở phòng đầu | Quay lại phòng trước | ADMIN, STAFF |
| Bấm một phòng trong lưới | Luôn được | Nhảy đến phòng đó | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Mỗi lần đọc ghi: đồng hồ, ngày đọc, chỉ số, ảnh, người đọc (7.2).
- Chỉ số mới không được nhỏ hơn chỉ số trước, trừ khi ghi rõ là thay đồng hồ (7.2). API (kế hoạch 2c, việc 5): nhỏ hơn thì 400 `READING_DECREASED`. Thay đồng hồ gửi `replaced = true` cùng chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; lượng dùng = (cuối cũ − trước) + (mới − đầu mới), mỗi vế không âm (Q-18: 5.300 → 5.350 và 0 → 20 là 70).
- "Chỉ số trước" của một đồng hồ (Q-55): lần đọc kỳ trước của cùng hợp đồng; kỳ đầu của hợp đồng thì lần đọc nhận phòng; chưa có thì trống, vẫn nhập được nhưng chưa có lượng dùng (chốt kỳ sẽ chặn).
- Chỉ số là số nguyên (Q-18); ngày đọc từ 7 ngày trước ngày đọc của kỳ đến hôm nay.
- Danh sách phòng của kỳ (Q-22): phòng có đồng hồ đang dùng và có hợp đồng "có hiệu lực" hoặc "đã báo kết thúc" đang ở tại ngày đọc: bắt đầu không sau ngày đọc và chưa ra trước ngày đọc (kể cả hợp đồng đã quá hạn chưa xử lý; khách đã báo trả mà ngày ra không trước ngày đọc vẫn phải đọc, ví dụ P.201 ra 30/11). Khách đã ra trước ngày đọc không đòi chỉ số kỳ. Tổng của thanh tiến độ là số đồng hồ của các phòng đó; API trả sẵn số đồng hồ còn thiếu (`missingReadings`).
- Phòng đổi khách trong kỳ (kế hoạch 2d việc 2): mỗi đồng hồ mỗi kỳ vẫn một lần đọc, thuộc hợp đồng đang ở tại ngày đọc; "chỉ số trước" của khách mới là lần đọc nhận phòng của chính khách đó, cảnh báo bất thường chỉ so với lịch sử của khách mới. Lần đọc đã nhập cho khách trước được coi là **chưa đọc**: `GET /v1/periods/{id}` trả `reading: null`, `staleReading: true` và `staleReadingVersion` (phiên bản của dòng cũ); nhập lại bằng `PUT` với `version` = `staleReadingVersion` thì ghi đè và gắn khách mới. Màn nên hiện phòng đó là "chưa nhập", kèm dòng nhắc "chỉ số đã nhập là của khách trước" (đề xuất).
- Người vận hành nhập chỉ số từng phòng trên điện thoại, kèm ảnh (8.2 bước 1). Bản phác coi ảnh là bắt buộc.
- Cảnh báo chỉ số bất thường so với các kỳ trước ngay khi nhập (11b mục 4). Quy tắc (Q-19): lượng dùng lệch quá 50% (lên hoặc xuống) so với trung bình của tối đa ba kỳ gần nhất của cùng hợp đồng, cùng đồng hồ; chưa có kỳ nào thì không cảnh báo. Cảnh báo không chặn lưu; người vận hành bấm xác nhận (`POST /v1/meter-readings/{id}/confirm-anomaly`), hệ thống lưu người và giờ xác nhận. Sửa chỉ số thì tính lại cờ và bỏ xác nhận cũ.
- Số đọc từ ảnh chỉ để đối chiếu; số người nhập là số chính thức. Tính năng này làm sau khi phần 1 chạy thật, sau một đợt thử độ chính xác (11b mục 5).
- Không chốt được kỳ khi còn phòng có hợp đồng mà thiếu chỉ số bắt buộc (8.2 bước 2), nên tiến độ ở đầu màn phải đếm đúng.
- Màn phải dùng được khi mạng chậm (mục 9).

## Trạng thái lỗi và trống

- Chưa đến ngày đọc hoặc kỳ đã chốt: hiện kỳ gần nhất ở chế độ chỉ xem, không có nút lưu (đề xuất).
- Chỉ số nhỏ hơn kỳ trước: báo lỗi tại ô nhập, kèm lựa chọn "đã thay đồng hồ" (đề xuất về cách hiển thị; quy tắc ở 7.2).
- Lượng dùng cao bất thường: cảnh báo vàng, vẫn cho lưu (đề xuất).
- Chưa có ảnh: nút lưu khóa, dòng nhắc dưới ô nhập nói rõ lý do.
- Mất mạng lúc lưu: giữ số và ảnh trên máy, báo "chưa gửi được", gửi lại khi có mạng (đề xuất; bản thiết kế chỉ nêu ràng buộc mạng chậm).
- Mẫu chung ở màn 30 (`States`).

## Điểm còn mở

- Ngưỡng "bất thường" đã chốt ở Q-19 (lệch quá 50%, xem "Quy tắc và kiểm tra"); dữ liệu mẫu P.305 (262 so với 138, +90%) bị đánh dấu. Bản phác chưa có nút "xác nhận" của cảnh báo.
- Thao tác "thay đồng hồ" chưa vẽ (API đã có: ba ô chỉ số cuối đồng hồ cũ, chỉ số đầu đồng hồ mới, chỉ số mới).
- API của màn (kế hoạch 2c, việc 5): `GET /v1/periods/{id}` (phòng phải đọc, chỉ số trước, lần đọc đã nhập, số còn thiếu), `PUT /v1/periods/{id}/readings/{meterId}` (nhập hoặc sửa, có `version` khi sửa), ảnh qua `POST /v1/meter-readings/{id}/photo`. Xem `docs/dich-vu/leasing-service.md`, mục "Kỳ và chỉ số". API không bắt buộc ảnh; chặn lưu khi thiếu ảnh là việc của giao diện. Từ kế hoạch 2c việc 10, cùng đường `PUT` sửa được chỉ số **đã nhập** của kỳ đã chốt (không nhập mới: 409 `PERIOD_CLOSED`): bản tính của hợp đồng ở kỳ đó tự tính lại; đã phát hành thì chỉ ADMIN (STAFF 403 `FORBIDDEN`). Màn "kỳ đã chốt chỉ xem" ở trên là đề xuất cho giao diện; nếu cho sửa thì nên báo trước rằng hóa đơn sẽ được tính lại.
- Bản thiết kế nói đọc đồng hồ "kèm ảnh" nhưng không nói rõ thiếu ảnh thì có chặn lưu không. Bản phác chặn (đề xuất).
- Dòng "Số đọc từ ảnh" vẫn nằm trên bản phác dù thuộc phần làm sau; khi xây phần 1 thì ẩn dòng này.
- Phòng có khách sắp trả (đã báo kết thúc) vẫn được đọc trong ngày đọc chung. Số đó dùng cho quyết toán: kỳ đã đọc mà chưa lên hóa đơn thành một nhóm dòng riêng, bậc thang tính riêng (quyết định Q-16, chủ dự án duyệt 29/11/2026; ví dụ P.201 ở `du-lieu-mau.md`, mục 7). Đã chốt, không còn mở. API đã theo (kế hoạch 2d việc 2): phòng đó có trong danh sách của kỳ khi ngày ra không trước ngày đọc.
- Chỉ số lúc nhận phòng của một hợp đồng (để so khi lập biên bản trả phòng): `GET /v1/contracts/{id}/move-in-readings` trả `[{meterId, type, value, readingDate, hasPhoto, version}]` (kế hoạch 2d việc 2; xem `docs/dich-vu/leasing-service.md`, mục "Đồng hồ và lần đọc").
- Lưu khi mất mạng cần quyết định ở kế hoạch giao diện.
