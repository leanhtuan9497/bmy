# 1. Khách mới vào

Nguồn: bản thiết kế mục 8.1, 7.2, 7.2b, 6.5, 6.8, 11b (mục 6, 7) · Dịch vụ: Cho thuê (chính), Tài chính, Thông báo; Tài sản và Bảo trì chỉ cập nhật bản sao · Màn hình: Tạo hợp đồng, Biên bản nhận phòng, Khách thuê, Chi tiết hợp đồng

## Mục đích

Đưa một khách mới vào một phòng trống theo đúng trình tự: có hợp đồng, có cọc, có hóa đơn đầu, có biên bản nhận phòng kèm ảnh và chỉ số, có đăng ký tạm trú. Sau nghiệp vụ này hợp đồng tự tham gia chu kỳ hàng tháng ([03](03-chu-ky-hang-thang.md)).

Hợp đồng đã chạy từ trước khi có hệ thống không đi đường này, xem [02](02-nhap-hop-dong-dang-chay.md).

## Ai tham gia

- Người vận hành (quản trị hoặc nhân viên): làm mọi bước trên giao diện.
- Khách thuê: ký hợp đồng giấy, trả tiền, ký biên bản trên màn hình. Không có tài khoản (mục 4).
- Cho thuê: giữ khách, hợp đồng, lịch chiếm chỗ, biên bản; tính các khoản của hóa đơn đầu.
- Tài chính: tạo hóa đơn đầu (có dòng cọc) từ các khoản nhận được.
- Thông báo: gửi hóa đơn, giữ việc "đăng ký tạm trú".

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: có khách đồng ý thuê một phòng đang dùng và trống trong khoảng ngày định thuê.
- Xong: hợp đồng "có hiệu lực", hóa đơn đầu đã thu đủ, biên bản nhận phòng đã ký và khóa, tạm trú đã đánh dấu đăng ký.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Người vận hành | Tạo khách thuê: họ tên, điện thoại, email, số giấy tờ, ảnh giấy tờ, ngày sinh, quốc tịch | Cho thuê: khách thuê | Không |
| 2 | Người vận hành | Tạo hợp đồng nháp: phòng, khách đứng tên, người ở cùng, ngày bắt đầu, ngày kết thúc (có thể trống), giá thuê, cọc (điền sẵn bằng một tháng thuê, sửa được), ghi đè phí nếu có, lịch đóng tiền (chép từ bộ mặc định của cơ sở, sửa riêng được) | Cho thuê: hợp đồng "nháp", giai đoạn giá đầu tiên | "Hợp đồng được tạo, sửa" mang trạng thái "nháp"; bên nhận tự lọc (Q-34) |
| 3 | Người vận hành | Tạo tệp hợp đồng từ mẫu, in, hai bên ký, tải tệp đã ký lên | Cho thuê: tệp đính kèm của hợp đồng | Không |
| 4 | Người vận hành, Cho thuê | Kích hoạt. Người vận hành xem trước các dòng của hóa đơn đầu rồi bấm. Cho thuê từ chối nếu phòng đã ngừng dùng; ghi dòng lịch chiếm chỗ cùng giao dịch với việc đổi trạng thái; tính bản tính hóa đơn đầu | Cho thuê: hợp đồng "có hiệu lực", một dòng lịch chiếm chỗ, bản tính hóa đơn đầu, bảng chờ gửi | "Khoản phải thu đã tính" loại hóa đơn đầu, có cờ "phát hành ngay" và hạn đóng; "Hợp đồng được tạo, sửa" mang trạng thái "có hiệu lực" |
| 5 | Tài chính | Tạo hóa đơn đầu đúng theo các dòng nhận được, không tự tính, và phát hành ngay, không qua bước nháp (Q-13). Dòng cọc là một loại dòng riêng, khi thu sẽ ghi vào "cọc đang giữ" | Tài chính: hóa đơn đầu "đã phát hành" | "Hóa đơn đã phát hành" |
| 6 | Thông báo | Mở việc "đăng ký tạm trú" khi bản sao hợp đồng "có hiệu lực" mà tạm trú chưa đăng ký; gửi đường link hóa đơn cho khách có email | Thông báo: việc cần chú ý, bản sao hợp đồng | Không |
| 7 | Khách, người vận hành | Khách trả cọc và tiền thuê đầu (hợp đồng trả sau: thường chỉ cọc); ghi nhận theo [04](04-thu-tien-va-doi-soat.md) | Tài chính: thanh toán, biến động cọc "nhận", bút toán | "Hóa đơn đã thu đủ" |
| 8 | Người vận hành, khách | Lập biên bản nhận phòng: đồ đạc lấy từ danh mục của phòng, ảnh theo khu vực có dấu thời gian do máy chủ ghi lúc nhận ảnh, chỉ số điện nước đầu, ghi chú; khách ký trên màn hình; biên bản khóa sau khi ký, hoặc người vận hành khóa với ghi chú "khách không ký" (Q-48). Không bị chặn khi hóa đơn đầu chưa thu đủ (Q-13) | Cho thuê: biên bản loại "nhận phòng", lần đọc đồng hồ đầu tiên | Không |
| 9 | Người vận hành | Đăng ký tạm trú ngoài hệ thống, rồi đánh dấu đã đăng ký kèm ngày | Cho thuê: trạng thái tạm trú của hợp đồng | "Hợp đồng được tạo, sửa" mang trạng thái tạm trú mới (Thông báo đóng việc; Q-50) |

### Hóa đơn đầu gồm gì

Hóa đơn đầu luôn có **dòng cọc** (trừ khi cọc của hợp đồng được sửa thành 0: khi đó không có dòng cọc). Nó không có phí và điện nước. Phần tiền thuê tùy lịch đóng tiền của hợp đồng (8.1 bước 3, 7.2b; Q-13, quyết định 29/11). Lịch chỉ có bốn tổ hợp (Q-01): hai kiểu lịch nhân với trả trước, trả sau.

| Lịch đóng tiền của hợp đồng | Tiền thuê trong hóa đơn đầu |
|---|---|
| Trả trước, ngày cố định (tháng dương lịch; bộ mặc định) | Tháng chứa ngày bắt đầu, chia theo ngày từ ngày bắt đầu đến cuối tháng; **cộng** mọi tháng sau đó mà kỳ được gán cho nó đã chốt lúc kích hoạt. Với bộ mặc định (đọc ngày 25, phát hành ngày 26), tiền thuê tháng 12 được gán vào kỳ 11. Vào 28/11 và kích hoạt 28/11, khi kỳ 11 đã chốt: hóa đơn đầu thu 28–30/11 và trọn tháng 12. Vào 28/11 nhưng kích hoạt 20/11, khi kỳ 11 chưa chốt: hóa đơn đầu chỉ thu 28–30/11; tháng 12 vào hóa đơn kỳ 11 |
| Trả trước, theo ngày bắt đầu (tháng tiền thuê tính từ ngày bắt đầu) | Trọn tháng tiền thuê đầu tiên (vào 16/11 thì là 16/11–15/12), không chia ngày (trừ khi hợp đồng kết thúc ngay trong tháng đó: chia theo số ngày của tháng tiền thuê); cộng các tháng sau đó mà kỳ được gán đã chốt lúc kích hoạt |
| Trả sau (cả hai kiểu lịch) | Thường không có: hóa đơn đầu chỉ có cọc; tiền thuê những ngày đầu nằm ở hóa đơn kỳ thu tháng tiền thuê đó, chia theo ngày nếu tháng không trọn. Chỉ khi kích hoạt muộn mới có: các tháng tiền thuê đã kết thúc mà kỳ được gán đã chốt |

- "Kỳ được gán" của một tháng tiền thuê tính theo ba bước ở [03](03-chu-ky-hang-thang.md), mục "Tháng tiền thuê nào thuộc kỳ nào" (Q-04).
- Điện, nước, phí dịch vụ của những ngày đầu **không** nằm ở hóa đơn đầu trong mọi trường hợp; chúng vào hóa đơn kỳ đầu tiên của hợp đồng (thu sau khi dùng, xem [03](03-chu-ky-hang-thang.md)).
- Mỗi ngày ở chỉ được tính tiền thuê ở đúng một nơi: hoặc hóa đơn đầu, hoặc một hóa đơn kỳ, hoặc quyết toán. Cơ sở dữ liệu giữ điều này: mỗi dòng tiền thuê ghi khoảng ngày nó thu, và hai dòng tiền thuê còn hiệu lực của cùng hợp đồng không được chồng ngày (Q-12). Sau hóa đơn đầu, T (tiền thuê đã tính đến) là ngày cuối của dòng tiền thuê cuối cùng trong đó.
- Số ngày ở đếm cả ngày bắt đầu: 16/11–30/11 là 15 ngày (Q-11).
- Hạn đóng của hóa đơn đầu là ngày muộn hơn giữa ngày bắt đầu và ngày kích hoạt (Q-13).

## Sơ đồ trạng thái

Hợp đồng (7.2), phần thuộc nghiệp vụ này:

```
nháp ──kích hoạt──> có hiệu lực ──> (đã báo kết thúc ──> chờ xử lý cọc ──> đã kết thúc: xem 06)
  └──hủy──> đã hủy   (chỉ hủy được khi còn nháp)
```

- Tạm trú: chưa đăng ký → đã đăng ký (kèm ngày).
- Biên bản nhận phòng: đang soạn → đã khóa (sau khi khách ký, hoặc người vận hành khóa với ghi chú "khách không ký"); đã khóa thì không sửa được, bổ sung bằng phụ lục (Q-48).
- Không có trạng thái "hủy sau khi kích hoạt": khách đổi ý sau khi kích hoạt thì đi qua báo trả phòng (Q-28, xem "Ngoại lệ và sửa sai").

## Quy tắc phải giữ

- Một phòng không bao giờ có hai dòng lịch chồng khoảng ngày; ràng buộc đặt ở cơ sở dữ liệu, không chỉ ở mã (mục 5, 7.2) (không nhãn).
- Hợp đồng và dòng lịch của nó ghi trong cùng một giao dịch (7.2) (không nhãn).
- Chồng thời gian thì cơ sở dữ liệu từ chối và người dùng thấy lỗi rõ ràng (8.1 bước 2) (không nhãn).
- Cho thuê từ chối kích hoạt hợp đồng trên phòng đã ngừng dùng (6.8) (đề xuất).
- Cọc thu trước khi khách vào; thuê dài hạn cọc bằng một tháng tiền thuê, tiền thuê đóng theo tháng (7.2) (đã chốt). Số cọc điền sẵn và sửa được trên từng hợp đồng (7.2) (không nhãn).
- Cho thuê tính các khoản của hóa đơn đầu; Tài chính chỉ tạo hóa đơn từ các khoản đó, không tự tính (8.1 bước 3; phân vai ở 6.3 là đề xuất).
- Tháng không trọn tính theo số ngày ở chia số ngày của tháng đó (8.1 bước 3) (đề xuất). Số ngày ở đếm cả ngày đầu lẫn ngày cuối; nhân trước chia sau, làm tròn nửa lên đến đồng (Q-11; chủ dự án duyệt 29/11).
- Hóa đơn đầu phải đúng với cả bốn tổ hợp lịch đóng tiền: trả trước theo tháng dương lịch thì gồm cọc, tiền thuê chia ngày của tháng chứa ngày bắt đầu và mọi tháng sau đó mà kỳ được gán đã chốt lúc kích hoạt; trả trước theo ngày bắt đầu thì gồm cọc và trọn tháng tiền thuê đầu, không chia ngày; trả sau thì chỉ có cọc, trừ khi kích hoạt muộn. Không ngày ở nào bị tính hai lần hoặc bỏ sót giữa hóa đơn đầu và hóa đơn kỳ đầu tiên (8.1 bước 3, 7.2b; Q-13, Q-12; quyết định 29/11).
- Cọc là một dòng của hóa đơn đầu, có loại riêng; không có "yêu cầu thu cọc" như một chứng từ riêng. Hóa đơn đầu không có phí và điện nước (8.1 bước 3; Q-13; quyết định 29/11).
- Hóa đơn đầu được phát hành ngay khi Tài chính nhận, không qua bước nháp; hạn đóng là ngày muộn hơn giữa ngày bắt đầu và ngày kích hoạt (8.1 bước 3; Q-13; quyết định 29/11).
- Không chặn lập biên bản nhận phòng khi hóa đơn đầu chưa thu đủ (Q-13; quyết định 29/11).
- Chỉ số điện nước lúc nhận (cả khi nhập từ biên bản nhận phòng) nhập được khi hợp đồng đang có hiệu lực hoặc đã báo trả phòng, để người vận hành bổ sung muộn (phán quyết R4, 30/11/2026); hợp đồng nháp, đã hủy, chờ xử lý cọc, đã kết thúc thì không.
- Lịch đóng tiền của hợp đồng được chép từ bộ mặc định của cơ sở khi tạo hợp đồng và sửa riêng được (7.2b) (đề xuất). Chỉ có bốn tổ hợp: ngày cố định hoặc theo ngày bắt đầu, nhân với trả trước hoặc trả sau (Q-01; quyết định 29/11).
- Nhân viên tạo, sửa hợp đồng nháp (kể cả lịch đóng tiền và ghi đè phí trên nháp) và kích hoạt được; sau khi kích hoạt, ghi đè phí và sửa lịch đóng tiền chỉ quản trị làm (6.6; Q-39; chủ dự án duyệt 29/11).
- Hợp đồng nháp cũng phát "Hợp đồng được tạo, sửa"; sự kiện mang trạng thái, bên nhận tự lọc. Sự kiện hợp đồng không mang số giấy tờ, ảnh giấy tờ, ngày sinh (6.5; Q-34, Q-44; quyết định 29/11).
- Tiền cọc không bao giờ là doanh thu; nó nằm ở tài khoản "cọc đang giữ" (mục 5, 7.4) (không nhãn).
- Chỉ hủy được hợp đồng khi còn nháp (7.2) (không nhãn). Hợp đồng đã kích hoạt mà khách chưa vào thì kết thúc bằng báo trả phòng với ngày ra bằng ngày bắt đầu, không thêm trạng thái (Q-28; quyết định 29/11).
- Biên bản có ảnh theo khu vực kèm dấu thời gian, khách ký trên màn hình, khóa sau khi ký (11b mục 6) (đã chốt). Dấu thời gian do máy chủ ghi lúc nhận ảnh; khách không ký thì người vận hành khóa với ghi chú; bổ sung sau khi khóa bằng phụ lục gắn vào biên bản cũ, không mở khóa (Q-48; quyết định 29/11).
- Tệp hợp đồng tạo từ mẫu, điền sẵn thông tin khách và phòng (11b mục 7) (đã chốt).
- Ảnh giấy tờ của khách chỉ xem được khi đã đăng nhập; đường link ảnh có thời hạn (mục 9) (không nhãn).
- Việc "đăng ký tạm trú" nằm trong danh sách cần chú ý cho đến khi được đánh dấu xong (8.1 bước 5) (không nhãn). Trạng thái tạm trú là một trường của hợp đồng, nhân viên đánh dấu được, đi theo "Hợp đồng được tạo, sửa"; không có sự kiện riêng (Q-50; quyết định 29/11).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng được tạo, sửa (`leasing.contract.upserted.v1`; kèm trạng thái, tên, điện thoại, email khách, trạng thái tạm trú) | Cho thuê | Thông báo, Bảo trì, Tài sản | Thông báo và Bảo trì cập nhật bản sao hợp đồng; Tài sản biết phòng đang có hợp đồng để chặn ngừng dùng; Thông báo mở việc "đăng ký tạm trú" khi hợp đồng có hiệu lực mà tạm trú chưa đăng ký, và đóng khi tạm trú đã đăng ký |
| Khoản phải thu đã tính, loại hóa đơn đầu (`leasing.receivable.calculated.v1`; kèm các dòng, hạn đóng, cờ "phát hành ngay") | Cho thuê | Tài chính | Tạo hóa đơn đầu từ các dòng nhận được và phát hành ngay; dòng cọc ghi vào "cọc đang giữ" |
| Hóa đơn đã phát hành / đã thu đủ | Tài chính | Thông báo | Gửi đường link cho khách; cập nhật việc cần chú ý |

Mọi sự kiện đi qua bảng chờ gửi. Sự kiện hợp đồng mang mã và số phiên bản của hợp đồng; sự kiện khoản phải thu mang mã bản tính và số lần tính (Q-06). Bên nhận bỏ qua bản trùng và bản cũ (6.5).

## Ngoại lệ và sửa sai

- **Phòng đã có người trong khoảng ngày đó:** kích hoạt bị từ chối, hợp đồng vẫn là nháp. Sửa ngày hoặc chọn phòng khác.
- **Khách đổi ý trước khi kích hoạt:** hủy hợp đồng nháp. Không có dòng lịch, không có hóa đơn.
- **Khách đổi ý sau khi kích hoạt, chưa vào ở** (Q-28): không có đường "hủy hợp đồng đã có hiệu lực". Đi qua báo trả phòng ([06](06-tra-phong-va-xu-ly-coc.md)) với ngày ra bằng ngày bắt đầu, lịch giữ một ngày. Quyết toán không có tiền thuê tự tính; người vận hành nhập dòng hoàn hoặc giữ cọc theo thỏa thuận (Q-24). Nếu khách chưa trả đồng nào của hóa đơn đầu, quản trị ghi đảo hóa đơn đầu ở Tài chính để khách không mang nợ (chi tiết ở kế hoạch 3).
- **Hóa đơn đầu sai** (nhập sai giá, sai ngày bắt đầu): tính lại bằng đúng cơ chế của hóa đơn kỳ, vì bản tính hóa đơn đầu cũng có mã và số lần tính (Q-06). Hóa đơn đầu phát hành ngay nên việc tính lại chỉ quản trị làm, bắt buộc lý do (Q-30, Q-39). Xem [12](12-sua-sai-va-ghi-dao.md).
- **Tài chính nhận sự kiện hóa đơn đầu hai lần:** chỉ tạo một hóa đơn đầu (6.5, chịu sự kiện trùng; khóa là mã bản tính và số lần tính).
- **Biên bản đã khóa mà phát hiện thiếu:** lập phụ lục mới gắn vào biên bản cũ, không mở khóa (Q-48).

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
- Hóa đơn đầu quanh ngày chốt kỳ (giá 7.000.000, vào 28/11): kích hoạt 28/11 sau khi kỳ 11 đã chốt cho cọc 7.000.000 + 28–30/11 700.000 + tháng 12 7.000.000 = 14.700.000; kích hoạt 20/11 khi kỳ 11 chưa chốt cho 7.700.000 và tháng 12 nằm ở hóa đơn kỳ 11. Hai ca cộng lại đều thu mỗi ngày đúng một lần (Q-13).
- Hóa đơn đầu của P.401 = 11.967.742 ₫ với hạn đóng 10/12 (kích hoạt trước ngày bắt đầu); P.304 = 9.750.000 ₫ với hạn 16/11. Kích hoạt sau ngày bắt đầu: hạn đóng là ngày kích hoạt.
- Hóa đơn đầu của hợp đồng trả sau: chỉ có dòng cọc; hóa đơn kỳ đầu tiên thu tiền thuê từ ngày bắt đầu, chia theo ngày. Kích hoạt muộn, sau khi kỳ được gán của tháng đầu đã chốt: hóa đơn đầu có thêm tháng đó.
- Hóa đơn đầu của hợp đồng trả trước, theo ngày bắt đầu (vào ngày 16): cọc cộng trọn một tháng tiền thuê 16–15, không chia ngày; hóa đơn kỳ kế tiếp thu tháng tiền thuê thứ hai, không thu lại tháng đầu. Vào ngày 31/01: các tháng tiền thuê là 31/01–27/02, 28/02–30/03, 31/03–29/04; không tháng nào mất (Q-03).
- Hóa đơn đầu không có dòng phí, điện, nước ở cả bốn tổ hợp lịch; được Tài chính phát hành ngay, không có bản nháp.
- Hai dòng tiền thuê chồng ngày của cùng một hợp đồng (giả lập tính hóa đơn kỳ cho tháng đã nằm trong hóa đơn đầu): cơ sở dữ liệu từ chối (Q-12).
- Hợp đồng nháp sửa lịch đóng tiền trước khi kích hoạt: hóa đơn đầu tính theo lịch đã sửa, không theo bộ mặc định của cơ sở. Tổ hợp ngoài bốn tổ hợp được phép bị từ chối.
- Sự kiện hóa đơn đầu gửi hai lần: Tài chính có đúng một hóa đơn đầu. Sự kiện hợp đồng gửi hai lần: Thông báo có đúng một việc tạm trú.
- Tạo hợp đồng nháp: có sự kiện "Hợp đồng được tạo, sửa" với trạng thái nháp; Tài sản không coi phòng là đang có hợp đồng.
- Bút toán khi thu hóa đơn đầu: phần cọc vào "cọc đang giữ", không vào doanh thu.
- Hủy sau kích hoạt khi khách chưa vào: báo trả với ngày ra bằng ngày bắt đầu; quyết toán không có tiền thuê tự tính; phòng trống từ hôm sau.
- Biên bản đã khóa: mọi yêu cầu sửa bị từ chối; thêm phụ lục thì được. Khóa với ghi chú "khách không ký" khi không có chữ ký: được.
- Lập biên bản nhận phòng khi hóa đơn đầu chưa thu: được.
- Quyền: nhân viên tạo nháp, sửa lịch và ghi đè phí trên nháp, kích hoạt được; sửa lịch hoặc ghi đè phí sau khi kích hoạt bị từ chối (403), quản trị thì được (Q-39).
- Đánh dấu tạm trú: sự kiện hợp đồng mang trạng thái tạm trú mới, việc cần chú ý biến mất; đánh dấu hai lần không lỗi.
- Tên khách có dấu (ví dụ "Ngô Bảo Trân") nguyên vẹn từ Cho thuê qua sự kiện đến hóa đơn ở Tài chính.

## Màn hình liên quan

- [Tạo hợp đồng](../man-hinh/09-contract.md), [Danh sách hợp đồng](../man-hinh/15-contracts.md), [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md)
- [Biên bản nhận phòng](../man-hinh/18-checkin.md), [Biên bản bàn giao trên điện thoại](../man-hinh/31-handovermobile.md)
- [Khách thuê](../man-hinh/23-tenants.md) (tạm trú, ảnh giấy tờ)
- [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md), [Hóa đơn gửi khách](../man-hinh/05-invoice.md)
- [Lịch phòng](../man-hinh/06-timeline.md), [Trạng thái lỗi và trống](../man-hinh/30-states.md) (lỗi chồng lịch)

## Điểm còn mở

Cả chín điểm của tệp này đã có lời đáp trong [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md). Số thứ tự giữ nguyên để các tham chiếu dạng `01#4` không lệch.

1. **Đã chốt (Q-34; quyết định 29/11):** hợp đồng nháp có phát "Hợp đồng được tạo, sửa", từ lúc tạo nháp; sự kiện mang trạng thái, bên nhận tự lọc. Tài sản chỉ coi "có hiệu lực" và "đã báo kết thúc" là "đang có hợp đồng" (Q-47); "chờ xử lý cọc" không chặn ngừng dùng, vì phòng đã trống.
2. **Đã chốt (Q-13; quyết định 29/11):** hóa đơn đầu được phát hành ngay khi Tài chính nhận (cờ "phát hành ngay" trong sự kiện), vì người vận hành đã xem các dòng trước khi bấm kích hoạt.
3. **Đã chốt (Q-13; quyết định 29/11):** "yêu cầu thu cọc" và dòng cọc là một: cọc là một dòng của hóa đơn đầu, có loại riêng để Tài chính ghi vào "cọc đang giữ" thay vì doanh thu.
4. **Đã chốt (Q-13, Q-12; quyết định 29/11):** mốc "chu kỳ đã chạy qua" là **kỳ được gán đã chốt lúc kích hoạt**, tức ngày chốt kỳ thật, không phải ngày đọc hay ngày phát hành theo lịch. Hóa đơn đầu thu tháng chứa ngày bắt đầu và mọi tháng sau đó mà kỳ được gán đã chốt; các tháng còn lại do hóa đơn kỳ thu. Ràng buộc "hai dòng tiền thuê không chồng ngày" ở cơ sở dữ liệu giữ cho mỗi tháng chỉ được tính ở một nơi.
5. **Đã chốt (Q-28; quyết định 29/11):** hủy hợp đồng đã kích hoạt khi khách chưa vào không thêm trạng thái; đi qua báo trả phòng với ngày ra bằng ngày bắt đầu, quyết toán không có tiền thuê tự tính, hoàn hoặc giữ cọc do người vận hành nhập. Khách chưa trả đồng nào thì quản trị ghi đảo hóa đơn đầu ở Tài chính.
6. **Đã chốt (Q-13; quyết định 29/11):** hạn đóng của hóa đơn đầu là ngày muộn hơn giữa ngày bắt đầu và ngày kích hoạt. Không chặn lập biên bản nhận phòng khi hóa đơn đầu chưa thu đủ.
7. **Đã chốt (Q-11; chủ dự án duyệt 29/11):** số ngày ở đếm cả ngày đầu lẫn ngày cuối (16/11–30/11 là 15 ngày).
8. **Đã chốt (Q-48; quyết định 29/11):** bổ sung biên bản sau khi đã khóa bằng một phụ lục mới gắn vào biên bản cũ, không mở khóa.
9. **Đã chốt (Q-01, Q-13; quyết định 29/11):** lịch đóng tiền chỉ còn bốn tổ hợp; hai tổ hợp "theo ngày bắt đầu, tháng dương lịch" và "ngày cố định, tháng tính từ ngày bắt đầu" không được phép, nên không cần quy tắc hóa đơn đầu cho chúng. Hóa đơn đầu đi theo kiểu lịch: ngày cố định thì chia ngày theo tháng dương lịch, theo ngày bắt đầu thì thu trọn tháng đầu.
