# 6. Lịch phòng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Timeline.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Gia hạn và tăng giá](../nghiep-vu/05-gia-han-va-tang-gia.md), [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Nhìn mọi phòng trên một trục thời gian nhiều tháng: phòng nào kín đến bao giờ, phòng nào sắp trống, khoảng trống kéo dài bao lâu. Người vận hành dùng màn này để trả lời "phòng nào nhận khách được từ ngày nào" và để thấy sớm hợp đồng sắp hết hạn. Đây cũng là hình ảnh của ràng buộc chống chồng lịch: hai thanh trên một dòng không bao giờ đè nhau.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Lịch phòng" trên thanh điều hướng.
- Đi tới: bản phác chưa có liên kết ra ngoài. Khi xây, bấm một thanh mở [Chi tiết hợp đồng](16-contractdetail.md); bấm khoảng trắng mở [Tạo hợp đồng](09-contract.md) với phòng và ngày điền sẵn. (đề xuất)

## Hiển thị

Số liệu mẫu: xem mục 4 và 7 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Khoảng thời gian đang xem | Lựa chọn của người dùng: 1, 3 hoặc 6 tháng | Bản phác vẽ 6 tháng, 01/10/2026 – 31/03/2027, 182 ngày |
| Mỗi dòng: mã phòng, khách đứng tên hoặc "Trống từ ..." | Cho thuê: bản sao phòng từ Tài sản; hợp đồng | Villa là một dòng, ghi "Nguyên căn" |
| Mỗi thanh: ngày bắt đầu, ngày kết thúc, nhãn | Cho thuê: lịch chiếm chỗ (phòng, khoảng ngày, nguồn gốc) | Thanh bắt đầu trước khoảng đang xem thì cắt ở mép trái; kết thúc sau thì kéo hết mép phải |
| Màu thanh: hợp đồng dài hạn | Cho thuê: nguồn gốc là hợp đồng, còn trên 30 ngày | Xanh |
| Màu thanh: sắp kết thúc | Cho thuê: hợp đồng còn 30 ngày trở xuống và chưa gia hạn | Vàng |
| Màu thanh: đã kết thúc | Cho thuê: dòng lịch có ngày kết thúc trước hôm nay | Xám; nhãn ghi ngày trả phòng |
| Màu thanh: đặt ngắn hạn | Phần 2: nguồn gốc là booking | Xanh dương; ở phần 1 chỉ là ví dụ trên dòng Villa |
| Vạch "Hôm nay" | Ngày hiện tại theo múi giờ Việt Nam | Vạch đỏ dọc xuyên mọi dòng |

Cách đặt vị trí trên bản phác: mỗi thanh cho bằng số ngày tính từ đầu khoảng, đổi ra phần trăm chiều rộng. Vạch hôm nay ở ngày thứ 64 trên 182.

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Đổi khoảng xem: 1, 3, 6 tháng | Luôn được | Vẽ lại trục và các thanh | ADMIN, STAFF |
| Cuộn ngang | Khi màn hẹp | Bảng có chiều rộng tối thiểu 900px, cuộn trong khung | ADMIN, STAFF |
| Rê chuột lên thanh | Luôn được | Hiện phòng và nhãn đầy đủ của thanh | ADMIN, STAFF |

Màn này chỉ xem. Tạo, gia hạn, kết thúc hợp đồng làm ở màn của hợp đồng.

Nguồn dữ liệu (API đã có, kế hoạch 2b việc 11; chi tiết ở `docs/dich-vu/leasing-service.md`, mục "Tệp đính kèm của hợp đồng và lịch phòng"): `GET /v1/properties/{id}/occupancy?from=&to=` trả từng phòng đang dùng của cơ sở kèm các dòng lịch chồng khoảng xem (`from`, `to` bao gồm cả hai đầu, `to` trống là không thời hạn; kể cả phòng không có dòng nào; khoảng tối đa 24 tháng, quá thì 400 `RANGE_TOO_LONG`), mỗi dòng có `tenantName` và `status` của hợp đồng. Phòng ngừng dùng không có trong kết quả. Muốn một phòng riêng: `GET /v1/units/{id}/occupancy`.

## Quy tắc và kiểm tra

- Lịch phòng dạng dòng thời gian, xem được 1, 3, 6 tháng; dùng chung cho booking ngắn hạn ở phần 2 (mục 11b, dòng 2).
- Mỗi dòng lịch là một phòng, một khoảng ngày và nguồn gốc. Cơ sở dữ liệu cấm hai dòng cùng phòng chồng khoảng ngày (mục 7.2).
- Hợp đồng nháp chưa có dòng lịch; dòng lịch chỉ được ghi khi kích hoạt (mục 8.1). Vì vậy bản nháp của P.401 không hiện thành thanh.
- Khi chốt quyết toán, dòng lịch đóng ở ngày ra; phòng trống từ hôm sau, không chờ hoàn cọc (mục 8.5).
- Gia hạn là lùi ngày kết thúc của hợp đồng và của dòng lịch, vẫn chịu ràng buộc chống chồng (mục 8.4).
- Hợp đồng không thời hạn (ngày kết thúc để trống, mục 7.2): thanh kéo hết mép phải. (đề xuất)
- Ngày là ngày lịch theo múi giờ Việt Nam, không kèm giờ (mục 6.7).

## Trạng thái lỗi và trống

- Chưa có phòng nào: hiện lời báo trống, dẫn tới [Cơ sở và phòng](02-rooms.md).
- Phòng không có dòng lịch nào trong khoảng đang xem: dòng để trắng, cột bên trái ghi "Trống".
- Cho thuê không trả lời: cả khung lịch hiện lời báo chưa tải được và nút "Thử lại" (mẫu 6 ở [30-states.md](30-states.md)); thanh điều hướng vẫn dùng được.
- Không đủ quyền: không áp dụng, cả hai vai trò đều xem được.

## Điểm còn mở

- Bản phác chưa có bộ lọc theo cơ sở; dòng phụ ghi "mọi cơ sở".
- Thanh chưa bấm được và chưa có nút lùi, tiến theo tháng.
- Mỗi dòng trên bản phác chỉ vẽ được tối đa hai thanh; khi xây phải vẽ được số thanh bất kỳ.
- Nhóm màu "Đã kết thúc" do bản phác thêm để phân biệt với "Sắp kết thúc"; bản thiết kế không quy định màu. (đề xuất)
- Hợp đồng nháp có nên hiện thành thanh viền đứt để thấy phòng sắp có khách hay không: bản thiết kế chưa nói. (đề xuất: có, nhưng không tính là chiếm chỗ)
- Thanh đặt ngắn hạn của Villa nằm sau ngày hết hợp đồng dài hạn; đây là ví dụ cho phần 2, không phải dữ liệu của phần 1.
