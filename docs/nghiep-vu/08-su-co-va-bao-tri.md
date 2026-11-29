# 8. Sự cố và bảo trì

Nguồn: bản thiết kế mục 11b (mục 8), phần 1b, 6.3, 6.5, 6.8 · Dịch vụ: Bảo trì (chính), Tài chính, Thông báo, Cho thuê; cổng (đường công khai) · Màn hình: Khách báo sự cố, Khách xem trạng thái sự cố, Sự cố và bảo trì, Chi tiết sự cố

## Mục đích

Khách báo hỏng hóc bằng một đường link, không phải nhắn riêng. Người vận hành có một danh sách để giao việc, theo dõi, ghi chi phí. Lịch sử theo phòng cho thấy món nào hỏng lặp lại.

Thuộc phần 1b: xây ngay sau phần 1 và trước phần 2, vì dọn phòng và bảo trì villa ở phần 2 dùng lại (11b).

## Ai tham gia

- Khách: báo sự cố và xem trạng thái qua đường link riêng của hợp đồng, không đăng nhập.
- Người vận hành: nhận, giao việc, cập nhật, ghi chi phí và ảnh sau khi sửa, đóng.
- Người xử lý (thợ): chỉ được ghi tên và điện thoại, không có tài khoản.
- Bảo trì: giữ sự cố, ảnh, lịch sử.
- Tài chính: ghi khoản chi khi sự cố đóng có chi phí.
- Thông báo: việc "sự cố mới" và "sự cố quá 3 ngày".
- Cho thuê: nhận khoản phát sinh do người vận hành nhập tay khi lỗi do khách.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: khách gửi biểu mẫu báo sự cố.
- Xong: sự cố "đã xong"; nếu có chi phí thì Tài chính đã ghi khoản chi; nếu lỗi do khách thì khoản phát sinh đã nằm trong một kỳ tính tiền.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Khách | Mở đường link của hợp đồng; chọn loại (điện, nước, máy lạnh, đồ đạc, khác), mô tả, đính kèm tối đa 5 ảnh | Kho tệp: ảnh (tiền tố của Bảo trì) | Không |
| 2 | Bảo trì | Kiểm tra giới hạn (ảnh, số lần báo), tạo sự cố gắn phòng và hợp đồng lấy từ bản sao | Bảo trì: sự cố "mới nhận" | Sự cố mới (không có trong bảng 6.5) |
| 3 | Thông báo | Tạo việc "sự cố mới" | Việc cần chú ý | Không |
| 4 | Người vận hành | Giao cho người xử lý: ghi tên và điện thoại | Bảo trì: sự cố "đã giao" | Sự cố được sửa |
| 5 | Người vận hành | Cập nhật khi thợ bắt đầu; thêm ghi chú tiến độ | Bảo trì: sự cố "đang xử lý", dòng lịch sử | Sự cố được sửa |
| 6 | Khách | Xem trạng thái qua cùng đường link | Không | Không |
| 7 | Bảo trì (việc định kỳ) | Sự cố quá 3 ngày chưa xong | Đánh dấu quá hạn | Sự cố quá 3 ngày (không có trong 6.5) |
| 8 | Người vận hành | Đóng: ghi chi phí (có thể bằng 0) và ảnh sau khi sửa | Bảo trì: sự cố "đã xong" | Sự cố đã đóng, kèm chi phí và phòng |
| 9 | Tài chính | Nếu có chi phí: ghi một khoản chi gắn với phòng | Tài chính: chi phí, bút toán | Không |
| 10 | Người vận hành | Nếu lỗi do khách: thêm một khoản phát sinh vào kỳ tính tiền của hợp đồng (thao tác tay ở Cho thuê) | Cho thuê: khoản phát sinh của kỳ | Không; khoản đi theo "Khoản phải thu đã tính" của kỳ |

## Sơ đồ trạng thái

Sự cố (phần 1b):

```
mới nhận ──giao người xử lý──> đã giao ──bắt đầu làm──> đang xử lý ──ghi chi phí, ảnh──> đã xong
```

- Cờ "quá 3 ngày": bật khi sự cố chưa "đã xong" sau 3 ngày kể từ lúc báo; không phải một trạng thái.
- Bản thiết kế không có trạng thái hủy, từ chối, hay mở lại.

## Quy tắc phải giữ

- Khách báo sự cố kèm ảnh qua đường link, theo dõi được trạng thái (11b mục 8) (đã chốt).
- Là một dịch vụ riêng, không dùng chung giao dịch với hợp đồng hay tiền (phần 1b) (không nhãn).
- Đường link riêng theo từng hợp đồng, không cần đăng nhập (phần 1b) (không nhãn).
- Loại sự cố: điện, nước, máy lạnh, đồ đạc, khác (phần 1b) (không nhãn).
- Trạng thái: mới nhận → đã giao → đang xử lý → đã xong (phần 1b) (không nhãn).
- Người xử lý chỉ ghi tên và điện thoại, chưa cần tài khoản (phần 1b) (không nhãn).
- Đóng sự cố có chi phí thì phát sự kiện để Tài chính ghi một khoản chi gắn với phòng (phần 1b) (không nhãn).
- Lỗi do khách: người vận hành thêm khoản phát sinh vào kỳ tính tiền; hệ thống không tự làm (phần 1b) (không nhãn). Cho thuê không nhận sự kiện tự động nào từ Bảo trì; khoản phát sinh mang mã sự cố tùy chọn để truy lại, và nhập sau khi kỳ đã chốt thì vào kỳ đang mở (Q-21; chủ dự án duyệt 29/11).
- Mọi sự cố của một phòng xem được ở một chỗ (phần 1b) (không nhãn).
- Sự cố mới và sự cố quá 3 ngày chưa xong vào danh sách cần chú ý (phần 1b) (không nhãn).
- Tải lên không đăng nhập: mỗi ảnh tối đa 5 MB; chỉ JPEG, PNG, HEIC; tối đa 5 ảnh mỗi lần báo; 10 lần báo mỗi ngày cho một đường link (6.8) (đề xuất).
- Đường link hết hiệu lực 30 ngày sau khi hợp đồng kết thúc (6.8) (đề xuất).
- Bảo trì giữ bản sao phòng, cơ sở, chủ nhà từ Tài sản và bản sao hợp đồng đang chạy (phòng, tên khách, điện thoại, email) từ Cho thuê; không gọi HTTP sang dịch vụ khác (6.5) (không nhãn).
- Chức năng của khách nằm trên nhóm đường dẫn công khai riêng ở cổng (6.3, 11b "Hướng tới ứng dụng cho người thuê") (không nhãn).
- Ảnh của Bảo trì nằm ở tiền tố riêng trong kho tệp; dịch vụ khác không đọc (6.8) (đề xuất).
- Khoản phát sinh do lỗi của khách là khoản của kỳ đọc đồng hồ, không phải của tiền thuê: nó lên hóa đơn kỳ của hợp đồng cùng điện, nước, phí của kỳ đó, giống nhau với hợp đồng trả trước lẫn trả sau. Hóa đơn kỳ của mọi hợp đồng được tính lúc chốt kỳ; hợp đồng có lịch đóng tiền riêng thì hóa đơn đó được phát hành từ ngày phát hành của chính nó, không theo đợt phát hành chung của cơ sở (7.2b, 11b phần 1b; cài đặt đã chốt; Q-05, Q-21, chủ dự án duyệt 29/11).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Chủ nhà / cơ sở / phòng được tạo, sửa | Tài sản | Bảo trì | Cập nhật bản sao phòng, cơ sở |
| Hợp đồng được tạo, sửa (kèm tên, điện thoại, email khách) | Cho thuê | Bảo trì | Cập nhật bản sao hợp đồng; biết đường link nào còn hiệu lực |
| *Sự cố đã đóng có chi phí* (phần 1b có nói, bảng 6.5 không liệt kê) | Bảo trì | Tài chính | Ghi một khoản chi gắn với phòng |
| *Sự cố mới / quá 3 ngày / đã xong* (bảng 6.5 không liệt kê) | Bảo trì | Thông báo | Mở và đóng việc cần chú ý |

Bảo trì là dịch vụ ra đời sau: bước đầu tiên khi đưa vào chạy là gọi "phát lại toàn bộ" ở Tài sản và Cho thuê (6.5).

## Ngoại lệ và sửa sai

- **Vượt giới hạn tải lên:** từ chối với thông báo rõ; không lưu ảnh thừa.
- **Đường link sai hoặc hết hiệu lực:** trả lỗi, không lộ tên khách hay phòng.
- **Khách báo trùng:** không có trạng thái hủy. Xem điểm còn mở 3.
- **Ghi sai chi phí sau khi đã đóng:** khoản chi ở Tài chính đã có bút toán; sửa bằng ghi đảo ([12](12-sua-sai-va-ghi-dao.md)), và sửa số trên sự cố. Xem điểm còn mở 5.
- **Sự kiện đóng đến Tài chính hai lần:** chỉ một khoản chi.
- **Lỗi do khách nhưng quên thêm khoản phát sinh:** không có gì nhắc. Xem điểm còn mở 6.
- **Phòng đổi khách giữa lúc sự cố đang mở:** sự cố gắn với phòng và hợp đồng lúc báo; khách mới không thấy qua đường link của mình.
- **Bản sao hợp đồng chưa tới Bảo trì** (khách vừa vào đã báo): đường link chưa nhận ra. Chấp nhận độ trễ vài giây.

## Ví dụ trong dữ liệu mẫu

- Tại 04/12/2026: 5 việc đang mở, 1 việc quá 3 ngày. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 9.
- P.305, máy lạnh không lạnh: báo 28/11 19:45, giao 29/11, kiểm tra 30/11, chờ linh kiện, hẹn 05/12; chi phí dự kiến 850.000 ₫, chủ nhà chịu; lần thứ 3 trong 6 tháng (mục 9).
- P.102, bản lề tủ gãy do khách: xong 09/11, 120.000 ₫; vừa là một khoản chi (mục 10), vừa là khoản phát sinh trên hóa đơn kỳ 11 của khách (mục 5).
- P.203, vòi sen rỉ: xong 13/11, 180.000 ₫, chủ nhà chịu (mục 9, mục 10).
- Villa có một việc "vệ sinh máy lạnh định kỳ" không do khách báo; xem điểm còn mở 2.

## Kiểm thử cần có

- Báo sự cố qua đường link hợp lệ: tạo đúng một sự cố gắn đúng phòng; tên khách lấy từ bản sao.
- Ảnh: 5 MB nhận, lớn hơn từ chối; tệp PDF hoặc tệp đổi đuôi thành `.jpg` từ chối (kiểm tra nội dung, không chỉ đuôi); ảnh thứ 6 từ chối.
- Lần báo thứ 10 trong ngày nhận, thứ 11 từ chối; sang ngày mới (giờ Việt Nam) lại nhận.
- Đường link: sai mã; hợp đồng kết thúc 30 ngày (còn), 31 ngày (hết); hợp đồng nháp (chưa có).
- Chuyển trạng thái theo đúng thứ tự; nhảy cóc theo quyết định ở điểm còn mở 4.
- Quá 3 ngày: việc định kỳ chạy nhiều lần chỉ sinh một việc cần chú ý; đóng sự cố thì việc biến mất.
- Đóng có chi phí: Tài chính có đúng một khoản chi, gắn đúng phòng, suy ra đúng chủ nhà; sự kiện đến hai lần vẫn một khoản.
- Đóng với chi phí 0: không có khoản chi.
- Trang trạng thái công khai: không hiện điện thoại người xử lý, chi phí, ghi chú nội bộ.
- Lịch sử theo phòng: gồm cả sự cố của các hợp đồng trước.
- Mô tả có dấu và ký tự đặc biệt nguyên vẹn; nội dung do khách nhập không chạy được mã trên giao diện quản trị.
- Bảo trì khởi động sau: sau khi phát lại toàn bộ, mọi hợp đồng đang chạy đều có đường link dùng được.

## Màn hình liên quan

- [Khách báo sự cố](../man-hinh/07-report.md), [Khách xem trạng thái sự cố](../man-hinh/25-ticketstatus.md) (công khai)
- [Sự cố và bảo trì](../man-hinh/08-tickets.md), [Chi tiết sự cố](../man-hinh/24-ticketdetail.md)
- [Chi phí](../man-hinh/14-expenses.md) (khoản chi từ sự cố), [Tổng quan](../man-hinh/01-main.md) (việc cần chú ý)
- [Trạng thái lỗi và trống](../man-hinh/30-states.md)

## Điểm còn mở

1. Bảng 6.5 không có sự kiện nào của Bảo trì. (đề xuất) "Sự cố được tạo, sửa" mang toàn bộ trạng thái và số phiên bản (Thông báo nghe), và "Sự cố đã đóng có chi phí" (Tài chính nghe; khóa chống trùng là mã sự cố).
2. Người vận hành tự tạo sự cố hoặc việc bảo trì định kỳ (không qua khách), và sự cố ở phòng trống. Phần 1b chỉ tả khách báo; dữ liệu mẫu có việc định kỳ ở villa. (đề xuất) Cho người vận hành tạo sự cố gắn phòng hoặc cơ sở, không cần hợp đồng; lịch lặp lại để phần 2.
3. Hủy hoặc gộp sự cố báo trùng, báo nhầm. (đề xuất) Thêm kết cục "đã hủy" kèm lý do, khách thấy qua đường link.
4. Có cho nhảy thẳng "mới nhận" → "đã xong" (người vận hành tự sửa ngay) và mở lại sự cố đã xong không? (đề xuất) Cho nhảy tới; không mở lại, khách báo sự cố mới và lịch sử theo phòng nối chúng lại.
5. Sửa chi phí sau khi đóng. (đề xuất) Bảo trì phát lại sự kiện với số phiên bản mới; Tài chính ghi đảo khoản chi cũ và ghi khoản mới.
6. **Phần của Cho thuê đã chốt (Q-21; chủ dự án duyệt 29/11):** Cho thuê không nhận sự kiện tự động từ Bảo trì; khoản phát sinh do người vận hành nhập tay và mang mã sự cố tùy chọn. **Còn mở, thuộc Bảo trì:** "ai chịu" (chủ nhà hay khách) có là một trường của sự cố không? Dữ liệu mẫu có, bản thiết kế không. (đề xuất) Có; khi chọn "khách chịu", giao diện nhắc và dẫn sang thêm khoản phát sinh ở Cho thuê.
7. Ai sinh mã của đường link theo hợp đồng: Cho thuê (gửi kèm sự kiện hợp đồng) hay Bảo trì (tự sinh khi nhận bản sao)? (đề xuất) Bảo trì tự sinh; giao diện lấy đường link từ Bảo trì để hiển thị ở Chi tiết hợp đồng.
8. Báo cho khách khi trạng thái đổi. Bản thiết kế chỉ nói khách tự xem. (đề xuất) Giữ vậy ở phần 1b.
9. Mốc "3 ngày" tính theo ngày lịch hay 72 giờ, và có cấu hình được không? (đề xuất) Ngày lịch, cố định ở phần 1b.
10. Chi phí dự kiến (dữ liệu mẫu có) không sinh khoản chi; chỉ chi phí khi đóng mới sinh. Cần ghi rõ trên màn Chi tiết sự cố.
