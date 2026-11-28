# 25. Khách xem trạng thái sự cố

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/TicketStatus.dc.html` |
| Thiết bị | Điện thoại (390×844) |
| Ai dùng | Khách thuê (không đăng nhập) |
| Dịch vụ cấp dữ liệu | Bảo trì |
| Nghiệp vụ liên quan | [Sự cố và bảo trì](../nghiep-vu/08-su-co-va-bao-tri.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30; sự cố máy lạnh P.305 (xem `du-lieu-mau.md`, mục 9) |

## Mục đích

Khách mở trang này để biết sự cố mình báo đang ở bước nào và bao giờ thợ đến, không phải nhắn hỏi quản lý. Khách cũng bổ sung được thông tin, ví dụ đổi giờ có nhà, để thợ không đến hụt.

## Mở từ đâu, đi tới đâu

- Mở từ: đường link riêng của hợp đồng (cùng đường link dùng để báo sự cố); sau khi gửi báo ở `Report.dc.html`; người vận hành bấm "Xem thử" ở `TicketDetail.dc.html`.
- Đi tới: `Report.dc.html` (nút "Báo sự cố khác").

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Cơ sở, phòng | Bảo trì: bản sao phòng, cơ sở (mục 6.5) | |
| Tiêu đề sự cố, thời điểm báo | Bảo trì: sự cố | |
| Thanh bốn bước: Đã nhận, Đã giao thợ, Đang xử lý, Đã xong; bước đã qua có dấu ✓, bước còn lại mang số thứ tự | Bảo trì: trạng thái và diễn biến | Bước hiện tại đánh dấu `aria-current="step"` |
| Ghi chú dưới mỗi bước: thời điểm, tên thợ, ngày hẹn | Bảo trì: diễn biến | Chỉ tên gọi và nghề của thợ, không có số điện thoại |
| Cập nhật mới nhất và thời điểm ghi | Bảo trì: ghi chú mới nhất của người vận hành | |
| Số điện thoại quản lý cho việc gấp | Cấu hình của cơ sở | Dạng `[SỐ ĐIỆN THOẠI]` trong bản phác |

Nhãn song ngữ Việt–Anh, vì khách có thể là người nước ngoài.

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Gửi thông tin bổ sung | Đường link còn hiệu lực; có nội dung hoặc ảnh | Thêm một dòng diễn biến vào sự cố; người vận hành thấy ở chi tiết sự cố | Khách thuê |
| "Thêm ảnh" | Trong giới hạn ảnh | Tải ảnh lên kho tệp của Bảo trì, gắn vào sự cố | Khách thuê |
| "Báo sự cố khác" | Luôn được | Mở biểu mẫu báo sự cố của cùng hợp đồng | Khách thuê |

Khách không đổi được trạng thái và không hủy được sự cố.

## Quy tắc và kiểm tra

- Khách xem trạng thái qua cùng đường link của hợp đồng, không cần đăng nhập (mục 11b, phần 1b).
- Bốn trạng thái theo thứ tự: mới nhận → đã giao → đang xử lý → đã xong (mục 11b, phần 1b). Trang gọi bước đầu là "Đã nhận" và bước hai là "Đã giao thợ" cho dễ hiểu với khách.
- Trang nằm trong nhóm đường dẫn `/public/**` ở cổng, tách khỏi nhóm của người vận hành (mục 6.3; mục 11b, "Hướng tới ứng dụng cho người thuê").
- Ảnh tải lên không đăng nhập: mỗi ảnh tối đa 5 MB, chỉ nhận JPEG, PNG, HEIC (mục 6.8).
- Đường link theo hợp đồng hết hiệu lực 30 ngày sau khi hợp đồng kết thúc (mục 6.8).
- Trang công khai chỉ hiện thông tin tối thiểu; không hiện chi phí, ai chịu, hay dữ liệu cá nhân của người khác (theo tinh thần mục 9 về trang hóa đơn công khai) (đề xuất).

## Trạng thái lỗi và trống

- Chưa có cập nhật nào: khối "Cập nhật mới nhất" ghi "Chúng tôi đã nhận được báo của bạn" (đề xuất).
- Gửi khi ô trống và không có ảnh: nút "Gửi" không làm gì, hiện nhắc "Hãy nhập nội dung hoặc thêm ảnh" (đề xuất).
- Ảnh quá 5 MB hoặc sai định dạng: báo ngay tại ảnh đó, các ảnh khác vẫn giữ (đề xuất).
- Dịch vụ Bảo trì không trả lời: hiện "Chưa tải được, vui lòng thử lại" và vẫn hiện số điện thoại quản lý (đề xuất).
- Đường link sai hoặc hết hiệu lực: trang báo đường link không còn dùng được, không tiết lộ phòng hay tên khách (đề xuất).

## Điểm còn mở

- Một đường link theo hợp đồng dẫn tới một sự cố cụ thể bằng cách nào (tham số trên đường dẫn, hay danh sách sự cố của hợp đồng rồi chọn): chưa quyết.
- Thông tin bổ sung của khách có tính vào giới hạn "5 ảnh mỗi lần báo, 10 lần báo mỗi ngày" của mục 6.8 không: chưa nói. Bản phác chưa ghi giới hạn ảnh ở khối bổ sung.
- Có hiện tên thợ cho khách không: bản phác có ("anh Tuấn, thợ điện lạnh"); bản thiết kế không nói.
- Khi sự cố đã xong: trang có cho khách xác nhận "đã sửa được" hoặc báo "vẫn hỏng" không: chưa vẽ.
- Sự cố đã xong còn xem được bao lâu: chưa quyết (đề xuất: đến khi đường link hết hiệu lực).
- Bản thiết kế chỉ nêu song ngữ cho trang hóa đơn công khai (mục 6.7); áp dụng cho trang này là đề xuất của bản phác.
