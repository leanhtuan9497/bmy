# 11. Cấu hình phí và lịch nhắc

Nguồn: bản thiết kế mục 7.3, 7.2, 7.2b, 8.2, 8.3, 6.6, 6.7, 11b (mục 3, 7), mục 10 · Dịch vụ: Cho thuê (phí, chu kỳ, mẫu hợp đồng), Thông báo (lịch nhắc), Tài chính (tài khoản nhận tiền) · Màn hình: Cài đặt phí, chu kỳ, lịch nhắc

## Mục đích

Đặt một lần những thứ quyết định mọi hóa đơn về sau: mỗi cơ sở thu những khoản gì, tính kiểu nào, giá bao nhiêu; ngày nào đọc đồng hồ; lịch đóng tiền (hạn đóng, ngày phát hành, trả trước hay trả sau); nhắc khách vào những ngày nào; hợp đồng in theo mẫu nào. Chủ dự án yêu cầu cách tính phí "có thể setting riêng" theo cơ sở và theo hợp đồng, và ngày đóng tiền cũng là một cài đặt: "ngày đóng sẽ tự setting, ví dụ kể từ khi ký hợp đồng hoặc sẽ flexible" (7.2).

## Ai tham gia

- Quản trị: người duy nhất được sửa cấu hình của cơ sở (6.6), và người duy nhất được ghi đè phí hoặc sửa lịch đóng tiền của hợp đồng đã kích hoạt (Q-39).
- Nhân viên: xem được; không sửa cấu hình của cơ sở. Chỉ đặt được ghi đè phí và lịch đóng tiền trên hợp đồng còn nháp (Q-39).
- Cho thuê: dùng cấu hình phí, ngày đọc đồng hồ của cơ sở và lịch đóng tiền của từng hợp đồng khi tính tiền.
- Thông báo: dùng lịch nhắc.
- Tài chính: dùng tài khoản nhận tiền để sinh mã QR, dùng hạn đóng nhận kèm sự kiện từ Cho thuê để chuyển quá hạn.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: khi thêm một cơ sở (phải xong trước kỳ chốt đầu tiên và trước khi nhập hợp đồng); khi nhà nước đổi biểu giá điện; khi một hợp đồng có thỏa thuận riêng.
- Xong: cấu hình đã lưu. Nó có hiệu lực cho lần tính kế tiếp; hóa đơn đã tạo không đổi.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Quản trị | Đặt ngày đọc đồng hồ của cơ sở (mặc định 25, chỉ chọn 1–28) và bộ mặc định của lịch đóng tiền (xem "Lịch đóng tiền" bên dưới). Cơ sở không có đồng hồ cũng đặt ngày đọc, vì mọi cơ sở đều có kỳ (Q-10) | Cho thuê: ngày đọc và lịch đóng tiền mặc định của cơ sở | Không |
| 1b | Nhân viên hoặc quản trị trên hợp đồng nháp; chỉ quản trị khi hợp đồng đã kích hoạt (Q-39) | Sửa lịch đóng tiền cho riêng một hợp đồng | Cho thuê: lịch đóng tiền của hợp đồng | "Hợp đồng được tạo, sửa" |
| 2 | Quản trị | Khai báo các khoản phí mặc định của cơ sở, mỗi khoản một kiểu tính và đơn giá có ngày hiệu lực; khoản "cố định mỗi tháng" có thêm số lượng mặc định (phí dịch vụ 1, gửi xe 0) | Cho thuê: cấu hình phí cấp cơ sở | Không |
| 3 | Quản trị | Với khoản bậc thang: nhập bảng giá (các bậc, đơn giá) kèm ngày hiệu lực. Đổi giá của bất kỳ khoản nào thì thêm đơn giá mới có ngày hiệu lực, không sửa đơn giá cũ (Q-17). Bỏ một khoản phí là đặt "ngừng áp dụng từ ngày", không xóa | Cho thuê: đơn giá, bảng giá bậc thang | Không |
| 4 | Quản trị | Khai báo đồng hồ điện, nước cho từng phòng có đồng hồ | Cho thuê: đồng hồ | Không |
| 5 | Nhân viên hoặc quản trị trên hợp đồng nháp; chỉ quản trị khi hợp đồng đã kích hoạt (Q-39) | Ghi đè theo hợp đồng: đổi kiểu tính, đổi đơn giá (có ngày hiệu lực), đổi số lượng của khoản cố định (ví dụ số xe), hoặc bỏ một khoản | Cho thuê: điều khoản phí của hợp đồng | "Hợp đồng được tạo, sửa"; nếu hợp đồng có bản tính chưa phát hành thì nó được tự tính lại (Q-30) |
| 6 | Quản trị | Đặt lịch nhắc đóng tiền: các mốc so với hạn đóng (mặc định −3, 0, +1, +7 ngày) | Thông báo: lịch nhắc | Không |
| 7 | Quản trị | Tải lên và sửa mẫu hợp đồng: tệp DOCX có chỗ điền dạng `{{ten_truong}}` (Q-49) | Cho thuê: mẫu hợp đồng | Không |
| 8 | Quản trị | Đặt tài khoản nhận tiền (ngân hàng, số tài khoản, tên chủ tài khoản) | Tài chính: tài khoản nhận tiền | Không |

### Lịch đóng tiền (7.2b)

Việc ngày đóng tiền là một cài đặt đã được chủ dự án chốt. Lịch gồm ba lựa chọn (bản thiết kế 7.2b, sửa ngày 2026-11-29 theo Q-01 và Q-02):

| Giá trị | Lựa chọn | Mặc định của cơ sở |
|---|---|---|
| Kiểu lịch | **Ngày cố định:** hạn đóng là một ngày trong tháng (1–28, hoặc "ngày cuối tháng"), tháng tiền thuê là tháng dương lịch. **Theo ngày bắt đầu:** hạn đóng là ngày bắt đầu hợp đồng hằng tháng (vào ở ngày 16 thì hạn đóng là ngày 16), tháng tiền thuê tính từ ngày bắt đầu (16 tháng này đến 15 tháng sau) | Ngày cố định, ngày 5 |
| Tiền thuê | Trả trước (đóng cho tháng sắp ở) hoặc trả sau (đóng cho tháng đã ở) | Trả trước |
| Ngày phát hành | Một ngày trong tháng, từ 1 đến 28. Hóa đơn có hạn đóng D được phát hành vào ngày gần nhất mang số đó, không sau D | Ngày 26 |

- **Bốn tổ hợp (Q-01; quyết định 29/11):** hai kiểu lịch nhân với trả trước, trả sau. "Kiểu ngày đóng" và "tháng tiền thuê" không chọn riêng được; danh sách tổ hợp gắn trong mã.
- **Ngày phát hành, không phải số ngày trước hạn (Q-02; chủ dự án duyệt 29/11):** lịch lưu ngày phát hành trong tháng cho cả hai kiểu lịch. Khi người dùng chọn kiểu "theo ngày bắt đầu", giao diện đề xuất sẵn ngày phát hành bằng ngày bắt đầu trừ 9 (nhỏ hơn 1 thì cộng 28) và hiện, ví dụ, "phát hành ngày 7, tức 9 ngày trước hạn".
- **Mặc định ở cơ sở:** mỗi cơ sở giữ một bộ mặc định. Khi tạo hợp đồng, hệ thống **chép** bộ đó vào hợp đồng.
- **Ghi đè ở hợp đồng:** từng hợp đồng sửa riêng được mọi giá trị. Vì là bản chép, sửa bộ mặc định của cơ sở về sau **không** đổi hợp đồng đang chạy; nó chỉ áp cho hợp đồng tạo sau. Cho thuê lưu cờ "hợp đồng đã sửa riêng lịch hoặc phí" để giao diện ghi được "theo mặc định của cơ sở".
- **Hiệu lực khi sửa trên hợp đồng đang chạy (Q-08; quyết định 29/11):** quản trị đổi được mọi giá trị, kể cả trả trước sang trả sau. Lịch mới chỉ áp dụng cho bản tính chưa tạo; bản tính đã có, kể cả đã phát hành, giữ lịch và hạn đã lưu. Phần lệch tự thành một dòng tiền thuê chia theo ngày ([03](03-chu-ky-hang-thang.md)); giao diện cho xem trước hóa đơn kế tiếp trước khi lưu.
- **Đọc đồng hồ không thuộc lịch đóng tiền:** vẫn một ngày cho cả cơ sở (mặc định 25), không ghi đè theo hợp đồng.
- **Hạn đóng đi sang Tài chính** kèm sự kiện "khoản phải thu đã tính"; Tài chính không giữ lịch đóng tiền và không tự suy ra hạn, chỉ lùi hạn khi phát hành trễ (Q-07).
- Lịch nhắc tính theo hạn đóng của từng hóa đơn, nên không cần đổi khi hợp đồng có lịch riêng.

### Năm kiểu tính (7.3)

| Kiểu tính | Ví dụ | Cách tính | Cần gì |
|---|---|---|---|
| Theo đồng hồ, bậc thang | Điện theo biểu giá ngành điện | Lượng dùng chia vào các bậc, mỗi bậc một đơn giá | Đồng hồ, bảng giá có ngày hiệu lực |
| Theo đồng hồ, một giá | Nước theo khối | Lượng dùng × đơn giá | Đồng hồ, đơn giá |
| Theo đầu người | Nước khoán, rác | Số người ở × đơn giá | Số người ở trên hợp đồng: khách đứng tên cộng người ở cùng, tại ngày đọc của kỳ (Q-14) |
| Cố định mỗi tháng | Internet, phí dịch vụ, gửi xe | Đơn giá × số lượng (Q-15). Ví dụ gửi xe: 2 xe × 100.000 = 200.000 ₫ mỗi tháng; số lượng 0 thì không có dòng | Đơn giá; số lượng trên từng hợp đồng, mặc định lấy từ cơ sở |
| Phát sinh một lần | Sửa chữa do khách, phụ thu, giảm trừ, cọc bổ sung | Nhập tay vào kỳ (Q-21) | Không cấu hình trước |

Tiền thuê không phải một khoản phí cấu hình; nó lấy từ giá thuê theo giai đoạn của hợp đồng ([05](05-gia-han-va-tang-gia.md)).

Phí cố định và phí theo đầu người tính theo tháng dương lịch chứa ngày đọc của kỳ, cho mọi kiểu lịch đóng tiền (Q-14).

### Thứ tự áp dụng khi tính một hợp đồng

1. Lấy danh sách khoản phí mặc định của cơ sở còn áp dụng tại ngày đọc của kỳ.
2. Áp ghi đè của hợp đồng: khoản bị bỏ thì loại; khoản bị đổi kiểu tính, đơn giá hoặc số lượng thì dùng giá trị của hợp đồng.
3. Với mỗi khoản, dùng đơn giá có hiệu lực tại ngày đọc cuối kỳ; lưu đơn giá đã dùng vào bản tính (Q-17).
4. Thêm tiền thuê và các khoản phát sinh một lần của kỳ.

## Sơ đồ trạng thái

Cấu hình không có vòng đời; nó có **hiệu lực theo thời gian**:

- Mọi đơn giá (bậc thang, một giá, đầu người, cố định), ở cơ sở lẫn ở ghi đè của hợp đồng: nhiều bản, mỗi bản một ngày hiệu lực; bản dùng cho một kỳ là bản mới nhất có ngày hiệu lực không sau ngày đọc cuối kỳ. Tính lại một kỳ cũ dùng đơn giá có hiệu lực tại ngày đọc của kỳ đó (Q-17; quyết định 29/11).
- Khoản phí: đang áp dụng → ngừng áp dụng từ một ngày. Không xóa.
- Lịch đóng tiền: bộ mặc định của cơ sở áp cho hợp đồng tạo sau; lịch của một hợp đồng áp cho các bản tính chưa tạo của hợp đồng đó (7.2b; Q-08).
- Ngày đọc đồng hồ, lịch nhắc: bản thiết kế không nêu ngày hiệu lực; giá trị hiện tại áp cho lần kế tiếp.
- Mẫu hợp đồng: mỗi lần sinh tệp dùng mẫu hiện hành của cơ sở lúc sinh (kể cả cho hợp đồng tạo trước khi đổi mẫu); hệ thống không lưu tệp đã sinh, nên tệp đã in, ký và đính vào hợp đồng không đổi theo mẫu mới (kế hoạch 2e, việc 6; mặc định của nhóm xây, chờ chủ dự án duyệt).

## Quy tắc phải giữ

- Cách tính từng khoản phí cấu hình được theo cơ sở và theo hợp đồng (mục 3) (đã chốt).
- Mỗi khoản phí có một trong năm kiểu tính (7.3) (không nhãn).
- Mọi đơn giá có ngày hiệu lực, cả ở cơ sở lẫn ở ghi đè của hợp đồng; đổi giá là thêm đơn giá mới. Kỳ dùng đơn giá có hiệu lực tại ngày đọc cuối kỳ, không tách kỳ; mỗi bản tính lưu đơn giá đã dùng (7.3; Q-17; quyết định 29/11).
- Bỏ một khoản phí ở cơ sở là "ngừng áp dụng từ ngày", không xóa; ghi đè của hợp đồng cho khoản đó hết tác dụng theo (7.3; Q-17; quyết định 29/11).
- Kiểu "cố định mỗi tháng" là đơn giá nhân số lượng; số lượng đặt trên từng hợp đồng, cơ sở cho số lượng mặc định (phí dịch vụ 1, gửi xe 0); số lượng 0 thì không có dòng (7.3; Q-15; quyết định 29/11).
- Phí cố định và phí theo đầu người tính theo tháng dương lịch chứa ngày đọc của kỳ, cho mọi kiểu lịch; số người là khách đứng tên cộng người ở cùng ghi trên hợp đồng tại ngày đọc của kỳ; muốn khác (trẻ em) thì ghi đè đơn giá (Q-14; quyết định 29/11).
- Mặc định ở cấp cơ sở; hợp đồng ghi đè được: đổi kiểu tính, đổi đơn giá, bỏ khoản phí (7.3) (không nhãn).
- Tiền thuê là khoản riêng, lấy từ giá thuê theo giai đoạn (7.3) (không nhãn).
- Cho phép tách điện dùng chung thành một khoản phí dịch vụ riêng. Hệ thống không tự kiểm tra tính hợp pháp của đơn giá; người vận hành chịu trách nhiệm (7.3) (không nhãn).
- Mỗi cơ sở cấu hình một ngày đọc đồng hồ (mặc định 25) và một lịch đóng tiền mặc định (8.2) (không nhãn). Đọc đồng hồ luôn theo cơ sở (7.2b) (đề xuất).
- Ngày đọc chỉ chọn 1–28; ngày đóng kiểu cố định 1–28 hoặc "ngày cuối tháng"; ngày phát hành 1–28. Mọi cơ sở đều có kỳ và ngày đọc, kể cả cơ sở không có đồng hồ (7.2b; Q-10; quyết định 29/11).
- Lịch đóng tiền là một cài đặt: mặc định ở cơ sở, sửa riêng được trên từng hợp đồng. Cấu hình phải cho phép, và mọi phép tính phải chạy đúng với, cả trả trước lẫn trả sau, cả kiểu ngày cố định lẫn theo ngày bắt đầu hợp đồng (7.2, 7.2b; cài đặt đã chốt).
- Lịch đóng tiền gồm kiểu lịch (ngày cố định hoặc theo ngày bắt đầu), trả trước hay trả sau, và ngày phát hành; chỉ có bốn tổ hợp. Mặc định: ngày cố định ngày 5, trả trước, phát hành ngày 26 (7.2b; Q-01; quyết định 29/11).
- Lịch lưu ngày phát hành trong tháng (1–28), không lưu số ngày trước hạn (7.2b; Q-02; chủ dự án duyệt 29/11).
- Bộ mặc định được chép vào hợp đồng lúc tạo (7.2b) (đề xuất). Sửa lịch của hợp đồng đang chạy chỉ áp dụng cho bản tính chưa tạo; mọi giá trị đều đổi được (7.2b; Q-08; quyết định 29/11).
- Cho thuê giữ lịch đóng tiền và gửi hạn đóng kèm sự kiện "khoản phải thu đã tính", kể cả hóa đơn đầu; Tài chính không tự suy ra hạn (7.2b) (đề xuất; Q-36).
- Lịch nhắc cấu hình được: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày; thuộc Thông báo (11b mục 3) (đã chốt).
- Thông báo gửi cho khách có email; với Zalo chỉ có nút sao chép tin nhắn và đường link (8.2 bước 5) (không nhãn).
- Tạo tệp hợp đồng từ mẫu, điền sẵn thông tin khách và phòng (11b mục 7) (đã chốt). Mẫu là tệp DOCX có chỗ điền dạng `{{ten_truong}}`; hệ thống sinh tệp DOCX đã điền, người vận hành in và ký; phần 1 không chuyển sang PDF (Q-49; quyết định 29/11).
- Cấu hình phí và chu kỳ (đơn giá, lịch mặc định, ngày đọc của cơ sở), lịch nhắc, mẫu hợp đồng, tài khoản nhận tiền chỉ quản trị sửa được (6.6) (không nhãn; mục có sửa 28/11).
- Ghi đè phí và lịch đóng tiền của **một hợp đồng**: nhân viên đặt được khi hợp đồng còn nháp; sau khi kích hoạt chỉ quản trị sửa (6.6; Q-39; chủ dự án duyệt 29/11).
- Phần 1 chỉ cấu hình và đối soát một tài khoản nhận tiền; dữ liệu để sẵn chỗ cho mỗi cơ sở một tài khoản (8.3) (đề xuất).
- Đơn giá là số nguyên đồng; kết quả làm tròn đến đồng (6.7) (không nhãn), kiểu nửa lên (Q-11).
- Ngưỡng bậc thang không chia theo ngày khi tháng không trọn (8.2) (đề xuất).
- Không có phí trễ hạn tự động (mục 4) (không nhãn).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Khoản phải thu đã tính | Cho thuê | Tài chính | Kết quả của cấu hình phí đi sang Tài chính dưới dạng các dòng đã tính, kèm hạn đóng tính từ lịch đóng tiền của hợp đồng; Tài chính không nhận cấu hình |
| Hợp đồng được tạo, sửa | Cho thuê | Thông báo, Bảo trì, Tài sản | Ghi đè phí hoặc sửa lịch đóng tiền làm hợp đồng đổi phiên bản; bên nghe không dùng hai phần này |
| Hóa đơn đã phát hành / đã thu đủ / quá hạn | Tài chính | Thông báo | Thông báo biết hạn đóng để áp lịch nhắc, và biết khi nào thôi nhắc |

Bảng 6.5 không có sự kiện nào mang cấu hình. Mỗi dịch vụ giữ phần cấu hình của mình; giao diện ghi vào từng dịch vụ.

## Ngoại lệ và sửa sai

- **Nhập sai đơn giá, phát hiện trước khi chốt kỳ:** sửa lại; chưa có gì được tính.
- **Phát hiện sau khi chốt:** sửa cấu hình rồi tính lại từng hợp đồng bị ảnh hưởng ([12](12-sua-sai-va-ghi-dao.md)). Sửa cấu hình của cơ sở không tự tính lại hóa đơn nào. (Sửa dữ liệu của riêng một hợp đồng thì khác: bản tính chưa phát hành của hợp đồng đó được tự tính lại, Q-30.)
- **Nhà nước đổi biểu giá điện giữa kỳ:** thêm bảng mới với ngày hiệu lực. Kỳ vắt qua ngày đó dùng trọn bảng có hiệu lực tại ngày đọc cuối kỳ; ví dụ bảng mới hiệu lực 15/11 thì kỳ 11 (26/10–25/11) dùng trọn bảng mới (Q-17).
- **Bỏ một khoản phí ở cấp cơ sở khi có hợp đồng đang ghi đè khoản đó:** khoản phí không bị xóa, chỉ ngừng áp dụng từ một ngày; ghi đè của hợp đồng hết tác dụng theo (Q-17).
- **Đổi kiểu tính sang "theo đồng hồ" cho phòng chưa có đồng hồ:** chốt kỳ sẽ bị chặn vì thiếu chỉ số bắt buộc. Nên chặn ngay lúc cấu hình.
- **Đổi lịch đóng tiền của hợp đồng sau khi đã phát hành:** hóa đơn đã phát hành giữ hạn cũ; lịch mới áp cho các bản tính chưa tạo, phần lệch thành một dòng tiền thuê chia theo ngày (Q-08).
- **Đổi bộ mặc định của cơ sở:** hợp đồng đang chạy không tự đổi, kể cả hợp đồng chưa từng sửa lịch. Muốn đổi cả cơ sở thì phải sửa từng hợp đồng (xem điểm còn mở 12).
- **Đổi ngày đọc đồng hồ của cơ sở:** phép gán tháng tiền thuê vào kỳ dùng ngày đọc theo cài đặt, nên đổi ngày đọc có thể đổi kỳ được gán của các tháng chưa tính; không ngày nào bị thu trùng vì tiền thuê luôn tính tiếp từ T ([03](03-chu-ky-hang-thang.md); Q-04, Q-12).
- **Đổi lịch nhắc khi đang có hóa đơn chưa thu:** áp cho các mốc chưa tới; mốc đã nhắc không nhắc lại.
- **Đơn giá trái quy định:** hệ thống không chặn (7.3).

## Ví dụ trong dữ liệu mẫu

- Bảng giá mẫu của Apartment: điện bậc thang 0–100 kWh 2.000 ₫, 101–200 kWh 2.500 ₫, trên 200 kWh 3.000 ₫; nước 17.000 ₫/m³; phí dịch vụ 300.000 ₫/phòng; gửi xe 100.000 ₫/xe (kiểu cố định, tính theo số lượng xe trên hợp đồng; chưa hợp đồng mẫu nào gửi xe). Đây là số mẫu, không phải biểu giá thật. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 3.
- Villa: chỉ có tiền thuê 45.000.000 ₫; điện nước khách trả thẳng nhà cung cấp, tức là cơ sở này không có khoản phí theo đồng hồ (mục 3). Villa vẫn có kỳ: chốt 25/11, `HD2611VILLA` phát hành 26/11.
- Chu kỳ của Apartment: đọc đồng hồ ngày 25; lịch đóng tiền mặc định là trả trước, tháng dương lịch, hạn đóng ngày 5, phát hành ngày 26. Mọi hợp đồng mẫu dùng bộ mặc định; chưa có ví dụ lịch riêng (mục 2).
- Lịch nhắc chạy thật trên `HD2610P203`: 02/11, 05/11, 06/11, 12/11, đều lúc 08:00 (mục 6).

## Kiểm thử cần có

- Mỗi kiểu tính cho ra đúng số với bảng giá mẫu: 145 kWh = 312.500; 262 kWh = 636.000; 11 m³ = 187.000.
- Bảng bậc thang: bậc không liên tục hoặc chồng nhau bị từ chối; bậc cuối không có trần; một bậc duy nhất.
- Hai bảng giá, ngày hiệu lực khác nhau: kỳ có ngày đọc trước ngày hiệu lực dùng bảng cũ, kỳ có ngày đọc từ ngày đó dùng trọn bảng mới; hai bảng cùng ngày hiệu lực bị từ chối.
- Ngày hiệu lực cho mọi đơn giá: đổi đơn giá nước và phí dịch vụ với ngày hiệu lực ở giữa hai kỳ; tính lại kỳ cũ vẫn ra giá cũ; bản tính lưu đơn giá đã dùng.
- Ngừng áp dụng một khoản phí từ một ngày: kỳ có ngày đọc sau ngày đó không còn dòng phí, kể cả ở hợp đồng đang ghi đè khoản đó; kỳ trước không đổi.
- Ghi đè: hợp đồng đổi đơn giá nước; hợp đồng bỏ phí dịch vụ; hợp đồng đổi nước từ đồng hồ sang đầu người. Hợp đồng khác trong cùng cơ sở không bị ảnh hưởng.
- Theo đầu người: 1 người, 4 người; số người gồm khách đứng tên và người ở cùng, lấy tại ngày đọc của kỳ.
- Cố định có số lượng: gửi xe 0 xe không có dòng; 2 xe × 100.000 = 200.000 ₫; hợp đồng mới nhận số lượng mặc định của cơ sở.
- Sửa cấu hình của cơ sở sau khi kỳ đã chốt: hóa đơn nháp và đã phát hành không đổi cho đến khi bấm tính lại.
- Quyền: nhân viên sửa cấu hình của cơ sở (đơn giá, lịch mặc định, ngày đọc, lịch nhắc, mẫu hợp đồng, tài khoản nhận tiền): 403 ở cả ba dịch vụ; nhân viên xem: được. Nhân viên ghi đè phí và sửa lịch trên hợp đồng nháp: được; trên hợp đồng đã kích hoạt: 403.
- Ngày đọc, ngày phát hành là 29, 30, 31: bị từ chối. Ngày đóng kiểu cố định 29–31: bị từ chối, trừ "ngày cuối tháng", cho hạn đúng ngày cuối ở tháng 30 ngày và tháng 2. Hạn đóng "ngày 5 tháng sau" qua ranh giới năm (kỳ 12 → 05/01).
- Lịch đóng tiền: hợp đồng mới nhận đúng bộ mặc định của cơ sở tại lúc tạo; sửa bộ mặc định sau đó không đổi hợp đồng đã có; sửa lịch của một hợp đồng không đổi hợp đồng khác cùng cơ sở.
- Sửa lịch của hợp đồng đang chạy: hóa đơn đã phát hành giữ hạn cũ; bản tính kế tiếp dùng lịch mới. Bốn tổ hợp (ngày cố định hoặc theo ngày bắt đầu, trả trước hoặc trả sau) đều lưu được và cho hạn đóng đúng; tổ hợp khác (ví dụ theo ngày bắt đầu với tháng dương lịch) không biểu diễn được hoặc bị từ chối.
- Ngày phát hành: hạn 05/03 với ngày phát hành 26 cho 26/02; kiểu theo ngày bắt đầu 16 được đề xuất sẵn ngày 7; bắt đầu ngày 5 được đề xuất ngày 24 (5 − 9 + 28).
- Cơ sở không có đồng hồ: vẫn có ngày đọc và kỳ; chốt được mà không cần chỉ số.
- Lịch nhắc: mốc âm, 0, dương; trùng mốc bị từ chối; xóa hết mốc thì không nhắc.
- Mẫu hợp đồng DOCX: điền đúng tên có dấu, ngày theo định dạng Việt Nam, số tiền có dấu chấm ngăn nghìn; trường thiếu dữ liệu không làm hỏng tệp; tệp sinh ra là DOCX. *(Đã có, kế hoạch 2e việc 6: `ContractDocumentApiTest`, `ContractTemplateFieldsTest`; tệp sinh ra mới kiểm về cấu trúc, chưa mở bằng Word.)*
- Tài khoản nhận tiền đổi: mã QR của hóa đơn chưa thu dùng tài khoản mới.

## Màn hình liên quan

- [Cài đặt phí, chu kỳ, lịch nhắc](../man-hinh/11-settings.md)
- [Tạo hợp đồng](../man-hinh/09-contract.md), [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md) (ghi đè phí, lịch đóng tiền riêng, tệp từ mẫu)
- [Chốt kỳ và hóa đơn nháp](../man-hinh/03-billing.md), [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md) (lịch sử nhắc)

## Điểm còn mở

Các điểm 1 đến 6, 9, 10, 13 đến 16 đã có lời đáp trong [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md). Các điểm 7, 8 (Thông báo), 11 (pháp lý) và 12 còn mở. Số thứ tự giữ nguyên để các tham chiếu dạng `11#13` không lệch.

1. **Đã chốt (Q-10, Q-03; quyết định 29/11):** ngày đọc đồng hồ chỉ chọn 1–28; ngày đóng kiểu cố định 1–28 hoặc "ngày cuối tháng"; ngày phát hành 1–28. Hợp đồng theo ngày bắt đầu mà bắt đầu ngày 29–31: tháng thiếu ngày đó thì lấy ngày cuối tháng, luôn tính từ ngày bắt đầu gốc ([03](03-chu-ky-hang-thang.md)).
2. **Đã chốt (Q-13, Q-34, Q-36; quyết định 29/11):** hạn đóng có trong mọi sự kiện "khoản phải thu đã tính", kể cả loại hóa đơn đầu; Tài chính không giữ lịch đóng tiền.
3. **Đã chốt (Q-39; chủ dự án duyệt 29/11):** nhân viên đặt được ghi đè phí và lịch đóng tiền khi tạo, sửa hợp đồng nháp; sau khi kích hoạt chỉ quản trị sửa. Cấu hình của cơ sở vẫn chỉ quản trị.
4. **Đã chốt (Q-17; quyết định 29/11):** mọi đơn giá đều có ngày hiệu lực như bảng bậc thang; mỗi bản tính lưu đơn giá đã dùng, nên tính lại một kỳ cũ không ra giá mới.
5. **Đã chốt (Q-17; quyết định 29/11):** bỏ khoản phí ở cấp cơ sở là "ngừng áp dụng từ ngày", không xóa; ghi đè của hợp đồng hết tác dụng theo.
6. **Đã chốt (Q-14; quyết định 29/11):** "số người ở" là khách đứng tên cộng mọi người ở cùng ghi trên hợp đồng, tại ngày đọc của kỳ; muốn khác (trẻ em) thì ghi đè đơn giá.
7. Lịch nhắc đặt chung toàn hệ thống hay theo cơ sở? Giờ gửi? Bản thiết kế không nêu; dữ liệu mẫu gửi lúc 08:00. (đề xuất) Theo cơ sở, giờ gửi 08:00 cố định ở phần 1. *(Thuộc Thông báo; để kế hoạch 4 chốt.)*
8. Mẫu tin nhắn nhắc đóng tiền và tin sao chép cho Zalo có cấu hình được không? Bản thiết kế chỉ nhắc "mẫu hợp đồng" là cấu hình. (đề xuất) Phần 1 dùng nội dung cố định song ngữ trong mã; chưa làm trình sửa mẫu tin. *(Thuộc Thông báo; để kế hoạch 4 chốt.)*
9. **Đã chốt (Q-49; quyết định 29/11):** mẫu hợp đồng là tệp DOCX có chỗ điền dạng `{{ten_truong}}`; hệ thống sinh tệp DOCX đã điền, không chuyển sang PDF ở phần 1. Danh sách trường điền sẵn chốt ở kế hoạch 2e, cần mẫu hợp đồng thật của chủ dự án.
   **Đã xây (kế hoạch 2e, việc 6):** mỗi cơ sở một mẫu hiện hành; quản trị tải lên (`.docx`, tối đa 2 MB), mẫu mới thay và xóa mẫu cũ; tệp hỏng, có macro, gắn mẫu Word bên ngoài hay liên kết nội dung ngoài tệp, có chỗ điền sai dạng, không điền được hoặc có trường hệ thống không biết bị từ chối ngay lúc tải lên, kèm câu hướng dẫn sửa trong Word. Quản trị và nhân viên sinh tệp hợp đồng cho mọi hợp đồng trừ hợp đồng đã hủy (cả hợp đồng nhập); tệp sinh ra không được lưu, người vận hành in, ký rồi đính tệp đã ký vào hợp đồng (tệp đính kèm `SIGNED_CONTRACT`). 23 trường điền sẵn: tên chủ nhà, cơ sở, địa chỉ, mã và tên phòng; họ tên, số giấy tờ, ngày sinh, quốc tịch, điện thoại, email của khách; số người ở và người ở cùng; ngày bắt đầu, kết thúc; giá thuê tại ngày bắt đầu và cọc (số và chữ); câu lịch đóng tiền; các khoản phí với đơn giá hiện hành (đã tính ghi đè; điện nước bậc thang ghi "theo bảng giá bậc thang của cơ sở"); ngày lập (số và chữ). Danh sách đầy đủ, cách đọc và ví dụ: `docs/dich-vu/leasing-service.md`, mục "Mẫu hợp đồng và sinh tệp hợp đồng". **Danh sách trường và cách đọc là đề xuất của nhóm xây, chờ mẫu thật và duyệt của chủ dự án**; có mẫu thật thì chỉ thêm trường, không đổi cơ chế.
10. **Đã chốt (Q-15; quyết định 29/11):** kiểu "cố định mỗi tháng" có thêm số lượng trên từng hợp đồng; cơ sở cho mỗi khoản một số lượng mặc định (phí dịch vụ 1, gửi xe 0, khác đề xuất cũ là mặc định 1 cho mọi khoản); số lượng 0 thì không có dòng.
11. Pháp lý chưa xác minh (mục 10): cách tính giá điện cho người thuê theo Nghị định 133/2026 (số hiệu chưa đối chiếu). Cần hỏi trước khi nhập giá thật.
12. Hợp đồng "theo mặc định của cơ sở" là bản chép tại lúc tạo (7.2b), nên đổi bộ mặc định không lan sang hợp đồng đang chạy. Có cần thao tác "áp bộ mặc định mới cho mọi hợp đồng chưa sửa riêng" không? Tài liệu quyết định đã chọn một nửa: Cho thuê lưu cờ "hợp đồng đã sửa riêng lịch hoặc phí" để giao diện ghi được "theo mặc định của cơ sở"; thao tác áp hàng loạt thì chưa làm và chưa quyết.
13. **Đã chốt (Q-02; chủ dự án duyệt 29/11):** lịch lưu ngày phát hành trong tháng (1–28) cho cả hai kiểu lịch, không lưu "số ngày trước hạn"; mặc định ngày 26. Không còn giới hạn "0 đến 20 ngày" nào phải đặt.
14. **Đã chốt (Q-01, Q-08; quyết định 29/11):** chỉ bốn tổ hợp được phép; quản trị đổi được mọi giá trị trên hợp đồng đang chạy, kể cả trả trước sang trả sau, và lịch mới áp cho bản tính chưa tạo. Xem [03](03-chu-ky-hang-thang.md) điểm 18 và 19.
15. **Đã chốt (Q-14; quyết định 29/11):** phí cố định và phí theo đầu người tính theo tháng dương lịch chứa ngày đọc của kỳ, không theo tháng tiền thuê của hợp đồng.
16. **Đã chốt (Q-10; quyết định 29/11):** villa và các cơ sở không có đồng hồ **vẫn có** ngày đọc và kỳ; kỳ không đòi chỉ số, người vận hành vẫn bấm chốt. Điều này trái đề xuất cũ của tệp ("không mở kỳ đọc"), để mọi cơ sở đi một đường.
