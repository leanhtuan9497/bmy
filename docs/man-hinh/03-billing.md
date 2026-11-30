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
| Sửa chỉ số và tính lại | Hóa đơn còn nháp; đã phát hành thì chỉ quản trị, kèm lý do (Q-30, Q-39) | Cho thuê tính lại hợp đồng đó, số lần tính tăng một (không đổi gì thì không tăng); Tài chính thay hóa đơn nháp cũ (8.2) | ADMIN, STAFF |
| Phát hành N hóa đơn sẵn sàng | Kỳ đã chốt; có ít nhất một hóa đơn "Sẵn sàng" | Phát hành hàng loạt các hóa đơn sẵn sàng, sinh bút toán, phát sự kiện "hóa đơn đã phát hành" để Thông báo gửi khách | ADMIN, STAFF |
| Mở một dòng | Luôn được | Mở Chi tiết hóa đơn | ADMIN, STAFF |

Chốt kỳ (bước 2) không vẽ nút trên bản phác này vì màn chụp sau khi đã chốt. API đã có (kế hoạch 2c, việc 8; `docs/dich-vu/leasing-service.md`, mục "Chốt kỳ"): `POST /api/leasing/v1/periods/{id}/close` với `version` của kỳ đang xem, ADMIN và STAFF. Kết quả có ngay danh sách bản tính đã tạo (phòng, khách, ngày phát hành, hạn đóng, tổng) và các hợp đồng không có bản tính kèm lý do (`EXPIRED_UNHANDLED`: đã qua ngày kết thúc chưa xử lý; `NOTHING_TO_CHARGE`: không có khoản nào), đủ để màn hiện "đã tính N hợp đồng" trước khi hóa đơn nháp của Tài chính về.

Tóm tắt kỳ (kế hoạch 2c, việc 11; `docs/dich-vu/leasing-service.md`, mục "Tóm tắt kỳ"): `GET /api/leasing/v1/periods/{id}/summary` cấp số cho các phần sau của màn, chỉ đọc, ADMIN và STAFF.
- Dòng "Đối chiếu": vế "đã tính" là `receivables.count`; vế hóa đơn nháp là của Tài chính. `receivables.issued` cho số "đã phát hành", `receivables.needsRecalc` cho nhãn "cần tính lại" trên dòng đối chiếu.
- Các cột của bảng (tiền thuê, điện, nước, phí dịch vụ, phát sinh) và dòng tổng: `byType` (`RENT`, `ELECTRICITY`, `WATER`, `FIXED_FEE` cộng `PER_HEAD_FEE`, `ONE_OFF`) và `receivables.totalVnd`. Số từng phòng vẫn lấy từ `GET /v1/periods/{id}/receivables` và hóa đơn nháp của Tài chính.
- Bước 1 "đọc đồng hồ" và cảnh báo bất thường: `readingProgress` (`entered` trên `required`, `anomaliesUnconfirmed`). Kỳ đã chốt: tính từ các lần đọc đã lưu.
- `skipped` luôn rỗng ở API này: danh sách hợp đồng không có bản tính chỉ có trong phản hồi của lần chốt, nên màn tải lại sau đó không còn thấy nó. Dòng "không có hóa đơn kỳ" lấy từ chỗ khác (hợp đồng đã báo kết thúc).

Tính lại (kế hoạch 2c, việc 10; `docs/dich-vu/leasing-service.md`, mục "Tính lại"): `GET /api/leasing/v1/periods/{id}/receivables` trả các bản tính của kỳ kèm `calcNo`, `issued`, `needsRecalc` (nên hiện nhãn "cần tính lại"), `voided`; `POST /api/leasing/v1/receivables/{id}/recalculate` `{reason}` tính lại một bản (đã phát hành: chỉ ADMIN, bắt buộc lý do; STAFF 403). Sửa chỉ số (`PUT /v1/periods/{id}/readings/{meterId}`) hay sửa, xóa khoản phát sinh của kỳ đã chốt tự tính lại bản tính của hợp đồng đó; sửa chỉ số kỳ N đánh dấu "cần tính lại" bản tính kỳ sau của phòng đó.

## Quy tắc và kiểm tra

- Không cho chốt kỳ khi còn phòng đang có hợp đồng mà thiếu chỉ số bắt buộc (8.2 bước 2). Cụ thể (Q-22, Q-55, Q-19): đồng hồ phải đọc chưa có chỉ số của kỳ; chỉ số chưa có mốc trước vì hợp đồng thiếu lần đọc nhận phòng; chỉ số bất thường chưa xác nhận. Kỳ liền trước của cơ sở phải đã chốt (Q-10). Chốt sớm hay muộn so với ngày đọc đều được.
- Chốt kỳ tính bản tính của mọi hợp đồng đang hiệu lực trong cùng một lần bấm (Q-05); hợp đồng không có khoản nào không có bản tính và không được đếm (Q-51). Số bản tính đi kèm sự kiện kỳ đã chốt, là vế "đã tính" của dòng "Đối chiếu".
- Có bước xem lại trước khi gửi; hóa đơn nháp chưa sinh bút toán và có thể bị thay thế (8.2 bước 4, 7.4).
- Mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực (8.2).
- Một hóa đơn tháng gồm tiền thuê theo lịch đóng tiền của hợp đồng (trả trước thì là tháng sắp ở, trả sau thì là tháng vừa ở) cộng điện, nước và các phí của kỳ đọc đồng hồ vừa chốt (8.2, 7.2b). Trả trước hay trả sau là một cài đặt theo hợp đồng, đã chốt; mặc định trả trước là đề xuất. Màn phác vẽ trường hợp mọi hợp đồng trả trước: tiêu đề phụ ghi "Tiền thuê tháng 12 (trả trước)".
- Kỳ đọc đồng hồ theo cơ sở; lịch đóng tiền theo hợp đồng. Mọi hợp đồng, kể cả hợp đồng có lịch riêng, được tính ngay lúc chốt kỳ; hóa đơn của hợp đồng có lịch riêng nằm ở dạng nháp đến đúng ngày phát hành của nó mới gửi khách. Nút phát hành hàng loạt chỉ phát hành các nháp đã tới ngày phát hành (7.2b; Q-05, chủ dự án duyệt 2026-11-29).
- Hạn đóng của từng hóa đơn do Cho thuê tính từ lịch đóng tiền của hợp đồng và gửi sang Tài chính (7.2b).
- Tháng không trọn: tiền thuê và phí cố định nhân số ngày ở chia số ngày của tháng; khoản theo đồng hồ tính đúng lượng dùng, ngưỡng bậc thang không chia theo ngày (8.2).
- Điện bậc thang: lượng dùng chia vào các bậc, mỗi bậc một đơn giá; kết quả làm tròn đến đồng (7.3, 6.7).
- Khoản phát sinh nhập tay vào kỳ; sự cố do lỗi của khách sinh một khoản phát sinh (7.3, 11b phần 1b).
- Số hợp đồng đã tính phải bằng số hóa đơn nháp; lệch thì tạo việc cần chú ý (6.5).
- Hợp đồng đã báo trả phòng (Q-23, kế hoạch 2d việc 2): kỳ bỏ qua hợp đồng, không có hóa đơn kỳ, khi tiền thuê đã tính đến ngày ra hoặc ngày ra trước ngày phát hành của hóa đơn kỳ đó; mọi khoản còn lại dồn vào quyết toán (8.5). Ví dụ P.201 ra 30/11 (`du-lieu-mau.md` mục 5): phòng vẫn phải có chỉ số 25/11, nhưng không có hóa đơn kỳ 11. Ngược lại hóa đơn kỳ lập bình thường, tiền thuê và phí không vượt ngày ra (P.201 nếu ra 10/12: 01/12–10/12 = 1.935.484). Phản hồi chốt kỳ nêu hợp đồng bị bỏ qua trong `skipped[]` với lý do `MOVE_OUT_SETTLEMENT`; dòng phòng đó nên hiện "tính ở quyết toán" (cách hiển thị là đề xuất). Hủy báo trả rồi thì kỳ kế tiếp thu bù (Q-27).

## Trạng thái lỗi và trống

- Kỳ chưa chốt: bảng hóa đơn trống, hiện bước 1 và 2 cùng số phòng còn thiếu chỉ số; nút phát hành khóa (đề xuất).
- Bấm chốt mà chưa đủ điều kiện: 409 `PERIOD_NOT_READY`; `detail` nêu tối đa 10 mã phòng, `errors[]` liệt kê đủ từng phòng và lý do (thiếu chỉ số điện hay nước, chỉ số của kỳ là của khách trước khi phòng đổi khách trong kỳ, thiếu lần đọc nhận phòng, bất thường chưa xác nhận); màn nên hiện danh sách này và dẫn về Đọc đồng hồ. Kỳ trước chưa chốt: 409 `PREVIOUS_PERIOD_OPEN`. Kỳ đã có người chốt: 409 `PERIOD_CLOSED`; kỳ vừa đổi so với bản đang xem: 409 `CONCURRENT_UPDATE` (nạp lại kỳ). Không chốt được thì không có gì được ghi.
- Đối chiếu lệch: dòng "Đối chiếu" chuyển màu cảnh báo, ghi số hợp đồng và số hóa đơn; nút phát hành khóa cho đến khi khớp (đề xuất).
- Tài chính chưa tạo xong hóa đơn nháp (sự kiện đang trên đường): hiện "đang tạo hóa đơn nháp", tự nạp lại (đề xuất).
- Dịch vụ không trả lời: báo lỗi chung, giữ nguyên dữ liệu đang xem. Mẫu chung ở màn 30 (`States`).
- Không đủ quyền: không áp dụng; cả hai vai trò đều dùng màn này.

## Điểm còn mở

- Phát hành 9 trên 10 hóa đơn, còn 1 hóa đơn "Cần kiểm tra": bản thiết kế chỉ nói "phát hành hàng loạt", chưa nói có được phát hành từng phần không. Bản phác cho phép.
- Ai xóa nhãn "Cần kiểm tra" và bằng thao tác nào (xác nhận chỉ số đúng) chưa có trên bản phác. Trong dữ liệu mẫu, kết quả kiểm tra là chỉ số đúng.
- Villa không có điện, nước trên hóa đơn; bảng của Villa chỉ còn cột tiền thuê. Chưa vẽ.
- Dòng phòng "không có hóa đơn kỳ" trỏ sang Quyết toán trả phòng (đề xuất); việc giao chỉ nói "mỗi dòng phòng là liên kết tới chi tiết hóa đơn". API đã cho biết dòng nào: `skipped[]` của `POST /v1/periods/{id}/close` với lý do `MOVE_OUT_SETTLEMENT` (chỉ có trong phản hồi chốt, chưa lưu; `GET /v1/periods/{id}/summary` trả `skipped` rỗng).
- Màn chốt kỳ mới vẽ cho trường hợp mọi hợp đồng dùng lịch đóng tiền mặc định: một ngày phát hành, một hạn đóng, một nút phát hành hàng loạt. Chưa vẽ hóa đơn của hợp đồng có lịch riêng (7.2b, Q-05): mỗi dòng có ngày phát hành và hạn đóng riêng, nháp chưa tới ngày phát hành thì hiện "chờ đến ngày phát hành" và có nút phát hành sớm từng cái, và tiêu đề phụ của cột tiền thuê không còn đúng cho hợp đồng trả sau.
- Dòng "Đối chiếu" so số bản tính trong sự kiện chốt kỳ với số hóa đơn nháp của kỳ; vì mọi hợp đồng được tính lúc chốt nên hai số so được ngay (Q-05).
- Cách làm tròn khi chia theo ngày là đề xuất (`du-lieu-mau.md` mục 2).
