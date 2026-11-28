# 10. Thu tiền và đối soát

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Reconcile.dc.html` |
| Thiết bị | Máy tính (bản rút gọn cho điện thoại: màn 27) |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30, ngay sau lần nạp sao kê 10:05 |

## Mục đích

Xem tiền đã về (từ sao kê và từ ghi tay) và xử lý những khoản hệ thống không tự khớp được. Có hai loại việc: gán một khoản không rõ mã vào đúng hóa đơn, và xác nhận một dòng sao kê có trùng với khoản đã ghi tay không. Màn này giúp không ghi thu hai lần cho một khoản tiền, và không để tiền nằm ngoài sổ.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Thu tiền và đối soát" trên thanh điều hướng; việc "tiền về cần đối soát" ở Tổng quan; nút "Đối soát N khoản còn lại" ở Kết quả nạp sao kê.
- Đi tới: Ghi thu bằng tay (`ManualPayment.dc.html`); Kết quả nạp sao kê (`StatementImport.dc.html`) qua "Nạp tệp sao kê"; Sổ cái (`Ledger.dc.html`).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Tài khoản nhận tiền, thời điểm nạp sao kê gần nhất, số dòng mới và dòng trùng | Tài chính: tài khoản nhận tiền, lần nạp gần nhất | STAFF thấy tài khoản thu tiền; không thấy tài khoản của chủ nhà (xem `MAU-TAI-LIEU.md`) |
| Số khoản cần đối soát | Tài chính: giao dịch ngân hàng ở trạng thái chưa khớp (7.4) | Cùng con số với việc cần chú ý |
| Danh sách tiền về: nội dung, thời điểm, kết quả, số tiền, trạng thái | Tài chính: giao dịch ngân hàng và thanh toán ghi tay (7.4) | Trộn hai nguồn, mới nhất ở trên |
| Trạng thái từng dòng | Tài chính: trạng thái khớp | Tự khớp · Cần đối soát · Nghi trùng khoản ghi tay · Ghi tay (kèm hình thức) |
| Khối "Gán khoản": nội dung, người gửi, các hóa đơn còn nợ có thể khớp, số còn thiếu sau khi gán | Tài chính: hóa đơn còn nợ | Hóa đơn quá hạn xếp trước |
| Khối "Xác nhận khoản nghi trùng": dòng sao kê cạnh khoản ghi tay | Tài chính: giao dịch ngân hàng và thanh toán của cùng hóa đơn | |

Số liệu mẫu: `du-lieu-mau.md` mục 6.

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Nạp tệp sao kê | Luôn được | Mở chọn tệp, rồi sang Kết quả nạp sao kê | ADMIN, STAFF |
| Ghi thu bằng tay | Luôn được | Mở hộp thoại ghi thu | ADMIN, STAFF |
| Gán khoản cho một hóa đơn | Khoản đang "Cần đối soát" | Ghi thanh toán. Thiếu: hóa đơn "thu một phần". Thừa: phần dư vào số dư trả thừa của hợp đồng (8.3) | ADMIN, STAFF |
| Tìm hóa đơn khác theo phòng hoặc tên khách | Như trên | Thêm hóa đơn tìm được vào danh sách lựa chọn | ADMIN, STAFF |
| Chia cho nhiều hóa đơn | Như trên | Nhập số tiền cho từng hóa đơn; tổng phải bằng số tiền của khoản | ADMIN, STAFF |
| Không liên quan đến tiền thuê | Như trên | Đánh dấu "không liên quan", không sinh bút toán doanh thu (8.3) | ADMIN, STAFF |
| Đúng, cùng một khoản | Khoản đang "Nghi trùng" | Gắn dòng sao kê vào khoản ghi tay; không ghi thu thêm (8.3) | ADMIN, STAFF |
| Không, đây là khoản khác | Như trên | Ghi dòng sao kê thành một khoản thu nữa; hóa đơn đã đủ nên toàn bộ vào số dư trả thừa | ADMIN, STAFF |
| Hủy ghi nhận | Dòng đã ghi nhận thu; đã nhập lý do | Ghi bút toán đảo; hóa đơn trở lại số còn nợ trước đó | ADMIN (6.6) |

## Quy tắc và kiểm tra

- Tự khớp chỉ khi nội dung chứa đúng một mã hóa đơn và số tiền bằng số còn nợ. Mọi trường hợp khác vào hàng "cần đối soát" (8.3).
- Gán tay: trả thiếu thì "thu một phần"; trả thừa thì phần dư vào số dư trả thừa; không thuộc khách nào thì "không liên quan", không sinh bút toán doanh thu (8.3).
- Hóa đơn đã ghi tay là đã thu, sau đó dòng sao kê tương ứng được nạp: dòng đó vào "cần đối soát" để xác nhận, không tự ghi thêm (8.3).
- Mỗi giao dịch ngân hàng chỉ được xử lý một lần (8.3).
- Số dư trả thừa giữ theo hợp đồng, tự trừ vào hóa đơn kế tiếp khi phát hành (7.4).
- Sổ cái chỉ thêm; sửa sai bằng ghi đảo (7.4). Nhân viên không ghi đảo sổ (6.6).
- Khoản chưa khớp sinh việc "cần đối soát"; việc tự biến mất khi đã xử lý (6.5, 8.6).

## Trạng thái lỗi và trống

- Không có khoản nào cần đối soát: hai khối bên phải thay bằng một dòng "Không còn khoản nào cần đối soát" (đề xuất).
- Chưa nạp sao kê lần nào: danh sách trống, nhắc nạp tệp đầu tiên (đề xuất).
- Chia cho nhiều hóa đơn mà tổng không bằng số tiền: báo lỗi, khóa nút ghi nhận (đề xuất).
- Hai người cùng gán một khoản: người sau nhận báo "khoản này đã được xử lý" (đề xuất, suy từ quy tắc xử lý một lần).
- STAFF: không thấy "Hủy ghi nhận", hoặc thấy nhưng khóa (đề xuất).
- Mẫu chung ở màn 30 (`States`).

## Điểm còn mở

- "Chia cho nhiều hóa đơn" chỉ là một lựa chọn; biểu mẫu nhập số tiền từng hóa đơn chưa vẽ. Mục 7.4 cho phép một thanh toán phân bổ vào nhiều hóa đơn.
- Nhánh "Không, đây là khoản khác" không có trong bản thiết kế; mục 8.3 chỉ nói xác nhận là cùng một khoản. Ghi thành số dư trả thừa là đề xuất.
- "Hủy ghi nhận" trên một khoản tự khớp từ sao kê: dòng sao kê sau đó quay về "cần đối soát" hay thành "không liên quan" chưa quyết (đề xuất: quay về "cần đối soát").
- Hộp thoại nhập lý do khi hủy ghi nhận chưa vẽ.
- Nút chính của khối gán khoản đổi chữ theo lựa chọn (thu một phần, thu đủ, bỏ qua); bản phác chỉ vẽ một trường hợp.
- Gán một khoản lớn hơn số nợ: bản phác chỉ có dòng giải thích, chưa có bước xác nhận số dư trả thừa sẽ tạo ra.
- Danh sách tiền về chưa có bộ lọc theo ngày, trạng thái, cơ sở.
