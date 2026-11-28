# 24. Chi tiết sự cố

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/TicketDetail.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Bảo trì |
| Nghiệp vụ liên quan | [Sự cố và bảo trì](../nghiep-vu/08-su-co-va-bao-tri.md), [Chi phí](../nghiep-vu/09-chi-phi.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30; sự cố máy lạnh P.305 (xem `du-lieu-mau.md`, mục 9) |

## Mục đích

Người vận hành xử lý một sự cố từ đầu đến cuối ở đây: đọc mô tả và ảnh của khách, giao thợ, ghi diễn biến, ghi chi phí, chọn ai chịu, rồi đóng. Màn giúp không quên báo lại cho khách (ghi chú hiện trên trang trạng thái) và không quên đưa chi phí vào đúng chỗ: khoản chi của chủ nhà hoặc khoản phát sinh trên hóa đơn của khách.

## Mở từ đâu, đi tới đâu

- Mở từ: thẻ sự cố ở `Tickets.dc.html`; việc "sự cố quá 3 ngày" trong danh sách cần chú ý ở `Main.dc.html`, `MainMobile.dc.html`; liên kết "sự cố" trên dòng khoản chi ở `Expenses.dc.html`.
- Đi tới: `Tickets.dc.html` (liên kết quay lại); `Expenses.dc.html` ("Xem các khoản chi"); `TicketStatus.dc.html` ("Xem thử" trang khách đang theo dõi).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng, tiêu đề, người báo, thời điểm báo, kênh báo | Bảo trì: sự cố; tên khách từ bản sao hợp đồng (mục 6.5) | Kênh: đường link của hợp đồng |
| Nhãn trạng thái, kèm "quá 3 ngày" khi có | Bảo trì: trạng thái sự cố | Màu đỏ khi quá 3 ngày |
| Mô tả của khách, ảnh khách gửi, cách vào phòng | Bảo trì: sự cố và tệp ảnh | Tối đa 5 ảnh (mục 11b, phần 1b) |
| Diễn biến: thời điểm, việc, chi tiết, mới nhất ở trên | Bảo trì: nhật ký của sự cố | Gồm đổi trạng thái, giao việc, ghi chú |
| Cảnh báo lịch sử phòng: số lần hỏng, mỗi lần làm gì, tốn bao nhiêu | Bảo trì: lịch sử theo phòng | |
| Trạng thái (bốn giá trị), người xử lý (tên, điện thoại) | Bảo trì: sự cố | Người xử lý không cần tài khoản |
| Chi phí, đang là số dự kiến hay số thật | Bảo trì: sự cố | Số thật chỉ có khi đóng |
| Ai chịu chi phí: chủ nhà hoặc khách thuê | Bảo trì: sự cố | Mặc định chủ nhà (đề xuất) |
| Đường link khách đang theo dõi | Bảo trì: mã công khai theo hợp đồng | Dạng `[ĐƯỜNG LINK]` trong bản phác |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Đổi trạng thái | Sự cố chưa đóng | Lưu trạng thái mới, thêm một dòng diễn biến; trang trạng thái của khách đổi theo | ADMIN, STAFF |
| Ghi người xử lý | Sự cố chưa đóng | Lưu tên và điện thoại; nếu đang "mới nhận" thì chuyển "đã giao" (đề xuất) | ADMIN, STAFF |
| Thêm ghi chú | Luôn được | Thêm một dòng diễn biến; khách thấy trên trang trạng thái | ADMIN, STAFF |
| Nhập chi phí, chọn ai chịu | Sự cố chưa đóng | Lưu trên sự cố, chưa sinh khoản chi | ADMIN, STAFF |
| "Thêm ảnh sau khi sửa" | Luôn được | Tải ảnh lên kho tệp của Bảo trì, gắn vào sự cố | ADMIN, STAFF |
| "Đánh dấu đã xong" | Đã nhập chi phí thật (có thể bằng 0) và đã chọn ai chịu (đề xuất) | Chuyển "đã xong". Có chi phí: phát sự kiện để Tài chính ghi một khoản chi gắn với phòng. Khách chịu: người vận hành thêm khoản phát sinh vào kỳ tính tiền của hợp đồng | ADMIN, STAFF |
| "Xem thử" | Luôn được | Mở trang công khai mà khách đang xem | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Trạng thái: mới nhận → đã giao → đang xử lý → đã xong (mục 11b, phần 1b). Ô chọn liệt kê đủ bốn giá trị theo thứ tự đó.
- Khi đóng sự cố có chi phí, Bảo trì phát sự kiện; Tài chính ghi một khoản chi gắn với phòng. Bảo trì không gọi Tài chính trực tiếp (mục 11b, phần 1b; mục 6.5).
- Nếu lỗi do khách, người vận hành thêm một khoản phát sinh vào kỳ tính tiền của hợp đồng (mục 11b, phần 1b); khoản đó thuộc kiểu "phát sinh một lần" (mục 7.3) và đi vào hóa đơn của kỳ chưa chốt gần nhất. Với dữ liệu mẫu, đó là kỳ 12/2026.
- Khách xem được trạng thái qua cùng đường link đã dùng để báo (mục 11b, phần 1b).
- Sự kiện đóng sự cố có thể đến Tài chính hai lần; Tài chính không được ghi hai khoản chi (mục 6.5).
- Ảnh và dữ liệu cá nhân của khách chỉ xem được khi đã đăng nhập; đường link ảnh có thời hạn (mục 9).

## Trạng thái lỗi và trống

- Chưa có ảnh: khối ảnh ghi "Khách không gửi ảnh". Chưa giao ai: ô người xử lý trống, có gợi ý nhập tên và điện thoại (đề xuất).
- Nhập sai: chi phí không phải số nguyên không âm thì báo ngay dưới ô; bấm "Đánh dấu đã xong" khi chi phí còn là số dự kiến thì bị chặn và báo lý do (đề xuất).
- Dịch vụ Bảo trì không trả lời: giữ nguyên nội dung đang nhập, hiện khối lỗi có nút thử lại, theo mẫu ở `States.dc.html` (đề xuất).
- Mã sự cố không tồn tại: báo "Không tìm thấy sự cố" và có liên kết về danh sách (đề xuất).
- Không đủ quyền: cả ADMIN và STAFF đều dùng được màn này (mục 6.6).

## Điểm còn mở

- Bản thiết kế không phân biệt chi phí dự kiến và chi phí thật. Bản phác hiện "850.000 (dự kiến)" trong cùng một ô; nên tách thành hai trường hoặc một cờ (đề xuất).
- Khi khách chịu: bản thiết kế nói "người vận hành thêm khoản phát sinh", tức làm tay ở Cho thuê. Bản phác viết như thể hệ thống tự đưa vào hóa đơn kỳ 12. Tự động thì Cho thuê phải nghe sự kiện của Bảo trì; chưa quyết.
- Khi khách chịu, Tài chính có vẫn ghi khoản chi không. Dữ liệu mẫu tháng 11 có: khoản 120.000 ₫ của P.102 vừa là khoản chi, vừa nằm trên hóa đơn của khách. Bản thiết kế không nói rõ.
- Có được chia chi phí cho cả hai bên, và có được mở lại sự cố đã xong không: chưa quyết.
- Đổi trạng thái lùi (ví dụ từ "đang xử lý" về "mới nhận") có được không: bản thiết kế chỉ nêu chiều tiến.
- Ghi chú nào khách thấy, ghi chú nào nội bộ: bản phác coi mọi ghi chú đều hiện cho khách. Dòng "Giao cho anh Tuấn · bởi …" có tên người vận hành; cần quyết có hiện cho khách không.
- Giới hạn số ảnh và dung lượng ảnh do người vận hành tải lên chưa nêu; mục 6.8 chỉ nói về tải lên không đăng nhập.
