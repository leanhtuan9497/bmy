# 4. Thu tiền và đối soát

Nguồn: bản thiết kế mục 8.3, 7.4, 6.5, mục 5, mục 10 · Dịch vụ: Tài chính (chính), Thông báo · Màn hình: Thu tiền và đối soát, Kết quả nạp sao kê, Ghi thu bằng tay, Hóa đơn gửi khách

## Mục đích

Ghi nhận mọi khoản tiền khách trả vào đúng hóa đơn, đúng một lần. Tiền về một tài khoản ngân hàng của chủ dự án. Không có bên trung gian báo tiền về: tiền được đưa vào hệ thống bằng nạp tệp sao kê hoặc ghi tay.

## Ai tham gia

- Khách: quét mã QR trên trang hóa đơn công khai, hoặc trả tiền mặt.
- Người vận hành: tải sao kê từ ngân hàng rồi nạp lên; gán tay các dòng cần đối soát; ghi thu bằng tay.
- Tài chính: sinh mã QR, đọc sao kê, khớp, ghi thanh toán và bút toán.
- Thông báo: giữ việc "cần đối soát", cập nhật việc quá hạn.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: một hóa đơn được phát hành ([03](03-chu-ky-hang-thang.md), [01](01-khach-moi-vao.md), [06](06-tra-phong-va-xu-ly-coc.md)).
- Xong với một hóa đơn: trạng thái "đã thu đủ".
- Xong với một lần nạp sao kê: mọi dòng tiền vào đã ở một trong các kết cục: tự khớp, đã gán tay, không liên quan, hoặc bỏ qua vì đã nạp trước.

## Các bước

### A. Khách trả qua mã QR

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| A1 | Khách | Mở đường link hóa đơn (mã ngẫu nhiên khó đoán, không đăng nhập) | Không | Không |
| A2 | Tài chính | Hiển thị các dòng, tổng, số còn nợ và mã QR theo chuẩn VietQR, có sẵn số tiền bằng số còn nợ và nội dung là mã hóa đơn ngắn | Không | Không |
| A3 | Khách | Chuyển khoản. Hệ thống chưa biết gì cho đến khi nạp sao kê hoặc ghi tay | Không | Không |

### B. Nạp tệp sao kê

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| B1 | Người vận hành | Tải tệp sao kê từ ngân hàng, nạp lên | Tệp lưu ở kho tệp | Không |
| B2 | Tài chính | Bộ đọc của ngân hàng đó đọc từng dòng tiền vào. Dòng đã có (theo số tham chiếu; không có thì theo ngày giờ, số tiền, nội dung) thì bỏ qua | Giao dịch ngân hàng mới | Không |
| B3 | Tài chính | Dòng có nội dung chứa **đúng một** mã hóa đơn và số tiền **bằng** số còn nợ: tự ghi nhận thanh toán | Thanh toán, phân bổ, bút toán Nợ ngân hàng / Có phải thu; hóa đơn "đã thu đủ" | "Hóa đơn đã thu đủ" |
| B4 | Tài chính | Mọi dòng khác (thiếu, thừa, không mã, nhiều mã, hóa đơn đã ghi tay là đã thu) vào hàng "cần đối soát" | Giao dịch ở trạng thái cần đối soát | "Tiền về chưa khớp được" |
| B5 | Tài chính | Trả kết quả lần nạp: số dòng đọc được, tự khớp, cần đối soát, bỏ qua | Không | Không |

### C. Gán tay một dòng cần đối soát

| Tình huống | Người vận hành làm | Kết quả |
|---|---|---|
| Trả thiếu | Gán vào hóa đơn | Hóa đơn "thu một phần" |
| Trả thừa | Gán vào hóa đơn | Hóa đơn "đã thu đủ"; phần dư vào số dư trả thừa của hợp đồng |
| Không có mã hoặc nhiều mã | Chọn hóa đơn | Như trên, tùy số tiền |
| Hóa đơn đã ghi tay là đã thu | Xác nhận là cùng một khoản | Không ghi thêm thanh toán |
| Tiền không thuộc khách nào | Đánh dấu "không liên quan" | Không sinh bút toán doanh thu |

### D. Ghi tay

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| D1 | Người vận hành | Bấm ghi nhận đã thu cho một hóa đơn: số tiền, hình thức (chuyển khoản hoặc tiền mặt), thời điểm | Thanh toán, phân bổ, bút toán Nợ ngân hàng hoặc tiền mặt / Có phải thu | "Hóa đơn đã thu đủ" nếu đủ |
| D2 | Tài chính | Về sau dòng sao kê tương ứng được nạp: không tự ghi thêm, đưa vào "cần đối soát" để xác nhận | Giao dịch cần đối soát | "Tiền về chưa khớp được" |

## Sơ đồ trạng thái

Hóa đơn, phần thu tiền (7.4): `đã phát hành → thu một phần → đã thu đủ`; qua hạn mà chưa đủ thì `quá hạn`.

Giao dịch ngân hàng (7.4 chỉ nói "trạng thái khớp"; tên trạng thái dưới đây do người xây đặt):

```
mới đọc ──đúng một mã và đúng số còn nợ──> đã tự khớp
   └──mọi trường hợp khác──> cần đối soát ──gán tay──> đã gán
                                   ├──xác nhận trùng khoản ghi tay──> đã gán (không thêm thanh toán)
                                   └──không thuộc khách nào──> không liên quan
```

Dòng đã nạp từ tệp trước không tạo bản ghi mới.

## Quy tắc phải giữ

- Mọi khoản thu về một tài khoản ngân hàng của chủ dự án (8.3) (đã chốt).
- Dữ liệu cho phép mỗi cơ sở trỏ về một tài khoản nhận tiền riêng; phần 1 chỉ cấu hình và đối soát một tài khoản (8.3) (đề xuất).
- Không dùng bên trung gian báo biến động số dư; QR tự sinh theo chuẩn VietQR (8.3) (đã chốt).
- Phần đọc tệp nằm sau một lớp trung gian, mỗi ngân hàng một bộ đọc (8.3) (đề xuất).
- Nguồn giao dịch ngân hàng là một lớp trung gian; cắm nguồn tự động sau này không sửa logic khớp (8.3) (không nhãn).
- Nội dung chuyển khoản là mã hóa đơn ngắn, không dấu, không quá 19 ký tự (8.3) (không nhãn; con số 19 chưa có nguồn, mục 10).
- Tự khớp chỉ khi nội dung chứa đúng một mã hóa đơn **và** số tiền bằng số còn nợ. Mọi trường hợp khác vào "cần đối soát" (8.3) (không nhãn).
- Mỗi giao dịch ngân hàng chỉ được xử lý một lần; nạp lại cùng tệp hoặc hai tệp chồng khoảng thời gian không tạo khoản thu trùng (8.3, mục 5) (không nhãn).
- Hóa đơn đã ghi tay là đã thu thì dòng sao kê tương ứng không tự ghi thêm (8.3) (không nhãn).
- Tiền "không liên quan" không sinh bút toán doanh thu (8.3) (không nhãn).
- Tiền trả thừa giữ ở số dư trả thừa theo hợp đồng, tự trừ vào hóa đơn kế tiếp khi phát hành, hoàn cùng cọc khi hợp đồng kết thúc (7.4) (đề xuất).
- Mọi thanh toán sinh bút toán trong cùng giao dịch (7.4) (không nhãn).
- Trang hóa đơn công khai chỉ hiện tên khách, tên phòng và nội dung hóa đơn (mục 9) (không nhãn).
- Tiền cọc thu được không ghi vào doanh thu (mục 5) (không nhãn).
- Thu tiền và đối soát không phụ thuộc lịch đóng tiền của hợp đồng: quy tắc khớp chỉ nhìn mã hóa đơn và số còn nợ, nên chạy như nhau với hợp đồng trả trước lẫn trả sau. Hạn đóng là của từng hóa đơn, do Cho thuê gửi kèm sự kiện; Tài chính dùng đúng hạn đó để chuyển quá hạn và không tự suy ra từ lịch, dù hạn là ngày cố định hay theo ngày bắt đầu hợp đồng (7.2b; cài đặt đã chốt). Ngoại lệ duy nhất: phát hành trễ thì lúc phát hành Tài chính ghi hạn không sớm hơn ngày phát hành cộng 3 ngày (Q-07; chủ dự án duyệt 29/11).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hóa đơn đã thu đủ / quá hạn | Tài chính | Thông báo | Cập nhật việc cần chú ý, thôi nhắc khách |
| Tiền về chưa khớp được | Tài chính | Thông báo | Tạo việc "cần đối soát" |
| Cọc đã xử lý xong | Tài chính | Cho thuê, Thông báo | Khi khoản thu là phần khách đóng thêm lúc trả phòng, xem [06](06-tra-phong-va-xu-ly-coc.md) |

Cho thuê không nghe sự kiện thu tiền nào khác: nó không cần biết khách đã trả hay chưa.

## Ngoại lệ và sửa sai

- **Ghi tay nhầm hóa đơn, nhầm số tiền, nhầm hình thức:** không sửa thanh toán; ghi đảo rồi ghi lại ([12](12-sua-sai-va-ghi-dao.md)).
- **Gán tay nhầm:** như trên.
- **Tệp sai định dạng hoặc có dòng không đọc được:** báo số dòng lỗi; các dòng đọc được vẫn xử lý. Bản thiết kế không nói rõ; xem điểm còn mở 6.
- **Ngân hàng thêm chữ vào đầu hoặc cắt nội dung:** quy tắc "chứa đúng một mã" có thể không chạy. Chưa xác minh (mục 10).
- **Khách chuyển hai lần cho một hóa đơn:** lần đầu tự khớp; lần hai số tiền không còn bằng số còn nợ (bằng 0) nên vào đối soát, người vận hành gán thành trả thừa.
- **Khách chuyển theo mã của hóa đơn đã bị ghi đảo:** vào đối soát.
- **Khách chuyển một khoản cho hai hóa đơn:** vào đối soát; xem điểm còn mở 3.

## Ví dụ trong dữ liệu mẫu

- Lần nạp sao kê 04/12/2026 lúc 10:05: 12 dòng, 7 tiền vào; tự khớp 3, cần đối soát 2, bỏ qua 2 dòng đã nạp từ tệp ngày 02/12. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 6.
- Tự khớp dù nội dung có thêm chữ: "HD2611P104 le thu ha" (mục 6).
- Không có mã: "chuyen tien phong" 4.500.000 ₫, có thể gán cho bốn hóa đơn đang nợ hoặc "không liên quan" (mục 6).
- Ghi tay rồi sao kê về: `HD2611P202` ghi tay 03/12 08:30, dòng sao kê 6.752.500 ₫ chờ xác nhận là cùng một khoản (mục 5, mục 6).
- Thu một phần: `HD2610P203` đã thu 300.000 ₫ tiền mặt, còn nợ 6.457.500 ₫ (mục 6).

## Kiểm thử cần có

- Tự khớp: đúng mã, đúng số còn nợ. Hóa đơn thu một phần, khách trả đúng phần còn lại: tự khớp.
- Không tự khớp: thiếu 1 đồng; thừa 1 đồng; không mã; hai mã; mã không tồn tại; mã của hóa đơn nháp; mã của hóa đơn đã ghi đảo; mã của hóa đơn đã thu đủ.
- Mã nằm giữa nội dung, viết thường, có thêm chữ trước và sau; một mã là tiền tố của mã khác (ví dụ `HD2611P10` và `HD2611P104`) không được khớp nhầm.
- Nạp cùng một tệp hai lần; nạp hai tệp chồng ngày; hai người nạp cùng tệp đồng thời: không có thanh toán trùng.
- Sao kê không có số tham chiếu: nhận diện bằng ngày giờ, số tiền, nội dung. Hai giao dịch thật giống hệt nhau cả ba trường: xem điểm còn mở 5.
- Ghi tay trước, sao kê sau: dòng vào đối soát, tổng đã thu không đổi sau khi xác nhận.
- Gán tay trả thừa: số dư trả thừa tăng đúng phần dư; hóa đơn kế tiếp khi phát hành bị trừ đúng số đó, một lần.
- "Không liên quan": không có bút toán doanh thu, không có phân bổ.
- Mọi thanh toán: bút toán cân, cùng giao dịch với thanh toán; lỗi giữa chừng thì cả hai cùng không có.
- Trang công khai: mã sai trả 404 không lộ thông tin; số còn nợ và QR cập nhật sau khi thu một phần; không hiện điện thoại, giấy tờ của khách.
- Mã hóa đơn sinh ra: không dấu, không quá 19 ký tự, không trùng.
- Tệp có dòng tiền ra: bị bỏ qua, không thành giao dịch cần đối soát.
- Tệp mã hóa khác UTF-8 (bộ đọc phải tự xử lý): nội dung có dấu không vỡ.

## Màn hình liên quan

- [Thu tiền và đối soát](../man-hinh/10-reconcile.md), [Thu tiền trên điện thoại](../man-hinh/27-reconcilemobile.md)
- [Kết quả nạp sao kê](../man-hinh/20-statementimport.md), [Ghi thu bằng tay](../man-hinh/28-manualpayment.md)
- [Hóa đơn gửi khách](../man-hinh/05-invoice.md), [Chi tiết hóa đơn](../man-hinh/19-invoicedetail.md)
- [Sổ cái](../man-hinh/29-ledger.md), [Trạng thái lỗi và trống](../man-hinh/30-states.md)

## Điểm còn mở

1. Tên ngân hàng và một tệp sao kê mẫu: cần trước kế hoạch 3 để viết bộ đọc đầu tiên (8.3).
2. Giới hạn 19 ký tự của nội dung VietQR và việc ngân hàng thêm hoặc cắt nội dung: chưa xác minh (mục 10). Phải thử bằng một giao dịch thật trước khi chốt cách sinh mã.
3. Một khoản tiền gán cho nhiều hóa đơn. 7.4 nói thanh toán có "phân bổ vào hóa đơn nào" nhưng 8.3 chỉ tả gán vào một hóa đơn. (đề xuất) Cho gán một dòng vào nhiều hóa đơn của cùng một hợp đồng, cũ nhất trước; phần dư vào trả thừa.
4. Bảng 6.5 không có sự kiện báo "dòng cần đối soát đã được xử lý" và "hóa đơn thu một phần". Thông báo không đóng được việc "cần đối soát" và không biết số còn nợ mới. (đề xuất) Thêm "Tiền về đã đối soát xong" và "Hóa đơn đã ghi nhận thanh toán" (mang số còn nợ).
5. Hai giao dịch thật trùng cả ngày giờ, số tiền, nội dung khi sao kê không có số tham chiếu sẽ bị coi là một. (đề xuất) Thêm số thứ tự dòng trong ngày vào khóa nếu tệp có; nếu không, chấp nhận và ghi rõ trong tài liệu vận hành.
6. Tệp có dòng lỗi: nhận phần đọc được hay từ chối cả tệp? (đề xuất) Nhận phần đọc được, báo rõ dòng lỗi; vì nạp lại không gây trùng.
7. Thứ tự dùng số dư trả thừa: 7.4 nói "tự trừ vào hóa đơn kế tiếp khi phát hành". Hóa đơn cũ đang nợ có được trừ không? (đề xuất) Khi gán tay phát sinh trả thừa mà hợp đồng còn hóa đơn nợ khác, hỏi người vận hành có trừ luôn không.
8. Khoản trả thừa của tiền không gắn được hợp đồng nào (không mã, không rõ khách): để ở "cần đối soát" bao lâu? (đề xuất) Không tự xử lý; việc cần chú ý tồn tại cho đến khi có người quyết.
9. Ghi tay "chuyển khoản" rồi không bao giờ có dòng sao kê tương ứng (ghi nhầm): không có gì phát hiện. (đề xuất) Báo cáo các khoản ghi tay chuyển khoản quá 7 ngày chưa có dòng sao kê xác nhận.
