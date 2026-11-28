# 8. Sự cố và bảo trì

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Tickets.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Bảo trì |
| Nghiệp vụ liên quan | [Sự cố và bảo trì](../nghiep-vu/08-su-co-va-bao-tri.md), [Chi phí](../nghiep-vu/09-chi-phi.md), [Việc cần chú ý và tổng quan](../nghiep-vu/07-viec-can-chu-y-va-tong-quan.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 (xem `du-lieu-mau.md`, mục 9) |

## Mục đích

Người vận hành đến đây để thấy mọi sự cố và việc bảo trì đang mở, xếp theo trạng thái. Màn giúp không bỏ sót sự cố mới, thấy ngay việc nào đã quá 3 ngày, và nhận ra thiết bị hỏng lặp lại ở cùng một phòng.

## Mở từ đâu, đi tới đâu

- Mở từ: thanh điều hướng, mục "Sự cố và bảo trì"; việc "sự cố mới nhận" trong danh sách cần chú ý ở Tổng quan (`Main.dc.html`, `MainMobile.dc.html`); liên kết "‹ Sự cố và bảo trì" ở `TicketDetail.dc.html`.
- Đi tới: `TicketDetail.dc.html` qua nút trên từng thẻ. Trong bản phác, mọi thẻ đều mở cùng một màn chi tiết (sự cố P.305).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Dòng tóm tắt: phạm vi cơ sở, số việc đang mở, số việc quá 3 ngày | Bảo trì: đếm sự cố chưa "đã xong" | "Đang mở" gồm ba trạng thái đầu |
| Bộ lọc cơ sở: Tất cả / Apartment / Villa | Bảo trì: bản sao cơ sở nhận từ Tài sản (mục 6.5) | Danh sách nút lấy theo cơ sở thật, không viết cứng |
| Bốn cột: Mới nhận, Đã giao, Đang xử lý, Đã xong trong 30 ngày, kèm số việc | Bảo trì: sự cố, nhóm theo trạng thái (mục 11b, phần 1b) | Cột cuối chỉ lấy việc xong trong 30 ngày gần nhất |
| Thẻ: phòng hoặc cơ sở | Bảo trì: bản sao phòng | Việc định kỳ của Villa gắn với cả cơ sở |
| Thẻ: nhãn loại (Máy lạnh, Nước, Đồ đạc, Internet, Định kỳ) | Bảo trì: loại sự cố | Khi quá 3 ngày, nhãn đổi thành "Quá 3 ngày" màu đỏ |
| Thẻ: tiêu đề việc | Bảo trì: mô tả ngắn | |
| Thẻ: dòng chi tiết (ai báo, lúc nào, số ảnh, cách vào phòng, người được giao, ngày hẹn; với việc đã xong: ngày xong, chi phí, ai chịu) | Bảo trì: sự cố và diễn biến của nó | |
| Khối cảnh báo hỏng lặp lại | Bảo trì: lịch sử theo phòng | Ngưỡng hiện cảnh báo chưa có trong bản thiết kế |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Lọc theo cơ sở | Luôn được | Chỉ hiện việc của cơ sở đã chọn; các số trên tiêu đề cột và dòng tóm tắt đổi theo | ADMIN, STAFF |
| "Mở để giao thợ" (thẻ mới nhận), "Mở" (thẻ khác) | Luôn được | Mở chi tiết sự cố; việc giao thợ, đổi trạng thái, ghi chi phí làm ở đó | ADMIN, STAFF |
| "Tạo việc bảo trì" | Luôn được | Tạo một việc do người vận hành tự lập (ví dụ vệ sinh máy lạnh định kỳ), gắn với phòng hoặc cơ sở | ADMIN, STAFF |
| "Lịch sử theo phòng" | Luôn được | Hiện mọi sự cố của một phòng ở một chỗ | ADMIN, STAFF |
| "Xem việc đã xong cũ hơn 30 ngày" | Luôn được | Hiện các việc đã xong nằm ngoài cột thứ tư | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Trạng thái đi theo thứ tự: mới nhận → đã giao → đang xử lý → đã xong (mục 11b, phần 1b).
- Danh sách xem được theo cơ sở và theo trạng thái (mục 11b, phần 1b).
- Sự cố mới và sự cố quá 3 ngày chưa xong phải xuất hiện trong danh sách cần chú ý chung (mục 11b, phần 1b; mục 8.6).
- Mọi sự cố của một phòng xem được ở một chỗ, để nhận ra hỏng lặp lại (mục 11b, phần 1b).
- Người xử lý chỉ ghi tên và điện thoại, chưa cần tài khoản (mục 11b, phần 1b).
- Bảo trì không gọi dịch vụ khác; tên phòng, tên khách lấy từ bản sao nhận qua sự kiện (mục 6.5).

## Trạng thái lỗi và trống

- Chưa có việc nào: vẫn hiện bốn cột, mỗi cột ghi "Chưa có việc nào"; nút "Tạo việc bảo trì" vẫn dùng được (đề xuất).
- Cột trống sau khi lọc: ghi "Không có việc nào ở cơ sở này" (đề xuất).
- Dịch vụ Bảo trì không trả lời: hiện khối lỗi theo mẫu ở `States.dc.html`, có nút thử lại; không hiện số 0 thay cho số chưa tải được (đề xuất).
- Không đủ quyền: màn này cả ADMIN và STAFF đều dùng được; vai trò khác bị chặn ở dịch vụ (mục 6.6).

## Điểm còn mở

- "Quá 3 ngày" tính từ lúc khách báo hay từ lúc giao thợ: bản thiết kế chỉ ghi "quá 3 ngày chưa xong". Bản phác tính từ lúc báo (đề xuất).
- Việc định kỳ (thẻ Villa) và nút "Tạo việc bảo trì" chưa có trong bản thiết kế; phần 1b chỉ nói về sự cố khách báo. Cần quyết định việc định kỳ có thuộc phần 1b không, và có lặp tự động không.
- Nhãn loại "Internet" không nằm trong năm loại của bản thiết kế (điện, nước, máy lạnh, đồ đạc, khác). Xem thêm `07-report.md`.
- Ngưỡng của cảnh báo hỏng lặp lại (bản phác: 3 lần trong 6 tháng, cùng thiết bị) là đề xuất.
- Đổi trạng thái ngay trên thẻ (kéo thả hoặc nút) chưa vẽ; bản phác buộc mở chi tiết (đề xuất: giữ như vậy cho phần 1b).
- "Lịch sử theo phòng" và danh sách việc đã xong cũ hơn 30 ngày chưa có màn riêng.
- Mốc "30 ngày" của cột đã xong là đề xuất; bản thiết kế không nêu.
