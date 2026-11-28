# 9. Chi phí

Nguồn: bản thiết kế mục 7.4, mục 3, mục 5, 6.6, 8.7, phần 1b · Dịch vụ: Tài chính (chính), Bảo trì (nguồn khoản chi sửa chữa) · Màn hình: Chi phí, Ghi khoản chi, Sổ cái

## Mục đích

Ghi mọi khoản chi theo phòng hoặc cơ sở, có chứng từ, để biết mỗi cơ sở tiêu bao nhiêu, và để phần 3 đọc sổ cái ra bảng kê cho từng chủ nhà mà không phải nhập lại.

## Ai tham gia

- Người vận hành: ghi khoản chi bằng tay, chụp chứng từ.
- Bảo trì: phát sự kiện khi đóng sự cố có chi phí.
- Tài chính: giữ chi phí và bút toán.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: có một khoản tiền đã chi (hóa đơn điện khu chung, internet, sửa chữa...), hoặc một sự cố đóng có chi phí.
- Xong: khoản chi đã lưu kèm bút toán; hiện trong chi phí tháng của tổng quan.

## Các bước

### A. Ghi tay

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| A1 | Người vận hành | Nhập số tiền, ngày, loại; chọn gắn với một phòng hoặc cả cơ sở; tải ảnh chứng từ | Kho tệp: ảnh (tiền tố của Tài chính) | Không |
| A2 | Tài chính | Suy ra cơ sở và chủ nhà từ bản sao phòng, cơ sở; lưu khoản chi và bút toán trong cùng giao dịch | Tài chính: chi phí; bút toán Nợ chi phí / Có tiền mặt và ngân hàng, gắn phòng, cơ sở, chủ nhà | Không |

### B. Từ sự cố

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| B1 | Người vận hành | Đóng sự cố, ghi chi phí ([08](08-su-co-va-bao-tri.md)) | Bảo trì: sự cố "đã xong" | Sự cố đã đóng có chi phí |
| B2 | Tài chính | Nhận sự kiện, bỏ qua nếu đã xử lý; ghi một khoản chi gắn với phòng, có dấu nguồn là sự cố | Tài chính: chi phí, bút toán | Không |
| B3 | Người vận hành | Nếu lỗi do khách: thêm khoản phát sinh vào kỳ tính tiền của hợp đồng. Đây là khoản **thu** riêng; khoản chi ở B2 vẫn giữ nguyên | Cho thuê: khoản phát sinh | Theo [03](03-chu-ky-hang-thang.md) |

### C. Xem

Tài chính trả tổng chi phí trong tháng theo cơ sở và toàn bộ cho tổng quan ([07](07-viec-can-chu-y-va-tong-quan.md)), và danh sách khoản chi cho màn Chi phí.

## Sơ đồ trạng thái

- Khoản chi: `đã ghi`; nếu sai thì `đã ghi đảo` (bằng một bút toán đảo, khoản chi gốc không bị xóa). Không có nháp, không có duyệt.
- Bút toán: chỉ thêm. Không có trạng thái.

## Quy tắc phải giữ

- Chi phí ghi theo phòng hoặc cơ sở (mục 3) (không nhãn).
- Mỗi khoản chi có: số tiền, ngày, loại, gắn với phòng hoặc cơ sở, ảnh chứng từ; chủ nhà được suy ra, không nhập (7.4) (không nhãn).
- Mỗi bút toán gắn phòng, cơ sở, chủ nhà khi có (7.4) (không nhãn).
- Khoản chi sinh bút toán trong cùng giao dịch (7.4) (không nhãn).
- Sổ cái ghi kép, chỉ thêm; dòng tiền đã ghi không sửa, không xóa, sai thì ghi dòng đảo (mục 5, 7.4) (không nhãn).
- Nhân viên không ghi đảo sổ; chỉ quản trị (6.6) (không nhãn; mục có sửa 28/11).
- Đóng sự cố có chi phí thì Tài chính ghi một khoản chi gắn với phòng (phần 1b) (không nhãn).
- Tài chính chịu được sự kiện trùng: một sự cố chỉ sinh một khoản chi (6.5) (không nhãn).
- Tài chính lấy tên phòng, cơ sở, chủ nhà từ bản sao của mình, không gọi Tài sản (6.5) (không nhãn).
- Tổng quan có chi phí trong tháng, theo cơ sở và toàn bộ (8.7) (không nhãn).
- Tiền: đồng, số nguyên (6.7) (không nhãn).
- Ảnh chứng từ nằm ở tiền tố riêng của Tài chính, tải lên bằng đường dẫn ký sẵn; dịch vụ chỉ lưu khóa tệp (6.4, 6.8) (đề xuất).
- Ghi chi phí không phụ thuộc lịch đóng tiền của hợp đồng nào: chi phí ghi theo ngày chi, giống nhau dù các hợp đồng trả trước hay trả sau, hạn đóng cố định hay theo ngày bắt đầu hợp đồng. Khi đặt chi phí tháng cạnh doanh thu tháng, doanh thu là tiền đã thu trong tháng đó, có thể là tiền thuê của các tháng khác nhau tùy lịch của từng hợp đồng (7.2b, 8.7; cài đặt đã chốt, cách tổ chức là đề xuất).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Chủ nhà / cơ sở / phòng được tạo, sửa | Tài sản | Tài chính | Cập nhật bản sao, để suy ra cơ sở và chủ nhà của khoản chi |
| *Sự cố đã đóng có chi phí* (phần 1b có nói, bảng 6.5 không liệt kê) | Bảo trì | Tài chính | Ghi một khoản chi gắn với phòng |

Tài chính không phát sự kiện nào cho chi phí. Không dịch vụ nào khác cần biết.

## Ngoại lệ và sửa sai

- **Nhập sai số tiền, sai phòng, sai ngày:** không sửa khoản chi đã có bút toán. Ghi đảo rồi ghi khoản đúng ([12](12-sua-sai-va-ghi-dao.md)). Chỉ quản trị ghi đảo được.
- **Ghi trùng một khoản:** ghi đảo một khoản.
- **Khoản chi từ sự cố bị sửa ở Bảo trì:** xem [08](08-su-co-va-bao-tri.md) điểm còn mở 5.
- **Khoản chi cho phòng đã ngừng dùng:** vẫn ghi được; bản sao phòng còn đó.
- **Cơ sở đổi chủ nhà:** bút toán cũ giữ chủ nhà cũ. Xem [10](10-tai-san-va-chu-nha.md).
- **Thiếu ảnh chứng từ:** xem điểm còn mở 4.
- **Khách chịu chi phí:** khoản chi vẫn là chi phí; phần thu lại từ khách là doanh thu qua hóa đơn. Hai dòng riêng, không trừ vào nhau.

## Ví dụ trong dữ liệu mẫu

- Tháng 11/2026: 6 khoản, 7.250.000 ₫; vận hành 3.950.000 ₫, sửa chữa và bảo trì 3.300.000 ₫. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 10.
- Khoản gắn cả tòa: bảo trì máy bơm 3.000.000 ₫, điện khu chung 1.870.000 ₫, internet 880.000 ₫, vệ sinh 1.200.000 ₫.
- Khoản gắn phòng, đến từ sự cố: P.203 sửa vòi sen 180.000 ₫ (chủ nhà chịu); P.102 thay bản lề 120.000 ₫ (lỗi do khách, đã tính vào hóa đơn kỳ 11).
- Bút toán mẫu: "Chi Internet tháng 12", Nợ chi phí / Có ngân hàng, 880.000 ₫ (mục 12).

## Kiểm thử cần có

- Ghi khoản chi gắn phòng: bút toán mang đúng phòng, cơ sở, chủ nhà.
- Ghi khoản chi gắn cơ sở: bút toán có cơ sở và chủ nhà, không có phòng.
- Không chọn phòng lẫn cơ sở: từ chối. Số tiền bằng 0 hoặc âm: từ chối.
- Lưu khoản chi lỗi giữa chừng: không có khoản chi không bút toán, và ngược lại.
- Bút toán cân; tổng Nợ tài khoản chi phí trong tháng bằng tổng trên màn Chi phí.
- Sự kiện sự cố đến hai lần: một khoản chi. Sự cố có chi phí 0: không có khoản chi.
- Sự kiện sự cố đến khi Tài chính chưa có bản sao của phòng đó (sai thứ tự): thử lại rồi thành công, hoặc sang hàng đợi lỗi; không ghi khoản chi thiếu chủ nhà.
- Ghi đảo: khoản chi gốc vẫn còn, tổng tháng giảm đúng số đó; nhân viên gọi ghi đảo bị từ chối (403).
- Ngày chi thuộc tháng trước, nhập hôm nay: tính vào tháng của ngày chi, theo quyết định ở điểm còn mở 5.
- Lọc theo cơ sở, theo loại, theo tháng; ngày 30/11 và 01/12 rơi đúng tháng.
- Diễn giải có dấu nguyên vẹn; ảnh chứng từ chỉ xem được khi đã đăng nhập, đường link có thời hạn.
- Khoản chi gắn phòng sau khi phòng đổi tên: danh sách hiện tên theo quyết định của người xây (tên hiện tại từ bản sao).

## Màn hình liên quan

- [Chi phí](../man-hinh/14-expenses.md), [Ghi khoản chi](../man-hinh/32-expenseform.md)
- [Sổ cái](../man-hinh/29-ledger.md)
- [Chi tiết sự cố](../man-hinh/24-ticketdetail.md) (nguồn khoản chi sửa chữa)
- [Tổng quan](../man-hinh/01-main.md) (chi phí trong tháng), [Chủ nhà](../man-hinh/22-owners.md)

## Điểm còn mở

1. Danh mục loại chi phí. Bản thiết kế chỉ nói có "loại"; dữ liệu mẫu dùng vận hành, sửa chữa, bảo trì. (đề xuất) Danh mục cố định trong mã ở phần 1: vận hành, sửa chữa, bảo trì, khác.
2. Hình thức chi (tiền mặt hay ngân hàng). 7.4 không liệt kê trường này cho chi phí, nhưng bút toán cần biết ghi Có tài khoản nào. (đề xuất) Thêm trường hình thức, mặc định ngân hàng.
3. "Ai chịu" (chủ nhà hay khách). Dữ liệu mẫu có, bản thiết kế không. (đề xuất) Không lưu ở chi phí; phần thu lại từ khách đã nằm ở hóa đơn. Nếu màn Chi phí cần hiển thị, lấy từ dấu nguồn sự cố.
4. Ảnh chứng từ có bắt buộc không? (đề xuất) Không bắt buộc, nhưng màn Chi phí đánh dấu khoản thiếu chứng từ.
5. Khoản chi tính vào tháng nào: ngày chi hay ngày nhập? (đề xuất) Ngày chi; bút toán mang cả ngày nghiệp vụ và mốc ghi.
6. Chi phí chung của nhiều cơ sở hoặc không thuộc cơ sở nào (phần mềm, kế toán). 7.4 bắt gắn phòng hoặc cơ sở. (đề xuất) Phần 1 không nhận; để phần 3 quyết cách phân bổ cho chủ nhà.
7. Dòng tiền ra trong sao kê hiện bị bỏ qua khi nạp ([04](04-thu-tien-va-doi-soat.md)); chi phí không được đối chiếu với ngân hàng. (đề xuất) Giữ vậy ở phần 1; ghi rõ là số dư tài khoản ngân hàng trên sổ cái có thể lệch sao kê.
8. Sửa các trường không ảnh hưởng tiền (diễn giải, ảnh, loại) có cần ghi đảo không? (đề xuất) Sửa trực tiếp được với diễn giải và ảnh; đổi loại, phòng, số tiền, ngày thì phải ghi đảo. Nhân viên sửa được phần không ảnh hưởng tiền.
9. Khoản phát sinh thu lại từ khách có thể lớn hơn hoặc nhỏ hơn chi phí thật; không có liên kết giữa hai bên. (đề xuất) Lưu mã sự cố trên khoản phát sinh ở Cho thuê để truy lại, không ràng buộc số tiền.
