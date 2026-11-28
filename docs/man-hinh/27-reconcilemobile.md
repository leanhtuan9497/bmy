# 27. Thu tiền (điện thoại)

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/ReconcileMobile.dc.html` |
| Thiết bị | Điện thoại |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Bản rút gọn của màn 10 cho lúc không ngồi máy tính: xử lý nhanh các khoản cần đối soát, ghi thu tiền mặt ngay tại phòng, và xem tiền vừa về. Việc cần người quyết định đứng trên cùng; danh sách tiền về chỉ để tham khảo.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Thu tiền" trên thanh dưới của các màn điện thoại; việc "tiền về cần đối soát" ở Tổng quan (điện thoại).
- Đi tới: Ghi thu bằng tay (`ManualPayment.dc.html`); Kết quả nạp sao kê (`StatementImport.dc.html`); bản máy tính (`Reconcile.dc.html`) khi cần tìm hóa đơn khác hoặc chia cho nhiều hóa đơn; các mục khác trên thanh dưới.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Thời điểm nạp sao kê gần nhất, số dòng mới và dòng trùng | Tài chính: lần nạp gần nhất | |
| "Cần đối soát · N khoản" | Tài chính: giao dịch ngân hàng chưa khớp (7.4) | Cùng con số với màn 10 |
| Khoản không rõ mã: nội dung, thời điểm, người gửi, số tiền | Tài chính: giao dịch ngân hàng | |
| Các hóa đơn còn nợ có thể gán, số nợ và số còn thiếu sau khi gán | Tài chính: hóa đơn còn nợ | Cùng danh sách và thứ tự với màn 10 |
| Khoản nghi trùng: mã hóa đơn, thời điểm của dòng sao kê và của khoản ghi tay, phòng, khách, số tiền | Tài chính: giao dịch ngân hàng và thanh toán | |
| Tiền về gần đây: phòng, khách, thời điểm, cách ghi nhận, số tiền | Tài chính: thanh toán | Bốn dòng mới nhất đã ghi nhận |

Số liệu mẫu: `du-lieu-mau.md` mục 6. Mọi con số phải trùng với màn 10.

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Ghi thu bằng tay | Luôn được | Mở hộp thoại ghi thu | ADMIN, STAFF |
| Nạp tệp sao kê | Luôn được | Chọn tệp trên điện thoại, rồi sang kết quả nạp | ADMIN, STAFF |
| Gán khoản cho một hóa đơn | Khoản đang "Cần đối soát" | Như màn 10 | ADMIN, STAFF |
| Không liên quan đến tiền thuê | Như trên | Như màn 10 | ADMIN, STAFF |
| Tìm hóa đơn khác hoặc chia cho nhiều hóa đơn | Như trên | Chuyển sang màn 10 | ADMIN, STAFF |
| Đúng, cùng một khoản / Không, đây là khoản khác | Khoản đang "Nghi trùng" | Như màn 10 | ADMIN, STAFF |

Bản điện thoại không có "Hủy ghi nhận" và không có liên kết Sổ cái; ghi đảo làm trên máy tính.

## Quy tắc và kiểm tra

Giống màn 10; xem `10-reconcile.md`. Tóm tắt:

- Chỉ tự khớp khi có đúng một mã hóa đơn và số tiền bằng số còn nợ (8.3).
- Gán thiếu thì "thu một phần"; gán thừa thì phần dư vào số dư trả thừa; "không liên quan" không sinh bút toán doanh thu (8.3).
- Dòng sao kê của hóa đơn đã ghi tay phải được người vận hành xác nhận, không tự ghi thêm (8.3).
- Mỗi giao dịch ngân hàng chỉ xử lý một lần (8.3).
- Dùng được tại hiện trường, kể cả khi mạng chậm (mục 9).

## Trạng thái lỗi và trống

- Không còn khoản cần đối soát: khối viền vàng biến mất, màn bắt đầu bằng tiền về gần đây (đề xuất).
- Mất mạng khi bấm ghi nhận: báo lỗi, giữ nguyên lựa chọn; không ghi nhận ngầm rồi gửi sau, vì có thể trùng với người khác đang xử lý cùng khoản (đề xuất).
- Khoản đã được người khác xử lý: báo và nạp lại danh sách (đề xuất).
- Mẫu chung ở màn 30 (`States`).

## Điểm còn mở

- Hai khoản cần đối soát đang nằm chung một khối; khi có nhiều khoản hơn cần cách xếp khác (mỗi khoản một thẻ, hoặc mở từng khoản). Chưa quyết.
- Nạp tệp sao kê từ điện thoại có thực tế không còn tùy ngân hàng cho tải tệp trên ứng dụng hay không; cần biết tên ngân hàng (8.3).
- Mục "Sự cố" và "Thêm" trên thanh dưới đang trỏ tới màn máy tính (`Tickets`, `Main`), vì chưa có bản điện thoại của các màn đó.
- Bản điện thoại bỏ "Chia cho nhiều hóa đơn", ô tìm hóa đơn, "Hủy ghi nhận" và Sổ cái (đề xuất, để màn gọn).
- Nhánh "Không, đây là khoản khác" là đề xuất, như ở màn 10.
