# 16. Chi tiết hợp đồng, gia hạn và tăng giá

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/ContractDetail.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (hợp đồng, lịch đóng tiền, giá theo giai đoạn, biên bản, tạm trú), Tài chính (cọc, công nợ, số dư trả thừa, hóa đơn), Bảo trì (đường link báo sự cố) |
| Nghiệp vụ liên quan | [Gia hạn và tăng giá](../nghiep-vu/05-gia-han-va-tang-gia.md), [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md), [Sự cố và bảo trì](../nghiep-vu/08-su-co-va-bao-tri.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30; hợp đồng P.102 (`du-lieu-mau.md`, mục 4) |

## Mục đích

Một chỗ để xem mọi thứ về một hợp đồng: khách, tiền, giấy tờ, giá thuê qua các giai đoạn, hóa đơn gần đây. Từ đây người vận hành gia hạn, tăng giá, hoặc ghi nhận khách báo trả phòng. Khối gia hạn cho thấy trước lịch phòng có chồng không và giá mới bắt đầu xuất hiện ở hóa đơn nào, để không báo sai cho khách.

## Mở từ đâu, đi tới đâu

- Mở từ: Danh sách hợp đồng (Xem, Gia hạn); Khách thuê (Xem hợp đồng); việc "hợp đồng sắp hết hạn" ở Tổng quan; nút Hủy ở hộp thoại Báo trả phòng.
- Đi tới: Báo trả phòng (`MoveOutNotice`); Khách thuê (`Tenants`); Biên bản nhận phòng (`Checkin`); Biên bản trả phòng (`Handover`, liên kết "Lập biên bản"); Chi tiết hóa đơn (`InvoiceDetail`); trang Khách báo sự cố (`Report`, liên kết "Xem thử"); Danh sách hợp đồng.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng, khách, thời hạn, số ngày còn lại | Cho thuê: hợp đồng | Cảnh báo màu khi còn 30 ngày trở xuống (mục 8.4) |
| Khách thuê, điện thoại | Cho thuê: khách thuê | Liên kết sang Khách thuê |
| Số người ở, người ở cùng | Cho thuê: hợp đồng, danh sách người ở cùng | |
| Cọc đang giữ | Tài chính: cọc | |
| Số dư trả thừa | Tài chính: số dư trả thừa theo hợp đồng (mục 7.4) | |
| Công nợ | Tài chính: tổng còn nợ của các hóa đơn | |
| Tạm trú | Cho thuê: trạng thái tạm trú, ngày đăng ký | |
| Biên bản nhận phòng, biên bản trả phòng | Cho thuê: biên bản bàn giao | Chưa có biên bản trả phòng thì hiện "Chưa có" và liên kết lập |
| Phí áp dụng | Cho thuê: cấu hình phí của cơ sở và phần ghi đè của hợp đồng (mục 7.3) | |
| Lịch đóng tiền: "Trả trước · hạn đóng ngày 5 · theo mặc định của cơ sở" | Cho thuê: lịch đóng tiền của hợp đồng (mục 7.2b) | Dòng cuối của "Thông tin hợp đồng", kèm liên kết "Sửa". Hợp đồng đã sửa riêng thì không ghi "theo mặc định của cơ sở" |
| Tệp hợp đồng đã ký (số tệp) | Cho thuê: tệp hợp đồng | Cạnh nút tải |
| Giá thuê theo giai đoạn | Cho thuê: giá thuê theo giai đoạn | Giai đoạn nháp nền xanh nhạt, chỉ có hiệu lực khi xác nhận gia hạn |
| Hóa đơn gần đây: mã, kỳ, tổng, trạng thái | Tài chính: hóa đơn theo hợp đồng | Gọi theo kỳ, không theo tháng tiền thuê |
| Đường link báo sự cố của hợp đồng | Bảo trì (hoặc Cho thuê, xem "Điểm còn mở") | Hết hạn 30 ngày sau khi hợp đồng kết thúc (mục 6.8) |
| Khối gia hạn: ngày kết thúc mới, giá mới, cọc, kết quả kiểm tra lịch | Cho thuê: lịch chiếm chỗ | |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Tải tệp hợp đồng | Có tệp đã ký | Tải tệp về qua đường link có thời hạn | ADMIN, STAFF |
| Báo trả phòng | Hợp đồng có hiệu lực | Mở hộp thoại Báo trả phòng | ADMIN, STAFF |
| Lập biên bản (trả phòng) | Đã báo trả phòng (đề xuất) | Mở Biên bản trả phòng | ADMIN, STAFF |
| Thêm giai đoạn giá | Hợp đồng có hiệu lực; ngày áp dụng là ngày đầu một tháng tiền thuê của hợp đồng, trong thời hạn hợp đồng (Q-20) | Thêm một giai đoạn có ngày áp dụng (mục 8.4); bản tính chưa phát hành tự tính lại theo giá mới (Q-30); bản đã phát hành mà giá mới làm khác đi được liệt kê (`affectedReceivables`) và đánh dấu "cần tính lại", không tự tính lại | ADMIN (Q-39) |
| Sửa lịch đóng tiền | Hợp đồng nháp (qua sửa nháp) hoặc có hiệu lực | Mở biểu mẫu bốn giá trị (chưa vẽ). Lịch mới áp dụng cho các bản tính chưa tạo; bản tính đã có giữ lịch đã lưu trong nó, tiền thuê tính tiếp từ ngày cuối đã tính nên không có ngày nào bị tính hai lần (Q-08) | Nháp: ADMIN, STAFF; có hiệu lực: ADMIN (Q-39) |
| Sửa ghi đè phí | Hợp đồng có hiệu lực | Thay danh sách ghi đè; khoản còn giữ thì giữ các đơn giá cũ, chỉ thêm đơn giá có ngày hiệu lực mới (Q-17) | ADMIN (Q-39) |
| Sửa người ở cùng | Hợp đồng có hiệu lực hoặc đã báo trả phòng | Thay danh sách người ở cùng | ADMIN, STAFF |
| Đổi tạm trú | Hợp đồng có hiệu lực hoặc đã báo trả phòng | Đặt "đã đăng ký" kèm ngày (không ở tương lai) hoặc "chưa đăng ký" (Q-50) | ADMIN, STAFF |
| Xác nhận gia hạn | Hợp đồng có hiệu lực có ngày kết thúc (kể cả đã qua ngày kết thúc mà chưa xử lý, Q-25); ngày mới sau ngày kết thúc cũ, hoặc bỏ trống để thành không thời hạn; lịch không chồng | Lùi ngày kết thúc và dòng lịch trong cùng giao dịch; giai đoạn giá nháp thành có hiệu lực (giao diện gửi thêm một lệnh thêm giai đoạn giá) | ADMIN, STAFF |
| Rút ngắn | Hợp đồng có hiệu lực (kể cả không thời hạn); ngày mới không sớm hơn hôm nay và ngày cuối cùng đã tính tiền thuê (Q-26) | Kéo ngày kết thúc và dòng lịch về sớm hơn trong cùng giao dịch | ADMIN, STAFF |
| Chọn giữ nguyên cọc hoặc thu thêm | Khi gia hạn có tăng giá | Thu thêm thì sinh một khoản phải thu cọc (đề xuất) | ADMIN, STAFF |
| Tạo phụ lục gia hạn từ mẫu | Đã điền ngày và giá | Tạo tệp từ mẫu, điền sẵn thông tin (mục 11b, mục 7). **Chưa có:** kế hoạch 2e chỉ có một mẫu hợp đồng mỗi cơ sở, chưa có mẫu phụ lục; tạm thời dùng thao tác dưới rồi sửa tay | ADMIN, STAFF |
| Tạo tệp hợp đồng từ mẫu (chưa vẽ) | Hợp đồng ở mọi trạng thái trừ "đã hủy" (cả hợp đồng nhập); cơ sở đã có mẫu | `POST /v1/contracts/{id}/document` trả tệp DOCX đã điền, tải về tên `hop-dong-<mã phòng>-<yyyyMMdd ngày bắt đầu>.docx`, không lưu trên hệ thống (Q-49; kế hoạch 2e, việc 6). Giá thuê in là giá của giai đoạn có hiệu lực tại ngày bắt đầu; phí in đơn giá hiện hành đã tính ghi đè | ADMIN, STAFF |
| Sao chép link báo sự cố | Hợp đồng chưa quá 30 ngày sau khi kết thúc | Chép đường link vào bộ nhớ tạm | ADMIN, STAFF |
| Sửa số dư mở đầu (chưa vẽ) | Hợp đồng nhập, có hiệu lực, chưa có bản tính nào (kể cả bản đã hủy) | `PUT /v1/contracts/{id}/opening-balance` với cọc đang giữ, số còn nợ, diễn giải, tiền thuê đã trả đến, phí đã tính đến tháng (bỏ trống là giữ) và `openingBalance.version`. Có đổi: phiên bản số dư tăng 1, phát sự kiện số dư để Tài chính ghi đảo rồi ghi lại; cọc đổi thì cọc của hợp đồng đổi theo (Q-32; kế hoạch 2e, việc 4) | ADMIN (Q-39) |
| Hủy hợp đồng nhập (chưa vẽ) | Hợp đồng nhập, có hiệu lực, chưa có bản tính nào, không có biên bản đã khóa, không còn khoản phát sinh (phán quyết R10; xóa khoản trước) | `POST /v1/contracts/{id}/import/cancel` với `version` của hợp đồng: hợp đồng "đã hủy", số dư "đã hủy", phòng trống lại (nhập lại được ngay), chỉ số mở đầu, biên bản nháp và tệp của chúng bị xóa. Giao diện hỏi xác nhận vì không hoàn tác được (Q-32; kế hoạch 2e, việc 4) | ADMIN (Q-39) |

## Quy tắc và kiểm tra

- Gia hạn là lùi ngày kết thúc của hợp đồng và của dòng lịch tương ứng, vẫn chịu ràng buộc cấm chồng lịch của cơ sở dữ liệu (mục 8.4, 7.2).
- Tăng giá là thêm một giai đoạn giá có ngày áp dụng; giai đoạn cũ giữ nguyên để không mất lịch sử (mục 7.2, 8.4).
- Mỗi hợp đồng có lịch đóng tiền riêng, chép từ bộ mặc định của cơ sở lúc tạo; sửa trên hợp đồng đang chạy chỉ có hiệu lực từ hóa đơn chưa phát hành kế tiếp, hóa đơn đã phát hành giữ hạn cũ (mục 7.2b; việc là một cài đặt đã chốt, cách tổ chức là đề xuất).
- Giá mới lên hóa đơn nào là tùy lịch đóng tiền của hợp đồng (mục 7.2b, 8.2). P.102 dùng lịch mặc định (trả trước, tháng dương lịch): hóa đơn kỳ N thu tiền thuê tháng N+1, nên giá áp dụng từ đầu tháng 1 xuất hiện lần đầu ở hóa đơn kỳ 12. Màn phác ghi câu này ngay dưới nút xác nhận. Với hợp đồng trả sau, cùng giá đó xuất hiện lần đầu ở hóa đơn kỳ 1; câu chú thích phải tính theo lịch của hợp đồng đang xem.
- Cọc mặc định bằng một tháng tiền thuê và sửa được (mục 7.2). Khi tăng giá, hệ thống không tự thu thêm cọc; người vận hành chọn.
- Đường link báo sự cố riêng cho từng hợp đồng, không cần đăng nhập, hết hiệu lực 30 ngày sau khi hợp đồng kết thúc (mục 6.8, phần 1b).
- Tệp hợp đồng và giấy tờ chỉ tải được khi đã đăng nhập, qua đường link có thời hạn (mục 9).

## Trạng thái lỗi và trống

- Chưa có hóa đơn: khối "Hóa đơn gần đây" ghi "Chưa có hóa đơn".
- Gia hạn chồng lịch: ô trạng thái lịch chuyển sang màu lỗi, nêu hợp đồng bị chồng và ngày; nút xác nhận bị khóa (đề xuất). Nếu cơ sở dữ liệu vẫn từ chối lúc lưu, báo lỗi rõ ràng (mục 8.1).
- Ngày kết thúc mới không sau ngày cũ, giá trống hoặc bằng 0: báo ngay dưới ô nhập.
- Rút ngắn sớm hơn ngày cho phép: API trả 409 `END_DATE_TOO_EARLY`, câu báo nêu ngày sớm nhất được phép; kết thúc sớm hơn nữa thì báo trả phòng.
- Ngày áp dụng giá không phải ngày đầu tháng tiền thuê: API trả 400 `RENT_PERIOD_NOT_MONTH_START`, câu báo nêu hai ngày hợp lệ gần nhất; giao diện nên cho chọn một trong hai.
- Người khác vừa sửa hợp đồng: mọi lệnh sửa gửi kèm số phiên bản đang xem, lệch thì 409 `CONCURRENT_UPDATE`; tải lại hợp đồng rồi làm lại (Q-41).
- Hợp đồng đã qua ngày kết thúc mà chưa xử lý: gia hạn tới ngày trước hôm nay bị từ chối (409 `END_DATE_TOO_EARLY`, câu báo nêu hôm nay; gia hạn tới đúng hôm nay được); rút ngắn bị từ chối với câu "Hợp đồng đã qua ngày kết thúc: gia hạn hoặc báo trả phòng."
- Tài chính hoặc Bảo trì không trả lời: phần của dịch vụ đó ghi "không tải được", các phần khác vẫn hiện (đề xuất).
- Không đủ quyền: nhân viên (`STAFF`) thêm giai đoạn giá, sửa lịch đóng tiền hay ghi đè phí của hợp đồng đang chạy nhận 403 (Q-39); giao diện nên ẩn hoặc khóa các thao tác đó với nhân viên. Sửa số dư mở đầu và hủy hợp đồng nhập cũng chỉ quản trị (403).
- Tạo tệp hợp đồng từ mẫu (kế hoạch 2e, việc 6): cơ sở chưa có mẫu 409 `TEMPLATE_NOT_FOUND` (giao diện khóa nút, kèm câu "Cơ sở chưa có mẫu hợp đồng, quản trị tải ở màn Cài đặt"); hợp đồng đã hủy 409 `CONTRACT_CANCELLED`; mẫu đã lưu không còn dùng được (ví dụ trường bị bỏ khỏi danh sách) 409 `TEMPLATE_INVALID` kèm `reason`, `fields` và câu hướng dẫn trong `detail` (kể cả `reason` `TOO_LARGE` khi chữ điền vào tệp quá 2.000.000 đơn vị, thường do mẫu lặp lại `{{cac_khoan_phi}}` rất nhiều lần; đợt sửa cuối kế hoạch 2e); nhiều lượt sinh cùng lúc 503 `DOCUMENT_BUSY` (thử lại sau vài giây); kho tệp lỗi 503 `STORAGE_UNAVAILABLE`, máy chủ thiếu tài nguyên 503 `DOCUMENT_RESOURCES_EXHAUSTED` (thử lại sau ít phút, lặp lại thì báo quản trị); chủ nhà xem (`OWNER_VIEWER`) và khách (`TENANT`): 403.
- Sửa, hủy số dư mở đầu (kế hoạch 2e, việc 4; mặc định của nhóm xây, chờ chủ dự án duyệt): hợp đồng đã có bản tính: 409 `OPENING_BALANCE_LOCKED` (từ đó chỉ sửa bằng nghiệp vụ thường; giao diện nên ẩn hai thao tác khi đã có hóa đơn); hợp đồng thường: 409 `CONTRACT_NOT_IMPORTED`; đã báo trả hoặc đã hủy: 409 `CONTRACT_NOT_ACTIVE` (hủy báo trả trước); có biên bản đã khóa: hủy bị 409 `IMPORT_HAS_LOCKED_HANDOVER`; còn khoản phát sinh: hủy bị 409 `IMPORT_HAS_CHARGES` (xóa khoản trước, phán quyết R10); phiên bản lệch: 409 `CONCURRENT_UPDATE`. Lỗi kiểm số như màn Nhập hợp đồng ([17](17-importcontract.md)); mốc và con trỏ phí chỉ bị kiểm khi đổi. `GET /v1/contracts/{id}` trả `openingBalance` với `status` và `version` mới sau khi sửa, hủy.

## Trạng thái API (kế hoạch 2b, việc 10)

Đã có (`docs/dich-vu/leasing-service.md`, mục "Sửa hợp đồng đang chạy"): xem hợp đồng, gia hạn (`/extend`), rút ngắn (`/shorten`), thêm giai đoạn giá (`/rent-periods`), sửa lịch đóng tiền (`/payment-schedule`), ghi đè phí (`/fee-overrides`), người ở cùng (`/occupants`), tạm trú (`/residence`). Từ kế hoạch 2c việc 10, sáu đường gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí, người ở cùng tự tính lại bản tính chưa phát hành và trả kèm `affectedReceivables` (bản đã phát hành sẽ khác đi; màn nên báo "N hóa đơn đã phát hành cần quản trị tính lại"); tính lại bằng tay: `POST /v1/receivables/{id}/recalculate` (mục "Tính lại" của `docs/dich-vu/leasing-service.md`). Chưa có: kiểm trước lịch phòng khi gia hạn (khối gia hạn chỉ biết kết quả lúc lưu), báo trả phòng, biên bản, tệp hợp đồng, phụ lục từ mẫu, cọc bổ sung, hóa đơn (Tài chính), đường link báo sự cố. (Các mục báo trả, biên bản, tệp đính kèm đã có ở kế hoạch 2b, 2d; xem mục tương ứng của `leasing-service.md`.) Kế hoạch 2e việc 6 thêm sinh tệp hợp đồng từ mẫu của cơ sở: `POST /v1/contracts/{id}/document` (mục "Mẫu hợp đồng và sinh tệp hợp đồng"); phụ lục từ mẫu vẫn chưa có.

## Điểm còn mở

- Số tiền hai hóa đơn kỳ 10 và kỳ 9 của P.102 trên màn phác chưa có trong `du-lieu-mau.md`.
- Bản thiết kế không nói ai tạo và giữ đường link báo sự cố của hợp đồng. Bảo trì nhận sự kiện hợp đồng rồi tự tạo mã là hợp với nguyên tắc không gọi nhau (đề xuất).
- "Thu thêm cọc khi tăng giá" chưa có trong bản thiết kế: chưa rõ sinh hóa đơn gì và ghi sổ thế nào (đề xuất: một hóa đơn chỉ có dòng cọc).
- Quyền đã chốt ở Q-39: nhân viên gia hạn (cùng giá), rút ngắn, sửa người ở cùng, tạm trú; chỉ quản trị thêm giai đoạn giá, sửa lịch đóng tiền và ghi đè phí của hợp đồng đã kích hoạt. Khối gia hạn của màn phác gộp gia hạn và giá mới trong một nút: với nhân viên, phần giá mới phải ẩn hoặc khóa.
- Chưa vẽ biểu mẫu sửa lịch đóng tiền và lời báo "hóa đơn kế tiếp sẽ thu gì" (Q-08: quản trị đổi được mọi giá trị, kể cả trả trước sang trả sau; đổi trả sau sang trả trước thì hóa đơn kế tiếp thu hai tháng, giao diện cảnh báo).
- Dòng lịch đóng tiền trên màn phác không hiện ngày phát hành và kiểu tháng tiền thuê; màn Tạo hợp đồng có hiện ngày phát hành. (đề xuất: hai màn dùng chung một câu tóm tắt)
- Liên kết "Lập biên bản" trả phòng hiện cả khi khách chưa báo trả phòng. Cần quyết: ẩn đi, hay cho lập thẳng (đề xuất: chỉ hiện sau khi báo trả phòng).
- Chưa vẽ: sửa người ở cùng, ghi đè phí của hợp đồng, tải lên tệp hợp đồng mới, đổi trạng thái tạm trú ngay tại đây, hủy báo trả phòng.
- Liên kết "Xem thử" và các liên kết hóa đơn trỏ tới màn mẫu của hợp đồng khác (dữ liệu mẫu chỉ có một màn cho mỗi loại).
