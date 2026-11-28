# 1. Tổng quan và việc cần chú ý

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Main.dc.html` |
| Thiết bị | Máy tính (bản điện thoại: [26-mainmobile.md](26-mainmobile.md)) |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính, Cho thuê, Thông báo |
| Nghiệp vụ liên quan | [Việc cần chú ý và tổng quan](../nghiep-vu/07-viec-can-chu-y-va-tong-quan.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Màn đầu tiên sau khi đăng nhập. Người vận hành nhìn một lần là biết: bao nhiêu phòng đang thuê, tháng này đã thu bao nhiêu, kỳ vừa rồi thu được mấy phần, còn ai nợ và nợ đã bao lâu, và hôm nay phải làm việc gì. Màn này giúp không sót việc: mọi việc đang chờ nằm ở một chỗ, và tự biến mất khi đã xong.

## Mở từ đâu, đi tới đâu

- Mở từ: mục "Tổng quan" trên thanh điều hướng; là trang mặc định sau khi đăng nhập.
- Đi tới: mỗi việc cần chú ý dẫn tới màn xử lý của nó.
  - Hóa đơn quá hạn → [Chi tiết hóa đơn](19-invoicedetail.md)
  - Tiền về cần đối soát → [Thu tiền và đối soát](10-reconcile.md)
  - Sự cố quá 3 ngày → [Chi tiết sự cố](24-ticketdetail.md)
  - Sự cố mới nhận → [Sự cố và bảo trì](08-tickets.md)
  - Cọc chờ hoàn → [Quyết toán trả phòng](13-settlement.md)
  - Hợp đồng sắp hết hạn → [Chi tiết hợp đồng](16-contractdetail.md)
  - Tạm trú chưa đăng ký → [Khách thuê](23-tenants.md)
- Nút "Tạo hợp đồng" → [Tạo hợp đồng](09-contract.md) (trên bản phác nút này chưa gắn liên kết).

## Hiển thị

Số liệu mẫu: xem mục 4, 6, 10, 11 của [du-lieu-mau.md](du-lieu-mau.md).

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Ngày hôm nay và hạn đóng kỳ gần nhất | Cho thuê: kỳ tính tiền và cấu hình chu kỳ của cơ sở | Dòng phụ dưới tiêu đề |
| Đang thuê (số phòng có hợp đồng trên tổng số phòng), danh sách phòng trống | Cho thuê: lịch chiếm chỗ; bản sao phòng từ Tài sản | Chỉ đếm phòng "đang dùng" |
| Đã thu trong tháng | Tài chính: thanh toán có ngày nằm trong tháng lịch hiện tại | Tính theo ngày tiền về, không theo kỳ hóa đơn |
| Tỷ lệ thu của kỳ | Tài chính: tổng đã thu chia tổng đã phát hành của các hóa đơn thuộc kỳ; số hóa đơn thu đủ | Kỳ hiển thị là kỳ mới phát hành gần nhất |
| Còn phải thu, chia bốn nhóm tuổi nợ | Tài chính: số còn nợ của hóa đơn đã phát hành, nhóm theo số ngày trễ hạn | Chưa đến hạn, 1–15, 16–30, trên 30 ngày |
| Chi phí trong tháng, số khoản | Tài chính: chi phí | Theo ngày của khoản chi |
| Việc cần chú ý | Thông báo: danh sách việc đang mở | Mỗi việc có nhãn loại, tiêu đề, chi tiết, nút mở màn xử lý |
| Lấp đầy theo cơ sở | Cho thuê: lịch chiếm chỗ theo cơ sở | Tòa nhiều phòng hiện thanh tỷ lệ; villa hiện trạng thái và ngày hết hợp đồng |
| Tiền về gần đây (4 dòng mới nhất) | Tài chính: giao dịch ngân hàng và thanh toán ghi tay | Kèm trạng thái khớp: tự khớp, cần đối soát và lý do |

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chọn cơ sở (nút "Tất cả cơ sở") | Luôn được | Lọc mọi số liệu và danh sách việc theo một cơ sở hoặc toàn bộ | ADMIN, STAFF |
| Mở một việc cần chú ý | Luôn được | Chuyển sang màn xử lý của việc đó | ADMIN, STAFF |
| Tạo hợp đồng | Luôn được | Mở màn Tạo hợp đồng | ADMIN, STAFF |

Màn này không ghi dữ liệu. Việc "Đánh dấu xong" của tạm trú thực hiện ở màn Khách thuê.

## Quy tắc và kiểm tra

- Số liệu xem được theo từng cơ sở và toàn bộ: phòng đang thuê và trống, đã thu trong tháng, công nợ, chi phí trong tháng (mục 8.7).
- Tổng quan có tỷ lệ thu và công nợ chia theo tuổi nợ 1–15, 16–30, trên 30 ngày (mục 11b, dòng 1).
- Danh sách cần chú ý gom: đến ngày đọc đồng hồ, kỳ chưa chốt, hóa đơn chờ phát hành, hóa đơn quá hạn, tiền về cần đối soát, hợp đồng sắp hết hạn, cọc chờ hoàn, tạm trú chưa đăng ký (mục 8.6); thêm sự cố mới và sự cố quá 3 ngày chưa xong (mục 11b, phần 1b).
- Việc tự biến mất khi điều kiện không còn; người dùng không tự xóa việc (mục 8.6).
- Hợp đồng còn 30 ngày là hết hạn thì thành việc cần chú ý (mục 8.4).
- Tiền về không tự khớp được thì thành việc "cần đối soát"; dòng sao kê của một hóa đơn đã ghi tay cũng vào đây, không tự ghi thu lần hai (mục 8.3).
- Phòng trống ngay từ hôm sau ngày ra, không chờ hoàn cọc; vì vậy P.201 được đếm là trống dù cọc chưa hoàn (mục 8.5).
- Giao diện gọi từng dịch vụ qua cổng; các dịch vụ không gọi nhau (mục 6.5). Mỗi khối số liệu đến từ một dịch vụ và phải tự chịu được việc dịch vụ đó tạm ngưng.

## Trạng thái lỗi và trống

- Không còn việc nào: khối việc cần chú ý hiện "Không còn việc nào cần chú ý" (mẫu 5 ở [30-states.md](30-states.md)).
- Chưa có tiền về, chưa có chi phí: thẻ hiện 0 ₫; danh sách tiền về hiện một dòng báo trống.
- Một dịch vụ không trả lời: chỉ khối của dịch vụ đó hiện lời báo và nút "Thử lại"; các khối khác vẫn dùng được (mẫu 6).
- Không đủ quyền: không áp dụng, cả hai vai trò đều xem được màn này.

## Điểm còn mở

- Bản thiết kế chỉ nêu ba nhóm tuổi nợ; bản phác thêm nhóm "chưa đến hạn" để tổng bốn nhóm bằng số "Còn phải thu". (đề xuất)
- "Tỷ lệ thu" đang tính trên kỳ mới phát hành gần nhất, gồm mọi cơ sở. Bản thiết kế chưa định nghĩa mẫu số; cần chốt có tính cả hóa đơn đầu và hóa đơn cuối hay không. (đề xuất: chỉ hóa đơn kỳ)
- "Đã thu tháng này" tính theo ngày tiền về, nên khác với tổng đã thu của kỳ. Hai số cùng xuất hiện trên màn; cần giữ nhãn rõ như bản phác.
- Dòng tiền về P.202 hiện hai lần ở hai nguồn (ghi tay 08:30 và sao kê 08:27); bản phác chỉ hiện dòng sao kê đang chờ xác nhận. Cần chốt danh sách này lấy giao dịch ngân hàng, thanh toán, hay cả hai.
- Thứ tự sắp xếp việc cần chú ý chưa được quy định. Bản phác xếp: quá hạn, đối soát, sự cố, cọc, hợp đồng, tạm trú. (đề xuất: việc liên quan tiền lên trước)
- Bộ chọn cơ sở mới là một nút, chưa vẽ danh sách thả xuống.
- Bản thiết kế (mục 11c) ghi dịch vụ cấp dữ liệu là Tài chính, Cho thuê, Thông báo. Việc về sự cố đi qua Thông báo; màn này không gọi thẳng Bảo trì. (đề xuất)
