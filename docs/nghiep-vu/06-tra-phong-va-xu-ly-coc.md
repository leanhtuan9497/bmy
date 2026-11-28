# 6. Trả phòng và xử lý cọc

Nguồn: bản thiết kế mục 8.5, 7.2, 7.2b, 7.4, 6.5, 6.8, 11b (mục 6) · Dịch vụ: Cho thuê, Tài chính, Thông báo; Bảo trì và Tài sản cập nhật bản sao · Màn hình: Báo trả phòng, Biên bản trả phòng, Quyết toán trả phòng

## Mục đích

Kết thúc một hợp đồng cho sạch: biết ngày ra, có biên bản trả phòng so với lúc nhận, tính hết các khoản còn lại, trừ vào cọc, hoàn phần dư, rồi đóng hợp đồng. Phòng trống ngay từ hôm sau ngày ra, không chờ hoàn cọc.

## Ai tham gia

- Khách: báo trả phòng, ký biên bản, nhận lại cọc hoặc đóng thêm.
- Người vận hành: ghi nhận báo trả, lập biên bản, nhập bồi thường, chốt quyết toán, chuyển tiền hoàn cọc.
- Cho thuê: tính quyết toán, đóng dòng lịch, đổi trạng thái hợp đồng.
- Tài chính: hóa đơn cuối, phiếu xử lý cọc, bút toán.
- Thông báo: việc "cọc chờ hoàn".

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: khách báo trả phòng, hoặc hợp đồng hết hạn và khách không ở tiếp ([05](05-gia-han-va-tang-gia.md)).
- Xong: hợp đồng "đã kết thúc" sau khi Tài chính báo cọc đã xử lý xong.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Người vận hành | Ghi nhận báo trả phòng và ngày ra | Cho thuê: hợp đồng "đã báo kết thúc", ngày ra | "Hợp đồng được tạo, sửa" |
| 2 | Người vận hành, khách | Ngày ra: lập biên bản trả phòng theo từng hạng mục của biên bản nhận phòng, chụp ảnh, đọc chỉ số cuối; xem nhận và trả cạnh nhau; khách ký; biên bản khóa | Cho thuê: biên bản loại "trả phòng", lần đọc đồng hồ cuối | Không |
| 3 | Cho thuê | Tính quyết toán: điện nước đến ngày ra, tiền thuê chia theo ngày nếu tháng cuối không trọn, phí của tháng cuối. Dòng tiền thuê tùy hợp đồng trả trước hay trả sau, xem "Tiền thuê trong quyết toán" bên dưới | Cho thuê: bản quyết toán (chưa chốt) | Không |
| 4 | Người vận hành | Nhập các khoản bồi thường (theo biên bản), xem lại | Cho thuê: dòng bồi thường | Không |
| 5 | Người vận hành, Cho thuê | Chốt quyết toán. Trong **một giao dịch**: đóng dòng lịch ở ngày ra, hợp đồng sang "chờ xử lý cọc", ghi sự kiện vào bảng chờ gửi | Cho thuê: dòng lịch, hợp đồng, bảng chờ gửi | "Quyết toán trả phòng đã chốt" |
| 6 | Tài chính | Tạo hóa đơn cuối từ các khoản nhận được và phiếu xử lý cọc: cọc − số còn nợ (kể cả hóa đơn cũ chưa trả) − bồi thường; cộng số dư trả thừa nếu có | Tài chính: hóa đơn cuối, biến động cọc "trừ" kèm lý do, bút toán Nợ cọc đang giữ / Có phải thu | Không (xem điểm còn mở 7) |
| 7 | Thông báo | Tạo việc "cọc chờ hoàn" | Việc cần chú ý | Không |
| 8a | Người vận hành | **Còn dư:** chuyển tiền cho khách ngoài hệ thống, rồi ghi nhận đã hoàn | Tài chính: biến động cọc "hoàn", bút toán Nợ cọc đang giữ / Có ngân hàng hoặc tiền mặt | "Cọc đã xử lý xong" |
| 8b | Khách, người vận hành | **Cọc không đủ:** khách đóng phần thiếu, ghi nhận theo [04](04-thu-tien-va-doi-soat.md) | Tài chính: thanh toán, bút toán | "Cọc đã xử lý xong" khi đủ |
| 9 | Cho thuê | Nhận sự kiện, hợp đồng sang "đã kết thúc" | Cho thuê: hợp đồng | "Hợp đồng được tạo, sửa" |
| 10 | Thông báo, Bảo trì | Đóng việc "cọc chờ hoàn"; đường link báo sự cố của hợp đồng hết hiệu lực sau 30 ngày | Việc cần chú ý, bản sao | Không |

### Tiền thuê trong quyết toán (bước 3)

Quyết toán thu tiền thuê của **những ngày đã ở mà chưa lên hóa đơn nào**, tính đến ngày ra. Hệ quả theo lịch đóng tiền của hợp đồng (7.2b):

| Hợp đồng | Tiền thuê tháng cuối trong quyết toán |
|---|---|
| Trả trước | Thường **không có**: tháng cuối đã nằm trong hóa đơn tháng trước đó. Ra đúng ngày cuối của tháng tiền thuê thì quyết toán không có dòng tiền thuê (như P.201 trong dữ liệu mẫu). Ra giữa tháng đã trả trọn: xem điểm còn mở 1 |
| Trả sau | **Có**: tiền thuê từ đầu tháng tiền thuê cuối đến ngày ra, chia theo ngày nếu không trọn. Nếu hóa đơn thu tháng liền trước chưa đến ngày phát hành thì tháng đó cũng dồn vào quyết toán |

Hạn đóng cố định hay theo ngày bắt đầu hợp đồng chỉ đổi ranh giới của "tháng cuối": tháng dương lịch, hoặc tháng tính từ ngày bắt đầu (16 đến 15). Số ngày chia là số ngày của tháng tiền thuê đó.

Điện, nước và phí luôn tính đến ngày ra, giống nhau ở cả hai kiểu. Sau khi chốt quyết toán, hợp đồng không còn hóa đơn tháng nào được lập nữa, kể cả hóa đơn lẻ chưa đến ngày phát hành.

## Sơ đồ trạng thái

Hợp đồng (7.2):

```
có hiệu lực ──ghi nhận báo trả phòng──> đã báo kết thúc
đã báo kết thúc ──chốt quyết toán (đóng dòng lịch ở ngày ra)──> chờ xử lý cọc
chờ xử lý cọc ──"cọc đã xử lý xong" từ Tài chính──> đã kết thúc
```

- Phòng: có người đến hết ngày ra; trống từ hôm sau. Việc này xảy ra ở bước chốt quyết toán, **không** ở bước hoàn cọc.
- Cọc (7.4), theo các biến động: nhận → trừ (kèm lý do, có thể nhiều lần) → hoàn. Số cọc đang giữ là tổng nhận trừ tổng trừ và hoàn.
- Biên bản trả phòng: đang soạn → đã ký (khóa).

## Quy tắc phải giữ

- Quyết toán gồm điện nước đến ngày ra, tiền thuê chia theo ngày nếu tháng cuối không trọn, bồi thường nhập tay (8.5 bước 3) (không nhãn).
- Quyết toán phải đúng với cả hợp đồng trả trước lẫn trả sau, cả hạn đóng cố định lẫn theo ngày bắt đầu hợp đồng: nó chỉ thu tiền thuê của những ngày đã ở mà chưa lên hóa đơn nào. Trả trước thì tháng cuối thường đã thu rồi; trả sau thì quyết toán thu tiền thuê tháng cuối đến ngày ra. Cộng mọi hóa đơn và quyết toán, mỗi ngày ở được tính tiền thuê đúng một lần (7.2b, 8.5; cài đặt đã chốt, cách tổ chức là đề xuất).
- Chốt quyết toán, đóng dòng lịch ở ngày ra, chuyển "chờ xử lý cọc" và ghi sự kiện nằm trong cùng một giao dịch (8.5 bước 4) (không nhãn; mục có sửa 28/11).
- Phòng trống từ hôm sau ngày ra, không chờ hoàn cọc (8.5 bước 4) (không nhãn; mục có sửa 28/11).
- Cho thuê tính; Tài chính tạo hóa đơn cuối và phiếu xử lý cọc từ kết quả đó (8.5 bước 5; phân vai ở 6.3 là đề xuất).
- Cọc trừ số còn nợ và bồi thường, còn lại hoàn; thiếu thì khách đóng thêm (8.5 bước 5) (không nhãn).
- Hợp đồng chỉ sang "đã kết thúc" khi Cho thuê nhận "cọc đã xử lý xong" từ Tài chính (8.5 bước 6, 6.5) (không nhãn; mục có sửa 28/11).
- Số dư trả thừa hoàn cùng với cọc khi hợp đồng kết thúc (7.4) (đề xuất).
- Tiền cọc không bao giờ là doanh thu. Phần cọc bị trừ vào nợ làm giảm "cọc đang giữ" và "phải thu"; doanh thu sinh từ hóa đơn cuối, không từ cọc (mục 5, 7.4) (không nhãn).
- Mỗi lần trừ cọc có lý do (7.4) (không nhãn).
- Biên bản bàn giao: ảnh theo khu vực có dấu thời gian, khách ký trên màn hình, khóa sau khi ký, so sánh nhận và trả cạnh nhau (11b mục 6) (đã chốt).
- Tháng không trọn chia theo số ngày ở trên số ngày của tháng; khoản theo đồng hồ tính lượng thực tế, ngưỡng bậc không chia (8.2) (đề xuất).
- Đường link báo sự cố theo hợp đồng hết hiệu lực 30 ngày sau khi hợp đồng kết thúc (6.8) (đề xuất).
- Mọi nghiệp vụ tiền sinh bút toán trong cùng giao dịch; sai thì ghi đảo (7.4, mục 5) (không nhãn).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng được tạo, sửa | Cho thuê | Thông báo, Bảo trì, Tài sản | Bản sao biết trạng thái mới; Tài sản biết phòng hết bị ràng buộc |
| Quyết toán trả phòng đã chốt | Cho thuê | Tài chính, Thông báo | Tài chính tạo hóa đơn cuối và phiếu xử lý cọc; Thông báo tạo việc "cọc chờ hoàn" |
| Cọc đã xử lý xong (đã hoàn, hoặc khách đã đóng đủ phần thiếu) | Tài chính | Cho thuê, Thông báo | Cho thuê chuyển hợp đồng sang "đã kết thúc"; Thông báo đóng việc "cọc chờ hoàn" |

## Ngoại lệ và sửa sai

- **Cọc vừa đủ, không dư không thiếu:** không có gì để hoàn hay thu. Xem điểm còn mở 6.
- **Khách không đóng phần thiếu:** hợp đồng nằm mãi ở "chờ xử lý cọc"; phòng vẫn cho thuê lại được vì lịch đã đóng. Xem điểm còn mở 8.
- **Khách ra sớm hoặc muộn hơn ngày đã báo:** sửa ngày ra trước khi chốt quyết toán. Ra muộn mà phòng đã có hợp đồng kế tiếp thì ràng buộc chống chồng chặn.
- **Khách đổi ý, ở lại:** bản thiết kế không có đường quay lại "có hiệu lực". Xem điểm còn mở 4.
- **Khách không ký biên bản:** xem điểm còn mở 5.
- **Quyết toán sai sau khi đã chốt:** bản thiết kế không có đường sửa. Xem [12](12-sua-sai-va-ghi-dao.md).
- **Hoàn cọc ghi nhầm số tiền:** ghi đảo biến động hoàn rồi ghi lại; chỉ quản trị (6.6).
- **Hợp đồng nhập từ [02](02-nhap-hop-dong-dang-chay.md):** có thể không có biên bản nhận phòng để so.

## Ví dụ trong dữ liệu mẫu

- P.201, Bùi Gia Huy: báo trả 31/10/2026, ra 30/11/2026. Quyết toán: điện 265 kWh 645.000 + nước 14 m³ 238.000 + phí dịch vụ tháng 11 300.000 + bồi thường rèm 350.000 = hóa đơn cuối `HDC2611P201` 1.533.000 ₫. Cọc 6.000.000 − 1.533.000 = hoàn 4.467.000 ₫. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 7.
- P.201 có chỉ số ngày 25/11 nhưng không có hóa đơn kỳ 11; mọi thứ dồn vào quyết toán (mục 5).
- Bút toán: hóa đơn cuối và trừ cọc cùng lúc 30/11 11:20 (mục 12).
- Tại 04/12 hợp đồng đang "chờ xử lý cọc", phòng trống từ 01/12, việc "cọc chờ hoàn" còn mở (mục 11).

## Kiểm thử cần có

- Chốt quyết toán: dòng lịch đóng đúng ngày ra; kích hoạt hợp đồng mới bắt đầu hôm sau thành công ngay, dù cọc chưa hoàn.
- Chốt quyết toán lỗi giữa chừng: hợp đồng vẫn "đã báo kết thúc", lịch chưa đóng, không có sự kiện.
- Chốt hai lần đồng thời: một hóa đơn cuối, một phiếu xử lý cọc.
- Sự kiện "quyết toán đã chốt" đến hai lần: không trừ cọc hai lần.
- Cọc lớn hơn nợ (hoàn); bằng nợ; nhỏ hơn nợ (khách đóng thêm); cọc bằng 0.
- Có hóa đơn kỳ cũ chưa trả: được trừ vào cọc; hóa đơn đó thành "đã thu đủ" và rời danh sách quá hạn.
- Có số dư trả thừa: cộng vào số hoàn.
- Bậc thang cho kỳ dài hơn một tháng (26/10–30/11): ngưỡng bậc không nhân lên.
- Ra giữa tháng: tiền thuê và phí cố định chia theo ngày; ra ngày cuối tháng: không chia; ra ngày 1.
- Hợp đồng trả trước ra đúng ngày cuối của tháng đã trả: quyết toán không có dòng tiền thuê. Hợp đồng trả sau ra cùng ngày đó: quyết toán có trọn tiền thuê tháng cuối.
- Hợp đồng trả sau ra giữa tháng: tiền thuê từ đầu tháng tiền thuê đến ngày ra, chia theo ngày; tháng liền trước chưa lên hóa đơn thì cũng nằm trong quyết toán, không sót, không trùng với hóa đơn đã phát hành.
- Hợp đồng đóng theo ngày bắt đầu (tháng tiền thuê 16–15) ra ngày 15, ngày 20 và ngày 10: ranh giới tháng cuối và số ngày chia theo tháng tiền thuê của hợp đồng, không theo tháng dương lịch.
- Chốt quyết toán khi hóa đơn lẻ của hợp đồng chưa đến ngày phát hành: sau đó không hóa đơn tháng nào được lập cho hợp đồng.
- Bút toán: tổng "cọc đang giữ" của hợp đồng về 0 sau khi hoàn; doanh thu không chứa đồng cọc nào ngoài phần đã thành hóa đơn cuối.
- "Cọc đã xử lý xong" đến trước khi Cho thuê xử lý xong bước 5 (sai thứ tự): hợp đồng cuối cùng vẫn "đã kết thúc".
- Biên bản trả phòng đã ký: không sửa được; chỉ số cuối không nhỏ hơn chỉ số kỳ trước.
- Đường link báo sự cố: còn dùng được ở ngày thứ 30 sau kết thúc, hết ở ngày thứ 31.
- Tài sản: phòng không ngừng dùng được khi hợp đồng "chờ xử lý cọc" hoặc ngược lại, theo quyết định ở [10](10-tai-san-va-chu-nha.md).

## Màn hình liên quan

- [Báo trả phòng](../man-hinh/33-moveoutnotice.md)
- [Biên bản trả phòng, so sánh nhận và trả](../man-hinh/12-handover.md), [Biên bản bàn giao trên điện thoại](../man-hinh/31-handovermobile.md)
- [Quyết toán trả phòng](../man-hinh/13-settlement.md)
- [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md), [Sổ cái](../man-hinh/29-ledger.md), [Lịch phòng](../man-hinh/06-timeline.md)

## Điểm còn mở

1. Khách ra giữa tháng khi đã trả trước trọn tháng (chỉ xảy ra với hợp đồng trả trước). 8.5 chỉ nói "chia theo ngày" và 7.2b không nói thêm. (đề xuất) Hóa đơn cuối có một dòng âm "hoàn tiền thuê những ngày không ở", cộng vào số hoàn cọc; chủ dự án quyết có áp dụng khi khách ra trước hạn không.
2. Trả phòng trước hạn hợp đồng có bị phạt hoặc mất cọc không? Bản thiết kế im lặng. (đề xuất) Hệ thống không tự phạt; người vận hành nhập một dòng "phạt trả trước hạn" vào quyết toán như một khoản bồi thường; điều khoản nằm trong mẫu hợp đồng.
3. Hóa đơn kỳ của hợp đồng "đã báo kết thúc". (đề xuất) Ngày ra không sau cuối tháng chứa ngày chốt: không lập hóa đơn kỳ, dồn vào quyết toán (dữ liệu mẫu làm vậy). Ngày ra ở tháng sau: lập hóa đơn kỳ bình thường, tiền thuê tháng sau chia theo ngày đến ngày ra. Cần ghi thành quy tắc ở Cho thuê. Cách này viết cho bộ mặc định (trả trước, tháng dương lịch). Với hợp đồng trả sau hoặc có lịch riêng, 7.2b không nói hóa đơn tháng nào còn được lập sau khi đã báo trả phòng. (đề xuất) Hóa đơn nào đến ngày phát hành trước ngày ra thì vẫn lập, tiền thuê không vượt quá ngày ra; phần còn lại dồn vào quyết toán.
4. Hủy báo trả phòng. (đề xuất) Cho quay lại "có hiệu lực" khi chưa chốt quyết toán; sau khi chốt thì phải làm hợp đồng mới.
5. Chốt quyết toán có đòi biên bản trả phòng đã ký không? (đề xuất) Đòi biên bản đã khóa; khách vắng mặt thì người vận hành khóa với ghi chú "khách không ký", ảnh vẫn là bằng chứng.
6. Cọc vừa đủ, hoặc số hoàn bằng 0. (đề xuất) Tài chính tự phát "cọc đã xử lý xong" ngay khi tạo phiếu.
7. Hóa đơn cuối có đi qua nháp và phát hành không? (đề xuất) Phát hành ngay khi nhận sự kiện, vì người vận hành đã xem ở bước chốt quyết toán; nó vẫn phát "Hóa đơn đã phát hành" để khách nhận bản kê.
8. Khách không đóng phần thiếu. Không có đường xóa nợ. (đề xuất) Thêm thao tác "ghi nhận không thu được" của quản trị: ghi đảo phần phải thu vào một tài khoản chi phí nợ khó đòi, rồi phát "cọc đã xử lý xong".
9. Báo trước bao nhiêu ngày? Dữ liệu mẫu dùng 30 ngày, bản thiết kế không nêu. (đề xuất) Không ràng buộc trong hệ thống; ghi ngày báo để đối chiếu với hợp đồng.
10. Hình thức và chứng từ hoàn cọc. (đề xuất) Ghi hình thức, thời điểm, ảnh chứng từ chuyển khoản; dòng tiền ra tương ứng trong sao kê không cần khớp ở phần 1.
