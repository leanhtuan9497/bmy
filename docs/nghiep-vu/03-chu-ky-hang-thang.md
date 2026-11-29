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

- Bắt đầu: đến ngày đọc đồng hồ của cơ sở (mặc định ngày 25). Mọi hóa đơn của kỳ, kể cả của hợp đồng có lịch đóng tiền riêng, được tính khi kỳ chốt (Q-05).
- Xong: mọi hợp đồng được tính của kỳ có hóa đơn đã phát hành; phần còn lại (thu, nhắc, quá hạn) chạy tiếp cho đến khi thu đủ.

Mặc định của mỗi cơ sở (8.2, 7.2b): đọc đồng hồ ngày 25; lịch đóng tiền mặc định là kiểu ngày cố định, hạn đóng ngày 5, trả trước, phát hành ngày 26, tháng tiền thuê là tháng dương lịch. "Ngày 26" là một cài đặt lưu đúng như vậy: lịch lưu ngày phát hành trong tháng, không lưu số ngày trước hạn (Q-02).

## Các bước

Các bước dưới đây tả **trường hợp mặc định**: mọi hợp đồng của cơ sở dùng bộ lịch đóng tiền mặc định, nên mọi hóa đơn đến ngày phát hành cùng lúc, ngay sau ngày đọc. Hợp đồng có lịch riêng: xem mục "Hợp đồng có lịch đóng tiền riêng" bên dưới.

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Cho thuê (việc định kỳ mỗi giờ) | Thấy hôm nay là ngày đọc và kỳ của cơ sở chưa mở: mở kỳ. Người vận hành mở sớm được bằng tay (Q-10) | Cho thuê: kỳ ở trạng thái "mở" | "Kỳ được mở, chốt" (trạng thái mở) |
| 2 | Thông báo | Mở việc "đọc đồng hồ" và "chốt kỳ" | Việc cần chú ý | Không |
| 3 | Người vận hành | Nhập chỉ số từng đồng hồ trên điện thoại, kèm ảnh. Chỉ số là số nguyên (kWh, m³). Hệ thống từ chối chỉ số nhỏ hơn lần trước (trừ khi ghi rõ thay đồng hồ) và cảnh báo chỉ số bất thường ngay khi nhập; cảnh báo không chặn, người vận hành bấm xác nhận | Cho thuê: lần đọc (đồng hồ, ngày đọc thật, chỉ số, ảnh, người đọc) | Không |
| 4 | Người vận hành | Nhập khoản phát sinh một lần cho hợp đồng nào có (sửa chữa do khách, phụ thu, giảm trừ, cọc bổ sung) | Cho thuê: khoản phát sinh của kỳ | Không |
| 5 | Người vận hành | Chốt kỳ. Bị chặn nếu kỳ trước chưa chốt, hoặc còn phòng phải có chỉ số mà thiếu (xem "Hợp đồng nào được tính") | Cho thuê: kỳ "đã chốt" | "Kỳ được mở, chốt" (trạng thái đã chốt, kèm số bản tính đã tạo) |
| 6 | Cho thuê | Tính bản tính kỳ cho **mọi** hợp đồng được tính, bất kể lịch đóng tiền, cùng giao dịch với việc chốt | Cho thuê: bản tính, bảng chờ gửi | "Khoản phải thu đã tính" loại kỳ, mỗi bản tính một sự kiện, khóa (mã bản tính, số lần tính), kèm ngày phát hành dự kiến và hạn đóng do Cho thuê tính từ lịch đóng tiền của hợp đồng |
| 7 | Tài chính | Tạo hóa đơn nháp cho từng khóa; đếm và so với số bản tính Cho thuê báo, lệch thì tạo việc cần chú ý | Tài chính: hóa đơn "nháp" (chưa có bút toán) | "Hóa đơn nháp đã tạo" |
| 8 | Thông báo | Đóng việc "đọc đồng hồ", "chốt kỳ"; mở việc "hóa đơn chờ phát hành", chỉ đếm nháp đã tới ngày phát hành | Việc cần chú ý | Không |
| 9 | Người vận hành | Xem lại từng hóa đơn nháp; cảnh báo chỉ số bất thường hiện lại ở đây. Sai thì sửa và tính lại ([12](12-sua-sai-va-ghi-dao.md)) | Tùy | Tùy |
| 10 | Người vận hành, Tài chính | Phát hành hàng loạt các nháp đã tới ngày phát hành. Tài chính gán số hóa đơn, mã công khai, ghi hạn đóng đã nhận từ Cho thuê (không tự suy ra; chỉ lùi hạn khi phát hành trễ, xem "Hạn đóng khi phát hành trễ"), chụp tên khách và tên phòng, ghi bút toán, tự trừ số dư trả thừa của hợp đồng | Tài chính: hóa đơn "đã phát hành", bút toán Nợ phải thu / Có doanh thu | "Hóa đơn đã phát hành" |
| 11 | Thông báo | Gửi đường link cho khách có email; đóng việc "hóa đơn chờ phát hành". Với Zalo: người vận hành bấm sao chép tin nhắn và tự gửi | Thông báo: lịch sử gửi | Không |
| 12 | Thông báo (việc định kỳ) | Nhắc theo lịch: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày; không nhắc hóa đơn đã thu đủ | Lịch sử nhắc | Không |
| 13 | Tài chính (việc định kỳ) | Qua hạn đóng mà chưa thu đủ: chuyển quá hạn | Hóa đơn "quá hạn" | "Hóa đơn quá hạn" |

### Hóa đơn kỳ gồm gì

Một hóa đơn kỳ N (8.2, 7.2b; Q-04, Q-12, Q-14, Q-16) gồm:

- **Tiền thuê** của các tháng tiền thuê được gán vào kỳ N, thu tiếp từ T + 1 (T là ngày cuối cùng đã tính tiền thuê), không vượt ngày kết thúc hay ngày ra. Bình thường là đúng một tháng: trả trước thì là tháng tiền thuê sắp ở, trả sau thì là tháng tiền thuê vừa ở. Nhiều hơn một tháng là thu bù (tháng được gán vào kỳ trước mà chưa tính), mỗi tháng một dòng. "Tháng tiền thuê" là tháng dương lịch, hoặc tháng tính từ ngày bắt đầu hợp đồng (ví dụ 16 tháng này đến 15 tháng sau).
- **Điện, nước** của kỳ N và của các kỳ trước chưa lên hóa đơn nào. Mỗi kỳ là một nhóm dòng riêng, tính bậc thang riêng với ngưỡng đầy đủ (Q-16). Phần này luôn thu sau khi dùng, dù tiền thuê trả trước hay trả sau.
- **Phí cố định và phí theo đầu người** của tháng dương lịch chứa ngày đọc của kỳ N, và của các tháng trước chưa tính, cho mọi kiểu lịch (Q-14).
- **Khoản phát sinh** của kỳ N.

Ví dụ với bộ mặc định (trả trước, tháng dương lịch), hóa đơn kỳ 11/2026: tiền thuê tháng 12, điện nước 26/10–25/11, phí dịch vụ tháng 11. Cùng hợp đồng đó nếu trả sau: tiền thuê tháng 11, điện nước và phí như trên.

Mọi hóa đơn kỳ mang mã kỳ N; tỷ lệ thu và các số "theo kỳ" gom theo mã này (Q-04).

### Tháng tiền thuê nào thuộc kỳ nào

Ba bước, đều tính được trước (Q-04; quyết định 29/11):

1. **Tháng tiền thuê → hạn đóng.** Trả trước: hạn đóng đầu tiên không trước ngày đầu của tháng tiền thuê. Trả sau: hạn đóng đầu tiên sau ngày cuối của tháng tiền thuê.
2. **Hạn đóng → ngày phát hành.** Ngày gần nhất mang số "ngày phát hành" của lịch, không sau hạn đóng (Q-02; chủ dự án duyệt 29/11).
3. **Ngày phát hành → kỳ.** Kỳ gần nhất có ngày đọc (theo cài đặt của cơ sở) không sau ngày phát hành.

Ví dụ với kỳ 11 (đọc 25/11):

| Lịch của hợp đồng | Tháng tiền thuê | Hạn đóng | Phát hành | Kỳ |
|---|---|---|---|---|
| Bộ mặc định (ngày cố định, hạn ngày 5, trả trước, phát hành ngày 26) | Tháng 12 | 05/12 | 26/11 | 11 |
| Ngày cố định, hạn ngày 5, trả sau, phát hành ngày 26 | Tháng 11 | 05/12 | 26/11 | 11 |
| Theo ngày bắt đầu 16, trả trước, phát hành ngày 7 | 16/12–15/01 | 16/12 | 07/12 | 11, vì 25/11 ≤ 07/12 < 25/12 |

Ngày đọc và ngày phát hành đều là một số cố định trong tháng, nên giữa hai ngày đọc có đúng một ngày phát hành: không kỳ nào có hai tháng tiền thuê, không tháng nào bị bỏ.

Hợp đồng theo ngày bắt đầu mà bắt đầu ngày 29, 30, 31 (Q-03; quyết định 29/11): tháng tiền thuê thứ k bắt đầu ở ngày bắt đầu cộng k tháng, luôn tính từ ngày bắt đầu gốc; tháng nào thiếu ngày đó thì lấy ngày cuối tháng. Hạn đóng (trả trước) là ngày đầu của tháng tiền thuê. Ví dụ bắt đầu 31/01/2027: các tháng tiền thuê là 31/01–27/02, 28/02–30/03, 31/03–29/04, 30/04–30/05; hạn đóng 31/01, 28/02, 31/03, 30/04. Mỗi tháng tiền thuê thu trọn một tháng giá thuê, dù dài 28 hay 31 ngày.

### Hợp đồng nào được tính, phòng nào phải có chỉ số

- Kỳ N tính hợp đồng ở trạng thái "có hiệu lực" hoặc "đã báo kết thúc" nếu có ít nhất một khoản: tháng tiền thuê chưa tính được gán vào kỳ N trở về trước, điện nước của phòng (ngày bắt đầu không sau ngày đọc), hoặc tháng phí chưa tính. Không tính hợp đồng nháp, chờ xử lý cọc, đã kết thúc, đã hủy (Q-22; quyết định 29/11).
- **Hợp đồng đã báo trả phòng** với ngày ra X (Q-23; chủ dự án duyệt 29/11): kỳ N bỏ qua hợp đồng khi T ≥ X (tiền thuê đã tính đến ngày ra), hoặc X trước ngày phát hành của hóa đơn kỳ N. Mọi khoản còn lại dồn vào quyết toán ([06](06-tra-phong-va-xu-ly-coc.md)). Ngược lại, kỳ lập hóa đơn bình thường, tiền thuê không vượt X. Ví dụ P.201 ra 30/11, T = 30/11: không có hóa đơn kỳ 11. Nếu P.201 ra 10/12: hóa đơn kỳ 11 thu 01/12–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.484 ₫, cộng điện nước kỳ 11 và phí tháng 11.
- **Hợp đồng qua ngày kết thúc mà chưa gia hạn, chưa báo trả** (Q-25; chủ dự án duyệt 29/11): không tính tiền thuê sau ngày kết thúc. Từ ngày sau ngày kết thúc, hợp đồng bị kỳ bỏ qua, không có hóa đơn kỳ; điện nước và phí tích lại, được thu ở hóa đơn kế tiếp sau khi gia hạn, hoặc ở quyết toán ([05](05-gia-han-va-tang-gia.md)).
- Chốt bị chặn khi phòng có đồng hồ thiếu chỉ số của kỳ, nếu phòng đó có hợp đồng "có hiệu lực" hoặc "đã báo kết thúc" bắt đầu không sau ngày đọc và chưa ra trước ngày đọc. Hợp đồng bị bỏ qua theo hai gạch đầu dòng trên vẫn đòi chỉ số (P.201 phải có chỉ số 25/11 dù không có hóa đơn kỳ 11). Hợp đồng chưa có chỉ số đầu (từ biên bản nhận phòng hoặc khi nhập) cũng chặn chốt; màn chốt kỳ nêu tên phòng (Q-22).
- Chốt kỳ N đòi kỳ N−1 đã chốt. Chốt sớm hay muộn so với ngày đọc đã cài đều được; mỗi lần đọc mang ngày đọc thật (Q-10; quyết định 29/11).
- Mọi cơ sở đều có kỳ, kể cả villa không có đồng hồ: kỳ của villa không đòi chỉ số, người vận hành vẫn bấm chốt, và việc "chốt kỳ" nhắc như mọi cơ sở (Q-10).

### Hợp đồng có lịch đóng tiền riêng

Khi một hợp đồng không dùng bộ mặc định của cơ sở (7.2b; Q-05, chủ dự án duyệt 29/11):

- Đọc đồng hồ và chốt kỳ không đổi: phòng của hợp đồng vẫn được đọc cùng ngày với cả cơ sở, và kỳ vẫn không chốt được khi phòng đó thiếu chỉ số (bước 1 đến 5).
- Bản tính của hợp đồng được **tính cùng lúc với mọi hợp đồng khác**, khi kỳ được gán chốt (bước 6), và Tài chính tạo hóa đơn nháp ngay (bước 7). Không có việc định kỳ nào lập hóa đơn lẻ.
- Hóa đơn nháp đó **nằm chờ đến ngày phát hành của chính nó**. Nút "phát hành hàng loạt" chỉ phát hành các nháp đã tới ngày phát hành dự kiến; muốn phát hành sớm một hóa đơn thì làm từng cái, có hỏi xác nhận. Việc "hóa đơn chờ phát hành" chỉ đếm nháp đã tới ngày phát hành. Từ ngày phát hành, hóa đơn đi tiếp các bước 10 đến 13.
- Ví dụ: hợp đồng vào ngày 16/11, theo ngày bắt đầu, trả trước, ngày phát hành là 7. Khi kỳ 11 chốt ngày 25/11, bản tính kỳ 11 của hợp đồng gồm tiền thuê 16/12–15/01, điện nước của kỳ 11 và phí tháng 11; hóa đơn nháp có ngay từ 25/11, được phát hành từ 07/12, hạn đóng 16/12.
- Mỗi hợp đồng mỗi kỳ vẫn chỉ một hóa đơn kỳ; mỗi kỳ đọc của một hợp đồng chỉ lên đúng một hóa đơn.
- Màn chốt kỳ hiện các hóa đơn theo ngày phát hành, để người vận hành thấy nháp nào đã tới ngày và nháp nào còn chờ.
- Lịch nhắc và việc chuyển quá hạn tính theo hạn đóng của từng hóa đơn, nên không đổi.
- Trường hợp "đến ngày phát hành mà chưa có kỳ nào chốt" không còn: hóa đơn chưa tồn tại cho đến khi kỳ chốt. Chốt trễ thì hóa đơn phát hành trễ, hạn đóng theo mục dưới.
- **Đổi lịch giữa chừng** (Q-08; quyết định 29/11): quản trị đổi được mọi giá trị trên hợp đồng đang chạy, kể cả trả trước sang trả sau và kiểu lịch. Lịch mới áp dụng cho các bản tính **chưa tạo**; bản tính đã có, kể cả đã phát hành, giữ lịch đã lưu trong nó. Vì tiền thuê luôn tính tiếp từ T + 1, không khoảng ngày nào bị tính hai lần hay bỏ sót: phần lệch tự thành một dòng tiền thuê chia theo ngày, ghi rõ khoảng ngày. Trước khi lưu, giao diện cho xem trước hóa đơn kế tiếp sẽ thu gì. Ví dụ hợp đồng 6.000.000, bộ mặc định, T = 30/11, đổi sang theo ngày bắt đầu 16: tháng tiền thuê chứa 01/12 là 16/11–15/12 (30 ngày), nên hóa đơn kế tiếp thu 01/12–15/12 = 6.000.000 × 15 ÷ 30 = 3.000.000 ₫, cộng tháng 16/12–15/01 nếu được gán cùng kỳ. Đổi trả sau sang trả trước thì hóa đơn kế tiếp thu hai tháng; giao diện cảnh báo.

### Hạn đóng khi phát hành trễ

Cho thuê gửi hạn đóng theo lịch. Lúc phát hành, Tài chính ghi hạn đóng là ngày muộn hơn giữa hạn nhận được và ngày phát hành cộng 3 ngày (Q-07; chủ dự án duyệt 29/11). Tài chính không suy ra hạn từ lịch, chỉ lùi hạn khi phát hành trễ. Hóa đơn thay thế sau khi tính lại theo cùng quy tắc.

Ví dụ: kỳ 11 chốt trễ, phát hành 04/12 thì hạn là 07/12 thay vì 05/12. Phát hành đúng 26/11 thì hạn 05/12 như dữ liệu mẫu.

### Tính từng khoản

| Kiểu tính (7.3) | Trọn tháng | Tháng không trọn (8.2) |
|---|---|---|
| Tiền thuê (lấy từ giá thuê theo giai đoạn) | Giá tháng | × số ngày ở ÷ số ngày của tháng |
| Cố định mỗi tháng | Đơn giá × số lượng trên hợp đồng (Q-15) | × số ngày ở ÷ số ngày của tháng |
| Theo đầu người | Số người ở × đơn giá | × số ngày ở ÷ số ngày của tháng |
| Theo đồng hồ, một giá | Lượng dùng × đơn giá | Lượng dùng thực tế, không chia ngày |
| Theo đồng hồ, bậc thang | Lượng dùng chia vào các bậc | Lượng dùng thực tế; ngưỡng bậc không chia theo ngày |
| Phát sinh một lần | Nhập tay | Nhập tay |

Mọi kết quả làm tròn đến đồng (6.7). Chi tiết:

- **Đếm ngày và làm tròn** (Q-11; chủ dự án duyệt 29/11): số ngày ở đếm cả ngày đầu lẫn ngày cuối. Khoản chia theo ngày = tiền trọn tháng × số ngày ở ÷ số ngày của tháng đó, nhân trước chia sau trên số nguyên, làm tròn một lần ở phép chia, từ 0,5 trở lên thì làm tròn lên. "Tháng đó" là tháng dương lịch, hoặc tháng tiền thuê với kiểu theo ngày bắt đầu. Làm tròn từng dòng; tổng hóa đơn là tổng các dòng đã làm tròn. Ví dụ: 7.000.000 × 22 ÷ 31 = 4.967.741,94 → 4.967.742 ₫.
- **Chống thu trùng** (Q-12; quyết định 29/11): mỗi dòng tiền thuê ghi khoảng ngày [từ, đến]; cơ sở dữ liệu cấm hai dòng tiền thuê còn hiệu lực của cùng hợp đồng chồng ngày. T là ngày "đến" lớn nhất. Phí cố định và phí theo đầu người có con trỏ riêng theo tháng dương lịch ("phí đã tính đến hết tháng"). Tính lại một bản tính giữ nguyên khoảng ngày của nó, chỉ tính lại số tiền.
- **Phí cố định và phí theo đầu người** (Q-14; quyết định 29/11): tính theo tháng dương lịch chứa ngày đọc của kỳ, cho mọi kiểu lịch; tháng có ngày ở không trọn thì chia ngày. Tháng bị sót (hợp đồng bắt đầu sau ngày chốt) được thu ở kỳ sau nhờ con trỏ phí. Ví dụ hợp đồng vào 28/11, kích hoạt sau khi kỳ 11 chốt: kỳ 12 thu phí tháng 11 = 300.000 × 3 ÷ 30 = 30.000 ₫ và phí tháng 12 = 300.000 ₫. Số người ở là khách đứng tên cộng người ở cùng ghi trên hợp đồng tại ngày đọc của kỳ.
- **Điện nước của nhiều kỳ** (Q-16; chủ dự án duyệt 29/11): mỗi kỳ chưa lên hóa đơn là một nhóm dòng riêng, tính bậc thang riêng với ngưỡng đầy đủ; không gộp lượng dùng của nhiều kỳ vào một lần tính bậc. Bậc thang lũy tiến nên tách không bao giờ làm khách trả nhiều hơn gộp.
- **Đơn giá** (Q-17; quyết định 29/11): mọi đơn giá có ngày hiệu lực. Kỳ dùng đơn giá có hiệu lực tại ngày đọc cuối kỳ, không tách kỳ; mỗi bản tính lưu đơn giá đã dùng.
- **Thay đồng hồ** (Q-18; quyết định 29/11): lần đọc "thay đồng hồ" ghi cả chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; lượng dùng của kỳ là đoạn cũ cộng đoạn mới, tính bậc thang trên tổng. Ví dụ đồng hồ cũ 5.300 → 5.350, đồng hồ mới 0 → 20: kỳ dùng 70 kWh.
- **Chỉ số bất thường** (Q-19; quyết định 29/11): cảnh báo khi lượng dùng lệch quá 50%, lên hoặc xuống, so với trung bình các kỳ có được trong ba kỳ gần nhất; chưa có kỳ nào thì không cảnh báo. Ngưỡng là hằng số trong mã. Lần xác nhận của người vận hành được lưu.
- **Khoản phát sinh** (Q-21; chủ dự án duyệt 29/11): thuộc một hợp đồng và một kỳ, có diễn giải, số tiền (được âm khi là giảm trừ, bắt buộc lý do), mã sự cố tùy chọn. Nhập sau khi kỳ đã chốt thì vào kỳ đang mở; muốn đưa vào kỳ đã chốt thì tính lại bản tính kỳ đó. Loại "cọc bổ sung" được Tài chính ghi vào cọc đang giữ, không vào doanh thu.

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

- Không cho chốt kỳ khi còn phòng đang có hợp đồng mà thiếu chỉ số bắt buộc (8.2 bước 2) (không nhãn). Phòng nào phải có chỉ số: xem "Hợp đồng nào được tính" (Q-22; quyết định 29/11).
- Kỳ chốt theo thứ tự: chốt kỳ N đòi kỳ N−1 đã chốt; chốt sớm hay muộn so với ngày đọc đã cài đều được. Ngày đọc, ngày đóng kiểu cố định và ngày phát hành chỉ chọn 1–28 (ngày đóng có thêm "ngày cuối tháng"). Mọi cơ sở đều có kỳ, kể cả cơ sở không có đồng hồ (Q-10; quyết định 29/11).
- Chỉ số mới không nhỏ hơn chỉ số trước, trừ khi ghi rõ là thay đồng hồ (7.2) (không nhãn). Chỉ số là số nguyên; thay đồng hồ thì lượng dùng là tổng đoạn cũ và đoạn mới (Q-18; quyết định 29/11).
- Mỗi bản tính có một mã cố định, sinh một lần cho mỗi bộ (hợp đồng, loại, kỳ), loại là hóa đơn đầu, kỳ hoặc quyết toán; cơ sở dữ liệu của Cho thuê có ràng buộc duy nhất trên bộ đó. Mỗi khóa (mã bản tính, số lần tính) chỉ được Tài chính xử lý một lần (8.2 bước 3; Q-06; quyết định 29/11).
- Mỗi hợp đồng mỗi kỳ có tối đa một hóa đơn còn hiệu lực (8.2) (đề xuất). Hóa đơn không bị tạo trùng hoặc thiếu (mục 5).
- Có bước xem lại trước khi gửi; phát hành hàng loạt (8.2 bước 4) (đề xuất).
- Hóa đơn nháp chưa sinh bút toán và có thể bị thay thế (7.4) (không nhãn).
- Tài chính không biết quy tắc tính giá; chỉ nhận danh sách khoản (6.3) (đề xuất).
- Tháng không trọn: tiền thuê, phí cố định, phí theo đầu người nhân số ngày ở chia số ngày của tháng; khoản theo đồng hồ tính lượng thực tế, ngưỡng bậc không chia (8.2) (đề xuất).
- Số ngày ở đếm cả ngày đầu lẫn ngày cuối; nhân trước chia sau, làm tròn nửa lên đến đồng, làm tròn từng dòng, tổng hóa đơn là tổng các dòng đã làm tròn (6.7, 8.2; Q-11; chủ dự án duyệt 29/11).
- Kỳ đọc đồng hồ theo cơ sở, lịch đóng tiền theo hợp đồng; hai thứ tách nhau. Cơ sở giữ bộ mặc định của lịch đóng tiền, hợp đồng sửa riêng được (7.2, 7.2b; cài đặt đã chốt).
- Lịch đóng tiền chỉ có bốn tổ hợp: kiểu ngày cố định (tháng dương lịch) hoặc theo ngày bắt đầu (tháng tính từ ngày bắt đầu), nhân với trả trước hoặc trả sau (7.2b; Q-01; quyết định 29/11).
- Lịch lưu ngày phát hành trong tháng (1–28), không lưu số ngày trước hạn. Ngày phát hành của hóa đơn có hạn đóng D là ngày gần nhất mang số đó, không sau D (7.2b; Q-02; chủ dự án duyệt 29/11).
- Chu kỳ phải chạy đúng với cả hợp đồng trả trước lẫn trả sau, cả kiểu ngày cố định lẫn theo ngày bắt đầu, kể cả khi các kiểu cùng có trong một cơ sở. Tiền thuê trên hóa đơn là của tháng tiền thuê sắp ở (trả trước) hoặc vừa ở (trả sau), theo phép gán ba bước ở trên (7.2b, 8.2; Q-04; quyết định 29/11).
- Điện nước trên hóa đơn kỳ là của kỳ đó và của các kỳ trước chưa lên hóa đơn nào; mỗi kỳ một nhóm dòng riêng, tính bậc thang riêng với ngưỡng đầy đủ (7.2b, 8.2; Q-16; chủ dự án duyệt 29/11).
- Phí cố định và phí theo đầu người tính theo tháng dương lịch chứa ngày đọc của kỳ, cho mọi kiểu lịch; một cơ sở chỉ có một cách tính phí (Q-14; quyết định 29/11).
- Mọi bản tính kỳ được tính khi chốt kỳ, cùng giao dịch, cho mọi hợp đồng được tính, bất kể lịch đóng tiền; hóa đơn được phát hành từ ngày phát hành của nó. Không có việc định kỳ lập hóa đơn lẻ. Mỗi hợp đồng mỗi kỳ một hóa đơn kỳ (7.2b; Q-05; chủ dự án duyệt 29/11).
- Hợp đồng đã báo trả phòng mà tiền thuê đã tính đến ngày ra, hoặc ngày ra trước ngày phát hành của hóa đơn kỳ, thì không có hóa đơn kỳ đó; mọi khoản còn lại dồn vào quyết toán (8.2, 8.5; Q-23; chủ dự án duyệt 29/11).
- Không tính tiền thuê sau ngày kết thúc của hợp đồng; hợp đồng quá hạn chưa xử lý bị kỳ bỏ qua cho đến khi gia hạn hoặc báo trả (8.4; Q-25; chủ dự án duyệt 29/11).
- Mỗi ngày ở của một hợp đồng được tính tiền thuê đúng một lần, dù lịch đóng tiền đổi giữa chừng: hai dòng tiền thuê còn hiệu lực của cùng hợp đồng không được chồng ngày, ràng buộc đặt ở cơ sở dữ liệu (7.2b; Q-12; quyết định 29/11).
- Đổi lịch trên hợp đồng đang chạy chỉ áp dụng cho bản tính chưa tạo; phần lệch tự thành một dòng tiền thuê chia theo ngày (7.2b; Q-08; quyết định 29/11).
- Cho thuê giữ lịch đóng tiền và gửi hạn đóng kèm sự kiện "khoản phải thu đã tính"; Tài chính không tự suy ra hạn từ lịch (7.2b) (đề xuất). Ngoại lệ: phát hành trễ thì hạn đóng không sớm hơn ngày phát hành cộng 3 ngày (7.2b; Q-07; chủ dự án duyệt 29/11).
- Cảnh báo chỉ số bất thường so với các kỳ trước, ngay khi nhập và khi xem lại hóa đơn (11b mục 4) (đã chốt). Ngưỡng: lệch quá 50% so với trung bình tối đa ba kỳ gần nhất; không chặn, có lưu lần xác nhận (Q-19; quyết định 29/11).
- Lịch nhắc: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày, cấu hình được (11b mục 3) (đã chốt).
- Sự kiện kỳ đã chốt mang số bản tính đã tạo, đủ mọi hợp đồng được tính; Tài chính so với số hóa đơn nháp của kỳ, lệch thì tạo việc cần chú ý (6.5; Q-05; chủ dự án duyệt 29/11).
- Quyền (6.6; Q-39; chủ dự án duyệt 29/11): nhân viên mở kỳ, nhập chỉ số, xác nhận chỉ số bất thường, nhập khoản phát sinh, chốt kỳ và tính lại bản tính chưa phát hành được; tính lại bản tính đã phát hành chỉ quản trị làm.
- Việc định kỳ chạy mỗi giờ, tự hỏi "hôm nay còn gì chưa làm"; chạy hai lần không sinh trùng (6.8) (đề xuất).
- Hóa đơn giữ ảnh chụp tên khách và tên phòng tại thời điểm phát hành (6.5, 7.4) (không nhãn).
- Trang hóa đơn công khai chỉ hiện tên khách, tên phòng, nội dung hóa đơn; song ngữ Việt–Anh (mục 9, 6.7) (không nhãn).
- Không có phí trễ hạn tự động; cần thì thêm một dòng thủ công (mục 4) (không nhãn).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Kỳ được mở, chốt (`leasing.billing-period.upserted.v1`; trạng thái mở hoặc đã chốt, ngày đọc, số bản tính đã tạo) | Cho thuê | Thông báo, Tài chính | Thông báo mở và đóng việc "đọc đồng hồ", "chốt kỳ"; Tài chính so số bản tính với số hóa đơn nháp của kỳ |
| Khoản phải thu đã tính, loại kỳ (`leasing.receivable.calculated.v1`; các dòng, ngày phát hành dự kiến, hạn đóng, số lần tính) | Cho thuê | Tài chính | Tạo hóa đơn nháp; số lần tính mới thì thay nháp hoặc ghi đảo rồi tạo mới |
| Hóa đơn nháp đã tạo | Tài chính | Thông báo | Mở việc "hóa đơn chờ phát hành" |
| Hóa đơn đã phát hành | Tài chính | Thông báo, Cho thuê | Thông báo gửi cho khách, đóng việc "hóa đơn chờ phát hành"; Cho thuê biết bản tính nào đã phát hành để kiểm quyền tính lại và điều kiện chốt quyết toán (Q-35) |
| Hóa đơn đã thu đủ / quá hạn | Tài chính | Thông báo | Cập nhật việc cần chú ý, nhắc khách |

Tên và hình dạng các sự kiện của Tài chính chốt ở kế hoạch 3; Q-36 ghi lại đề nghị gộp chúng thành một sự kiện mang toàn bộ trạng thái hóa đơn. Trước khi có Tài chính, Cho thuê coi mọi bản tính là chưa phát hành (Q-35).

## Ngoại lệ và sửa sai

- **Thiếu chỉ số một phòng:** không chốt được. Màn chốt kỳ phải chỉ ra phòng nào thiếu.
- **Kỳ trước chưa chốt:** không chốt được kỳ này; chốt kỳ trước đã.
- **Thay đồng hồ giữa kỳ:** ghi rõ thay đồng hồ thì mới nhập được chỉ số nhỏ hơn. Lần đọc ghi chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; lượng dùng là tổng hai đoạn (Q-18).
- **Chỉ số bất thường nhưng đúng:** cảnh báo không chặn; người vận hành xác nhận rồi đi tiếp, lần xác nhận được lưu.
- **Số hóa đơn nháp lệch số bản tính:** có việc cần chú ý. Nguyên nhân thường là sự kiện nằm trong hàng đợi lỗi; sửa nguyên nhân rồi cho chạy lại (6.5).
- **Chốt kỳ trễ:** mọi hóa đơn của kỳ phát hành trễ; hạn đóng lùi theo quy tắc phát hành trễ (Q-07). Hợp đồng kích hoạt sau khi kỳ đã chốt: hóa đơn đầu thu các tháng tiền thuê mà kỳ đó lẽ ra thu ([01](01-khach-moi-vao.md)); điện nước và phí của kỳ đó được thu ở kỳ sau.
- **Máy chủ tắt đúng ngày đọc hoặc ngày quá hạn:** việc định kỳ làm bù khi bật lại.
- **Khách không có email:** không gửi tự động; người vận hành sao chép tin nhắn.
- **Sai sau khi đã chốt hoặc đã phát hành:** [12](12-sua-sai-va-ghi-dao.md).
- **Hợp đồng quá ngày kết thúc mà chưa xử lý:** bị kỳ bỏ qua, không có hóa đơn kỳ; xem [05](05-gia-han-va-tang-gia.md).
- **Phòng trống, villa không có đồng hồ:** không cần chỉ số; kỳ của villa vẫn phải chốt, hóa đơn chỉ có dòng tiền thuê (Q-10).

## Ví dụ trong dữ liệu mẫu

- Kỳ 11/2026 của Apartment: 10 hóa đơn, tổng 67.004.500 ₫, chốt 25/11 17:40, phát hành 26/11 09:15, hạn 05/12; kiểm tra lệch 10 bản tính, 10 hóa đơn nháp. P.201 có chỉ số 25/11 nhưng không có hóa đơn kỳ 11, vì đã báo trả và tiền thuê đã tính đến ngày ra (Q-23). Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 5.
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
- Hợp đồng theo ngày bắt đầu (vào ngày 16, phát hành ngày 7): hạn đóng ngày 16 hằng tháng; bản tính kỳ 11 được tạo ngay khi kỳ 11 chốt (25/11), mang ngày phát hành 07/12 và hạn 16/12; tiền thuê là 16/12–15/01; điện nước là của kỳ 11, và mỗi kỳ đọc chỉ lên một hóa đơn.
- Phép gán tháng tiền thuê vào kỳ: ba ca của bảng ở mục "Tháng tiền thuê nào thuộc kỳ nào" cho đúng hạn đóng, ngày phát hành và kỳ; chạy qua 24 tháng liên tiếp cho cả bốn tổ hợp lịch, mỗi kỳ có đúng một tháng tiền thuê, không tháng nào bị bỏ.
- Ngày phát hành là ngày cố định: hạn 05/03/2027 phát hành 26/02/2027 (không phải 24/02); hạn 05/01 phát hành 26/12; hạn 05/11 phát hành 26/10. Ngày phát hành ngoài 1–28 bị từ chối.
- Hợp đồng theo ngày bắt đầu, bắt đầu 31/01/2027: các tháng tiền thuê 31/01–27/02, 28/02–30/03, 31/03–29/04, 30/04–30/05; hạn đóng 31/01, 28/02, 31/03, 30/04; mỗi tháng đúng một hạn, không nhảy sang tháng sau, không mất tháng nào; mỗi tháng thu trọn một tháng giá thuê. Lặp lại với ngày bắt đầu 29, 30 và với tháng 2 năm nhuận. Kiểu ngày cố định với "ngày cuối tháng": hạn rơi đúng ngày cuối của từng tháng.
- Đổi lịch giữa chừng (ngày cố định sang theo ngày bắt đầu; đổi ngày đóng; trả trước sang trả sau và ngược lại): bản tính đã có, kể cả đã phát hành, không đổi; tổng số ngày được tính tiền thuê qua các hóa đơn bằng đúng số ngày ở, không trùng, không sót; phần lệch là một dòng tiền thuê chia theo ngày ghi rõ khoảng ngày (ca mẫu: 6.000.000, T = 30/11, đổi sang ngày 16 cho dòng 01/12–15/12 = 3.000.000). Nhân viên đổi lịch trên hợp đồng đã kích hoạt: 403.
- Hai hợp đồng cùng cơ sở khác lịch (một dùng bộ mặc định, một đóng ngày 16): chốt kỳ một lần tạo bản tính cho cả hai; số bản tính trong sự kiện kỳ đếm cả hai và kiểm tra lệch không báo sai; "phát hành hàng loạt" ngày 26/11 chỉ phát hành hóa đơn của hợp đồng mặc định, hóa đơn kia vẫn là nháp đến 07/12; việc "hóa đơn chờ phát hành" chỉ đếm nháp đã tới ngày; hạn đóng, nhắc và quá hạn tính riêng từng hóa đơn.
- Phát hành sớm một hóa đơn chưa tới ngày phát hành: chỉ làm được từng cái, có bước xác nhận.
- Chốt kỳ trễ, phát hành 04/12 cho hạn 05/12: Tài chính ghi hạn 07/12. Phát hành 26/11: hạn giữ 05/12. Phát hành 02/12: hạn giữ 05/12 (vì 02/12 + 3 = 05/12).
- Chốt kỳ N khi kỳ N−1 chưa chốt: bị từ chối. Chốt sớm hơn và muộn hơn ngày đọc đã cài: được, lần đọc mang ngày thật.
- Hợp đồng đã báo trả phòng: ra 30/11 với T = 30/11 thì kỳ 11 không có bản tính, nhưng phòng vẫn phải có chỉ số 25/11; ra 10/12 thì kỳ 11 thu 01/12–10/12 = 1.935.484 ₫; hợp đồng trả sau ra 30/11 thì kỳ 11 thu tiền thuê tháng 11.
- Hợp đồng quá ngày kết thúc chưa gia hạn, chưa báo trả: kỳ sau ngày kết thúc không có bản tính; sau khi gia hạn, kỳ kế tiếp thu bù các tháng tiền thuê, điện nước từng kỳ (mỗi kỳ một nhóm dòng) và phí từng tháng.
- Điện của hai kỳ dồn vào một hóa đơn: hai nhóm dòng, mỗi nhóm tính bậc từ đầu; tổng không lớn hơn so với gộp lượng dùng. Ca mẫu: 230 kWh và 35 kWh cho 540.000 + 70.000 = 610.000 ₫, trong khi gộp 265 kWh là 645.000 ₫.
- Phí của tháng bị sót: hợp đồng vào 28/11, kích hoạt sau khi kỳ 11 chốt; kỳ 12 có phí tháng 11 = 30.000 ₫ và phí tháng 12 = 300.000 ₫.
- Phí cố định có số lượng: 2 xe × 100.000 = 200.000 ₫; số lượng 0 thì không có dòng.
- Thay đồng hồ: đồng hồ cũ 5.300 → 5.350, đồng hồ mới 0 → 20, kỳ dùng 70 kWh = 140.000 ₫.
- Cảnh báo bất thường: 262 kWh so với 138 kWh (một kỳ trước) bị đánh dấu; 145 so với 135 thì không; chưa có kỳ nào thì không cảnh báo; lệch xuống quá 50% cũng cảnh báo.
- Đơn giá đổi giữa kỳ (bảng mới hiệu lực 15/11): kỳ 11 dùng trọn bảng mới; tính lại kỳ 10 vẫn ra bảng cũ.
- Quyền: nhân viên chốt kỳ và tính lại bản tính chưa phát hành được; tính lại bản tính đã phát hành bị từ chối (403).

## Màn hình liên quan

- [Đọc đồng hồ](../man-hinh/04-meter.md), [Chốt kỳ và hóa đơn nháp](../man-hinh/03-billing.md)
- [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md), [Hóa đơn gửi khách](../man-hinh/05-invoice.md)
- [Tổng quan](../man-hinh/01-main.md), [Tổng quan trên điện thoại](../man-hinh/26-mainmobile.md) (việc cần chú ý)
- [Trạng thái lỗi và trống](../man-hinh/30-states.md)

## Điểm còn mở

Trừ điểm 12 (thuộc Tài chính), mọi điểm của tệp này đã có lời đáp trong [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md). Số thứ tự giữ nguyên để các tham chiếu dạng `03#17` không lệch.

1. **Đã chốt (Q-11; chủ dự án duyệt 29/11):** nhân trước chia sau trên số nguyên, làm tròn một lần ở phép chia, kiểu nửa lên (0,5 → lên); làm tròn từng dòng, tổng là tổng các dòng đã làm tròn. Số ngày ở đếm cả ngày đầu lẫn ngày cuối.
2. **Đã chốt (Q-14; quyết định 29/11):** phí cố định và phí theo đầu người tính theo tháng dương lịch chứa ngày đọc của kỳ, cho mọi kiểu lịch, kể cả hợp đồng có tháng tiền thuê tính từ ngày bắt đầu; tháng không trọn thì chia ngày theo tháng đó. Tháng bị sót được thu ở kỳ sau nhờ con trỏ phí.
3. **Đã chốt (Q-22, quyết định 29/11; Q-23, chủ dự án duyệt 29/11):** kỳ tính hợp đồng "có hiệu lực" hoặc "đã báo kết thúc" có ít nhất một khoản chưa tính. Hợp đồng đã báo trả phòng bị bỏ qua khi T ≥ ngày ra hoặc ngày ra trước ngày phát hành của hóa đơn kỳ đó; mọi khoản còn lại dồn vào quyết toán. Quy tắc này thay cho đề xuất cũ "ngày ra không sau cuối tháng chứa ngày chốt" và đúng cho cả trả trước lẫn trả sau.
4. **Đã chốt (Q-12; quyết định 29/11):** mốc chống thu trùng là T, ngày "đến" lớn nhất của các dòng tiền thuê còn hiệu lực; cơ sở dữ liệu cấm hai dòng tiền thuê của cùng hợp đồng chồng ngày. Phí có con trỏ riêng theo tháng dương lịch.
5. **Đã chốt (Q-18; quyết định 29/11):** lần đọc "thay đồng hồ" ghi cả chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; lượng dùng là tổng hai đoạn, tính bậc thang trên tổng. Chỉ số là số nguyên.
6. **Đã chốt (Q-17; quyết định 29/11):** kỳ vắt qua ngày đổi giá dùng đơn giá có hiệu lực tại ngày đọc cuối kỳ; không tách kỳ. Áp dụng cho mọi đơn giá, không riêng bảng bậc thang.
7. **Đã chốt (Q-19; quyết định 29/11):** "bất thường" là lệch quá 50%, lên hoặc xuống, so với trung bình các kỳ có được trong ba kỳ gần nhất; chưa có kỳ nào thì không cảnh báo. Ngưỡng là hằng số trong mã, chưa cấu hình được (khác đề xuất cũ).
8. **Đã chốt (Q-14; quyết định 29/11):** phí theo đầu người tính theo số người (khách đứng tên cộng người ở cùng ghi trên hợp đồng) tại ngày đọc của kỳ.
9. **Đã chốt (Q-10; quyết định 29/11):** không có sự kiện "đã đọc đủ chỉ số"; việc "đọc đồng hồ" và "chốt kỳ" đóng cùng lúc khi kỳ chốt.
10. **Đã chốt (Q-07; chủ dự án duyệt 29/11):** phát hành trễ thì hạn đóng không sớm hơn ngày phát hành cộng 3 ngày; Tài chính ghi hạn này lúc phát hành.
11. **Đã chốt (Q-10; quyết định 29/11):** chốt sớm hoặc muộn hơn ngày đọc đã cài đều được; mỗi lần đọc mang ngày đọc thật. Chốt kỳ N đòi kỳ N−1 đã chốt.
12. "Quá hạn" là một trạng thái riêng hay một cờ đi kèm "đã phát hành" / "thu một phần"? 7.4 viết như cả hai. (đề xuất) Cờ suy ra từ hạn đóng và số còn nợ; trạng thái thanh toán giữ riêng. *(Thuộc Tài chính; để kế hoạch 3 chốt.)*
13. **Đã chốt (Q-04, Q-06; quyết định 29/11):** hóa đơn của hợp đồng có lịch riêng thuộc kỳ mà tháng tiền thuê của nó được gán vào, theo phép gán ba bước; nó mang mã kỳ đó. Khóa sự kiện mở rộng thành (hợp đồng, loại, kỳ, số lần tính), tức (mã bản tính, số lần tính). Không còn hóa đơn nào "không có kỳ đọc".
14. **Đã chốt (Q-05; chủ dự án duyệt 29/11):** không ai khởi động riêng việc tính hóa đơn lẻ: mọi bản tính kỳ được tính khi chốt kỳ, cho mọi hợp đồng được tính. Sự kiện kỳ đã chốt mang số bản tính đã tạo, nên kiểm tra lệch đếm đủ mọi hợp đồng. Đề xuất cũ (việc định kỳ mỗi giờ tìm hợp đồng đến ngày phát hành) bị bỏ.
15. **Đã chốt (Q-03; quyết định 29/11):** tháng tiền thuê thứ k bắt đầu ở ngày bắt đầu cộng k tháng, luôn tính từ ngày bắt đầu gốc; tháng thiếu ngày đó thì lấy ngày cuối tháng. Hạn đóng (trả trước) là ngày đầu của tháng tiền thuê.
16. **Đã chốt (Q-05, Q-16; chủ dự án duyệt 29/11):** trường hợp "đến ngày phát hành mà chưa có kỳ nào chốt" không còn, vì hóa đơn chỉ tồn tại sau khi kỳ chốt; chốt trễ thì phát hành trễ. Khi có nhiều kỳ đã chốt chưa lên hóa đơn thì lấy hết, mỗi kỳ một nhóm dòng riêng, tính bậc thang riêng.
17. **Đã chốt (Q-02; chủ dự án duyệt 29/11):** lịch lưu ngày phát hành trong tháng (1–28) cho cả hai kiểu lịch, không lưu số ngày trước hạn. Mặc định ngày 26. Với kiểu theo ngày bắt đầu, giao diện đề xuất sẵn ngày phát hành bằng ngày bắt đầu trừ 9 (nhỏ hơn 1 thì cộng 28) và hiện thêm "tức 9 ngày trước hạn" để dễ hiểu.
18. **Đã chốt (Q-01; quyết định 29/11):** bốn giá trị không độc lập. Chỉ hai kiểu lịch, (ngày cố định, tháng dương lịch) và (theo ngày bắt đầu, tháng tính từ ngày bắt đầu), mỗi kiểu nhân với trả trước và trả sau; danh sách tổ hợp gắn trong mã.
19. **Đã chốt (Q-08; quyết định 29/11):** quản trị đổi được mọi giá trị của lịch trên hợp đồng đang chạy, kể cả trả trước sang trả sau và kiểu lịch (khác đề xuất cũ là chỉ cho đổi khi còn nháp). Lịch mới áp dụng cho bản tính chưa tạo; phần lệch tự thành một dòng tiền thuê chia theo ngày; giao diện cho xem trước hóa đơn kế tiếp.
