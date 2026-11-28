# 7. Khách báo sự cố

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Report.dc.html` |
| Thiết bị | Điện thoại (390×844) |
| Ai dùng | Khách thuê (không đăng nhập) |
| Dịch vụ cấp dữ liệu | Bảo trì |
| Nghiệp vụ liên quan | [Sự cố và bảo trì](../nghiep-vu/08-su-co-va-bao-tri.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 khoảng 08:10, ngay trước khi khách P.203 gửi báo lúc 08:12 (xem `du-lieu-mau.md`, mục 9) |

## Mục đích

Khách báo một sự cố trong phòng mà không cần gọi điện hay cài ứng dụng: chọn loại, mô tả ngắn, kèm ảnh, cho biết khi nào thợ vào được. Màn giúp người vận hành nhận đủ thông tin ngay lần đầu, không phải hỏi lại.

## Mở từ đâu, đi tới đâu

- Mở từ: đường link riêng của hợp đồng, người vận hành gửi cho khách; nút "Báo sự cố khác" ở `TicketStatus.dc.html`.
- Đi tới: sau khi gửi, khách sang `TicketStatus.dc.html` của sự cố vừa báo (đề xuất; bản phác chưa nối nút "Gửi báo sự cố").

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Cơ sở, phòng | Bảo trì: bản sao hợp đồng và phòng (mục 6.5) | Suy ra từ đường link, khách không chọn phòng |
| Sáu nút loại sự cố: Điện, Nước, Máy lạnh, Đồ đạc, Internet, Khác | Bảo trì: danh mục loại | Chọn một; nút đang chọn có `aria-pressed` |
| Ô mô tả ngắn | Khách nhập | |
| Ảnh đã đính kèm, bộ đếm "2 / 5", nút "Thêm ảnh", dòng giới hạn ảnh | Khách chọn; giới hạn từ cấu hình | |
| Khi nào vào phòng được: bất kỳ lúc nào, hoặc chỉ khi khách có mặt | Khách chọn | Hiện lại cho người vận hành trên thẻ và chi tiết sự cố |
| "Sự cố đã báo": các sự cố trước của hợp đồng, kèm ngày báo, ngày xong, trạng thái | Bảo trì: sự cố theo hợp đồng | |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn loại | Luôn được | Đánh dấu nút đã chọn | Khách thuê |
| "Thêm ảnh" | Chưa đủ 5 ảnh | Mở máy ảnh hoặc thư viện; ảnh tải thẳng lên kho tệp bằng đường dẫn ký sẵn (mục 6.4) | Khách thuê |
| "Gửi báo sự cố" | Đã chọn loại và có mô tả (đề xuất); chưa vượt 10 lần báo trong ngày | Tạo sự cố ở trạng thái "mới nhận", gắn với hợp đồng và phòng; sự cố xuất hiện ở cột "Mới nhận" và trong danh sách cần chú ý | Khách thuê |

## Quy tắc và kiểm tra

- Khách báo qua đường link riêng của từng hợp đồng, không cần đăng nhập; chọn loại, mô tả, đính kèm tối đa 5 ảnh (mục 11b, phần 1b).
- Mỗi ảnh tối đa 5 MB; chỉ nhận JPEG, PNG, HEIC; tối đa 5 ảnh mỗi lần báo và 10 lần báo mỗi ngày cho một đường link (mục 6.8).
- Đường link hết hiệu lực 30 ngày sau khi hợp đồng kết thúc (mục 6.8).
- Sự cố mới phải xuất hiện trong danh sách cần chú ý (mục 11b, phần 1b).
- Trang nằm trong nhóm đường dẫn `/public/**` ở cổng (mục 6.3).
- Bảo trì biết hợp đồng, phòng, tên và điện thoại khách nhờ bản sao nhận qua sự kiện từ Cho thuê; không gọi Cho thuê (mục 6.5).
- Bấm gửi hai lần hoặc mạng chập chờn không được tạo hai sự cố (đề xuất, theo ràng buộc "dùng được khi mạng chậm" ở mục 9).

## Trạng thái lỗi và trống

- Chưa có sự cố cũ: ẩn khối "Sự cố đã báo" (đề xuất).
- Thiếu loại hoặc mô tả: báo ngay tại trường thiếu, không xóa nội dung đã nhập (đề xuất).
- Ảnh quá 5 MB, sai định dạng, hoặc quá 5 ảnh: báo tại khối ảnh; nút "Thêm ảnh" tắt khi đủ 5 (đề xuất).
- Vượt 10 lần báo trong ngày: báo không nhận thêm hôm nay và hiện số điện thoại quản lý (đề xuất).
- Dịch vụ Bảo trì không trả lời: giữ nguyên nội dung, báo "Chưa gửi được, vui lòng thử lại" (đề xuất).
- Đường link sai hoặc hết hiệu lực: báo đường link không còn dùng được, không tiết lộ phòng hay tên khách (đề xuất).

## Điểm còn mở

- Loại "Internet": bản thiết kế liệt kê năm loại (điện, nước, máy lạnh, đồ đạc, khác). Bản phác có thêm "Internet" và sự cố mẫu của P.104 dùng loại này. Cần chốt: thêm vào danh mục, hay gộp vào "khác".
- Bản phác chỉ có tiêu đề song ngữ; các nhãn còn lại mới có tiếng Việt, trong khi `TicketStatus` song ngữ đầy đủ. Cần thống nhất.
- Dòng giới hạn ảnh trên màn chỉ ghi số ảnh và dung lượng, chưa ghi định dạng được nhận.
- Màn không có số điện thoại cho việc gấp (mất điện, rò nước) như `TicketStatus` có (đề xuất: thêm).
- Trường nào bắt buộc: bản thiết kế không nói.
- Dòng "Sự cố đã báo" chưa là liên kết sang trang trạng thái của sự cố đó.
- Mô tả hiện chưa giới hạn độ dài.
