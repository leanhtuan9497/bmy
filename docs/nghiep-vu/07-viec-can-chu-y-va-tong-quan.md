# 7. Việc cần chú ý và tổng quan

Nguồn: bản thiết kế mục 8.6, 8.7, 6.3, 6.5, 6.8, 11b (mục 1, 2, 8) · Dịch vụ: Thông báo (danh sách việc), Tài chính và Cho thuê (số liệu tổng quan), Bảo trì (việc sự cố) · Màn hình: Tổng quan, Tổng quan trên điện thoại

## Mục đích

Một màn hình trả lời hai câu hỏi mỗi sáng: "hôm nay phải làm gì" và "tình hình tiền và phòng ra sao". Người vận hành chưa nhiều kinh nghiệm, nên hệ thống phải tự nhắc việc đến hạn thay vì trông vào trí nhớ.

Hai phần khác nhau về cách dựng:

- **Danh sách cần chú ý:** Thông báo dựng từ sự kiện của các dịch vụ khác. Việc tự mở và tự đóng.
- **Tổng quan:** không có dịch vụ báo cáo riêng. Giao diện gọi Tài chính và Cho thuê rồi ghép lại (6.3).

## Ai tham gia

- Người vận hành: đọc, bấm vào việc để sang màn xử lý.
- Thông báo: giữ danh sách việc.
- Cho thuê, Tài chính, Bảo trì: phát sự kiện mở và đóng việc; trả số liệu tổng quan qua API của mình.

## Khi nào bắt đầu, khi nào xong

- Một việc bắt đầu khi sự kiện mở đến Thông báo, và xong khi điều kiện không còn (8.6). Người vận hành không tự đánh dấu xong trong danh sách; họ làm việc đó ở màn nghiệp vụ.
- Tổng quan không có điểm xong: mỗi lần mở là số liệu tại thời điểm đó.

## Các bước

### A. Vòng đời một việc cần chú ý

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Dịch vụ nguồn | Ghi dữ liệu nghiệp vụ và sự kiện vào bảng chờ gửi trong cùng giao dịch | Dữ liệu nguồn | Sự kiện mở (bảng dưới) |
| 2 | Thông báo | Nhận sự kiện, bỏ qua nếu trùng hoặc cũ; tạo việc gắn với mã đối tượng | Thông báo: việc đang mở | Không |
| 3 | Người vận hành | Thấy việc, bấm vào, sang màn xử lý tương ứng | Không | Không |
| 4 | Dịch vụ nguồn | Người vận hành xử lý xong ở màn nghiệp vụ | Dữ liệu nguồn | Sự kiện đóng |
| 5 | Thông báo | Đóng việc. Sự kiện đóng đến trước sự kiện mở cũng phải cho kết quả đúng | Thông báo: việc đã đóng | Không |

### B. Tám loại việc của mục 8.6, cộng việc sự cố của phần 1b

| Việc | Mở khi | Đóng khi | Nguồn |
|---|---|---|---|
| Đến ngày đọc đồng hồ | "Đến ngày đọc đồng hồ" | "Kỳ đã chốt" | Cho thuê |
| Kỳ chưa chốt | "Đến ngày đọc đồng hồ" | "Kỳ đã chốt" | Cho thuê |
| Hóa đơn chờ phát hành | "Hóa đơn nháp đã tạo" | "Hóa đơn đã phát hành" | Tài chính |
| Hóa đơn quá hạn | "Hóa đơn quá hạn" | "Hóa đơn đã thu đủ" | Tài chính |
| Tiền về cần đối soát | "Tiền về chưa khớp được" | Chưa có sự kiện đóng trong 6.5 | Tài chính |
| Hợp đồng sắp hết hạn | "Hợp đồng sắp hết hạn" | "Hợp đồng được tạo, sửa" với ngày kết thúc mới hoặc trạng thái khác "có hiệu lực" | Cho thuê |
| Cọc chờ hoàn | "Quyết toán trả phòng đã chốt" | "Cọc đã xử lý xong" | Cho thuê mở, Tài chính đóng |
| Tạm trú chưa đăng ký | "Hợp đồng có hiệu lực" | "Tạm trú đã đăng ký" | Cho thuê |
| Sự cố mới; sự cố quá 3 ngày chưa xong | Sự kiện của Bảo trì (không có trong bảng 6.5) | Sự cố được giao; sự cố xong | Bảo trì |
| Lệch số hóa đơn nháp so với số hợp đồng đã tính | Tài chính phát hiện khi tạo hóa đơn nháp (6.5) | Chưa nêu | Tài chính |

### C. Tổng quan

| Số liệu (8.7, 11b mục 1) | Dịch vụ trả | Ghi chú |
|---|---|---|
| Số phòng đang thuê, đang trống | Cho thuê | Theo lịch chiếm chỗ của hôm nay |
| Doanh thu đã thu trong tháng | Tài chính | Tiền thực thu trong tháng dương lịch; không gồm tiền cọc |
| Công nợ | Tài chính | Tổng số còn nợ của các hóa đơn đã phát hành |
| Chi phí trong tháng | Tài chính | Xem [09](09-chi-phi.md) |
| Tỷ lệ thu | Tài chính | Định nghĩa: xem điểm còn mở 2 |
| Công nợ theo tuổi nợ: 1–15, 16–30, trên 30 ngày | Tài chính | Tính từ hạn đóng; nợ chưa đến hạn để riêng |

Mọi số liệu xem được theo từng cơ sở và toàn bộ (8.7).

## Sơ đồ trạng thái

- Việc cần chú ý: `đang mở → đã đóng`. Không có "đã xem", "hoãn", "bỏ qua" trong bản thiết kế.
- Một đối tượng có thể mở lại việc cùng loại (hợp đồng gia hạn rồi một năm sau lại sắp hết hạn).
- Tuổi nợ của một hóa đơn tự chuyển nhóm theo ngày: chưa đến hạn → 1–15 → 16–30 → trên 30; rời bảng khi thu đủ hoặc bị ghi đảo.

## Quy tắc phải giữ

- Việc tự biến mất khi điều kiện không còn (8.6) (không nhãn).
- Danh sách gồm: đến ngày đọc đồng hồ, kỳ chưa chốt, hóa đơn chờ phát hành, hóa đơn quá hạn, tiền về cần đối soát, hợp đồng sắp hết hạn, cọc chờ hoàn, tạm trú chưa đăng ký (8.6) (không nhãn).
- Sự cố mới và sự cố quá 3 ngày chưa xong cũng vào danh sách chung (phần 1b) (không nhãn; tính năng báo sự cố đã chốt ở 11b mục 8).
- Tổng quan theo cơ sở và toàn bộ: phòng đang thuê và trống, doanh thu đã thu trong tháng, công nợ, chi phí trong tháng (8.7) (không nhãn).
- Tổng quan có tỷ lệ thu và công nợ chia theo tuổi nợ 1–15, 16–30, trên 30 ngày (11b mục 1) (đã chốt).
- Không có dịch vụ báo cáo riêng; Tài chính cấp doanh thu và công nợ, Cho thuê cấp lấp đầy, giao diện ghép (6.3) (đề xuất).
- Tiền cọc không bao giờ tính là doanh thu trên tổng quan (mục 5) (không nhãn).
- Thông báo không gọi HTTP sang dịch vụ khác để hỏi trạng thái; nó chỉ biết qua sự kiện và bản sao (6.5) (không nhãn).
- Bên nhận chịu được sự kiện trùng và sai thứ tự (6.5) (không nhãn).
- Số sự kiện chờ gửi, tuổi sự kiện chờ lâu nhất và số sự kiện trong hàng đợi lỗi được đo; vượt ngưỡng thì cảnh báo (6.5) (không nhãn).
- Nhân viên thấy mọi cơ sở; chưa phân quyền theo cơ sở (mục 4, 6.6) (không nhãn).
- Việc cần chú ý và các con số tổng quan phải đúng khi hợp đồng trong một cơ sở có lịch đóng tiền khác nhau. "Hóa đơn chờ phát hành" và "hóa đơn quá hạn" tính theo ngày phát hành và hạn đóng của từng hóa đơn, dù hạn là ngày cố định hay theo ngày bắt đầu hợp đồng; hóa đơn lẻ của hợp đồng có lịch riêng cũng mở và đóng việc như hóa đơn của đợt chung. "Doanh thu đã thu trong tháng" là tiền thu được trong tháng đó, không phải tiền thuê của tháng đó: với bộ mặc định, tiền thu trong tháng 12 của hợp đồng trả trước phần lớn là tiền thuê tháng 12, của hợp đồng trả sau là tiền thuê tháng 11 (7.2b, 8.6, 8.7; cài đặt đã chốt, cách tổ chức là đề xuất).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng có hiệu lực / Tạm trú đã đăng ký | Cho thuê | Thông báo | Mở, đóng việc "đăng ký tạm trú" |
| Đến ngày đọc đồng hồ / kỳ đã chốt | Cho thuê | Thông báo | Mở, đóng việc "đọc đồng hồ", "chốt kỳ" |
| Hợp đồng sắp hết hạn | Cho thuê | Thông báo | Tạo việc cần chú ý |
| Quyết toán trả phòng đã chốt | Cho thuê | Thông báo | Tạo việc "cọc chờ hoàn" |
| Cọc đã xử lý xong | Tài chính | Thông báo | Đóng việc "cọc chờ hoàn" |
| Hóa đơn nháp đã tạo / đã phát hành | Tài chính | Thông báo | Mở, đóng việc "hóa đơn chờ phát hành" |
| Hóa đơn đã thu đủ / quá hạn | Tài chính | Thông báo | Cập nhật việc quá hạn |
| Tiền về chưa khớp được | Tài chính | Thông báo | Tạo việc "cần đối soát" |
| Chủ nhà / cơ sở / phòng được tạo, sửa; Hợp đồng được tạo, sửa | Tài sản, Cho thuê | Thông báo | Bản sao, để việc hiện đúng tên phòng và tên khách |

## Ngoại lệ và sửa sai

- **Việc không chịu biến mất:** thường do sự kiện đóng nằm trong hàng đợi lỗi của Thông báo. Xem hàng đợi lỗi, sửa nguyên nhân, cho chạy lại (6.5).
- **Việc thiếu:** sự kiện mở chưa được gửi (bảng chờ gửi ứ) hoặc Thông báo ra đời sau dịch vụ nguồn. Gọi "phát lại toàn bộ" ở dịch vụ nguồn (6.5). Lưu ý: phát lại chỉ gửi lại trạng thái đối tượng, xem điểm còn mở 4.
- **Số trên tổng quan của hai dịch vụ lệch nhau vài giây:** chấp nhận; mỗi dịch vụ trả số của mình tại thời điểm gọi.
- **Một dịch vụ không trả lời:** phần tổng quan của dịch vụ đó hiện trạng thái lỗi, phần còn lại vẫn hiện (xem màn Trạng thái lỗi và trống).
- **Hóa đơn quá hạn bị ghi đảo:** không có sự kiện đóng trong 6.5; xem điểm còn mở 3.

## Ví dụ trong dữ liệu mẫu

- 7 việc cần chú ý tại 04/12/2026: 2 hóa đơn quá hạn, 2 khoản cần đối soát, 1 sự cố quá 3 ngày, 2 sự cố mới, 1 cọc chờ hoàn, 1 hợp đồng sắp hết, 1 tạm trú. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 11.
- Tổng quan: 11/13 phòng đang thuê (mục 4); kỳ 11 phát hành 112.004.500 ₫, thu đủ 98.299.000 ₫, tỷ lệ thu 88%; đã thu trong tháng 12 là 79.124.000 ₫; còn phải thu 26.728.000 ₫ (mục 6).
- Tuổi nợ: chưa đến hạn 13.705.500 ₫; trễ 16–30 ngày 13.022.500 ₫ (hai hóa đơn kỳ 10 trễ 29 ngày) (mục 6).

## Kiểm thử cần có

- Mỗi loại việc: sự kiện mở tạo đúng một việc; sự kiện mở đến hai lần vẫn một việc; sự kiện đóng làm việc biến mất.
- Sự kiện đóng đến trước sự kiện mở: cuối cùng không còn việc treo.
- Hai hóa đơn quá hạn của cùng một khách: hai việc, hoặc một việc gộp, theo cách màn hình quy định; thu đủ một hóa đơn chỉ đóng phần của hóa đơn đó.
- Hợp đồng gia hạn: việc "sắp hết hạn" đóng; đến hạn mới lại mở.
- Tuổi nợ: trễ đúng 1, 15, 16, 30, 31 ngày rơi đúng nhóm; hóa đơn hạn hôm nay là "chưa đến hạn"; hóa đơn thu một phần chỉ tính số còn nợ.
- Tổng các nhóm tuổi nợ bằng tổng công nợ, và bằng số dư tài khoản "phải thu của khách" trên sổ cái.
- Doanh thu đã thu trong tháng: không gồm cọc, không gồm tiền "không liên quan", không gồm khoản đã ghi đảo; khoản thu lúc 23:59 ngày cuối tháng và 00:00 ngày 1 rơi đúng tháng theo giờ Việt Nam.
- Số phòng đang thuê: phòng có khách ra hôm nay vẫn là đang thuê; hôm sau là trống; phòng ngừng dùng không tính vào trống.
- Lọc theo cơ sở: tổng các cơ sở bằng số "toàn bộ".
- Sự cố ở ngày thứ 3 chưa quá hạn; sang ngày thứ 4 thì có việc "quá 3 ngày".
- Thông báo khởi động trên dữ liệu có sẵn: sau "phát lại toàn bộ", danh sách việc đúng với trạng thái thật.

## Màn hình liên quan

- [Tổng quan và việc cần chú ý](../man-hinh/01-main.md), [Tổng quan trên điện thoại](../man-hinh/26-mainmobile.md)
- [Cơ sở và phòng](../man-hinh/02-rooms.md), [Lịch phòng](../man-hinh/06-timeline.md) (11b mục 2: dòng thời gian 1, 3, 6 tháng, do Cho thuê cấp)
- [Trạng thái lỗi và trống](../man-hinh/30-states.md)
- Màn đích của từng việc: [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md), [Thu tiền và đối soát](../man-hinh/10-reconcile.md), [Chi tiết sự cố](../man-hinh/24-ticketdetail.md), [Quyết toán trả phòng](../man-hinh/13-settlement.md), [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md), [Khách thuê](../man-hinh/23-tenants.md)

## Điểm còn mở

1. Bảng 6.5 thiếu sự kiện để đóng việc "tiền về cần đối soát", và thiếu hẳn sự kiện của Bảo trì (sự cố mới, đã giao, đã xong). (đề xuất) Thêm "Tiền về đã đối soát xong" ở Tài chính và "Sự cố được tạo, sửa" (mang toàn bộ trạng thái) ở Bảo trì.
2. Tỷ lệ thu chưa có công thức. (đề xuất) Theo kỳ: số tiền đã thu của các hóa đơn kỳ đó chia tổng đã phát hành của kỳ đó, tính cả thu một phần. Dữ liệu mẫu đang tính theo các hóa đơn đã thu đủ (98.299.000 / 112.004.500 = 88%); hai cách cho số khác nhau khi có thu một phần, cần chọn một.
3. Hóa đơn bị ghi đảo khi đang quá hạn hoặc đang chờ phát hành: không có sự kiện để đóng việc. (đề xuất) Thêm "Hóa đơn đã ghi đảo".
4. "Phát lại toàn bộ" chỉ phát trạng thái hiện tại của đối tượng. Việc mở bằng sự kiện một lần ("đến ngày đọc đồng hồ", "tiền về chưa khớp") không dựng lại được. (đề xuất) Các sự kiện mở việc cũng mang trạng thái của đối tượng (kỳ, giao dịch ngân hàng) và nằm trong phạm vi phát lại.
5. Việc quá 3 ngày của sự cố do ai tính: Bảo trì phát sự kiện hay Thông báo tự đếm từ ngày tạo? (đề xuất) Bảo trì, bằng việc định kỳ của nó, đúng nguyên tắc 6.8.
6. "Doanh thu đã thu" là tiền thực thu, còn tài khoản "doanh thu" trên sổ cái ghi khi phát hành hóa đơn (dữ liệu mẫu mục 12). Hai số khác nhau và cùng mang chữ "doanh thu". (đề xuất) Trên giao diện gọi là "Đã thu trong tháng"; tài liệu API ghi rõ nguồn là các bút toán thu tiền.
7. Tổng quan có tính hóa đơn cuối và hóa đơn đầu vào tỷ lệ thu của kỳ không? (đề xuất) Không; tỷ lệ thu chỉ tính hóa đơn kỳ.
8. Thứ tự và mức ưu tiên của các việc trong danh sách: để tài liệu màn hình quyết.
9. Tỷ lệ thu và các số "theo kỳ" gom hóa đơn theo kỳ của cơ sở. Hóa đơn lẻ của hợp đồng có lịch đóng tiền riêng (7.2b) thuộc kỳ nào thì chưa rõ; xem [03](03-chu-ky-hang-thang.md) điểm còn mở 13. (đề xuất) Gom theo kỳ đọc mà hóa đơn lấy điện nước, cùng quy ước với khóa sự kiện.
10. Việc "hóa đơn chờ phát hành" hiện mở khi có hóa đơn nháp của đợt chung. Hóa đơn lẻ sắp đến ngày phát hành có cần một việc nhắc trước không, hay chỉ mở việc khi hóa đơn nháp đã được lập? 7.2b không nói. (đề xuất) Chỉ mở khi hóa đơn nháp đã lập; mỗi cơ sở một việc, đếm số hóa đơn đang chờ.
