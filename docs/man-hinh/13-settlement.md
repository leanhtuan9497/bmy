# 13. Quyết toán trả phòng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Settlement.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (quyết toán, trạng thái hợp đồng, các bước), Tài chính (hóa đơn cuối, cọc, số dư trả thừa, phiếu xử lý cọc) |
| Nghiệp vụ liên quan | [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30; P.201, quyết toán đã chốt, chưa hoàn cọc (`du-lieu-mau.md`, mục 7) |

## Mục đích

Màn này dẫn người vận hành qua phần tiền của việc trả phòng: xem các khoản khách còn phải trả, chốt quyết toán, rồi xử lý cọc. Ở thời điểm của dữ liệu mẫu, quyết toán đã chốt và việc còn lại là ghi nhận đã hoàn cọc. Thanh bước cho thấy phòng đã trống và hợp đồng đang chờ gì, để không ai tưởng phòng còn bị giữ vì chưa hoàn cọc.

## Mở từ đâu, đi tới đâu

- Mở từ: việc "cọc chờ hoàn" ở Tổng quan; thao tác "Hoàn cọc" ở Danh sách hợp đồng; nút "Sang quyết toán" ở Biên bản trả phòng.
- Đi tới: Chi tiết hóa đơn (`InvoiceDetail`, "Xem hóa đơn cuối"); Biên bản trả phòng (`Handover`, liên kết ở dòng tiêu đề).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng, khách, thời hạn hợp đồng, biên bản trả phòng | Cho thuê | |
| Dòng trạng thái: hợp đồng chờ xử lý cọc, phòng trống từ ngày nào | Cho thuê: trạng thái hợp đồng, dòng lịch đã đóng | |
| Thanh 5 bước kèm ngày hoàn thành | Cho thuê (bước 1–3, 5), Tài chính (bước 4) | Báo trả phòng · Biên bản và chỉ số cuối · Chốt quyết toán · Xử lý cọc · Kết thúc hợp đồng |
| Các khoản còn phải trả: điện, nước, phí dịch vụ, bồi thường, tiền thuê | Trước khi chốt: Cho thuê tính. Sau khi chốt: các dòng của hóa đơn cuối ở Tài chính | Điện, nước: mỗi kỳ chưa lên hóa đơn một nhóm dòng, đoạn từ lần đọc gần nhất đến ngày ra một nhóm riêng (Q-16). Mỗi dòng kèm tên kỳ hoặc "đoạn cuối", lượng dùng, chỉ số đầu, cuối và khoảng ngày |
| Trước khi chốt: các dòng, tổng, cọc, gợi ý hoàn, điều kiện còn chặn, cảnh báo không chặn, dòng nhập tay | Cho thuê: `GET /api/leasing/v1/contracts/{id}/settlement` (`lines`, `totalVnd`, `depositVnd`, `refundHint`, `blockers`, `warnings`, `manualLines`; `closed` sai) | Xem trước tính tại chỗ, không ghi. `refundHint` có khi tiền thuê đã tính qua ngày ra: "đã thu đến T, N ngày chưa ở, chia theo ngày là Y ₫". Y tính theo giá ghi trên từng dòng tiền thuê đã thu (Q-24; phán quyết R5). Sau khi chốt, cùng đường trả bản tính đã lưu (`closed` đúng) kèm `needsRecalc`: đúng khi dữ liệu quyết toán đã dùng (dòng nhập tay, chỉ số) bị sửa sau khi chốt; màn hiện nhắc "Quyết toán cần tính lại" và nút tính lại cho quản trị (kế hoạch 2d việc 7, vòng sửa 1) |
| Mã hóa đơn cuối, tổng còn phải trả | Tài chính: hóa đơn cuối | |
| Dòng "Quyết toán đã chốt ngày ..." | Cho thuê | Thay cho nút thêm khoản phát sinh |
| Xử lý tiền cọc: cọc đang giữ, trừ các khoản, số dư trả thừa, số hoàn cho khách | Tài chính: cọc, số dư trả thừa, phiếu xử lý cọc (mục 7.4) | |
| Hình thức hoàn | Người dùng chọn | Chuyển khoản hoặc tiền mặt |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Thêm khoản phát sinh | Chỉ khi hợp đồng còn "có hiệu lực" (`POST /api/leasing/v1/contracts/{id}/one-off-charges`; hợp đồng đã báo trả: 409 `CONTRACT_NOT_ACTIVE`). Khoản đã thêm trước khi báo trả mà chưa lên hóa đơn kỳ nào thì quyết toán tự thu. Sau khi báo trả, khoản mới nhập thành dòng nhập tay loại điều chỉnh (`ADJUSTMENT`, bắt buộc lý do) hoặc bồi thường (`DAMAGE`) (trạng thái này chưa vẽ) | Xem "Quy tắc và kiểm tra" | ADMIN, STAFF |
| Chốt quyết toán | Hợp đồng đã báo trả, `blockers` rỗng (trạng thái này chưa vẽ) | `POST /api/leasing/v1/contracts/{id}/settlement/close` `{version}` (kế hoạch 2d việc 7): kiểm lại mọi điều kiện chặn; còn thì 409 `SETTLEMENT_NOT_READY` kèm `errors[{code, message}]` (hiện từng dòng như `blockers`). Được: trả hợp đồng ở trạng thái "chờ xử lý cọc" và `settlement{receivableId, totalVnd, lines}`; màn chuyển sang trạng thái đã chốt | ADMIN, STAFF |
| Thêm, sửa, xóa dòng nhập tay (bồi thường, hoàn, phạt, điều chỉnh) | Hợp đồng đã báo trả, quyết toán chưa chốt. Sau khi chốt (hợp đồng chờ xử lý cọc): chỉ quản trị, rồi tính lại quyết toán | `POST /api/leasing/v1/contracts/{id}/settlement/lines`, `PUT`/`DELETE /api/leasing/v1/settlement-lines/{id}` (kế hoạch 2d việc 6). "Thêm dòng hoàn" điền sẵn số âm của gợi ý hoàn, sửa được. Sau khi chốt, bản tính quyết toán bị đánh dấu "cần tính lại" | ADMIN, STAFF; sau khi chốt chỉ ADMIN |
| Tính lại quyết toán | Quyết toán đã chốt, hợp đồng chưa kết thúc (đã kết thúc: 409 `SETTLEMENT_CLOSED`, phán quyết R8); bắt buộc lý do | `POST /api/leasing/v1/receivables/{id}/recalculate` `{reason}` (kế hoạch 2d việc 7). Khác trước thì số lần tính tăng một và Tài chính nhận bản mới | Chỉ ADMIN |
| Xem hóa đơn cuối | Quyết toán đã chốt | Mở Chi tiết hóa đơn | ADMIN, STAFF |
| Ghi nhận đã hoàn cọc | Hợp đồng chờ xử lý cọc; cọc còn dư sau khi trừ | Tài chính ghi biến động hoàn cọc và bút toán, phát sự kiện "cọc đã xử lý xong"; Cho thuê chuyển hợp đồng sang đã kết thúc | ADMIN, STAFF |
| Ghi nhận khách đã đóng | Cọc không đủ (trạng thái này chỉ có dòng chú thích) | Tài chính ghi thanh toán phần thiếu, rồi như trên | ADMIN, STAFF |
| Gửi bảng quyết toán cho khách | Quyết toán đã chốt | Gửi email nếu khách có email, hoặc cho sao chép nội dung để tự gửi (đề xuất, theo cách làm ở mục 8.2) | ADMIN, STAFF |
| Sửa quyết toán đã chốt | Chỉ bằng ghi đảo hóa đơn cuối | Xem nghiệp vụ Sửa sai và ghi đảo | Chỉ ADMIN (mục 6.6) |

## Quy tắc và kiểm tra

- Cho thuê tính quyết toán: điện nước đến ngày ra, tiền thuê chia theo ngày nếu tháng cuối không trọn, bồi thường nhập tay (mục 8.5, bước 3).
- Điện nước của quyết toán chia theo kỳ: mỗi kỳ đã đọc mà chưa lên hóa đơn là một nhóm dòng riêng; đoạn từ lần đọc gần nhất đến chỉ số ngày ra là một nhóm riêng. Bậc thang tính riêng cho từng nhóm với ngưỡng đầy đủ, không cộng dồn lượng dùng giữa các nhóm và không chia ngưỡng theo ngày (quyết định Q-16 trong `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md`, chủ dự án duyệt 29/11/2026; mục 8.2). Khoản một giá (nước) cũng tách dòng theo nhóm, tổng tiền không đổi.
- Tổng còn phải trả bằng tổng mọi dòng; số điện không được tính lại trên tổng lượng dùng của cả khoảng.
- Dòng nhập tay: bồi thường và phạt là số dương; hoàn là số âm; điều chỉnh khác 0. Hoàn, phạt, điều chỉnh bắt buộc lý do. Bồi thường có thể gắn một hạng mục của biên bản. Sai thì báo lỗi 400 `SETTLEMENT_LINE_INVALID`. Số tiền mỗi dòng tối đa ±1.000.000.000.000 ₫ (400 `VALIDATION_FAILED`). Quyết toán đã chốt: nhân viên nhận 403 `FORBIDDEN`, quản trị sửa được (hợp đồng đang chờ xử lý cọc); hợp đồng đã kết thúc thì 409 `SETTLEMENT_CLOSED`. Hủy báo trả xóa mọi dòng nhập tay (đề xuất, phán quyết R7).
- Tổng có thể âm, ví dụ khi đã thêm dòng hoàn. Khi đó Tài chính hoàn thêm phần này cùng với cọc (đề xuất; cách Tài chính xử lý tổng âm chốt ở kế hoạch 3).
- Nút chốt chỉ bật khi `blockers` rỗng. Mỗi điều kiện chặn hiện một dòng, theo đúng `message`:
  - `HANDOVER_NOT_LOCKED`: chưa có biên bản trả phòng đã khóa.
  - `MOVE_OUT_READING_MISSING`: thiếu chỉ số trả phòng của một đồng hồ.
  - `PERIOD_RECEIVABLE_NOT_ISSUED`: còn hóa đơn kỳ chưa phát hành.
  - `OPEN_PERIOD_HAS_READING`: kỳ đang mở đã có chỉ số của hợp đồng (bất kể ngày đọc, đợt sửa sau rà soát toàn nhánh 2d), phải chốt kỳ đó trước.
  - `READING_ORDER_INVALID`: chỉ số trả phòng (hay chỉ số kỳ chưa lên hóa đơn) nhỏ hơn mốc trước (kế hoạch 2d việc 7, đề xuất).
  - `RATE_MISSING_AT_MOVE_OUT`: đoạn cuối có lượng dùng mà chưa có đơn giá tại ngày ra (việc 7, đề xuất).
  - `READING_CHAIN_BROKEN`: chỉ số của một đồng hồ không nối liền giữa các kỳ chưa lên hóa đơn và đoạn cuối (việc 7, phán quyết R6, đề xuất).
  - Khi có một trong ba mã cuối, màn không có dòng nào (tổng 0) vì không tính được; sửa chỉ số hoặc đơn giá rồi xem lại.
- Cảnh báo không chặn (`warnings`, cùng dạng `{code, message}`; phán quyết R11, mặc định của nhóm xây): hiện một dòng nhắc phía trên nút chốt, nút chốt vẫn bật.
  - `PERIOD_RECEIVABLE_NEEDS_RECALC`: hóa đơn kỳ (nêu tháng) đã phát hành nhưng cần tính lại vì dữ liệu nó dùng đã đổi, ví dụ hóa đơn kỳ 11 thu phí tháng 11 trọn 300.000 rồi khách báo trả ra 28/11 (phí đúng 280.000). Quyết toán không tự sửa hóa đơn kỳ: quản trị tính lại hóa đơn đó (kèm lý do) hoặc người vận hành thêm dòng điều chỉnh.
- Hủy báo trả (ở màn hợp đồng) bị từ chối khi biên bản trả phòng đã khóa (409 `NOTICE_HAS_LOCKED_HANDOVER`); hủy được thì chỉ số trả phòng bị bỏ, biên bản trả phòng còn nháp được giữ để lần báo trả sau dùng lại (phán quyết R10, đề xuất).
- Khi chốt, trong cùng một giao dịch: Cho thuê lưu bản tính quyết toán (kể cả khi không có dòng nào, tổng 0), đóng dòng lịch ở ngày ra, chuyển hợp đồng sang "chờ xử lý cọc", phát sự kiện hợp đồng và "khoản phải thu đã tính" loại quyết toán. Phòng trống từ hôm sau, không chờ hoàn cọc (mục 8.5, bước 4). Khoản phát sinh đã lên quyết toán không sửa, không xóa được nữa.
- Tài chính tạo hóa đơn cuối và phiếu xử lý cọc: cọc trừ số còn nợ và bồi thường, còn lại hoàn cho khách, hoặc khách đóng thêm nếu thiếu (mục 8.5, bước 5).
- Hợp đồng chỉ sang "đã kết thúc" khi Cho thuê nhận sự kiện "cọc đã xử lý xong" từ Tài chính (mục 8.5, bước 6).
- Số dư trả thừa của hợp đồng được hoàn cùng với cọc (mục 7.4).
- Hóa đơn đã phát hành không sửa, không xóa; chỉ hủy bằng ghi đảo (mục 7.4). Vì vậy sau khi chốt không còn nút thêm khoản.
- Nhân viên không ghi đảo sổ (mục 6.6).
- Cọc là nợ phải trả, không phải doanh thu; mỗi biến động (nhận, trừ, hoàn) sinh bút toán trong cùng giao dịch (mục 7.4).
- Việc "cọc chờ hoàn" nằm trong danh sách cần chú ý cho đến khi ghi nhận xong (mục 8.6).

## Trạng thái lỗi và trống

- Chưa có biên bản trả phòng đã ký: màn dừng ở bước 2, không cho chốt (đề xuất). API báo trong `blockers` (`HANDOVER_NOT_LOCKED`).
- Hợp đồng chưa báo trả: API trả 409 `CONTRACT_NOT_NOTICE_GIVEN`; màn không mở được quyết toán.
- Sau khi chốt mà Tài chính chưa kịp tạo hóa đơn cuối (sự kiện đến chậm vài giây): khối xử lý cọc ghi "đang tạo hóa đơn cuối", nút ghi nhận tạm khóa (đề xuất).
- Cọc không đủ: khối bên phải đổi thành "Khách phải đóng thêm" và nút "Ghi nhận khách đã đóng" (mới có chú thích, chưa vẽ).
- Số hoàn bằng 0: nút thành "Xác nhận không phải hoàn" (đề xuất).
- Bấm ghi nhận hai lần hoặc dịch vụ trả lời chậm: không được ghi hai lần hoàn cọc.
- Không đủ quyền (nhân viên muốn sửa sau khi chốt): ghi rõ cần quản trị ghi đảo.
- Bấm chốt mà dữ liệu vừa đổi (người khác chốt kỳ, phát hành, sửa hợp đồng): 409 `SETTLEMENT_NOT_READY` với danh sách điều kiện, hoặc 409 `CONCURRENT_UPDATE` khi phiên bản hợp đồng đã đổi; màn tải lại quyết toán. Bấm chốt hai lần: lần sau nhận 409, chỉ có một quyết toán.

## Điểm còn mở

- Màn phác chỉ vẽ trạng thái sau khi chốt. Trạng thái trước khi chốt (thêm khoản phát sinh, nút "Chốt quyết toán") và trạng thái cọc không đủ chưa vẽ.
- Trừ cọc vào hóa đơn cuối xảy ra lúc nào: sổ cái mẫu (`du-lieu-mau.md`, mục 12) ghi trừ cọc ngay lúc chốt, trước khi hoàn. Mục 8.5 không nói rõ; cần chốt để hóa đơn cuối không hiện là "còn nợ" trong những ngày chờ hoàn cọc.
- Hóa đơn cuối đã được cọc trả đủ thì có vào công nợ và tỷ lệ thu không: chưa nói.
- Ghi đảo hóa đơn cuối thì hợp đồng quay về trạng thái nào, dòng lịch có mở lại không: bản thiết kế chưa có luồng này (mục 8.2 chỉ nói về hóa đơn kỳ).
- Ghi nhận hoàn cọc bằng chuyển khoản có khớp với dòng tiền ra trong sao kê không: phần nạp sao kê hiện bỏ qua tiền ra (đề xuất: chưa khớp ở phần 1).
- Khách ra trước hạn hợp đồng: hệ thống không tự tính phạt; nếu có thì nhập thành dòng nhập tay loại phạt (`PENALTY`, kèm lý do) trước khi chốt (Q-24; xem màn 33).
- Câu hỏi cho chủ dự án: khoản phát sinh (`one-off-charges`) chỉ thêm được khi hợp đồng còn "có hiệu lực"; sau khi báo trả, khoản mới (ví dụ thay bóng đèn trong tuần cuối) phải nhập thành dòng điều chỉnh của quyết toán. Có cần cho thêm khoản phát sinh trên hợp đồng đã báo trả không (khi đó nó vào kỳ đang mở và quyết toán tự thu)?
- Câu hỏi cho chủ dự án: cảnh báo `PERIOD_RECEIVABLE_NEEDS_RECALC` có nên thành điều kiện chặn chốt không (R11).
- "Gửi bảng quyết toán cho khách" chưa có trong bản thiết kế; kênh gửi và mẫu nội dung chưa định.
- Liên kết "Xem hóa đơn cuối" trỏ tới màn mẫu Chi tiết hóa đơn, màn đó đang hiện một hóa đơn kỳ khác.
