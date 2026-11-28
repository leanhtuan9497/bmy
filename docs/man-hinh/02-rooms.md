# 2. Cơ sở và phòng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Rooms.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài sản, Cho thuê, Tài chính |
| Nghiệp vụ liên quan | [Tài sản và chủ nhà](../nghiep-vu/10-tai-san-va-chu-nha.md), [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Xem tình trạng từng phòng của một cơ sở trên một sơ đồ ô: phòng nào đang thuê, trống, sắp hết hạn hợp đồng, đang nợ quá hạn. Chọn một ô để thấy mọi thứ về phòng đó ở bảng bên phải và đi thẳng tới hợp đồng, hóa đơn, biên bản, sự cố của phòng. Màn này giúp trả lời nhanh khi khách hỏi, không phải mở nhiều màn.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Cơ sở và phòng" trên thanh điều hướng.
- Đi tới, từ đầu trang: [Sửa cơ sở, phòng và đồ đạc](21-propertyedit.md), [Chủ nhà](22-owners.md).
- Đi tới, từ bảng chi tiết phòng:
  - "Xem hợp đồng" → [Chi tiết hợp đồng](16-contractdetail.md)
  - "Hóa đơn của phòng" → [Chi tiết hóa đơn](19-invoicedetail.md)
  - "Lập biên bản bàn giao" → [Biên bản nhận phòng](18-checkin.md)
  - "Báo trả phòng" → [Báo trả phòng](33-moveoutnotice.md)
  - "Sự cố của phòng" → [Sự cố và bảo trì](08-tickets.md)

## Hiển thị

Số liệu mẫu: xem mục 4, 5, 6 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Tên cơ sở, chủ nhà, địa chỉ | Tài sản: cơ sở, chủ nhà | |
| Số phòng đang thuê trên tổng số | Cho thuê: lịch chiếm chỗ tại hôm nay | |
| Ô phòng: mã phòng, giá niêm yết (khi trống) | Tài sản: phòng | Chỉ hiện phòng "đang dùng" |
| Ô phòng: khách đứng tên, giá thuê đang áp dụng | Cho thuê: hợp đồng có hiệu lực, giá thuê theo giai đoạn | |
| Nhãn trạng thái của ô | Ghép: Cho thuê (có hợp đồng hay không, còn bao nhiêu ngày) và Tài chính (có hóa đơn quá hạn hay không) | Đang thuê, Sắp hết hạn, Quá hạn, Trống |
| Dòng ghi chú của ô | Cho thuê, Tài chính | Ngày hết hợp đồng; số nợ quá hạn; tạm trú chưa đăng ký; trống từ ngày nào và vì sao |
| Chi tiết: thời hạn hợp đồng, số người ở, tạm trú và ngày đăng ký | Cho thuê: hợp đồng | Phòng trống có hợp đồng nháp thì ghi tên khách và thời hạn của bản nháp |
| Chi tiết: cọc đang giữ | Tài chính: cọc theo hợp đồng | Phòng vừa trả mà chưa hoàn cọc: ghi số đang giữ và số chờ hoàn |
| Chi tiết: điện, nước của kỳ gần nhất (lượng dùng và thành tiền) | Tài chính: dòng hóa đơn của kỳ gần nhất | Phòng trả giữa kỳ không có hóa đơn kỳ; ghi rõ là tính ở quyết toán |
| Chi tiết: công nợ | Tài chính: tổng còn nợ theo hợp đồng và phần đã quá hạn | Phòng đang quá hạn ghi cả hai số |

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn cơ sở | Luôn được | Đổi sơ đồ sang cơ sở khác | ADMIN, STAFF |
| Chọn một ô phòng | Luôn được | Bảng chi tiết đổi sang phòng đó; ô được viền xanh | ADMIN, STAFF |
| Mở hợp đồng, hóa đơn, sự cố của phòng | Phòng có dữ liệu tương ứng | Chuyển màn | ADMIN, STAFF |
| Lập biên bản bàn giao | Phòng có hợp đồng có hiệu lực hoặc đã báo kết thúc | Mở biên bản nhận phòng hoặc trả phòng | ADMIN, STAFF |
| Báo trả phòng | Hợp đồng đang có hiệu lực | Mở hộp thoại Báo trả phòng | ADMIN, STAFF |
| Thêm cơ sở, Sửa cơ sở và phòng, Chủ nhà | Luôn mở được để xem | Chuyển màn | Sửa: chỉ ADMIN (mục 6.6) |

## Quy tắc và kiểm tra

- Phòng thuộc một cơ sở, cơ sở thuộc một chủ nhà (mục 7.1). Villa là một đơn vị cho thuê duy nhất, hiện thành một ô.
- Phòng trống từ hôm sau ngày ra, không chờ hoàn cọc; hợp đồng cũ ở trạng thái "chờ xử lý cọc" (mục 8.5).
- Hợp đồng nháp chưa chiếm phòng. Phòng chỉ bị chiếm khi hợp đồng được kích hoạt và dòng lịch được ghi (mục 7.2, 8.1).
- "Sắp hết hạn" là hợp đồng còn 30 ngày trở xuống (mục 8.4).
- "Quá hạn" là hợp đồng có ít nhất một hóa đơn qua hạn đóng mà chưa thu đủ (mục 7.4).
- Màn ghép dữ liệu của ba dịch vụ ở phía giao diện; các dịch vụ không gọi nhau (mục 6.5).

## Trạng thái lỗi và trống

- Cơ sở chưa có phòng: hiện lời báo trống kèm nút "Thêm phòng" dẫn tới màn Sửa cơ sở (chỉ quản trị thấy nút).
- Tài chính không trả lời: ô phòng vẫn hiện khách và hợp đồng; nhãn "Quá hạn", cọc, điện nước, công nợ thay bằng lời báo chưa tải được và nút "Thử lại" (mẫu 6 ở [30-states.md](30-states.md)).
- Cho thuê không trả lời: ô phòng chỉ còn mã phòng và giá niêm yết, kèm lời báo.
- Không đủ quyền: nhân viên bấm "Sửa cơ sở và phòng" hay "Chủ nhà" thì xem được, nhưng phần chỉ quản trị sửa được bị khóa (mẫu 7).

## Điểm còn mở

- Bản phác không ẩn được nút theo trạng thái, nên phòng trống vẫn hiện đủ năm liên kết. Khi xây: phòng trống chỉ còn "Tạo hợp đồng" (hoặc "Mở hợp đồng nháp") và "Sự cố của phòng". (đề xuất)
- "Lập biên bản bàn giao" đang trỏ cố định tới Biên bản nhận phòng. Khi xây: hợp đồng đã báo kết thúc thì mở Biên bản trả phòng. (đề xuất)
- Trên bản phác, các liên kết mở một màn mẫu cố định, không theo phòng đang chọn. "Hóa đơn của phòng" mở thẳng một hóa đơn; khi xây nên mở danh sách hóa đơn của phòng. (đề xuất)
- Một phòng vừa quá hạn vừa sắp hết hạn thì hiện nhãn nào: bản thiết kế chưa nói. (đề xuất: Quá hạn thắng)
- Ngày đăng ký tạm trú chỉ có ở hai phòng trong dữ liệu mẫu; các phòng khác ghi "Đã đăng ký" không kèm ngày.
- Bản phác chỉ vẽ sơ đồ của Apartment; chưa vẽ trạng thái khi chọn Villa và hộp thoại "Thêm cơ sở".
