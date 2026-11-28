# 9. Tạo hợp đồng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Contract.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (khách, hợp đồng, phí, lịch đóng tiền, lịch chiếm chỗ), Tài sản (phòng, giá niêm yết) |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Cấu hình phí và lịch nhắc](../nghiep-vu/11-cau-hinh-phi-va-lich-nhac.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30; hợp đồng nháp P.401 (`du-lieu-mau.md`, mục 4) |

## Mục đích

Người vận hành tạo hợp đồng cho khách mới: chọn phòng và thời hạn, nhập khách, đặt tiền thuê, cọc và phí. Màn này cho thấy trước hóa đơn đầu sẽ gồm những gì và bao nhiêu tiền, và báo ngay nếu khoảng thời gian chồng với hợp đồng khác. Nhờ đó khách biết đúng số phải đóng trước khi vào ở.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Tạo hợp đồng" ở Danh sách hợp đồng; hợp đồng nháp ở thẻ "Nháp" (đề xuất); phòng trống ở Cơ sở và phòng hoặc Lịch phòng (đề xuất).
- Đi tới: Nhập hợp đồng đang chạy (`ImportContract`, liên kết cuối cột phải). Sau khi kích hoạt: Chi tiết hợp đồng, rồi Biên bản nhận phòng (đề xuất; màn phác chưa vẽ bước chuyển).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng | Tài sản: phòng đang dùng (bản sao ở Cho thuê) | Chỉ liệt kê phòng đang dùng |
| Ngày bắt đầu, ngày kết thúc | Người dùng nhập | Ngày kết thúc để trống nếu không thời hạn (mục 7.2) |
| Dòng kiểm tra lịch | Cho thuê: lịch chiếm chỗ | Phòng trống từ ngày nào, có chồng không |
| Khách: họ tên, điện thoại, email, số giấy tờ, ngày sinh, quốc tịch | Cho thuê: khách thuê (mục 7.2) | Thông tin riêng để dạng `[...]` trên màn phác |
| Số người ở, người ở cùng, ảnh giấy tờ | Cho thuê: hợp đồng, khách thuê | |
| Tiền thuê mỗi tháng | Điền sẵn từ giá niêm yết của phòng (Tài sản) | Sửa được; thành giai đoạn giá đầu tiên |
| Tiền cọc | Điền sẵn bằng một tháng tiền thuê | Sửa được (mục 7.2) |
| Phí áp dụng: tên, kiểu tính, đơn giá | Cho thuê: cấu hình phí của cơ sở (mục 7.3) | Mỗi dòng có nút Sửa để ghi đè cho riêng hợp đồng |
| Lịch đóng tiền: dòng tóm tắt "Theo mặc định của cơ sở: trả trước, hạn đóng ngày 5, phát hành ngày 26" | Cho thuê: lịch đóng tiền mặc định của cơ sở, chép vào hợp đồng (mục 7.2b) | Nằm cuối nhóm "3. Tiền thuê, cọc và phí"; kèm dòng chữ nhỏ "Ví dụ khác: hạn đóng ngày 10 hằng tháng theo ngày bắt đầu hợp đồng." và nút "Sửa cho riêng hợp đồng này" |
| Hóa đơn đầu sẽ tạo: cọc, tiền thuê chia ngày, tổng | Cho thuê tính (mục 8.1) | Chỉ là xem trước; hóa đơn thật do Tài chính tạo sau khi kích hoạt. Số trên màn phác là cho lịch mặc định |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Lưu nháp | Có phòng và tên khách (đề xuất) | Lưu hợp đồng nháp; chưa giữ chỗ trên lịch | ADMIN, STAFF |
| Chụp ảnh giấy tờ | Luôn được | Lưu ảnh vào kho tệp của Cho thuê | ADMIN, STAFF |
| Thêm người ở cùng | Luôn được | Thêm một dòng vào danh sách người ở cùng | ADMIN, STAFF |
| Sửa một khoản phí | Luôn được | Ghi đè kiểu tính, đơn giá hoặc bỏ khoản phí cho riêng hợp đồng này (mục 7.3) | ADMIN, STAFF (xem "Điểm còn mở") |
| Sửa cho riêng hợp đồng này (lịch đóng tiền) | Luôn được khi còn nháp | Mở biểu mẫu bốn giá trị của lịch đóng tiền (chưa vẽ): kiểu ngày đóng, ngày đóng, trả trước hoặc trả sau, số ngày phát hành trước hạn, kiểu tháng tiền thuê. Lưu xong thì dòng tóm tắt bỏ chữ "Theo mặc định của cơ sở" và khối "Hóa đơn đầu sẽ tạo" tính lại (mục 7.2b, 8.1) | ADMIN, STAFF (xem "Điểm còn mở") |
| Tạo tệp hợp đồng từ mẫu | Đã điền đủ khách, phòng, tiền | Tạo tệp từ mẫu, điền sẵn thông tin (mục 11b, mục 7) | ADMIN, STAFF |
| Tải lên tệp hợp đồng đã ký | Luôn được | Gắn tệp vào hợp đồng | ADMIN, STAFF |
| Kích hoạt hợp đồng | Đủ trường bắt buộc; lịch không chồng; phòng đang dùng | Ghi hợp đồng và dòng lịch trong cùng giao dịch; phát sự kiện "hợp đồng có hiệu lực" kèm các khoản của hóa đơn đầu; Tài chính tạo hóa đơn đầu | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Hợp đồng nháp chưa giữ chỗ. Dòng lịch chỉ được ghi khi kích hoạt, cùng giao dịch với hợp đồng (mục 7.2, 8.1).
- Hai hợp đồng cùng phòng không được chồng ngày; cơ sở dữ liệu là nơi chặn cuối cùng (mục 7.2, 8.1).
- Cho thuê từ chối kích hoạt trên phòng đã ngừng dùng (mục 6.8).
- Mỗi hợp đồng có một lịch đóng tiền gồm bốn giá trị, chép từ bộ mặc định của cơ sở khi tạo và sửa riêng được (mục 7.2b; việc là một cài đặt đã chốt, cách tổ chức là đề xuất).
- Hóa đơn đầu tùy lịch đóng tiền (mục 8.1 bước 3):
  - Trả trước, tháng dương lịch (lịch mặc định, như màn phác): cọc và tiền thuê từ ngày bắt đầu đến hết tháng cuối cùng mà chu kỳ hàng tháng đã chạy qua. Vào trước ngày phát hành thì tính đến hết tháng đó; vào sau thì tính đến hết tháng sau.
  - Trả sau: chỉ có tiền cọc.
  - Trả trước, đóng theo ngày bắt đầu hợp đồng: cọc và tiền thuê trọn tháng đầu, không chia ngày.
- Tháng không trọn: số ngày ở chia số ngày của tháng đó, làm tròn đến đồng (mục 8.1, 6.7; cách chia và làm tròn là đề xuất).
- Cọc bằng một tháng tiền thuê theo mặc định, sửa được; cọc ghi riêng, không phải doanh thu (mục 7.2, 7.4).
- Điện, nước và phí của phần tháng đầu không nằm trong hóa đơn đầu; chúng vào hóa đơn tháng đầu tiên của hợp đồng, với lịch mặc định là hóa đơn kỳ kế tiếp (mục 8.2, 7.2b).
- Sau khi kích hoạt, việc lập biên bản nhận phòng và đăng ký tạm trú xuất hiện trong danh sách cần chú ý (mục 8.1, 8.6).
- Hủy chỉ làm được khi còn nháp (mục 7.2).

## Trạng thái lỗi và trống

- Thiếu trường bắt buộc hoặc sai định dạng (ngày, số tiền): báo dưới ô nhập; nút kích hoạt không chạy.
- Khoảng ngày chồng: dòng kiểm tra lịch chuyển màu lỗi, nêu hợp đồng bị chồng. Nếu chỉ bị chặn lúc lưu (hai người cùng tạo), báo lỗi rõ ràng và giữ nguyên dữ liệu đã nhập (mục 8.1).
- Không còn phòng trống: danh sách phòng vẫn hiện, kèm ngày trống sớm nhất của từng phòng (đề xuất).
- Dịch vụ không trả lời: giữ dữ liệu đã nhập, báo lỗi và cho thử lại.
- Không đủ quyền: không áp dụng ở phần 1.

## Điểm còn mở

- Sửa phí cho riêng hợp đồng có phải là "cấu hình" (chỉ ADMIN) không: mục 6.6 nói cấu hình phí là của quản trị, mục 7.3 nói từng hợp đồng ghi đè được. Chưa rõ nhân viên có được ghi đè không.
- Sửa lịch đóng tiền cho riêng hợp đồng: nhân viên có được làm không, hay chỉ quản trị như các cấu hình khác (mục 6.6 không nói). (đề xuất: nhân viên đặt được khi hợp đồng còn nháp)
- Chưa vẽ biểu mẫu sửa lịch đóng tiền và trạng thái sau khi sửa: dòng tóm tắt của lịch riêng, khối "Hóa đơn đầu sẽ tạo" cho hợp đồng trả sau (chỉ còn dòng cọc) và cho hợp đồng đóng theo ngày bắt đầu (trọn tháng đầu), và câu chú thích dưới khối đó (đang ghi "hóa đơn kỳ 12 (phát hành 26/12)").
- Dòng chữ nhỏ "Ví dụ khác: hạn đóng ngày 10 hằng tháng theo ngày bắt đầu hợp đồng" ứng với hợp đồng mẫu bắt đầu 10/12. Hóa đơn đầu của tổ hợp "đóng theo ngày bắt đầu, tháng dương lịch" chưa có quy tắc; xem [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md) điểm còn mở 9.
- Ngày bắt đầu ở quá khứ: màn này có chặn không, hay bắt dùng Nhập hợp đồng đang chạy (đề xuất: cảnh báo và trỏ sang màn nhập).
- Chọn khách đã có trong hệ thống (khách cũ quay lại) chưa vẽ; màn phác chỉ có nhập mới.
- Nút "Hủy hợp đồng nháp" chưa vẽ.
- Giá trị các ô Email, Ngày sinh, Quốc tịch để dạng `[...]`; trường nào bắt buộc chưa quyết (đề xuất: họ tên, điện thoại, số giấy tờ).
- Hóa đơn đầu phải thu đủ trước khi giao phòng hay không: bản thiết kế chỉ nói "cọc thu trước khi khách vào", không nói hệ thống có chặn lập biên bản nhận phòng khi chưa thu.
- Dòng Gửi xe ghi đơn giá theo xe trong khi kiểu tính là "cố định mỗi tháng"; số xe đăng ký lưu ở đâu chưa có trong mô hình dữ liệu.
