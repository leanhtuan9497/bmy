# 3. Chu kỳ hàng tháng

Nguồn: bản thiết kế mục 8.2, 7.2, 7.2b, 7.3, 7.4, 6.5, 6.7, 6.8, 11b (mục 3, 4) · Dịch vụ: Cho thuê, Tài chính, Thông báo · Màn hình: Đọc đồng hồ, Chốt kỳ và hóa đơn nháp, Chi tiết hóa đơn, Hóa đơn gửi khách

## Mục đích

Mỗi tháng, mỗi cơ sở: đọc đồng hồ, chốt kỳ, tính tiền từng hợp đồng, tạo hóa đơn nháp, xem lại, phát hành, gửi khách, nhắc, và đánh dấu quá hạn. Mỗi hợp đồng mỗi kỳ có đúng một hóa đơn còn hiệu lực, không thiếu, không trùng.

Chu kỳ gồm hai thứ tách nhau (7.2b):

- **Kỳ đọc đồng hồ** thuộc về **cơ sở**: một ngày đọc cho cả tòa (mặc định ngày 25), vì người vận hành đi đọc một lượt. Chốt kỳ là chốt chỉ số và khoản phát sinh của kỳ đó.
- **Lịch đóng tiền** thuộc về **hợp đồng**: hạn đóng, ngày phát hành, tiền thuê trả trước hay trả sau, tháng tiền thuê tính thế nào. Cơ sở giữ bộ mặc định; khi tạo hợp đồng, hệ thống chép bộ mặc định vào hợp đồng và cho sửa riêng ([11](11-cau-hinh-phi-va-lich-nhac.md)).

Thu tiền nằm ở [04](04-thu-tien-va-doi-soat.md). Sửa sai nằm ở [12](12-sua-sai-va-ghi-dao.md). Cấu hình phí và ngày nằm ở [11](11-cau-hinh-phi-va-lich-nhac.md).

## Ai tham gia

- Người vận hành: đọc đồng hồ tại phòng bằng điện thoại, nhập khoản phát sinh, chốt kỳ, xem lại, phát hành.
- Cho thuê: giữ chỉ số, kỳ, cấu hình phí; tính "khách nợ gì và vì sao".
- Tài chính: tạo hóa đơn, ghi sổ, chuyển quá hạn.
- Thông báo: gửi hóa đơn, nhắc theo lịch, giữ các việc cần chú ý.
- Khách: nhận đường link, xem hóa đơn.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: đến ngày đọc đồng hồ của cơ sở (mặc định ngày 25). Với hợp đồng có lịch đóng tiền riêng, phần hóa đơn bắt đầu khi đến ngày phát hành của hợp đồng đó.
- Xong: mọi hợp đồng được tính của kỳ có hóa đơn đã phát hành; phần còn lại (thu, nhắc, quá hạn) chạy tiếp cho đến khi thu đủ.

Mặc định của mỗi cơ sở (8.2, 7.2b): đọc đồng hồ ngày 25; lịch đóng tiền mặc định là ngày cố định, hạn đóng ngày 5, trả trước, phát hành trước hạn 9 ngày (bản thiết kế ghi là ngày 26 tháng trước; xem điểm còn mở 17), tháng tiền thuê là tháng dương lịch.

## Các bước

Các bước dưới đây tả **trường hợp mặc định**: mọi hợp đồng của cơ sở dùng bộ lịch đóng tiền mặc định, nên mọi hóa đơn đến ngày phát hành cùng lúc, ngay sau ngày đọc. Hợp đồng có lịch riêng: xem mục "Hợp đồng có lịch đóng tiền riêng" bên dưới.

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Cho thuê (việc định kỳ mỗi giờ) | Thấy hôm nay là ngày đọc và kỳ của cơ sở chưa được nhắc | Cho thuê: kỳ ở trạng thái "mở" | "Đến ngày đọc đồng hồ" |
| 2 | Thông báo | Mở việc "đọc đồng hồ" và "chốt kỳ" | Việc cần chú ý | Không |
| 3 | Người vận hành | Nhập chỉ số từng đồng hồ trên điện thoại, kèm ảnh. Hệ thống từ chối chỉ số nhỏ hơn lần trước (trừ khi ghi rõ thay đồng hồ) và cảnh báo chỉ số bất thường ngay khi nhập | Cho thuê: lần đọc (đồng hồ, ngày, chỉ số, ảnh, người đọc) | Không |
| 4 | Người vận hành | Nhập khoản phát sinh một lần cho hợp đồng nào có (sửa chữa do khách, phụ thu) | Cho thuê: khoản phát sinh của kỳ | Không |
| 5 | Người vận hành | Chốt kỳ. Bị chặn nếu còn phòng đang có hợp đồng mà thiếu chỉ số bắt buộc | Cho thuê: kỳ "đã chốt" | "Kỳ đã chốt" (kèm số hợp đồng đã tính) |
| 6 | Cho thuê | Tính các khoản của từng hợp đồng, cùng giao dịch với việc chốt | Cho thuê: kết quả tính, bảng chờ gửi | "Khoản phải thu của kỳ đã chốt", mỗi hợp đồng một sự kiện, khóa (hợp đồng, kỳ, số lần tính), kèm hạn đóng do Cho thuê tính từ lịch đóng tiền của hợp đồng |
| 7 | Tài chính | Tạo hóa đơn nháp cho từng khóa; đếm và so với số hợp đồng Cho thuê báo, lệch thì tạo việc cần chú ý | Tài chính: hóa đơn "nháp" (chưa có bút toán) | "Hóa đơn nháp đã tạo" |
| 8 | Thông báo | Đóng việc "đọc đồng hồ", "chốt kỳ"; mở việc "hóa đơn chờ phát hành" | Việc cần chú ý | Không |
| 9 | Người vận hành | Xem lại từng hóa đơn nháp; cảnh báo chỉ số bất thường hiện lại ở đây. Sai thì sửa và tính lại ([12](12-sua-sai-va-ghi-dao.md)) | Tùy | Tùy |
| 10 | Người vận hành, Tài chính | Phát hành hàng loạt. Tài chính gán số hóa đơn, mã công khai, ghi hạn đóng đã nhận từ Cho thuê (không tự suy ra), chụp tên khách và tên phòng, ghi bút toán, tự trừ số dư trả thừa của hợp đồng | Tài chính: hóa đơn "đã phát hành", bút toán Nợ phải thu / Có doanh thu | "Hóa đơn đã phát hành" |
| 11 | Thông báo | Gửi đường link cho khách có email; đóng việc "hóa đơn chờ phát hành". Với Zalo: người vận hành bấm sao chép tin nhắn và tự gửi | Thông báo: lịch sử gửi | Không |
| 12 | Thông báo (việc định kỳ) | Nhắc theo lịch: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày; không nhắc hóa đơn đã thu đủ | Lịch sử nhắc | Không |
| 13 | Tài chính (việc định kỳ) | Qua hạn đóng mà chưa thu đủ: chuyển quá hạn | Hóa đơn "quá hạn" | "Hóa đơn quá hạn" |

### Hóa đơn kỳ gồm gì

Một hóa đơn tháng (8.2, 7.2b) gồm hai phần:

- **Tiền thuê** theo lịch đóng tiền của hợp đồng: trả trước thì là tháng tiền thuê sắp ở, trả sau thì là tháng tiền thuê vừa ở. "Tháng tiền thuê" là tháng dương lịch, hoặc tháng tính từ ngày bắt đầu hợp đồng (ví dụ 16 tháng này đến 15 tháng sau).
- **Điện, nước và các phí** của kỳ đọc đồng hồ gần nhất đã chốt mà chưa lên hóa đơn nào. Phần này luôn thu sau khi dùng, dù tiền thuê trả trước hay trả sau.

Ví dụ với bộ mặc định (trả trước, tháng dương lịch), hóa đơn kỳ 11/2026: tiền thuê tháng 12, điện nước 26/10–25/11, phí dịch vụ tháng 11. Cùng hợp đồng đó nếu trả sau: tiền thuê tháng 11, điện nước và phí như trên.

### Hợp đồng có lịch đóng tiền riêng

Khi một hợp đồng không dùng bộ mặc định của cơ sở (7.2b):

- Đọc đồng hồ và chốt kỳ không đổi: phòng của hợp đồng vẫn được đọc cùng ngày với cả cơ sở, và kỳ vẫn không chốt được khi phòng đó thiếu chỉ số (bước 1 đến 5).
- Hóa đơn của hợp đồng **không** được lập cùng đợt với các hợp đồng dùng bộ mặc định. Nó được lập lẻ khi đến **ngày phát hành của chính nó** (hạn đóng trừ số ngày phát hành trước hạn), rồi đi qua cùng các bước 6 đến 13: tính, hóa đơn nháp, xem lại, phát hành, gửi, nhắc, quá hạn.
- Hóa đơn lẻ gồm tiền thuê của tháng tiền thuê tương ứng, cộng điện, nước, phí của **kỳ đọc gần nhất đã chốt mà chưa lên hóa đơn nào**. Ví dụ hợp đồng vào ngày 16/11, đóng theo ngày bắt đầu, trả trước, tháng tiền thuê tính từ ngày bắt đầu, phát hành trước hạn 9 ngày: hóa đơn hạn 16/12 phát hành 07/12, gồm tiền thuê 16/12–15/01 và điện nước của kỳ 11 (đọc và chốt 25/11).
- Mỗi hợp đồng mỗi tháng vẫn chỉ một hóa đơn; mỗi kỳ đọc của một hợp đồng chỉ lên đúng một hóa đơn.
- Màn chốt kỳ hiện các hóa đơn theo ngày phát hành, để người vận hành thấy hóa đơn lẻ nào sắp đến ngày và hóa đơn nào đang chờ xem lại.
- Lịch nhắc và việc chuyển quá hạn tính theo hạn đóng của từng hóa đơn, nên không đổi.
- **Đổi lịch giữa chừng:** chỉ có hiệu lực từ hóa đơn chưa phát hành kế tiếp. Nếu việc đổi làm một khoảng ngày bị tính hai lần hoặc bị bỏ sót, hóa đơn đó có một dòng riêng tính bù hoặc trừ theo ngày, ghi rõ khoảng ngày.

Việc định kỳ nào lập hóa đơn lẻ, và hóa đơn lẻ thuộc kỳ nào: xem điểm còn mở 13 và 14.

### Tính từng khoản

| Kiểu tính (7.3) | Trọn tháng | Tháng không trọn (8.2) |
|---|---|---|
| Tiền thuê (lấy từ giá thuê theo giai đoạn) | Giá tháng | × số ngày ở ÷ số ngày của tháng |
| Cố định mỗi tháng | Số tiền cố định | × số ngày ở ÷ số ngày của tháng |
| Theo đầu người | Số người ở × đơn giá | × số ngày ở ÷ số ngày của tháng |
| Theo đồng hồ, một giá | Lượng dùng × đơn giá | Lượng dùng thực tế, không chia ngày |
| Theo đồng hồ, bậc thang | Lượng dùng chia vào các bậc | Lượng dùng thực tế; ngưỡng bậc không chia theo ngày |
| Phát sinh một lần | Nhập tay | Nhập tay |

Mọi kết quả làm tròn đến đồng (6.7).

## Sơ đồ trạng thái

Kỳ tính tiền (mỗi cơ sở một kỳ mỗi tháng, 7.2): `mở → đã chốt`. Không có đường mở lại.

Hóa đơn (7.4):

```
nháp ──phát hành──> đã phát hành ──thu thiếu──> thu một phần ──thu đủ──> đã thu đủ
  │                      │                           │
  │                      └────── qua hạn mà chưa đủ ─┴──> quá hạn ──thu đủ──> đã thu đủ
  └─ bị thay bằng bản tính lại (nháp không có bút toán)
đã phát hành / thu một phần / quá hạn ──ghi đảo──> đã ghi đảo (không xóa)
```

## Quy tắc phải giữ

- Không cho chốt kỳ khi còn phòng đang có hợp đồng mà thiếu chỉ số bắt buộc (8.2 bước 2) (không nhãn).
- Chỉ số mới không nhỏ hơn chỉ số trước, trừ khi ghi rõ là thay đồng hồ (7.2) (không nhãn).
- Mỗi khóa (hợp đồng, kỳ, số lần tính) chỉ được Tài chính xử lý một lần (8.2 bước 3) (không nhãn).
- Mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực (8.2) (đề xuất). Hóa đơn không bị tạo trùng hoặc thiếu (mục 5).
- Có bước xem lại trước khi gửi; phát hành hàng loạt (8.2 bước 4) (đề xuất).
- Hóa đơn nháp chưa sinh bút toán và có thể bị thay thế (7.4) (không nhãn).
- Tài chính không biết quy tắc tính giá; chỉ nhận danh sách khoản (6.3) (đề xuất).
- Tháng không trọn: tiền thuê, phí cố định, phí theo đầu người nhân số ngày ở chia số ngày của tháng; khoản theo đồng hồ tính lượng thực tế, ngưỡng bậc không chia (8.2) (đề xuất).
- Kỳ đọc đồng hồ theo cơ sở, lịch đóng tiền theo hợp đồng; hai thứ tách nhau. Cơ sở giữ bộ mặc định của lịch đóng tiền, hợp đồng sửa riêng được (7.2, 7.2b; cài đặt đã chốt, cách tổ chức là đề xuất).
- Chu kỳ phải chạy đúng với cả hợp đồng trả trước lẫn trả sau, cả hạn đóng ngày cố định lẫn hạn đóng theo ngày bắt đầu hợp đồng, kể cả khi các kiểu cùng có trong một cơ sở. Tiền thuê trên hóa đơn là của tháng tiền thuê sắp ở (trả trước) hoặc vừa ở (trả sau); điện, nước, phí là của kỳ đọc gần nhất đã chốt mà chưa lên hóa đơn nào (7.2b, 8.2; cài đặt đã chốt, cách tổ chức là đề xuất).
- Hóa đơn của một hợp đồng được lập khi đến ngày phát hành của hợp đồng đó; mỗi hợp đồng mỗi tháng một hóa đơn (7.2b) (đề xuất).
- Mỗi ngày ở của một hợp đồng được tính tiền thuê đúng một lần, dù lịch đóng tiền đổi giữa chừng; đổi lịch chỉ có hiệu lực từ hóa đơn chưa phát hành kế tiếp, phần bù hoặc trừ là một dòng riêng trên hóa đơn đó (7.2b) (đề xuất).
- Cho thuê giữ lịch đóng tiền và gửi hạn đóng kèm sự kiện "khoản phải thu"; Tài chính không tự suy ra hạn (7.2b) (đề xuất).
- Cảnh báo chỉ số bất thường so với các kỳ trước, ngay khi nhập và khi xem lại hóa đơn (11b mục 4) (đã chốt).
- Lịch nhắc: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày, cấu hình được (11b mục 3) (đã chốt).
- Khi chốt kỳ, Cho thuê phát kèm số hợp đồng đã tính; Tài chính so với số hóa đơn nháp, lệch thì tạo việc cần chú ý (6.5) (không nhãn).
- Việc định kỳ chạy mỗi giờ, tự hỏi "hôm nay còn gì chưa làm"; chạy hai lần không sinh trùng (6.8) (đề xuất).
- Hóa đơn giữ ảnh chụp tên khách và tên phòng tại thời điểm phát hành (6.5, 7.4) (không nhãn).
- Trang hóa đơn công khai chỉ hiện tên khách, tên phòng, nội dung hóa đơn; song ngữ Việt–Anh (mục 9, 6.7) (không nhãn).
- Không có phí trễ hạn tự động; cần thì thêm một dòng thủ công (mục 4) (không nhãn).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Đến ngày đọc đồng hồ / kỳ đã chốt | Cho thuê | Thông báo | Mở và đóng việc "đọc đồng hồ", "chốt kỳ" |
| Khoản phải thu của kỳ đã chốt | Cho thuê | Tài chính | Tạo hóa đơn nháp |
| Hóa đơn nháp đã tạo | Tài chính | Thông báo | Mở việc "hóa đơn chờ phát hành" |
| Hóa đơn đã phát hành | Tài chính | Thông báo | Gửi cho khách, đóng việc "hóa đơn chờ phát hành" |
| Hóa đơn đã thu đủ / quá hạn | Tài chính | Thông báo | Cập nhật việc cần chú ý, nhắc khách |

## Ngoại lệ và sửa sai

- **Thiếu chỉ số một phòng:** không chốt được. Màn chốt kỳ phải chỉ ra phòng nào thiếu.
- **Thay đồng hồ giữa kỳ:** ghi rõ thay đồng hồ thì mới nhập được chỉ số nhỏ hơn. Cách tính lượng dùng: xem điểm còn mở 5.
- **Chỉ số bất thường nhưng đúng:** cảnh báo không chặn; người vận hành xác nhận rồi đi tiếp.
- **Số hóa đơn nháp lệch số hợp đồng đã tính:** có việc cần chú ý. Nguyên nhân thường là sự kiện nằm trong hàng đợi lỗi; sửa nguyên nhân rồi cho chạy lại (6.5).
- **Máy chủ tắt đúng ngày đọc hoặc ngày quá hạn:** việc định kỳ làm bù khi bật lại.
- **Khách không có email:** không gửi tự động; người vận hành sao chép tin nhắn.
- **Sai sau khi đã chốt hoặc đã phát hành:** [12](12-sua-sai-va-ghi-dao.md).
- **Phòng trống, villa không có đồng hồ:** không cần chỉ số; villa chỉ có dòng tiền thuê.

## Ví dụ trong dữ liệu mẫu

- Kỳ 11/2026 của Apartment: 10 hóa đơn, tổng 67.004.500 ₫, chốt 25/11 17:40, phát hành 26/11 09:15, hạn 05/12; kiểm tra lệch 10 hợp đồng, 10 hóa đơn nháp. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 5.
- Bậc thang: 145 kWh = 312.500 ₫; 262 kWh = 636.000 ₫ (mục 3).
- Tháng không trọn: P.304 vào 16/11, phí dịch vụ tháng 11 là 150.000 ₫ (15/30 ngày), điện 30 kWh tính đủ (mục 5).
- Bất thường: P.305 dùng 262 kWh, cao hơn 90% so với kỳ trước; chỉ số đúng (mục 5).
- Lịch sử nhắc của `HD2610P203` (mục 6).

## Kiểm thử cần có

- Bậc thang: lượng bằng 0; đúng ngưỡng 100 và 200; 101; 201; rất lớn. Đổi bảng giá có ngày hiệu lực giữa hai kỳ.
- Chỉ số: bằng chỉ số trước (dùng 0, hợp lệ); nhỏ hơn (từ chối); nhỏ hơn có ghi thay đồng hồ (nhận).
- Chốt kỳ khi thiếu một chỉ số: từ chối, nêu phòng. Chốt hai lần đồng thời: một lần thành công, mỗi hợp đồng đúng một sự kiện.
- Chốt kỳ lỗi giữa chừng: kỳ vẫn "mở", không có sự kiện nào trong bảng chờ gửi.
- Cùng một sự kiện "khoản phải thu" đến hai lần, hoặc đến sai thứ tự (số lần tính 2 đến trước 1): đúng một hóa đơn còn hiệu lực, là bản mới nhất.
- Một sự kiện bị mất (giả lập hàng đợi lỗi): xuất hiện việc cần chú ý do lệch số.
- Tháng không trọn: vào ngày 16 tháng 30 ngày; tháng 2 (28 và 29 ngày); ca làm tròn có phần lẻ đúng 0,5.
- Cơ sở không có đồng hồ (villa): chốt được, hóa đơn chỉ có tiền thuê.
- Phát hành: bút toán cân; tổng doanh thu ghi bằng tổng các hóa đơn; số dư trả thừa được trừ đúng một lần.
- Quá hạn: hạn ngày 5, ngày 5 chưa quá hạn, ngày 6 quá hạn; thu một phần vẫn quá hạn; đã thu đủ thì không. Chạy việc định kỳ hai lần không phát hai sự kiện.
- Nhắc: mỗi mốc một lần cho mỗi hóa đơn; máy tắt qua mốc thì làm bù một lần; hóa đơn thu đủ trước mốc thì không nhắc.
- Giờ biên: việc định kỳ chạy lúc 23:30 và 00:30 theo `Asia/Ho_Chi_Minh` cho kết quả đúng ngày.
- Tên khoản phí và diễn giải có dấu nguyên vẹn trên hóa đơn và trang công khai.
- Hợp đồng trả sau, tháng dương lịch: hóa đơn kỳ 11 có tiền thuê tháng 11 (không phải tháng 12), điện nước và phí như hợp đồng trả trước; tháng đầu không trọn thì dòng tiền thuê chia theo ngày.
- Hợp đồng đóng theo ngày bắt đầu (vào ngày 16): hạn đóng ngày 16 hằng tháng; hóa đơn được lập đúng ngày phát hành của nó, không lập khi cơ sở chốt kỳ; tiền thuê là 16 tháng này đến 15 tháng sau; điện nước là của kỳ đọc gần nhất đã chốt, và mỗi kỳ đọc chỉ lên một hóa đơn.
- Ngày đóng 29, 30, 31 (hợp đồng bắt đầu ngày 31, hoặc "ngày cuối tháng") trong tháng 30 ngày và tháng 2 (28 và 29 ngày): mỗi tháng đúng một hạn đóng, không nhảy sang tháng sau, không mất tháng nào (theo quyết định ở điểm còn mở 15).
- Đổi lịch giữa chừng (ngày cố định sang theo ngày bắt đầu; đổi ngày đóng; tháng dương lịch sang tháng tính từ ngày bắt đầu): hóa đơn đã phát hành không đổi; tổng số ngày được tính tiền thuê qua các hóa đơn bằng đúng số ngày ở, không trùng, không sót; có dòng bù hoặc trừ ghi rõ khoảng ngày.
- Hai hợp đồng cùng cơ sở khác lịch (một dùng bộ mặc định, một đóng ngày 16): chốt kỳ một lần; mỗi hợp đồng một hóa đơn vào đúng ngày phát hành của mình; kiểm tra lệch số hóa đơn không báo sai; hạn đóng, nhắc và quá hạn tính riêng từng hóa đơn.
- Hóa đơn lẻ đến ngày phát hành khi kỳ đọc chưa chốt (chốt trễ): theo quyết định ở điểm còn mở 16.
- Việc định kỳ lập hóa đơn lẻ chạy hai lần trong ngày phát hành, hoặc máy tắt qua ngày phát hành rồi bật lại: đúng một hóa đơn.
- Ngày phát hành tính từ "trước hạn 9 ngày" qua tháng 30, 31 ngày và tháng 2: theo quyết định ở điểm còn mở 17.

## Màn hình liên quan

- [Đọc đồng hồ](../man-hinh/04-meter.md), [Chốt kỳ và hóa đơn nháp](../man-hinh/03-billing.md)
- [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md), [Hóa đơn gửi khách](../man-hinh/05-invoice.md)
- [Tổng quan](../man-hinh/01-main.md), [Tổng quan trên điện thoại](../man-hinh/26-mainmobile.md) (việc cần chú ý)
- [Trạng thái lỗi và trống](../man-hinh/30-states.md)

## Điểm còn mở

1. Cách làm tròn. 6.7 chỉ nói "làm tròn đến đồng". (đề xuất) Nhân trước chia sau trên số nguyên, làm tròn nửa lên (HALF_UP), làm tròn từng dòng, tổng là tổng các dòng đã làm tròn. Dữ liệu mẫu khớp cách này.
2. Phí cố định và phí theo đầu người tính theo tháng dương lịch hay theo kỳ 26–25? 8.2 nói "phí của kỳ vừa chốt"; dữ liệu mẫu tính "phí dịch vụ tháng 11" trọn tháng dương lịch ngay ngày 25/11. (đề xuất) Theo tháng dương lịch của tháng chứa ngày chốt, chia ngày theo tháng đó. 7.2b cũng không nói phí cố định có đi theo "tháng tiền thuê" của hợp đồng hay không khi hợp đồng dùng tháng tính từ ngày bắt đầu. (đề xuất) Không: phí cố định và phí theo đầu người luôn theo tháng dương lịch của kỳ đọc, để một cơ sở chỉ có một cách tính phí.
3. Hợp đồng nào được tính khi chốt kỳ? Bản thiết kế không liệt kê. (đề xuất) Hợp đồng "có hiệu lực" có ngày bắt đầu không sau ngày chốt. Hợp đồng "đã báo kết thúc": nếu ngày ra trước hoặc đúng cuối tháng chứa ngày chốt thì không lập hóa đơn kỳ, dồn hết vào quyết toán (dữ liệu mẫu làm vậy với P.201); nếu ngày ra ở tháng sau thì lập hóa đơn kỳ với tiền thuê tháng sau chia theo ngày đến ngày ra. Cách này là cho hợp đồng trả trước; với hợp đồng trả sau, hóa đơn kỳ thu tháng vừa ở và quyết toán thu phần tháng cuối ([06](06-tra-phong-va-xu-ly-coc.md)).
4. Tháng tiền thuê đã nằm trong hóa đơn đầu thì kỳ không thu lại. Cần một mốc "tiền thuê đã tính đến hết ngày" trên hợp đồng để chống thu trùng. (đề xuất)
5. Lượng dùng khi thay đồng hồ. (đề xuất) Lần đọc "thay đồng hồ" ghi cả chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; lượng dùng là tổng hai đoạn.
6. Kỳ vắt qua ngày đổi bảng giá bậc thang dùng bảng nào? (đề xuất) Bảng có hiệu lực tại ngày đọc cuối kỳ; không tách kỳ.
7. Ngưỡng "bất thường". 11b không cho con số. (đề xuất) Lệch quá 50% so với trung bình ba kỳ gần nhất, cấu hình được; chưa đủ ba kỳ thì so với kỳ trước.
8. Số người ở đổi giữa tháng: phí theo đầu người tính theo số nào? (đề xuất) Số người tại ngày chốt.
9. Không có sự kiện "đã đọc đủ chỉ số", nên việc "đọc đồng hồ" chỉ đóng được khi kỳ chốt. (đề xuất) Chấp nhận: hai việc đóng cùng lúc.
10. Phát hành trễ sau hạn đóng (ví dụ phát hành ngày 7): hạn đóng tính từ lịch đóng tiền của hợp đồng sẽ nằm trong quá khứ. (đề xuất) Hạn đóng không sớm hơn ngày phát hành cộng 3 ngày.
11. Chốt kỳ sớm hoặc muộn hơn ngày đọc cấu hình có được không? (đề xuất) Được; ngày cấu hình chỉ để nhắc, kỳ lấy chỉ số theo ngày đọc thật.
12. "Quá hạn" là một trạng thái riêng hay một cờ đi kèm "đã phát hành" / "thu một phần"? 7.4 viết như cả hai. (đề xuất) Cờ suy ra từ hạn đóng và số còn nợ; trạng thái thanh toán giữ riêng.
13. Hóa đơn lẻ của hợp đồng có lịch riêng thuộc "kỳ" nào? Khóa sự kiện là (hợp đồng, kỳ, số lần tính) và quy tắc là "mỗi hợp đồng mỗi kỳ tối đa một hóa đơn còn hiệu lực", trong khi kỳ là của cơ sở (7.2). (đề xuất) Hóa đơn mang mã kỳ đọc mà nó lấy điện nước; khóa giữ nguyên. Hóa đơn không có kỳ đọc nào (xem 16) mang tháng của hạn đóng.
14. Ai khởi động việc tính của hóa đơn lẻ, và kiểm tra lệch số (6.5) đếm thế nào khi không phải mọi hợp đồng được tính lúc chốt kỳ? 7.2b chỉ nói "được lập khi đến ngày phát hành của nó". (đề xuất) Việc định kỳ mỗi giờ ở Cho thuê tìm hợp đồng đến ngày phát hành mà chưa tính; sự kiện "Kỳ đã chốt" chỉ đếm các hợp đồng được tính ngay lúc chốt; mỗi lần lập lẻ tự đối chiếu một sự kiện với một hóa đơn nháp. Với bộ mặc định, hóa đơn nháp vẫn được lập ngay khi chốt kỳ (ngày 25), sớm hơn ngày phát hành (26), như 8.2 tả.
15. Hạn đóng theo ngày bắt đầu khi hợp đồng bắt đầu ngày 29, 30, 31. 7.2b chỉ giới hạn 1–28 (hoặc "ngày cuối tháng") cho kiểu ngày cố định. (đề xuất) Tháng không có ngày đó thì lấy ngày cuối tháng; tháng tiền thuê tính từ ngày bắt đầu cũng cắt theo cách đó.
16. Hóa đơn lẻ đến ngày phát hành khi chưa có kỳ đọc nào đã chốt mà chưa lên hóa đơn (chốt trễ, hoặc ngày phát hành rơi trước ngày đọc), và ngược lại khi có hai kỳ đã chốt chưa lên hóa đơn. 7.2b nói "kỳ gần nhất". (đề xuất) Không có kỳ nào thì hóa đơn chỉ có tiền thuê; có nhiều kỳ thì lấy hết, mỗi kỳ một nhóm dòng, để không kỳ nào bị bỏ sót.
17. "Phát hành trước hạn 9 ngày" không cho cùng một ngày phát hành ở mọi tháng: hạn 05/12 thì ra 26/11, nhưng hạn 05/01 ra 27/12, hạn 05/11 ra 27/10 và hạn 05/03 ra 24/02, tức trước cả ngày đọc 25. Trong khi đó 7.2b và 8.2 ghi mặc định là "phát hành ngày 26", và dữ liệu mẫu phát hành 26/10 cho hạn 05/11. (đề xuất) Với kiểu ngày cố định, lưu thẳng ngày phát hành trong tháng (26); số ngày trước hạn chỉ dùng cho kiểu theo ngày bắt đầu hợp đồng. Cần người viết bản thiết kế chốt.
18. Bốn giá trị của lịch đóng tiền có độc lập hoàn toàn không? Ví dụ "ngày cố định, tháng tiền thuê tính từ ngày bắt đầu" hoặc "theo ngày bắt đầu, tháng dương lịch" cho ra hạn đóng nằm giữa tháng tiền thuê. (đề xuất) Giao diện chỉ đưa ra hai bộ: (ngày cố định, tháng dương lịch) và (theo ngày bắt đầu, tháng tính từ ngày bắt đầu), mỗi bộ nhân với trả trước và trả sau; kiểm thử phủ bốn tổ hợp đó.
19. Có cho đổi trả trước sang trả sau (hoặc ngược lại) trên hợp đồng đang chạy không? 7.2b cho sửa lịch và nói bù trừ theo ngày, nhưng đổi kiểu này làm trọn một tháng bị tính hai lần hoặc một hóa đơn không có tiền thuê. (đề xuất) Phần 1 chỉ cho đổi kiểu ngày đóng, ngày đóng và số ngày phát hành trước hạn trên hợp đồng đang chạy; trả trước hay trả sau và kiểu tháng tiền thuê chỉ đặt được khi hợp đồng còn nháp.
