# 32. Ghi khoản chi (hộp thoại)

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/ExpenseForm.dc.html` |
| Thiết bị | Cả hai (hộp thoại 640×760) |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Chi phí](../nghiep-vu/09-chi-phi.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md) |
| Thời điểm của dữ liệu mẫu | 01/12/2026 09:00, lúc nhập khoản Internet tháng 12 (xem `du-lieu-mau.md`, mục 1 và mục 10) |

## Mục đích

Người vận hành ghi một khoản chi nhập tay: điện khu vực chung, internet, vệ sinh, bảo trì thuê ngoài. Hộp thoại buộc gắn khoản chi với một cơ sở hoặc một phòng, để hệ thống tự biết khoản đó thuộc chủ nhà nào. Nó cũng nhắc rằng khoản chi từ sự cố đã được ghi tự động, tránh nhập trùng.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Ghi khoản chi" ở `Expenses.dc.html`.
- Đi tới: `Expenses.dc.html`, khi lưu xong hoặc bấm "Hủy". Sau khi lưu, màn Chi phí mở đúng tháng của ngày chi (đề xuất).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Ngày chi | Người dùng nhập; mặc định hôm nay (đề xuất) | Ngày nghiệp vụ, không kèm giờ |
| Tên khoản chi | Người dùng nhập | |
| Loại: Vận hành, Sửa chữa, Bảo trì, Khác | Tài chính: danh mục loại chi phí | |
| Số tiền | Người dùng nhập | Đồng, số nguyên |
| Gắn với: một cơ sở, hoặc một phòng của cơ sở | Tài chính: bản sao cơ sở và phòng từ Tài sản (mục 6.5) | Chọn đúng một |
| "Thuộc chủ nhà" | Suy ra từ cơ sở đã chọn | Chỉ đọc, đổi theo lựa chọn "Gắn với" |
| Trả bằng: chuyển khoản hoặc tiền mặt | Người dùng chọn | Quyết định bút toán ghi Có vào ngân hàng hay tiền mặt |
| Ghi chú | Người dùng nhập | Không bắt buộc |
| Ảnh chứng từ | Người dùng tải lên kho tệp của Tài chính | |
| Khối chú thích về khoản chi từ sự cố và việc không sửa được số tiền | Văn bản cố định | |
| Nút lưu, lặp lại số tiền sẽ ghi | Trường "Số tiền" | Để người dùng soát lần cuối |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| "Đính kèm ảnh chứng từ" | Luôn được | Tải ảnh lên trực tiếp bằng đường dẫn ký sẵn; Tài chính chỉ lưu khóa tệp (mục 6.4) | ADMIN, STAFF |
| "Lưu khoản chi" | Đủ ngày, tên, loại, số tiền lớn hơn 0, và nơi gắn | Trong một giao dịch: tạo khoản chi và bút toán Nợ chi phí, Có ngân hàng hoặc tiền mặt; đóng hộp thoại | ADMIN, STAFF |
| "Hủy" | Luôn được | Đóng hộp thoại, không lưu gì | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Khoản chi gồm số tiền, ngày, loại, gắn với phòng hoặc cơ sở (suy ra chủ nhà), ảnh chứng từ (mục 7.4).
- Chủ nhà gắn ở cấp cơ sở; mọi phòng của một cơ sở thuộc cùng một chủ (mục 7.1). Vì vậy người dùng không chọn chủ nhà.
- Lưu khoản chi và ghi bút toán nằm trong cùng một giao dịch; bút toán gắn phòng, cơ sở, chủ nhà khi có (mục 7.4).
- Sổ cái chỉ thêm (mục 7.4): sau khi lưu không sửa số tiền; sai thì hủy khoản chi bằng ghi đảo rồi ghi lại. Ghi đảo chỉ ADMIN làm được (mục 6.6).
- Khoản chi từ sự cố do Tài chính tự tạo khi nhận sự kiện đóng sự cố có chi phí (mục 11b, phần 1b); không nhập ở đây.
- Số tiền là số nguyên đồng (mục 6.7). Ngày chi là ngày lịch theo múi giờ Việt Nam (mục 6.7).
- Bấm lưu hai lần không được tạo hai khoản chi (đề xuất).

## Trạng thái lỗi và trống

- Mở lần đầu: ngày là hôm nay, các ô khác trống, chưa chọn nơi gắn; dòng "Thuộc chủ nhà" ẩn cho đến khi chọn (đề xuất).
- Nhập sai: thiếu trường bắt buộc, số tiền bằng 0 hoặc không phải số, ngày ở tương lai thì báo ngay dưới trường đó và không đóng hộp thoại (đề xuất).
- Ảnh không tải lên được: báo tại nút đính kèm; vẫn cho lưu không có ảnh, màn Chi phí hiện "Chưa có" ở cột chứng từ (đề xuất).
- Dịch vụ Tài chính không trả lời: giữ nguyên nội dung đã nhập, báo "Chưa lưu được, vui lòng thử lại" (đề xuất).
- Không đủ quyền: ADMIN và STAFF đều ghi được khoản chi (đề xuất; mục 6.6 coi đây là việc hằng ngày).

## Điểm còn mở

- "Trả bằng" chưa có trong mô hình chi phí của bản thiết kế (mục 7.4); bản phác thêm vì bút toán cần biết ghi Có vào tài khoản nào.
- "Tên khoản chi" và "Ghi chú" cũng chưa có trong mô hình; bản thiết kế chỉ nêu số tiền, ngày, loại, nơi gắn, ảnh.
- Danh mục loại (Vận hành, Sửa chữa, Bảo trì, Khác) là đề xuất; chưa quyết có cho người dùng tự thêm loại không.
- Ảnh chứng từ có bắt buộc không, và giới hạn số ảnh, dung lượng: chưa quyết.
- Có cho ghi ngày chi lùi về tháng trước không, nhất là khi sau này có báo cáo cho chủ nhà đã chốt theo tháng (phần 3): chưa quyết.
- Khoản chi chung cho nhiều cơ sở (ví dụ phí phần mềm) chưa có chỗ gắn; bản thiết kế buộc gắn với một phòng hoặc một cơ sở.
- Khoản chi lặp hằng tháng (internet, vệ sinh) hiện phải nhập lại mỗi tháng; chép từ tháng trước là việc để sau (đề xuất).
- Khoản mẫu "Internet tháng 12" trùng với khoản đã có trong sổ cái mẫu ngày 01/12 09:00; hộp thoại minh họa lúc nhập khoản đó, không phải một khoản thứ hai.
