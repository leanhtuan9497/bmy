# 9. Tạo hợp đồng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Contract.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (khách, hợp đồng, phí, lịch đóng tiền, lịch chiếm chỗ), Tài sản (phòng, giá niêm yết) |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Cấu hình phí và lịch nhắc](../nghiep-vu/11-cau-hinh-phi-va-lich-nhac.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30; hợp đồng nháp P.401 (`du-lieu-mau.md`, mục 4) |

## Mục đích

Người vận hành tạo hợp đồng cho khách mới: chọn phòng và thời hạn, nhập khách, đặt tiền thuê, cọc và phí. Màn này cho thấy trước hóa đơn đầu sẽ gồm những gì và bao nhiêu tiền, và báo ngay nếu khoảng thời gian chồng với hợp đồng khác. Nhờ đó khách biết đúng số phải đóng trước khi vào ở.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Tạo hợp đồng" ở Danh sách hợp đồng; hợp đồng nháp ở thẻ "Nháp" (đề xuất); phòng trống ở Cơ sở và phòng hoặc Lịch phòng (đề xuất).
- Đi tới: Nhập hợp đồng đang chạy (`ImportContract`, liên kết cuối cột phải). Sau khi kích hoạt: Chi tiết hợp đồng, rồi Biên bản nhận phòng (đề xuất; màn phác chưa vẽ bước chuyển).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng | Tài sản: phòng đang dùng (bản sao ở Cho thuê) | Chỉ liệt kê phòng đang dùng |
| Ngày bắt đầu, ngày kết thúc | Người dùng nhập | Ngày kết thúc để trống nếu không thời hạn (mục 7.2) |
| Dòng kiểm tra lịch | Cho thuê: lịch chiếm chỗ | Phòng trống từ ngày nào, có chồng không |
| Khách: họ tên, điện thoại, email, số giấy tờ, ngày sinh, quốc tịch | Cho thuê: khách thuê (mục 7.2) | Thông tin riêng để dạng `[...]` trên màn phác |
| Số người ở, người ở cùng, ảnh giấy tờ | Cho thuê: hợp đồng, khách thuê | |
| Tiền thuê mỗi tháng | Điền sẵn từ giá niêm yết của phòng (Tài sản) | Sửa được; thành giai đoạn giá đầu tiên |
| Tiền cọc | Điền sẵn bằng một tháng tiền thuê | Sửa được (mục 7.2) |
| Phí áp dụng: tên, kiểu tính, đơn giá | Cho thuê: cấu hình phí của cơ sở (mục 7.3) | Mỗi dòng có nút Sửa để ghi đè cho riêng hợp đồng |
| Lịch đóng tiền: dòng tóm tắt "Theo mặc định của cơ sở: trả trước, hạn đóng ngày 5, phát hành ngày 26" | Cho thuê: lịch đóng tiền mặc định của cơ sở, chép vào hợp đồng (mục 7.2b) | Nằm cuối nhóm "3. Tiền thuê, cọc và phí"; kèm dòng chữ nhỏ "Ví dụ khác: hạn đóng ngày 10 hằng tháng theo ngày bắt đầu hợp đồng." và nút "Sửa cho riêng hợp đồng này" |
| Hóa đơn đầu sẽ tạo: cọc, tiền thuê chia ngày, tổng | Cho thuê tính (mục 8.1) | Chỉ là xem trước; hóa đơn thật do Tài chính tạo sau khi kích hoạt. Số trên màn phác là cho lịch mặc định |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Lưu nháp | Có phòng và tên khách (đề xuất) | Lưu hợp đồng nháp; chưa giữ chỗ trên lịch | ADMIN, STAFF |
| Chụp ảnh giấy tờ | Luôn được | Lưu ảnh vào kho tệp của Cho thuê | ADMIN, STAFF |
| Thêm người ở cùng | Luôn được | Thêm một dòng vào danh sách người ở cùng | ADMIN, STAFF |
| Sửa một khoản phí | Khi còn nháp | Ghi đè số lượng (khoản cố định mỗi tháng), đơn giá có ngày hiệu lực, hoặc bỏ khoản phí cho riêng hợp đồng này (mục 7.3, Q-17). Chưa có ghi đè "đổi kiểu tính" | ADMIN, STAFF trên nháp; hợp đồng đang chạy chỉ ADMIN (Q-39) |
| Sửa cho riêng hợp đồng này (lịch đóng tiền) | Khi còn nháp | Mở biểu mẫu lịch đóng tiền (chưa vẽ): **kiểu lịch** (ngày cố định, hoặc theo ngày bắt đầu hợp đồng), **ngày đóng** (1–28 hoặc cuối tháng, chỉ với ngày cố định), **trả trước hoặc trả sau**, **ngày phát hành** trong tháng (1–28). Chỉ có bốn tổ hợp: hai kiểu lịch nhân với trả trước hoặc trả sau (Q-01); lịch lưu ngày phát hành, không lưu "số ngày trước hạn" (Q-02). Chọn "theo ngày bắt đầu" thì đề xuất sẵn ngày phát hành = ngày bắt đầu − 9 (nhỏ hơn 1 thì cộng 28; bắt đầu 16 → ngày 7). Lưu xong thì dòng tóm tắt bỏ chữ "Theo mặc định của cơ sở" và khối "Hóa đơn đầu sẽ tạo" tính lại (mục 7.2b, 8.1) | ADMIN, STAFF trên nháp; hợp đồng đang chạy chỉ ADMIN (Q-39) |
| Tạo tệp hợp đồng từ mẫu | Đã lưu nháp (hoặc hợp đồng ở mọi trạng thái trừ "đã hủy"); cơ sở đã có mẫu | `POST /v1/contracts/{id}/document` trả tệp DOCX đã điền 23 trường (mục 11b, mục 7; Q-49; kế hoạch 2e, việc 6), trình duyệt tải về tên `hop-dong-<mã phòng>-<yyyyMMdd>.docx`; không lưu trên hệ thống. Người vận hành in, ký, rồi đính tệp đã ký (loại "hợp đồng đã ký") | ADMIN, STAFF |
| Tải lên tệp hợp đồng đã ký | Luôn được | Gắn tệp vào hợp đồng | ADMIN, STAFF |
| Kích hoạt hợp đồng | Còn nháp; ngày kết thúc (nếu có) không trước hôm nay; khách có điện thoại hoặc email; phòng đang dùng; phòng không còn hợp đồng đã hết hạn chưa xử lý (Q-25); lịch không chồng | Ghi hợp đồng, dòng lịch và bản tính hóa đơn đầu trong cùng giao dịch; phát sự kiện hợp đồng (trạng thái "có hiệu lực") và sự kiện "khoản phải thu đã tính" loại hóa đơn đầu; Tài chính tạo hóa đơn đầu | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Hợp đồng nháp chưa giữ chỗ. Dòng lịch chỉ được ghi khi kích hoạt, cùng giao dịch với hợp đồng (mục 7.2, 8.1).
- Hai hợp đồng cùng phòng không được chồng ngày; cơ sở dữ liệu là nơi chặn cuối cùng (mục 7.2, 8.1).
- Cho thuê từ chối kích hoạt trên phòng đã ngừng dùng (mục 6.8).
- Mỗi hợp đồng có một lịch đóng tiền: kiểu lịch, ngày đóng (chỉ với ngày cố định), trả trước hoặc trả sau, ngày phát hành. Chép từ bộ mặc định của cơ sở khi tạo và sửa riêng được (mục 7.2b, Q-01, Q-02). Gửi đúng bộ mặc định thì vẫn là "theo mặc định của cơ sở".
- Hai nháp cùng phòng chồng ngày vẫn lưu được; chỉ kích hoạt mới kiểm chồng lịch.
- Hóa đơn đầu tùy lịch đóng tiền (mục 8.1 bước 3):
  - Trả trước, tháng dương lịch (lịch mặc định, như màn phác): cọc và tiền thuê từ ngày bắt đầu đến hết tháng cuối cùng mà chu kỳ hàng tháng đã chạy qua. Vào trước ngày phát hành thì tính đến hết tháng đó; vào sau thì tính đến hết tháng sau.
  - Trả sau: chỉ có tiền cọc.
  - Trả trước, đóng theo ngày bắt đầu hợp đồng: cọc và tiền thuê trọn tháng đầu, không chia ngày.
- Tháng không trọn: số ngày ở chia số ngày của tháng đó, làm tròn đến đồng (mục 8.1, 6.7; cách chia và làm tròn là đề xuất).
- Cọc bằng một tháng tiền thuê theo mặc định, sửa được; cọc ghi riêng, không phải doanh thu (mục 7.2, 7.4).
- Điện, nước và phí của phần tháng đầu không nằm trong hóa đơn đầu; chúng vào hóa đơn tháng đầu tiên của hợp đồng, với lịch mặc định là hóa đơn kỳ kế tiếp (mục 8.2, 7.2b).
- Sau khi kích hoạt, việc lập biên bản nhận phòng và đăng ký tạm trú xuất hiện trong danh sách cần chú ý (mục 8.1, 8.6).
- Hủy chỉ làm được khi còn nháp (mục 7.2).

## Trạng thái lỗi và trống

- Thiếu trường bắt buộc hoặc sai định dạng (ngày, số tiền): báo dưới ô nhập; nút kích hoạt không chạy.
- Khoảng ngày chồng: dòng kiểm tra lịch chuyển màu lỗi, nêu hợp đồng bị chồng. Nếu chỉ bị chặn lúc kích hoạt (hai người cùng kích hoạt), báo lỗi rõ ràng và giữ nguyên dữ liệu đã nhập (mục 8.1). Lỗi 409 `OCCUPANCY_OVERLAP` của API chỉ nói "Phòng đã có hợp đồng khác trong khoảng ngày này", không nêu hợp đồng hay khách kia; dòng kiểm tra lịch (API `availability`, `occupancy`) mới nêu.
- Phòng còn hợp đồng "có hiệu lực" đã qua ngày kết thúc mà chưa gia hạn, chưa báo trả: 409 `UNIT_HAS_EXPIRED_CONTRACT`, "Phòng còn hợp đồng đã hết hạn chưa xử lý. Gia hạn hoặc báo trả hợp đồng đó trước." (Q-25).
- Khách đứng tên chưa có điện thoại lẫn email: 409 `CONTRACT_INCOMPLETE`, nút kích hoạt báo thiếu gì.
- Ngày kết thúc của nháp đã qua (trước hôm nay): 409 `CONTRACT_ALREADY_EXPIRED`, "Hợp đồng đã qua ngày kết thúc. Sửa ngày kết thúc trước khi kích hoạt." Hợp đồng đã xong đi đường Nhập hợp đồng đang chạy (kế hoạch sau).
- Không còn phòng trống: danh sách phòng vẫn hiện, kèm ngày trống sớm nhất của từng phòng (đề xuất).
- Dịch vụ không trả lời: giữ dữ liệu đã nhập, báo lỗi và cho thử lại.
- Không đủ quyền: không áp dụng ở phần 1.

## Trạng thái API (kế hoạch 2b, việc 7 đến 9)

Đã có phía Cho thuê (`docs/dich-vu/leasing-service.md`, mục "Hợp đồng nháp"): lưu nháp (`POST /v1/contracts`), sửa nháp (`PUT /v1/contracts/{id}`, kèm `version`), hủy nháp (`POST /v1/contracts/{id}/cancel`), xem (`GET /v1/contracts/{id}`). Thân gồm phòng, khách đã có (`tenantId`; thêm khách mới đi qua `POST /v1/tenants` trước), ngày bắt đầu, ngày kết thúc (trống là không thời hạn), giá thuê (thành giai đoạn giá đầu), cọc (trống thì bằng giá thuê), người ở cùng (họ tên, số giấy tờ, quan hệ), lịch đóng tiền (trống thì chép mặc định của cơ sở), ghi đè phí (`OVERRIDE` số lượng hoặc đơn giá có ngày hiệu lực, `EXCLUDED` bỏ khoản). Bản xem trả khách (tên, điện thoại), phòng (mã, tên), giai đoạn giá, người ở cùng, lịch và cờ `scheduleCustomized` (dòng tóm tắt "Theo mặc định của cơ sở" hiện khi cờ này `false`), các khoản phí của cơ sở đã trộn ghi đè (đánh dấu `overridden`, `excluded`), tạm trú, `version`. Phòng ngừng dùng: 409 `UNIT_INACTIVE`; khoản phí của cơ sở khác hoặc đã ngừng: 400 `FEE_NOT_IN_PROPERTY`. Mỗi lần lưu phát `ContractUpserted`. Xem trước hóa đơn đầu: `GET /v1/contracts/{id}/first-invoice-preview` (việc 8). Kích hoạt: `POST /v1/contracts/{id}/activate` với `{version}` (việc 9; mục "Kích hoạt" của `leasing-service.md`) trả hợp đồng đầy đủ kèm `firstReceivable{receivableId, dueDate, totalVnd, lines}`. Dòng kiểm tra lịch (việc 11): `GET /v1/units/{id}/availability?from=&to=` (`to` trống là không thời hạn) trả `{available, conflicts[{from, to}], freeFrom}`: `available false` thì dòng chuyển màu lỗi và nêu khoảng chồng, `freeFrom` là ngày phòng trống sớm nhất từ ngày bắt đầu (null khi một hợp đồng không thời hạn đang giữ). `conflicts` chưa kèm khách hay hợp đồng; muốn nêu thì gọi `GET /v1/units/{id}/occupancy`. Tệp hợp đồng (việc 11): `POST /v1/contracts/{id}/attachments` rồi tải lên, báo xong; `GET /v1/contracts/{id}/attachments` liệt kê (loại: hợp đồng đã ký, phụ lục, khác; ngày; người tải). Tạo tệp từ mẫu (kế hoạch 2e, việc 6; `leasing-service.md`, mục "Mẫu hợp đồng và sinh tệp hợp đồng"): `POST /v1/contracts/{id}/document` trả thân nhị phân DOCX (không phải JSON; gửi `Accept: */*` hoặc kiểu DOCX), tiêu đề `Content-Disposition: attachment` có tên ASCII và tên UTF-8 (`filename*`), `Cache-Control: no-store`. Lỗi: cơ sở chưa có mẫu 409 `TEMPLATE_NOT_FOUND` (nút nên mờ kèm câu "Cơ sở chưa có mẫu hợp đồng, quản trị tải ở màn Cài đặt"; biết trước bằng `GET /v1/properties/{id}/contract-template`, 404 khi chưa có); hợp đồng đã hủy 409 `CONTRACT_CANCELLED`; mẫu đã lưu không còn dùng được 409 `TEMPLATE_INVALID` (hiện `detail`); nhiều người sinh cùng lúc 503 `DOCUMENT_BUSY` (thử lại sau vài giây). Giá thuê in là giá tại ngày bắt đầu; các khoản phí in đơn giá hiện hành đã tính ghi đè. Chưa có: giao diện.

## Điểm còn mở

- (Đã trả lời, Q-39) Nhân viên sửa được phí và lịch đóng tiền cho riêng hợp đồng khi còn nháp; trên hợp đồng đang chạy chỉ quản trị.
- Ghi đè "đổi kiểu tính" (mục 7.3) chưa có trong mô hình: ghi đè chỉ đổi số lượng, đơn giá, hoặc bỏ khoản.
- Chưa vẽ biểu mẫu sửa lịch đóng tiền và trạng thái sau khi sửa: dòng tóm tắt của lịch riêng, khối "Hóa đơn đầu sẽ tạo" cho hợp đồng trả sau (chỉ còn dòng cọc) và cho hợp đồng đóng theo ngày bắt đầu (trọn tháng đầu), và câu chú thích dưới khối đó (đang ghi "hóa đơn kỳ 12 (phát hành 26/12)").
- Dòng chữ nhỏ "Ví dụ khác: hạn đóng ngày 10 hằng tháng theo ngày bắt đầu hợp đồng" ứng với hợp đồng mẫu bắt đầu 10/12. Tổ hợp "đóng theo ngày bắt đầu, tháng dương lịch" không còn được phép (Q-01: hạn đóng theo ngày bắt đầu luôn đi với tháng tiền thuê tính từ ngày bắt đầu); xem [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md) điểm còn mở 9.
- Ngày bắt đầu ở quá khứ: màn này có chặn không, hay bắt dùng Nhập hợp đồng đang chạy (đề xuất: cảnh báo và trỏ sang màn nhập).
- Chọn khách đã có trong hệ thống (khách cũ quay lại) chưa vẽ; màn phác chỉ có nhập mới. API hợp đồng nhận `tenantId` của khách đã có, nên giao diện nhập mới thì tạo khách trước rồi mới lưu nháp.
- Nút "Hủy hợp đồng nháp" chưa vẽ (API đã có).
- Giá trị các ô Email, Ngày sinh, Quốc tịch để dạng `[...]`; trường nào bắt buộc chưa quyết (đề xuất: họ tên, điện thoại, số giấy tờ).
- Hóa đơn đầu phải thu đủ trước khi giao phòng hay không: bản thiết kế chỉ nói "cọc thu trước khi khách vào", không nói hệ thống có chặn lập biên bản nhận phòng khi chưa thu.
- Dòng Gửi xe ghi đơn giá theo xe trong khi kiểu tính là "cố định mỗi tháng"; số xe đăng ký lưu ở đâu chưa có trong mô hình dữ liệu.
