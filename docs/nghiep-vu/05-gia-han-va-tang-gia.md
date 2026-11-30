# 5. Gia hạn và tăng giá

Nguồn: bản thiết kế mục 8.4, 7.2, 7.2b, 6.5, 6.8 · Dịch vụ: Cho thuê (chính), Thông báo; Tài sản và Bảo trì cập nhật bản sao · Màn hình: Chi tiết hợp đồng, Danh sách hợp đồng, Lịch phòng

## Mục đích

Kéo dài một hợp đồng sắp hết và đổi giá thuê mà không mất lịch sử: hợp đồng cũ vẫn là hợp đồng đó, giá cũ vẫn tra lại được, và phòng vẫn không bị chồng lịch.

## Ai tham gia

- Thông báo: tự tính việc "hợp đồng sắp hết hạn" và "đã hết hạn, chưa xử lý" từ ngày kết thúc trong bản sao hợp đồng (Q-36).
- Người vận hành: thỏa thuận với khách, rồi gia hạn hoặc ghi nhận báo trả phòng. Nhân viên gia hạn cùng giá và rút ngắn được; thêm giai đoạn giá (tăng, giảm giá) chỉ quản trị làm (Q-39).
- Cho thuê: sửa ngày kết thúc cùng dòng lịch, giữ các giai đoạn giá, tính tiền theo giá của từng tháng tiền thuê.
- Khách: đồng ý ngoài hệ thống (ký phụ lục nếu có).

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: hợp đồng còn 30 ngày là đến ngày kết thúc; hoặc người vận hành chủ động gia hạn, đổi giá bất cứ lúc nào.
- Xong: ngày kết thúc mới và giai đoạn giá mới đã lưu; việc "sắp hết hạn" biến mất. Hoặc khách không ở tiếp: chuyển sang [06](06-tra-phong-va-xu-ly-coc.md).

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Thông báo (việc định kỳ mỗi giờ) | Tìm trong bản sao các hợp đồng "có hiệu lực" có ngày kết thúc trong vòng 30 ngày: mở việc "hợp đồng sắp hết hạn". Hợp đồng đã qua ngày kết thúc mà vẫn "có hiệu lực": việc chuyển thành "đã hết hạn, chưa xử lý" | Thông báo: việc cần chú ý | Không (Cho thuê không phát sự kiện "sắp hết hạn"; Q-36) |
| 2 | Người vận hành | Hỏi khách: ở tiếp hay trả phòng | Không | Không |
| 3a | Người vận hành, Cho thuê | **Gia hạn:** nhập ngày kết thúc mới. Cho thuê sửa ngày kết thúc và dòng lịch chiếm chỗ trong cùng giao dịch; cơ sở dữ liệu từ chối nếu chồng một dòng lịch khác. Bản tính chưa phát hành của hợp đồng được tự tính lại (Q-30) | Cho thuê: hợp đồng (số phiên bản tăng), dòng lịch | "Hợp đồng được tạo, sửa"; "Khoản phải thu đã tính" với số lần tính mới nếu có bản tính chưa phát hành |
| 3b | Quản trị, Cho thuê | **Tăng giá:** thêm một giai đoạn giá thuê mới có ngày bắt đầu áp dụng, phải là ngày đầu của một tháng tiền thuê của hợp đồng (Q-20). Giai đoạn cũ giữ nguyên | Cho thuê: giai đoạn giá mới, hợp đồng (số phiên bản tăng) | "Hợp đồng được tạo, sửa"; "Khoản phải thu đã tính" với số lần tính mới nếu có bản tính chưa phát hành |
| 3c | Người vận hành (tùy chọn) | **Cọc bổ sung:** tăng giá không tự thu thêm cọc. Muốn cọc theo giá mới thì nhập một khoản phát sinh loại "cọc bổ sung" vào kỳ đang mở (Q-21) | Cho thuê: khoản phát sinh của kỳ | Theo [03](03-chu-ky-hang-thang.md) |
| 4 | Thông báo | Thấy ngày kết thúc mới xa hơn 30 ngày: đóng việc "sắp hết hạn" hoặc "đã hết hạn, chưa xử lý" | Việc cần chú ý | Không |
| 5 | Cho thuê | Từ bản tính đầu tiên thu tiền thuê của tháng thuộc giai đoạn giá mới, dòng tiền thuê lấy giá mới ([03](03-chu-ky-hang-thang.md)). Đó là hóa đơn nào thì tùy lịch đóng tiền của hợp đồng, xem bảng dưới | Không | "Khoản phải thu đã tính" loại kỳ |

Gia hạn và tăng giá là hai thao tác độc lập. Thường làm cùng lúc nhưng có thể chỉ làm một.

### Giá mới lên hóa đơn nào (bước 5)

Giá đi theo **tháng được tính tiền thuê**, không theo ngày phát hành. Ngày áp dụng giá mới luôn là ngày đầu của một tháng tiền thuê (Q-20), nên không tháng nào có hai giá. Ví dụ:

| Lịch đóng tiền của hợp đồng (7.2b) | Giá mới áp dụng từ | Hóa đơn đầu tiên mang giá mới | Hạn đóng |
|---|---|---|---|
| Trả trước, tháng dương lịch, hạn ngày 5 (bộ mặc định) | 01/01/2027 | Hóa đơn kỳ 12, phát hành 26/12, thu tiền thuê tháng 1 | 05/01 |
| Trả sau, tháng dương lịch, hạn ngày 5 | 01/01/2027 | Hóa đơn kỳ 1, phát hành 26/01, thu tiền thuê tháng 1 vừa ở. Hóa đơn kỳ 12 vẫn giá cũ vì thu tháng 12 | 05/02 |
| Trả trước, theo ngày bắt đầu (ngày 16), phát hành ngày 7 | 16/01/2027 (không chọn được 01/01, vì ngày 1 nằm giữa tháng tiền thuê 16/12–15/01) | Hóa đơn kỳ 12, phát hành 07/01, thu tiền thuê 16/01–15/02 | 16/01 |

Màn gia hạn phải nói đúng hóa đơn nào bắt đầu giá mới theo lịch của chính hợp đồng đó, để người vận hành báo cho khách.

### Hợp đồng qua ngày kết thúc mà không gia hạn, không báo trả

Quy tắc này chủ dự án duyệt ngày 29/11 (Q-25):

- Hợp đồng giữ trạng thái "có hiệu lực". Hệ thống không tự gia hạn. Dòng lịch chiếm chỗ vẫn kết thúc ở ngày kết thúc.
- **Không tính tiền thuê sau ngày kết thúc.** Từ ngày sau ngày kết thúc, hợp đồng bị kỳ bỏ qua (không có hóa đơn kỳ); điện nước và phí tích lại theo con trỏ.
- Người vận hành phải gia hạn, hoặc báo trả với ngày ra thật. Khi đó các khoản tích lại được thu ở hóa đơn kế tiếp (sau gia hạn) hoặc ở quyết toán (sau báo trả).
- Việc cần chú ý chuyển từ "sắp hết hạn" sang "đã hết hạn, chưa xử lý" và ở lại cho đến khi xử lý.
- Ví dụ: P.102 kết thúc 31/12/2026. Nếu đến lúc chốt kỳ 12 (25/12) chưa gia hạn, hóa đơn kỳ 12 không có tiền thuê tháng 1, chỉ có điện nước kỳ 12 và phí tháng 12. Gia hạn trước khi phát hành thì bản nháp tự tính lại, có thêm tháng 1 (Q-30): tính lại giữ các khoảng ngày tiền thuê đã lưu và nối thêm các tháng mới thu được từ ngày sau ngày cuối cùng đã tính tiền thuê, có kỳ được gán không sau kỳ của bản tính (xem `12-sua-sai-va-ghi-dao.md`). Đã phát hành thì hóa đơn kỳ 12 không đổi, chỉ bị đánh dấu "cần tính lại", và hóa đơn kỳ 01 thu tháng 1 cùng tháng 2.

### Gia hạn, rút ngắn, ngày ra sau ngày kết thúc

Theo Q-26 (quyết định 29/11):

- Gia hạn lùi ngày kết thúc và dòng lịch trong một giao dịch, chịu ràng buộc chống chồng.
- Rút ngắn được, nhưng không sớm hơn hôm nay và không sớm hơn T (ngày cuối cùng đã tính tiền thuê); kết thúc sớm hơn nữa phải đi qua báo trả phòng.
- Khi báo trả, ngày ra được phép sau ngày kết thúc: hệ thống lùi dòng lịch đến ngày ra trong cùng giao dịch (chịu chống chồng) và quyết toán thu các ngày thêm theo giá của giai đoạn cuối.
- Hợp đồng không thời hạn không có cảnh báo hết hạn.

## Sơ đồ trạng thái

- Hợp đồng giữ trạng thái **có hiệu lực** suốt nghiệp vụ này, kể cả khi đã qua ngày kết thúc mà chưa xử lý. Gia hạn và tăng giá không tạo trạng thái mới, không tạo hợp đồng mới.
- Giá thuê theo giai đoạn (7.2): một chuỗi các giai đoạn, mỗi giai đoạn có ngày bắt đầu áp dụng; giá của một ngày là giá của giai đoạn gần nhất có ngày bắt đầu không sau ngày đó. Giai đoạn chỉ thêm, không sửa giai đoạn đã dùng để tính hóa đơn.
- Việc cần chú ý của hợp đồng có thời hạn: "sắp hết hạn" mở khi còn 30 ngày → chuyển thành "đã hết hạn, chưa xử lý" khi qua ngày kết thúc → đóng khi gia hạn, hoặc khi hợp đồng rời trạng thái "có hiệu lực".

## Quy tắc phải giữ

- Gia hạn là lùi ngày kết thúc của hợp đồng **và** dòng lịch tương ứng, vẫn chịu ràng buộc chống chồng (8.4) (không nhãn).
- Hợp đồng và dòng lịch ghi trong cùng một giao dịch (7.2) (không nhãn).
- Tăng giá là thêm một giai đoạn giá mới có ngày áp dụng, để không mất lịch sử (8.4, 7.2) (không nhãn).
- Ngày áp dụng giá mới phải là ngày đầu của một tháng tiền thuê của hợp đồng: ngày 1 với tháng dương lịch, ngày 16 với hợp đồng tính từ ngày 16. Không tháng nào có hai giá, nên không cần chia giá theo ngày (8.4; Q-20; chủ dự án duyệt 29/11).
- Chỉ quản trị thêm giai đoạn giá. Nhân viên gia hạn cùng giá và rút ngắn được (6.6, 8.4; Q-20, Q-39; chủ dự án duyệt 29/11).
- Ngày áp dụng trong quá khứ được phép, chỉ quản trị nhập; hệ thống liệt kê các bản tính bị ảnh hưởng, không tự tính lại bản tính đã phát hành (8.4; Q-20; chủ dự án duyệt 29/11).
- Thêm giai đoạn giá tăng số phiên bản hợp đồng và phát "Hợp đồng được tạo, sửa" như mọi lần sửa (Q-20; chủ dự án duyệt 29/11).
- Tăng giá không tự thu thêm cọc. Muốn thu thì thêm một khoản phát sinh loại "cọc bổ sung" vào hóa đơn kế tiếp; Tài chính ghi nó vào cọc đang giữ, không vào doanh thu (8.4, 7.3; Q-21; chủ dự án duyệt 29/11).
- Hợp đồng còn 30 ngày là hết hạn thì xuất hiện trong danh sách cần chú ý (8.4) (không nhãn).
- Cảnh báo hợp đồng sắp hết hạn do Thông báo tự tính từ ngày kết thúc trong bản sao hợp đồng, chạy lại không sinh trùng; Cho thuê không phát sự kiện "sắp hết hạn" (6.8, 6.5; Q-36; quyết định 29/11).
- Hợp đồng qua ngày kết thúc mà không gia hạn, không báo trả: không tự gia hạn, không tính tiền thuê sau ngày kết thúc, bị kỳ bỏ qua; việc cần chú ý "đã hết hạn, chưa xử lý" ở lại cho đến khi gia hạn hoặc báo trả, khi đó các khoản tích lại được thu bù (8.4; Q-25; chủ dự án duyệt 29/11).
- Rút ngắn ngày kết thúc không sớm hơn hôm nay và không sớm hơn T; ngày ra khi báo trả được phép sau ngày kết thúc, dòng lịch lùi theo trong cùng giao dịch (8.4; Q-26; quyết định 29/11).
- Sự kiện "được tạo, sửa" mang toàn bộ trạng thái hiện tại và số phiên bản; bên nhận bỏ qua bản cũ hơn (6.5) (không nhãn).
- Tiền thuê trên hóa đơn lấy từ giá thuê theo giai đoạn, không lấy từ giá niêm yết của phòng (7.3) (không nhãn).
- Hợp đồng không có ngày kết thúc (không thời hạn) không bao giờ "sắp hết hạn" (suy ra từ 7.2 và 8.4; Q-26).
- Giá của một tháng tiền thuê là giá của giai đoạn đang áp dụng cho tháng đó, dù hợp đồng trả trước hay trả sau, kiểu ngày cố định hay theo ngày bắt đầu. Trả trước thì giá mới lên hóa đơn phát hành trước ngày áp dụng; trả sau thì lên hóa đơn thu tháng đầu tiên của giá mới, tức muộn hơn một hóa đơn. Không tháng nào bị tính hai giá hoặc tính nhầm giá vì lịch đóng tiền (7.2b, 8.4; Q-20).
- Gia hạn và tăng giá không đổi lịch đóng tiền của hợp đồng; muốn đổi thì quản trị sửa riêng, có hiệu lực cho các bản tính chưa tạo (7.2b; Q-08; quyết định 29/11).
- Khi gia hạn hoặc thêm giai đoạn giá, Cho thuê tự tính lại mọi bản tính chưa phát hành của hợp đồng trong cùng giao dịch (8.2; Q-30; quyết định 29/11).
- Hợp đồng có danh sách tệp đính kèm (hợp đồng đã ký, phụ lục, khác), mỗi tệp có ngày và người tải; phụ lục gia hạn đính vào đây (Q-49; quyết định 29/11).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng được tạo, sửa (kèm ngày kết thúc, tên, điện thoại, email khách) | Cho thuê | Thông báo, Bảo trì, Tài sản | Cập nhật bản sao (ngày kết thúc mới); Thông báo tự tính việc "sắp hết hạn" và "đã hết hạn, chưa xử lý" từ ngày kết thúc, và đóng việc khi ngày kết thúc mới xa hơn 30 ngày |
| Khoản phải thu đã tính, loại kỳ | Cho thuê | Tài chính | Hóa đơn kỳ mang giá mới; Tài chính không biết có tăng giá. Dòng "cọc bổ sung" (nếu có) được ghi vào cọc đang giữ |

Tài chính không nghe gì riêng cho gia hạn và tăng giá.

## Ngoại lệ và sửa sai

- **Gia hạn đụng một hợp đồng khác đã kích hoạt trên phòng đó:** bị từ chối với lỗi chồng lịch. Phải xử lý hợp đồng kia trước.
- **Gia hạn đụng một hợp đồng nháp:** nháp không có dòng lịch nên không chặn; khi kích hoạt bản nháp sẽ bị từ chối.
- **Nhập nhầm ngày kết thúc mới:** sửa lại ngày; mỗi lần sửa là một phiên bản mới của hợp đồng. Rút ngắn được, nhưng không sớm hơn hôm nay và không sớm hơn T; kết thúc sớm hơn nữa phải đi qua báo trả phòng (Q-26).
- **Nhập nhầm giá hoặc ngày áp dụng:** nếu giai đoạn chưa được dùng để tính hóa đơn nào thì sửa hoặc xóa được; nếu đã dùng thì thêm giai đoạn đúng và tính lại các bản tính bị ảnh hưởng ([12](12-sua-sai-va-ghi-dao.md)). Bản thiết kế không nói rõ; đây là hệ quả của "không làm mất lịch sử".
- **Ngày áp dụng không phải ngày đầu của một tháng tiền thuê:** bị từ chối (Q-20).
- **Tăng giá sau khi hóa đơn đã thu tiền thuê của tháng đó (ngày áp dụng trong quá khứ):** bản tính chưa phát hành tự tính lại; hóa đơn đã phát hành không tự đổi. Hệ thống liệt kê các bản tính bị ảnh hưởng; muốn thu thêm thì quản trị tính lại từng cái (Q-20, Q-30).
- **Hết hạn mà không gia hạn, không báo trả phòng:** xem mục "Hợp đồng qua ngày kết thúc mà không gia hạn, không báo trả" (Q-25). Lưu ý: dòng lịch đã hết nên phòng hiện "trống" trên lịch trong khi khách vẫn ở; việc "đã hết hạn, chưa xử lý" là thứ nhắc người vận hành, và gia hạn muộn vẫn chịu ràng buộc chống chồng nếu phòng đã có hợp đồng khác.
- **Khách đã báo trả rồi đổi ý ở lại:** hủy báo trả phòng khi quyết toán chưa chốt, rồi gia hạn như thường ([06](06-tra-phong-va-xu-ly-coc.md); Q-27).

## Ví dụ trong dữ liệu mẫu

- P.102, Vũ Đức Long, hợp đồng 01/01/2026–31/12/2026: tại 04/12 còn 27 ngày, chưa gia hạn, nằm trong việc cần chú ý. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 4 và mục 11.
- Gia hạn đang soạn: kết thúc mới 31/12/2027; giá từ 01/01/2027 là 5.800.000 ₫ (tăng 300.000 ₫, 5,5%). Giá mới xuất hiện từ hóa đơn kỳ 12 (phát hành 26/12), vì hợp đồng dùng bộ mặc định (trả trước) và hóa đơn đó thu tiền thuê tháng 1/2027 (mục 4). Muốn cọc P.102 theo giá mới: thêm khoản "cọc bổ sung" 300.000 ₫ vào hóa đơn kỳ 12 (Q-21).

## Kiểm thử cần có

- Gia hạn khi phòng trống phía sau: thành công; dòng lịch và hợp đồng cùng ngày kết thúc mới.
- Gia hạn chồng hợp đồng kế tiếp: từ chối; ngày kết thúc và dòng lịch đều không đổi (cùng giao dịch).
- Gia hạn đến đúng ngày trước ngày bắt đầu của hợp đồng kế tiếp: thành công.
- Gia hạn hợp đồng có ngày kết thúc thành không thời hạn, khi phía sau có hợp đồng khác: từ chối.
- Rút ngắn: về trước hôm nay bị từ chối; về trước T bị từ chối; đến đúng T hoặc hôm nay thì được.
- Hai giai đoạn giá cùng ngày áp dụng: từ chối.
- Ngày áp dụng giá: hợp đồng tháng dương lịch nhận ngày 1, từ chối ngày 15; hợp đồng tính từ ngày 16 nhận ngày 16, từ chối ngày 1; hợp đồng bắt đầu ngày 31 nhận đúng các ngày đầu tháng tiền thuê của nó (31/01, 28/02, 31/03...).
- Giai đoạn giá có ngày áp dụng trong quá khứ, trước một kỳ đã chốt: quản trị nhập được; hệ thống trả về danh sách bản tính bị ảnh hưởng; bản tính chưa phát hành được tính lại, bản tính đã phát hành không đổi.
- Chốt kỳ sau khi thêm giai đoạn giá: tháng thuộc giai đoạn mới lấy giá mới, tháng trước lấy giá cũ.
- Giá mới từ 01/01, hợp đồng trả trước: hóa đơn kỳ 12 mang giá mới. Cùng giá đó, hợp đồng trả sau: hóa đơn kỳ 12 (thu tháng 12) vẫn giá cũ, hóa đơn kỳ 1 mang giá mới.
- Giá mới từ 16/01, hợp đồng theo ngày bắt đầu (ngày 16): tháng tiền thuê 16/12–15/01 trọn giá cũ; tháng 16/01–15/02 trọn giá mới.
- Thêm giai đoạn giá: số phiên bản hợp đồng tăng một, có đúng một sự kiện "Hợp đồng được tạo, sửa". Nhân viên thêm giai đoạn giá: 403; nhân viên gia hạn cùng giá: được.
- Tăng giá không sinh dòng cọc nào. Nhập khoản "cọc bổ sung" 300.000 ₫: hóa đơn kỳ có dòng loại cọc bổ sung; khi thu, số đó vào "cọc đang giữ", không vào doanh thu.
- Cảnh báo sắp hết hạn (ở Thông báo): còn 31 ngày chưa báo; còn 30 ngày báo; chạy việc định kỳ nhiều lần chỉ một việc; máy tắt hai ngày rồi bật lại vẫn báo.
- Qua ngày kết thúc mà chưa xử lý: việc đổi thành "đã hết hạn, chưa xử lý"; hợp đồng vẫn "có hiệu lực"; kỳ kế tiếp không có bản tính cho hợp đồng; không có dòng tiền thuê nào sau ngày kết thúc. Ca P.102: chốt kỳ 12 khi chưa gia hạn thì hóa đơn kỳ 12 không có tiền thuê tháng 1; gia hạn trước khi phát hành thì bản nháp được tính lại, có tháng 1.
- Gia hạn sau khi đã quá hạn hai kỳ: hóa đơn kế tiếp thu bù các tháng tiền thuê (mỗi tháng một dòng), điện nước từng kỳ (mỗi kỳ một nhóm dòng) và phí từng tháng. Báo trả thay vì gia hạn: các khoản đó vào quyết toán.
- Báo trả với ngày ra sau ngày kết thúc: dòng lịch lùi đến ngày ra; nếu chồng hợp đồng kế tiếp thì bị từ chối.
- Gia hạn xong: việc "sắp hết hạn" biến mất. Một năm sau lại còn 30 ngày: việc xuất hiện lại.
- Hợp đồng không thời hạn: không bao giờ có việc "sắp hết hạn".
- Sự kiện "hợp đồng được sửa" đến sai thứ tự (phiên bản 5 trước phiên bản 4): bản sao giữ phiên bản 5.
- Đính kèm phụ lục gia hạn: tệp mang loại "phụ lục", ngày và người tải; tệp hợp đồng đã ký trước đó vẫn còn.

## Màn hình liên quan

- [Chi tiết hợp đồng, gia hạn và tăng giá](../man-hinh/16-contractdetail.md)
- [Danh sách hợp đồng](../man-hinh/15-contracts.md), [Lịch phòng](../man-hinh/06-timeline.md)
- [Tổng quan](../man-hinh/01-main.md) (việc "hợp đồng sắp hết hạn")
- [Trạng thái lỗi và trống](../man-hinh/30-states.md) (lỗi chồng lịch)

## Điểm còn mở

Cả chín điểm của tệp này đã có lời đáp trong [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md). Số thứ tự giữ nguyên để các tham chiếu dạng `05#2` không lệch.

1. **Đã chốt (Q-39; chủ dự án duyệt 29/11):** nhân viên gia hạn (cùng giá) và rút ngắn được; thêm giai đoạn giá, tức tăng hoặc giảm giá thuê của hợp đồng, chỉ quản trị.
2. **Đã chốt (Q-25; chủ dự án duyệt 29/11):** hợp đồng qua ngày kết thúc mà không gia hạn, không báo trả thì giữ "có hiệu lực", không tự gia hạn, và **không tính tiền thuê sau ngày kết thúc**: hợp đồng bị kỳ bỏ qua cho đến khi gia hạn hoặc báo trả, khi đó các khoản tích lại được thu bù. Việc cần chú ý chuyển thành "đã hết hạn, chưa xử lý". Điều này trái đề xuất cũ của tệp ("chu kỳ hàng tháng vẫn tính tiền").
3. **Đã chốt (Q-20; chủ dự án duyệt 29/11):** không có giai đoạn giá bắt đầu giữa tháng tiền thuê. Ngày áp dụng giá mới phải là ngày đầu của một tháng tiền thuê của hợp đồng: ngày 1 với tháng dương lịch, ngày 16 với hợp đồng tính từ ngày 16.
4. **Đã chốt (Q-20; chủ dự án duyệt 29/11):** thêm giai đoạn giá có tăng số phiên bản hợp đồng và phát "Hợp đồng được tạo, sửa", như mọi lần sửa.
5. **Đã chốt (Q-26; quyết định 29/11):** rút ngắn ngày kết thúc được, không sớm hơn hôm nay và không sớm hơn T; kết thúc sớm hơn nữa đi qua báo trả phòng. Ngày ra được phép sau ngày kết thúc.
6. **Đã chốt (Q-20; chủ dự án duyệt 29/11):** giai đoạn giá có ngày áp dụng trong quá khứ được phép, chỉ quản trị nhập; hệ thống liệt kê các bản tính bị ảnh hưởng, không tự tính lại bản tính đã phát hành.
7. **Đã chốt (Q-21; chủ dự án duyệt 29/11):** tăng giá không tự thu thêm cọc. Muốn thu thì thêm một khoản phát sinh loại "cọc bổ sung" vào hóa đơn kỳ kế tiếp; Tài chính ghi vào cọc đang giữ. Cách này thay đề xuất cũ "một hóa đơn một dòng riêng".
8. **Đã chốt (Q-49; quyết định 29/11):** hợp đồng có danh sách tệp đính kèm (loại: hợp đồng đã ký, phụ lục, khác; ngày; người tải), nên gia hạn đính kèm được phụ lục đã ký.
9. **Đã chốt (Q-26, Q-27; quyết định 29/11):** gia hạn một hợp đồng "đã báo kết thúc": hủy báo trả phòng trước (được khi quyết toán chưa chốt), hợp đồng về "có hiệu lực", rồi gia hạn như thường. Xem [06](06-tra-phong-va-xu-ly-coc.md) điểm 4.
