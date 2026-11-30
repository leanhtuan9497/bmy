# 31. Biên bản bàn giao (điện thoại)

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/HandoverMobile.dc.html` |
| Thiết bị | Điện thoại (390×844) |
| Ai dùng | Quản trị, nhân viên, làm tại phòng; khách thuê ký bằng ngón tay trên máy của người vận hành |
| Dịch vụ cấp dữ liệu | Cho thuê (biên bản bàn giao, chỉ số đồng hồ) |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 30/11/2026 09:50; biên bản trả phòng P.201, chưa ký (`du-lieu-mau.md`, mục 7) |

## Mục đích

Biên bản bàn giao được lập khi đang đứng trong phòng, nên cần một màn làm được bằng một tay trên điện thoại: đi từng khu vực, từng hạng mục, chọn đánh giá, chụp ảnh, rồi đưa máy cho khách ký. Một màn dùng chung cho cả nhận phòng và trả phòng; ví dụ trên màn phác là trả phòng. Màn này là cùng một biên bản với màn 12 và màn 18, chỉ khác cách trình bày.

## Mở từ đâu, đi tới đâu

- Mở từ: liên kết "Mở trên điện thoại" ở Biên bản nhận phòng (`Checkin`) và Biên bản trả phòng (`Handover`); việc lập biên bản ở Tổng quan trên điện thoại (đề xuất).
- Đi tới: bước ký (cùng màn, chưa vẽ riêng). Màn phác không có liên kết sang màn khác.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Loại biên bản, phòng, khách, ngày | Cho thuê: biên bản bàn giao, hợp đồng | |
| Tiến độ: số khu vực đã xong trên tổng số, thanh tiến độ | Cho thuê: biên bản | |
| Dãy nút chuyển khu vực | Cho thuê: các khu vực của biên bản | Khu vực đang mở viền đậm; khu vực đã xong nền xanh. "Chỉ số cuối" cũng là một mục |
| Từng hạng mục của khu vực đang mở: tên | Cho thuê: biên bản | |
| Tình trạng lúc nhận (chữ nhỏ) | Cho thuê: biên bản nhận phòng của cùng hợp đồng | Chỉ có ở biên bản trả phòng |
| Ba nút đánh giá: Bình thường / Hao mòn / Hư hỏng | Người vận hành chọn | Chỉ có ở biên bản trả phòng |
| Nút chụp ảnh và số ảnh đã có | Cho thuê: ảnh của biên bản | |
| Tình trạng lúc trả và ô khấu trừ | Người vận hành nhập | Chỉ hiện ở hạng mục đang chọn "Hư hỏng" |
| Khối mô tả bước ký | Cố định | |
| Chân trang: tổng khấu trừ, nút "Sang bước ký" | Cộng từ các hạng mục | Luôn nằm dưới cùng |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Chuyển khu vực | Luôn được | Lưu khu vực đang mở, mở khu vực được chọn | ADMIN, STAFF |
| Chọn đánh giá cho một hạng mục | Biên bản chưa ký | Lưu ngay; chọn "Hư hỏng" thì mở ô tình trạng và khấu trừ | ADMIN, STAFF |
| Chụp ảnh | Biên bản chưa ký | Mở máy ảnh, lưu ảnh kèm ngày giờ chụp vào hạng mục | ADMIN, STAFF |
| Nhập khấu trừ | Hạng mục đang là "Hư hỏng" | Lưu; cộng lại tổng ở chân trang | ADMIN, STAFF |
| Nhập chỉ số (mục "Chỉ số cuối" hoặc "Chỉ số đầu") | Biên bản chưa ký | Ghi lần đọc đồng hồ kèm ảnh | ADMIN, STAFF |
| Sang bước ký | Đủ chỉ số; mọi hạng mục đã có đánh giá (đề xuất) | Hiện tóm tắt và ô ký toàn màn hình | ADMIN, STAFF |
| Khách ký | Ở bước ký | Lưu chữ ký và thời điểm ký; khóa biên bản | Khách ký, người vận hành xác nhận |

## Quy tắc và kiểm tra

- Ảnh theo từng khu vực có dấu thời gian, khách ký trên màn hình, khóa sau khi ký, so sánh nhận và trả (mục 11b, mục 6).
- Biên bản bàn giao có hai loại, nhận phòng và trả phòng, cùng một cấu trúc dữ liệu (mục 7.2).
- Dùng được trên điện thoại tại hiện trường, kể cả khi mạng chậm (mục 9). Vì vậy mỗi lựa chọn được lưu ngay, không chờ đến cuối.
- Chỉ số mới không được nhỏ hơn chỉ số trước, trừ khi ghi rõ thay đồng hồ (mục 7.2).
- Hao mòn tự nhiên không bị trừ cọc; chỉ hạng mục "Hư hỏng" mới có số khấu trừ (quy ước của màn phác; đề xuất).
- Tổng khấu trừ ở đây phải bằng tổng ở màn 12 và bằng các khoản bồi thường ở quyết toán (màn 13).
- Người vận hành đã đăng nhập mới mở được màn này; khách không tự mở (mục 6.6).

## Những gì API biên bản đã quyết cho điện thoại (kế hoạch 2d, việc 4; xem `docs/dich-vu/leasing-service.md`, "Biên bản bàn giao")

- **Ảnh theo khu vực, không theo hạng mục:** `POST /v1/handovers/{id}/photos` nhận `area` (tên khu vực, 1 đến 100 ký tự) chứ không nhận mã hạng mục; tối đa 60 ảnh mỗi biên bản. Nút chụp của một khu vực gửi tên khu vực đang mở, và "số ảnh đã có" của khu vực là số ảnh trong nhóm cùng tên ở `GET` biên bản (mỗi ảnh có `attachedAt`, giờ máy chủ nhận ảnh). Màn phác ghi số ảnh theo hạng mục; API chưa cho gắn ảnh vào từng hạng mục.
- Tải ảnh ba bước: xin đường (`POST .../photos`), `PUT` ảnh lên kho, báo xong (`POST /v1/files/{id}/complete`). Mạng chậm: ảnh chưa báo xong là "chưa tải lên"; báo xong sau khi biên bản đã khóa bị từ chối (409 `HANDOVER_LOCKED`) và ảnh bị bỏ.
- **Chỉ số:** mục "Chỉ số cuối" (trả phòng) hoặc "Chỉ số đầu" (nhận phòng) gửi cả bộ một lần bằng `PUT /v1/handovers/{id}/readings`, không phải từng ô; mỗi ô vẫn có thể lưu ngay bằng cách gửi lại cả bộ. Khóa biên bản trả phòng mà thiếu đồng hồ nào: 409 `HANDOVER_INCOMPLETE`, nêu đồng hồ thiếu. Ảnh đồng hồ xin qua `POST /v1/meter-readings/{id}/photo`.
- **Ký:** tải ảnh chữ ký (PNG, 1 MB) bằng `POST /v1/handovers/{id}/signature`, rồi khóa (`POST .../lock`, không cần ghi chú). Tải chữ ký xong thì phiên bản biên bản đổi: đọc lại biên bản trước khi khóa. Ký lại thì chữ ký mới thay chữ ký cũ ("xóa ký lại"); đã khóa thì không xóa, không ký lại.
- Ô đánh giá và khấu trừ từng hạng mục: chưa có ở API.

## Trạng thái lỗi và trống

- Mất mạng hoặc mạng chậm: lựa chọn và ảnh giữ ở máy, có dấu "chưa đồng bộ", tự gửi lại khi có mạng; không cho sang bước ký khi còn mục chưa đồng bộ (đề xuất).
- Khu vực chưa có hạng mục nào (phòng chưa khai đồ đạc): "Chưa có hạng mục" và nút thêm (đề xuất).
- Biên bản trả phòng mà hợp đồng không có biên bản nhận phòng: dòng "Lúc nhận" ghi "không có" (đề xuất).
- Không cấp quyền máy ảnh: nút chụp đổi thành chọn ảnh từ máy, kèm hướng dẫn (đề xuất).
- Khấu trừ trống hoặc không phải số khi đang chọn "Hư hỏng": báo dưới ô, không cho sang bước ký.
- Biên bản đã ký: mở ở dạng chỉ đọc.

## Điểm còn mở

- Số ảnh của từng hạng mục trên màn phác chưa có trong `du-lieu-mau.md`.
- Bước ký chưa vẽ thành màn riêng; mới có một khối mô tả. Cần vẽ: tóm tắt cho khách đọc, ô ký, nút xóa ký lại, xác nhận khóa.
- Chế độ nhận phòng chưa vẽ. Dự kiến bỏ dòng "lúc nhận", bỏ ô khấu trừ, và đổi ba nút đánh giá thành nhãn tình trạng như màn 18 (đề xuất).
- Nhãn đánh giá ở đây viết gọn ("Hao mòn", "Hư hỏng"), ở màn 12 viết đủ ("Hao mòn tự nhiên", "Hư hỏng do khách"). Cùng một giá trị; nên thống nhất khi xây.
- "3 / 4 khu vực" đếm theo tiêu chí nào: đã mở qua, hay mọi hạng mục đã có đánh giá (đề xuất: cách sau).
- Hai người cùng mở một biên bản trên máy tính và điện thoại: bản nào thắng chưa quyết (đề xuất: lưu theo từng hạng mục, bản lưu sau thắng).
- Làm việc khi mất mạng hoàn toàn cần lưu tạm trên máy; mức độ hỗ trợ để người xây quyết định.
