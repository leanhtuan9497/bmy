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
| 1 | Người vận hành | Ghi nhận báo trả phòng và ngày ra; hệ thống lưu ngày báo để đối chiếu, không ràng buộc số ngày báo trước (Q-24). Ngày ra được phép sau ngày kết thúc: dòng lịch lùi theo trong cùng giao dịch, chịu ràng buộc chống chồng (Q-26) | Cho thuê: hợp đồng "đã báo kết thúc", ngày ra, ngày báo | "Hợp đồng được tạo, sửa" |
| 2 | Người vận hành, khách | Ngày ra: lập biên bản trả phòng theo từng hạng mục của biên bản nhận phòng, chụp ảnh, đọc chỉ số cuối; xem nhận và trả cạnh nhau; khách ký; biên bản khóa. Khách vắng mặt thì người vận hành khóa với ghi chú "khách không ký" (Q-29, Q-48) | Cho thuê: biên bản loại "trả phòng", lần đọc đồng hồ cuối | Không |
| 3 | Cho thuê | Tính quyết toán: tiền thuê từ T + 1 đến ngày ra; điện nước của mọi kỳ chưa lên hóa đơn và của đoạn cuối đến ngày ra; phí của các tháng chưa tính đến tháng chứa ngày ra. Xem "Quyết toán gồm gì" bên dưới | Cho thuê: bản tính quyết toán (chưa chốt) | Không |
| 4 | Người vận hành | Nhập các khoản bồi thường (theo biên bản) và các dòng nhập tay; nếu khách ra trước hạn thì tự quyết có thêm dòng "hoàn" hoặc dòng "phạt" (Q-24); xem lại | Cho thuê: dòng bồi thường, dòng nhập tay | Không |
| 5 | Người vận hành, Cho thuê | Chốt quyết toán. Bị chặn khi biên bản trả phòng chưa khóa, hoặc khi hợp đồng còn bản tính kỳ đã tạo mà chưa phát hành (Q-29); cũng bị chặn khi thiếu chỉ số trả phòng của một đồng hồ đang dùng, hoặc khi kỳ đang mở đã có chỉ số của hợp đồng, bất kể ngày đọc (đề xuất, kế hoạch 2d việc 6 và đợt sửa sau rà soát toàn nhánh); hoặc khi chỉ số không tính được: nhỏ hơn mốc trước, thiếu đơn giá tại ngày ra, các đoạn không nối nhau (đề xuất, kế hoạch 2d việc 7). Màn quyết toán liệt kê các điều kiện còn chặn, và cảnh báo không chặn khi còn hóa đơn kỳ bị đánh dấu "cần tính lại" (phán quyết R11, mặc định của nhóm xây); lúc chốt hệ thống kiểm lại tất cả. Trong **một giao dịch**: lưu bản tính quyết toán (kể cả khi không có dòng nào, Q-36), đánh dấu các khoản phát sinh nó đã thu, đóng dòng lịch ở ngày ra, hợp đồng sang "chờ xử lý cọc", ghi sự kiện vào bảng chờ gửi | Cho thuê: dòng lịch, hợp đồng, bảng chờ gửi | "Khoản phải thu đã tính" loại quyết toán, có cờ "phát hành ngay"; "Hợp đồng được tạo, sửa" mang trạng thái "chờ xử lý cọc" |
| 6 | Tài chính | Tạo hóa đơn cuối từ các dòng nhận được, phát hành ngay không qua bước nháp (Q-29), và phiếu xử lý cọc: cọc − số còn nợ (kể cả hóa đơn cũ chưa trả) − bồi thường; cộng số dư trả thừa nếu có | Tài chính: hóa đơn cuối "đã phát hành", biến động cọc "trừ" kèm lý do, bút toán Nợ cọc đang giữ / Có phải thu | "Hóa đơn đã phát hành" |
| 7 | Thông báo | Mở việc "cọc chờ hoàn" khi bản sao hợp đồng sang "chờ xử lý cọc" (Q-36) | Việc cần chú ý | Không |
| 8a | Người vận hành | **Còn dư:** chuyển tiền cho khách ngoài hệ thống, rồi ghi nhận đã hoàn | Tài chính: biến động cọc "hoàn", bút toán Nợ cọc đang giữ / Có ngân hàng hoặc tiền mặt | "Cọc đã xử lý xong" |
| 8b | Khách, người vận hành | **Cọc không đủ:** khách đóng phần thiếu, ghi nhận theo [04](04-thu-tien-va-doi-soat.md) | Tài chính: thanh toán, bút toán | "Cọc đã xử lý xong" khi đủ |
| 9 | Cho thuê | Nhận sự kiện, hợp đồng "chờ xử lý cọc" sang "đã kết thúc", lưu ngày cọc xử lý xong (kế hoạch 2d việc 8). Hợp đồng đã "đã kết thúc": không làm gì. Không có hợp đồng hay hợp đồng ở trạng thái khác: bỏ qua, ghi cảnh báo (chỉ mã), không báo lỗi | Cho thuê: hợp đồng (trạng thái, ngày kết thúc thật) | "Hợp đồng được tạo, sửa" mang trạng thái "đã kết thúc" |
| 10 | Thông báo, Bảo trì | Đóng việc "cọc chờ hoàn"; đường link báo sự cố của hợp đồng hết hiệu lực sau 30 ngày | Việc cần chú ý, bản sao | Không |

### Quyết toán gồm gì (bước 3 và 4)

Một quy tắc cho cả hợp đồng trả trước lẫn trả sau (Q-29; quyết định 29/11). Với ngày ra X và T là ngày cuối cùng đã tính tiền thuê:

- **Tiền thuê** từ T + 1 đến X, tức những ngày đã ở mà chưa nằm trong bản tính nào; tháng không trọn thì chia theo ngày, mỗi tháng tiền thuê một dòng. Nếu T ≥ X thì không có dòng tiền thuê.
- **Điện nước** của mọi kỳ chưa lên hóa đơn, và của đoạn từ lần đọc gần nhất đến chỉ số ngày ra. Mỗi kỳ và đoạn cuối là **một nhóm dòng riêng**, tính bậc thang riêng với ngưỡng đầy đủ; ngưỡng bậc không chia theo ngày (Q-16; chủ dự án duyệt 29/11).
- **Phí** của các tháng chưa tính đến tháng chứa X; tháng chứa X chia theo ngày.
- **Bồi thường** và các dòng nhập tay (hoàn, phạt, điều chỉnh). Hoàn, phạt, điều chỉnh có lý do; bồi thường dựa vào biên bản, không bắt buộc lý do.
- **Khoản phát sinh** chưa lên hóa đơn kỳ nào, của kỳ đã chốt lẫn kỳ còn mở. Mỗi khoản lên đúng một bản tính: khoản đã lên hóa đơn kỳ thì quyết toán không lấy lại; khoản quyết toán đã lấy được đánh dấu lúc chốt, kỳ chốt sau không thu lại, và không sửa, không xóa được nữa (đề xuất, kế hoạch 2d việc 7).

Dòng nhập tay (kế hoạch 2d việc 6): bốn loại, dấu số tiền theo loại. Bồi thường và phạt là số dương; hoàn là số âm; điều chỉnh khác 0, âm hay dương đều được. Hoàn, phạt, điều chỉnh bắt buộc lý do. Bồi thường không bắt buộc lý do, vì biên bản đã ghi, và có thể gắn với một hạng mục của biên bản. Mỗi dòng tối đa ±1.000.000.000.000 ₫. Thêm, sửa, xóa được khi quyết toán chưa chốt. Sau khi chốt (kế hoạch 2d việc 7): chỉ quản trị sửa được, bản tính quyết toán bị đánh dấu "cần tính lại", quản trị tính lại kèm lý do (Q-30, Q-39). Sửa chỉ số mà quyết toán đã dùng (kỳ dồn vào quyết toán, hay lần đọc làm mốc của đoạn cuối) cũng đánh dấu quyết toán "cần tính lại"; quyết toán đã phát hành thì chỉ quản trị sửa được (đề xuất, việc 7 vòng sửa 1). Hợp đồng đã kết thúc: không sửa dòng, không tính lại quyết toán được nữa (409; phán quyết R8, đề xuất). Hủy báo trả xóa mọi dòng nhập tay (phán quyết R7 của nhóm xây, kế hoạch 2d việc 7, chờ chủ dự án duyệt; thay cách "dòng còn lại khi hủy" của việc 6): dòng hoàn tính cho ngày ra cũ không được lặng lẽ hiện lại ở lần báo trả sau.

Xem trước quyết toán chỉ tính, không ghi gì. Cách tính điện nước:

- Mỗi lần đọc kỳ chưa lên hóa đơn của một kỳ **đã chốt** được tính đúng một lần.
- Đoạn cuối bắt đầu từ lần đọc kỳ gần nhất, không từ mốc cũ hơn. Nếu chưa có lần đọc kỳ nào thì bắt đầu từ lần đọc nhận phòng.
- Các đoạn của một đồng hồ phải nối nhau. Nếu không nối, hay chỉ số nhỏ hơn mốc trước, hay đoạn cuối có lượng dùng mà không có đơn giá tại ngày ra, thì hệ thống không tính: màn quyết toán hiện điều kiện chặn tương ứng (không có dòng nào), chốt bị từ chối (phán quyết R6, kế hoạch 2d việc 7; đề xuất).

Ví dụ P.201: điện 540.000 + 70.000 = 610.000 ₫, không bao giờ 645.000 ₫.

Hệ quả theo lịch đóng tiền của hợp đồng (7.2b):

| Hợp đồng | Tiền thuê trong quyết toán |
|---|---|
| Trả trước | Thường **không có**: tháng cuối đã nằm trong hóa đơn kỳ trước đó. Ra đúng ngày cuối của tháng tiền thuê thì quyết toán không có dòng tiền thuê (như P.201 trong dữ liệu mẫu). Ra giữa tháng đã trả trọn: T > X, quyết toán không có dòng tiền thuê và hệ thống **không tự hoàn**; xem "Trả phòng trước hạn" bên dưới |
| Trả sau | **Có**: tiền thuê từ T + 1 đến ngày ra, chia theo ngày nếu tháng không trọn. Ví dụ giá 6.000.000, ra 10/12, tháng 11 đã thu ở hóa đơn kỳ 11: quyết toán thu 01/12–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.484 ₫, phí tháng 12 = 300.000 × 10 ÷ 31 = 96.774 ₫, cộng điện nước |

Kiểu ngày cố định hay theo ngày bắt đầu chỉ đổi ranh giới của tháng tiền thuê: tháng dương lịch, hoặc tháng tính từ ngày bắt đầu (16 đến 15). Số ngày chia là số ngày của tháng tiền thuê đó. Phí thì luôn chia theo tháng dương lịch (Q-14).

Sau khi chốt quyết toán, hợp đồng không còn bản tính kỳ nào.

### Hóa đơn kỳ của hợp đồng đã báo trả phòng

Quy tắc này chủ dự án duyệt ngày 29/11 (Q-23). Với hợp đồng "đã báo kết thúc" có ngày ra X:

- Kỳ N **bỏ qua** hợp đồng khi T ≥ X (tiền thuê đã tính đến ngày ra), hoặc khi X trước ngày phát hành của hóa đơn kỳ N. Mọi khoản còn lại (điện nước, phí của kỳ đó) dồn vào quyết toán và trừ vào cọc.
- Ngược lại, kỳ lập hóa đơn bình thường, tiền thuê không vượt X.
- Phòng vẫn phải có chỉ số của kỳ thì kỳ mới chốt được, dù hợp đồng không có hóa đơn kỳ (Q-22).
- Báo trả (hay sửa ngày ra) sau khi kỳ đã chốt mà hóa đơn kỳ **chưa phát hành**: hóa đơn đó tự tính lại, phí tháng chia đến X (hủy báo trả thì trọn trở lại); điện nước giữ. **Tiền thuê đã tính giữ nguyên**, kể cả các ngày sau X, ở mọi hóa đơn (chưa hay đã phát hành, hóa đơn đầu hay hóa đơn kỳ): màn quyết toán hiện số ngày đã tính tiền mà không ở và số gợi ý hoàn, người vận hành quyết (Q-24). Hóa đơn đã phát hành mà sẽ khác đi chỉ được đánh dấu "cần tính lại". Tiền thuê của một hợp đồng luôn là một khoảng liền từ ngày bắt đầu đến ngày cuối đã tính, ngày đó không bao giờ lùi (phán quyết R3 của nhóm xây, kế hoạch 2d việc 2, vòng sửa 2; thay cách "cắt tiền thuê về ngày ra" của vòng sửa 1, vì cách đó có thể làm mất hẳn tiền thuê của một khoảng ngày khi hủy báo trả). Quyết toán không tự sửa hóa đơn kỳ đã phát hành đó: xem trước quyết toán cảnh báo `PERIOD_RECEIVABLE_NEEDS_RECALC` nêu kỳ, người vận hành tính lại hóa đơn đó hoặc thêm dòng điều chỉnh (phán quyết R11).

Ví dụ: P.201 ra 30/11, T = 30/11, nên không có hóa đơn kỳ 11. Nếu P.201 ra 10/12: hóa đơn kỳ 11 thu 01/12–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.484 ₫, cộng điện nước kỳ 11 và phí tháng 11. Hợp đồng trả sau ra 30/11: ngày ra sau ngày phát hành 26/11 và T = 31/10 < X, nên kỳ 11 thu tiền thuê tháng 11; quyết toán còn điện nước 26/11–30/11.

Chốt quyết toán bị chặn khi hợp đồng còn bản tính kỳ đã tạo mà chưa phát hành; người vận hành phát hành nó trước, sớm hơn ngày phát hành cũng được (Q-29).

### Trả phòng trước hạn: phạt và hoàn tiền thuê

Quy tắc này chủ dự án duyệt ngày 29/11 (Q-24):

- Hệ thống **không** tự tính phạt và **không** tự hoàn tiền thuê đã thu cho những ngày không ở.
- Màn quyết toán hiện một dòng thông tin: "đã thu tiền thuê đến T, ra ngày X, N ngày chưa ở, chia theo ngày là Y ₫".
- Y tính theo đúng các dòng tiền thuê đã thu. Mỗi dòng có phần ngày sau X thì lấy giá ghi trên dòng đó, nhân với số ngày sau X, chia cho số ngày của tháng tiền thuê, làm tròn một lần cho mỗi dòng. Không lấy giá đầu tháng (phán quyết R5 của nhóm xây, kế hoạch 2d việc 6).
- Ví dụ: hợp đồng gia hạn giữa tháng nên tháng 5/2027 có hai dòng, 01–15/05 giá 6.000.000 và 16–31/05 giá 6.300.000. Khách ra 20/05: Y = 6.300.000 × 11 ÷ 31 = 2.235.484 ₫.
- Người vận hành bấm "thêm dòng hoàn" (số điền sẵn Y, sửa được) hoặc "thêm dòng phạt"; cả hai bắt buộc lý do.
- Không ràng buộc số ngày báo trước; hệ thống lưu ngày báo để đối chiếu với hợp đồng.

Ví dụ: khách thuê 6.000.000 đã đóng tháng 12, ra 10/12. Màn quyết toán gợi ý hoàn 21 ngày = 6.000.000 × 21 ÷ 31 = 4.064.516 ₫, nhưng không tự thêm dòng nào.

## Sơ đồ trạng thái

Hợp đồng (7.2):

```
có hiệu lực ──ghi nhận báo trả phòng──> đã báo kết thúc
đã báo kết thúc ──hủy báo trả phòng (khi quyết toán chưa chốt)──> có hiệu lực
đã báo kết thúc ──chốt quyết toán (đóng dòng lịch ở ngày ra)──> chờ xử lý cọc
chờ xử lý cọc ──"cọc đã xử lý xong" từ Tài chính──> đã kết thúc
```

- Phòng: có người đến hết ngày ra; trống từ hôm sau. Việc này xảy ra ở bước chốt quyết toán, **không** ở bước hoàn cọc.
- Cọc (7.4), theo các biến động: nhận → trừ (kèm lý do, có thể nhiều lần) → hoàn. Số cọc đang giữ là tổng nhận trừ tổng trừ và hoàn.
- Biên bản trả phòng: đang soạn → đã khóa (sau khi khách ký, hoặc người vận hành khóa với ghi chú "khách không ký").

## Quy tắc phải giữ

- Quyết toán gồm điện nước đến ngày ra, tiền thuê chia theo ngày nếu tháng cuối không trọn, bồi thường nhập tay (8.5 bước 3) (không nhãn). Cụ thể: tiền thuê từ T + 1 đến ngày ra; điện nước của mọi kỳ chưa lên hóa đơn và đoạn cuối; phí của các tháng chưa tính đến tháng chứa ngày ra, chia ngày; bồi thường và dòng nhập tay. Một quy tắc cho cả trả trước lẫn trả sau (8.5; Q-29; quyết định 29/11).
- Điện nước trong quyết toán: mỗi kỳ chưa lên hóa đơn và đoạn từ lần đọc gần nhất đến ngày ra là một nhóm dòng riêng, tính bậc thang riêng với ngưỡng đầy đủ (8.2, 8.5; Q-16; chủ dự án duyệt 29/11).
- Hợp đồng đã báo trả phòng mà tiền thuê đã tính đến ngày ra, hoặc ngày ra trước ngày phát hành của hóa đơn kỳ, thì không có hóa đơn kỳ đó; mọi khoản còn lại dồn vào quyết toán (8.5; Q-23; chủ dự án duyệt 29/11).
- Trả phòng trước hạn: hệ thống không tự phạt và không tự hoàn tiền thuê đã thu; màn quyết toán chỉ hiện số gợi ý, người vận hành tự thêm dòng "hoàn" hoặc "phạt" kèm lý do. Không ràng buộc số ngày báo trước; ngày báo được lưu (8.5; Q-24; chủ dự án duyệt 29/11).
- Quyết toán phải đúng với cả hợp đồng trả trước lẫn trả sau, cả kiểu ngày cố định lẫn theo ngày bắt đầu: nó chỉ thu tiền thuê của những ngày đã ở mà chưa lên hóa đơn nào. Trả trước thì tháng cuối thường đã thu rồi; trả sau thì quyết toán thu tiền thuê tháng cuối đến ngày ra. Cộng mọi hóa đơn và quyết toán, mỗi ngày ở được tính tiền thuê đúng một lần (7.2b, 8.5; Q-12, Q-29; quyết định 29/11).
- Chốt quyết toán bị chặn khi biên bản trả phòng chưa khóa, hoặc khi hợp đồng còn bản tính kỳ đã tạo mà chưa phát hành (8.5 bước 4; Q-29; quyết định 29/11). Cũng bị chặn khi thiếu chỉ số trả phòng của một đồng hồ đang dùng, hoặc khi kỳ đang mở đã có chỉ số của hợp đồng, bất kể ngày đọc (8.5 bước 4; đề xuất, kế hoạch 2d việc 6 và đợt sửa sau rà soát toàn nhánh), hoặc khi chỉ số không tính được: nhỏ hơn mốc, thiếu đơn giá tại ngày ra, đoạn không nối (8.5 bước 4; đề xuất, kế hoạch 2d việc 7).
- Bản tính kỳ của hợp đồng bị đánh dấu "cần tính lại" (ví dụ hóa đơn kỳ đã phát hành với phí trọn tháng, rồi báo trả giữa tháng đó) không chặn chốt quyết toán; màn quyết toán chỉ cảnh báo, nêu các kỳ (8.5 bước 4; phán quyết R11, mặc định của nhóm xây; chủ dự án quyết có thành điều kiện chặn không).
- Mỗi khoản phát sinh lên đúng một bản tính, hóa đơn kỳ hoặc quyết toán; khoản quyết toán đã thu không sửa, không xóa được nữa (8.5 bước 4; đề xuất, kế hoạch 2d việc 7).
- Hủy báo trả xóa các dòng nhập tay của quyết toán chưa chốt (8.5; phán quyết R7, đề xuất của nhóm xây, kế hoạch 2d việc 7).
- Biên bản trả phòng đã khóa thì không hủy được báo trả; biên bản trả phòng chỉ khóa được khi hợp đồng còn "đã báo trả". Hủy được thì bỏ các chỉ số trả phòng và ảnh đồng hồ của chúng; biên bản trả phòng nháp được giữ để lần báo trả sau dùng lại (sửa ngày lập, nhập lại chỉ số) (8.5; phán quyết R10, đề xuất của nhóm xây, đợt sửa sau rà soát toàn nhánh 2d; chờ chủ dự án duyệt).
- Dữ liệu quyết toán đã dùng bị sửa sau khi chốt: quyết toán chỉ bị đánh dấu cần tính lại; đã phát hành thì chỉ quản trị sửa (8.5; Q-30, Q-39; đề xuất, việc 7 vòng sửa 1). Hợp đồng đã kết thúc thì quyết toán không tính lại được (8.5; phán quyết R8, đề xuất).
- Dòng nhập tay của quyết toán: bồi thường, phạt dương; hoàn âm; điều chỉnh khác 0; hoàn, phạt, điều chỉnh bắt buộc lý do (Q-24; quy tắc dấu là đề xuất của kế hoạch 2d).
- Chốt quyết toán, đóng dòng lịch ở ngày ra, chuyển "chờ xử lý cọc" và ghi sự kiện nằm trong cùng một giao dịch (8.5 bước 4) (không nhãn; mục có sửa 28/11).
- Sau khi chốt quyết toán, hợp đồng không còn bản tính kỳ nào (8.5 bước 4; Q-29; quyết định 29/11).
- Hóa đơn cuối được phát hành ngay khi Tài chính nhận, không qua bước nháp (8.5 bước 5; Q-29; quyết định 29/11).
- Phòng trống từ hôm sau ngày ra, không chờ hoàn cọc (8.5 bước 4) (không nhãn; mục có sửa 28/11).
- Hủy báo trả phòng được khi quyết toán chưa chốt: hợp đồng về "có hiệu lực", ngày ra bị xóa; kỳ đã bỏ qua trong lúc đó được thu bù ở kỳ kế tiếp. Sau khi chốt quyết toán thì phải làm hợp đồng mới (Q-27; quyết định 29/11).
- Ngày ra được phép sau ngày kết thúc của hợp đồng; dòng lịch lùi đến ngày ra trong cùng giao dịch, chịu ràng buộc chống chồng, và quyết toán thu các ngày thêm theo giá của giai đoạn cuối (Q-26; quyết định 29/11).
- Cho thuê tính; Tài chính tạo hóa đơn cuối và phiếu xử lý cọc từ kết quả đó (8.5 bước 5; phân vai ở 6.3 là đề xuất).
- Cọc trừ số còn nợ và bồi thường, còn lại hoàn; thiếu thì khách đóng thêm (8.5 bước 5) (không nhãn).
- Hợp đồng chỉ sang "đã kết thúc" khi Cho thuê nhận "cọc đã xử lý xong" từ Tài chính (8.5 bước 6, 6.5) (không nhãn; mục có sửa 28/11). Chỉ từ "chờ xử lý cọc"; ngày cọc xử lý xong được lưu trên hợp đồng; tin trùng hay tin đến sau khi đã kết thúc không đổi gì; tin cho hợp đồng không có hay ở trạng thái khác bị bỏ qua kèm cảnh báo, không báo lỗi; tin hỏng hay thiếu ngày sang hàng đợi lỗi sau 3 lần thử (kế hoạch 2d việc 8; cách xử lý tin lạ là mặc định của nhóm xây, phán quyết R9). Ngày cọc xử lý xong trước ngày ra hay sau hôm nay, hoặc quyết toán còn đánh dấu cần tính lại: vẫn kết thúc, kèm cảnh báo chỉ có mã (kế hoạch 2d việc 9; mặc định của nhóm xây).
- Số dư trả thừa hoàn cùng với cọc khi hợp đồng kết thúc (7.4) (đề xuất).
- Tiền cọc không bao giờ là doanh thu. Phần cọc bị trừ vào nợ làm giảm "cọc đang giữ" và "phải thu"; doanh thu sinh từ hóa đơn cuối, không từ cọc (mục 5, 7.4) (không nhãn).
- Mỗi lần trừ cọc có lý do (7.4) (không nhãn).
- Biên bản bàn giao: ảnh theo khu vực có dấu thời gian, khách ký trên màn hình, khóa sau khi ký, so sánh nhận và trả cạnh nhau (11b mục 6) (đã chốt). Khách không ký thì người vận hành khóa với ghi chú "khách không ký"; bổ sung sau khi khóa bằng phụ lục (Q-48; quyết định 29/11).
- Tháng không trọn chia theo số ngày ở trên số ngày của tháng, đếm cả ngày đầu lẫn ngày cuối, làm tròn nửa lên; khoản theo đồng hồ tính lượng thực tế, ngưỡng bậc không chia (8.2) (đề xuất; cách đếm và làm tròn theo Q-11, chủ dự án duyệt 29/11).
- Quyền (6.6; Q-39; chủ dự án duyệt 29/11): nhân viên báo trả, hủy báo trả, lập biên bản, tính và chốt quyết toán được; tính lại quyết toán đã chốt chỉ quản trị làm.
- Đường link báo sự cố theo hợp đồng hết hiệu lực 30 ngày sau khi hợp đồng kết thúc (6.8) (đề xuất).
- Mọi nghiệp vụ tiền sinh bút toán trong cùng giao dịch; sai thì ghi đảo (7.4, mục 5) (không nhãn).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng được tạo, sửa (kèm trạng thái, ngày ra) | Cho thuê | Thông báo, Bảo trì, Tài sản | Bản sao biết trạng thái mới; Tài sản biết phòng hết bị ràng buộc; Thông báo mở việc "cọc chờ hoàn" khi hợp đồng sang "chờ xử lý cọc" |
| Khoản phải thu đã tính, loại quyết toán (`leasing.receivable.calculated.v1`; các dòng, cờ "phát hành ngay") | Cho thuê | Tài chính | Tạo hóa đơn cuối, phát hành ngay, và phiếu xử lý cọc |
| Hóa đơn đã phát hành | Tài chính | Cho thuê, Thông báo | Cho thuê biết bản tính kỳ nào của hợp đồng đã phát hành, để kiểm điều kiện chốt quyết toán (Q-35); Thông báo gửi bản kê cho khách |
| Cọc đã xử lý xong (đã hoàn, hoặc khách đã đóng đủ phần thiếu) | Tài chính | Cho thuê, Thông báo | Cho thuê chuyển hợp đồng sang "đã kết thúc"; Thông báo đóng việc "cọc chờ hoàn" |

## Ngoại lệ và sửa sai

- **Cọc vừa đủ, không dư không thiếu:** không có gì để hoàn hay thu. Xem điểm còn mở 6.
- **Khách không đóng phần thiếu:** hợp đồng nằm mãi ở "chờ xử lý cọc"; phòng vẫn cho thuê lại được vì lịch đã đóng. Xem điểm còn mở 8.
- **Khách ra sớm hoặc muộn hơn ngày đã báo:** sửa ngày ra trước khi chốt quyết toán. Ra muộn mà phòng đã có hợp đồng kế tiếp thì ràng buộc chống chồng chặn.
- **Khách ra trước hạn, đã đóng tiền thuê cho những ngày không ở:** hệ thống không tự hoàn, không tự phạt; người vận hành thêm dòng "hoàn" hoặc "phạt" theo thỏa thuận, kèm lý do (Q-24).
- **Khách đổi ý, ở lại:** hủy báo trả phòng khi quyết toán chưa chốt; hợp đồng về "có hiệu lực", ngày ra bị xóa, kỳ đã bỏ qua được thu bù ở kỳ kế tiếp; các dòng nhập tay của quyết toán bị xóa (R7, đề xuất); các chỉ số trả phòng bị bỏ, biên bản trả phòng nháp được giữ (R10, đề xuất). Biên bản trả phòng đã khóa thì không hủy được: khách đã trả phòng; ở tiếp thì chốt quyết toán rồi làm hợp đồng mới (R10). Đã chốt quyết toán thì làm hợp đồng mới (Q-27).
- **Khách không ký biên bản:** người vận hành khóa biên bản với ghi chú "khách không ký"; ảnh vẫn là bằng chứng (Q-29, Q-48).
- **Còn hóa đơn kỳ nháp chưa phát hành khi chốt quyết toán:** chốt bị chặn; phát hành hóa đơn đó trước, sớm hơn ngày phát hành cũng được (Q-29).
- **Khách chưa vào ở mà hủy sau khi kích hoạt:** báo trả với ngày ra bằng ngày bắt đầu; xem [01](01-khach-moi-vao.md) (Q-28).
- **Quyết toán sai sau khi đã chốt:** tính lại bản tính quyết toán bằng đúng cơ chế số lần tính của hóa đơn kỳ (Q-06); chỉ quản trị làm, bắt buộc lý do (Q-30, Q-39). Phần của Tài chính (ghi đảo hóa đơn cuối, phiếu xử lý cọc) xem [12](12-sua-sai-va-ghi-dao.md).
- **Hoàn cọc ghi nhầm số tiền:** ghi đảo biến động hoàn rồi ghi lại; chỉ quản trị (6.6).
- **Hợp đồng nhập từ [02](02-nhap-hop-dong-dang-chay.md):** có thể không có biên bản nhận phòng để so, trừ khi đã lập biên bản "bổ sung" sau khi nhập (Q-33).

## Ví dụ trong dữ liệu mẫu

- P.201, Bùi Gia Huy: báo trả 31/10/2026, ra 30/11/2026. Quyết toán (Q-16, mỗi kỳ một nhóm dòng): điện kỳ 11 đến lần đọc 25/11 230 kWh 540.000 + điện đoạn cuối 26/11–30/11 35 kWh 70.000 + nước 12 m³ 204.000 và 2 m³ 34.000 + phí dịch vụ tháng 11 300.000 + bồi thường rèm 350.000 = hóa đơn cuối `HDC2611P201` 1.498.000 ₫. Cọc 6.000.000 − 1.498.000 = hoàn 4.502.000 ₫. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 7.
- P.201 có chỉ số ngày 25/11 nhưng không có hóa đơn kỳ 11, vì T = 30/11 đã bằng ngày ra (Q-23); mọi thứ dồn vào quyết toán (mục 5).
- Bút toán: hóa đơn cuối và trừ cọc cùng lúc 30/11 11:20 (mục 12).
- Tại 04/12 hợp đồng đang "chờ xử lý cọc", phòng trống từ 01/12, việc "cọc chờ hoàn" còn mở (mục 11).

## Kiểm thử cần có

- Chốt quyết toán: dòng lịch đóng đúng ngày ra; kích hoạt hợp đồng mới bắt đầu hôm sau thành công ngay, dù cọc chưa hoàn.
- Chốt quyết toán lỗi giữa chừng: hợp đồng vẫn "đã báo kết thúc", lịch chưa đóng, không có sự kiện.
- Chốt hai lần đồng thời: một hóa đơn cuối, một phiếu xử lý cọc.
- Sự kiện khoản phải thu loại quyết toán đến hai lần: không trừ cọc hai lần. Hóa đơn cuối được phát hành ngay, không có bản nháp.
- Chốt quyết toán khi biên bản trả phòng chưa khóa: bị từ chối. Khóa với ghi chú "khách không ký" rồi chốt: được.
- Xem trước quyết toán liệt kê đủ các điều kiện chặn (biên bản, chỉ số trả phòng, bản tính kỳ chưa phát hành, kỳ đang mở có chỉ số của hợp đồng bất kể ngày đọc) và các cảnh báo không chặn, và không ghi gì; dòng hoàn dương, dòng phạt hay điều chỉnh thiếu lý do bị từ chối; lần đọc kỳ chưa lên hóa đơn cộng đoạn cuối không tính một kWh hai lần.
- Chốt quyết toán khi hợp đồng còn bản tính kỳ chưa phát hành: bị từ chối; phát hành hóa đơn đó (kể cả sớm hơn ngày phát hành) rồi chốt: được. Sau khi chốt, kỳ kế tiếp không tạo bản tính nào cho hợp đồng.
- Hợp đồng đã báo trả: ra 30/11 với T = 30/11 thì kỳ 11 không có hóa đơn kỳ, điện nước và phí tháng 11 nằm ở quyết toán; ra 10/12 thì kỳ 11 thu 01/12–10/12 = 1.935.484 ₫ và quyết toán chỉ còn đoạn cuối; hợp đồng trả sau ra 30/11 thì kỳ 11 thu tiền thuê tháng 11.
- Trả trước hạn (đã đóng tháng 12, ra 10/12, giá 6.000.000): quyết toán không tự có dòng hoàn hay dòng phạt; dòng thông tin báo 21 ngày chưa ở, gợi ý 4.064.516 ₫; thêm dòng hoàn hoặc dòng phạt thiếu lý do bị từ chối.
- Hủy báo trả khi quyết toán chưa chốt: hợp đồng về "có hiệu lực", ngày ra bị xóa; kỳ đã bỏ qua được thu bù ở kỳ kế tiếp. Hủy báo trả sau khi chốt quyết toán: bị từ chối.
- Hủy báo trả khi biên bản trả phòng đã khóa: bị từ chối, không đổi gì. Hủy khi biên bản còn nháp có chỉ số: chỉ số trả phòng và ảnh của chúng bị bỏ, biên bản còn nháp; kỳ sau chốt với chỉ số cao hơn, báo trả lại, nhập lại chỉ số trên biên bản cũ, khóa: xem trước không còn điều kiện chặn, đoạn cuối đi từ chỉ số kỳ mới nhất. Khóa biên bản trả phòng khi hợp đồng không còn "đã báo trả" (kể cả khi hủy báo trả chạy cùng lúc): bị từ chối (R10).
- Kỳ đang mở có chỉ số của hợp đồng đọc sau ngày ra: chặn chốt; kỳ đó chốt xong thì chốt quyết toán được, và tính lại ngay ra đúng kết quả cũ (số lần tính không đổi).
- Hóa đơn kỳ đã phát hành bị đánh dấu cần tính lại sau khi báo trả: xem trước quyết toán có cảnh báo nêu kỳ đó, không có điều kiện chặn mới (R11).
- Ngày ra sau ngày kết thúc: dòng lịch lùi đến ngày ra; chồng hợp đồng kế tiếp thì bị từ chối; quyết toán thu các ngày thêm theo giá của giai đoạn cuối.
- Cọc lớn hơn nợ (hoàn); bằng nợ; nhỏ hơn nợ (khách đóng thêm); cọc bằng 0.
- Có hóa đơn kỳ cũ chưa trả: được trừ vào cọc; hóa đơn đó thành "đã thu đủ" và rời danh sách quá hạn.
- Có số dư trả thừa: cộng vào số hoàn.
- Điện từ 26/10 đến ngày ra 30/11 không gộp thành một lần tính: kỳ 11 (đến lần đọc 25/11) và đoạn cuối (26/11–30/11) là hai nhóm dòng, mỗi nhóm tính bậc từ đầu với ngưỡng đầy đủ, ngưỡng không chia theo ngày. Ca mẫu: 230 kWh và 35 kWh cho 540.000 + 70.000 = 610.000 ₫; tổng không lớn hơn so với gộp.
- Ra giữa tháng: tiền thuê và phí cố định chia theo ngày; ra ngày cuối tháng: không chia; ra ngày 1.
- Hợp đồng trả trước ra đúng ngày cuối của tháng đã trả: quyết toán không có dòng tiền thuê. Hợp đồng trả sau ra cùng ngày đó: quyết toán có trọn tiền thuê tháng cuối.
- Hợp đồng trả sau ra giữa tháng: tiền thuê từ T + 1 đến ngày ra, chia theo ngày; tháng liền trước chưa có bản tính thì cũng nằm trong quyết toán, không sót, không trùng với hóa đơn đã phát hành. Ca mẫu: giá 6.000.000, ra 10/12, tháng 11 đã thu ở kỳ 11: tiền thuê 1.935.484 ₫, phí tháng 12 là 96.774 ₫.
- Hợp đồng đóng theo ngày bắt đầu (tháng tiền thuê 16–15) ra ngày 15, ngày 20 và ngày 10: ranh giới tháng cuối và số ngày chia theo tháng tiền thuê của hợp đồng, không theo tháng dương lịch.
- Bút toán: tổng "cọc đang giữ" của hợp đồng về 0 sau khi hoàn; doanh thu không chứa đồng cọc nào ngoài phần đã thành hóa đơn cuối.
- "Cọc đã xử lý xong" đến khi hợp đồng còn "đã báo kết thúc" (trước khi Cho thuê chốt quyết toán), hay cho hợp đồng chưa có: tin bị bỏ qua kèm một dòng cảnh báo chỉ có mã, không lỗi, không thử lại, không sang hàng đợi lỗi; hợp đồng giữ nguyên trạng thái (test `settledForNoticeGivenContractIsIgnoredWithWarn`, `unknownContractIsIgnoredWithWarn`). Đây là phán quyết R9 của kế hoạch 2d (mặc định của nhóm xây, chủ dự án chưa duyệt; chủ dự án có thể muốn đưa tin đó vào hàng đợi lỗi thay vì bỏ). Hôm nay thứ tự sai không xảy ra được: Tài chính chỉ lập phiếu xử lý cọc sau khi nhận bản tính quyết toán, mà Cho thuê chỉ gửi bản tính đó (qua bảng chờ gửi) sau khi giao dịch chốt đã xong. **Yêu cầu cho kế hoạch 3:** "phát lại toàn bộ" của Tài chính phải phát lại "cọc đã xử lý xong" cho mọi cọc đã xử lý, để một tin đã bị bỏ vì đến sớm được nhận lại khi hợp đồng đã "chờ xử lý cọc".
- "Cọc đã xử lý xong" với ngày trước ngày ra hay sau hôm nay, hoặc khi quyết toán còn đánh dấu cần tính lại: hợp đồng vẫn "đã kết thúc" (Tài chính giữ sự thật về cọc), kèm một dòng cảnh báo chỉ có mã để người vận hành đối chiếu (kế hoạch 2d việc 9; mặc định của nhóm xây).
- "Cọc đã xử lý xong" gửi hai lần (cùng mã tin), hay một tin khác đến sau khi hợp đồng đã kết thúc: hợp đồng đổi đúng một lần, ngày kết thúc thật giữ ngày của tin đầu, một sự kiện "Hợp đồng được tạo, sửa" (kế hoạch 2d việc 8).
- Biên bản trả phòng đã ký: không sửa được; chỉ số cuối không nhỏ hơn chỉ số kỳ trước.
- Đường link báo sự cố: còn dùng được ở ngày thứ 30 sau kết thúc, hết ở ngày thứ 31.
- Tài sản: phòng không ngừng dùng được khi hợp đồng "đã báo kết thúc"; ngừng dùng được khi hợp đồng đã sang "chờ xử lý cọc", vì phòng đã trống (Q-47; xem [10](10-tai-san-va-chu-nha.md)).
- Quyền: nhân viên báo trả, hủy báo trả, chốt quyết toán được; tính lại quyết toán đã chốt bị từ chối (403), quản trị thì được và phải nhập lý do.

## Màn hình liên quan

- [Báo trả phòng](../man-hinh/33-moveoutnotice.md)
- [Biên bản trả phòng, so sánh nhận và trả](../man-hinh/12-handover.md), [Biên bản bàn giao trên điện thoại](../man-hinh/31-handovermobile.md)
- [Quyết toán trả phòng](../man-hinh/13-settlement.md)
- [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md), [Sổ cái](../man-hinh/29-ledger.md), [Lịch phòng](../man-hinh/06-timeline.md)

## Điểm còn mở

Các điểm 1, 2, 3, 4, 5, 7, 9 đã có lời đáp trong [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md). Các điểm 6, 8, 10 thuộc Tài chính, để kế hoạch 3 chốt. Số thứ tự giữ nguyên để các tham chiếu dạng `06#3` không lệch.

1. **Đã chốt (Q-24; chủ dự án duyệt 29/11):** khách ra giữa tháng khi đã trả trước trọn tháng: hệ thống không tự hoàn tiền thuê những ngày không ở. Màn quyết toán hiện số ngày chưa ở và số tiền nếu chia theo ngày; người vận hành bấm "thêm dòng hoàn" (số điền sẵn, sửa được), bắt buộc lý do. Không có dòng âm tự sinh như đề xuất cũ.
2. **Đã chốt (Q-24; chủ dự án duyệt 29/11):** hệ thống không tự phạt khi trả phòng trước hạn; người vận hành bấm "thêm dòng phạt" vào quyết toán, bắt buộc lý do. Điều khoản phạt nằm trong hợp đồng giấy.
3. **Đã chốt (Q-23, chủ dự án duyệt 29/11; Q-29, quyết định 29/11):** kỳ bỏ qua hợp đồng "đã báo kết thúc" khi T ≥ ngày ra, hoặc ngày ra trước ngày phát hành của hóa đơn kỳ đó; mọi khoản còn lại dồn vào quyết toán. Ngược lại kỳ lập hóa đơn bình thường, tiền thuê không vượt ngày ra. Một quy tắc cho mọi lịch đóng tiền, thay cho đề xuất cũ "ngày ra không sau cuối tháng chứa ngày chốt". Quyết toán thu tiền thuê từ T + 1 đến ngày ra.
4. **Đã chốt (Q-27; quyết định 29/11):** hủy báo trả phòng được khi quyết toán chưa chốt: hợp đồng về "có hiệu lực", ngày ra bị xóa, kỳ đã bỏ qua được thu bù ở kỳ kế tiếp. Sau khi chốt quyết toán thì phải làm hợp đồng mới.
5. **Đã chốt (Q-29, Q-48; quyết định 29/11):** chốt quyết toán đòi biên bản trả phòng đã khóa; khách vắng mặt thì người vận hành khóa với ghi chú "khách không ký", ảnh vẫn là bằng chứng.
6. Cọc vừa đủ, hoặc số hoàn bằng 0. (đề xuất) Tài chính tự phát "cọc đã xử lý xong" ngay khi tạo phiếu. *(Thuộc Tài chính; để kế hoạch 3 chốt.)*
7. **Đã chốt (Q-29; quyết định 29/11):** hóa đơn cuối không đi qua nháp; Tài chính phát hành ngay khi nhận sự kiện (cờ "phát hành ngay"), vì người vận hành đã xem ở bước chốt quyết toán. Nó vẫn phát "Hóa đơn đã phát hành" để khách nhận bản kê.
8. Khách không đóng phần thiếu. Không có đường xóa nợ. (đề xuất) Thêm thao tác "ghi nhận không thu được" của quản trị: ghi đảo phần phải thu vào một tài khoản chi phí nợ khó đòi, rồi phát "cọc đã xử lý xong". *(Thuộc Tài chính; để kế hoạch 3 chốt.)*
9. **Đã chốt (Q-24; chủ dự án duyệt 29/11):** không ràng buộc số ngày báo trước trong hệ thống; hệ thống lưu ngày báo để đối chiếu với hợp đồng.
10. Hình thức và chứng từ hoàn cọc. (đề xuất) Ghi hình thức, thời điểm, ảnh chứng từ chuyển khoản; dòng tiền ra tương ứng trong sao kê không cần khớp ở phần 1. *(Thuộc Tài chính; để kế hoạch 3 chốt.)*
