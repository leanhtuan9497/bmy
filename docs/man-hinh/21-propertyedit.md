# 21. Sửa cơ sở, phòng và đồ đạc

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/PropertyEdit.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị (sửa mọi thứ); nhân viên (chỉ sửa danh sách đồ đạc) |
| Dịch vụ cấp dữ liệu | Tài sản |
| Nghiệp vụ liên quan | [Tài sản và chủ nhà](../nghiep-vu/10-tai-san-va-chu-nha.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Nơi khai báo và sửa dữ liệu gốc về tài sản: thông tin cơ sở, danh sách phòng với giá niêm yết, và danh sách đồ đạc của từng phòng. Dữ liệu ở đây được các dịch vụ khác chép lại qua sự kiện, nên sai ở đây là sai ở mọi nơi. Danh sách đồ đạc là mẫu cho biên bản nhận phòng và trả phòng.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Sửa cơ sở và phòng" ở [Cơ sở và phòng](02-rooms.md).
- Đi tới: "‹ Cơ sở và phòng" quay lại màn 2; "Quản lý chủ nhà" → [Chủ nhà](22-owners.md).

## Hiển thị

Số liệu mẫu: xem mục 4 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Dòng chú thích quyền | Cố định | Chỉ quản trị sửa cơ sở và phòng; nhân viên chỉ sửa đồ đạc |
| Cơ sở: tên, loại, chủ nhà, địa chỉ | Tài sản: cơ sở, chủ nhà | Loại: tòa nhiều phòng thuê từng phòng, hoặc nhà, villa thuê nguyên căn |
| Bảng phòng: mã, tên, loại, tầng, diện tích, giá niêm yết | Tài sản: phòng | Loại phòng: phòng trong tòa nhà, nguyên villa |
| Bảng phòng: trạng thái | Tài sản: phòng đang dùng hay ngừng dùng | Nhãn "Đang dùng" hoặc "Ngừng dùng" |
| Bảng phòng: số món đồ đạc | Tài sản: đếm đồ đạc của phòng | Dòng đang xem có nền xanh nhạt |
| Đồ đạc của phòng đang xem: tên, ghi chú, số lượng, tình trạng | Tài sản: đồ đạc của phòng | Tình trạng: "Tốt" hoặc "Có ghi chú" |

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Sửa tên, loại, chủ nhà, địa chỉ của cơ sở | Luôn được | Lưu; phát sự kiện "cơ sở được sửa" kèm số phiên bản mới | ADMIN |
| Thêm phòng | Mã phòng chưa có trong cơ sở | Tạo phòng ở trạng thái đang dùng; phát sự kiện "phòng được tạo" | ADMIN |
| Sửa phòng: tên, loại, tầng, diện tích, giá niêm yết | Luôn được | Lưu; phát sự kiện "phòng được sửa" | ADMIN |
| Ngừng dùng phòng, hoặc dùng lại | Ngừng dùng: phòng không có hợp đồng "có hiệu lực" hay "đã báo kết thúc" (Q-47) | Đổi trạng thái; phòng ngừng dùng không nhận hợp đồng mới | ADMIN |
| Chọn một phòng trong bảng | Luôn được | Khung bên phải hiện đồ đạc của phòng đó | ADMIN, STAFF |
| Thêm, sửa, bỏ đồ đạc | Luôn được | Lưu; phát sự kiện "đồ đạc của phòng được thay" | ADMIN, STAFF |
| Chép danh sách đồ đạc sang phòng khác | Có phòng đích | Thay danh sách của phòng đích bằng bản chép | ADMIN, STAFF |
| Lưu thay đổi | Có thay đổi và dữ liệu hợp lệ | Ghi mọi thay đổi trên trang | Theo quyền của từng phần |

## Quy tắc và kiểm tra

- Cơ sở thuộc đúng một chủ nhà; mọi phòng trong cơ sở thuộc cùng chủ đó (mục 7.1).
- Phòng có: mã, tên, loại, tầng, diện tích, giá thuê niêm yết, đang dùng hay ngừng (mục 7.1).
- Đồ đạc của phòng là danh sách đơn giản: tên, số lượng, tình trạng (mục 7.1).
- Villa là một đơn vị cho thuê duy nhất, cho thuê nguyên căn (mục 7.1, đã chốt).
- Không ngừng dùng được phòng hoặc cơ sở đang có hợp đồng ("có hiệu lực" hoặc "đã báo kết thúc"; nháp, "chờ xử lý cọc", đã kết thúc, đã hủy không chặn; Q-47). Tài sản biết điều đó nhờ bản sao hợp đồng từ Cho thuê (đã xây ở kế hoạch 2b); bản sao có thể chậm vài giây, nên Cho thuê cũng từ chối kích hoạt hợp đồng trên phòng đã ngừng dùng (mục 6.8).
- Chủ nhà, cơ sở, phòng và giá niêm yết là "cấu hình": chỉ quản trị sửa. Danh mục đồ đạc là việc hằng ngày: nhân viên sửa được (mục 6.6).
- Mỗi lần tạo hoặc sửa, Tài sản phát sự kiện mang toàn bộ trạng thái và số phiên bản; Cho thuê, Tài chính, Thông báo, Bảo trì cập nhật bản sao (mục 6.5).
- Mã phòng không trùng trong cùng một cơ sở. (đề xuất; ghi trên bản phác, bản thiết kế chưa nêu)
- Giá niêm yết là tiền đồng, số nguyên (mục 6.7). Sửa giá niêm yết không đổi giá của hợp đồng đang chạy; giá hợp đồng nằm ở giá thuê theo giai đoạn (mục 7.2).

## Trạng thái lỗi và trống

- Cơ sở chưa có phòng: bảng hiện lời báo trống và nút "Thêm phòng".
- Phòng chưa có đồ đạc: khung bên phải hiện lời báo trống, nút "Thêm đồ đạc" và "Chép danh sách" từ phòng khác.
- Nhập sai: mã phòng trùng, thiếu tên, diện tích hoặc giá không phải số dương thì báo ngay dưới ô nhập và không lưu.
- Ngừng dùng phòng đang có hợp đồng: Tài sản trả 409 `HAS_ACTIVE_CONTRACT` với `detail` "Phòng đang có hợp đồng, chưa ngừng dùng được"; ngừng dùng cơ sở có phòng như vậy: cùng mã, `detail` "Cơ sở còn phòng đang có hợp đồng". Tài sản không giữ tên khách hay ngày kết thúc; muốn báo "Phòng đang có hợp đồng của <khách> đến <ngày>, chưa ngừng dùng được." thì giao diện tự lấy hợp đồng của phòng từ Cho thuê. (đề xuất)
- Tài sản không trả lời: cả trang hiện lời báo chưa tải được và nút "Thử lại" (mẫu 6 ở [30-states.md](30-states.md)).
- Không đủ quyền: nhân viên thấy phần cơ sở và bảng phòng ở dạng chỉ xem; nếu vẫn gửi yêu cầu sửa thì nhận "Việc này cần quyền quản trị." (mẫu 7).

## Điểm còn mở

- Bản phác chưa vẽ biểu mẫu thêm và sửa một phòng, cũng chưa có nút đổi trạng thái "Ngừng dùng" trên từng dòng.
- Trang có một nút "Lưu thay đổi" chung trong khi hai vai trò có quyền khác nhau. Khi xây nên để đồ đạc lưu riêng. (đề xuất)
- Bản thiết kế ghi loại cơ sở là "tòa apartment, villa"; bản phác dùng lời dài hơn cho dễ hiểu. Cần thống nhất tên giá trị.
- Tình trạng đồ đạc: bản thiết kế chỉ nói "tình trạng", không liệt kê giá trị. Hai giá trị "Tốt" và "Có ghi chú" là lựa chọn của bản phác. (đề xuất)
- Số món đồ đạc của từng phòng, ngày mua và ghi chú của đồ đạc là số liệu riêng của bản phác, chưa có trong `du-lieu-mau.md`.
- Khung đồ đạc chỉ hiện 6 trên 11 món; chưa vẽ cách xem hết.
- Chép danh sách sang phòng khác là ghi đè hay nối thêm: chưa quyết. (đề xuất: hỏi lại trước khi ghi đè)
