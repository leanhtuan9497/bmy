# 17. Nhập hợp đồng đang chạy

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/ImportContract.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị (nhân viên không nhập được, Q-39) |
| Dịch vụ cấp dữ liệu | Cho thuê (hợp đồng, khách, chỉ số), Tài chính (bút toán mở sổ) |
| Nghiệp vụ liên quan | [Nhập hợp đồng đang chạy](../nghiep-vu/02-nhap-hop-dong-dang-chay.md) |
| Thời điểm của dữ liệu mẫu | 20/09/2026, ngày bắt đầu dùng hệ thống; đang nhập P.202 (`du-lieu-mau.md`, mục 4) |

## Mục đích

Đưa những khách đã ở sẵn vào hệ thống mà không đi qua luồng khách mới. Người vận hành nhập hợp đồng với ngày bắt đầu thật và trạng thái mở đầu: cọc đang giữ, tiền thuê đã trả đến ngày nào, số còn nợ, chỉ số điện nước ở lần đọc gần nhất. Màn này tránh việc hệ thống đòi cọc hoặc phát hành hóa đơn đầu cho người đã đóng từ lâu.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Nhập hợp đồng đang chạy" ở Danh sách hợp đồng; liên kết cuối cột phải ở Tạo hợp đồng.
- Đi tới: chính màn này cho phòng kế tiếp ("Lưu và nhập phòng kế tiếp"); Danh sách hợp đồng ("Lưu và dừng", "‹ Hợp đồng").

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Tiến độ: đã nhập mấy trên mấy phòng có khách | Cho thuê: số hợp đồng đã nhập; mẫu số do người dùng khai (xem "Điểm còn mở") | |
| Dòng nhắc: không tạo hóa đơn cọc hay hóa đơn đầu | Cố định | Mục 8.1b |
| Phòng | Tài sản: phòng đang dùng chưa có hợp đồng | |
| Khách thuê, điện thoại | Người dùng nhập; thành bản ghi khách thuê | |
| Ngày bắt đầu thật, ngày kết thúc | Người dùng nhập | Ngày bắt đầu ở quá khứ |
| Giá thuê mỗi tháng, số người ở | Người dùng nhập | Giá thành giai đoạn giá đầu tiên |
| Tạm trú | Người dùng chọn | Đã hoặc chưa đăng ký |
| Cọc đang giữ | Người dùng nhập | Thành bút toán mở sổ ở Tài chính |
| Tiền thuê đã trả đến hết ngày | Người dùng nhập | Quyết định hóa đơn kỳ đầu thu tiền thuê từ tháng nào |
| Số còn nợ | Người dùng nhập | Thành bút toán mở sổ ở Tài chính |
| Chỉ số điện, nước tại lần đọc gần nhất và ngày đọc | Người dùng nhập | Mốc đầu của kỳ đầu tiên tính trên hệ thống |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Đính kèm ảnh hợp đồng giấy và giấy tờ khách | Luôn được | Lưu tệp vào kho của Cho thuê | ADMIN, STAFF |
| Lưu và nhập phòng kế tiếp | Đủ trường; lịch không chồng | Tạo khách (`POST /v1/tenants`) rồi gọi `POST /v1/contracts/import`: hợp đồng có hiệu lực, dòng lịch, lần đọc mở đầu của mọi đồng hồ đang dùng, số dư mở đầu, con trỏ phí; phát sự kiện hợp đồng và sự kiện số dư mở đầu để Tài chính ghi bút toán mở sổ; mở biểu mẫu trống cho phòng kế tiếp | ADMIN |
| Lưu và dừng | Như trên | Như trên, rồi về Danh sách hợp đồng | ADMIN |

API chốt ở kế hoạch 2e, việc 2 (thân yêu cầu, thứ tự kiểm và mã lỗi: `docs/dich-vu/leasing-service.md`, mục "Nhập hợp đồng đang chạy"). Biểu mẫu gửi thêm những trường bản phác chưa có: nhiều giai đoạn giá (`rentPeriods`, ít nhất giá đang áp dụng, giai đoạn đầu bắt đầu đúng ngày bắt đầu), người ở cùng, ngày đăng ký tạm trú, khối "Lịch đóng tiền" điền sẵn bộ mặc định của cơ sở (Q-09), ghi đè phí, diễn giải số còn nợ, và "phí đã tính đến tháng" (`feesChargedThrough`, bỏ trống thì hệ thống tự lấy, Q-33).

## Quy tắc và kiểm tra

- Hợp đồng nhập kiểu này có ngày bắt đầu thật trong quá khứ và có hiệu lực ngay; không qua trạng thái nháp (mục 8.1b; đề xuất).
- Hệ thống không tạo yêu cầu thu cọc và không tạo hóa đơn đầu. Tài chính chỉ ghi bút toán mở sổ cho cọc đang giữ và số còn nợ (mục 8.1b).
- Hợp đồng tham gia chu kỳ hàng tháng từ kỳ kế tiếp (mục 8.1b). Chỉ số nhập ở đây là chỉ số đầu của kỳ đó.
- **Nhập trước khi chốt kỳ** (giới hạn đã biết, rà soát toàn nhánh kế hoạch 2e; chưa sửa, chờ chủ dự án): nhập sau khi kỳ hiện tại của cơ sở đã chốt thì tháng tiền thuê đầu tiên sau mốc "đã trả đến" bị thu trễ một kỳ, gộp với tháng sau. Ví dụ lịch mặc định: kỳ 9 chốt 26/09, nhập ngày 28/09 một hợp đồng đã trả đến 30/09: tiền thuê tháng 10 lên hóa đơn kỳ 10 (hạn 05/11) cùng tháng 11, thay vì hóa đơn kỳ 9 (hạn 05/10). Điện nước từ một chỉ số mở đầu cũ hơn kỳ đã chốt dồn hai tháng vào một kỳ, giá bậc thang tính trên lượng gộp nên sai. Vì vậy nên nhập trước ngày phát hành của kỳ. Màn nên cảnh báo khi kỳ tháng này của cơ sở đã chốt; cảnh báo, chặn hay chấp nhận là câu hỏi cho chủ dự án ([02](../nghiep-vu/02-nhap-hop-dong-dang-chay.md), "Điểm còn mở").
- Vẫn chịu ràng buộc cấm chồng lịch (mục 7.2).
- Chỉ số các lần đọc sau không được nhỏ hơn chỉ số này, trừ khi ghi rõ thay đồng hồ (mục 7.2).
- Tiền là số nguyên đồng (mục 6.7).
- Nhập từng hợp đồng bằng biểu mẫu là đủ cho 12 phòng; nhập hàng loạt từ tệp để người xây quyết định (mục 8.1b).
- Chưa đăng ký tạm trú thì việc "đăng ký tạm trú" xuất hiện trong danh sách cần chú ý (mục 8.6).

## Trạng thái lỗi và trống

- Đã nhập hết các phòng: thay biểu mẫu bằng dòng "Đã nhập đủ" và liên kết về Danh sách hợp đồng (đề xuất).
- Nhập sai: thiếu trường, ngày kết thúc trước ngày bắt đầu, ngày đọc sau hôm nay hoặc trước ngày bắt đầu quá 7 ngày, số âm. Báo dưới ô nhập (400 `VALIDATION_FAILED`).
- Ngày bắt đầu sau hôm nay: 400 `VALIDATION_FAILED` (hợp đồng chưa bắt đầu thì lập hợp đồng mới). Ngày kết thúc trước hôm nay: 400 `IMPORT_ALREADY_ENDED`.
- "Tiền thuê đã trả đến hết ngày" không phải ngày cuối một tháng tiền thuê theo lịch đã chọn (hay ngày liền trước ngày bắt đầu): 400 `RENT_PAID_THROUGH_NOT_MONTH_END`; thông báo nêu hai ngày hợp lệ gần nhất (Q-31) và cách xử lý tháng trả dở: chọn **cuối** tháng tiền thuê đang dở và chỉ ghi phần chưa trả của tháng đó vào số còn nợ. Ví dụ giá 6.000.000, khách trả đến 15/09: nhập 30/09 và nợ 3.000.000 (16–30/09), không nhập 31/08 kèm nợ 3.000.000 (hệ thống sẽ thu cả tháng 9 lẫn khoản nợ). Chưa trả tháng nào: nhập ngày liền trước ngày bắt đầu, không ghi tiền thuê vào nợ. Màn nên hiện gợi ý này cạnh ô "Tiền thuê đã trả đến" (sửa ví dụ của Q-31 theo phán quyết R8 của nhóm xây, chờ chủ dự án xác nhận).
- Có số còn nợ mà không có diễn giải: 400 `OPENING_DEBT_DESCRIPTION_REQUIRED`.
- Phòng có đồng hồ mà thiếu chỉ số của một đồng hồ: 400 `OPENING_READING_REQUIRED`, thông báo nêu tên đồng hồ.
- Thêm ở kế hoạch 2e, việc 3 (mặc định của nhóm xây, chờ chủ dự án duyệt): "Tiền thuê đã trả đến" sau ngày kết thúc: 400 `RENT_PAID_THROUGH_AFTER_END` (bằng đúng ngày kết thúc thì được); khách không có điện thoại lẫn email: 409 `CONTRACT_INCOMPLETE`; ngày đọc chỉ số mở đầu sau ngày đọc của kỳ đang mở mà hợp đồng phải đọc: 400 `OPENING_READING_AFTER_PERIOD`, thông báo nêu ngày đọc của kỳ; "phí đã tính đến tháng" trước giá trị hệ thống tự lấy: 400 `FEES_CHARGED_THROUGH_TOO_EARLY` (không thu lùi phí; ô này chỉ cho chọn từ giá trị tự lấy đến tháng hiện tại). Sửa chỉ số mở đầu sau khi nhập: chỉ quản trị, phải đủ mọi đồng hồ; ngày đọc cũng không sau lần đọc kỳ đầu tiên của hợp đồng (kế hoạch 2e, việc 4).
- Thêm ở kế hoạch 2e, việc 4 (mặc định của nhóm xây, chờ chủ dự án duyệt): sửa số dư mở đầu (`PUT /v1/contracts/{id}/opening-balance`, gửi `version` của số dư) và hủy hợp đồng nhập (`POST /v1/contracts/{id}/import/cancel`, gửi `version` của hợp đồng) mở từ Chi tiết hợp đồng ([16](16-contractdetail.md)); sau khi hủy, phòng nhập lại được ngay trên màn này. Hủy bị chặn khi còn khoản phát sinh của hợp đồng (409 `IMPORT_HAS_CHARGES`, phán quyết R10).
- Phòng đã có hợp đồng chồng ngày: 409 `OCCUPANCY_OVERLAP`, giữ dữ liệu đã nhập. Phòng còn hợp đồng đã hết hạn chưa xử lý: 409 `UNIT_HAS_EXPIRED_CONTRACT`. Phòng đã ngừng dùng: 409 `UNIT_INACTIVE`.
- Dịch vụ không trả lời: giữ dữ liệu đã nhập, cho thử lại. Lưu lại hai lần không được tạo hai hợp đồng.
- Không đủ quyền (nhân viên): 403 `FORBIDDEN`; ẩn nút nhập với nhân viên.

## Điểm còn mở

- **Đã chốt (Q-33, Q-39):** chỉ quản trị được nhập; API trả 403 cho nhân viên (kế hoạch 2e, việc 2).
- **Đã chốt (Q-32):** số còn nợ lớn hơn 0 thành một hóa đơn "nợ mở sổ" ở Tài chính (chi tiết ở kế hoạch 3).
- **Đã chốt (Q-31):** "tiền thuê đã trả đến hết ngày" phải là ngày cuối một tháng tiền thuê theo lịch của hợp đồng; API từ chối ngày khác (xem "Trạng thái lỗi").
- Mẫu số của tiến độ ("10 phòng có khách") lấy từ đâu: hệ thống chưa biết phòng nào có khách trước khi nhập (đề xuất: bỏ mẫu số, chỉ ghi số đã nhập và số phòng chưa có hợp đồng).
- Màn phác thiếu các trường của khách theo mục 7.2 (email, số giấy tờ, ngày sinh, quốc tịch), người ở cùng, ngày đăng ký tạm trú và phần ghi đè phí. Có thể bổ sung sau ở Khách thuê và Chi tiết hợp đồng (đề xuất).
- Nhãn "Chỉ số ... tại lần đọc gần nhất" và ô "Ngày đọc" là sửa của đợt này; bản thiết kế viết "chỉ số điện nước hiện tại". Hai cách khác nhau khi ngày nhập không trùng ngày đọc của chu kỳ.
- Sửa một hợp đồng đã nhập sai (sai cọc, sai nợ) chưa có luồng; liên quan [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md).
- **Câu hỏi cho chủ dự án:** nhập sau khi kỳ hiện tại đã chốt (mục "Quy tắc và kiểm tra", "Nhập trước khi chốt kỳ"): (a) chỉ cảnh báo trên màn này, (b) chặn nhập cho tới khi mở kỳ sau, hay (c) chấp nhận như hiện nay (tháng đầu thu trễ một kỳ). Hệ thống hiện làm (c), không cảnh báo.
