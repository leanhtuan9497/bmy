# 18. Biên bản nhận phòng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Checkin.dc.html` |
| Thiết bị | Máy tính (bản làm tại phòng: màn 31, `HandoverMobile`) |
| Ai dùng | Quản trị, nhân viên; khách thuê ký trên màn hình của người vận hành |
| Dịch vụ cấp dữ liệu | Cho thuê (biên bản bàn giao, chỉ số đồng hồ), Tài sản (danh mục đồ đạc của phòng, làm mẫu) |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 16/11/2026 09:30, ngày khách P.304 vào ở, chưa ký (`du-lieu-mau.md`, mục 8) |

## Mục đích

Ghi lại tình trạng phòng lúc giao cho khách: đồ đạc và ảnh theo từng khu vực, chỉ số điện nước đầu, những thứ đã giao. Khách ký trên màn hình rồi biên bản bị khóa. Đây là bằng chứng để so sánh khi trả phòng và khi trừ cọc, nên màn này nhắc rõ khu vực nào còn thiếu ảnh trước khi ký.

## Mở từ đâu, đi tới đâu

- Mở từ: việc "lập biên bản nhận phòng" sau khi kích hoạt hợp đồng (Tổng quan); dòng "Biên bản nhận phòng" ở Chi tiết hợp đồng.
- Đi tới: Biên bản bàn giao trên điện thoại (`HandoverMobile`, liên kết "Mở trên điện thoại"). Sau khi ký: về Chi tiết hợp đồng (đề xuất; chưa vẽ).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng, khách, ngày vào ở, trạng thái biên bản | Cho thuê: hợp đồng, biên bản bàn giao loại "nhận phòng" | Trạng thái: đang lập / đã ký |
| Số khu vực đã có ảnh | Cho thuê: biên bản | |
| Từng khu vực: tên, nhãn tình trạng, số ảnh, danh sách đồ đạc, ghi chú | Mẫu lấy từ đồ đạc của phòng (Tài sản, mục 7.1); nội dung lưu ở Cho thuê | Nhãn: "Tốt", "Có ghi chú", "Thiếu ảnh" |
| Chỉ số đầu: điện, nước; ảnh đồng hồ và giờ chụp | Cho thuê: lần đọc đồng hồ (mục 7.2) | Là chỉ số đầu của kỳ tính tiền đầu tiên |
| Giao cho khách: chìa khóa, thẻ từ, điều khiển | Cho thuê: biên bản | Danh sách đánh dấu |
| Ô chữ ký và câu nhắc còn thiếu gì | Cho thuê: biên bản | |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Thêm ảnh cho một khu vực | Biên bản chưa ký | Lưu ảnh kèm ngày giờ chụp | ADMIN, STAFF |
| Sửa ghi chú, tình trạng | Biên bản chưa ký | Lưu vào biên bản | ADMIN, STAFF |
| Nhập chỉ số đầu | Biên bản chưa ký | Ghi lần đọc đồng hồ (ngày, chỉ số, ảnh, người đọc) | ADMIN, STAFF |
| Đánh dấu vật đã giao | Biên bản chưa ký | Lưu vào biên bản | ADMIN, STAFF |
| Mở trên điện thoại | Luôn được | Mở cùng biên bản ở màn điện thoại để làm tại phòng | ADMIN, STAFF |
| Ký và khóa biên bản | Khách đã ký vào ô; đủ chỉ số (đề xuất: đủ ảnh mọi khu vực) | Lưu chữ ký và thời điểm ký; khóa biên bản | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Biên bản bàn giao gồm: loại, danh sách đồ đạc kèm tình trạng, ảnh, chỉ số điện nước, ghi chú, xác nhận của khách (mục 7.2).
- Ảnh theo từng khu vực, có dấu thời gian; khách ký trên màn hình; khóa sau khi ký; khi trả phòng thì so sánh nhận và trả cạnh nhau (mục 11b, mục 6).
- Danh mục đồ đạc của phòng là mẫu cho biên bản (mục 7.1). Biên bản giữ bản chụp riêng; sửa danh mục sau này không đổi biên bản đã lập (đề xuất).
- Chỉ số đầu là mốc để tính điện nước kỳ đầu; các lần đọc sau không được nhỏ hơn, trừ khi ghi rõ thay đồng hồ (mục 7.2).
- Lập biên bản nhận phòng là bước 4 của luồng khách mới, sau khi hợp đồng có hiệu lực (mục 8.1).
- Ảnh lưu trong kho tệp của Cho thuê, được sao lưu cùng database (mục 6.8).

## Những gì API biên bản đã quyết (kế hoạch 2d, việc 3; xem `docs/dich-vu/leasing-service.md`, "Biên bản bàn giao")

- Biên bản lưu phẳng theo **hạng mục** (khu vực, tên, số lượng, tình trạng, ghi chú), không theo "khu vực một dòng gộp": khu vực chỉ là một nhãn của hạng mục, để so sánh được với biên bản trả phòng theo từng hạng mục. Hạng mục chép từ bản sao đồ đạc của phòng lúc lập; khu vực lúc đó trống, người vận hành điền khi sửa.
- Lập được khi hợp đồng đang có hiệu lực hoặc đã báo trả (không đòi hóa đơn đầu đã thu đủ, Q-13). Mỗi hợp đồng một biên bản nhận phòng chính; lập lần hai bị từ chối.
- Chưa ký: sửa được cả danh sách. "Khóa": bằng chữ ký đã tải lên, hoặc bằng ghi chú ("khách không ký"). Đã khóa thì chỉ đọc; sửa sai bằng **phụ lục** (biên bản nháp mới gắn vào biên bản chính, không chép hạng mục, sửa và khóa như biên bản thường), không mở khóa. Điều này chốt "sửa sai sau khi đã ký" ở mục Điểm còn mở bên dưới theo hướng đề xuất.
- Ngày lập mặc định hôm nay, không được ở tương lai.
- **Ảnh theo khu vực, chữ ký, chỉ số đầu (việc 4):**
  - Ảnh: `POST /v1/handovers/{id}/photos` với `area` (ví dụ "Phòng tắm", "Bếp"), tối đa 60 ảnh mỗi biên bản; biên bản trả ảnh gom theo khu vực, mỗi ảnh có `attachedAt` (lúc máy chủ nhận báo tải xong, dùng làm giờ chụp). "Số khu vực đã có ảnh" và nhãn "Thiếu ảnh" tính ở màn từ danh sách khu vực này (khu vực của hạng mục, không phải khu vực của ảnh, nên màn so hai danh sách).
  - Chữ ký: `POST /v1/handovers/{id}/signature` (PNG, 1 MB; ký lại thì thay). Có chữ ký thì khóa không cần ghi chú; tải chữ ký xong phiên bản biên bản đổi nên màn đọc lại biên bản rồi mới khóa.
  - Chỉ số đầu: `PUT /v1/handovers/{id}/readings` ghi **lần đọc nhận phòng của hợp đồng** với ngày đọc là ngày lập biên bản, đúng đường và quy tắc của `PUT /v1/contracts/{id}/move-in-readings` (hợp đồng phải `ACTIVE` hoặc `NOTICE_GIVEN`, nên nhập muộn sau khi khách đã báo trả vẫn được; ngày đọc từ 7 ngày trước ngày bắt đầu hợp đồng; sửa chỉ số làm tính lại điện nước kỳ đầu, và nếu hóa đơn kỳ đó đã phát hành thì chỉ quản trị sửa được). Biên bản nhận phòng không đòi chỉ số khi khóa. Ảnh đồng hồ xin qua `POST /v1/meter-readings/{id}/photo` với `id` của lần đọc trong biên bản.
  - Đã khóa: không thêm, không xóa ảnh hay chữ ký (kể cả quản trị); bổ sung bằng phụ lục.
- Vật giao khách (chìa khóa, thẻ từ, điều khiển): chưa có ở API.
- **Biên bản nhận phòng bổ sung của hợp đồng nhập** (kế hoạch 2e, việc 3; Q-33; chi tiết là mặc định của nhóm xây, chờ chủ dự án duyệt): hợp đồng nhập từ trước khi có hệ thống không bắt buộc có biên bản nhận phòng; lập sau thì biên bản là "bổ sung" (`supplementary = true` trong phản hồi). Màn nên hiện nhãn "Bổ sung" ở đầu biên bản.
  - Ngày lập là ngày lập thật (không sau hôm nay), không phải ngày khách vào ở.
  - Ghi chú bắt buộc khi lập và khi sửa (vì sao lập sau, tình trạng lúc lập): thiếu thì 400 `SUPPLEMENTARY_NOTE_REQUIRED`. Thân lập biên bản nhận thêm `notes`.
  - Không có khối chỉ số: gửi chỉ số bị 409 `HANDOVER_SUPPLEMENTARY_NO_READINGS`, phản hồi có `readings` rỗng. Chỉ số mở đầu nhập lúc nhập hợp đồng là mốc tính tiền (sửa ở màn Nhập hợp đồng, chỉ quản trị). Màn ẩn khối chỉ số và có thể hiện chỉ số mở đầu chỉ để xem, lấy từ `GET /v1/contracts/{id}/move-in-readings`.
  - Hạng mục, ảnh theo khu vực, chữ ký, khóa, phụ lục và so sánh khi trả phòng như biên bản thường. Không lập biên bản bổ sung thì khi trả phòng vẫn lập được biên bản trả phòng (hạng mục chép từ danh mục đồ đạc của phòng), so sánh chỉ hiện một phía.

## Trạng thái lỗi và trống

- Phòng chưa có danh mục đồ đạc: biên bản mở với danh sách hạng mục rỗng, người dùng tự thêm hạng mục (đã làm ở API).
- Thiếu ảnh ở một khu vực: nhãn "Thiếu ảnh" màu lỗi ở khu vực đó và câu nhắc ở khối chữ ký (đã vẽ).
- Chỉ số trống hoặc không phải số: báo dưới ô nhập; không cho ký.
- Tải ảnh lỗi do mạng chậm: giữ ảnh ở máy, hiện "chưa tải lên" và tự thử lại (đề xuất; mục 9 yêu cầu dùng được khi mạng chậm).
- Biên bản đã ký: mọi ô chỉ đọc, nút ký thay bằng dòng "Đã ký ngày ..." (đề xuất).
- Dịch vụ không trả lời: báo lỗi, giữ dữ liệu đang nhập.

## Điểm còn mở

- Thiếu ảnh thì chặn ký hay chỉ nhắc: màn phác viết "bổ sung trước khi ký" nhưng không khóa nút. Bản thiết kế không nói (đề xuất: chặn khi thiếu chỉ số, chỉ nhắc khi thiếu ảnh).
- Biên bản này chia theo khu vực, mỗi khu vực một dòng mô tả gộp nhiều đồ đạc. Biên bản trả phòng (màn 12) lại đánh giá từng hạng mục. Cần thống nhất: tình trạng lúc nhận phải ghi được theo từng hạng mục thì mới so sánh được.
- Khu vực "Bếp" và "Nhà vệ sinh" có ở biên bản nhận phòng mẫu (P.304) nhưng không có trong biên bản trả phòng mẫu (P.201). Đó là hai phòng khác nhau, nhưng danh sách khu vực chuẩn chưa được định.
- Sửa sai sau khi đã ký: chưa có luồng (đề xuất: lập phụ lục, không mở khóa).
- Chữ ký của người vận hành có cần không, và có gửi bản sao biên bản cho khách không: chưa quyết.
- Liên kết ở Chi tiết hợp đồng của P.102 trỏ tới màn mẫu này dù dữ liệu là của P.304 (chỉ có một màn mẫu).
