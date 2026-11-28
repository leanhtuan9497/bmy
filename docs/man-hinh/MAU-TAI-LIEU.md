# Mẫu tài liệu cho một màn hình

Mỗi màn hình có một tệp trong `docs/man-hinh/`, tên theo số thứ tự và tên tệp phác, ví dụ `03-billing.md`. Viết bằng tiếng Việt, câu ngắn, nói thẳng. Người đọc là người sẽ xây hoặc sửa màn này sau nhiều tháng và không còn nhớ bối cảnh.

Chép khung dưới đây. Giữ đủ các mục; mục nào không có gì thì ghi "Không có", không bỏ mục.

```markdown
# <số>. <Tên màn hình>

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/<Tên>.dc.html` |
| Thiết bị | Máy tính / Điện thoại / Cả hai |
| Ai dùng | Quản trị, nhân viên / Khách thuê (không đăng nhập) / ... |
| Dịch vụ cấp dữ liệu | Cho thuê, Tài chính, ... |
| Nghiệp vụ liên quan | [Tên nghiệp vụ](../nghiep-vu/<tệp>.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 (hoặc thời điểm riêng, xem `du-lieu-mau.md`) |

## Mục đích

Hai đến bốn câu: người dùng đến màn này để làm việc gì, và màn này giúp họ tránh sai sót nào.

## Mở từ đâu, đi tới đâu

- Mở từ: ...
- Đi tới: ...

## Hiển thị

Bảng: thông tin | lấy từ đâu (dịch vụ, đối tượng dữ liệu theo mục 7 của bản thiết kế) | ghi chú.

## Thao tác

Bảng: thao tác | điều kiện được làm | hệ thống làm gì | ai được làm (ADMIN, STAFF).

## Quy tắc và kiểm tra

Các quy tắc nghiệp vụ mà màn này phải giữ, mỗi quy tắc một dòng, kèm mục của bản thiết kế.

## Trạng thái lỗi và trống

Người dùng thấy gì khi: chưa có dữ liệu; nhập sai; dịch vụ phía sau không trả lời; không đủ quyền.

## Điểm còn mở

Những gì bản phác chưa quyết, hoặc khác với bản thiết kế. Không có thì ghi "Không có".
```

Quy tắc viết:

- Không chép lại số liệu mẫu vào tài liệu màn hình; trỏ sang `du-lieu-mau.md`.
- Quy tắc nghiệp vụ lấy từ bản thiết kế `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md`; ghi số mục. Nếu màn phác khác bản thiết kế, ghi vào "Điểm còn mở", không tự chọn bên nào đúng.
- Điều gì là suy đoán của người viết thì ghi rõ "(đề xuất)".
- Quyền: `ADMIN` làm được mọi thứ; `STAFF` vận hành hằng ngày nhưng không sửa chủ nhà, cơ sở, phòng và không thấy tài khoản ngân hàng của chủ nhà (mục 6.6).
