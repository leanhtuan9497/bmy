# 28. Ghi thu bằng tay

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/ManualPayment.dc.html` |
| Thiết bị | Cả hai (hộp thoại) |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Ghi nhận một khoản tiền khách đã trả cho một hóa đơn mà hệ thống chưa biết: tiền mặt, hoặc chuyển khoản chưa có trong sao kê đã nạp. Hộp thoại nói trước điều gì xảy ra khi nhập ít hơn hoặc nhiều hơn số còn nợ, và điều gì xảy ra khi dòng sao kê của khoản này được nạp sau.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Ghi thu bằng tay" ở Chi tiết hóa đơn (hóa đơn đã chọn sẵn); cùng nút ở Thu tiền và đối soát, bản máy tính và bản điện thoại.
- Đi tới: đóng hộp thoại và quay về màn đã mở nó, sau khi ghi nhận hoặc hủy.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Kỳ, mã hóa đơn, phòng, khách | Tài chính: hóa đơn (7.4) | |
| Còn nợ | Tài chính: tổng hóa đơn trừ các khoản đã phân bổ | |
| Hình thức: tiền mặt / chuyển khoản, chưa nạp sao kê | Người dùng chọn | Hai hình thức của thanh toán (7.4) |
| Số tiền nhận | Điền sẵn bằng số còn nợ, sửa được | |
| Ngày nhận | Điền sẵn hôm nay, sửa được | |
| Câu giải thích bằng, ít hơn, nhiều hơn số còn nợ | Cố định | |
| Ghi chú | Người dùng nhập | |
| Ảnh biên nhận | Người dùng đính kèm | Không bắt buộc |
| Lưu ý về dòng sao kê nạp sau | Cố định | Nền vàng |

Số liệu mẫu: `du-lieu-mau.md` mục 6 (hóa đơn quá hạn).

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn hình thức | Luôn được | Quyết định tài khoản ghi Nợ: tiền mặt hoặc ngân hàng | ADMIN, STAFF |
| Đính kèm ảnh biên nhận | Luôn được | Lưu ảnh vào kho tệp của Tài chính | ADMIN, STAFF |
| Ghi nhận đã thu | Số tiền lớn hơn 0; có ngày nhận | Tạo thanh toán, phân bổ vào hóa đơn, sinh bút toán trong cùng giao dịch. Bằng số nợ: "đã thu đủ". Ít hơn: "thu một phần". Nhiều hơn: phần dư vào số dư trả thừa của hợp đồng | ADMIN, STAFF |
| Hủy | Luôn được | Đóng hộp thoại, không ghi gì | ADMIN, STAFF |

Nút chính ghi rõ số tiền sẽ ghi nhận và đổi theo ô "Số tiền nhận".

## Quy tắc và kiểm tra

- Ghi tay là một trong hai cách đưa tiền về vào hệ thống; dùng cho chuyển khoản hoặc tiền mặt (8.3).
- Trả thiếu: hóa đơn "thu một phần". Trả thừa: phần dư vào số dư trả thừa của hợp đồng, tự trừ vào hóa đơn kế tiếp (8.3, 7.4).
- Hóa đơn đã ghi tay là đã thu, sau đó dòng sao kê tương ứng được nạp: dòng đó vào "cần đối soát" để xác nhận là cùng một khoản, không tự ghi thêm (8.3).
- Thanh toán ghi: số tiền, hình thức, thời điểm, phân bổ vào hóa đơn nào (7.4).
- Mọi nghiệp vụ sinh bút toán trong cùng giao dịch; sổ cái chỉ thêm (7.4). Ghi nhầm thì ghi đảo, không sửa.
- Ghi lại ai làm, lúc nào (6.6).
- Tiền là số nguyên đồng, không có phần lẻ (6.7).

## Trạng thái lỗi và trống

- Số tiền trống, bằng 0 hoặc không phải số: báo lỗi tại ô, khóa nút ghi nhận.
- Ngày nhận ở tương lai: báo lỗi (đề xuất).
- Số tiền lớn hơn số còn nợ: không chặn; hiện rõ phần dư sẽ thành số dư trả thừa và hỏi lại trước khi ghi (đề xuất).
- Hóa đơn đã thu đủ trong lúc hộp thoại đang mở (ví dụ sao kê vừa được nạp): từ chối, báo "hóa đơn này đã thu đủ", nạp lại số còn nợ (đề xuất).
- Bấm ghi nhận hai lần: chỉ tạo một thanh toán (đề xuất; cần khóa chống gửi trùng).
- Mẫu chung ở màn 30 (`States`).

## Điểm còn mở

- Mở từ Thu tiền và đối soát thì chưa có hóa đơn nào được chọn; bước chọn hóa đơn (tìm theo phòng hoặc tên khách) chưa vẽ.
- Ghi thu một lần cho nhiều hóa đơn của cùng khách (ví dụ khách đưa tiền mặt trả cả hai kỳ) chưa có; mục 7.4 cho phép một thanh toán phân bổ vào nhiều hóa đơn.
- Ô thời điểm chỉ có ngày. Mục 7.4 ghi "thời điểm"; dữ liệu mẫu có cả giờ cho khoản ghi tay. Chưa rõ giờ lấy từ lúc bấm hay cho nhập.
- Có cho ghi ngày nhận lùi về quá khứ bao xa (kỳ sổ đã đối chiếu) chưa có quy tắc.
- Sửa một khoản ghi tay nhầm: làm ở danh sách tiền về bằng "Hủy ghi nhận", chỉ ADMIN (6.6). Nhân viên ghi nhầm phải nhờ quản trị; cần chủ dự án xác nhận là chấp nhận được.
- Ảnh biên nhận không có trong đối tượng "Thanh toán" ở mục 7.4 (đề xuất: thêm).
