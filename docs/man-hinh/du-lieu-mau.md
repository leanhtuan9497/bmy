# Dữ liệu mẫu dùng chung cho các màn phác

Mọi con số, tên, ngày trong `docs/ui-mockups/` phải lấy từ tệp này. Khi sửa một màn mà cần số mới, thêm số đó vào đây trước, rồi mới sửa màn. Mục đích: các màn không còn mâu thuẫn nhau, và người kiểm thử có một kịch bản để dựng dữ liệu thử.

Đây là dữ liệu bịa để minh họa. Giá điện, giá nước là **số mẫu**, không phải biểu giá thật.

## 1. Thời điểm

"Bây giờ" của bộ màn phác là **thứ Sáu 04/12/2026, khoảng 10:30**, một ngày trước hạn đóng của kỳ 11.

Một số màn mô tả một bước chỉ xảy ra vào một ngày nhất định trong tháng, nên chúng chụp ở thời điểm khác. Số liệu vẫn thuộc cùng một câu chuyện.

| Màn | Thời điểm chụp | Vì sao |
|---|---|---|
| Đọc đồng hồ (`Meter`) | 25/11/2026, 15:00 | Đang đọc dở, 7 trên 11 phòng |
| Chốt kỳ và hóa đơn (`Billing`) | 26/11/2026, 08:30 | Đã chốt kỳ, đang xem hóa đơn nháp trước khi phát hành |
| Biên bản nhận phòng (`Checkin`) | 16/11/2026, 09:30 | Ngày khách P.304 vào ở, chưa ký |
| Biên bản trả phòng (`Handover`, `HandoverMobile`) | 30/11/2026, 09:50 | Ngày khách P.201 ra, chưa ký |
| Báo trả phòng (`MoveOutNotice`) | 31/10/2026 | Ngày khách P.201 báo trước 30 ngày |
| Nhập hợp đồng đang chạy (`ImportContract`) | 20/09/2026 | Ngày bắt đầu dùng hệ thống |
| Ghi khoản chi (`ExpenseForm`) | 01/12/2026, 09:00 | Lúc nhập khoản Internet tháng 12 |
| Mọi màn còn lại | 04/12/2026, 10:30 | |

## 2. Quy ước của dữ liệu mẫu

- **Kỳ tháng N** là kỳ chốt ngày 25 tháng N: điện, nước tính từ 26 tháng trước đến 25 tháng N. Kỳ 11/2026 là 26/10 – 25/11.
- **Hóa đơn gọi theo kỳ**, không gọi theo tháng tiền thuê. "Hóa đơn kỳ 11/2026" phát hành 26/11, hạn đóng 05/12, gồm tiền thuê tháng 12 (trả trước), điện nước của kỳ 11 và phí dịch vụ tháng 11.
- **Mã hóa đơn mẫu:** `HD` + năm tháng của kỳ + mã phòng, ví dụ `HD2611P203`. Hóa đơn đầu của hợp đồng: `HDD2611P304`. Hóa đơn cuối khi trả phòng: `HDC2611P201`. Villa: `HD2611VILLA`. Cách đặt mã thật do người xây quyết định.
- **Chia theo ngày:** số ngày ở chia số ngày của tháng đó, làm tròn đến đồng (đề xuất, chưa chốt).
- **Chu kỳ của Apartment:** đọc đồng hồ ngày 25. Lịch đóng tiền mặc định: trả trước, tháng dương lịch, hạn đóng ngày 5, phát hành ngày 26 (hạn 05/12 thì phát hành 26/11). **Mọi hợp đồng mẫu dùng bộ mặc định này**; lịch đóng tiền riêng theo hợp đồng (bản thiết kế 7.2b) chưa có ví dụ trong dữ liệu mẫu.
- Hệ thống bắt đầu dùng từ 20/09/2026; kỳ đầu tiên tính trên hệ thống là kỳ 9/2026.

## 3. Bảng giá mẫu của Apartment

| Khoản | Kiểu tính | Giá mẫu |
|---|---|---|
| Điện | Theo đồng hồ, bậc thang | Bậc 1: 0–100 kWh, 2.000 ₫. Bậc 2: 101–200 kWh, 2.500 ₫. Bậc 3: trên 200 kWh, 3.000 ₫ |
| Nước | Theo đồng hồ, một giá | 17.000 ₫ / m³ |
| Phí dịch vụ | Cố định mỗi tháng | 300.000 ₫ / phòng (internet, rác, điện dùng chung) |
| Gửi xe | Cố định mỗi tháng | 100.000 ₫ / xe; hiện chưa hợp đồng nào đăng ký |

Villa: tiền thuê trọn gói 45.000.000 ₫ / tháng; điện, nước khách trả thẳng cho nhà cung cấp, nên hóa đơn chỉ có tiền thuê.

Ví dụ kiểm tra: 145 kWh = 100 × 2.000 + 45 × 2.500 = 312.500 ₫. 262 kWh = 200.000 + 250.000 + 62 × 3.000 = 636.000 ₫.

## 4. Cơ sở, phòng, hợp đồng

Chủ nhà: `[TÊN CỦA BẠN]` (chính chủ dự án), có 2 cơ sở. Một chủ nhà khác `[TÊN CHỦ NHÀ KHÁC]`, chưa có cơ sở, để minh họa.

Apartment 12 phòng, tại 04/12/2026: **10 phòng đang thuê, 2 phòng trống (P.201, P.401)**. Villa đang thuê. Toàn bộ: 11 / 13.

| Phòng | Tầng, diện tích | Khách đứng tên | Số người | Hợp đồng | Giá thuê = cọc | Ghi chú |
|---|---|---|---|---|---|---|
| P.101 | 1, 22 m² | Nguyễn Hoài An | 1 | 01/07/2025 – 30/06/2027 | 5.500.000 | |
| P.102 | 1, 22 m² | Vũ Đức Long | 1 | 01/01/2026 – 31/12/2026 | 5.500.000 | Hết hạn sau 27 ngày, chưa gia hạn |
| P.103 | 1, 24 m² | Đỗ Thanh Tâm | 2 | 01/04/2026 – 31/03/2027 | 5.800.000 | |
| P.104 | 1, 24 m² | Lê Thu Hà | 2 | 01/09/2026 – 31/08/2027 | 5.800.000 | |
| P.201 | 2, 25 m² | Bùi Gia Huy | 1 | 01/03/2026 – 30/11/2026 | 6.000.000 | Đã trả phòng 30/11; hợp đồng "chờ xử lý cọc"; phòng trống từ 01/12 |
| P.202 | 2, 25 m² | Phạm Quốc Bảo | 2 | 01/06/2026 – 31/05/2027 | 6.000.000 | |
| P.203 | 2, 25 m² | Hoàng Mai Chi | 2 | 01/05/2026 – 30/04/2027 | 6.000.000 | Nợ quá hạn |
| P.204 | 2, 26 m² | Đặng Anh Tú | 1 | 01/02/2026 – 31/01/2027 | 6.200.000 | Thiếu ảnh giấy tờ |
| P.301 | 3, 28 m² | Trần Minh Khôi | 2 | 01/10/2026 – 30/09/2027 | 6.500.000 | |
| P.304 | 3, 28 m² | Ngô Bảo Trân | 1 | 16/11/2026 – 15/11/2027 | 6.500.000 | Chưa đăng ký tạm trú |
| P.305 | 3, 24 m² | Lý Nhật Nam | 2 | 01/08/2026 – 31/07/2027 | 5.800.000 | Nợ quá hạn; máy lạnh hỏng |
| P.401 | 4, 30 m² | (trống từ 01/11/2026) | | | Niêm yết 7.000.000 | Có hợp đồng nháp cho Mai Khánh Linh |
| Villa | Nguyên căn, 3 phòng ngủ | Gia đình ông Park | 4 | 01/09/2026 – 28/02/2027 | 45.000.000 | |

Đếm hợp đồng tại 04/12/2026: 11 đang hiệu lực (trong đó 1 sắp hết hạn: P.102), 1 chờ xử lý cọc (P.201), 1 nháp (P.401), 3 đã kết thúc. Thẻ "Đang chạy" = 12 (11 + P.201).

Khách: 11 khách đang ở; 1 chưa đăng ký tạm trú (Ngô Bảo Trân); 1 thiếu ảnh giấy tờ (Đặng Anh Tú). Tạm trú của Hoàng Mai Chi đăng ký 03/05/2026; của Vũ Đức Long 05/01/2026.

**Hợp đồng nháp P.401:** Mai Khánh Linh, 2 người, 10/12/2026 – 09/12/2027, thuê 7.000.000, cọc 7.000.000. Hóa đơn đầu sẽ tạo: cọc 7.000.000 + tiền thuê 10/12 – 31/12 (22/31 ngày) 4.967.742 = **11.967.742 ₫**.

**Gia hạn P.102 (đang soạn):** kết thúc mới 31/12/2027; giá từ 01/01/2027 là 5.800.000 (tăng 300.000, 5,5%). Giá mới xuất hiện từ hóa đơn kỳ 12 (phát hành 26/12), vì hóa đơn đó thu tiền thuê tháng 1/2027.

**Nhập hợp đồng đang chạy (20/09/2026):** 10 phòng có khách lúc đó; đã nhập 5 (P.101–P.104, P.201), đang nhập P.202, kế tiếp P.203. P.202: cọc 6.000.000, tiền thuê đã trả đến hết 30/09/2026, nợ 0, chỉ số tại lần đọc gần nhất 25/08/2026: điện 3.906, nước 287. Đó là mốc đầu của kỳ 9 (26/08 – 25/09).

## 5. Kỳ 11/2026 của Apartment

Đọc đồng hồ 25/11: 11 phòng có khách (10 phòng trong bảng dưới và P.201). Chốt kỳ 25/11 lúc 17:40. Phát hành 26/11 lúc 09:15. Hạn đóng 05/12.

| Phòng | Tiền thuê T12 | Điện | Nước | Phí dịch vụ T11 | Phát sinh | Tổng | Thanh toán đến 04/12 |
|---|---|---|---|---|---|---|---|
| P.101 | 5.500.000 | 112 kWh · 230.000 | 9 m³ · 153.000 | 300.000 | | 6.183.000 | Chuyển khoản 28/11 16:30, tự khớp |
| P.102 | 5.500.000 | 96 kWh · 192.000 | 8 m³ · 136.000 | 300.000 | 120.000 (thay bản lề tủ, lỗi do khách) | 6.248.000 | Chuyển khoản 27/11 08:47, tự khớp |
| P.103 | 5.800.000 | 141 kWh · 302.500 | 11 m³ · 187.000 | 300.000 | | 6.589.500 | Chuyển khoản 02/12 19:12, tự khớp |
| P.104 | 5.800.000 | 128 kWh · 270.000 | 10 m³ · 170.000 | 300.000 | | 6.540.000 | Chuyển khoản 03/12 20:41, nội dung "HD2611P104 le thu ha", tự khớp |
| P.202 | 6.000.000 | 133 kWh · 282.500 | 10 m³ · 170.000 | 300.000 | | 6.752.500 | Ghi tay 03/12 08:30 (chuyển khoản, chưa nạp sao kê); dòng sao kê nạp 04/12 đang chờ xác nhận là cùng một khoản |
| P.203 | 6.000.000 | 145 kWh · 312.500 | 11 m³ · 187.000 | 300.000 | | 6.799.500 | Chưa trả |
| P.204 | 6.200.000 | 118 kWh · 245.000 | 9 m³ · 153.000 | 300.000 | | 6.898.000 | Chuyển khoản 01/12 07:55, tự khớp |
| P.301 | 6.500.000 | 156 kWh · 340.000 | 12 m³ · 204.000 | 300.000 | | 7.344.000 | Chuyển khoản 04/12 10:02, tự khớp |
| P.304 | 6.500.000 | 30 kWh · 60.000 | 2 m³ · 34.000 | 150.000 (15/30 ngày) | | 6.744.000 | Chuyển khoản 30/11 09:05, tự khớp |
| P.305 | 5.800.000 | 262 kWh · 636.000 | 10 m³ · 170.000 | 300.000 | | 6.906.000 | Chưa trả |
| **Cộng 10 hóa đơn** | **59.600.000** | **2.870.500** | **1.564.000** | **2.850.000** | **120.000** | **67.004.500** | |

- P.201 có chỉ số ngày 25/11 (điện 5.440, nước 414) nhưng **không có hóa đơn kỳ**; phòng này tính ở quyết toán trả phòng (mục 7), trong đó kỳ 11 là một nhóm dòng riêng.
- P.305: 262 kWh, cao hơn 90% so với kỳ trước (138 kWh), bị đánh dấu "cần kiểm tra". Kết quả kiểm tra: chỉ số đúng, máy lạnh hỏng chạy liên tục (xem sự cố ở mục 9).
- Kiểm tra lệch: 10 hợp đồng được tính, 10 hóa đơn nháp, khớp.
- Villa, kỳ 11: `HD2611VILLA` 45.000.000, chuyển khoản 01/12 08:10, tự khớp.

Chỉ số dùng trên màn:

| Phòng | Điện | Nước |
|---|---|---|
| P.203 | 25/09: 4.047 → 25/10: 4.182 (135 kWh) → 25/11: 4.327 (145 kWh) | 308 → 318 (10 m³) → 329 (11 m³) |
| P.305 | 25/10: 6.118 → 25/11: 6.380 (262 kWh) | 25/10: 512 → 25/11: 522 |
| P.304 | 16/11 (nhận phòng): 2.740 → 25/11: 2.770 | 198 → 200 |
| P.201 | 25/10: 5.210 → 25/11: 5.440 (230 kWh) → 30/11 (trả phòng): 5.475 (35 kWh) | 25/10: 402 → 25/11: 414 (12 m³) → 30/11: 416 (2 m³) |

## 6. Tiền và công nợ tại 04/12/2026

**Kỳ 11 (Apartment và Villa):** phát hành 11 hóa đơn, tổng 112.004.500 ₫. Đã thu đủ 9 hóa đơn, 98.299.000 ₫, tỷ lệ thu **88%**.

**Đã thu trong tháng 12 (01–04/12):** 79.124.000 ₫ = Villa 45.000.000 + P.204 6.898.000 + P.103 6.589.500 + P.202 6.752.500 + P.104 6.540.000 + P.301 7.344.000.

**Hóa đơn quá hạn (kỳ 10, phát hành 26/10, hạn 05/11, trễ 29 ngày):**

| Hóa đơn | Các dòng | Tổng | Đã thu | Còn nợ |
|---|---|---|---|---|
| `HD2610P203` | Thuê T11 6.000.000 · điện 135 kWh 287.500 · nước 10 m³ 170.000 · phí dịch vụ T10 300.000 | 6.757.500 | 300.000 (tiền mặt, 02/11 18:20) | 6.457.500 |
| `HD2610P305` | Thuê T11 5.800.000 · điện 138 kWh 295.000 · nước 10 m³ 170.000 · phí dịch vụ T10 300.000 | 6.565.000 | 0 | 6.565.000 |

**Còn phải thu: 26.728.000 ₫**

| Tuổi nợ | Số tiền | Gồm |
|---|---|---|
| Chưa đến hạn | 13.705.500 | `HD2611P203` 6.799.500 · `HD2611P305` 6.906.000 |
| Trễ 1–15 ngày | 0 | |
| Trễ 16–30 ngày | 13.022.500 | `HD2610P203` 6.457.500 · `HD2610P305` 6.565.000 |
| Trên 30 ngày | 0 | |

Cọc đang giữ: 109.102.000 ₫ = 104.600.000 (11 hợp đồng đang hiệu lực) + 4.502.000 (P.201, chờ hoàn).

Công nợ theo khách: Hoàng Mai Chi 13.257.000 (quá hạn 6.457.500); Lý Nhật Nam 13.471.000 (quá hạn 6.565.000); các khách khác 0.

Lịch sử nhắc của `HD2610P203`: phát hành 26/10 09:15 · nhắc trước hạn 02/11 08:00 · thu 300.000 tiền mặt 02/11 18:20 · nhắc đúng hạn 05/11 08:00 · nhắc quá hạn 06/11 08:00 · nhắc sau hạn 7 ngày 12/11 08:00.

**Sao kê nạp hôm nay 04/12 lúc 10:05** (tệp gồm giao dịch 01/12 – 04/12; lần nạp trước: 02/12, đến hết 01/12). Đọc được 12 dòng, 0 dòng lỗi: 7 tiền vào, 5 tiền ra.

| Ngày giờ | Nội dung | Số tiền | Kết quả |
|---|---|---|---|
| 04/12 10:02 | HD2611P301 | 7.344.000 | Tự khớp, P.301 thu đủ |
| 04/12 09:14 | chuyen tien phong | 4.500.000 | Cần đối soát: không có mã hóa đơn |
| 03/12 20:41 | HD2611P104 le thu ha | 6.540.000 | Tự khớp, P.104 thu đủ |
| 03/12 08:27 | HD2611P202 | 6.752.500 | Cần đối soát: hóa đơn này đã được ghi tay là đã thu, nghi cùng một khoản |
| 02/12 19:12 | HD2611P103 | 6.589.500 | Tự khớp, P.103 thu đủ |
| 01/12 08:10 | HD2611VILLA | 45.000.000 | Bỏ qua, đã nạp từ tệp ngày 02/12 |
| 01/12 07:55 | HD2611P204 | 6.898.000 | Bỏ qua, đã nạp từ tệp ngày 02/12 |

Tóm tắt lần nạp: tự khớp 3 dòng, 20.473.500 ₫ · cần đối soát 2 dòng, 11.252.500 ₫ · bỏ qua 5 dòng tiền ra và 2 dòng đã nạp trước. Sau lần nạp: 5 dòng mới, 2 dòng trùng.

Khoản 4.500.000 ₫ có thể gán cho: `HD2610P305` (còn nợ 6.565.000, sau khi gán còn thiếu 2.065.000), `HD2610P203` (6.457.500, còn thiếu 1.957.500), `HD2611P305`, `HD2611P203`, hoặc "không liên quan".

## 7. Trả phòng P.201

> **Theo quyết định Q-16** (`docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md`, chủ dự án duyệt 29/11/2026): điện nước của mỗi kỳ chưa lên hóa đơn là một nhóm dòng riêng, bậc thang tính riêng với ngưỡng đầy đủ; đoạn từ lần đọc gần nhất đến ngày ra cũng là một nhóm riêng. P.201 vì vậy có hai nhóm: kỳ 11 (26/10 – 25/11) và đoạn cuối (26/11 – 30/11).

- 31/10/2026: Bùi Gia Huy báo trả phòng, ngày ra 30/11/2026.
- 30/11 09:40: chụp ảnh đồng hồ, lập biên bản trả phòng; khách ký; chốt quyết toán cùng ngày. Hợp đồng sang "chờ xử lý cọc", phòng trống từ 01/12.
- 04/12: chưa hoàn cọc. Việc "cọc chờ hoàn" đang nằm trong danh sách cần chú ý.

| Khoản | Chi tiết | Số tiền |
|---|---|---|
| Điện kỳ 11 | 230 kWh · 5.210 → 5.440 · 26/10 – 25/11 · 100 × 2.000 + 100 × 2.500 + 30 × 3.000 | 540.000 |
| Nước kỳ 11 | 12 m³ · 402 → 414 · 26/10 – 25/11 | 204.000 |
| Điện đoạn cuối | 35 kWh · 5.440 → 5.475 · 26/11 – 30/11 · 35 × 2.000 | 70.000 |
| Nước đoạn cuối | 2 m³ · 414 → 416 · 26/11 – 30/11 | 34.000 |
| Phí dịch vụ tháng 11 | Cố định | 300.000 |
| Bồi thường | Rèm cửa rách, theo biên bản trả phòng | 350.000 |
| Tiền thuê | Đã trả đến hết 30/11/2026 | 0 |
| **Tổng còn phải trả** (hóa đơn cuối `HDC2611P201`) | | **1.498.000** |

Cộng: điện 610.000 (540.000 + 70.000) + nước 238.000 (204.000 + 34.000) + phí dịch vụ 300.000 + bồi thường 350.000 = 1.498.000. Tổng lượng dùng từ 25/10 đến ngày ra: 265 kWh, 14 m³.

Cọc đang giữ 6.000.000 − 1.498.000 = **hoàn 4.502.000 ₫**. Số dư trả thừa: 0.

Biên bản trả phòng, theo khu vực (cùng cấu trúc với biên bản nhận phòng):

| Khu vực | Hạng mục | Lúc nhận 01/03/2026 | Lúc trả 30/11/2026 | Đánh giá | Khấu trừ |
|---|---|---|---|---|---|
| Phòng ngủ | Giường và nệm | Tốt | Tốt | Bình thường | 0 |
| Phòng ngủ | Tủ quần áo | Tốt | Tốt | Bình thường | 0 |
| Phòng ngủ | Rèm cửa | Mới | Rách một bên | Hư hỏng do khách | 350.000 |
| Phòng ngủ | Tường | Sơn mới | Vài vết xước nhẹ | Hao mòn tự nhiên | 0 |
| Thiết bị điện | Máy lạnh | Chạy tốt | Chạy tốt | Bình thường | 0 |
| Giao nhận | Chìa khóa (2 chiếc) | Đã giao 2 | Đã nhận lại 2 | Bình thường | 0 |

## 8. Nhận phòng P.304 (16/11/2026)

Ngô Bảo Trân vào ở 16/11/2026. Hóa đơn đầu `HDD2611P304`: cọc 6.500.000 + tiền thuê 16/11 – 30/11 (15/30 ngày) 3.250.000 = 9.750.000 ₫, đã thu đủ ngày 16/11.

Biên bản nhận phòng: 4 khu vực (Phòng ngủ 4 ảnh; Bếp 3 ảnh, có ghi chú vết xước 5 cm trên mặt kệ; Nhà vệ sinh chưa có ảnh; Thiết bị điện 2 ảnh). Chỉ số đầu: điện 2.740, nước 198, ảnh chụp 16/11 lúc 09:20. Giao: 2 chìa khóa, 1 thẻ từ cổng, 1 điều khiển máy lạnh.

## 9. Sự cố và bảo trì tại 04/12/2026

5 việc đang mở, 1 việc quá 3 ngày.

| Trạng thái | Phòng | Việc | Chi tiết |
|---|---|---|---|
| Mới nhận | P.203 | Máy lạnh chảy nước xuống sàn | Khách báo 08:12 hôm nay, 2 ảnh, vào phòng lúc nào cũng được |
| Mới nhận | P.104 | Wifi chập chờn buổi tối | Khách báo hôm qua 21:30, không có ảnh |
| Đã giao | P.301 | Bồn rửa thoát nước chậm | Giao chú Bảy ngày 03/12, hẹn sáng mai |
| Đang xử lý | P.305 | Máy lạnh không lạnh (**quá 3 ngày**) | Xem dưới |
| Đang xử lý | Villa | Vệ sinh máy lạnh định kỳ 3 tháng | Việc định kỳ, hẹn 07/12, 4 máy |
| Đã xong | P.203 | Vòi sen rỉ nước | Báo 12/11, xong 13/11, 180.000 ₫, chủ nhà chịu |
| Đã xong | P.102 | Bản lề tủ quần áo gãy | Xong 09/11, 120.000 ₫, tính vào hóa đơn kỳ 11 của khách |

Sự cố P.305: Lý Nhật Nam báo 28/11/2026 lúc 19:45 qua đường link của hợp đồng, 2 ảnh. 29/11 08:15 giao anh Tuấn (thợ điện lạnh). 30/11 18:40 thợ kiểm tra tại phòng, hỏng bo mạch dàn lạnh. 01/12 10:30 chờ linh kiện, hẹn 05/12 sau 18:00. Chi phí dự kiến 850.000 ₫, chủ nhà chịu. Đây là lần thứ 3 máy lạnh P.305 hỏng trong 6 tháng (06/2026 nạp ga 350.000 ₫; 09/2026 thay tụ 420.000 ₫).

## 10. Chi phí

Tháng 11/2026: 6 khoản, **7.250.000 ₫**. Vận hành 3.950.000; sửa chữa và bảo trì 3.300.000. Chủ nhà chịu 7.130.000; khách chịu 120.000 (đã tính vào hóa đơn).

| Ngày | Khoản chi | Loại | Gắn với | Số tiền |
|---|---|---|---|---|
| 20/11 | Bảo trì máy bơm nước | Bảo trì | Apartment (cả tòa) | 3.000.000 |
| 15/11 | Điện khu vực chung | Vận hành | Apartment (cả tòa) | 1.870.000 |
| 13/11 | Sửa vòi sen (từ sự cố) | Sửa chữa | P.203 | 180.000 |
| 09/11 | Thay bản lề tủ quần áo (từ sự cố, lỗi do khách) | Sửa chữa | P.102 | 120.000 |
| 05/11 | Internet tháng 11 | Vận hành | Apartment (cả tòa) | 880.000 |
| 03/11 | Vệ sinh khu vực chung | Vận hành | Apartment (cả tòa) | 1.200.000 |

Tháng 12/2026, đến 04/12: 1 khoản, 880.000 ₫ (Internet tháng 12, ngày 01/12).

## 11. Việc cần chú ý tại 04/12/2026 (7 việc)

| Nhãn | Việc | Chi tiết | Mở màn |
|---|---|---|---|
| Quá hạn | 2 hóa đơn quá hạn | P.203 và P.305, trễ 29 ngày, tổng 13.022.500 ₫ | Chi tiết hóa đơn |
| Đối soát | 2 khoản tiền về cần đối soát | 4.500.000 ₫ không có mã · 6.752.500 ₫ nghi trùng khoản ghi tay | Thu tiền và đối soát |
| Sự cố | P.305: máy lạnh quá 3 ngày chưa xong | Báo 28/11, chờ linh kiện, hẹn 05/12 | Chi tiết sự cố |
| Sự cố | 2 sự cố mới nhận | P.203 máy lạnh chảy nước · P.104 wifi | Sự cố và bảo trì |
| Cọc | P.201 chờ hoàn cọc | Trả phòng 30/11, hoàn 4.502.000 ₫ | Quyết toán trả phòng |
| Hợp đồng | P.102 hết hạn sau 27 ngày | Kết thúc 31/12/2026, chưa có gia hạn | Chi tiết hợp đồng |
| Tạm trú | P.304 chưa đăng ký tạm trú | Khách vào ở từ 16/11/2026 | Khách thuê |

## 12. Sổ cái mẫu (màn Sổ cái)

| Thời điểm | Diễn giải | Nợ | Có | Số tiền |
|---|---|---|---|---|
| 04/12 10:02 | Thu `HD2611P301`, sao kê | Ngân hàng | Phải thu của khách | 7.344.000 |
| 03/12 20:41 | Thu `HD2611P104`, sao kê | Ngân hàng | Phải thu của khách | 6.540.000 |
| 03/12 08:30 | Thu `HD2611P202`, ghi tay | Ngân hàng | Phải thu của khách | 6.752.500 |
| 01/12 15:25 | **Ghi đảo** bút toán 01/12 15:10 (ghi thu tay nhầm cho `HD2611P204`, khách đã chuyển khoản) | Phải thu của khách | Tiền mặt | 6.898.000 |
| 01/12 15:10 | Thu `HD2611P204`, ghi tay tiền mặt (đã bị ghi đảo) | Tiền mặt | Phải thu của khách | 6.898.000 |
| 01/12 09:00 | Chi Internet tháng 12 | Chi phí | Ngân hàng | 880.000 |
| 30/11 11:20 | Trừ cọc P.201 vào hóa đơn cuối | Cọc đang giữ | Phải thu của khách | 1.498.000 |
| 30/11 11:20 | Hóa đơn cuối `HDC2611P201` | Phải thu của khách | Doanh thu | 1.498.000 |
| 26/11 09:15 | Phát hành 11 hóa đơn kỳ 11 | Phải thu của khách | Doanh thu | 112.004.500 |

## 13. Chỗ giữ nguyên dạng `[...]`

Tên chủ dự án, địa chỉ, số điện thoại, email, số giấy tờ, tên ngân hàng, số tài khoản, tên tệp sao kê, đường link: để dạng `[TÊN CỦA BẠN]`, `[SỐ ĐIỆN THOẠI]`... Không bịa các thông tin này.
