# 11. Cài đặt phí, chu kỳ, lịch nhắc

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Settings.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị (sửa); nhân viên (chỉ xem) |
| Dịch vụ cấp dữ liệu | Cho thuê (phí, biểu giá, chu kỳ, mẫu hợp đồng), Thông báo (lịch nhắc, mẫu tin nhắn), Tài chính (tài khoản nhận tiền) |
| Nghiệp vụ liên quan | [Cấu hình phí và lịch nhắc](../nghiep-vu/11-cau-hinh-phi-va-lich-nhac.md), [Chu kỳ hàng tháng](../nghiep-vu/03-chu-ky-hang-thang.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Đặt các giá trị mặc định của một cơ sở: thu những khoản phí nào và tính ra sao, ba ngày của chu kỳ hàng tháng, nhắc đóng tiền vào những mốc nào, dùng mẫu văn bản nào. Mọi hợp đồng của cơ sở lấy mặc định từ đây; từng hợp đồng có thể ghi đè. Sai ở màn này thì sai trên mọi hóa đơn của kỳ sau, nên chỉ quản trị được sửa.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Cài đặt" trên thanh điều hướng.
- Đi tới: không có liên kết ra ngoài. Các nút "Sửa", "Sửa mẫu", "Thêm khoản phí" mở biểu mẫu tại chỗ (chưa vẽ).

## Hiển thị

Giá trên màn là giá mẫu: xem mục 2 và 3 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Bộ chọn cơ sở | Bản sao cơ sở từ Tài sản | Apartment 12 phòng, Villa 3 phòng ngủ; cài đặt là của cơ sở đang chọn |
| Các khoản phí: tên, kiểu tính, đơn giá, ghi chú | Cho thuê: cấu hình phí cấp cơ sở | Bốn khoản: điện, nước, phí dịch vụ, gửi xe |
| Biểu giá điện bậc thang: bậc, từ, đến, đơn giá, ngày hiệu lực | Cho thuê: bảng giá bậc thang | Kèm dòng "Giá mẫu để minh họa, không phải biểu giá thật"; ngày hiệu lực để `[NGÀY]` |
| Mẫu văn bản: hợp đồng thuê, phụ lục gia hạn, tin nhắn nhắc đóng tiền | Cho thuê (hai mẫu đầu), Thông báo (mẫu tin nhắn) | Mỗi mẫu một nút "Sửa mẫu" |
| Chu kỳ hàng tháng: ngày đọc đồng hồ, ngày phát hành, hạn đóng | Cho thuê: cấu hình chu kỳ của cơ sở | Ngày trong tháng; hạn đóng tính sang tháng sau |
| Lịch nhắc đóng tiền: bật hay tắt, trước hay sau hạn, số ngày, nội dung | Thông báo: lịch nhắc | Bốn mốc mặc định; số ngày là ô sửa được |
| Tài khoản nhận tiền: ngân hàng, số tài khoản | Tài chính: tài khoản nhận tiền | Một tài khoản cho mọi cơ sở ở phần 1 |

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn cơ sở | Chưa có thay đổi dở, hoặc đã xác nhận bỏ | Tải cài đặt của cơ sở đó | ADMIN, STAFF |
| Thêm, sửa khoản phí | Kiểu tính và đơn giá hợp lệ | Áp dụng từ kỳ chốt kế tiếp; không đổi hóa đơn đã phát hành | ADMIN |
| Sửa biểu giá điện | Các bậc liền nhau, không chồng, đơn giá dương | Tạo bảng giá mới có ngày hiệu lực; bảng cũ giữ lại (đề xuất) | ADMIN |
| Sửa ba ngày của chu kỳ | Số từ 1 đến 28 (đề xuất) | Áp dụng từ kỳ kế tiếp | ADMIN |
| Bật, tắt, sửa số ngày của một mốc nhắc | Số ngày từ 0 trở lên | Lưu lịch nhắc của cơ sở | ADMIN |
| Thêm mốc nhắc | Không trùng mốc đã có | Thêm một dòng mới | ADMIN |
| Sửa mẫu | Luôn được | Mở trình sửa mẫu (chưa vẽ) | ADMIN |
| Lưu thay đổi | Có thay đổi và hợp lệ | Ghi vào từng dịch vụ sở hữu phần đó | ADMIN |

## Quy tắc và kiểm tra

- Năm kiểu tính: theo đồng hồ bậc thang, theo đồng hồ một giá, theo đầu người, cố định mỗi tháng, phát sinh một lần (mục 7.3).
- Bảng giá bậc thang có ngày hiệu lực, sửa được khi nhà nước đổi biểu giá (mục 7.3).
- Cấu hình mặc định ở cấp cơ sở; từng hợp đồng có thể ghi đè: đổi kiểu tính, đổi đơn giá, bỏ khoản phí (mục 7.3; quyết định đã chốt của dự án).
- Tiền thuê không nằm ở đây; nó lấy từ giá thuê theo giai đoạn của hợp đồng (mục 7.3).
- Hệ thống không tự kiểm tra tính hợp pháp của đơn giá; người vận hành chịu trách nhiệm (mục 7.3). Cách tính giá điện cho người thuê chưa được xác minh pháp lý (mục 10).
- Điện dùng chung có thể tách thành khoản phí dịch vụ riêng (mục 7.3). Dữ liệu mẫu gộp internet, rác, điện dùng chung vào "Phí dịch vụ".
- Mỗi cơ sở ba ngày: đọc đồng hồ 25, phát hành 26, hạn đóng ngày 5 tháng sau là mặc định (mục 8.2). Hạn đóng lấy theo cơ sở; hợp đồng không có ngày thanh toán riêng (mục 7.2).
- Lịch nhắc cấu hình được: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày (mục 11b, dòng 3).
- Tạo tệp hợp đồng từ mẫu, điền sẵn thông tin khách và phòng (mục 11b, dòng 7).
- Mọi khoản thu về một tài khoản của chủ dự án. Dữ liệu cho phép mỗi cơ sở trỏ về một tài khoản riêng, nhưng phần 1 chỉ cấu hình và đối soát một tài khoản (mục 8.3).
- Phí và chu kỳ, lịch nhắc, mẫu hợp đồng, tài khoản nhận tiền đều là "cấu hình": chỉ quản trị sửa (mục 6.6).

## Trạng thái lỗi và trống

- Cơ sở chưa có khoản phí nào: hiện lời báo trống và nút "Thêm khoản phí". Villa trong dữ liệu mẫu rơi vào trường hợp này, vì hóa đơn chỉ có tiền thuê.
- Nhập sai: ngày ngoài khoảng, bậc chồng nhau hoặc hở, đơn giá âm, số ngày nhắc không phải số thì báo dưới ô nhập và không lưu.
- Một dịch vụ không trả lời: khối của dịch vụ đó hiện lời báo và nút "Thử lại"; các khối khác vẫn sửa và lưu được (mẫu 6 ở [30-states.md](30-states.md)). Lưu thất bại một phần thì nói rõ phần nào đã lưu, phần nào chưa.
- Không đủ quyền: nhân viên thấy mọi giá trị ở dạng chỉ xem, không có nút "Lưu thay đổi"; gửi yêu cầu sửa thì nhận "Việc này cần quyền quản trị." (mẫu 7).

## Điểm còn mở

- Bản thiết kế chỉ nêu "mẫu hợp đồng". "Mẫu phụ lục gia hạn" và "Mẫu tin nhắn nhắc đóng tiền" là bổ sung của bản phác. (đề xuất)
- Mốc "sau hạn 7 ngày" trên bản phác ghi là báo cho người vận hành để gọi điện; lịch sử nhắc trong dữ liệu mẫu lại ghi như một lần nhắc khách. Cần chốt mốc này gửi cho ai.
- Bỏ dòng "Rác" thì màn không còn ví dụ nào của kiểu tính "theo đầu người". Kiểu này vẫn phải chọn được khi thêm khoản phí.
- Sửa biểu giá giữa kỳ thì kỳ đang mở tính theo bảng nào: bản thiết kế chưa nói. (đề xuất: theo bảng có hiệu lực tại ngày chốt kỳ)
- Bản phác chỉ hiện một ngày hiệu lực; chưa vẽ lịch sử các bảng giá và cách thêm bảng mới.
- Tài khoản nhận tiền hiện ở dạng chỉ xem, chưa có nút sửa. Vì là một tài khoản cho mọi cơ sở, khối này không đổi khi đổi cơ sở; có thể chuyển thành mục cài đặt chung. (đề xuất)
- Một nút "Lưu thay đổi" ghi vào ba dịch vụ. Không có giao dịch chung giữa các dịch vụ (mục 6.5), nên có thể lưu được phần này mà hỏng phần kia. (đề xuất: lưu riêng từng khối)
- Chưa vẽ các biểu mẫu: thêm và sửa khoản phí, sửa mẫu văn bản, và cài đặt của Villa.
- Ngày của chu kỳ có cho phép 29–31 không, và tháng ngắn xử lý thế nào: chưa quyết.
