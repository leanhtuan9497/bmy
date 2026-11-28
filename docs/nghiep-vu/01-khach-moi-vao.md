# 1. Khách mới vào

Nguồn: bản thiết kế mục 8.1, 7.2, 7.2b, 6.5, 6.8, 11b (mục 6, 7) · Dịch vụ: Cho thuê (chính), Tài chính, Thông báo; Tài sản và Bảo trì chỉ cập nhật bản sao · Màn hình: Tạo hợp đồng, Biên bản nhận phòng, Khách thuê, Chi tiết hợp đồng

## Mục đích

Đưa một khách mới vào một phòng trống theo đúng trình tự: có hợp đồng, có cọc, có hóa đơn đầu, có biên bản nhận phòng kèm ảnh và chỉ số, có đăng ký tạm trú. Sau nghiệp vụ này hợp đồng tự tham gia chu kỳ hàng tháng ([03](03-chu-ky-hang-thang.md)).

Hợp đồng đã chạy từ trước khi có hệ thống không đi đường này, xem [02](02-nhap-hop-dong-dang-chay.md).

## Ai tham gia

- Người vận hành (quản trị hoặc nhân viên): làm mọi bước trên giao diện.
- Khách thuê: ký hợp đồng giấy, trả tiền, ký biên bản trên màn hình. Không có tài khoản (mục 4).
- Cho thuê: giữ khách, hợp đồng, lịch chiếm chỗ, biên bản; tính các khoản của hóa đơn đầu.
- Tài chính: tạo yêu cầu thu cọc và hóa đơn đầu từ các khoản nhận được.
- Thông báo: gửi hóa đơn, giữ việc "đăng ký tạm trú".

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: có khách đồng ý thuê một phòng đang dùng và trống trong khoảng ngày định thuê.
- Xong: hợp đồng "có hiệu lực", hóa đơn đầu đã thu đủ, biên bản nhận phòng đã ký và khóa, tạm trú đã đánh dấu đăng ký.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Người vận hành | Tạo khách thuê: họ tên, điện thoại, email, số giấy tờ, ảnh giấy tờ, ngày sinh, quốc tịch | Cho thuê: khách thuê | Không |
| 2 | Người vận hành | Tạo hợp đồng nháp: phòng, khách đứng tên, người ở cùng, ngày bắt đầu, ngày kết thúc (có thể trống), giá thuê, cọc (điền sẵn bằng một tháng thuê, sửa được), ghi đè phí nếu có, lịch đóng tiền (chép từ bộ mặc định của cơ sở, sửa riêng được) | Cho thuê: hợp đồng "nháp", giai đoạn giá đầu tiên | Xem điểm còn mở 1 |
| 3 | Người vận hành | Tạo tệp hợp đồng từ mẫu, in, hai bên ký, tải tệp đã ký lên | Cho thuê: khóa tệp hợp đồng | Không |
| 4 | Người vận hành, Cho thuê | Kích hoạt. Cho thuê từ chối nếu phòng đã ngừng dùng; ghi dòng lịch chiếm chỗ cùng giao dịch với việc đổi trạng thái; tính các khoản của hóa đơn đầu | Cho thuê: hợp đồng "có hiệu lực", một dòng lịch chiếm chỗ, bảng chờ gửi | "Hợp đồng có hiệu lực, kèm các khoản của hóa đơn đầu"; "Hợp đồng được tạo, sửa" |
| 5 | Tài chính | Tạo yêu cầu thu cọc và hóa đơn đầu đúng theo các khoản nhận được, không tự tính | Tài chính: hóa đơn đầu | Xem điểm còn mở 2 |
| 6 | Thông báo | Tạo việc "đăng ký tạm trú"; gửi đường link hóa đơn cho khách có email | Thông báo: việc cần chú ý, bản sao hợp đồng | Không |
| 7 | Khách, người vận hành | Khách trả cọc và tiền thuê đầu (hợp đồng trả sau: chỉ cọc); ghi nhận theo [04](04-thu-tien-va-doi-soat.md) | Tài chính: thanh toán, biến động cọc "nhận", bút toán | "Hóa đơn đã thu đủ" |
| 8 | Người vận hành, khách | Lập biên bản nhận phòng: đồ đạc lấy từ danh mục của phòng, ảnh theo khu vực có dấu thời gian, chỉ số điện nước đầu, ghi chú; khách ký trên màn hình; biên bản khóa sau khi ký | Cho thuê: biên bản loại "nhận phòng", lần đọc đồng hồ đầu tiên | Không |
| 9 | Người vận hành | Đăng ký tạm trú ngoài hệ thống, rồi đánh dấu đã đăng ký kèm ngày | Cho thuê: trạng thái tạm trú của hợp đồng | "Tạm trú đã đăng ký" (Thông báo đóng việc) |

### Hóa đơn đầu gồm gì

Hóa đơn đầu luôn có **tiền cọc**. Phần tiền thuê tùy lịch đóng tiền của hợp đồng (8.1 bước 3, 7.2b), theo ba trường hợp:

| Lịch đóng tiền của hợp đồng | Tiền thuê trong hóa đơn đầu |
|---|---|
| Trả trước, tháng dương lịch (bộ mặc định) | Từ ngày bắt đầu đến hết tháng cuối cùng mà chu kỳ hàng tháng đã chạy qua. Với lịch phát hành ngày 26: vào ngày 10 thì tính đến hết tháng đó; vào ngày 28 thì tính đến hết tháng sau, vì hóa đơn của tháng đó đã thu tiền thuê tháng sau rồi. Tháng không trọn: tiền thuê × số ngày ở ÷ số ngày của tháng đó, làm tròn đến đồng |
| Trả sau | Không có. Hóa đơn đầu chỉ có tiền cọc; tiền thuê những ngày đầu nằm ở hóa đơn tháng đầu tiên, chia theo ngày nếu tháng tiền thuê không trọn |
| Trả trước, đóng theo ngày bắt đầu hợp đồng | Trọn tháng tiền thuê đầu tiên (vào 16/11 thì là 16/11–15/12), không chia ngày |

- Điện, nước, phí dịch vụ của những ngày đầu **không** nằm ở hóa đơn đầu trong cả ba trường hợp; chúng vào hóa đơn tháng đầu tiên của hợp đồng có kỳ đọc đã chốt (thu sau khi dùng, xem [03](03-chu-ky-hang-thang.md)).
- Mỗi ngày ở chỉ được tính tiền thuê ở đúng một nơi: hoặc hóa đơn đầu, hoặc một hóa đơn tháng.
- Trường hợp thứ ba mặc nhiên coi tháng tiền thuê cũng tính từ ngày bắt đầu. Tổ hợp "đóng theo ngày bắt đầu, tháng dương lịch": xem điểm còn mở 9.

## Sơ đồ trạng thái

Hợp đồng (7.2), phần thuộc nghiệp vụ này:

```
nháp ──kích hoạt──> có hiệu lực ──> (đã báo kết thúc ──> chờ xử lý cọc ──> đã kết thúc: xem 06)
  └──hủy──> đã hủy   (chỉ hủy được khi còn nháp)
```

- Tạm trú: chưa đăng ký → đã đăng ký (kèm ngày).
- Biên bản nhận phòng: đang soạn → đã ký (khóa, không sửa được).

## Quy tắc phải giữ

- Một phòng không bao giờ có hai dòng lịch chồng khoảng ngày; ràng buộc đặt ở cơ sở dữ liệu, không chỉ ở mã (mục 5, 7.2) (không nhãn).
- Hợp đồng và dòng lịch của nó ghi trong cùng một giao dịch (7.2) (không nhãn).
- Chồng thời gian thì cơ sở dữ liệu từ chối và người dùng thấy lỗi rõ ràng (8.1 bước 2) (không nhãn).
- Cho thuê từ chối kích hoạt hợp đồng trên phòng đã ngừng dùng (6.8) (đề xuất).
- Cọc thu trước khi khách vào; thuê dài hạn cọc bằng một tháng tiền thuê, tiền thuê đóng theo tháng (7.2) (đã chốt). Số cọc điền sẵn và sửa được trên từng hợp đồng (7.2) (không nhãn).
- Cho thuê tính các khoản của hóa đơn đầu; Tài chính chỉ tạo hóa đơn từ các khoản đó, không tự tính (8.1 bước 3; phân vai ở 6.3 là đề xuất).
- Tháng không trọn tính theo số ngày ở chia số ngày của tháng đó (8.1 bước 3) (đề xuất).
- Hóa đơn đầu phải đúng với mọi lịch đóng tiền: trả trước theo tháng dương lịch thì gồm cọc và tiền thuê đến hết tháng cuối cùng mà chu kỳ đã chạy qua; trả sau thì chỉ có cọc; trả trước và đóng theo ngày bắt đầu hợp đồng thì gồm cọc và trọn tháng tiền thuê đầu, không chia ngày. Hạn đóng cố định hay theo ngày bắt đầu không làm một ngày ở nào bị tính hai lần hoặc bỏ sót giữa hóa đơn đầu và hóa đơn tháng đầu tiên (8.1 bước 3, 7.2b; cài đặt đã chốt, cách tổ chức là đề xuất).
- Lịch đóng tiền của hợp đồng được chép từ bộ mặc định của cơ sở khi tạo hợp đồng và sửa riêng được (7.2b) (đề xuất).
- Tiền cọc không bao giờ là doanh thu; nó nằm ở tài khoản "cọc đang giữ" (mục 5, 7.4) (không nhãn).
- Chỉ hủy được hợp đồng khi còn nháp (7.2) (không nhãn).
- Biên bản có ảnh theo khu vực kèm dấu thời gian, khách ký trên màn hình, khóa sau khi ký (11b mục 6) (đã chốt).
- Tệp hợp đồng tạo từ mẫu, điền sẵn thông tin khách và phòng (11b mục 7) (đã chốt).
- Ảnh giấy tờ của khách chỉ xem được khi đã đăng nhập; đường link ảnh có thời hạn (mục 9) (không nhãn).
- Việc "đăng ký tạm trú" nằm trong danh sách cần chú ý cho đến khi được đánh dấu xong (8.1 bước 5) (không nhãn).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng được tạo, sửa (kèm tên, điện thoại, email khách) | Cho thuê | Thông báo, Bảo trì, Tài sản | Thông báo và Bảo trì cập nhật bản sao hợp đồng; Tài sản biết phòng đang có hợp đồng để chặn ngừng dùng |
| Hợp đồng có hiệu lực, kèm các khoản của hóa đơn đầu | Cho thuê | Tài chính, Thông báo | Tài chính tạo yêu cầu thu cọc và hóa đơn đầu; Thông báo tạo việc "đăng ký tạm trú" |
| Tạm trú đã đăng ký | Cho thuê | Thông báo | Đóng việc "đăng ký tạm trú" |
| Hóa đơn đã phát hành / đã thu đủ | Tài chính | Thông báo | Gửi đường link cho khách; cập nhật việc cần chú ý |

Mọi sự kiện đi qua bảng chờ gửi, mang mã và số phiên bản của hợp đồng; bên nhận bỏ qua bản trùng và bản cũ (6.5).

## Ngoại lệ và sửa sai

- **Phòng đã có người trong khoảng ngày đó:** kích hoạt bị từ chối, hợp đồng vẫn là nháp. Sửa ngày hoặc chọn phòng khác.
- **Khách đổi ý trước khi kích hoạt:** hủy hợp đồng nháp. Không có dòng lịch, không có hóa đơn.
- **Khách đổi ý sau khi kích hoạt:** bản thiết kế không có đường "hủy hợp đồng đã có hiệu lực". Phải đi qua trả phòng ([06](06-tra-phong-va-xu-ly-coc.md)). Xem điểm còn mở 5.
- **Hóa đơn đầu sai** (nhập sai giá, sai ngày bắt đầu): xem [12](12-sua-sai-va-ghi-dao.md). Bản thiết kế chỉ tả tính lại cho hóa đơn kỳ; hóa đơn đầu chưa có đường sửa.
- **Tài chính nhận sự kiện "có hiệu lực" hai lần:** chỉ tạo một hóa đơn đầu (6.5, chịu sự kiện trùng).
- **Biên bản đã ký mà phát hiện thiếu:** biên bản đã khóa. Bản thiết kế không nói cách bổ sung; xem điểm còn mở 6.

## Ví dụ trong dữ liệu mẫu

- P.304, Ngô Bảo Trân vào 16/11/2026: hóa đơn đầu `HDD2611P304` = cọc 6.500.000 + thuê 16/11–30/11 (15/30 ngày) 3.250.000 = 9.750.000 ₫; chỉ số đầu điện 2.740, nước 198; tạm trú chưa đăng ký. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 8 và mục 11.
- Hợp đồng nháp P.401, vào 10/12/2026: cọc 7.000.000 + thuê 22/31 ngày 4.967.742 = 11.967.742 ₫. Xem mục 4. Đây là ca làm tròn: 7.000.000 × 22 ÷ 31 = 4.967.741,94.

## Kiểm thử cần có

- Kích hoạt hai hợp đồng chồng ngày trên một phòng, kể cả hai yêu cầu đồng thời: đúng một cái thành công; cái kia nhận lỗi có `code` ổn định.
- Hai hợp đồng nối đuôi (hợp đồng cũ đóng lịch ngày 30/11, hợp đồng mới bắt đầu 01/12): cả hai hợp lệ. Bắt đầu đúng ngày 30/11: bị từ chối.
- Hợp đồng không có ngày kết thúc chặn mọi hợp đồng sau nó trên cùng phòng.
- Kích hoạt trên phòng đã ngừng dùng: bị từ chối.
- Kích hoạt lỗi giữa chừng: không còn dòng lịch, không có sự kiện trong bảng chờ gửi.
- Hóa đơn đầu (bộ mặc định): vào ngày 1 (trọn tháng); vào ngày 10; vào ngày 25, 26, 27, 28 quanh ngày chốt và ngày phát hành; vào ngày cuối tháng; tháng 28, 29, 30, 31 ngày; ca làm tròn 22/31.
- Hóa đơn đầu của hợp đồng trả sau: chỉ có dòng cọc; hóa đơn tháng đầu tiên thu tiền thuê từ ngày bắt đầu, chia theo ngày.
- Hóa đơn đầu của hợp đồng trả trước, đóng theo ngày bắt đầu (vào ngày 16): cọc cộng trọn một tháng tiền thuê 16–15, không chia ngày; hóa đơn tháng kế tiếp thu tháng tiền thuê thứ hai, không thu lại tháng đầu. Vào ngày 31: theo quyết định ở [03](03-chu-ky-hang-thang.md) điểm còn mở 15.
- Hợp đồng nháp sửa lịch đóng tiền trước khi kích hoạt: hóa đơn đầu tính theo lịch đã sửa, không theo bộ mặc định của cơ sở.
- Sự kiện "hợp đồng có hiệu lực" gửi hai lần: Tài chính có đúng một hóa đơn đầu, Thông báo có đúng một việc tạm trú.
- Bút toán khi thu hóa đơn đầu: phần cọc vào "cọc đang giữ", không vào doanh thu.
- Biên bản đã ký: mọi yêu cầu sửa bị từ chối.
- Đánh dấu tạm trú: việc cần chú ý biến mất; đánh dấu hai lần không lỗi.
- Tên khách có dấu (ví dụ "Ngô Bảo Trân") nguyên vẹn từ Cho thuê qua sự kiện đến hóa đơn ở Tài chính.

## Màn hình liên quan

- [Tạo hợp đồng](../man-hinh/09-contract.md), [Danh sách hợp đồng](../man-hinh/15-contracts.md), [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md)
- [Biên bản nhận phòng](../man-hinh/18-checkin.md), [Biên bản bàn giao trên điện thoại](../man-hinh/31-handovermobile.md)
- [Khách thuê](../man-hinh/23-tenants.md) (tạm trú, ảnh giấy tờ)
- [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md), [Hóa đơn gửi khách](../man-hinh/05-invoice.md)
- [Lịch phòng](../man-hinh/06-timeline.md), [Trạng thái lỗi và trống](../man-hinh/30-states.md) (lỗi chồng lịch)

## Điểm còn mở

1. Hợp đồng nháp có phát "Hợp đồng được tạo, sửa" không? 6.5 nói Thông báo và Bảo trì giữ bản sao "hợp đồng đang chạy". (đề xuất) Phát từ lúc tạo nháp, sự kiện mang trạng thái; bên nhận tự lọc. Tài sản chỉ tính hợp đồng từ "có hiệu lực" đến "chờ xử lý cọc" là "đang có hợp đồng".
2. Hóa đơn đầu sinh ra ở trạng thái nháp hay phát hành luôn? 8.2 chỉ nói bước xem lại cho hóa đơn kỳ. (đề xuất) Phát hành ngay, vì người vận hành đã thấy các khoản trên màn Tạo hợp đồng trước khi bấm kích hoạt.
3. "Yêu cầu thu cọc" (6.5) và dòng cọc trong hóa đơn đầu (8.1) là một hay hai thứ? (đề xuất) Một: cọc là một dòng của hóa đơn đầu, có loại riêng để Tài chính ghi vào "cọc đang giữ" thay vì doanh thu.
4. Mốc "chu kỳ đã chạy qua" (chỉ dùng cho hợp đồng trả trước theo tháng dương lịch) là ngày chốt kỳ thật, ngày đọc của cơ sở (25) hay ngày phát hành theo lịch đóng tiền của chính hợp đồng (26 với bộ mặc định)? Ví dụ trong 8.1 dùng ngày phát hành. Chưa rõ ca hợp đồng kích hoạt sớm cho ngày bắt đầu ở tháng sau. (đề xuất) So với ngày phát hành theo lịch của chính hợp đồng: nếu hóa đơn thu tiền thuê cho tháng chứa ngày bắt đầu đã qua ngày phát hành thì hóa đơn đầu thu tháng đó; nếu chưa thì hóa đơn tháng ấy tự tính phần tháng không trọn. Mỗi tháng tiền thuê của một hợp đồng chỉ được tính ở đúng một nơi.
5. Hủy hợp đồng đã có hiệu lực nhưng khách chưa vào (đã thu cọc hoặc chưa). (đề xuất) Không thêm trạng thái; đi qua báo trả phòng với ngày ra bằng ngày bắt đầu, quyết toán bằng 0, hoàn hoặc giữ cọc do người vận hành nhập.
6. Hạn đóng của hóa đơn đầu. (đề xuất) Bằng ngày bắt đầu hợp đồng, vì cọc thu trước khi khách vào. Có chặn lập biên bản nhận phòng khi hóa đơn đầu chưa thu đủ không? (đề xuất) Không chặn, chỉ cảnh báo; Cho thuê không biết trạng thái thu tiền nếu không nghe thêm sự kiện.
7. Số ngày ở tính cả ngày bắt đầu (dữ liệu mẫu tính vậy: 16/11–30/11 là 15 ngày). Bản thiết kế không nói; cần ghi thành quy tắc.
8. Bổ sung biên bản sau khi đã khóa. (đề xuất) Lập phụ lục mới gắn vào biên bản cũ, không mở khóa.
9. 8.1 nêu ba trường hợp của hóa đơn đầu nhưng lịch đóng tiền có bốn giá trị độc lập. Chưa có lời đáp cho: trả trước, đóng theo ngày bắt đầu nhưng tháng tiền thuê là tháng dương lịch; và trả trước, ngày cố định nhưng tháng tiền thuê tính từ ngày bắt đầu. (đề xuất) Hóa đơn đầu đi theo kiểu **tháng tiền thuê**, không theo kiểu ngày đóng: tháng dương lịch thì chia ngày như bộ mặc định; tháng tính từ ngày bắt đầu thì thu trọn tháng đầu. Xem thêm [03](03-chu-ky-hang-thang.md) điểm còn mở 18.
