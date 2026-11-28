# 17. Nhập hợp đồng đang chạy

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/ImportContract.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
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
| Lưu và nhập phòng kế tiếp | Đủ trường; lịch không chồng | Tạo khách và hợp đồng có hiệu lực, ghi dòng lịch, ghi hai lần đọc đồng hồ mở đầu; phát sự kiện để Tài chính ghi bút toán mở sổ; mở biểu mẫu trống cho phòng kế tiếp | ADMIN, STAFF (xem "Điểm còn mở") |
| Lưu và dừng | Như trên | Như trên, rồi về Danh sách hợp đồng | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Hợp đồng nhập kiểu này có ngày bắt đầu thật trong quá khứ và có hiệu lực ngay; không qua trạng thái nháp (mục 8.1b; đề xuất).
- Hệ thống không tạo yêu cầu thu cọc và không tạo hóa đơn đầu. Tài chính chỉ ghi bút toán mở sổ cho cọc đang giữ và số còn nợ (mục 8.1b).
- Hợp đồng tham gia chu kỳ hàng tháng từ kỳ kế tiếp (mục 8.1b). Chỉ số nhập ở đây là chỉ số đầu của kỳ đó.
- Vẫn chịu ràng buộc cấm chồng lịch (mục 7.2).
- Chỉ số các lần đọc sau không được nhỏ hơn chỉ số này, trừ khi ghi rõ thay đồng hồ (mục 7.2).
- Tiền là số nguyên đồng (mục 6.7).
- Nhập từng hợp đồng bằng biểu mẫu là đủ cho 12 phòng; nhập hàng loạt từ tệp để người xây quyết định (mục 8.1b).
- Chưa đăng ký tạm trú thì việc "đăng ký tạm trú" xuất hiện trong danh sách cần chú ý (mục 8.6).

## Trạng thái lỗi và trống

- Đã nhập hết các phòng: thay biểu mẫu bằng dòng "Đã nhập đủ" và liên kết về Danh sách hợp đồng (đề xuất).
- Nhập sai: thiếu trường, ngày kết thúc trước ngày bắt đầu, "đã trả đến hết ngày" trước ngày bắt đầu, ngày đọc sau hôm nay, số âm. Báo dưới ô nhập.
- Phòng đã có hợp đồng chồng ngày: báo lỗi rõ ràng, giữ dữ liệu đã nhập.
- Dịch vụ không trả lời: giữ dữ liệu đã nhập, cho thử lại. Lưu lại hai lần không được tạo hai hợp đồng.
- Không đủ quyền: xem "Điểm còn mở".

## Điểm còn mở

- Ai được nhập: bút toán mở sổ đụng tới sổ cái. Mục 6.6 chỉ cấm nhân viên ghi đảo sổ và sửa cấu hình, không nói về mở sổ (đề xuất: chỉ ADMIN, vì đây là việc làm một lần).
- Số còn nợ nhập ở đây chưa có hóa đơn đi kèm. Bản thiết kế chỉ nói "ghi bút toán mở sổ"; chưa rõ khách trả khoản nợ này thì khớp vào đâu, và nó hiện trong công nợ theo tuổi nợ thế nào (đề xuất: tạo một hóa đơn "số dư đầu kỳ" để dùng lại luồng thu tiền).
- "Tiền thuê đã trả đến hết ngày" không rơi vào cuối tháng thì hóa đơn kỳ đầu tính tiền thuê thế nào: chưa có quy tắc.
- Mẫu số của tiến độ ("10 phòng có khách") lấy từ đâu: hệ thống chưa biết phòng nào có khách trước khi nhập (đề xuất: bỏ mẫu số, chỉ ghi số đã nhập và số phòng chưa có hợp đồng).
- Màn phác thiếu các trường của khách theo mục 7.2 (email, số giấy tờ, ngày sinh, quốc tịch), người ở cùng, ngày đăng ký tạm trú và phần ghi đè phí. Có thể bổ sung sau ở Khách thuê và Chi tiết hợp đồng (đề xuất).
- Nhãn "Chỉ số ... tại lần đọc gần nhất" và ô "Ngày đọc" là sửa của đợt này; bản thiết kế viết "chỉ số điện nước hiện tại". Hai cách khác nhau khi ngày nhập không trùng ngày đọc của chu kỳ.
- Sửa một hợp đồng đã nhập sai (sai cọc, sai nợ) chưa có luồng; liên quan [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md).
