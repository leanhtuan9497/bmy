# Tài liệu nghiệp vụ BMY

Mỗi nghiệp vụ một tệp, để người bảo trì hiểu hệ thống làm gì, theo trình tự nào, và phải giữ những quy tắc nào. Tài liệu này sắp xếp lại bản thiết kế theo trình tự làm việc và thêm phần ngoại lệ, kiểm thử, điểm còn mở. Nó **không thay** bản thiết kế.

- Nguồn sự thật: [bản thiết kế](../superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md). Khi tài liệu này và bản thiết kế lệch nhau, bản thiết kế đúng; sửa tài liệu này.
- Quyết định cho dịch vụ Cho thuê: [tài liệu quyết định ngày 2026-11-29](../superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md), 50 mục Q-01 đến Q-50. Nó thắng bản thiết kế ở chỗ hai bên khác nhau. Ngày 2026-11-29 chủ dự án đã duyệt mười quyết định ở mục 1 của tài liệu đó (Q-02, Q-05, Q-07, Q-11, Q-16, Q-20, Q-21, Q-23, Q-24, Q-25, Q-39); các tệp nghiệp vụ đã được sửa theo cả 50 mục, mỗi chỗ ghi mã Q.
- Số liệu ví dụ: [dữ liệu mẫu](../man-hinh/du-lieu-mau.md). Tài liệu nghiệp vụ chỉ trỏ tới, không chép bảng.
- Màn hình: thư mục [`../man-hinh/`](../man-hinh/).
- Lý do đằng sau nhiều quyết định: [nghiên cứu vận hành](../research/2026-11-25-nghien-cuu-van-hanh-cho-thue-luu-tru.md).

Trạng thái: viết ngày 2026-11-28, khi chưa có dòng mã nào; sửa ngày 2026-11-29 theo tài liệu quyết định. Sau mỗi kế hoạch xây xong, cập nhật tệp liên quan theo tên và hành vi thật trong mã.

## Mục lục

| # | Nghiệp vụ | Một dòng |
|---|---|---|
| 01 | [Khách mới vào](01-khach-moi-vao.md) | Tạo khách, hợp đồng nháp, kích hoạt, hóa đơn đầu, biên bản nhận phòng, tạm trú |
| 02 | [Nhập hợp đồng đang chạy](02-nhap-hop-dong-dang-chay.md) | Đưa hợp đồng có từ trước vào hệ thống kèm cọc, chỉ số, nợ mở đầu; không thu lại cọc |
| 03 | [Chu kỳ hàng tháng](03-chu-ky-hang-thang.md) | Đọc đồng hồ, chốt kỳ, tính, hóa đơn nháp, phát hành, nhắc, quá hạn; hóa đơn của hợp đồng có lịch đóng tiền riêng |
| 04 | [Thu tiền và đối soát](04-thu-tien-va-doi-soat.md) | Mã QR, nạp sao kê, quy tắc khớp, gán tay, ghi tay, trả thiếu, trả thừa, chống trùng |
| 05 | [Gia hạn và tăng giá](05-gia-han-va-tang-gia.md) | Lùi ngày kết thúc, thêm giai đoạn giá, cảnh báo hợp đồng còn 30 ngày |
| 06 | [Trả phòng và xử lý cọc](06-tra-phong-va-xu-ly-coc.md) | Báo trả phòng, biên bản, quyết toán, chờ xử lý cọc, hoàn cọc, kết thúc |
| 07 | [Việc cần chú ý và tổng quan](07-viec-can-chu-y-va-tong-quan.md) | Danh sách việc tự mở tự đóng; số phòng, tiền đã thu, công nợ, tuổi nợ, tỷ lệ thu |
| 08 | [Sự cố và bảo trì](08-su-co-va-bao-tri.md) | Khách báo sự cố qua đường link, giao việc, theo dõi, chi phí sửa (phần 1b) |
| 09 | [Chi phí](09-chi-phi.md) | Ghi khoản chi theo phòng hoặc cơ sở, có chứng từ, có bút toán |
| 10 | [Tài sản và chủ nhà](10-tai-san-va-chu-nha.md) | Chủ nhà, cơ sở, phòng, đồ đạc, quyền sửa, ngừng dùng, phát lại toàn bộ |
| 11 | [Cấu hình phí và lịch nhắc](11-cau-hinh-phi-va-lich-nhac.md) | Năm kiểu tính phí, bậc thang, ghi đè theo hợp đồng, ngày đọc đồng hồ, lịch đóng tiền (mặc định ở cơ sở, sửa riêng theo hợp đồng), lịch nhắc, mẫu hợp đồng |
| 12 | [Sửa sai và ghi đảo](12-sua-sai-va-ghi-dao.md) | Tính lại trước và sau phát hành, ghi đảo hóa đơn, hủy ghi nhận thu tiền, sổ cái chỉ thêm |

Lịch phòng dạng dòng thời gian (11b mục 2) không có tệp riêng: nó chỉ là cách xem lịch chiếm chỗ. Quy tắc chống chồng lịch nằm ở 01, 05, 06.

## Nghiệp vụ nào đụng dịch vụ nào

**C** = dịch vụ giữ dữ liệu và quy tắc chính · **x** = tham gia (nghe sự kiện rồi làm việc của mình, hoặc phát sự kiện) · **s** = chỉ cập nhật bản sao · trống = không liên quan

| Nghiệp vụ | Tài sản | Cho thuê | Tài chính | Thông báo | Bảo trì |
|---|---|---|---|---|---|
| 01 Khách mới vào | s | C | x | x | s |
| 02 Nhập hợp đồng đang chạy | s | C | x | s | s |
| 03 Chu kỳ hàng tháng | | C | C | x | |
| 04 Thu tiền và đối soát | | | C | x | |
| 05 Gia hạn và tăng giá | s | C | | x | s |
| 06 Trả phòng và xử lý cọc | s | C | C | x | s |
| 07 Việc cần chú ý và tổng quan | | x | x | C | x |
| 08 Sự cố và bảo trì | | x | x | x | C |
| 09 Chi phí | | | C | | x |
| 10 Tài sản và chủ nhà | C | s | s | s | s |
| 11 Cấu hình phí và lịch nhắc | | C | x | x | |
| 12 Sửa sai và ghi đảo | | x | C | x | |

Cổng (`gateway`) nằm trước mọi nghiệp vụ. Ba nghiệp vụ có đường công khai không cần đăng nhập (`/public/**`): xem hóa đơn (03, 04), báo sự cố và xem trạng thái sự cố (08).

Thứ tự xây theo CLAUDE.md: Tài sản (kế hoạch 1) → Cho thuê → Tài chính → Thông báo → Bảo trì. Vì vậy mỗi nghiệp vụ chỉ chạy trọn khi dịch vụ cuối cùng trong hàng của nó có mặt; dịch vụ ra sau gọi "phát lại toàn bộ" ở các dịch vụ nó nghe (6.5).

## Cách đọc một tệp nghiệp vụ

Mọi tệp cùng một khung: Mục đích · Ai tham gia · Khi nào bắt đầu, khi nào xong · Các bước · Sơ đồ trạng thái · Quy tắc phải giữ · Sự kiện giữa các dịch vụ · Ngoại lệ và sửa sai · Ví dụ trong dữ liệu mẫu · Kiểm thử cần có · Màn hình liên quan · Điểm còn mở.

### Nhãn của quy tắc

Mỗi quy tắc ghi số mục của bản thiết kế và một nhãn, đúng như bản thiết kế ghi:

- **(đã chốt):** chủ dự án đã quyết. Không mở lại nếu chủ dự án không yêu cầu.
- **(đề xuất):** lựa chọn của người viết bản thiết kế; chủ dự án chưa xác nhận riêng, có thể sửa.
- **(không nhãn):** bản thiết kế không ghi nhãn cho câu đó. Cả bản thiết kế đã được duyệt chung ngày 2026-11-25, nên coi như được chấp nhận nhưng chưa được hỏi riêng.
- **(không nhãn; mục có sửa 28/11):** câu nằm trong một mục được sửa ngày 2026-11-28 sau vòng rà soát (6.3, 6.5, 6.6, 6.8, 7.2, 7.4, 8.1, 8.5, 10, 12). Các chỗ sửa đó là đề xuất, chủ dự án chưa duyệt riêng; bản thiết kế không đánh dấu câu nào là câu được sửa.
- **(Q-xx; chủ dự án duyệt 29/11):** quy tắc lấy từ một trong mười quyết định chủ dự án đã duyệt ngày 2026-11-29. Ngang mức đã chốt.
- **(Q-xx; quyết định 29/11):** quy tắc lấy từ một mục của tài liệu quyết định mà nhóm xây chọn mặc định; chủ dự án chưa duyệt riêng và chưa phản đối. Ngang mức đề xuất: xây theo được, chủ dự án đổi được.

Trong mục **Điểm còn mở**:

- Điểm bắt đầu bằng "**Đã chốt (Q-xx…)**" đã có lời đáp trong tài liệu quyết định và **là quy tắc**; phần các bước, quy tắc, ngoại lệ, kiểm thử của tệp đã được sửa theo. Điểm được giữ lại, đúng số thứ tự cũ, vì tài liệu quyết định trỏ tới nó (viết `03#17` là tệp `03-…`, điểm 17). Không đánh số lại.
- Ở các điểm còn lại, "(đề xuất)" là đề xuất của người viết tài liệu nghiệp vụ này, cho những chỗ bản thiết kế im lặng. Chúng **chưa phải quy tắc**; phần lớn thuộc Tài chính, Thông báo, Bảo trì và sẽ được chốt ở kế hoạch của dịch vụ đó. Không xây theo chúng khi chưa được chủ dự án đồng ý.

### Tên sự kiện

Tên sự kiện giữ nguyên tiếng Việt như bảng ở mục 6.5 của bản thiết kế. Từ 2026-11-29, Cho thuê phát bốn sự kiện (Q-34, Q-36): "Hợp đồng được tạo, sửa" (`leasing.contract.upserted.v1`), "Khoản phải thu đã tính" (`leasing.receivable.calculated.v1`; ba loại: hóa đơn đầu, kỳ, quyết toán), "Kỳ được mở, chốt" (`leasing.billing-period.upserted.v1`), "Số dư mở đầu được tạo, sửa" (`leasing.opening-balance.upserted.v1`). Các tên cũ "Hợp đồng có hiệu lực, kèm các khoản của hóa đơn đầu", "Khoản phải thu của kỳ đã chốt", "Quyết toán trả phòng đã chốt", "Tạm trú đã đăng ký", "Hợp đồng sắp hết hạn", "Đến ngày đọc đồng hồ / kỳ đã chốt" không còn dùng. Tên kỹ thuật của các dịch vụ khác do kế hoạch xây đặt; khi có, thêm vào bảng sự kiện của từng tệp. Sự kiện *in nghiêng* là sự kiện bản thiết kế có nhắc ở phần lời nhưng bảng 6.5 không liệt kê, hoặc chưa có và được đề xuất thêm.

### Quy ước chung dùng trong mọi tệp

- "Kỳ tháng N" là kỳ đọc đồng hồ chốt ngày 25 tháng N; hóa đơn gọi theo kỳ, không theo tháng tiền thuê. Với lịch đóng tiền mặc định (trả trước, tháng dương lịch), hóa đơn kỳ 11/2026 thu tiền thuê tháng 12.
- Kỳ đọc đồng hồ thuộc cơ sở; lịch đóng tiền thuộc hợp đồng (7.2b). Lịch đóng tiền gồm ba lựa chọn: kiểu lịch (ngày cố định đi với tháng tiền thuê dương lịch, hoặc theo ngày bắt đầu hợp đồng đi với tháng tiền thuê tính từ ngày bắt đầu), tiền thuê trả trước hoặc trả sau, và ngày phát hành trong tháng (1–28). Chỉ có bốn tổ hợp: hai kiểu lịch nhân với trả trước, trả sau (Q-01; quyết định 29/11). Lịch lưu ngày phát hành, không lưu "số ngày trước hạn" (Q-02; chủ dự án duyệt 29/11). Cơ sở giữ bộ mặc định (ngày cố định, hạn ngày 5, trả trước, phát hành ngày 26), hợp đồng sửa riêng được. Việc đây là một cài đặt đã được chủ dự án chốt ngày 2026-11-28. Ví dụ trong các tệp dùng bộ mặc định, trừ khi ghi khác.
- Từ dùng chung với tài liệu quyết định: **bản tính** là kết quả Cho thuê tính cho một hợp đồng, gửi sang Tài chính để thành một hóa đơn (ba loại: hóa đơn đầu, hóa đơn kỳ, quyết toán); **T** là ngày cuối cùng mà tiền thuê của hợp đồng đã nằm trong một bản tính; **tháng tiền thuê** là khoảng ngày mà một lần tiền thuê trọn tháng trả cho.
- Mọi hóa đơn kỳ được tính lúc chốt kỳ, bất kể lịch đóng tiền; hóa đơn của hợp đồng có lịch riêng nằm ở dạng nháp đến ngày phát hành của nó (Q-05; chủ dự án duyệt 29/11).
- Tiền: đồng, số nguyên. Ngày nghiệp vụ theo `Asia/Ho_Chi_Minh`.
- Các dịch vụ không gọi HTTP lẫn nhau; mọi phối hợp đi qua sự kiện trên RabbitMQ, ghi qua bảng chờ gửi cùng giao dịch với dữ liệu. Bên nhận chịu được sự kiện trùng và sai thứ tự.
- Cho thuê tính "khách nợ gì và vì sao", kể cả hóa đơn đầu và quyết toán. Tài chính giữ hóa đơn, thanh toán, cọc, chi phí, sổ cái, và không biết quy tắc tính giá.
- "Người vận hành" là quản trị hoặc nhân viên. Chỗ nào chỉ quản trị làm được thì ghi rõ "quản trị".

## Điểm còn mở chung

Nêu ở đây một lần; từng tệp nhắc lại phần liên quan đến mình.

1. **Đã chốt: cách tổ chức lịch đóng tiền (7.2b).** Ngày phát hành là một ngày cố định trong tháng, không còn "trước hạn 9 ngày" (Q-02; chủ dự án duyệt 29/11). Mọi hóa đơn kỳ được tính lúc chốt kỳ và phát hành từ ngày phát hành của nó (Q-05; chủ dự án duyệt 29/11). Các điểm sau do nhóm xây chọn mặc định (quyết định 29/11): bốn tổ hợp được phép (Q-01), ngày bắt đầu 29–31 (Q-03), tháng tiền thuê nào thuộc kỳ nào (Q-04), đổi lịch trên hợp đồng đang chạy, kể cả trả trước sang trả sau (Q-08), lịch của hợp đồng nhập (Q-09), hóa đơn đầu của từng tổ hợp (Q-13), phí cố định theo tháng dương lịch (Q-14).
2. **Bảng sự kiện 6.5: phần của Cho thuê đã chốt** (Q-34, Q-36; quyết định 29/11): bốn sự kiện, có sự kiện số dư mở đầu cho hợp đồng nhập. **Còn mở**, để kế hoạch của dịch vụ tương ứng chốt: sự kiện của Bảo trì, sự kiện ghi đảo hóa đơn và thanh toán, sự kiện đóng việc "cần đối soát". Chi tiết ở 04, 07, 08, 12.
3. **Đã chốt: cách làm tròn và cách đếm ngày** khi chia theo ngày: đếm cả ngày đầu lẫn ngày cuối, nhân trước chia sau, làm tròn nửa lên từng dòng (Q-11; chủ dự án duyệt 29/11).
4. **Đã chốt: hợp đồng đã báo trả phòng và trả phòng trước hạn.** Khách ra trong tháng đã tính tiền thuê thì không có hóa đơn kỳ, mọi khoản dồn vào quyết toán (Q-23); hệ thống không tự phạt, không tự hoàn tiền thuê, người vận hành tự thêm dòng (Q-24). Cả hai chủ dự án duyệt 29/11.
5. **Tên ngân hàng và tệp sao kê mẫu**: cần trước kế hoạch 3 (04).
6. **Pháp lý chưa xác minh** (mục 10 của bản thiết kế): thuế cho thuê, hóa đơn điện tử, giá điện cho người thuê, giữ tiền hộ chủ nhà, dữ liệu cá nhân, tạm trú cho người nước ngoài.
7. Các chỗ sửa ngày 2026-11-28 trong bản thiết kế chưa được chủ dự án duyệt riêng. Trong tài liệu quyết định ngày 2026-11-29, mười một mục ứng với bảng mục 1 đã được duyệt; ba mươi chín mục còn lại là mặc định của nhóm xây, chưa được duyệt riêng.
8. **Số liệu P.201 trong dữ liệu mẫu đang được sửa** theo Q-16 (điện tính riêng từng kỳ: 610.000 ₫ thay cho 645.000 ₫). Các số kéo theo của P.201 trong tài liệu nghiệp vụ (ở [06](06-tra-phong-va-xu-ly-coc.md)) được sửa cùng đợt với dữ liệu mẫu.

## Khi nào sửa tài liệu này

- Bản thiết kế đổi: sửa tệp nghiệp vụ liên quan trong cùng lần thay đổi.
- Một điểm còn mở được chốt: ghi quy tắc vào "Quy tắc phải giữ" (và sửa các bước, ngoại lệ, kiểm thử liên quan) **sau khi** bản thiết kế hoặc tài liệu quyết định đã ghi nhận, kèm số mục hoặc mã Q. Điểm đó ở lại mục "Điểm còn mở" với nội dung "Đã chốt: …", giữ nguyên số thứ tự; không xóa, không đánh số lại.
- Một kế hoạch xây xong: thêm tên kỹ thuật của sự kiện, đường dẫn API, tên lớp kiểm thử tương ứng với mục "Kiểm thử cần có".
- Thêm nghiệp vụ mới (phần 2: ngắn hạn; phần 3: chủ nhà): thêm tệp đánh số tiếp, giữ nguyên khung, cập nhật hai bảng ở trên.
