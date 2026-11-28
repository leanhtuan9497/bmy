# 3. Chốt kỳ và hóa đơn

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Billing.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (kỳ, chỉ số, các khoản đã tính), Tài chính (hóa đơn nháp) |
| Nghiệp vụ liên quan | [Chu kỳ hằng tháng](../nghiep-vu/03-chu-ky-hang-thang.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md) |
| Thời điểm của dữ liệu mẫu | 26/11/2026 08:30 (kỳ 11 đã chốt, chưa phát hành; xem `du-lieu-mau.md` mục 1 và 5) |

## Mục đích

Người vận hành đến đây mỗi tháng một lần cho mỗi cơ sở để đi hết bốn bước của kỳ: đọc đồng hồ, chốt kỳ, xem lại hóa đơn nháp, phát hành. Màn này là chỗ dừng lại trước khi hóa đơn đến tay khách. Nó giúp bắt hai loại sai: chỉ số bất thường, và số hóa đơn nháp lệch với số hợp đồng đã tính.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Chốt kỳ và hóa đơn" trên thanh điều hướng; việc "kỳ chưa chốt" và "hóa đơn chờ phát hành" trong danh sách cần chú ý ở Tổng quan; liên kết quay lại ở Chi tiết hóa đơn.
- Đi tới: Chi tiết hóa đơn (`InvoiceDetail.dc.html`) khi bấm mã phòng của một dòng; Quyết toán trả phòng (`Settlement.dc.html`) khi bấm dòng của phòng không có hóa đơn kỳ; kỳ trước qua nút "Kỳ trước".

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Tên kỳ, thời điểm chốt, ngày phát hành, hạn đóng | Cho thuê: kỳ tính tiền (7.2), ngày đọc đồng hồ của cơ sở (8.2) và lịch đóng tiền của hợp đồng (7.2b) | Màn phác hiện một ngày phát hành và một hạn đóng cho cả kỳ, đúng khi mọi hợp đồng dùng lịch mặc định |
| Bộ chọn cơ sở | Tài chính và Cho thuê giữ bản sao cơ sở từ Tài sản (6.5) | Mỗi cơ sở một kỳ mỗi tháng |
| Bốn bước của kỳ và trạng thái từng bước | Cho thuê: số phòng đã có chỉ số, trạng thái kỳ; Tài chính: số hóa đơn nháp, số đã phát hành | Bước đang làm có `aria-current="step"` |
| Cảnh báo chỉ số bất thường | Cho thuê: so lượng dùng với kỳ trước (11b mục 4) | Hiện lại ở đây dù đã cảnh báo lúc nhập |
| Dòng "Đối chiếu" | Cho thuê phát kèm số hợp đồng đã tính; Tài chính đếm hóa đơn nháp (6.5, "Phát hiện lệch") | Khớp thì nền xanh; lệch thì là việc cần chú ý |
| Bảng hóa đơn nháp: phòng, khách, tiền thuê, điện, nước, phí dịch vụ, phát sinh, tổng, trạng thái | Tài chính: hóa đơn và dòng hóa đơn (7.4). Số lượng (kWh, m³) nằm trên dòng hóa đơn | Tiêu đề phụ nói rõ mỗi cột thuộc tháng nào |
| Chú thích dưới số tiền | Dòng hóa đơn: diễn giải | Dùng cho phí chia theo ngày và khoản phát sinh |
| Dòng phòng có chỉ số nhưng không có hóa đơn kỳ | Cho thuê: hợp đồng đã báo kết thúc | Không có số tiền, không vào tổng |
| Dòng tổng | Cộng các hóa đơn nháp của kỳ | Chỉ đếm hóa đơn, không đếm dòng "không có hóa đơn kỳ" |

Số liệu mẫu: `du-lieu-mau.md` mục 5. Trên màn phác, tiền điện và tiền nước được tính bằng hàm từ số kWh và m³ theo bảng giá mục 3, không gõ tay.

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn cơ sở | Luôn được | Nạp kỳ hiện tại của cơ sở đó | ADMIN, STAFF |
| Kỳ trước | Có kỳ trước | Mở kỳ trước, chỉ xem | ADMIN, STAFF |
| Xem ảnh đồng hồ | Dòng có cảnh báo | Mở ảnh của lần đọc | ADMIN, STAFF |
| Sửa chỉ số và tính lại | Hóa đơn còn nháp | Cho thuê tính lại hợp đồng đó, số lần tính tăng một; Tài chính thay hóa đơn nháp cũ (8.2) | ADMIN, STAFF |
| Phát hành N hóa đơn sẵn sàng | Kỳ đã chốt; có ít nhất một hóa đơn "Sẵn sàng" | Phát hành hàng loạt các hóa đơn sẵn sàng, sinh bút toán, phát sự kiện "hóa đơn đã phát hành" để Thông báo gửi khách | ADMIN, STAFF |
| Mở một dòng | Luôn được | Mở Chi tiết hóa đơn | ADMIN, STAFF |

Chốt kỳ (bước 2) không vẽ nút trên bản phác này vì màn chụp sau khi đã chốt.

## Quy tắc và kiểm tra

- Không cho chốt kỳ khi còn phòng đang có hợp đồng mà thiếu chỉ số bắt buộc (8.2 bước 2).
- Có bước xem lại trước khi gửi; hóa đơn nháp chưa sinh bút toán và có thể bị thay thế (8.2 bước 4, 7.4).
- Mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực (8.2).
- Một hóa đơn tháng gồm tiền thuê theo lịch đóng tiền của hợp đồng (trả trước thì là tháng sắp ở, trả sau thì là tháng vừa ở) cộng điện, nước và các phí của kỳ đọc đồng hồ vừa chốt (8.2, 7.2b). Trả trước hay trả sau là một cài đặt theo hợp đồng, đã chốt; mặc định trả trước là đề xuất. Màn phác vẽ trường hợp mọi hợp đồng trả trước: tiêu đề phụ ghi "Tiền thuê tháng 12 (trả trước)".
- Kỳ đọc đồng hồ theo cơ sở; lịch đóng tiền theo hợp đồng. Hợp đồng có lịch riêng được lập và phát hành hóa đơn lẻ vào ngày phát hành của nó, lấy điện, nước, phí của kỳ đọc gần nhất đã chốt mà chưa lên hóa đơn nào; màn chốt kỳ hiện các hóa đơn theo ngày phát hành (7.2b).
- Hạn đóng của từng hóa đơn do Cho thuê tính từ lịch đóng tiền của hợp đồng và gửi sang Tài chính (7.2b).
- Tháng không trọn: tiền thuê và phí cố định nhân số ngày ở chia số ngày của tháng; khoản theo đồng hồ tính đúng lượng dùng, ngưỡng bậc thang không chia theo ngày (8.2).
- Điện bậc thang: lượng dùng chia vào các bậc, mỗi bậc một đơn giá; kết quả làm tròn đến đồng (7.3, 6.7).
- Khoản phát sinh nhập tay vào kỳ; sự cố do lỗi của khách sinh một khoản phát sinh (7.3, 11b phần 1b).
- Số hợp đồng đã tính phải bằng số hóa đơn nháp; lệch thì tạo việc cần chú ý (6.5).
- Hợp đồng đã báo trả phòng tính ở quyết toán, không có hóa đơn kỳ (8.5; cách hiển thị là của `du-lieu-mau.md` mục 5).

## Trạng thái lỗi và trống

- Kỳ chưa chốt: bảng hóa đơn trống, hiện bước 1 và 2 cùng số phòng còn thiếu chỉ số; nút phát hành khóa (đề xuất).
- Đối chiếu lệch: dòng "Đối chiếu" chuyển màu cảnh báo, ghi số hợp đồng và số hóa đơn; nút phát hành khóa cho đến khi khớp (đề xuất).
- Tài chính chưa tạo xong hóa đơn nháp (sự kiện đang trên đường): hiện "đang tạo hóa đơn nháp", tự nạp lại (đề xuất).
- Dịch vụ không trả lời: báo lỗi chung, giữ nguyên dữ liệu đang xem. Mẫu chung ở màn 30 (`States`).
- Không đủ quyền: không áp dụng; cả hai vai trò đều dùng màn này.

## Điểm còn mở

- Phát hành 9 trên 10 hóa đơn, còn 1 hóa đơn "Cần kiểm tra": bản thiết kế chỉ nói "phát hành hàng loạt", chưa nói có được phát hành từng phần không. Bản phác cho phép.
- Ai xóa nhãn "Cần kiểm tra" và bằng thao tác nào (xác nhận chỉ số đúng) chưa có trên bản phác. Trong dữ liệu mẫu, kết quả kiểm tra là chỉ số đúng.
- Villa không có điện, nước trên hóa đơn; bảng của Villa chỉ còn cột tiền thuê. Chưa vẽ.
- Dòng phòng "không có hóa đơn kỳ" trỏ sang Quyết toán trả phòng (đề xuất); việc giao chỉ nói "mỗi dòng phòng là liên kết tới chi tiết hóa đơn".
- Màn chốt kỳ mới vẽ cho trường hợp mọi hợp đồng dùng lịch đóng tiền mặc định: một ngày phát hành, một hạn đóng, một nút phát hành hàng loạt. Chưa vẽ danh sách hóa đơn lẻ của hợp đồng có lịch riêng (7.2b): các hóa đơn xếp theo ngày phát hành, mỗi dòng có ngày phát hành và hạn đóng riêng, hóa đơn chưa đến ngày thì hiện ở dạng "sắp lập", và tiêu đề phụ của cột tiền thuê không còn đúng cho hợp đồng trả sau.
- Dòng "Đối chiếu" so số hợp đồng đã tính với số hóa đơn nháp của cả kỳ. Khi có hóa đơn lẻ được lập sau ngày chốt, hai số này so vào lúc nào thì chưa quyết; xem [Chu kỳ hằng tháng](../nghiep-vu/03-chu-ky-hang-thang.md) điểm còn mở 14.
- Cách làm tròn khi chia theo ngày là đề xuất (`du-lieu-mau.md` mục 2).
