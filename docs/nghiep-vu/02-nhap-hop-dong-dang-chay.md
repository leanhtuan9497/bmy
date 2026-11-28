# 2. Nhập hợp đồng đang chạy

Nguồn: bản thiết kế mục 8.1b, 7.2, 7.4, 6.5 · Dịch vụ: Cho thuê (chính), Tài chính; Thông báo, Bảo trì, Tài sản cập nhật bản sao · Màn hình: Nhập hợp đồng đang chạy

## Mục đích

Tòa 12 phòng đã có khách ở trước khi có hệ thống. Nghiệp vụ này đưa các hợp đồng đó vào với đúng trạng thái hiện tại (cọc đang giữ, chỉ số đồng hồ, số còn nợ, tiền thuê đã trả đến đâu) mà không thu lại cọc và không tạo hóa đơn đầu.

Dùng một lần cho mỗi cơ sở khi bắt đầu dùng hệ thống, và dùng lại mỗi khi nhận vận hành một cơ sở đã có khách.

## Ai tham gia

- Người vận hành: nhập từng hợp đồng bằng biểu mẫu, dựa trên sổ sách cũ.
- Cho thuê: tạo khách, hợp đồng, dòng lịch, chỉ số mở đầu.
- Tài chính: ghi bút toán mở sổ cho cọc và số còn nợ.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: cơ sở, phòng đã có trong Tài sản; cấu hình phí, ngày đọc đồng hồ và lịch đóng tiền mặc định đã đặt ([11](11-cau-hinh-phi-va-lich-nhac.md)).
- Xong từng hợp đồng: hợp đồng "có hiệu lực", có dòng lịch, có chỉ số mở đầu, Tài chính đã có số cọc và số nợ mở sổ.
- Xong cả cơ sở: mọi phòng đang có khách đều đã nhập, trước ngày đọc đồng hồ của kỳ đầu tiên tính trên hệ thống.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Người vận hành | Nhập khách thuê và người ở cùng | Cho thuê: khách thuê | Không |
| 2 | Người vận hành | Nhập hợp đồng: phòng, ngày bắt đầu thật (trong quá khứ), ngày kết thúc, giá thuê hiện tại, ghi đè phí nếu có, lịch đóng tiền đúng như thỏa thuận đang chạy với khách (chép từ bộ mặc định của cơ sở, sửa riêng được), trạng thái tạm trú | Chưa ghi, còn trên biểu mẫu | Không |
| 3 | Người vận hành | Nhập trạng thái mở đầu: số cọc đang giữ, chỉ số điện nước hiện tại (kèm ngày đọc), số còn nợ nếu có, tiền thuê đã trả đến hết ngày nào | Chưa ghi | Không |
| 4 | Cho thuê | Lưu trong một giao dịch: hợp đồng "có hiệu lực", dòng lịch chiếm chỗ từ ngày bắt đầu thật, giai đoạn giá, lần đọc đồng hồ mở đầu, mốc "tiền thuê đã trả đến" | Cho thuê: hợp đồng, lịch, chỉ số, bảng chờ gửi | "Hợp đồng được tạo, sửa"; sự kiện mở sổ (thiếu trong 6.5, xem điểm còn mở 1) |
| 5 | Tài chính | Ghi bút toán mở sổ: cọc đang giữ; số còn nợ vào phải thu của khách. Không tạo yêu cầu thu cọc, không tạo hóa đơn đầu | Tài chính: biến động cọc "nhận" (mở sổ), bút toán | Không |
| 6 | Thông báo, Bảo trì | Cập nhật bản sao hợp đồng. Nếu tạm trú chưa đăng ký thì cần có việc "đăng ký tạm trú" (xem điểm còn mở 5) | Bản sao | Không |
| 7 | Cho thuê | Từ kỳ kế tiếp, hợp đồng tham gia chu kỳ hàng tháng như mọi hợp đồng khác | Không | Theo [03](03-chu-ky-hang-thang.md) |

## Sơ đồ trạng thái

- Hợp đồng nhập vào thẳng trạng thái **có hiệu lực**, không qua nháp. Sau đó đi tiếp như mọi hợp đồng: có hiệu lực → đã báo kết thúc → chờ xử lý cọc → đã kết thúc (7.2).
- Tiến độ nhập của một cơ sở (chỉ để hiển thị trên màn nhập): chưa nhập → đang nhập → đã nhập. Bản thiết kế không định nghĩa trạng thái này; người xây quyết định có lưu hay chỉ suy ra từ "phòng nào chưa có hợp đồng".

## Quy tắc phải giữ

- Có đường nhập riêng, không đi qua luồng khách mới (8.1b) (đề xuất).
- Ngày bắt đầu là ngày thật trong quá khứ (8.1b) (đề xuất).
- Không tạo yêu cầu thu cọc hay hóa đơn đầu cho hợp đồng nhập (8.1b) (đề xuất).
- Ghi bút toán mở sổ cho cọc đang giữ và số còn nợ (8.1b) (đề xuất).
- Hợp đồng tham gia chu kỳ hàng tháng từ kỳ kế tiếp (8.1b) (đề xuất).
- Nhập bằng biểu mẫu từng hợp đồng là đủ; nhập hàng loạt từ tệp để người xây quyết định (8.1b) (đề xuất).
- Ràng buộc chống chồng lịch vẫn áp dụng cho hợp đồng nhập (mục 5, 7.2) (không nhãn).
- Cọc mở sổ nằm ở "cọc đang giữ", không phải doanh thu (mục 5) (không nhãn).
- Bút toán mở sổ cũng là bút toán chỉ thêm; nhập sai thì ghi đảo, không sửa (mục 5, 7.4) (không nhãn).
- Chỉ số mở đầu là mốc để tính lượng dùng của kỳ đầu tiên; chỉ số kỳ sau không được nhỏ hơn nó (7.2) (không nhãn).
- Hợp đồng nhập mang lịch đóng tiền riêng của nó, và mốc "tiền thuê đã trả đến hết ngày nào" phải cho kết quả đúng với cả trả trước lẫn trả sau, cả hạn đóng cố định lẫn theo ngày bắt đầu hợp đồng: hóa đơn tháng đầu tiên trên hệ thống thu tiền thuê bắt đầu từ ngày liền sau mốc đó, không thu lại ngày đã trả và không bỏ sót ngày nào. Với trả trước, mốc thường là cuối tháng tiền thuê hiện tại hoặc xa hơn; với trả sau, mốc là cuối tháng tiền thuê gần nhất đã thu (8.1b, 7.2b; cài đặt đã chốt, cách tổ chức là đề xuất).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng được tạo, sửa (kèm tên, điện thoại, email khách) | Cho thuê | Thông báo, Bảo trì, Tài sản | Cập nhật bản sao; Tài sản chặn ngừng dùng phòng |
| *Hợp đồng nhập, kèm trạng thái mở đầu* (không có trong bảng 6.5) | Cho thuê | Tài chính | Ghi bút toán mở sổ cho cọc và số còn nợ |

Không được dùng sự kiện "Hợp đồng có hiệu lực, kèm các khoản của hóa đơn đầu" cho hợp đồng nhập với danh sách khoản rỗng mà không có dấu phân biệt: Tài chính sẽ không biết số cọc đang giữ.

## Ngoại lệ và sửa sai

- **Nhập sai số cọc hoặc số nợ:** bút toán mở sổ đã ghi. Sửa bằng ghi đảo rồi ghi lại ([12](12-sua-sai-va-ghi-dao.md)); chỉ quản trị làm được (6.6). Bản thiết kế không tả thao tác này cụ thể.
- **Nhập sai chỉ số mở đầu:** sửa được trước khi kỳ đầu tiên chốt. Sau khi chốt thì dùng tính lại của kỳ đó.
- **Nhập sai phòng hoặc sai ngày:** xem điểm còn mở 6.
- **Phòng đã có hợp đồng trong hệ thống:** bị ràng buộc chống chồng từ chối.
- **Khách đã trả tiền thuê không đến cuối tháng** (ví dụ đến ngày 14): xem điểm còn mở 3.
- **Nhập sau ngày đọc đồng hồ của kỳ đầu:** hợp đồng lỡ kỳ đó; kỳ không chốt lại. Vì vậy phải nhập xong trước ngày đọc.

## Ví dụ trong dữ liệu mẫu

- Hệ thống bắt đầu dùng 20/09/2026; kỳ đầu tiên tính trên hệ thống là kỳ 9/2026. 10 phòng có khách, đã nhập 5, đang nhập P.202. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 4, đoạn "Nhập hợp đồng đang chạy".
- P.202: cọc 6.000.000, tiền thuê đã trả đến hết 30/09/2026, nợ 0, chỉ số tại lần đọc 25/08/2026 là điện 3.906, nước 287. Đó là mốc đầu của kỳ 9 (26/08–25/09).
- Lưu ý: chỉ số nhập là chỉ số của **lần đọc gần nhất trước kỳ đầu**, không phải chỉ số của ngày nhập.

## Kiểm thử cần có

- Nhập một hợp đồng: Tài chính có đúng một biến động cọc và bút toán mở sổ; không có hóa đơn đầu; không có yêu cầu thu cọc.
- Nhập với số còn nợ lớn hơn 0: phải thu của khách tăng đúng số đó; số này hiện trong công nợ và tuổi nợ.
- Nhập với số còn nợ bằng 0 và cọc bằng 0: không sinh bút toán rỗng.
- Sự kiện mở sổ đến hai lần: chỉ một bộ bút toán.
- Nhập hai hợp đồng chồng ngày trên một phòng: cái thứ hai bị từ chối.
- Sau khi nhập, chốt kỳ kế tiếp: hợp đồng được tính; lượng điện bằng chỉ số mới trừ chỉ số mở đầu.
- Tiền thuê đã trả đến hết tháng hiện tại, hợp đồng trả trước: hóa đơn kỳ đầu thu tiền thuê tháng sau, không thu trùng tháng hiện tại.
- Hợp đồng nhập trả sau, đã trả đến hết tháng trước: hóa đơn kỳ đầu thu tiền thuê tháng hiện tại (tháng vừa ở), không thu tháng sau.
- Hợp đồng nhập đóng theo ngày bắt đầu (ngày 16), đã trả đến hết ngày 15 tháng sau: hóa đơn đầu tiên trên hệ thống được lập vào ngày phát hành của nó và thu tháng tiền thuê kế tiếp, không trùng.
- Kỳ đầu kiểm tra lệch (số hợp đồng đã tính so với số hóa đơn nháp) vẫn khớp khi mọi hợp đồng đều là hợp đồng nhập.
- Hợp đồng nhập đi hết luồng trả phòng: cọc mở sổ được trừ và hoàn đúng.
- Tên khách có dấu nguyên vẹn sau khi nhập.

## Màn hình liên quan

- [Nhập hợp đồng đang chạy](../man-hinh/17-importcontract.md)
- [Danh sách hợp đồng](../man-hinh/15-contracts.md), [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md)
- [Khách thuê](../man-hinh/23-tenants.md), [Sổ cái](../man-hinh/29-ledger.md) (bút toán mở sổ)

## Điểm còn mở

1. Bảng 6.5 không có sự kiện mang trạng thái mở đầu sang Tài chính. (đề xuất) Thêm sự kiện "Hợp đồng nhập, kèm trạng thái mở đầu" (cọc đang giữ, số còn nợ, diễn giải), khóa chống trùng là mã hợp đồng.
2. Tài khoản đối ứng của bút toán mở sổ. Danh sách tài khoản tối thiểu ở 7.4 không có tài khoản nào dùng được: cọc mở sổ không thể ghi Nợ ngân hàng (tiền không về trong kỳ này), nợ mở sổ không nên ghi Có doanh thu của tháng này. (đề xuất) Thêm một tài khoản "số dư mở sổ".
3. Tiền thuê đã trả không đến cuối tháng. (đề xuất) Kỳ đầu thu phần còn thiếu của tháng đó theo ngày, cộng tháng kế tiếp; hoặc bắt buộc mốc này là cuối tháng và phần lệch nhập vào "số còn nợ". Cách thứ hai đơn giản hơn.
4. Số còn nợ mở sổ có thành một hóa đơn không? Nếu không, khách không có mã để chuyển khoản và quy tắc khớp không chạy. (đề xuất) Tài chính tạo một hóa đơn "nợ mở sổ" đã phát hành, một dòng, không qua doanh thu.
5. Hợp đồng nhập có tạm trú "chưa đăng ký": việc "đăng ký tạm trú" sinh từ sự kiện nào, khi sự kiện "hợp đồng có hiệu lực" không được phát? (đề xuất) Thông báo tạo việc dựa trên trạng thái tạm trú trong "Hợp đồng được tạo, sửa".
6. Sửa hoặc xóa một hợp đồng nhập sai. (đề xuất) Cho xóa hẳn khi hợp đồng chưa tham gia kỳ nào và ghi đảo bút toán mở sổ; sau đó thì chỉ sửa bằng các nghiệp vụ thường.
7. Ai được nhập: nhân viên hay chỉ quản trị? 6.6 không xếp việc này vào "cấu hình", nhưng nó sinh bút toán mở sổ. (đề xuất) Chỉ quản trị.
8. Biên bản nhận phòng của hợp đồng nhập: không có, hoặc chỉ có trên giấy. Khi trả phòng sẽ thiếu bản để so. (đề xuất) Cho lập biên bản nhận phòng "bổ sung" với ngày lập thật và ghi chú, không bắt buộc.
9. Màn nhập hợp đồng đang chạy chưa có chỗ đặt lịch đóng tiền, và 8.1b không nhắc tới nó. Mười hợp đồng đang chạy có thể đang đóng theo những ngày khác nhau. (đề xuất) Biểu mẫu nhập có cùng khối "Lịch đóng tiền" như màn Tạo hợp đồng, điền sẵn bộ mặc định của cơ sở; mốc "tiền thuê đã trả đến" được kiểm tra là rơi đúng ranh giới một tháng tiền thuê của lịch đó (xem điểm 3).
