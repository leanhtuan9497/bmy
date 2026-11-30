# 12. Biên bản trả phòng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Handover.dc.html` |
| Thiết bị | Máy tính (bản làm tại phòng: màn 31, `HandoverMobile`) |
| Ai dùng | Quản trị, nhân viên; khách thuê ký trên màn hình của người vận hành |
| Dịch vụ cấp dữ liệu | Cho thuê (biên bản bàn giao, chỉ số đồng hồ) |
| Nghiệp vụ liên quan | [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 30/11/2026 09:50, ngày khách P.201 ra, chưa ký (`du-lieu-mau.md`, mục 7) |

## Mục đích

Vào ngày khách ra, người vận hành đối chiếu từng hạng mục với biên bản nhận phòng, đọc chỉ số cuối và ghi số tiền khấu trừ cho những chỗ hư hỏng do khách. Tình trạng và ảnh lúc nhận đặt cạnh lúc trả, để việc trừ cọc có bằng chứng và khách thấy ngay tại chỗ trước khi ký.

## Mở từ đâu, đi tới đâu

- Mở từ: việc "lập biên bản trả phòng" vào ngày ra (Tổng quan); liên kết "Lập biên bản" ở Chi tiết hợp đồng; liên kết biên bản ở Quyết toán trả phòng.
- Đi tới: Quyết toán trả phòng (`Settlement`, nút "Sang quyết toán"); Biên bản bàn giao trên điện thoại (`HandoverMobile`, "Mở trên điện thoại").

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng, khách, ngày nhận phòng, ngày trả phòng, trạng thái biên bản | Cho thuê: hợp đồng, biên bản loại "trả phòng" | Nhãn "Chờ khách ký" |
| Bảng so sánh, gom theo khu vực: khu vực, hạng mục | Cho thuê: biên bản nhận phòng của cùng hợp đồng | Cùng cấu trúc khu vực với biên bản nhận phòng |
| Lúc nhận: ảnh và tình trạng | Cho thuê: biên bản nhận phòng (đã khóa) | Chỉ đọc |
| Lúc trả: ảnh và tình trạng | Cho thuê: biên bản trả phòng | Khung ảnh trên màn phác là chỗ giữ chỗ |
| Đánh giá | Người vận hành chọn | "Bình thường", "Hao mòn tự nhiên", "Hư hỏng do khách" |
| Khấu trừ từng hạng mục | Người vận hành nhập | Chỉ có khi đánh giá là hư hỏng do khách |
| Chỉ số cuối: chỉ số lần đọc trước, chỉ số cuối, lượng dùng; giờ chụp ảnh đồng hồ | Cho thuê: lần đọc đồng hồ | Lượng dùng tính từ lần đọc gần nhất, kể cả lần đọc của kỳ chưa lên hóa đơn (Q-16) |
| Ô chữ ký của khách | Cho thuê: biên bản | |
| Tổng khấu trừ | Cộng cột khấu trừ | Thành các khoản bồi thường ở quyết toán |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Ghi tình trạng lúc trả, thêm ảnh | Biên bản chưa ký | Lưu vào biên bản, ảnh kèm ngày giờ chụp | ADMIN, STAFF |
| Chọn đánh giá, nhập khấu trừ | Biên bản chưa ký | Lưu; cộng lại tổng khấu trừ | ADMIN, STAFF |
| Nhập chỉ số cuối | Biên bản chưa ký | Ghi lần đọc đồng hồ ngày ra | ADMIN, STAFF |
| Mở trên điện thoại | Luôn được | Mở cùng biên bản ở màn điện thoại | ADMIN, STAFF |
| Ký và khóa biên bản | Khách đã ký vào ô; đủ chỉ số cuối | Lưu chữ ký và thời điểm ký; khóa biên bản | ADMIN, STAFF |
| Sang quyết toán | Biên bản đã ký (đề xuất) | Mở Quyết toán trả phòng với các khoản bồi thường lấy từ biên bản | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Ngày ra: lập biên bản trả phòng, so với biên bản nhận phòng, đọc chỉ số cuối (mục 8.5, bước 2).
- So sánh nhận và trả cạnh nhau; ảnh có dấu thời gian; khách ký trên màn hình; khóa sau khi ký (mục 11b, mục 6).
- Hao mòn tự nhiên không bị trừ cọc; chỉ hư hỏng do khách mới có số khấu trừ (quy ước của màn phác; đề xuất).
- Chỉ số cuối không được nhỏ hơn chỉ số lần đọc trước, trừ khi ghi rõ thay đồng hồ (mục 7.2).
- Điện nước của quyết toán tính đúng lượng dùng thực tế đến ngày ra; ngưỡng bậc thang không chia theo ngày (mục 8.2, 8.5).
- Mốc của "Chỉ số cuối" là lần đọc gần nhất của phòng, không phải lần đọc cuối cùng đã lên hóa đơn: đoạn từ lần đọc đó đến ngày ra là một nhóm dòng riêng ở quyết toán, còn kỳ đã đọc mà chưa lên hóa đơn là nhóm khác (quyết định Q-16, chủ dự án duyệt 29/11/2026; xem màn 13).
- Các khoản bồi thường ở quyết toán là nhập tay (mục 8.5, bước 3); màn phác điền sẵn chúng từ cột khấu trừ của biên bản (đề xuất).
- Biên bản là của Cho thuê; số tiền chỉ thành công nợ khi quyết toán được chốt và Tài chính tạo hóa đơn cuối (mục 8.5, bước 4 và 5).

## Những gì API biên bản đã quyết (kế hoạch 2d, việc 3; xem `docs/dich-vu/leasing-service.md`, "Biên bản bàn giao")

- Biên bản trả phòng chỉ lập khi hợp đồng đã báo trả phòng (`NOTICE_GIVEN`); mỗi hợp đồng một biên bản trả phòng chính. Hạng mục chép từ biên bản nhận phòng **đã khóa** của hợp đồng (khu vực, tên, số lượng, tình trạng), không có thì từ đồ đạc của phòng; sau đó người vận hành sửa tình trạng lúc trả.
- Bảng so sánh là `GET /v1/contracts/{id}/handovers/compare`: ghép hạng mục theo (khu vực, tên) không phân biệt hoa thường; mỗi dòng có tình trạng lúc nhận, lúc trả, `changed` và loại hạng mục chỉ có ở một bên. Chỉ có biên bản nhận phòng thì so sánh một phía; hợp đồng không có biên bản nhận phòng (hợp đồng cũ) thì cột "Lúc nhận" trống, chỉ có hạng mục chép từ phòng (khớp "Trạng thái lỗi và trống").
- Cột "Đánh giá" và "Khấu trừ" của màn phác **chưa có** trong API biên bản; nơi nhập bồi thường vẫn là điểm còn mở bên dưới.
- Khách ký: khóa bằng chữ ký đã tải lên (không cần ghi chú). Khách không chịu ký: khóa bằng ghi chú "khách không ký" (Q-48) thay cho chữ ký; đó là lối đi cho trường hợp ở mục Điểm còn mở. Sửa sai sau khi khóa bằng phụ lục.
- **Ảnh, chữ ký, chỉ số cuối (việc 4):**
  - Ảnh theo khu vực: `POST /v1/handovers/{id}/photos` với `area` (tên khu vực, 1 đến 100 ký tự, ví dụ "Phòng tắm"), tối đa 60 ảnh mỗi biên bản; `GET` biên bản gom ảnh theo khu vực, mỗi ảnh có `attachedAt` là thời điểm máy chủ nhận báo tải xong, dùng làm giờ chụp (Q-48). Khung ảnh lúc trả của màn phác lấy từ đây.
  - Chữ ký: `POST /v1/handovers/{id}/signature` (ảnh PNG, 1 MB); ký lại thì chữ ký mới thay chữ ký cũ. Có chữ ký thì khóa biên bản không cần ghi chú. Sau khi tải chữ ký lên, phiên bản biên bản đổi: màn đọc lại biên bản trước khi bấm khóa.
  - Chỉ số cuối: `PUT /v1/handovers/{id}/readings` ghi lần đọc trả phòng với ngày đọc là ngày lập biên bản, cho **mọi đồng hồ đang dùng** của phòng; khóa biên bản trả phòng mà thiếu đồng hồ nào thì 409 `HANDOVER_INCOMPLETE`, nêu đồng hồ thiếu (nhắc "chưa nhập chỉ số cuối của ..."). Chỉ số nhỏ hơn lần đọc gần nhất của hợp đồng thì 400 `READING_DECREASED`, trừ khi ghi thay đồng hồ (`replaced`, chỉ số cuối đồng hồ cũ, chỉ số đầu đồng hồ mới). Lượng dùng đoạn cuối do quyết toán tính, biên bản chỉ lưu chỉ số. Ảnh đồng hồ xin qua `POST /v1/meter-readings/{id}/photo` với `id` lần đọc trả về trong biên bản.
  - Biên bản đã khóa: không thêm, không xóa ảnh hay chữ ký, kể cả quản trị; bổ sung bằng phụ lục. Còn nháp thì quản trị và nhân viên xóa được.

## Trạng thái lỗi và trống

- Hợp đồng không có biên bản nhận phòng (ví dụ hợp đồng nhập từ trước khi có hệ thống): cột "Lúc nhận" ghi "không có biên bản nhận phòng"; người vận hành vẫn ghi tình trạng lúc trả (đề xuất).
- Hạng mục không có ảnh lúc nhận hoặc lúc trả: khung ảnh ghi "chưa có ảnh".
- Chỉ số cuối nhỏ hơn lần đọc trước, số khấu trừ âm hoặc không phải số: báo dưới ô nhập; không cho ký.
- Chọn "Hư hỏng do khách" mà chưa nhập khấu trừ: nhắc trước khi ký (đề xuất).
- Biên bản đã ký: chỉ đọc; nhãn đổi thành "Đã ký ngày ..." (đề xuất).
- Dịch vụ không trả lời: báo lỗi, giữ dữ liệu đang nhập.

## Điểm còn mở

- Hợp đồng nhập từ trước (mục 8.1b) không có biên bản nhận phòng trên hệ thống. Dữ liệu mẫu cho P.201 có tình trạng lúc nhận 01/03/2026 dù hệ thống bắt đầu dùng 20/09/2026; cần một cách nhập lại biên bản giấy cũ, hoặc chấp nhận cột "Lúc nhận" trống (đề xuất: cho nhập biên bản nhận phòng "bổ sung", ghi rõ là nhập sau).
- Nút "Sang quyết toán" hiện cả khi chưa ký. Bản thiết kế không nói ký có là điều kiện để chốt quyết toán không (đề xuất: có). Trường hợp khách không chịu ký chưa có lối đi.
- Bản thiết kế coi bồi thường là "nhập tay" ở bước quyết toán; màn phác nhập ở biên bản rồi chuyển sang. Cần chốt một nơi nhập.
- Thứ tự ký và khóa so với "Tổng khấu trừ": khách ký là đồng ý cả số khấu trừ hay chỉ tình trạng. Chưa nói.
- Chưa vẽ các ô nhập (tình trạng lúc trả, đánh giá, khấu trừ đang hiện dạng đã điền); bản điện thoại (màn 31) có vẽ.
- Vật giao nhận khác ngoài chìa khóa (thẻ từ, điều khiển) có ở biên bản nhận phòng nhưng không có trong bảng mẫu này.
