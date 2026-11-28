# 12. Sửa sai và ghi đảo

Nguồn: bản thiết kế mục 8.2 (phần sửa sai), 7.4, mục 5, 6.5, 6.6 · Dịch vụ: Tài chính (chính), Cho thuê, Thông báo · Màn hình: Chốt kỳ và hóa đơn nháp, Chi tiết hóa đơn, Sổ cái, Thu tiền và đối soát

## Mục đích

Sai sót sẽ xảy ra: đọc nhầm chỉ số, ghi thu nhầm hóa đơn, nhập nhầm khoản chi. Nghiệp vụ này quy định cách sửa mà **không sửa, không xóa** một dòng tiền nào đã ghi. Sổ cái chỉ thêm; mọi sửa sai là một dòng mới đảo dòng cũ, để lịch sử luôn giải thích được.

## Ai tham gia

- Người vận hành (nhân viên hoặc quản trị): sửa chỉ số, khoản phát sinh, bấm tính lại.
- Quản trị: người duy nhất được ghi đảo sổ (6.6).
- Cho thuê: tính lại và phát sự kiện với số lần tính mới.
- Tài chính: thay hóa đơn nháp, ghi đảo hóa đơn, ghi đảo thanh toán và chi phí.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: phát hiện một số liệu sai đã đi vào hóa đơn hoặc sổ.
- Xong: có đúng một hóa đơn còn hiệu lực cho hợp đồng và kỳ đó, số trên sổ cái đúng, và mỗi dòng sai có một dòng đảo trỏ về nó.

## Các bước

### A. Tính lại trước khi phát hành (8.2)

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| A1 | Người vận hành | Sửa chỉ số hoặc khoản phát sinh của **một** hợp đồng, bấm tính lại. Không mở lại cả kỳ | Cho thuê: lần đọc đã sửa, số lần tính + 1 | "Khoản phải thu của kỳ đã chốt", khóa (hợp đồng, kỳ, số lần tính mới) |
| A2 | Tài chính | Thay hóa đơn nháp cũ bằng bản mới. Không có bút toán nào vì nháp chưa ghi sổ | Tài chính: hóa đơn nháp mới; bản cũ bị thay | "Hóa đơn nháp đã tạo" |

### B. Tính lại sau khi phát hành (8.2)

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| B1 | Người vận hành | Cùng thao tác: sửa rồi bấm tính lại | Cho thuê: số lần tính + 1 | "Khoản phải thu của kỳ đã chốt" |
| B2 | Tài chính | Trong một giao dịch: ghi đảo hóa đơn đã phát hành; chuyển tiền đã thu của hóa đơn cũ thành số dư trả thừa của hợp đồng; tạo hóa đơn nháp mới | Hóa đơn cũ "đã ghi đảo"; bút toán đảo; số dư trả thừa; hóa đơn nháp mới | "Hóa đơn nháp đã tạo" |
| B3 | Người vận hành | Xem lại và phát hành hóa đơn mới | Hóa đơn mới "đã phát hành"; bút toán; số dư trả thừa tự trừ vào | "Hóa đơn đã phát hành"; "đã thu đủ" nếu số dư đủ |

### C. Hủy một lần ghi nhận thu tiền

Bản thiết kế không có luồng riêng; quy tắc suy ra từ mục 5 ("sai thì ghi dòng đảo") và 6.6.

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| C1 | Quản trị | Chọn thanh toán sai (ghi tay nhầm, gán tay nhầm), nhập lý do, ghi đảo | Thanh toán "đã ghi đảo"; bút toán đảo đúng số tiền, đổi chỗ Nợ và Có; hóa đơn quay về trạng thái trước đó | Xem điểm còn mở 3 |
| C2 | Tài chính | Nếu thanh toán đến từ một dòng sao kê: dòng đó quay lại hàng "cần đối soát" | Giao dịch ngân hàng: cần đối soát | "Tiền về chưa khớp được" |
| C3 | Người vận hành | Ghi nhận lại cho đúng ([04](04-thu-tien-va-doi-soat.md)) | Thanh toán mới, bút toán mới | Tùy |

### D. Ghi đảo một khoản chi

Quản trị ghi đảo khoản chi (bút toán Nợ tiền mặt hoặc ngân hàng / Có chi phí), rồi ghi khoản đúng. Xem [09](09-chi-phi.md).

## Sơ đồ trạng thái

```
hóa đơn nháp ──tính lại──> bị thay (không dấu vết trên sổ)
hóa đơn đã phát hành / thu một phần / quá hạn / đã thu đủ ──tính lại──> đã ghi đảo
                                                                 └─ sinh ra: hóa đơn nháp mới (cùng hợp đồng, cùng kỳ, số lần tính lớn hơn)
thanh toán: đã ghi ──ghi đảo──> đã ghi đảo
bút toán: không có trạng thái; bút toán đảo trỏ về bút toán gốc
```

Hóa đơn "đã ghi đảo" là trạng thái cuối. Nó không xóa, vẫn xem được, không còn tính vào công nợ.

## Quy tắc phải giữ

- Một dòng tiền đã ghi không bao giờ bị sửa hoặc xóa; sai thì ghi dòng đảo (mục 5) (không nhãn).
- Sổ cái ghi kép, chỉ thêm (7.4) (không nhãn).
- Hóa đơn nháp chưa sinh bút toán và có thể bị thay thế (7.4) (không nhãn).
- Hóa đơn đã phát hành chỉ hủy được bằng ghi đảo, không xóa (7.4) (không nhãn).
- Trước phát hành: sửa một hợp đồng rồi tính lại; số lần tính tăng một; Tài chính thay nháp cũ bằng bản mới; không mở lại cả kỳ (8.2) (đề xuất).
- Sau phát hành: cùng thao tác tính lại; Tài chính ghi đảo hóa đơn đã phát hành và tạo nháp mới; tiền đã thu chuyển thành số dư trả thừa và tự trừ vào hóa đơn mới (8.2) (đề xuất).
- Tại mọi thời điểm, mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực (8.2) (đề xuất).
- Mỗi khóa (hợp đồng, kỳ, số lần tính) chỉ được xử lý một lần (8.2 bước 3) (không nhãn).
- Nhân viên không ghi đảo sổ; chỉ quản trị (6.6) (không nhãn; mục có sửa 28/11).
- Mọi nghiệp vụ tiền sinh bút toán trong cùng giao dịch với dữ liệu của nó (7.4) (không nhãn).
- Số dư trả thừa theo hợp đồng, là nợ phải trả, không phải doanh thu (7.4) (đề xuất).
- Một khoản tiền về không bao giờ được ghi nhận hai lần, kể cả sau khi ghi đảo rồi ghi lại (mục 5) (không nhãn).
- Lịch sử từng lần sửa chưa có ở phần 1; riêng tiền thì sổ cái là lịch sử đầy đủ (6.6) (không nhãn).
- Chỉ số mới không nhỏ hơn chỉ số trước vẫn áp dụng khi sửa (7.2) (không nhãn).
- Tính lại và ghi đảo phải đúng với cả hợp đồng trả trước lẫn trả sau, cả hạn đóng cố định lẫn theo ngày bắt đầu hợp đồng: bản tính lại thu đúng tháng tiền thuê và đúng kỳ đọc của hóa đơn gốc, không làm ngày nào bị tính hai lần hoặc bỏ sót. Hóa đơn lẻ của hợp đồng có lịch riêng được tính lại và ghi đảo bằng đúng cơ chế của hóa đơn kỳ (7.2b, 8.2; cài đặt đã chốt, cách tổ chức là đề xuất).
- Sửa lịch đóng tiền không phải là một thao tác sửa sai: nó không đổi hóa đơn đã phát hành, chỉ có hiệu lực từ hóa đơn chưa phát hành kế tiếp, và phần ngày bị trùng hoặc sót được bù trừ bằng một dòng trên hóa đơn đó (7.2b) (đề xuất).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Khoản phải thu của kỳ đã chốt (số lần tính mới) | Cho thuê | Tài chính | Thay hóa đơn nháp, hoặc ghi đảo hóa đơn đã phát hành rồi tạo nháp mới |
| Hóa đơn nháp đã tạo | Tài chính | Thông báo | Mở việc "hóa đơn chờ phát hành" |
| Hóa đơn đã phát hành | Tài chính | Thông báo | Gửi hóa đơn mới cho khách |
| Hóa đơn đã thu đủ / quá hạn | Tài chính | Thông báo | Cập nhật việc cần chú ý |
| Tiền về chưa khớp được | Tài chính | Thông báo | Dòng sao kê quay lại hàng cần đối soát sau khi ghi đảo thanh toán |

Bảng 6.5 không có sự kiện "hóa đơn đã ghi đảo". Xem điểm còn mở 3.

## Ngoại lệ và sửa sai

- **Sự kiện tính lại đến sai thứ tự** (số lần tính 3 đến trước 2): Tài chính giữ bản có số lần tính lớn nhất; bản 2 đến sau bị bỏ qua (6.5, quy tắc thứ tự).
- **Hóa đơn mới nhỏ hơn số đã thu:** phần dư nằm lại ở số dư trả thừa, tự trừ vào hóa đơn kế tiếp, hoặc hoàn cùng cọc khi trả phòng.
- **Hóa đơn mới lớn hơn số đã thu:** sau khi phát hành và trừ số dư, hóa đơn mới ở trạng thái "thu một phần"; hạn đóng xem điểm còn mở 5.
- **Sửa chỉ số của kỳ cũ khi kỳ sau đã chốt:** chỉ số cuối kỳ cũ là chỉ số đầu kỳ sau, nên cả hai kỳ sai. Phải tính lại cả hai. Xem điểm còn mở 6.
- **Khách chuyển khoản theo mã của hóa đơn đã ghi đảo:** không tự khớp, vào hàng cần đối soát.
- **Ghi đảo nhầm:** không "đảo của đảo". Ghi lại nghiệp vụ gốc như một nghiệp vụ mới.
- **Sai ở hóa đơn đầu, hóa đơn cuối, phiếu xử lý cọc, bút toán mở sổ:** bản thiết kế không có đường sửa. Xem điểm còn mở 2.
- **Sai cấu hình phí làm sai nhiều hóa đơn:** sửa cấu hình, rồi tính lại từng hợp đồng; không có tính lại cả kỳ.

## Ví dụ trong dữ liệu mẫu

- Ghi thu tay nhầm: 01/12 15:10 ghi tiền mặt 6.898.000 ₫ cho `HD2611P204` trong khi khách đã chuyển khoản; 01/12 15:25 ghi đảo (Nợ phải thu của khách / Có tiền mặt, 6.898.000 ₫). Cả hai dòng đều nằm lại trên sổ. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 12.
- Nghi trùng, chưa cần ghi đảo: `HD2611P202` ghi tay 03/12, dòng sao kê 6.752.500 ₫ chờ xác nhận là cùng một khoản (mục 6). Xác nhận đúng thì không có bút toán nào thêm.
- Chỉ số bất thường nhưng đúng, không phải tính lại: P.305, 262 kWh (mục 5).
- Dữ liệu mẫu chưa có ca tính lại sau phát hành. Khi dựng dữ liệu thử cần thêm một ca.

## Kiểm thử cần có

- Tính lại trước phát hành: còn đúng một hóa đơn nháp; sổ cái không có dòng nào; bản nháp cũ không phát hành được nữa.
- Tính lại ba lần liên tiếp; ba sự kiện đến theo thứ tự đảo: kết quả cuối là bản số lần tính lớn nhất.
- Phát hành hàng loạt đúng lúc một sự kiện tính lại đến: không có hai hóa đơn còn hiệu lực cho cùng hợp đồng và kỳ (ràng buộc ở cơ sở dữ liệu).
- Tính lại sau phát hành, chưa thu đồng nào: bút toán đảo bằng đúng bút toán phát hành, đổi chỗ Nợ và Có; phải thu của khách về 0 cho hóa đơn cũ.
- Tính lại sau khi thu một phần; sau khi thu đủ: số dư trả thừa bằng đúng số đã thu; tổng tiền mặt và ngân hàng không đổi.
- Hóa đơn mới nhỏ hơn, bằng, lớn hơn số đã thu: trạng thái lần lượt là đã thu đủ còn dư trả thừa, đã thu đủ dư 0, thu một phần.
- Sau mọi ca: tổng Nợ bằng tổng Có trên toàn sổ; số dư phải thu bằng tổng số còn nợ của các hóa đơn còn hiệu lực; số dư tài khoản trả thừa bằng tổng số dư trả thừa các hợp đồng.
- Không có lệnh UPDATE hay DELETE nào chạy được trên bảng bút toán, kể cả từ tài khoản database của dịch vụ (quyền ở mức database).
- Ghi đảo thanh toán: nhân viên bị từ chối (403); quản trị được; đảo hai lần cùng một thanh toán bị từ chối.
- Ghi đảo thanh toán của hóa đơn đã thu đủ và đã quá hạn đóng: hóa đơn quay về quá hạn, việc cần chú ý xuất hiện lại.
- Ghi đảo thanh toán đến từ sao kê: dòng sao kê quay lại "cần đối soát" và nạp lại tệp không tạo dòng thứ hai.
- Tính lại hóa đơn đã bị trừ số dư trả thừa: số dư được trả lại đúng một lần.
- Trang công khai của hóa đơn đã ghi đảo: không còn hiện mã QR.
- Nhân viên bấm tính lại sau phát hành: theo quyết định ở điểm còn mở 1.

## Màn hình liên quan

- [Chốt kỳ và hóa đơn nháp](../man-hinh/03-billing.md) (tính lại), [Đọc đồng hồ](../man-hinh/04-meter.md) (sửa chỉ số)
- [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md) (ghi đảo, lịch sử), [Sổ cái](../man-hinh/29-ledger.md)
- [Thu tiền và đối soát](../man-hinh/10-reconcile.md), [Ghi thu bằng tay](../man-hinh/28-manualpayment.md)
- [Hóa đơn gửi khách](../man-hinh/05-invoice.md), [Trạng thái lỗi và trống](../man-hinh/30-states.md)

## Điểm còn mở

1. Nhân viên có được tính lại sau phát hành không? Thao tác nằm ở Cho thuê, nhưng hệ quả là một bút toán đảo ở Tài chính, mà 6.6 cấm nhân viên ghi đảo sổ. (đề xuất) Cho thuê kiểm tra: kỳ đã phát hành thì chỉ quản trị tính lại. Muốn vậy Cho thuê phải biết kỳ đã phát hành, tức phải nghe "Hóa đơn đã phát hành"; cách khác là sự kiện tính lại mang vai trò người bấm và Tài chính từ chối, nhưng khi đó Cho thuê đã tăng số lần tính. Chọn cách đầu.
2. Sửa hóa đơn đầu, hóa đơn cuối, phiếu xử lý cọc và bút toán mở sổ. 8.2 chỉ tả tính lại cho hóa đơn kỳ. (đề xuất) Dùng chung một cơ chế: khóa (hợp đồng, loại hóa đơn, số lần tính); "loại" là kỳ tháng, hóa đơn đầu, hoặc quyết toán. Quyết toán chỉ tính lại được khi cọc chưa hoàn.
3. Bảng 6.5 thiếu sự kiện "Hóa đơn đã ghi đảo" và "Thanh toán đã ghi đảo". Không có chúng, Thông báo vẫn nhắc khách trả một hóa đơn đã hủy, và việc quá hạn không đóng hoặc không mở lại. (đề xuất) Thêm cả hai; hoặc gộp thành một sự kiện "Hóa đơn được tạo, sửa" mang toàn bộ trạng thái và số phiên bản, đúng kiểu 6.5 khuyên.
4. Hóa đơn thay thế dùng mã chuyển khoản và đường link mới hay giữ của hóa đơn cũ? Khách có thể đã lưu mã QR cũ. (đề xuất) Mã mới (thêm hậu tố số lần tính, vẫn trong 19 ký tự); đường link cũ chuyển hướng sang hóa đơn thay thế và nói rõ hóa đơn cũ đã hủy.
5. Hạn đóng của hóa đơn thay thế. (đề xuất) Giữ hạn cũ nếu còn ít nhất 3 ngày; nếu không, ngày phát hành lại cộng 3 ngày. Lịch nhắc tính lại từ hạn mới.
6. Sửa chỉ số của kỳ cũ khi kỳ sau đã chốt. (đề xuất) Cho thuê tự đánh dấu các kỳ sau của hợp đồng đó là "cần tính lại" và người vận hành bấm từng kỳ theo thứ tự thời gian; không tự phát sự kiện dây chuyền.
7. Cách ghi bút toán khi ghi đảo hóa đơn đã thu tiền. 8.2 chỉ nói "tiền đã thu chuyển thành số dư trả thừa". (đề xuất) Hai bút toán: đảo toàn bộ bút toán phát hành (Nợ doanh thu / Có phải thu), rồi chuyển phần đã thu (Nợ phải thu / Có tiền khách trả thừa). Thanh toán gốc giữ nguyên, không ghi đảo.
8. Ghi đảo có giới hạn thời gian hay khóa sổ theo tháng không? Phần 3 sẽ lập bảng kê cho chủ nhà từ sổ cái; ghi đảo vào tháng đã lập bảng kê sẽ làm bảng kê cũ sai. (đề xuất) Bút toán đảo luôn ghi vào ngày hôm nay, không ghi lùi; khóa sổ để phần 3 thiết kế.
9. Có bắt buộc nhập lý do khi ghi đảo và tính lại sau phát hành không? (đề xuất) Bắt buộc, lưu trên bút toán đảo, hiện ở màn Sổ cái.
10. Số hóa đơn (số chính thức, 7.4) của bản thay thế là số mới hay giữ số cũ? Liên quan nghĩa vụ hóa đơn điện tử chưa xác minh (mục 10). (đề xuất) Số mới, có trường trỏ về hóa đơn bị thay.
11. Tính lại một hóa đơn sau khi lịch đóng tiền của hợp đồng đã được sửa: dùng lịch nào? 7.2b chỉ nói lịch mới có hiệu lực từ hóa đơn chưa phát hành kế tiếp. (đề xuất) Mỗi lần tính lưu lại lịch đã dùng (tháng tiền thuê, kỳ đọc, hạn đóng); bản tính lại dùng đúng các giá trị đó, không đọc lại lịch hiện tại của hợp đồng.
12. Nhập nhầm lịch đóng tiền khi tạo hợp đồng, phát hiện sau khi hóa đơn đầu hoặc vài hóa đơn tháng đã phát hành. Sửa lịch chỉ có hiệu lực về sau, nên các hóa đơn cũ vẫn theo lịch sai. (đề xuất) Không có thao tác "áp lịch lùi về trước"; quản trị sửa lịch, hệ thống bù trừ ở hóa đơn kế tiếp, và nếu cần thì tính lại từng hóa đơn cũ bằng tay.
