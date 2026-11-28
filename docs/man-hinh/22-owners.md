# 22. Chủ nhà

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Owners.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị (sửa); nhân viên (chỉ xem danh sách, không thấy tài khoản ngân hàng) |
| Dịch vụ cấp dữ liệu | Tài sản, Tài chính |
| Nghiệp vụ liên quan | [Tài sản và chủ nhà](../nghiep-vu/10-tai-san-va-chu-nha.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Khai báo các chủ nhà và xem mỗi chủ có những cơ sở nào, tháng này đã thu bao nhiêu. Ở phần 1 chỉ có một chủ thật là chủ dự án; chủ nhà tồn tại ngay từ đầu để mọi doanh thu, chi phí đều gom được theo chủ, và phần 3 (vận hành hộ chủ khác) không phải sửa nền.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Chủ nhà" ở [Cơ sở và phòng](02-rooms.md); liên kết "Quản lý chủ nhà" ở [Sửa cơ sở](21-propertyedit.md).
- Đi tới: "‹ Cơ sở và phòng" quay lại màn 2.

## Hiển thị

Số liệu mẫu: xem mục 4 và 6 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Danh sách chủ nhà: tên, nhãn loại, điện thoại, email | Tài sản: chủ nhà | Loại: chính chủ dự án, hoặc chủ bên ngoài |
| Các cơ sở của từng chủ | Tài sản: cơ sở theo chủ nhà | Chủ chưa có cơ sở thì ghi rõ |
| Đã thu trong tháng, đến hôm nay | Tài chính: thanh toán trong tháng lịch, gom theo chủ nhà | Mỗi bút toán đã gắn chủ nhà (mục 7.4) |
| Ghi chú phạm vi | Cố định | Bảng kê, phí vận hành, tài khoản xem cho chủ nhà thuộc phần 3 |
| Biểu mẫu sửa: họ tên hoặc tên pháp nhân, loại, điện thoại, email, ghi chú | Tài sản: chủ nhà | Chủ đang chọn có viền xanh ở danh sách |
| Tài khoản ngân hàng của chủ nhà: ngân hàng, số tài khoản, tên chủ tài khoản | Tài sản: chủ nhà | Chỉ quản trị thấy; để trả tiền cho chủ nhà ở phần 3 |

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Thêm chủ nhà | Có tên | Tạo chủ nhà; phát sự kiện "chủ nhà được tạo" | ADMIN |
| Chọn một chủ nhà | Luôn được | Biểu mẫu bên phải hiện thông tin của chủ đó | ADMIN; STAFF chỉ xem |
| Sửa và lưu | Dữ liệu hợp lệ | Lưu; phát sự kiện "chủ nhà được sửa" kèm số phiên bản mới | ADMIN |
| Ngừng dùng chủ nhà | Chủ không còn cơ sở đang hoạt động | Đánh dấu ngừng dùng; không xóa | ADMIN |

## Quy tắc và kiểm tra

- Chủ nhà có: tên, loại (chính chủ dự án hoặc chủ bên ngoài), liên hệ, tài khoản ngân hàng (mục 7.1).
- Tài khoản ngân hàng của chủ nhà dùng để trả tiền cho chủ nhà ở phần 3. Nó không phải tài khoản thu tiền của khách; tài khoản thu tiền cấu hình ở Tài chính (mục 7.1, 8.3).
- Mỗi cơ sở thuộc đúng một chủ nhà (mục 7.1; quyết định đã chốt của dự án).
- Chủ nhà là "cấu hình": chỉ quản trị thêm và sửa (mục 6.6).
- Tài sản phát sự kiện khi chủ nhà được tạo hoặc sửa; Cho thuê, Tài chính, Thông báo, Bảo trì cập nhật bản sao gồm mã, tên (mục 6.5). Bản sao không cần và không nên mang tài khoản ngân hàng. (đề xuất)
- Vai trò chủ nhà chỉ xem đã khai báo trong Keycloak nhưng chưa dùng; phần 3 gắn tài khoản đăng nhập với bản ghi chủ nhà (mục 6.6).
- Chủ nhà còn cơ sở đang hoạt động thì không ngừng dùng được. (đề xuất; ghi trên bản phác, bản thiết kế chỉ nêu ràng buộc cho phòng và cơ sở ở mục 6.8)

## Trạng thái lỗi và trống

- Chưa có chủ nhà nào: không xảy ra khi hệ thống đã chạy, vì cơ sở đầu tiên cần một chủ. Lần đầu cài đặt: hiện lời báo trống và nút "Thêm chủ nhà".
- Nhập sai: thiếu tên, email sai dạng, số tài khoản có ký tự không phải số thì báo dưới ô nhập và không lưu.
- Ngừng dùng chủ còn cơ sở: báo "Chủ nhà còn <n> cơ sở đang hoạt động, chưa ngừng dùng được."
- Tài chính không trả lời: số "Đã thu" thay bằng lời báo chưa tải được và nút "Thử lại"; danh sách và biểu mẫu vẫn dùng được (mẫu 6 ở [30-states.md](30-states.md)).
- Không đủ quyền: nhân viên thấy danh sách, không thấy khối tài khoản ngân hàng, các nút thêm, lưu, ngừng dùng bị ẩn; gửi yêu cầu sửa thì nhận "Việc này cần quyền quản trị." (mẫu 7).

## Điểm còn mở

- "Chỉ quản trị thấy tài khoản ngân hàng của chủ nhà" được ghi trong khung tài liệu màn hình và trên bản phác, nhưng mục 6.6 của bản thiết kế chỉ nói nhân viên không sửa cấu hình, chưa nói nhân viên không được xem. Cần bổ sung vào bản thiết kế hoặc bỏ quy tắc này.
- Nhân viên có được mở màn Chủ nhà để xem hay không: bản thiết kế chưa nói. Tài liệu này giả định được xem. (đề xuất)
- Số "Đã thu" tính theo ngày tiền về trong tháng lịch, cùng định nghĩa với thẻ ở Tổng quan. Ở phần 3 có thể cần thêm số theo kỳ.
- Chủ dự án có cần điền tài khoản ngân hàng của chính mình ở đây không, khi tài khoản thu tiền đã nằm ở Tài chính: chưa quyết. (đề xuất: để trống được)
- Bản phác chưa vẽ trạng thái "đã ngừng dùng" của một chủ nhà trong danh sách.
- Quy định về giữ tiền hộ chủ nhà chưa được xác minh (mục 10); ảnh hưởng tới cách dùng tài khoản này ở phần 3.
