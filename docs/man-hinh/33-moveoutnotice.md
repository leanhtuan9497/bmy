# 33. Báo trả phòng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/MoveOutNotice.dc.html` |
| Thiết bị | Cả hai (hộp thoại 640×760) |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (hợp đồng, lịch chiếm chỗ) |
| Nghiệp vụ liên quan | [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 31/10/2026, ngày khách P.201 báo trước 30 ngày (`du-lieu-mau.md`, mục 7) |

## Mục đích

Ghi nhận việc khách báo sẽ trả phòng và ngày ra dự kiến. Đây là bước 1 của luồng trả phòng. Hộp thoại nói trước hệ thống sẽ làm gì sau khi ghi nhận, để người vận hành biết phòng sẽ hiện là sắp trả và hóa đơn kỳ tới sẽ không thu tiền thuê cho tháng khách không còn ở.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Báo trả phòng" ở Chi tiết hợp đồng (`ContractDetail`).
- Đi tới: về Chi tiết hợp đồng, cả khi ghi nhận và khi hủy.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng, khách, thời hạn hợp đồng | Cho thuê: hợp đồng | |
| Ngày khách báo | Người dùng nhập; mặc định hôm nay | |
| Ngày ra dự kiến | Người dùng nhập; mặc định ngày kết thúc hợp đồng (đề xuất) | |
| Dòng so sánh: báo trước bao nhiêu ngày, ngày ra so với ngày kết thúc hợp đồng | Tính tại chỗ | |
| Lý do (tùy chọn) | Người dùng chọn | Danh sách lý do là đề xuất |
| Ghi chú | Người dùng nhập | |
| Khối "Sau khi ghi nhận, hệ thống sẽ" | Cố định, điền phòng, kỳ và ngày của hợp đồng | Bốn việc, xem "Quy tắc và kiểm tra" |
| Cảnh báo ra trước hạn | Cố định | Hệ thống không tự tính phạt |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Ghi nhận báo trả phòng | Hợp đồng có hiệu lực; ngày ra không trước ngày khách báo và không trước ngày bắt đầu hợp đồng | Lưu ngày báo, ngày ra, lý do, ghi chú; chuyển hợp đồng sang "đã báo kết thúc"; phát sự kiện thay đổi hợp đồng | ADMIN, STAFF |
| Hủy | Luôn được | Đóng hộp thoại, không lưu | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Bước 1 của luồng trả phòng: ghi nhận báo trả phòng và ngày ra (mục 8.5).
- Hợp đồng chuyển từ "có hiệu lực" sang "đã báo kết thúc" (mục 7.2).
- Dòng lịch chiếm chỗ chưa đóng ở bước này; nó chỉ đóng ở ngày ra khi chốt quyết toán (mục 8.5, bước 4). Lịch phòng chỉ hiện phòng là "sắp trả" (đề xuất).
- Với hợp đồng trả trước (lịch đóng tiền mặc định, như hợp đồng mẫu), hóa đơn kỳ phát hành sau khi báo không thu tiền thuê của tháng khách không còn ở. Với hợp đồng trả sau, tiền thuê tháng cuối nằm ở quyết toán (mục 7.2b, 8.2; cách xử lý là đề xuất).
- Đến ngày ra, việc lập biên bản trả phòng xuất hiện trong danh sách cần chú ý (đề xuất; mục 8.6 chưa liệt kê loại việc này).
- Ra trước ngày kết thúc hợp đồng: hệ thống không tự tính phạt; nếu có, người vận hành nhập thành khoản phát sinh khi quyết toán (đề xuất).
- Hệ thống không kiểm tra số ngày báo trước; chỉ hiện con số để người vận hành tự đối chiếu với hợp đồng giấy (đề xuất).

## Trạng thái lỗi và trống

- Ngày ra trước ngày khách báo, ngày sai định dạng, hoặc bỏ trống: báo dưới ô nhập.
- Ngày ra sau ngày kết thúc hợp đồng: không cho ghi nhận; nhắc gia hạn trước (đề xuất).
- Hợp đồng không còn ở trạng thái có hiệu lực (người khác vừa báo trả phòng): báo "hợp đồng đã được báo trả phòng" và đóng hộp thoại.
- Dịch vụ không trả lời: giữ dữ liệu đã nhập, cho thử lại; bấm lại không tạo hai lần báo.
- Không đủ quyền: không áp dụng ở phần 1.

## Điểm còn mở

- Phạt khi ra trước hạn và số ngày báo trước tối thiểu: bản thiết kế không có. Tài liệu này đề xuất hệ thống không tự tính; chủ dự án cần xác nhận.
- Phòng đã báo trả thì hóa đơn kỳ cuối xử lý thế nào: màn phác và `du-lieu-mau.md` mục 5 theo cách "không lập hóa đơn kỳ cuối, mọi khoản dồn vào hóa đơn cuối khi quyết toán" (đề xuất). Bản thiết kế mục 8.2 và 8.5 chưa nói rõ; cách kia là vẫn lập hóa đơn kỳ nhưng không thu tiền thuê tháng sau. Cần chốt trước kế hoạch 2.
- Ngày ra giữa tháng trong khi tiền thuê tháng đó đã thu trước: phần thừa hoàn thế nào. Mục 8.5 nói "tiền thuê chia theo ngày nếu tháng cuối không trọn" nhưng không nói chiều hoàn lại (đề xuất: thành dòng âm ở quyết toán, cộng vào số hoàn cọc).
- Hợp đồng không thời hạn (ngày kết thúc trống): báo trả phòng là cách duy nhất để kết thúc; dòng so sánh với ngày kết thúc khi đó không có.
- Hủy hoặc sửa một lần báo trả phòng (khách đổi ý, đổi ngày ra): chưa có thao tác và chưa có chuyển trạng thái ngược trong mục 7.2.
- Có cho nhận hợp đồng mới trên phòng "sắp trả" từ sau ngày ra không: dòng lịch cũ còn kéo đến ngày kết thúc hợp đồng cho tới khi chốt quyết toán, nên nếu ngày ra sớm hơn thì hợp đồng mới sẽ bị ràng buộc chống chồng chặn (đề xuất: khi ghi nhận báo trả phòng, rút ngắn dòng lịch về ngày ra).
- Danh sách lý do trên màn phác là ví dụ; có cần thống kê theo lý do không thì chưa quyết.
