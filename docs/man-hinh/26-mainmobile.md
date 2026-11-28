# 26. Tổng quan (điện thoại)

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/MainMobile.dc.html` |
| Thiết bị | Điện thoại (390×844) |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính, Cho thuê, Thông báo |
| Nghiệp vụ liên quan | [Việc cần chú ý và tổng quan](../nghiep-vu/07-viec-can-chu-y-va-tong-quan.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Bản rút gọn của [Tổng quan](01-main.md) cho lúc người vận hành đang ở hiện trường. Giữ đúng các số chính và cùng danh sách việc cần chú ý, bỏ các khối phụ. Từ đây đi nhanh tới ba việc hay làm trên điện thoại: đọc đồng hồ, thu tiền, xem sự cố.

## Mở từ đâu, đi tới đâu

- Mở từ: trang mặc định khi đăng nhập trên điện thoại; mục "Tổng quan" ở thanh dưới.
- Đi tới, từ danh sách việc:
  - Hóa đơn quá hạn → [Chi tiết hóa đơn](19-invoicedetail.md)
  - Tiền về cần đối soát → [Thu tiền (điện thoại)](27-reconcilemobile.md)
  - Sự cố quá 3 ngày → [Chi tiết sự cố](24-ticketdetail.md)
  - Sự cố mới nhận → [Sự cố và bảo trì](08-tickets.md)
  - Cọc chờ hoàn → [Quyết toán trả phòng](13-settlement.md)
  - Hợp đồng sắp hết hạn → [Chi tiết hợp đồng](16-contractdetail.md)
  - Tạm trú chưa đăng ký → [Khách thuê](23-tenants.md)
- Đi tới, từ thanh dưới: [Đọc đồng hồ](04-meter.md), [Thu tiền](27-reconcilemobile.md), [Sự cố](08-tickets.md), "Thêm" (mở bản máy tính của Tổng quan).

## Hiển thị

Số liệu mẫu giống hệt màn 1: xem mục 4, 6, 10, 11 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Ngày hôm nay và hạn đóng kỳ gần nhất | Cho thuê: kỳ tính tiền, cấu hình chu kỳ | |
| Đang thuê, tên phòng trống | Cho thuê: lịch chiếm chỗ | |
| Đã thu trong tháng | Tài chính: thanh toán trong tháng lịch | Ghi số đầy đủ, không rút thành "triệu" |
| Tỷ lệ thu của kỳ, số hóa đơn thu đủ | Tài chính: hóa đơn của kỳ | |
| Còn phải thu, phần đã quá hạn | Tài chính: số còn nợ theo tuổi nợ | Bản điện thoại chỉ hiện tổng và phần quá hạn, không hiện đủ bốn nhóm |
| Chi phí trong tháng, số khoản | Tài chính: chi phí | Một dòng ngang dưới bốn thẻ |
| Việc cần chú ý | Thông báo: danh sách việc đang mở | Cùng danh sách, cùng thứ tự với màn 1; cả dòng là một liên kết |

Không có trên bản điện thoại: lấp đầy theo cơ sở, tiền về gần đây, nút "Tạo hợp đồng".

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn cơ sở | Luôn được | Lọc số liệu và danh sách việc | ADMIN, STAFF |
| Chạm một việc | Luôn được | Mở màn xử lý của việc đó | ADMIN, STAFF |
| Chuyển mục ở thanh dưới | Luôn được | Mở màn tương ứng | ADMIN, STAFF |

Màn này không ghi dữ liệu.

## Quy tắc và kiểm tra

- Cùng các quy tắc với màn 1: số liệu theo cơ sở và toàn bộ (mục 8.7); tỷ lệ thu và tuổi nợ (mục 11b, dòng 1); danh sách việc và việc tự biến mất (mục 8.6); sự cố mới và sự cố quá 3 ngày (mục 11b, phần 1b).
- Hai bản máy tính và điện thoại phải cho cùng một con số tại cùng một thời điểm; chúng gọi cùng API.
- Dùng được tại hiện trường, kể cả khi mạng chậm (mục 9): tải danh sách việc trước, các thẻ số tải sau cũng được. (đề xuất)
- Vùng chạm cao tối thiểu 44px; mỗi dòng việc cao 60px.

## Trạng thái lỗi và trống

- Không còn việc nào: "Không còn việc nào cần chú ý" (mẫu 5 ở [30-states.md](30-states.md)).
- Một dịch vụ không trả lời: thẻ hoặc khối tương ứng hiện lời báo ngắn và nút "Thử lại"; phần còn lại vẫn dùng được (mẫu 6).
- Mất mạng: hiện lời báo đang mất mạng và giữ số liệu của lần tải gần nhất kèm giờ tải. (đề xuất; bản phác chưa vẽ)
- Không đủ quyền: không áp dụng.

## Điểm còn mở

- Mục "Thêm" đang trỏ về bản máy tính của Tổng quan. Chưa có màn danh mục cho điện thoại.
- Chi tiết hóa đơn, Chi tiết sự cố, Quyết toán, Chi tiết hợp đồng, Khách thuê, Sự cố và bảo trì chưa có bản vẽ cho điện thoại; chúng dùng bố cục máy tính tự xếp thành một cột.
- Bản thiết kế (mục 11c) không nói bản điện thoại được bỏ khối nào. Việc bỏ "lấp đầy theo cơ sở" và "tiền về gần đây" là lựa chọn của bản phác. (đề xuất)
- Các điểm còn mở về định nghĩa số liệu: xem [01-main.md](01-main.md).
