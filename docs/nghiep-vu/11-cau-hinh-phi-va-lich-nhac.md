# 11. Cấu hình phí và lịch nhắc

Nguồn: bản thiết kế mục 7.3, 7.2, 8.2, 8.3, 6.6, 6.7, 11b (mục 3, 7), mục 10 · Dịch vụ: Cho thuê (phí, chu kỳ, mẫu hợp đồng), Thông báo (lịch nhắc), Tài chính (tài khoản nhận tiền) · Màn hình: Cài đặt phí, chu kỳ, lịch nhắc

## Mục đích

Đặt một lần những thứ quyết định mọi hóa đơn về sau: mỗi cơ sở thu những khoản gì, tính kiểu nào, giá bao nhiêu; ngày nào đọc đồng hồ, phát hành, đến hạn; nhắc khách vào những ngày nào; hợp đồng in theo mẫu nào. Chủ dự án yêu cầu cách tính phí "có thể setting riêng" theo cơ sở và theo hợp đồng.

## Ai tham gia

- Quản trị: người duy nhất được sửa cấu hình (6.6).
- Nhân viên: xem được, không sửa.
- Cho thuê: dùng cấu hình phí và ba ngày khi tính tiền.
- Thông báo: dùng lịch nhắc.
- Tài chính: dùng tài khoản nhận tiền để sinh mã QR, dùng hạn đóng để chuyển quá hạn.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: khi thêm một cơ sở (phải xong trước kỳ chốt đầu tiên và trước khi nhập hợp đồng); khi nhà nước đổi biểu giá điện; khi một hợp đồng có thỏa thuận riêng.
- Xong: cấu hình đã lưu. Nó có hiệu lực cho lần tính kế tiếp; hóa đơn đã tạo không đổi.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Quản trị | Đặt ba ngày của cơ sở: ngày đọc đồng hồ, ngày phát hành, ngày hạn đóng (mặc định 25, 26, ngày 5 tháng sau) | Cho thuê: cấu hình chu kỳ của cơ sở | Xem điểm còn mở 2 |
| 2 | Quản trị | Khai báo các khoản phí mặc định của cơ sở, mỗi khoản một kiểu tính và đơn giá | Cho thuê: cấu hình phí cấp cơ sở | Không |
| 3 | Quản trị | Với khoản bậc thang: nhập bảng giá (các bậc, đơn giá) kèm ngày hiệu lực. Đổi giá thì thêm bảng mới, không sửa bảng cũ | Cho thuê: bảng giá bậc thang | Không |
| 4 | Quản trị | Khai báo đồng hồ điện, nước cho từng phòng có đồng hồ | Cho thuê: đồng hồ | Không |
| 5 | Quản trị (xem điểm còn mở 3) | Ghi đè theo hợp đồng: đổi kiểu tính, đổi đơn giá, hoặc bỏ một khoản | Cho thuê: điều khoản phí của hợp đồng | "Hợp đồng được tạo, sửa" |
| 6 | Quản trị | Đặt lịch nhắc đóng tiền: các mốc so với hạn đóng (mặc định −3, 0, +1, +7 ngày) | Thông báo: lịch nhắc | Không |
| 7 | Quản trị | Tải lên và sửa mẫu hợp đồng, có chỗ điền sẵn thông tin khách và phòng | Cho thuê: mẫu hợp đồng | Không |
| 8 | Quản trị | Đặt tài khoản nhận tiền (ngân hàng, số tài khoản, tên chủ tài khoản) | Tài chính: tài khoản nhận tiền | Không |

### Năm kiểu tính (7.3)

| Kiểu tính | Ví dụ | Cách tính | Cần gì |
|---|---|---|---|
| Theo đồng hồ, bậc thang | Điện theo biểu giá ngành điện | Lượng dùng chia vào các bậc, mỗi bậc một đơn giá | Đồng hồ, bảng giá có ngày hiệu lực |
| Theo đồng hồ, một giá | Nước theo khối | Lượng dùng × đơn giá | Đồng hồ, đơn giá |
| Theo đầu người | Nước khoán, rác | Số người ở × đơn giá | Số người ở trên hợp đồng |
| Cố định mỗi tháng | Internet, phí dịch vụ, gửi xe | Số tiền cố định | Số tiền |
| Phát sinh một lần | Sửa chữa do khách, phụ thu | Nhập tay vào kỳ | Không cấu hình trước |

Tiền thuê không phải một khoản phí cấu hình; nó lấy từ giá thuê theo giai đoạn của hợp đồng ([05](05-gia-han-va-tang-gia.md)).

### Thứ tự áp dụng khi tính một hợp đồng

1. Lấy danh sách khoản phí mặc định của cơ sở.
2. Áp ghi đè của hợp đồng: khoản bị bỏ thì loại; khoản bị đổi kiểu tính hoặc đơn giá thì dùng giá trị của hợp đồng.
3. Thêm tiền thuê và các khoản phát sinh một lần của kỳ.

## Sơ đồ trạng thái

Cấu hình không có vòng đời; nó có **hiệu lực theo thời gian**:

- Bảng giá bậc thang: nhiều bảng, mỗi bảng một ngày hiệu lực; bảng dùng cho một lần tính là bảng mới nhất có ngày hiệu lực không sau ngày tham chiếu.
- Các cấu hình khác (đơn giá một giá, phí cố định, ba ngày, lịch nhắc): bản thiết kế không nêu ngày hiệu lực; giá trị hiện tại áp cho lần tính kế tiếp. Xem điểm còn mở 4.
- Mẫu hợp đồng: bản hiện tại dùng cho hợp đồng tạo sau; tệp đã tạo không đổi.

## Quy tắc phải giữ

- Cách tính từng khoản phí cấu hình được theo cơ sở và theo hợp đồng (mục 3) (đã chốt).
- Mỗi khoản phí có một trong năm kiểu tính (7.3) (không nhãn).
- Bảng giá bậc thang có ngày hiệu lực, sửa được khi nhà nước đổi biểu giá (7.3) (không nhãn).
- Mặc định ở cấp cơ sở; hợp đồng ghi đè được: đổi kiểu tính, đổi đơn giá, bỏ khoản phí (7.3) (không nhãn).
- Tiền thuê là khoản riêng, lấy từ giá thuê theo giai đoạn (7.3) (không nhãn).
- Cho phép tách điện dùng chung thành một khoản phí dịch vụ riêng. Hệ thống không tự kiểm tra tính hợp pháp của đơn giá; người vận hành chịu trách nhiệm (7.3) (không nhãn).
- Mỗi cơ sở cấu hình ba ngày; mặc định đọc 25, phát hành 26, hạn đóng ngày 5 tháng sau (8.2) (không nhãn).
- Hạn đóng lấy theo cấu hình của cơ sở; hợp đồng không có ngày thanh toán riêng (7.2) (đề xuất).
- Lịch nhắc cấu hình được: trước hạn 3 ngày, đúng hạn, sau hạn 1 và 7 ngày; thuộc Thông báo (11b mục 3) (đã chốt).
- Thông báo gửi cho khách có email; với Zalo chỉ có nút sao chép tin nhắn và đường link (8.2 bước 5) (không nhãn).
- Tạo tệp hợp đồng từ mẫu, điền sẵn thông tin khách và phòng (11b mục 7) (đã chốt).
- Cấu hình phí và chu kỳ, lịch nhắc, mẫu hợp đồng, tài khoản nhận tiền chỉ quản trị sửa được (6.6) (không nhãn; mục có sửa 28/11).
- Phần 1 chỉ cấu hình và đối soát một tài khoản nhận tiền; dữ liệu để sẵn chỗ cho mỗi cơ sở một tài khoản (8.3) (đề xuất).
- Đơn giá là số nguyên đồng; kết quả làm tròn đến đồng (6.7) (không nhãn).
- Ngưỡng bậc thang không chia theo ngày khi tháng không trọn (8.2) (đề xuất).
- Không có phí trễ hạn tự động (mục 4) (không nhãn).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Khoản phải thu của kỳ đã chốt | Cho thuê | Tài chính | Kết quả của cấu hình phí đi sang Tài chính dưới dạng các dòng đã tính; Tài chính không nhận cấu hình |
| Hợp đồng được tạo, sửa | Cho thuê | Thông báo, Bảo trì, Tài sản | Ghi đè phí làm hợp đồng đổi phiên bản; bên nghe không dùng phần phí |
| Hóa đơn đã phát hành / đã thu đủ / quá hạn | Tài chính | Thông báo | Thông báo biết hạn đóng để áp lịch nhắc, và biết khi nào thôi nhắc |

Bảng 6.5 không có sự kiện nào mang cấu hình. Mỗi dịch vụ giữ phần cấu hình của mình; giao diện ghi vào từng dịch vụ.

## Ngoại lệ và sửa sai

- **Nhập sai đơn giá, phát hiện trước khi chốt kỳ:** sửa lại; chưa có gì được tính.
- **Phát hiện sau khi chốt:** sửa cấu hình rồi tính lại từng hợp đồng bị ảnh hưởng ([12](12-sua-sai-va-ghi-dao.md)). Sửa cấu hình không tự tính lại hóa đơn nào.
- **Nhà nước đổi biểu giá điện giữa kỳ:** thêm bảng mới với ngày hiệu lực. Kỳ vắt qua ngày đó dùng bảng nào: xem [03](03-chu-ky-hang-thang.md) điểm còn mở 6.
- **Bỏ một khoản phí ở cấp cơ sở khi có hợp đồng đang ghi đè khoản đó:** ghi đè thành mồ côi. Xem điểm còn mở 5.
- **Đổi kiểu tính sang "theo đồng hồ" cho phòng chưa có đồng hồ:** chốt kỳ sẽ bị chặn vì thiếu chỉ số bắt buộc. Nên chặn ngay lúc cấu hình.
- **Đổi ngày hạn đóng sau khi đã phát hành:** hóa đơn đã phát hành giữ hạn cũ.
- **Đổi lịch nhắc khi đang có hóa đơn chưa thu:** áp cho các mốc chưa tới; mốc đã nhắc không nhắc lại.
- **Đơn giá trái quy định:** hệ thống không chặn (7.3).

## Ví dụ trong dữ liệu mẫu

- Bảng giá mẫu của Apartment: điện bậc thang 0–100 kWh 2.000 ₫, 101–200 kWh 2.500 ₫, trên 200 kWh 3.000 ₫; nước 17.000 ₫/m³; phí dịch vụ 300.000 ₫/phòng; gửi xe 100.000 ₫/xe. Đây là số mẫu, không phải biểu giá thật. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 3.
- Villa: chỉ có tiền thuê 45.000.000 ₫; điện nước khách trả thẳng nhà cung cấp, tức là cơ sở này không có khoản phí theo đồng hồ (mục 3).
- Chu kỳ của Apartment: 25, 26, ngày 5 (mục 2).
- Lịch nhắc chạy thật trên `HD2610P203`: 02/11, 05/11, 06/11, 12/11, đều lúc 08:00 (mục 6).

## Kiểm thử cần có

- Mỗi kiểu tính cho ra đúng số với bảng giá mẫu: 145 kWh = 312.500; 262 kWh = 636.000; 11 m³ = 187.000.
- Bảng bậc thang: bậc không liên tục hoặc chồng nhau bị từ chối; bậc cuối không có trần; một bậc duy nhất.
- Hai bảng giá, ngày hiệu lực khác nhau: kỳ trước ngày dùng bảng cũ, kỳ sau dùng bảng mới; hai bảng cùng ngày hiệu lực bị từ chối.
- Ghi đè: hợp đồng đổi đơn giá nước; hợp đồng bỏ phí dịch vụ; hợp đồng đổi nước từ đồng hồ sang đầu người. Hợp đồng khác trong cùng cơ sở không bị ảnh hưởng.
- Theo đầu người: 1 người, 4 người; số người gồm khách đứng tên và người ở cùng (theo định nghĩa ở điểm còn mở 6).
- Sửa cấu hình sau khi kỳ đã chốt: hóa đơn nháp và đã phát hành không đổi cho đến khi bấm tính lại.
- Nhân viên sửa bất kỳ cấu hình nào: 403 ở cả ba dịch vụ. Nhân viên xem: được.
- Ba ngày: ngày 31 ở tháng 30 ngày và tháng 2, theo quyết định ở điểm còn mở 1; hạn đóng "ngày 5 tháng sau" qua ranh giới năm (kỳ 12 → 05/01).
- Lịch nhắc: mốc âm, 0, dương; trùng mốc bị từ chối; xóa hết mốc thì không nhắc.
- Mẫu hợp đồng: điền đúng tên có dấu, ngày theo định dạng Việt Nam, số tiền có dấu chấm ngăn nghìn; trường thiếu dữ liệu không làm hỏng tệp.
- Tài khoản nhận tiền đổi: mã QR của hóa đơn chưa thu dùng tài khoản mới.

## Màn hình liên quan

- [Cài đặt phí, chu kỳ, lịch nhắc](../man-hinh/11-settings.md)
- [Tạo hợp đồng](../man-hinh/09-contract.md), [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md) (ghi đè phí, tệp từ mẫu)
- [Chốt kỳ và hóa đơn nháp](../man-hinh/03-billing.md), [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md) (lịch sử nhắc)

## Điểm còn mở

0. **Tiền thuê đóng trước hay đóng sau** (chưa chốt; thiết kế giả định đóng trước). (đề xuất) Dù chốt thế nào, không biến nó thành một cấu hình theo cơ sở ở phần 1: hai cách tính cùng tồn tại sẽ nhân đôi số ca kiểm thử của hóa đơn đầu và quyết toán.
1. Ngày cấu hình là 29, 30, 31 trong tháng ngắn. (đề xuất) Chỉ cho chọn 1–28.
2. Hạn đóng và ngày phát hành cấu hình ở Cho thuê, nhưng Tài chính cần hạn đóng để ghi lên hóa đơn và chuyển quá hạn. 6.5 không nói nó đi đường nào. (đề xuất) Sự kiện "Khoản phải thu của kỳ đã chốt" mang sẵn hạn đóng do Cho thuê tính; Tài chính không giữ cấu hình chu kỳ.
3. Ghi đè phí theo hợp đồng là "cấu hình" (chỉ quản trị) hay một phần của việc tạo hợp đồng (nhân viên làm được)? 6.6 không nói. (đề xuất) Nhân viên đặt được khi tạo hợp đồng nháp; sau khi kích hoạt chỉ quản trị sửa.
4. Chỉ bảng bậc thang có ngày hiệu lực. Đổi đơn giá nước hoặc phí dịch vụ giữa chừng sẽ áp ngay cho kỳ đang mở, và tính lại một kỳ cũ sẽ ra giá mới. (đề xuất) Mọi đơn giá đều có ngày hiệu lực như bảng bậc thang; lần tính lưu lại giá đã dùng.
5. Bỏ khoản phí ở cấp cơ sở khi còn hợp đồng ghi đè. (đề xuất) Không xóa, chỉ ngừng áp dụng từ một ngày; ghi đè của hợp đồng hết tác dụng theo.
6. "Số người ở" cho kiểu theo đầu người: có tính khách đứng tên, trẻ em không? (đề xuất) Khách đứng tên cộng mọi người ở cùng trên hợp đồng; muốn khác thì ghi đè đơn giá.
7. Lịch nhắc đặt chung toàn hệ thống hay theo cơ sở? Giờ gửi? Bản thiết kế không nêu; dữ liệu mẫu gửi lúc 08:00. (đề xuất) Theo cơ sở, giờ gửi 08:00 cố định ở phần 1.
8. Mẫu tin nhắn nhắc đóng tiền và tin sao chép cho Zalo có cấu hình được không? Bản thiết kế chỉ nhắc "mẫu hợp đồng" là cấu hình. (đề xuất) Phần 1 dùng nội dung cố định song ngữ trong mã; chưa làm trình sửa mẫu tin.
9. Định dạng mẫu hợp đồng (docx, HTML sang PDF) và danh sách trường điền sẵn: để người xây quyết (mục 11).
10. Gửi xe tính theo số xe (dữ liệu mẫu: 100.000 ₫/xe) không khớp kiểu nào trong năm kiểu, trừ khi coi là "cố định" với số lượng. (đề xuất) Kiểu "cố định mỗi tháng" có thêm số lượng trên hợp đồng, mặc định 1.
11. Pháp lý chưa xác minh (mục 10): cách tính giá điện cho người thuê theo Nghị định 133/2026 (số hiệu chưa đối chiếu). Cần hỏi trước khi nhập giá thật.
