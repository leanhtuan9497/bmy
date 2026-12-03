# 2. Nhập hợp đồng đang chạy

Nguồn: bản thiết kế mục 8.1b, 7.2, 7.4, 6.5 · Dịch vụ: Cho thuê (chính), Tài chính; Thông báo, Bảo trì, Tài sản cập nhật bản sao · Màn hình: Nhập hợp đồng đang chạy

## Mục đích

Tòa 12 phòng đã có khách ở trước khi có hệ thống. Nghiệp vụ này đưa các hợp đồng đó vào với đúng trạng thái hiện tại (cọc đang giữ, chỉ số đồng hồ, số còn nợ, tiền thuê đã trả đến đâu) mà không thu lại cọc và không tạo hóa đơn đầu.

Dùng một lần cho mỗi cơ sở khi bắt đầu dùng hệ thống, và dùng lại mỗi khi nhận vận hành một cơ sở đã có khách.

## Ai tham gia

- Quản trị: nhập từng hợp đồng bằng biểu mẫu, dựa trên sổ sách cũ. Nhân viên không nhập được, vì việc này sinh bút toán mở sổ (Q-33, Q-39); API trả 403 cho nhân viên (kế hoạch 2e, việc 2).
- Cho thuê: tạo khách, hợp đồng, dòng lịch, chỉ số mở đầu, số dư mở đầu.
- Tài chính: ghi bút toán mở sổ cho cọc và số còn nợ.

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: cơ sở, phòng đã có trong Tài sản; cấu hình phí, ngày đọc đồng hồ và lịch đóng tiền mặc định đã đặt ([11](11-cau-hinh-phi-va-lich-nhac.md)).
- Xong từng hợp đồng: hợp đồng "có hiệu lực", có dòng lịch, có chỉ số mở đầu, Tài chính đã có số cọc và số nợ mở sổ.
- Xong cả cơ sở: mọi phòng đang có khách đều đã nhập, trước ngày đọc đồng hồ của kỳ đầu tiên tính trên hệ thống.

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Quản trị | Nhập khách thuê và người ở cùng | Cho thuê: khách thuê | Không |
| 2 | Quản trị | Nhập hợp đồng: phòng, ngày bắt đầu thật (trong quá khứ), ngày kết thúc, giá thuê hiện tại, ghi đè phí nếu có, trạng thái tạm trú, và khối "Lịch đóng tiền" giống màn Tạo hợp đồng, điền sẵn bộ mặc định của cơ sở, sửa cho đúng thỏa thuận đang chạy với khách (Q-09) | Chưa ghi, còn trên biểu mẫu | Không |
| 3 | Quản trị | Nhập trạng thái mở đầu: số cọc đang giữ; chỉ số điện nước của lần đọc gần nhất kèm ngày đọc (bắt buộc với phòng có đồng hồ, Q-33); số còn nợ nếu có, kèm diễn giải; tiền thuê đã trả đến hết ngày nào. Mốc này phải là ngày cuối của một tháng tiền thuê theo lịch vừa nhập (Q-31); tháng mới trả một phần thì chọn cuối tháng đó và chỉ ghi phần chưa trả vào số còn nợ (sửa ví dụ của Q-31 theo phán quyết R8 của nhóm xây, chờ chủ dự án xác nhận) | Chưa ghi | Không |
| 4 | Cho thuê | Lưu trong một giao dịch: hợp đồng "có hiệu lực", dòng lịch chiếm chỗ từ ngày bắt đầu thật, giai đoạn giá, lần đọc đồng hồ mở đầu, số dư mở đầu; mốc "tiền thuê đã trả đến" trở thành T ban đầu | Cho thuê: hợp đồng, lịch, chỉ số, số dư mở đầu, bảng chờ gửi | "Hợp đồng được tạo, sửa"; "Số dư mở đầu được tạo, sửa" (cọc đang giữ, số còn nợ, diễn giải, mốc T, trạng thái hiệu lực) |
| 5 | Tài chính | Ghi bút toán mở sổ, đối ứng với tài khoản "số dư mở sổ": cọc đang giữ; số còn nợ vào phải thu của khách. Số còn nợ lớn hơn 0 thành một hóa đơn "nợ mở sổ" đã phát hành, một dòng, không qua doanh thu, để khách có mã chuyển khoản (Q-32; chi tiết phía Tài chính chốt ở kế hoạch 3). Không thu lại cọc, không tạo hóa đơn đầu | Tài chính: biến động cọc "nhận" (mở sổ), bút toán, hóa đơn "nợ mở sổ" nếu có nợ | Không |
| 6 | Thông báo, Bảo trì | Cập nhật bản sao hợp đồng. Nếu tạm trú chưa đăng ký, Thông báo mở việc "đăng ký tạm trú" từ trạng thái tạm trú trong sự kiện hợp đồng, như mọi hợp đồng (Q-33, Q-36) | Bản sao, việc cần chú ý | Không |
| 7 | Cho thuê | Từ kỳ kế tiếp, hợp đồng tham gia chu kỳ hàng tháng như mọi hợp đồng khác: tiền thuê thu tiếp từ T + 1; phí tính từ tháng dương lịch của kỳ đầu tiên sau khi nhập (Q-33) | Không | Theo [03](03-chu-ky-hang-thang.md) |
| 8 | Người vận hành (không bắt buộc) | Lập biên bản nhận phòng "bổ sung", ghi ngày lập thật và ghi chú, để có bản so khi trả phòng (Q-33) | Cho thuê: biên bản | Không |

## Sơ đồ trạng thái

- Hợp đồng nhập vào thẳng trạng thái **có hiệu lực**, không qua nháp. Sau đó đi tiếp như mọi hợp đồng: có hiệu lực → đã báo kết thúc → chờ xử lý cọc → đã kết thúc (7.2).
- Tiến độ nhập của một cơ sở (chỉ để hiển thị trên màn nhập): chưa nhập → đang nhập → đã nhập. Bản thiết kế không định nghĩa trạng thái này; người xây quyết định có lưu hay chỉ suy ra từ "phòng nào chưa có hợp đồng".

## Quy tắc phải giữ

- Có đường nhập riêng, không đi qua luồng khách mới (8.1b) (đề xuất).
- Ngày bắt đầu là ngày thật trong quá khứ (8.1b) (đề xuất).
- Không thu lại cọc và không tạo hóa đơn đầu cho hợp đồng nhập (8.1b) (đề xuất).
- Ghi bút toán mở sổ cho cọc đang giữ và số còn nợ (8.1b) (đề xuất), đối ứng với tài khoản "số dư mở sổ" (7.4; Q-32; quyết định 29/11).
- Trạng thái mở đầu đi sang Tài chính bằng sự kiện "Số dư mở đầu được tạo, sửa", mang đầy đủ cọc đang giữ, số còn nợ, diễn giải, mốc T và trạng thái (hiệu lực hoặc đã hủy); không dùng sự kiện hóa đơn đầu (6.5; Q-32, Q-34; quyết định 29/11).
- Số còn nợ mở đầu lớn hơn 0 thành một hóa đơn "nợ mở sổ" đã phát hành, một dòng, không qua doanh thu (Q-32; quyết định 29/11; chi tiết ở kế hoạch 3).
- Sửa số mở đầu hoặc hủy hợp đồng nhập chỉ được khi hợp đồng chưa có bản tính kỳ nào: Cho thuê phát lại sự kiện với phiên bản mới, Tài chính ghi đảo bản cũ rồi ghi bản mới. Sau đó chỉ sửa bằng nghiệp vụ thường (8.1b; Q-32; quyết định 29/11).
- Chỉ quản trị được nhập hợp đồng đang chạy và sửa, hủy số dư mở đầu (6.6; Q-39; chủ dự án duyệt 29/11).
- Mốc "tiền thuê đã trả đến" phải là ngày cuối của một tháng tiền thuê theo lịch của hợp đồng nhập; phần lệch người vận hành cộng vào số còn nợ mở đầu, kèm diễn giải. Mốc trở thành T ban đầu (8.1b; Q-31; quyết định 29/11).
- Cách xử lý "phần lệch" (sửa ví dụ của Q-31 theo phán quyết R8 của nhóm xây, chờ chủ dự án xác nhận): hệ thống tự thu tiền thuê từ ngày liền sau mốc, nên tiền thuê đó không bao giờ được ghi thêm vào nợ mở đầu. Tháng tiền thuê mới trả một phần: mốc là **cuối** tháng đó, nợ mở đầu chỉ là phần chưa trả của tháng đó. Chưa trả tháng nào: mốc là ngày liền trước ngày bắt đầu, nợ không chứa tiền thuê. Thông báo lỗi `RENT_PAID_THROUGH_NOT_MONTH_END` nói đúng cách này.
- Chỉ số mở đầu, có ngày đọc, bắt buộc với phòng có đồng hồ. Phí tính từ tháng dương lịch của kỳ đầu tiên sau khi nhập; phí của các tháng trước đó coi như đã xử lý ngoài hệ thống, lệch thì đưa vào nợ mở đầu (Q-33; quyết định 29/11).
- Biên bản nhận phòng không bắt buộc với hợp đồng nhập; lập "bổ sung" sau được (Q-33; quyết định 29/11).
- Hợp đồng tham gia chu kỳ hàng tháng từ kỳ kế tiếp (8.1b) (đề xuất).
- Nhập bằng biểu mẫu từng hợp đồng là đủ; nhập hàng loạt từ tệp để người xây quyết định (8.1b) (đề xuất).
- Ràng buộc chống chồng lịch vẫn áp dụng cho hợp đồng nhập (mục 5, 7.2) (không nhãn).
- Cọc mở sổ nằm ở "cọc đang giữ", không phải doanh thu (mục 5) (không nhãn).
- Bút toán mở sổ cũng là bút toán chỉ thêm; nhập sai thì ghi đảo, không sửa (mục 5, 7.4) (không nhãn).
- Chỉ số mở đầu là mốc để tính lượng dùng của kỳ đầu tiên; chỉ số kỳ sau không được nhỏ hơn nó (7.2) (không nhãn).
- Các điều chốt khi xây API nhập (kế hoạch 2e, việc 2; `POST /v1/contracts/import`, chi tiết ở `docs/dich-vu/leasing-service.md`, mục "Nhập hợp đồng đang chạy"), mặc định của nhóm xây, chờ chủ dự án duyệt:
  - Mốc "tiền thuê đã trả đến" được phép bằng ngày liền trước ngày bắt đầu (chưa trả tháng nào); ngày sai thì thông báo nêu hai ngày hợp lệ gần nhất.
  - Ngày bắt đầu không sau hôm nay. Hợp đồng đã qua ngày kết thúc không nhập bằng đường này (kết thúc đúng hôm nay vẫn được).
  - Ngày đọc của chỉ số mở đầu từ 7 ngày trước ngày bắt đầu đến hôm nay (như chỉ số nhận phòng); chỉ số phải đủ cho mọi đồng hồ đang dùng của phòng.
  - Cọc của hợp đồng bằng cọc đang giữ. Có thể nhập nhiều giai đoạn giá; giai đoạn đầu bắt đầu đúng ngày bắt đầu, giai đoạn sau bắt đầu ở ngày đầu một tháng tiền thuê.
  - "Phí đã tính đến tháng" nhập được; bỏ trống thì là tháng liền trước kỳ đang mở sớm nhất của cơ sở, hoặc tháng của kỳ mới nhất nếu cơ sở chỉ có kỳ đã chốt, hoặc tháng liền trước tháng hiện tại nếu cơ sở chưa có kỳ nào (Q-33).
  - Sự kiện số dư mở đầu của lần nhập mang phiên bản 0 (bộ đếm bắt đầu từ 0 như hợp đồng; phán quyết R1 của kế hoạch 2e); mỗi lần sửa hoặc hủy tăng 1. Luôn phát, kể cả cọc và nợ đều 0.
- Các điều chốt ở kế hoạch 2e, việc 3 (hợp đồng nhập trong chu kỳ hằng tháng và khi trả phòng; bản thiết kế 8.1b), mặc định của nhóm xây, chờ chủ dự án duyệt:
  - Mốc "tiền thuê đã trả đến" không được sau ngày kết thúc khi hợp đồng có ngày kết thúc (`RENT_PAID_THROUGH_AFTER_END`, phán quyết R2); bằng đúng ngày kết thúc thì được (tháng tiền thuê cuối dừng ở đó); hợp đồng không thời hạn không có cận trên.
  - T của hợp đồng là ngày lớn hơn giữa dòng tiền thuê xa nhất và mốc "tiền thuê đã trả đến" (khi số dư mở đầu còn hiệu lực). Chốt kỳ, tính lại, rút ngắn (không rút ngắn được trước mốc), quyết định "dồn vào quyết toán" của hợp đồng đã báo trả (Q-23) và quyết toán đều dùng T này. Đã trả xa (ví dụ đến 31/12) thì các kỳ trước đó không có dòng tiền thuê; kỳ chỉ còn phí và điện nước, bản tính rỗng thì không tạo (Q-51).
  - "Phí đã tính đến tháng" nhập tay không được trước giá trị mặc định (`FEES_CHARGED_THROUGH_TOO_EARLY`, phán quyết R5): không thu lùi phí. Hai trường hợp biên cần biết: cơ sở còn một kỳ mở đã cũ thì kỳ đó thu phí từ tháng của nó trở đi; cơ sở chưa có kỳ nào mà kỳ đầu được mở tay cho tháng hiện tại thì theo mặc định tháng đó không thu phí (mặc định là tháng liền trước tháng hiện tại; nhập tay tháng sớm hơn để thu).
  - Chỉ số mở đầu không được đọc sau ngày đọc của kỳ đang mở sớm nhất mà hợp đồng phải đọc (`OPENING_READING_AFTER_PERIOD`, phán quyết R4): ví dụ nhập ngày 27/09 khi kỳ 9 (ngày đọc 25/09) đang mở thì chỉ số mở đầu phải là chỉ số đọc không sau 25/09. Sau ngày đọc của kỳ đã chốt thì được.
  - Khách đứng tên phải có điện thoại hoặc email như khi kích hoạt (`CONTRACT_INCOMPLETE`, Q-52, phán quyết R3).
  - Sửa chỉ số mở đầu bằng đường chỉ số nhận phòng (`PUT /v1/contracts/{id}/move-in-readings`) trên hợp đồng nhập: chỉ quản trị, phải đủ mọi đồng hồ đang dùng, ngày đọc theo phán quyết R4 (phán quyết R6).
  - Biên bản nhận phòng của hợp đồng nhập luôn là "bổ sung": bắt buộc ghi chú (`SUPPLEMENTARY_NOTE_REQUIRED`), mang ngày lập thật, không nhận chỉ số (`HANDOVER_SUPPLEMENTARY_NO_READINGS`); hạng mục, ảnh, chữ ký, khóa như biên bản thường. Trả phòng không cần biên bản nhận phòng: biên bản trả phòng chép hạng mục từ bản sao đồ đạc của phòng, so sánh hiện một phía.
  - **Giới hạn đã biết: nhập sau khi kỳ hiện tại của cơ sở đã chốt** (rà soát toàn nhánh kế hoạch 2e, I2; chưa sửa, chờ chủ dự án chọn cách xử lý, xem "Điểm còn mở"). Tháng tiền thuê đầu tiên sau mốc thuộc một kỳ đã chốt, kỳ đó không chốt lại, nên tháng đó được thu trễ một kỳ, gộp với tháng sau. Ví dụ với lịch mặc định (ngày đọc 25, phát hành 26, hạn ngày 5, trả trước): kỳ 9 chốt ngày 26/09; ngày 28/09 nhập một hợp đồng đã trả đến 30/09; tiền thuê tháng 10 (lẽ ra thuộc hóa đơn kỳ 9, hạn 05/10) chỉ được tính khi chốt kỳ 10, cùng tháng 11, hạn 05/11. Điện nước cũng vậy: lượng dùng từ chỉ số mở đầu (đọc 25/09) tới ngày đọc của kỳ 10 (25/10) nằm trọn trong một kỳ thì đúng, nhưng nếu chỉ số mở đầu là chỉ số cũ hơn (ví dụ 25/08, của lần đọc trước kỳ 9 đã chốt) thì kỳ 10 nhận lượng dùng hai tháng như một lượng, và giá bậc thang tính trên lượng gộp đó thành cao hơn hai tháng tính riêng.
  - Trả phòng trước mốc đã trả: gợi ý hoàn tính các ngày đã trả ngoài hệ thống theo giá hợp đồng tại đầu tháng tiền thuê chứa chúng, chia theo số ngày của tháng tiền thuê, làm tròn một lần mỗi tháng; ngày nào có dòng tiền thuê đã lưu thì theo giá của dòng (phán quyết R5 của 2d). Ví dụ: P.202 đã trả đến 31/10, ra 20/10: 6.000.000 × 11 ÷ 31 = 2.129.032. Gợi ý không thành dòng.
- Các điều chốt ở kế hoạch 2e, việc 4 (sửa, hủy số dư mở đầu, phát lại), mặc định của nhóm xây, chờ chủ dự án duyệt:
  - "Chưa có bản tính kỳ nào" (Q-32) được hiểu là **chưa có bản tính nào, mọi loại, kể cả bản đã hủy**; có rồi thì 409 `OPENING_BALANCE_LOCKED`. Hợp đồng phải đang có hiệu lực (đã báo trả: 409 `CONTRACT_NOT_ACTIVE`, hủy báo trả trước); hợp đồng thường: 409 `CONTRACT_NOT_IMPORTED`.
  - Sửa: `version` là phiên bản của số dư mở đầu. Kiểm như lúc nhập theo lịch và ngày kết thúc hiện tại, nhưng mốc "tiền thuê đã trả đến" và con trỏ phí chỉ kiểm khi giá trị đổi (con trỏ phí bỏ trống là giữ nguyên). Đổi chỉ con trỏ phí cũng tăng phiên bản số dư và phát một sự kiện số dư. Không đổi gì: không ghi, không phát.
  - Hủy: `version` là phiên bản của hợp đồng. Có biên bản đã khóa: 409 `IMPORT_HAS_LOCKED_HANDOVER`. Còn khoản phát sinh: 409 `IMPORT_HAS_CHARGES`, xóa khoản trước (phán quyết R10: khoản của hợp đồng đã hủy không lên hóa đơn nào). Lần đọc kỳ đã nhập ở kỳ đang mở của hợp đồng bị hủy được giữ, thành "của khách trước" với hợp đồng sau trên phòng (chốt kỳ đòi nhập lại, nên an toàn).
  - "Chưa có bản tính" khác "chưa có kỳ nào tính tới": kỳ đã chốt mà bỏ qua hợp đồng vì không có gì để thu (Q-51) không tạo bản tính, nên vẫn sửa, hủy được.
  - Phát lại toàn bộ gồm mọi số dư mở đầu, cả bản đã hủy, với phiên bản đang lưu (Q-38).
  - Sửa chỉ số mở đầu qua đường chỉ số nhận phòng: ngày đọc không sau ngày đọc sớm nhất trong các lần đọc kỳ của chính hợp đồng (kể cả kỳ đã chốt), ngoài hạn của kỳ đang mở (rà soát việc 3, m1).
- Hợp đồng nhập mang lịch đóng tiền riêng của nó, và mốc "tiền thuê đã trả đến hết ngày nào" phải cho kết quả đúng với cả trả trước lẫn trả sau, cả hạn đóng cố định lẫn theo ngày bắt đầu hợp đồng: hóa đơn tháng đầu tiên trên hệ thống thu tiền thuê bắt đầu từ ngày liền sau mốc đó, không thu lại ngày đã trả và không bỏ sót ngày nào. Với trả trước, mốc thường là cuối tháng tiền thuê hiện tại hoặc xa hơn; với trả sau, mốc là cuối tháng tiền thuê gần nhất đã thu (8.1b, 7.2b; Q-09, Q-31; quyết định 29/11).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng được tạo, sửa (kèm tên, điện thoại, email khách, trạng thái tạm trú) | Cho thuê | Thông báo, Bảo trì, Tài sản | Cập nhật bản sao; Tài sản chặn ngừng dùng phòng; Thông báo mở việc "đăng ký tạm trú" nếu chưa đăng ký |
| Số dư mở đầu được tạo, sửa (`leasing.opening-balance.upserted.v1`; cọc đang giữ, số còn nợ, diễn giải, mốc tiền thuê đã trả đến, trạng thái hiệu lực hoặc đã hủy; có số phiên bản riêng) | Cho thuê | Tài chính | Ghi bút toán mở sổ cho cọc và số còn nợ; khi nhận phiên bản mới thì ghi đảo bản cũ rồi ghi bản mới |

Hợp đồng nhập không phát sự kiện "Khoản phải thu đã tính" loại hóa đơn đầu: Tài chính biết số cọc đang giữ qua sự kiện số dư mở đầu.

## Ngoại lệ và sửa sai

- **Nhập sai số cọc hoặc số nợ:** khi hợp đồng chưa có bản tính kỳ nào, quản trị sửa số mở đầu; Cho thuê phát lại sự kiện với phiên bản mới, Tài chính ghi đảo bút toán mở sổ cũ rồi ghi bản mới (Q-32). Khi đã có bản tính kỳ thì chỉ sửa bằng nghiệp vụ thường ([12](12-sua-sai-va-ghi-dao.md)).
- **Nhập sai chỉ số mở đầu:** sửa được trước khi kỳ đầu tiên chốt. Sau khi chốt thì dùng tính lại của kỳ đó.
- **Nhập sai phòng hoặc sai ngày, nhập nhầm cả hợp đồng:** khi hợp đồng chưa có bản tính kỳ nào, không có biên bản đã khóa và không còn khoản phát sinh, quản trị hủy hợp đồng nhập; sự kiện số dư mở đầu mang trạng thái "đã hủy" và Tài chính ghi đảo bút toán mở sổ (Q-32). Sau đó thì đi qua nghiệp vụ thường.
- **Phòng đã có hợp đồng trong hệ thống:** bị ràng buộc chống chồng từ chối.
- **Khách đã trả tiền thuê không đến cuối tháng tiền thuê** (ví dụ mới trả đến 15/09 với giá 6.000.000): nhập mốc là **cuối tháng tiền thuê đang dở** (30/09) và ghi phần chưa trả của tháng đó vào số còn nợ mở đầu (16–30/09 = 6.000.000 × 15 ÷ 30 = 3.000.000), kèm diễn giải; kỳ 9 thu tiền thuê tháng 10 (Q-31; sửa ví dụ của Q-31 theo phán quyết R8 của nhóm xây, chờ chủ dự án xác nhận). Không nhập mốc 31/08 kèm nợ 3.000.000: hệ thống sẽ thu cả tháng 9 (6.000.000) lẫn khoản nợ, đòi 9.000.000 cho một tháng chỉ còn thiếu 3.000.000.
- **Nhập sai số cọc, số nợ, mốc đã trả hoặc con trỏ phí khi chưa có bản tính nào:** quản trị sửa số dư mở đầu (`PUT /v1/contracts/{id}/opening-balance`, kế hoạch 2e việc 4). Mỗi lần sửa có đổi: số dư tăng một phiên bản, một sự kiện số dư; cọc đổi thì cọc của hợp đồng đổi theo.
- **Nhập nhầm cả hợp đồng khi chưa có bản tính nào:** quản trị hủy hợp đồng nhập (`POST /v1/contracts/{id}/import/cancel`): hợp đồng "đã hủy", phòng trống lại và nhập lại được ngay; chỉ số mở đầu, biên bản nháp và tệp của chúng bị bỏ. Có biên bản đã khóa thì không hủy được (409 `IMPORT_HAS_LOCKED_HANDOVER`); còn khoản phát sinh thì không hủy được (409 `IMPORT_HAS_CHARGES`), xóa các khoản đó trước (phán quyết R10). Kỳ đã chốt mà bỏ qua hợp đồng vì không có gì để thu không chặn sửa hay hủy, vì không tạo bản tính.
- **Nhập sau khi kỳ hiện tại của cơ sở đã chốt** (giới hạn đã biết, mục "Quy tắc"): tháng tiền thuê đầu tiên sau mốc bị thu trễ một kỳ, gộp với tháng sau (ví dụ kỳ 9 chốt 26/09, nhập 28/09, đã trả đến 30/09: tiền thuê tháng 10 lên hóa đơn kỳ 10, hạn 05/11, cùng tháng 11), và điện nước từ chỉ số mở đầu cũ có thể dồn hai tháng vào một kỳ, làm giá bậc thang sai. Cách tránh cho tới khi chủ dự án chọn cách xử lý: nhập trước khi chốt kỳ (trước ngày phát hành), hoặc ghi chỉ số mở đầu đúng ngày đọc của kỳ vừa chốt; nếu đã lỡ, báo khách hạn đóng tháng đầu là hạn của kỳ sau.
- **Phòng có đồng hồ mà thiếu chỉ số mở đầu:** không lưu được; nếu vẫn lọt thì chốt kỳ bị chặn, nêu tên phòng (Q-22, Q-33).
- **Nhập sau ngày đọc đồng hồ của kỳ đầu:** hợp đồng lỡ kỳ đó; kỳ không chốt lại. Vì vậy phải nhập xong trước ngày đọc.

## Ví dụ trong dữ liệu mẫu

- Hệ thống bắt đầu dùng 20/09/2026; kỳ đầu tiên tính trên hệ thống là kỳ 9/2026. 10 phòng có khách, đã nhập 5, đang nhập P.202. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 4, đoạn "Nhập hợp đồng đang chạy".
- P.202: cọc 6.000.000, tiền thuê đã trả đến hết 30/09/2026, nợ 0, chỉ số tại lần đọc 25/08/2026 là điện 3.906, nước 287. Đó là mốc đầu của kỳ 9 (26/08–25/09).
- Lưu ý: chỉ số nhập là chỉ số của **lần đọc gần nhất trước kỳ đầu**, không phải chỉ số của ngày nhập.

## Kiểm thử cần có

**Đã có sau kế hoạch 2e** (phía Cho thuê; tên lớp test ở `docs/dich-vu/leasing-service.md`): mốc không phải cuối tháng tiền thuê và lời hướng dẫn theo R8 (`ContractImportApiTest`); trả đến 15/09 nhập mốc 30/09 nợ 3.000.000 (`ImportedContractBillingApiTest.partlyPaidMonthRecipeBillsOnlyFromNextRentMonth`); sửa số dư (phiên bản tăng 1, một sự kiện, không đổi thì không sự kiện, phiên bản lệch 409, đua với chốt kỳ) và hủy (đua với chốt kỳ, nhập lại ngay, biên bản đã khóa 409, xóa biên bản nháp, chỉ số mở đầu và ảnh; sửa và hủy vẫn được sau một kỳ đã chốt bỏ qua hợp đồng vì không có gì để thu, kỳ sau thu tiền thuê từ ngày sau mốc đã sửa, mỗi ngày một lần) (`OpeningBalanceApiTest`, `HandoverFilesApiTest`); thiếu chỉ số mở đầu bị từ chối, phòng không đồng hồ nhập được; phí kỳ đầu từ tháng của kỳ (P.202); nhân viên 403, quản trị được; chồng ngày bị từ chối; tên khách có dấu (`ContractImportApiTest`, `ImportedContractBillingApiTest`); chốt kỳ sau khi nhập với lượng điện từ chỉ số mở đầu, trả trước đã trả hết tháng hiện tại, trả sau, đóng theo ngày bắt đầu, đi hết luồng trả phòng đến `ENDED`, trả phòng trước mốc với gợi ý hoàn 2.129.032, báo trả không sau mốc, rút ngắn trước mốc, đổi lịch sau khi nhập, tính lại kỳ đầu, biên bản nhận phòng bổ sung (`ImportedContractBillingApiTest`, `HandoverApiTest`, `SettlementCalculatorTest`); trên cụm thật: nhập, sửa, hủy và nhập lại cùng phòng với đúng các sự kiện và phiên bản 0, 1, 2 (`infra/smoke.sh` bước 29, 30, 32). **Chưa có, chờ kế hoạch 3 (Tài chính):** mọi dòng về bút toán mở sổ, hóa đơn "nợ mở sổ", ghi đảo khi sửa hay hủy, sự kiện đến hai lần, không sinh bút toán rỗng, cọc mở sổ được trừ và hoàn, kiểm tra lệch của kỳ đầu; việc "đăng ký tạm trú" ở Thông báo (kế hoạch 4). Cho thuê đã phát đủ dữ liệu cho các dòng đó (sự kiện mang tình trạng tạm trú, số dư mở đầu).

- Nhập một hợp đồng: Tài chính có đúng một biến động cọc và bút toán mở sổ, đối ứng "số dư mở sổ"; không có hóa đơn đầu.
- Nhập với số còn nợ lớn hơn 0: phải thu của khách tăng đúng số đó; có một hóa đơn "nợ mở sổ" đã phát hành, không ghi doanh thu; số này hiện trong công nợ và tuổi nợ.
- Sửa số dư mở đầu khi chưa có bản tính kỳ nào: sự kiện mang phiên bản mới; Tài chính ghi đảo bản cũ và ghi bản mới, tổng trên sổ đúng số mới. Sự kiện phiên bản cũ đến sau bị bỏ qua.
- Hủy hợp đồng nhập khi chưa có bản tính kỳ nào: bút toán mở sổ bị ghi đảo. Sửa hoặc hủy sau khi đã có bản tính kỳ: bị từ chối.
- Mốc "tiền thuê đã trả đến" không rơi vào ngày cuối của một tháng tiền thuê theo lịch đã nhập: bị từ chối (Q-31); thông báo hướng dẫn chọn cuối tháng đang dở và chỉ ghi phần chưa trả vào nợ (phán quyết R8).
- Khách mới trả đến 15/09, nhập mốc 30/09 với nợ 3.000.000: kỳ 9 thu tiền thuê tháng 10, không thu lại tháng 9; sự kiện số dư mang nợ 3.000.000 (phán quyết R8).
- Sửa số dư mở đầu khi chưa có bản tính nào: phiên bản số dư tăng 1, một sự kiện; không đổi gì thì không sự kiện; phiên bản lệch 409; sửa đua với chốt kỳ: hoặc kỳ tính theo mốc mới, hoặc sửa bị 409. Hủy đua với chốt kỳ: hoặc hợp đồng đã hủy và kỳ không có bản tính của nó, hoặc hủy bị 409.
- Hủy hợp đồng nhập: phòng nhập lại được ngay; có biên bản đã khóa thì bị từ chối; biên bản nháp, chỉ số mở đầu và ảnh của chúng bị xóa.
- Phòng có đồng hồ mà không nhập chỉ số mở đầu: bị từ chối. Villa không có đồng hồ: nhập được không cần chỉ số.
- Phí của kỳ đầu sau khi nhập: tính từ tháng dương lịch của kỳ đó, không tính lùi các tháng trước (P.202: kỳ 9 thu phí tháng 9).
- Nhân viên gọi nhập, sửa hoặc hủy số dư mở đầu: 403; quản trị: được (Q-39).
- Hợp đồng nhập có tạm trú chưa đăng ký: Thông báo có việc "đăng ký tạm trú".
- Lập biên bản nhận phòng bổ sung sau khi nhập: được, mang ngày lập thật.
- Nhập với số còn nợ bằng 0 và cọc bằng 0: không sinh bút toán rỗng.
- Sự kiện mở sổ đến hai lần: chỉ một bộ bút toán.
- Nhập hai hợp đồng chồng ngày trên một phòng: cái thứ hai bị từ chối.
- Sau khi nhập, chốt kỳ kế tiếp: hợp đồng được tính; lượng điện bằng chỉ số mới trừ chỉ số mở đầu.
- Tiền thuê đã trả đến hết tháng hiện tại, hợp đồng trả trước: hóa đơn kỳ đầu thu tiền thuê tháng sau, không thu trùng tháng hiện tại.
- Hợp đồng nhập trả sau, đã trả đến hết tháng trước: hóa đơn kỳ đầu thu tiền thuê tháng hiện tại (tháng vừa ở), không thu tháng sau.
- Hợp đồng nhập đóng theo ngày bắt đầu (ngày 16), đã trả đến hết ngày 15 tháng sau: hóa đơn kỳ đầu tiên trên hệ thống được tính lúc chốt kỳ được gán, phát hành từ ngày phát hành của nó, và thu tháng tiền thuê kế tiếp, không trùng.
- Kỳ đầu kiểm tra lệch (số bản tính đã tạo so với số hóa đơn nháp) vẫn khớp khi mọi hợp đồng đều là hợp đồng nhập.
- Hợp đồng nhập đi hết luồng trả phòng: cọc mở sổ được trừ và hoàn đúng.
- Trả phòng trước mốc đã trả, không có dòng tiền thuê nào đã lưu: quyết toán không có dòng tiền thuê, gợi ý hoàn theo giá hợp đồng (P.202: 2.129.032); không lỗi.
- Hợp đồng nhập đã báo trả với ngày ra không sau mốc đã trả: kỳ bỏ qua, mọi khoản dồn vào quyết toán.
- Rút ngắn hợp đồng nhập về trước mốc đã trả: bị từ chối như hợp đồng thường rút ngắn trước T.
- Đổi lịch đóng tiền của hợp đồng nhập để mốc không còn là cuối tháng tiền thuê: kỳ đầu thu từ ngày liền sau mốc bằng một dòng chia ngày, không chồng, không hở.
- Tính lại bản tính kỳ đầu của hợp đồng nhập: không thu lùi tiền thuê trước mốc, điện nước vẫn từ chỉ số mở đầu.
- Biên bản nhận phòng bổ sung: thiếu ghi chú bị từ chối; gửi chỉ số bị từ chối; hợp đồng thường không bị ảnh hưởng.
- Tên khách có dấu nguyên vẹn sau khi nhập.

## Màn hình liên quan

- [Nhập hợp đồng đang chạy](../man-hinh/17-importcontract.md)
- [Danh sách hợp đồng](../man-hinh/15-contracts.md), [Chi tiết hợp đồng](../man-hinh/16-contractdetail.md)
- [Khách thuê](../man-hinh/23-tenants.md), [Sổ cái](../man-hinh/29-ledger.md) (bút toán mở sổ)

## Điểm còn mở

Cả chín điểm của tệp này đã có lời đáp trong [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md), đều mang nhãn "quyết định 29/11" trừ khi ghi khác. Số thứ tự giữ nguyên để các tham chiếu dạng `02#3` không lệch. Phần việc của Tài chính trong điểm 1, 2, 4 (cách ghi bút toán, hóa đơn "nợ mở sổ") chốt chi tiết ở kế hoạch 3.

1. **Đã chốt (Q-32, Q-34):** Cho thuê phát sự kiện "Số dư mở đầu được tạo, sửa" (`leasing.opening-balance.upserted.v1`) mang trạng thái mở đầu đầy đủ: cọc đang giữ, số còn nợ, diễn giải, mốc T, trạng thái. Sự kiện gắn với mã hợp đồng và có số phiên bản riêng của số dư mở đầu; bên nhận bỏ qua bản cũ.
2. **Đã chốt (Q-32):** bút toán mở sổ đối ứng với một tài khoản mới, "số dư mở sổ" (đã thêm vào 7.4).
3. **Đã chốt (Q-31):** mốc "tiền thuê đã trả đến" bắt buộc là ngày cuối của một tháng tiền thuê theo lịch của hợp đồng nhập; tiền của phần lệch người vận hành cộng vào số còn nợ mở đầu, kèm diễn giải. **Lưu ý (phán quyết R8 của nhóm xây, kế hoạch 2e, chờ chủ dự án xác nhận):** ví dụ của Q-31 trong tài liệu quyết định (mốc 31/08 cộng nợ 3.000.000 cho khách đã trả đến 15/09) làm kỳ 9 thu thêm cả tháng 9, đòi hai lần; hệ thống hướng dẫn chọn mốc là cuối tháng tiền thuê đang dở (30/09) và chỉ ghi phần chưa trả của tháng đó vào nợ (mục "Ngoại lệ và sửa sai"). Tài liệu quyết định chưa sửa, chờ chủ dự án.
4. **Đã chốt (Q-32):** số còn nợ mở sổ lớn hơn 0 thành một hóa đơn "nợ mở sổ" đã phát hành, một dòng, không qua doanh thu, để khách có mã chuyển khoản.
5. **Đã chốt (Q-33, Q-36, Q-50):** việc "đăng ký tạm trú" của hợp đồng nhập sinh từ trạng thái tạm trú trong "Hợp đồng được tạo, sửa", như mọi hợp đồng; không còn sự kiện "hợp đồng có hiệu lực" riêng.
6. **Đã chốt (Q-32):** sửa số mở đầu hoặc hủy hợp đồng nhập được khi hợp đồng chưa có bản tính kỳ nào; Cho thuê phát lại sự kiện với phiên bản mới, Tài chính ghi đảo bản cũ rồi ghi bản mới. Sau đó chỉ sửa bằng nghiệp vụ thường.
7. **Đã chốt (Q-33; Q-39, chủ dự án duyệt 29/11):** chỉ quản trị được nhập hợp đồng đang chạy và sửa, hủy số dư mở đầu.
8. **Đã chốt (Q-33):** biên bản nhận phòng của hợp đồng nhập không bắt buộc; được lập "bổ sung" sau, ghi ngày lập thật và ghi chú, để có bản so khi trả phòng.
9. **Đã chốt (Q-09):** biểu mẫu nhập có cùng khối "Lịch đóng tiền" như màn Tạo hợp đồng, điền sẵn bộ mặc định của cơ sở; mốc "tiền thuê đã trả đến" được kiểm tra theo lịch đó (điểm 3). Màn phác Nhập hợp đồng đang chạy chưa có khối này; cần bổ sung khi sửa màn.

**Còn mở sau kế hoạch 2e** (mặc định của nhóm xây, chờ chủ dự án; danh sách đầy đủ ở `docs/nhat-ky-xay-dung.md`, mục "Kế hoạch 2e, còn treo"): **câu hỏi cho chủ dự án về nhập sau khi kỳ hiện tại đã chốt** (giới hạn đã biết ở mục "Quy tắc" và "Ngoại lệ"): (a) chỉ cảnh báo trên màn Nhập hợp đồng ("kỳ tháng này đã chốt, tháng tiền thuê đầu sẽ lên hóa đơn kỳ sau"), (b) chặn nhập cho tới khi mở kỳ sau, hay (c) chấp nhận như hiện nay; xác nhận sửa ví dụ của Q-31 theo R8 (điểm 3); các phán quyết R1 đến R13 của kế hoạch 2e (phiên bản số dư bắt đầu từ 0, mốc không sau ngày kết thúc, khách phải có điện thoại hoặc email, hạn ngày đọc chỉ số mở đầu, cận dưới của con trỏ phí, sửa chỉ số mở đầu chỉ quản trị, hủy chặn khi còn khoản phát sinh...); mặc định của `feesChargedThrough` và hai trường hợp biên của nó; gợi ý hoàn cho quãng trả ngoài hệ thống tính theo giá hợp đồng; biên bản nhận phòng bổ sung không nhận chỉ số; tệp hợp đồng của hợp đồng nhập in giá tại ngày bắt đầu hay giá đang áp dụng.
