# 15. Danh sách hợp đồng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Contracts.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (hợp đồng, giá thuê), Tài chính (cọc đang giữ) |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Gia hạn và tăng giá](../nghiep-vu/05-gia-han-va-tang-gia.md), [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 (`du-lieu-mau.md`, mục 4) |

## Mục đích

Người vận hành đến đây để xem mọi hợp đồng của mọi cơ sở và biết hợp đồng nào cần làm gì tiếp. Màn này đưa hợp đồng sắp hết hạn và hợp đồng chờ xử lý cọc lên đầu, để không quên gia hạn và không quên hoàn cọc.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Hợp đồng" trên thanh điều hướng; thẻ "Hợp đồng" ở màn Khách thuê; liên kết "‹ Hợp đồng" ở Chi tiết hợp đồng và Nhập hợp đồng đang chạy.
- Đi tới: Chi tiết hợp đồng (`ContractDetail`, thao tác "Xem" và "Gia hạn"); Quyết toán trả phòng (`Settlement`, thao tác "Hoàn cọc"); Tạo hợp đồng (`Contract`); Nhập hợp đồng đang chạy (`ImportContract`); Khách thuê (`Tenants`, thẻ bên cạnh).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Dòng tóm tắt: số hợp đồng đang hiệu lực, sắp hết hạn, chờ xử lý cọc | Cho thuê: hợp đồng theo trạng thái (mục 7.2) | "Sắp hết hạn" là còn 30 ngày trở xuống (mục 8.4) |
| Thẻ lọc "Đang chạy", "Nháp", "Đã kết thúc" kèm số đếm | Cho thuê: trạng thái hợp đồng | "Đang chạy" gồm có hiệu lực, đã báo kết thúc và chờ xử lý cọc (đề xuất) |
| Phòng · khách đứng tên | Cho thuê: hợp đồng, khách thuê | Tên phòng là bản sao từ Tài sản |
| Thời hạn | Cho thuê: ngày bắt đầu, ngày kết thúc | Hợp đồng không thời hạn: chưa vẽ |
| Giá thuê | Cho thuê: giá thuê theo giai đoạn, giai đoạn đang áp dụng | |
| Cọc đang giữ | Tài chính: cọc theo hợp đồng (mục 7.4) | Cần Tài chính cấp số, hoặc Cho thuê giữ bản sao; xem "Điểm còn mở" |
| Trạng thái | Cho thuê | Màn phác có ba nhãn: "Đang hiệu lực", "Hết hạn sau N ngày", "Chờ xử lý cọc" |
| Thao tác theo dòng | Suy từ trạng thái | Xem / Gia hạn / Hoàn cọc |

Dòng cần xử lý (sắp hết hạn, chờ xử lý cọc) có nền vàng nhạt và xếp trên cùng.

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Đổi thẻ lọc trạng thái | Luôn được | Lọc lại danh sách | ADMIN, STAFF |
| Chuyển sang thẻ "Khách thuê" | Luôn được | Mở màn Khách thuê | ADMIN, STAFF |
| Xem | Mọi hợp đồng | Mở Chi tiết hợp đồng | ADMIN, STAFF |
| Gia hạn | Hợp đồng có hiệu lực, sắp hết hạn | Mở Chi tiết hợp đồng, khối gia hạn | ADMIN, STAFF |
| Hoàn cọc | Hợp đồng chờ xử lý cọc | Mở Quyết toán trả phòng ở bước xử lý cọc | ADMIN, STAFF |
| Tạo hợp đồng | Luôn được | Mở Tạo hợp đồng | ADMIN, STAFF |
| Nhập hợp đồng đang chạy | Luôn được | Mở Nhập hợp đồng đang chạy | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Trạng thái hợp đồng đi theo thứ tự: nháp → có hiệu lực → đã báo kết thúc → chờ xử lý cọc → đã kết thúc; hoặc hủy khi còn nháp (mục 7.2).
- Hợp đồng còn 30 ngày là hết hạn thì được đánh dấu và có trong danh sách cần chú ý (mục 8.4, 8.6).
- Hợp đồng chờ xử lý cọc: phòng đã trống từ hôm sau ngày ra, không chờ hoàn cọc (mục 8.5). Dòng này vẫn nằm ở "Đang chạy" cho đến khi cọc xử lý xong.
- Cọc mặc định bằng một tháng tiền thuê, sửa được trên từng hợp đồng (mục 7.2), nên cột cọc không phải lúc nào cũng bằng cột giá thuê.
- Màn này chỉ đọc; mọi thay đổi làm ở màn đích.

## Trạng thái API (kế hoạch 2b, việc 7)

Đã có phía Cho thuê: `GET /v1/contracts?propertyId=&status=&q=&page=&size=` (ADMIN, STAFF; `docs/dich-vu/leasing-service.md`, mục "Hợp đồng nháp"). Mỗi dòng: phòng (mã, tên từ bản sao), khách đứng tên, trạng thái, ngày bắt đầu, ngày kết thúc (null là không thời hạn), giá thuê đang áp dụng (giá đầu nếu chưa bắt đầu), cọc theo hợp đồng (số đã thỏa thuận, chưa phải "cọc đang giữ" của Tài chính), `version`. Lọc theo một trạng thái (bỏ trống: mọi trạng thái, kể cả `CANCELLED`) và theo cơ sở; `q` tìm theo tên hoặc điện thoại của khách, không dấu. Xếp ngày bắt đầu mới trước. Mỗi hợp đồng có một lịch đóng tiền riêng (kiểu lịch, ngày đóng, trả trước hoặc trả sau, ngày phát hành; bốn tổ hợp, Q-01, Q-02); danh sách chưa trả lịch, xem ở Chi tiết hợp đồng. Chưa có: thẻ "Đang chạy" gộp nhiều trạng thái (gọi lần lượt từng trạng thái, hoặc chờ bộ lọc nhiều trạng thái), số đếm theo thẻ, "sắp hết hạn", "cọc đang giữ"; hiện mới tạo được nháp nên mọi hợp đồng là `DRAFT` hoặc `CANCELLED`.

## Trạng thái lỗi và trống

- Chưa có hợp đồng nào: dòng chữ "Chưa có hợp đồng" kèm hai nút Tạo hợp đồng và Nhập hợp đồng đang chạy (đề xuất).
- Thẻ lọc không có kết quả: "Không có hợp đồng nào ở trạng thái này" (đề xuất).
- Dịch vụ Cho thuê không trả lời: báo lỗi chung và nút thử lại. Tài chính không trả lời: vẫn hiện danh sách, cột cọc ghi "không tải được" (đề xuất).
- Không đủ quyền: không áp dụng ở phần 1, cả hai vai trò đều xem được.
- Mẫu chung của các trạng thái này ở màn 30 (`States`).

## Điểm còn mở

- Bản thiết kế không nói "Đang chạy" gồm những trạng thái nào. Màn phác gộp cả "chờ xử lý cọc" (đề xuất).
- Chưa có nhãn riêng cho trạng thái "đã báo kết thúc" trong dữ liệu mẫu; cần một nhãn và thao tác (ví dụ "Lập biên bản trả phòng") (đề xuất).
- Thẻ "Nháp" và "Đã kết thúc" chưa vẽ nội dung; chưa có chỗ cho hợp đồng đã hủy.
- Chưa có ô tìm kiếm và lọc theo cơ sở trên màn phác. Với 13 hợp đồng thì chưa cần; khi số cơ sở tăng sẽ cần (đề xuất). API đã nhận `q` (tên, điện thoại khách) và `propertyId`.
- Cột "Cọc đang giữ" lấy từ Tài chính trong khi danh sách lấy từ Cho thuê. Các dịch vụ không gọi nhau (mục 6.5), nên giao diện gọi hai dịch vụ, hoặc Cho thuê giữ bản sao số cọc. Người xây quyết định.
- Cách hiện hợp đồng không thời hạn (ngày kết thúc để trống, mục 7.2) chưa vẽ.
