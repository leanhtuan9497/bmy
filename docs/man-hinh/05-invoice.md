# 5. Hóa đơn gửi khách

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Invoice.dc.html` |
| Thiết bị | Điện thoại (mở được trên máy tính) |
| Ai dùng | Khách thuê (không đăng nhập, mở bằng đường link) |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md), [Chu kỳ hằng tháng](../nghiep-vu/03-chu-ky-hang-thang.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Khách mở đường link trong email hoặc tin nhắn Zalo để xem mình nợ gì, vì sao, và chuyển khoản bằng mã QR. Màn này giúp khách chuyển đúng số tiền với đúng nội dung, để hệ thống tự khớp được. Trang song ngữ Việt–Anh vì khách có thể là người nước ngoài.

## Mở từ đâu, đi tới đâu

- Mở từ: đường link công khai của hóa đơn (email do Thông báo gửi; tin nhắn Zalo người vận hành tự gửi); nút "Mở trang hóa đơn khách thấy" ở Chi tiết hóa đơn; liên kết "Xem hóa đơn đó" trên trang của một hóa đơn khác cùng hợp đồng.
- Đi tới: trang hóa đơn kỳ trước còn nợ; Khách báo sự cố (`Report.dc.html`).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Tên cơ sở, kỳ, mã hóa đơn, ngày phát hành | Tài chính: hóa đơn (7.4) | Gọi theo kỳ, không theo tháng tiền thuê |
| Tên phòng, tên khách | Tài chính: ảnh chụp tên tại thời điểm phát hành (6.5, 7.4) | Không hiện thông tin cá nhân nào khác (mục 9) |
| Trạng thái thanh toán | Tài chính: trạng thái hóa đơn | |
| Các dòng: tiền thuê, điện, nước, phí dịch vụ | Tài chính: dòng hóa đơn; khoản theo đồng hồ kèm chỉ số đầu và cuối (7.4) | Mỗi dòng nói rõ thuộc tháng nào |
| Tổng cộng, hạn đóng | Tài chính: hóa đơn | |
| Khối "Kỳ trước còn nợ" | Tài chính: hóa đơn khác của cùng hợp đồng còn nợ và đã quá hạn | Chỉ hiện khi có |
| Mã QR, ngân hàng, số tài khoản, chủ tài khoản | Tài chính: tài khoản nhận tiền (8.3) | QR theo chuẩn VietQR, có sẵn số tiền và nội dung |
| Nội dung chuyển khoản | Mã hóa đơn | Không dấu, không quá 19 ký tự (8.3) |
| Câu "mã QR chỉ dành cho hóa đơn đang xem" | Cố định | Tránh khách tưởng QR gồm cả nợ cũ |
| Điện thoại quản lý | Cấu hình của cơ sở | |

Số liệu mẫu: `du-lieu-mau.md` mục 5 và 6.

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Sao chép nội dung chuyển khoản | Luôn được | Chép mã hóa đơn vào bộ nhớ tạm | Ai có đường link |
| Quét mã QR | Hóa đơn còn nợ | Không có gì ở phía hệ thống; khách chuyển khoản trong ứng dụng ngân hàng | Ai có đường link |
| Xem hóa đơn kỳ trước | Có hóa đơn kỳ trước còn nợ | Mở trang công khai của hóa đơn đó, có mã QR riêng | Ai có đường link |
| Báo sự cố | Luôn được | Mở trang báo sự cố của hợp đồng | Ai có đường link |

Trang này không ghi nhận thanh toán. Tiền về chỉ được ghi khi nạp sao kê hoặc ghi tay.

## Quy tắc và kiểm tra

- Trang không cần đăng nhập, truy cập bằng mã ngẫu nhiên khó đoán (8.3). Đường dẫn nằm dưới `/public/**`.
- Hiển thị các dòng, tổng, số còn nợ và mã QR có sẵn số tiền và nội dung (8.3).
- Trang chỉ hiện tên khách, tên phòng và nội dung hóa đơn (mục 9).
- Song ngữ Việt–Anh (6.7).
- Nội dung chuyển khoản là mã hóa đơn ngắn, không dấu, không quá 19 ký tự (8.3).
- Mỗi mã QR chỉ thu cho một hóa đơn, vì quy tắc tự khớp cần đúng một mã hóa đơn và số tiền bằng số còn nợ (8.3).
- Mọi khoản thu về một tài khoản ngân hàng của chủ dự án (8.3).

## Trạng thái lỗi và trống

- Mã đường link sai hoặc không tồn tại: trang "không tìm thấy hóa đơn", không lộ thông tin gì.
- Hóa đơn đã thu đủ: nhãn "Đã thanh toán", ẩn khối chuyển khoản (đề xuất).
- Hóa đơn thu một phần: hiện đã thu và còn nợ; QR mang số còn nợ (đề xuất, suy từ 8.3).
- Hóa đơn đã bị ghi đảo: báo "hóa đơn này đã được thay thế", trỏ sang hóa đơn mới nếu có (đề xuất).
- Dịch vụ không trả lời: báo thử lại sau, kèm số điện thoại quản lý.
- Mẫu chung ở màn 30 (`States`).

## Điểm còn mở

- Bản thiết kế nói trang hiện "số còn nợ" nhưng không nói đó là của riêng hóa đơn hay của cả hợp đồng. Bản phác tách: mỗi trang một hóa đơn, nợ kỳ trước hiện thành khối riêng có liên kết.
- Liên kết "Xem hóa đơn đó" trên bản phác trỏ về chính tệp này, vì chỉ có một tệp phác cho trang công khai.
- Đường link hóa đơn hết hiệu lực khi nào chưa có trong bản thiết kế (chỉ có hạn cho đường link báo sự cố, 6.8).
- Liên kết "Báo sự cố" cần mã đường link của hợp đồng; trang hóa đơn lấy mã đó từ đâu chưa rõ, vì Tài chính không giữ nó (đề xuất: Tài chính giữ thêm trong bản sao, hoặc ghép ở cổng).
- Giới hạn 19 ký tự và việc ngân hàng có sửa nội dung chuyển khoản không: chưa xác minh (mục 10).
- Các trạng thái đã thu đủ, thu một phần, đã ghi đảo chưa vẽ.
