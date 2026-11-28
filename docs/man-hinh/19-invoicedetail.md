# 19. Chi tiết hóa đơn

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/InvoiceDetail.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính (hóa đơn, thanh toán), Thông báo (lịch sử nhắc), Cho thuê (chỉ số, tính lại) |
| Nghiệp vụ liên quan | [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md), [Chu kỳ hằng tháng](../nghiep-vu/03-chu-ky-hang-thang.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Xem một hóa đơn từ phía người vận hành: các dòng, đã thu bao nhiêu, còn nợ bao nhiêu, đã nhắc khách những lần nào. Từ đây làm bốn việc: ghi thu tay, nhắc khách qua Zalo, tính lại khi sai chỉ số, và hủy hóa đơn bằng ghi đảo. Màn này giữ cho việc sửa sai luôn đi qua ghi đảo, không ai sửa thẳng một hóa đơn đã phát hành.

## Mở từ đâu, đi tới đâu

- Mở từ: một dòng ở Chốt kỳ và hóa đơn; việc "hóa đơn quá hạn" ở Tổng quan; chi tiết hợp đồng; cột chứng từ ở Sổ cái.
- Đi tới: Ghi thu bằng tay (`ManualPayment.dc.html`); trang hóa đơn khách thấy (`Invoice.dc.html`); Sổ cái (`Ledger.dc.html`); Khách thuê (`Tenants.dc.html`); ảnh đồng hồ; quay lại kỳ (`Billing.dc.html`).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Kỳ, mã hóa đơn, phòng, khách, ngày phát hành, hạn đóng | Tài chính: hóa đơn (7.4) | Tên khách và phòng là ảnh chụp lúc phát hành |
| Nhãn trạng thái, số ngày quá hạn | Tài chính: trạng thái hóa đơn, hạn đóng | |
| Số lần tính | Khóa (hợp đồng, kỳ, số lần tính) của sự kiện từ Cho thuê (8.2 bước 3) | |
| Các dòng, chỉ số đầu và cuối | Tài chính: dòng hóa đơn (7.4) | Liên kết sang ảnh đồng hồ là dữ liệu của Cho thuê |
| Tổng, đã thu, còn nợ | Tài chính: hóa đơn và phân bổ thanh toán (7.4) | |
| Lịch sử | Thông báo: các lần nhắc đã gửi; Tài chính: phát hành, thanh toán | Gộp theo thời gian, mới nhất ở trên |
| Tin nhắn Zalo soạn sẵn, đường link hóa đơn | Thông báo: mẫu tin; Tài chính: mã công khai | Phần 1 không tự gửi Zalo (8.2 bước 5) |
| Lần nhắc tự động kế tiếp | Thông báo: lịch nhắc (11b mục 3) | |
| Khối "Hủy hóa đơn" | Cố định, kèm số đã thu | Viền đỏ, tách khỏi các nút thường |

Số liệu mẫu: `du-lieu-mau.md` mục 6 (hóa đơn quá hạn và lịch sử nhắc).

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Ghi thu bằng tay | Hóa đơn còn nợ | Mở hộp thoại ghi thu | ADMIN, STAFF |
| Mở trang hóa đơn khách thấy | Đã phát hành | Mở trang công khai | ADMIN, STAFF |
| Sao chép tin nhắn, sao chép đường link | Đã phát hành | Chép vào bộ nhớ tạm | ADMIN, STAFF |
| Sửa chỉ số và tính lại | Luôn được | Trước phát hành: thay hóa đơn nháp. Sau phát hành: ghi đảo hóa đơn, tạo nháp mới, tiền đã thu thành số dư trả thừa rồi tự trừ vào hóa đơn mới (8.2) | Xem "Điểm còn mở" |
| Thêm khoản phát sinh | Luôn được | Như tính lại, với một khoản phát sinh thêm vào kỳ (8.2, 7.3) | Xem "Điểm còn mở" |
| Hủy hóa đơn (ghi đảo) | Đã phát hành; đã nhập lý do | Tạo bút toán đảo; tiền đã thu chuyển thành số dư trả thừa của hợp đồng; không tạo hóa đơn thay thế | ADMIN (6.6: nhân viên không ghi đảo sổ) |
| Xem bút toán trong sổ cái | Đã phát hành | Mở Sổ cái | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Hóa đơn đã phát hành chỉ hủy được bằng ghi đảo, không xóa (7.4).
- Tính lại sau phát hành: ghi đảo hóa đơn cũ, tạo nháp mới, tiền đã thu thành số dư trả thừa và tự trừ vào hóa đơn mới (8.2).
- Mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực (8.2).
- Sổ cái chỉ thêm; mọi nghiệp vụ sinh bút toán trong cùng giao dịch (7.4).
- Nhân viên không ghi đảo sổ (6.6).
- Quá hạn khi qua hạn đóng mà chưa thu đủ; thu thiếu thì "thu một phần" (7.4, 8.3).
- Lịch nhắc: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày, cấu hình được (11b mục 3).
- Email do Thông báo gửi; Zalo do người vận hành tự gửi bằng nút sao chép (8.2 bước 5).
- Mọi thao tác ghi lại ai làm, lúc nào (6.6).

## Trạng thái lỗi và trống

- Hóa đơn nháp: không có khối thu tiền, nhắc khách và hủy; chỉ có sửa chỉ số, thêm phát sinh (đề xuất).
- Hóa đơn đã thu đủ: ẩn "Ghi thu bằng tay" và tin nhắn nhắc (đề xuất).
- Hóa đơn đã bị ghi đảo: chỉ xem, nhãn "Đã ghi đảo", có liên kết sang hóa đơn thay thế nếu có (đề xuất).
- Bấm hủy khi chưa nhập lý do: báo lỗi tại ô lý do.
- STAFF: không thấy khối "Hủy hóa đơn", hoặc thấy nhưng khóa kèm lý do (đề xuất).
- Thông báo không trả lời: phần lịch sử nhắc báo "chưa tải được", các phần còn lại vẫn dùng được (đề xuất).
- Mẫu chung ở màn 30 (`States`).

## Điểm còn mở

- "Tính lại" sau phát hành gồm một bước ghi đảo. Mục 6.6 cấm nhân viên ghi đảo sổ, nhưng mục 8.2 gọi tính lại là việc của "người vận hành". Chưa rõ STAFF có được tính lại hóa đơn đã phát hành không.
- Bản thiết kế chỉ mô tả ghi đảo trong luồng tính lại (có hóa đơn thay thế). Hủy hẳn không thay thế là thao tác thêm trên bản phác; tiền đã thu thành số dư trả thừa là suy từ 8.2 (đề xuất).
- Hủy hóa đơn của kỳ đã chốt thì kỳ đó có cần tính lại hợp đồng không, hay hợp đồng chấp nhận không có hóa đơn cho kỳ ấy: chưa quyết.
- Bước xác nhận trước khi hủy (hộp thoại nhắc lại số tiền) chưa vẽ.
- Liên kết "Xem bút toán trong sổ cái" nên mở Sổ cái đã lọc theo hóa đơn này; bản phác Sổ cái chưa có bộ lọc theo hóa đơn.
- Liên kết "xem ảnh đồng hồ" đang trỏ tới màn Đọc đồng hồ; chưa có màn xem ảnh riêng.
- Liên kết quay lại "‹ Kỳ tháng 10/2026" trỏ về tệp Billing, tệp này đang vẽ kỳ 11.
