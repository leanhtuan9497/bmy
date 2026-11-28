# 5. Gia hạn và tăng giá

Nguồn: bản thiết kế mục 8.4, 7.2, 7.2b, 6.5, 6.8 · Dịch vụ: Cho thuê (chính), Thông báo; Tài sản và Bảo trì cập nhật bản sao · Màn hình: Chi tiết hợp đồng, Danh sách hợp đồng, Lịch phòng

## Mục đích

Kéo dài một hợp đồng sắp hết và đổi giá thuê mà không mất lịch sử: hợp đồng cũ vẫn là hợp đồng đó, giá cũ vẫn tra lại được, và phòng vẫn không bị chồng lịch.

## Ai tham gia

- Cho thuê (việc định kỳ): phát hiện hợp đồng còn 30 ngày là hết.
- Thông báo: giữ việc "hợp đồng sắp hết hạn".
- Người vận hành: thỏa thuận với khách, rồi gia hạn, tăng giá, hoặc ghi nhận báo trả phòng.
- Khách: đồng ý ngoài hệ thống (ký phụ lục nếu có).

## Khi nào bắt đầu, khi nào xong

- Bắt đầu: hợp đồng còn 30 ngày là đến ngày kết thúc; hoặc người vận hành chủ động gia hạn, đổi giá bất cứ lúc nào.
- Xong: ngày kết thúc mới và giai đoạn giá mới đã lưu; việc "sắp hết hạn" biến mất. Hoặc khách không ở tiếp: chuyển sang [06](06-tra-phong-va-xu-ly-coc.md).

## Các bước

| # | Ai làm | Làm gì | Dữ liệu thay đổi | Sự kiện phát ra |
|---|---|---|---|---|
| 1 | Cho thuê (việc định kỳ mỗi giờ) | Tìm hợp đồng có ngày kết thúc trong vòng 30 ngày và chưa được báo | Đánh dấu đã báo | "Hợp đồng sắp hết hạn" |
| 2 | Thông báo | Tạo việc "hợp đồng sắp hết hạn" | Việc cần chú ý | Không |
| 3 | Người vận hành | Hỏi khách: ở tiếp hay trả phòng | Không | Không |
| 4a | Người vận hành, Cho thuê | **Gia hạn:** nhập ngày kết thúc mới. Cho thuê sửa ngày kết thúc và dòng lịch chiếm chỗ trong cùng giao dịch; cơ sở dữ liệu từ chối nếu chồng một dòng lịch khác | Cho thuê: hợp đồng (số phiên bản tăng), dòng lịch | "Hợp đồng được tạo, sửa" |
| 4b | Người vận hành, Cho thuê | **Tăng giá:** thêm một giai đoạn giá thuê mới có ngày bắt đầu áp dụng. Giai đoạn cũ giữ nguyên | Cho thuê: giai đoạn giá mới | "Hợp đồng được tạo, sửa" (xem điểm còn mở 4) |
| 5 | Thông báo | Thấy ngày kết thúc mới xa hơn 30 ngày: đóng việc "sắp hết hạn" | Việc cần chú ý | Không |
| 6 | Cho thuê | Từ hóa đơn đầu tiên thu tiền thuê của tháng thuộc giai đoạn giá mới, dòng tiền thuê lấy giá mới ([03](03-chu-ky-hang-thang.md)). Đó là hóa đơn nào thì tùy lịch đóng tiền của hợp đồng, xem bảng dưới | Không | "Khoản phải thu của kỳ đã chốt" |

Gia hạn và tăng giá là hai thao tác độc lập. Thường làm cùng lúc nhưng có thể chỉ làm một.

### Giá mới lên hóa đơn nào (bước 6)

Giá đi theo **tháng được tính tiền thuê**, không theo ngày phát hành. Ví dụ giá mới áp dụng từ 01/01/2027:

| Lịch đóng tiền của hợp đồng (7.2b) | Hóa đơn đầu tiên mang giá mới | Hạn đóng |
|---|---|---|
| Trả trước, tháng dương lịch, hạn ngày 5 (bộ mặc định) | Hóa đơn kỳ 12, phát hành 26/12, thu tiền thuê tháng 1 | 05/01 |
| Trả sau, tháng dương lịch, hạn ngày 5 | Hóa đơn kỳ 1, phát hành cuối tháng 1, thu tiền thuê tháng 1 vừa ở. Hóa đơn kỳ 12 vẫn giá cũ vì thu tháng 12 | 05/02 |
| Trả trước, đóng theo ngày bắt đầu (ngày 16), tháng tính từ ngày bắt đầu | Tùy cách xử lý tháng tiền thuê vắt qua ngày đổi giá (16/12–15/01), xem điểm còn mở 3 | 16/12 hoặc 16/01 |

Màn gia hạn phải nói đúng hóa đơn nào bắt đầu giá mới theo lịch của chính hợp đồng đó, để người vận hành báo cho khách.

## Sơ đồ trạng thái

- Hợp đồng giữ trạng thái **có hiệu lực** suốt nghiệp vụ này. Gia hạn và tăng giá không tạo trạng thái mới, không tạo hợp đồng mới.
- Giá thuê theo giai đoạn (7.2): một chuỗi các giai đoạn, mỗi giai đoạn có ngày bắt đầu áp dụng; giá của một ngày là giá của giai đoạn gần nhất có ngày bắt đầu không sau ngày đó. Giai đoạn chỉ thêm, không sửa giai đoạn đã dùng để tính hóa đơn.
- Việc "hợp đồng sắp hết hạn": mở khi còn 30 ngày → đóng khi gia hạn, hoặc khi hợp đồng rời trạng thái "có hiệu lực".

## Quy tắc phải giữ

- Gia hạn là lùi ngày kết thúc của hợp đồng **và** dòng lịch tương ứng, vẫn chịu ràng buộc chống chồng (8.4) (không nhãn).
- Hợp đồng và dòng lịch ghi trong cùng một giao dịch (7.2) (không nhãn).
- Tăng giá là thêm một giai đoạn giá mới có ngày áp dụng, để không mất lịch sử (8.4, 7.2) (không nhãn).
- Hợp đồng còn 30 ngày là hết hạn thì xuất hiện trong danh sách cần chú ý (8.4) (không nhãn).
- Việc định kỳ cảnh báo hợp đồng sắp hết chạy ở Cho thuê, mỗi giờ, chạy lại không sinh trùng (6.8) (đề xuất).
- Sự kiện "được tạo, sửa" mang toàn bộ trạng thái hiện tại và số phiên bản; bên nhận bỏ qua bản cũ hơn (6.5) (không nhãn).
- Tiền thuê trên hóa đơn lấy từ giá thuê theo giai đoạn, không lấy từ giá niêm yết của phòng (7.3) (không nhãn).
- Hợp đồng không có ngày kết thúc (không thời hạn) không bao giờ "sắp hết hạn" (suy ra từ 7.2 và 8.4).
- Giá của một tháng tiền thuê là giá của giai đoạn đang áp dụng cho tháng đó, dù hợp đồng trả trước hay trả sau, hạn đóng cố định hay theo ngày bắt đầu hợp đồng. Trả trước thì giá mới lên hóa đơn phát hành trước ngày áp dụng; trả sau thì lên hóa đơn thu tháng đầu tiên của giá mới, tức muộn hơn một hóa đơn. Không tháng nào bị tính hai giá hoặc tính nhầm giá vì lịch đóng tiền (7.2b, 8.4; cài đặt đã chốt, cách tổ chức là đề xuất).
- Gia hạn và tăng giá không đổi lịch đóng tiền của hợp đồng; muốn đổi thì sửa riêng, có hiệu lực từ hóa đơn chưa phát hành kế tiếp (7.2b) (đề xuất).

## Sự kiện giữa các dịch vụ

| Sự kiện | Dịch vụ phát | Dịch vụ nghe | Nghe để làm gì |
|---|---|---|---|
| Hợp đồng sắp hết hạn | Cho thuê | Thông báo | Tạo việc cần chú ý |
| Hợp đồng được tạo, sửa (kèm tên, điện thoại, email khách) | Cho thuê | Thông báo, Bảo trì, Tài sản | Cập nhật bản sao (ngày kết thúc mới); Thông báo đóng việc "sắp hết hạn" |
| Khoản phải thu của kỳ đã chốt | Cho thuê | Tài chính | Hóa đơn kỳ mang giá mới; Tài chính không biết có tăng giá |

Tài chính không nghe gì riêng cho gia hạn và tăng giá.

## Ngoại lệ và sửa sai

- **Gia hạn đụng một hợp đồng khác đã kích hoạt trên phòng đó:** bị từ chối với lỗi chồng lịch. Phải xử lý hợp đồng kia trước.
- **Gia hạn đụng một hợp đồng nháp:** nháp không có dòng lịch nên không chặn; khi kích hoạt bản nháp sẽ bị từ chối.
- **Nhập nhầm ngày kết thúc mới:** sửa lại ngày; mỗi lần sửa là một phiên bản mới của hợp đồng. Rút ngắn về trước hôm nay: xem điểm còn mở 5.
- **Nhập nhầm giá hoặc ngày áp dụng:** nếu giai đoạn chưa được dùng để tính hóa đơn nào thì sửa hoặc xóa được; nếu đã dùng thì thêm giai đoạn đúng và tính lại các kỳ bị ảnh hưởng ([12](12-sua-sai-va-ghi-dao.md)). Bản thiết kế không nói rõ; đây là hệ quả của "không làm mất lịch sử".
- **Tăng giá sau khi hóa đơn đã thu tiền thuê của tháng đó:** hóa đơn đã phát hành không tự đổi. Muốn thu thêm phải tính lại kỳ đó.
- **Hết hạn mà không gia hạn, không báo trả phòng:** xem điểm còn mở 2.

## Ví dụ trong dữ liệu mẫu

- P.102, Vũ Đức Long, hợp đồng 01/01/2026–31/12/2026: tại 04/12 còn 27 ngày, chưa gia hạn, nằm trong việc cần chú ý. Xem [dữ liệu mẫu](../man-hinh/du-lieu-mau.md) mục 4 và mục 11.
- Gia hạn đang soạn: kết thúc mới 31/12/2027; giá từ 01/01/2027 là 5.800.000 ₫ (tăng 300.000 ₫, 5,5%). Giá mới xuất hiện từ hóa đơn kỳ 12 (phát hành 26/12), vì hợp đồng dùng bộ mặc định (trả trước) và hóa đơn đó thu tiền thuê tháng 1/2027 (mục 4).

## Kiểm thử cần có

- Gia hạn khi phòng trống phía sau: thành công; dòng lịch và hợp đồng cùng ngày kết thúc mới.
- Gia hạn chồng hợp đồng kế tiếp: từ chối; ngày kết thúc và dòng lịch đều không đổi (cùng giao dịch).
- Gia hạn đến đúng ngày trước ngày bắt đầu của hợp đồng kế tiếp: thành công.
- Gia hạn hợp đồng có ngày kết thúc thành không thời hạn, khi phía sau có hợp đồng khác: từ chối.
- Hai giai đoạn giá cùng ngày áp dụng: từ chối.
- Giai đoạn giá có ngày áp dụng trong quá khứ, trước một kỳ đã chốt: theo quyết định ở điểm còn mở 6.
- Chốt kỳ sau khi thêm giai đoạn giá: tháng thuộc giai đoạn mới lấy giá mới, tháng trước lấy giá cũ.
- Giá mới từ 01/01, hợp đồng trả trước: hóa đơn kỳ 12 mang giá mới. Cùng giá đó, hợp đồng trả sau: hóa đơn kỳ 12 (thu tháng 12) vẫn giá cũ, hóa đơn kỳ 1 mang giá mới.
- Giá mới từ 01/01, hợp đồng đóng theo ngày bắt đầu (ngày 16), tháng tính từ ngày bắt đầu: tháng tiền thuê 16/12–15/01 tính theo quyết định ở điểm còn mở 3; tháng 16/01–15/02 trọn giá mới.
- Giai đoạn giá bắt đầu giữa tháng: theo quyết định ở điểm còn mở 3.
- Cảnh báo sắp hết hạn: còn 31 ngày chưa báo; còn 30 ngày báo; chạy việc định kỳ nhiều lần chỉ một sự kiện; máy tắt hai ngày rồi bật lại vẫn báo.
- Gia hạn xong: việc "sắp hết hạn" biến mất. Một năm sau lại còn 30 ngày: việc xuất hiện lại.
- Hợp đồng không thời hạn: không bao giờ có việc "sắp hết hạn".
- Sự kiện "hợp đồng được sửa" đến sai thứ tự (phiên bản 5 trước phiên bản 4): bản sao giữ phiên bản 5.

## Màn hình liên quan

- [Chi tiết hợp đồng, gia hạn và tăng giá](../man-hinh/16-contractdetail.md)
- [Danh sách hợp đồng](../man-hinh/15-contracts.md), [Lịch phòng](../man-hinh/06-timeline.md)
- [Tổng quan](../man-hinh/01-main.md) (việc "hợp đồng sắp hết hạn")
- [Trạng thái lỗi và trống](../man-hinh/30-states.md) (lỗi chồng lịch)

## Điểm còn mở

1. Ai được gia hạn và tăng giá? 6.6 xếp "giá niêm yết" vào cấu hình (chỉ quản trị) nhưng không nói về giá thuê của hợp đồng. (đề xuất) Nhân viên gia hạn được; đổi giá thuê của hợp đồng chỉ quản trị.
2. Hợp đồng qua ngày kết thúc mà không gia hạn và không báo trả phòng. Dòng lịch đã hết nên phòng "trống" trên lịch trong khi khách vẫn ở, và phòng có thể bị cho thuê chồng. (đề xuất) Việc "sắp hết hạn" đổi thành "đã hết hạn, chưa xử lý" và ở lại danh sách; chu kỳ hàng tháng vẫn tính tiền cho hợp đồng còn "có hiệu lực"; không tự gia hạn.
3. Giai đoạn giá bắt đầu giữa tháng. (đề xuất) Tính tiền thuê tháng đó theo ngày cho từng giá, làm tròn từng phần; hoặc chỉ cho ngày áp dụng là ngày 1. Cách thứ hai đơn giản và đủ dùng với hợp đồng theo tháng dương lịch. Với hợp đồng có tháng tiền thuê tính từ ngày bắt đầu (7.2b), ngày 1 lại rơi giữa tháng tiền thuê. (đề xuất) Ngày áp dụng giá mới phải là ngày đầu của một tháng tiền thuê của hợp đồng đó: ngày 1 với tháng dương lịch, ngày 16 với hợp đồng bắt đầu ngày 16.
4. Thêm giai đoạn giá có làm tăng số phiên bản và phát "Hợp đồng được tạo, sửa" không? Bên nghe không dùng giá thuê. (đề xuất) Có phát, để mọi thay đổi của hợp đồng đi một đường.
5. Rút ngắn ngày kết thúc. 8.4 chỉ nói "lùi". (đề xuất) Cho rút ngắn đến không sớm hơn hôm nay; kết thúc sớm đi qua báo trả phòng.
6. Giai đoạn giá có ngày áp dụng trong quá khứ. (đề xuất) Chỉ quản trị nhập được, và hệ thống liệt kê các kỳ cần tính lại; không tự tính lại.
7. Tăng giá có kéo theo thu thêm cọc để cọc vẫn bằng một tháng thuê không? Bản thiết kế chỉ nói cọc bằng một tháng thuê lúc đầu (7.2). (đề xuất) Không tự động; nếu thu thêm, ghi một biến động cọc "nhận" qua một hóa đơn một dòng.
8. Gia hạn có cần tệp phụ lục ký không? 7.2 chỉ có một "tệp hợp đồng đã ký". (đề xuất) Cho đính kèm nhiều tệp vào hợp đồng, có ngày và loại.
9. Gia hạn một hợp đồng "đã báo kết thúc" (khách đổi ý ở lại): xem [06](06-tra-phong-va-xu-ly-coc.md) điểm còn mở về hủy báo trả phòng.
