# 20. Kết quả nạp sao kê

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/StatementImport.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:05 (ngay sau khi nạp tệp; xem `du-lieu-mau.md` mục 6) |

## Mục đích

Sau khi nạp một tệp sao kê, người vận hành cần biết hệ thống đã làm gì với từng dòng: dòng nào tự ghi thu, dòng nào chờ mình, dòng nào bị bỏ qua và vì sao. Màn này giúp tin được kết quả nạp, và cho thấy nạp chồng khoảng ngày với lần trước không sinh khoản thu trùng.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Nạp tệp sao kê" ở Thu tiền và đối soát (máy tính và điện thoại), sau khi chọn tệp.
- Đi tới: Thu tiền và đối soát (`Reconcile.dc.html`) qua liên kết quay lại và nút "Đối soát N khoản còn lại"; nạp tệp khác.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Tên tệp, ngân hàng, thời điểm nạp, khoảng ngày của các giao dịch | Tài chính: lần nạp | Tên tệp và ngân hàng để dạng `[...]` |
| Ô "Dòng đọc được": tổng số dòng, số tiền vào, tiền ra, dòng lỗi | Bộ đọc tệp của ngân hàng (8.3) | |
| Ô "Tự khớp hóa đơn": số dòng, tổng tiền | Tài chính: giao dịch ngân hàng đã khớp (7.4) | |
| Ô "Cần bạn đối soát": số dòng, tổng tiền | Tài chính: giao dịch chưa khớp | Gồm cả dòng nghi trùng khoản ghi tay |
| Ô "Bỏ qua": số dòng tiền ra, số dòng đã nạp trước | Tài chính: kết quả nhận diện trùng | |
| Bảng từng dòng tiền vào: ngày giờ, nội dung, số tiền, kết quả, xử lý | Tài chính: giao dịch ngân hàng (nguồn, mã giao dịch, số tiền, nội dung, trạng thái khớp) | Không liệt kê dòng tiền ra |
| Câu giải thích về nạp lại | Cố định | |

Bốn trạng thái của một dòng tiền vào: Tự khớp · Cần đối soát · Nghi trùng khoản ghi tay · Đã nạp trước đó. Số liệu mẫu: `du-lieu-mau.md` mục 6.

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Nạp tệp khác | Luôn được | Mở chọn tệp, chạy lại việc đọc và khớp | ADMIN, STAFF |
| Đối soát N khoản còn lại | Có dòng cần đối soát | Mở Thu tiền và đối soát | ADMIN, STAFF |

Màn này chỉ báo kết quả. Việc ghi thu cho các dòng tự khớp đã xảy ra khi nạp; không có bước "xác nhận nạp".

## Quy tắc và kiểm tra

- Hệ thống đọc từng dòng tiền vào và chạy quy tắc khớp (8.3). Dòng tiền ra bị bỏ qua.
- Tự khớp khi nội dung chứa đúng một mã hóa đơn và số tiền bằng số còn nợ; còn lại vào "cần đối soát" (8.3). Nội dung có thêm chữ quanh mã vẫn khớp được, miễn là chỉ có một mã.
- Mỗi giao dịch ngân hàng chỉ được xử lý một lần, nhận diện bằng số tham chiếu trong sao kê; không có số tham chiếu thì dùng tổ hợp ngày giờ, số tiền, nội dung. Nạp lại cùng tệp hoặc hai tệp chồng khoảng ngày không tạo khoản thu trùng (8.3).
- Hóa đơn đã ghi tay là đã thu, rồi dòng sao kê tương ứng được nạp: dòng đó vào "cần đối soát" để xác nhận, không tự ghi thêm (8.3).
- Mỗi ngân hàng một bộ đọc tệp, nằm sau một lớp trung gian (8.3).
- Mỗi khoản tự khớp sinh bút toán trong cùng giao dịch với thanh toán (7.4).
- Mỗi dòng cần đối soát sinh việc cần chú ý (6.5).

## Trạng thái lỗi và trống

- Tệp sai định dạng hoặc không phải của ngân hàng đã cấu hình: không nạp dòng nào, báo rõ lý do (đề xuất).
- Một số dòng lỗi định dạng: các dòng đọc được vẫn nạp; ô đầu tiên báo số dòng lỗi, có danh sách dòng lỗi để xem (đề xuất).
- Tệp không có dòng tiền vào mới: bảng trống, ghi "không có giao dịch mới" (đề xuất).
- Tệp quá lớn hoặc dịch vụ không trả lời: báo lỗi, không nạp dở dang; cả tệp nạp trong một giao dịch (đề xuất).
- Mẫu chung ở màn 30 (`States`).

## Điểm còn mở

- Chưa biết tên ngân hàng và chưa có tệp sao kê mẫu, nên chưa biết tệp có số tham chiếu, giờ giao dịch, tên người gửi hay không (8.3, mục 10). Bảng trên bản phác giả định có ngày giờ.
- Ngân hàng có thêm chữ vào đầu hoặc cắt bớt nội dung chuyển khoản không: chưa xác minh (mục 10).
- Bản thiết kế không có đối tượng "lần nạp" (tên tệp, ai nạp, lúc nào, số dòng). Màn này cần nó để mở lại kết quả cũ (đề xuất: thêm vào mô hình dữ liệu của Tài chính).
- Chưa có màn chọn tệp trước khi nạp và chưa có danh sách các lần nạp trước.
- Dòng tiền ra chỉ đếm, không hiện. Sau này có thể dùng để đối chiếu chi phí và hoàn cọc; ngoài phạm vi phần 1.
- Dòng lỗi định dạng hiện ở đâu chưa vẽ.
