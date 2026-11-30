# Quyết định trước kế hoạch 2 (leasing-service)

Ngày 2026-11-29. Bổ sung cho [bản thiết kế](2026-11-25-nen-va-cho-thue-dai-han-design.md).

## Mở đầu

Tài liệu này chốt các điểm còn mở mà leasing-service (dịch vụ Cho thuê) và phần thư viện chung nó dùng cần có lời đáp trước khi viết kế hoạch 2.

- **Ai quyết:** nhóm xây chọn mặc định cho cả 50 mục, theo ủy quyền của chủ dự án ngày 2026-11-29 ("ok làm đi"). Cùng ngày, chủ dự án **đã duyệt mười quyết định trong bảng ở mục 1**, ứng với mười một mục Q-02, Q-05, Q-07, Q-11, Q-16, Q-20, Q-21, Q-23, Q-24, Q-25, Q-39. Các mục này mang nhãn **(chủ dự án duyệt 29/11)**, xếp ngang mức "(đã chốt)" của bản thiết kế: không mở lại nếu chủ dự án không yêu cầu. Ba mươi chín mục còn lại giữ nhãn **(quyết định 29/11)**, xếp ngang mức "(đề xuất)": chủ dự án chưa duyệt riêng từng mục và chưa phản đối mục nào, xây theo được, chủ dự án đổi được.
- **Quan hệ với bản thiết kế:** bản thiết kế vẫn là nguồn sự thật. Tài liệu này lấp chỗ nó im lặng hoặc tự mâu thuẫn. Chỗ nào sửa một câu của bản thiết kế thì ghi "**Sửa bản thiết kế:**" kèm số mục. Ngày 2026-11-29, sau khi chủ dự án duyệt bảng ở mục 1, mọi câu "Sửa bản thiết kế" (của mục đã duyệt lẫn mục còn là mặc định) đã được chép vào bản thiết kế, kèm mã Q và đúng nhãn của nó, và các tệp `docs/nghiep-vu/` đã được sửa theo. Nếu còn chỗ nào hai tài liệu khác nhau thì tài liệu này thắng.
- **Không mở lại** quyết định đã chốt trong `CLAUDE.md`.
- **Cách đọc:** bảng ở mục 1 viết cho chủ dự án, không cần đọc mã; đó là mười quyết định đã được duyệt. Mục 2 có từng quyết định (`Q-01`…), mỗi mục gồm: câu hỏi, nguồn (tệp nghiệp vụ và số điểm mở, viết `03#17` là tệp `03-…` điểm còn mở 17), quyết định, lý do, cài đặt hay gắn trong mã, cái giá nếu đổi sau. Quyết định về tiền có ví dụ số lấy từ [dữ liệu mẫu](../../man-hinh/du-lieu-mau.md) khi được.

Từ dùng trong tài liệu:

- **Kỳ N:** kỳ đọc đồng hồ của cơ sở, đọc ngày 25 tháng N (theo dữ liệu mẫu).
- **Tháng tiền thuê:** khoảng ngày mà một lần tiền thuê trọn tháng trả cho (tháng dương lịch, hoặc 16 tháng này đến 15 tháng sau).
- **Bản tính:** kết quả Cho thuê tính cho một hợp đồng, gửi sang Tài chính để thành một hóa đơn. Có ba loại: hóa đơn đầu, hóa đơn kỳ, quyết toán.
- **T (tiền thuê đã tính đến):** ngày cuối cùng mà tiền thuê của hợp đồng đã nằm trong một bản tính.

## 1. Mười quyết định chủ dự án đã duyệt

Chủ dự án đã duyệt cả mười dòng của bảng này ngày 2026-11-29. Đây là mười quyết định ảnh hưởng nhiều nhất đến tiền và đến việc hằng ngày, nên được đưa cho chủ dự án xem trước. Chi tiết từng dòng nằm ở mục Q tương ứng trong mục 2, mang nhãn "(chủ dự án duyệt 29/11)". Cột cuối giữ lại để biết cái giá nếu sau này chủ dự án muốn đổi.

| # | Câu hỏi | Quyết định đã duyệt | Đổi sau tốn gì |
|---|---|---|---|
| 1 | Hóa đơn tháng phát hành ngày nào? | **Ngày cố định trong tháng, mặc định ngày 26** (hạn đóng ngày 5). Không dùng "9 ngày trước hạn", vì cách đó cho ra ngày 24 đến 27 tùy tháng, có tháng trước cả ngày đọc đồng hồ ([Q-02](#q-02)) | Thấp: đổi một cài đặt của cơ sở |
| 2 | Hợp đồng có lịch đóng riêng (ví dụ đóng ngày 16) thì hóa đơn làm lúc nào? | Mọi hóa đơn được tính ngay lúc chốt kỳ; hóa đơn có lịch riêng nằm chờ đến đúng ngày phát hành của nó mới gửi khách ([Q-05](#q-05)) | Trung bình: phải viết lại phần lập hóa đơn |
| 3 | Chia tiền theo ngày thế nào? | Đếm cả ngày vào lẫn ngày ra; tiền tháng × số ngày ở ÷ số ngày của tháng; làm tròn đến đồng, từ 0,5 trở lên làm tròn lên. Ví dụ P.401: 7.000.000 × 22 ÷ 31 = 4.967.742 ₫ ([Q-11](#q-11)) | Thấp trong mã; nhưng hóa đơn cũ không tính lại |
| 4 | Khách trả phòng trước hạn: có tự phạt, tự hoàn tiền thuê đã đóng không? | **Không tự làm gì.** Màn quyết toán hiện số ngày đã trả mà chưa ở và số tiền nếu chia theo ngày; người vận hành tự thêm dòng "hoàn" hoặc "phạt" kèm lý do ([Q-24](#q-24)) | Thấp: thêm quy tắc tự động sau này |
| 5 | Hợp đồng qua ngày kết thúc mà không gia hạn, không báo trả? | Không tự gia hạn, **không thu tiền thuê sau ngày kết thúc**. Hợp đồng nằm trong danh sách cần chú ý "đã hết hạn, chưa xử lý" cho đến khi gia hạn hoặc báo trả; khi đó các tháng còn thiếu được thu bù ([Q-25](#q-25)) | Thấp |
| 6 | Khách ra trong tháng đã đóng tiền thuê (như P.201 ra 30/11): hóa đơn kỳ tháng đó còn lập không? | Không. Điện nước, phí của kỳ đó dồn vào quyết toán, trừ vào cọc ([Q-23](#q-23)) | Thấp |
| 7 | Điện bậc thang khi dồn nhiều tháng vào một lần thu (quyết toán, thu bù) | **Tính riêng từng kỳ**, mỗi kỳ đủ ngưỡng bậc. Khách trả bằng hoặc ít hơn so với gộp. Hệ quả: số điện 645.000 ₫ của P.201 trong dữ liệu mẫu phải tính lại ([Q-16](#q-16)) | Thấp trong mã; phải sửa dữ liệu mẫu ngay |
| 8 | Nhân viên được làm gì? | Được: tạo và kích hoạt hợp đồng, gia hạn, đọc đồng hồ, chốt kỳ, tính lại khi hóa đơn **chưa** gửi khách, báo trả, quyết toán. Không được: đổi giá thuê, đổi phí hay lịch đóng của hợp đồng đang chạy, nhập hợp đồng cũ, tính lại hóa đơn **đã** gửi khách ([Q-39](#q-39)) | Thấp: sửa bảng quyền |
| 9 | Phát hành trễ (chốt kỳ muộn) thì hạn đóng? | Hạn đóng không sớm hơn ngày phát hành cộng 3 ngày ([Q-07](#q-07)) | Thấp |
| 10 | Tăng giá: ngày nào, có thu thêm cọc không? | Giá mới chỉ bắt đầu từ đầu một tháng tiền thuê (ngày 1, hoặc ngày 16 với hợp đồng tính từ ngày 16). Không tự thu thêm cọc; muốn thu thì thêm một khoản "cọc bổ sung" vào hóa đơn kế tiếp ([Q-20](#q-20), [Q-21](#q-21)) | Thấp |

## 2. Các quyết định

### A. Lịch đóng tiền (bản thiết kế 7.2b)

<a id="q-01"></a>
#### Q-01. Bốn giá trị của lịch đóng tiền được ghép thế nào

- **Câu hỏi:** bốn giá trị (kiểu ngày đóng, trả trước/sau, phát hành, tháng tiền thuê) có chọn tự do không?
- **Nguồn:** 03#18, 01#9, 11#14; 7.2b.
- **Quyết định (quyết định 29/11):** chỉ hai kiểu, mỗi kiểu nhân với trả trước hoặc trả sau, tổng bốn tổ hợp:
  - **Ngày cố định:** hạn đóng ngày d (1–28 hoặc "cuối tháng"), tháng tiền thuê là tháng dương lịch.
  - **Theo ngày bắt đầu:** hạn đóng là ngày bắt đầu hợp đồng hằng tháng, tháng tiền thuê tính từ ngày bắt đầu.

  Cột "kiểu ngày đóng" và "tháng tiền thuê" gộp thành một lựa chọn "kiểu lịch". Mặc định của cơ sở: ngày cố định, ngày 5, trả trước, phát hành ngày 26.
- **Lý do:** hai tổ hợp còn lại cho ra hạn đóng nằm giữa tháng tiền thuê, khó giải thích cho khách và nhân đôi số ca kiểm thử. Với tổ hợp được phép, mỗi hạn đóng ứng đúng một tháng tiền thuê ([Q-04](#q-04)).
- **Cài đặt hay mã:** cài đặt ở cơ sở (mặc định) và hợp đồng; danh sách tổ hợp gắn trong mã.
- **Đổi sau:** mở thêm tổ hợp thì phải viết lại phép ánh xạ hạn đóng ↔ tháng tiền thuê và thêm kiểm thử; dữ liệu cũ không phải sửa.
- **Sửa bản thiết kế:** 7.2b (bảng bốn giá trị): hai giá trị "kiểu ngày đóng" và "tháng tiền thuê" không còn độc lập.

<a id="q-02"></a>
#### Q-02. Lưu "ngày phát hành" chứ không lưu "số ngày trước hạn"

- **Câu hỏi:** lưu số ngày phát hành trước hạn hay ngày phát hành?
- **Nguồn:** 03#17, 11#13; 7.2b.
- **Quyết định (chủ dự án duyệt 29/11):** lịch đóng tiền lưu **ngày phát hành trong tháng**, một số từ 1 đến 28, cho cả hai kiểu lịch. Ngày phát hành của một hóa đơn có hạn đóng D là ngày gần nhất mang số đó, không sau D. Khi người dùng chọn kiểu "theo ngày bắt đầu", giao diện đề xuất sẵn ngày phát hành = ngày bắt đầu − 9 (nếu nhỏ hơn 1 thì cộng 28) và hiện "phát hành ngày 7, tức 9 ngày trước hạn".
- **Lý do:** "9 ngày trước hạn ngày 5" ra ngày 26/11, 27/12, 24/02, không cố định; ngày 24/02 còn trước ngày đọc 25/02, làm hóa đơn tháng 3 mất điện nước của kỳ 2. Một ngày cố định trong tháng không có lỗi đó, và mỗi tháng có đúng một ngày phát hành.
- **Ví dụ:** hạn 05/03/2027 → phát hành 26/02/2027 (cách cũ ra 24/02). Hóa đơn `HD2610P203` phát hành 26/10 cho hạn 05/11: đúng với cách mới; cách cũ cho ra 27/10, lệch dữ liệu mẫu. Hợp đồng đóng ngày 16, phát hành ngày 7: hạn 16/12 phát hành 07/12 (như ví dụ ở `03`).
- **Cài đặt hay mã:** cài đặt (cơ sở, hợp đồng).
- **Đổi sau:** thấp; đổi cách hiểu của một cột.
- **Sửa bản thiết kế:** 7.2b dòng "Phát hành trước hạn", và 8.2 ("phát hành ngày 26" nay là cài đặt đúng nghĩa đen). Dữ liệu mẫu mục 2 ghi "phát hành trước hạn 9 ngày (hạn 05/12 thì phát hành 26/11)": con số không đổi, chỉ sửa lời thành "phát hành ngày 26".

<a id="q-03"></a>
#### Q-03. Hợp đồng bắt đầu ngày 29, 30, 31

- **Câu hỏi:** hạn đóng và tháng tiền thuê khi kiểu "theo ngày bắt đầu" và tháng không có ngày đó.
- **Nguồn:** 03#15, 11#1.
- **Quyết định (quyết định 29/11):** tháng tiền thuê thứ k bắt đầu ở **ngày bắt đầu cộng k tháng**, luôn tính từ ngày bắt đầu gốc (không cộng nối tiếp), tháng nào thiếu ngày thì lấy ngày cuối tháng. Hạn đóng (trả trước) là ngày đầu của tháng tiền thuê đó. Mỗi tháng tiền thuê thu trọn một tháng giá thuê, dù dài 28 hay 31 ngày.
- **Ví dụ:** bắt đầu 31/01/2027. Các tháng tiền thuê: 31/01–27/02, 28/02–30/03, 31/03–29/04, 30/04–30/05, 31/05–… Hạn đóng: 31/01, 28/02, 31/03, 30/04, 31/05. Không tháng nào mất, không tháng nào có hai hạn.
- **Cài đặt hay mã:** mã (một hàm ngày).
- **Đổi sau:** thấp nếu chưa có hợp đồng như vậy; nếu có thì hóa đơn cũ giữ nguyên, chỉ tháng sau đổi.

<a id="q-04"></a>
#### Q-04. Tháng tiền thuê nào thuộc hóa đơn nào, kỳ nào

- **Câu hỏi:** hóa đơn của hợp đồng có lịch riêng thuộc kỳ nào; ánh xạ giữa tháng tiền thuê, hạn đóng và kỳ.
- **Nguồn:** 03#13, 07#9; 7.2b.
- **Quyết định (quyết định 29/11):** ba bước, đều tính được trước:
  1. **Tháng tiền thuê → hạn đóng.** Trả trước: hạn đóng đầu tiên không trước ngày đầu của tháng tiền thuê. Trả sau: hạn đóng đầu tiên sau ngày cuối của tháng tiền thuê.
  2. **Hạn đóng → ngày phát hành** theo [Q-02](#q-02).
  3. **Ngày phát hành → kỳ:** kỳ gần nhất có ngày đọc (theo cài đặt của cơ sở) không sau ngày phát hành.

  Hóa đơn kỳ N của một hợp đồng gồm: tiền thuê của các tháng tiền thuê được gán vào kỳ N (hoặc trước đó mà chưa tính, xem [Q-12](#q-12)), điện nước của kỳ N và các kỳ trước chưa lên hóa đơn ([Q-16](#q-16)), phí của các tháng dương lịch đến tháng N chưa tính ([Q-14](#q-14)). Mọi hóa đơn kỳ mang mã kỳ N; tỷ lệ thu và các số "theo kỳ" gom theo mã này.
- **Ví dụ (kỳ 11, đọc 25/11):**
  - Bộ mặc định, trả trước: tháng 12 → hạn 05/12 → phát hành 26/11 → kỳ 11.
  - Ngày cố định, trả sau: tháng 11 → hạn 05/12 → phát hành 26/11 → kỳ 11.
  - Theo ngày bắt đầu 16, trả trước, phát hành ngày 7: 16/12–15/01 → hạn 16/12 → phát hành 07/12 → kỳ 11 (vì 25/11 ≤ 07/12 < 25/12).
- **Lý do:** ngày đọc và ngày phát hành đều là một số cố định trong tháng, nên mỗi khoảng giữa hai ngày đọc có đúng một ngày phát hành: không kỳ nào có hai tháng tiền thuê, không tháng nào bị bỏ.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** cao; đây là lõi của phần tính tiền.

<a id="q-05"></a>
#### Q-05. Lúc nào tính, lúc nào phát hành

- **Câu hỏi:** ai khởi động việc tính hóa đơn "lẻ"; hóa đơn lẻ đến ngày phát hành khi chưa có kỳ nào chốt; kiểm tra lệch số đếm thế nào.
- **Nguồn:** 03#14, 03#16, 07#10; 7.2b, 6.5 (phát hiện lệch).
- **Quyết định (chủ dự án duyệt 29/11):**
  - Khi người vận hành **chốt kỳ N**, cùng một giao dịch, Cho thuê tính bản tính kỳ N cho **mọi** hợp đồng được tính ([Q-22](#q-22)), bất kể lịch đóng tiền. Không có việc định kỳ nào lập hóa đơn lẻ.
  - Mỗi bản tính mang **ngày phát hành dự kiến** và **hạn đóng**. Tài chính tạo hóa đơn nháp ngay. Nút "phát hành hàng loạt" chỉ phát hành các nháp có ngày phát hành dự kiến đã tới; phát hành sớm một hóa đơn lẻ thì làm từng cái, có hỏi xác nhận. Việc "hóa đơn chờ phát hành" chỉ đếm nháp đã tới ngày phát hành.
  - Sự kiện kỳ đã chốt mang số bản tính đã tạo; Tài chính so với số nháp của kỳ đó như 6.5.
  - Trường hợp "đến ngày phát hành mà chưa có kỳ nào chốt" không còn: hóa đơn chưa tồn tại cho đến khi kỳ chốt. Chốt trễ thì hóa đơn phát hành trễ, hạn đóng theo [Q-07](#q-07).
- **Lý do:** một đường tính duy nhất; kiểm tra lệch số đếm đủ mọi hợp đồng; không cần việc định kỳ chạy theo từng hợp đồng. Với bộ mặc định, mọi thứ giống hệt 8.2 và dữ liệu mẫu (chốt 25/11 17:40, xem nháp sáng 26/11, phát hành 26/11 09:15).
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình: chuyển sang tính theo ngày phát hành phải thêm việc định kỳ và đổi cách đếm lệch.
- **Sửa bản thiết kế:** 7.2b ("Hóa đơn của một hợp đồng được lập khi đến ngày phát hành của nó") → được tính khi chốt kỳ được gán, phát hành từ ngày phát hành. 8.2 câu "hợp đồng có lịch riêng đi qua cùng các bước 3 đến 6 vào ngày phát hành của nó" → bước 3 và 4 làm lúc chốt, bước 5 và 6 từ ngày phát hành.

<a id="q-06"></a>
#### Q-06. Khóa chống trùng của "khoản phải thu"

- **Câu hỏi:** khóa của sự kiện khoản phải thu khi có hóa đơn đầu, hóa đơn kỳ, quyết toán.
- **Nguồn:** 12#2, 03#13; 8.2 bước 3.
- **Quyết định (quyết định 29/11):** mỗi bản tính có một mã (UUID) cố định, sinh một lần cho mỗi bộ (hợp đồng, loại, kỳ), loại ∈ {hóa đơn đầu, kỳ, quyết toán}; kỳ để trống với hai loại kia. Mỗi lần tính lại tăng **số lần tính**. Khóa xử lý ở Tài chính là (mã bản tính, số lần tính). Cơ sở dữ liệu của Cho thuê có ràng buộc duy nhất trên (hợp đồng, loại, kỳ).
- **Lý do:** một cơ chế cho cả ba loại; số lần tính dùng luôn làm số phiên bản của sự kiện.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** cao sau khi Tài chính đã chạy.
- **Sửa bản thiết kế:** 8.2 bước 3, khóa (hợp đồng, kỳ, số lần tính) mở rộng thành (hợp đồng, loại, kỳ, số lần tính).

<a id="q-07"></a>
#### Q-07. Hạn đóng khi phát hành trễ

- **Câu hỏi:** phát hành sau hạn đóng thì hạn nằm trong quá khứ.
- **Nguồn:** 03#10, 12#5.
- **Quyết định (chủ dự án duyệt 29/11):** Cho thuê gửi hạn đóng theo lịch. Lúc phát hành, Tài chính ghi hạn = max(hạn nhận được, ngày phát hành + 3 ngày). Tài chính không suy ra hạn từ lịch, chỉ lùi hạn khi phát hành trễ. Hóa đơn thay thế (tính lại sau phát hành) theo cùng quy tắc.
- **Ví dụ:** kỳ 11 chốt trễ, phát hành 04/12: hạn = max(05/12, 07/12) = 07/12. Phát hành đúng 26/11: hạn 05/12 như dữ liệu mẫu.
- **Cài đặt hay mã:** mã (hằng số 3 ngày).
- **Đổi sau:** thấp.
- **Sửa bản thiết kế:** 7.2b câu "Tài chính không tự suy ra hạn" thêm ngoại lệ này.

<a id="q-08"></a>
#### Q-08. Đổi lịch đóng tiền trên hợp đồng đang chạy

- **Câu hỏi:** đổi trả trước sang trả sau, đổi kiểu lịch, đổi ngày, khi hợp đồng đang chạy.
- **Nguồn:** 03#19, 12#11, 12#12; 7.2b.
- **Quyết định (quyết định 29/11):** quản trị đổi được mọi giá trị trên hợp đồng đang chạy. Lịch mới áp dụng cho các bản tính **chưa tạo**; bản tính đã có (kể cả đã phát hành) giữ nguyên lịch đã lưu trong nó. Không có khoảng ngày nào bị tính hai lần hay bỏ sót, vì tiền thuê luôn tính tiếp từ T ([Q-12](#q-12)): phần lệch tự thành một dòng tiền thuê chia theo ngày. Trước khi lưu, giao diện hiện trước hóa đơn kế tiếp sẽ thu gì. Không có thao tác "áp lịch lùi về trước"; hóa đơn đã phát hành theo lịch sai thì tính lại từng cái ([Q-30](#q-30)).
- **Ví dụ:** hợp đồng 6.000.000, bộ mặc định, T = 30/11. Quản trị đổi sang theo ngày bắt đầu 16. Tháng tiền thuê chứa 01/12 là 16/11–15/12 (30 ngày); hóa đơn kế tiếp thu 01/12–15/12 = 6.000.000 × 15 ÷ 30 = 3.000.000, cộng tháng 16/12–15/01 nếu được gán cùng kỳ. Đổi trả sau sang trả trước thì hóa đơn kế tiếp thu hai tháng: giao diện cảnh báo.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

<a id="q-09"></a>
#### Q-09. Lịch đóng tiền của hợp đồng nhập

- **Nguồn:** 02#9; 8.1b, 7.2b.
- **Quyết định (quyết định 29/11):** biểu mẫu nhập có cùng khối "Lịch đóng tiền" như tạo hợp đồng, điền sẵn bộ mặc định của cơ sở. Mốc "tiền thuê đã trả đến" phải là ngày cuối của một tháng tiền thuê theo lịch đó ([Q-31](#q-31)).
- **Cài đặt hay mã:** cài đặt trên hợp đồng.
- **Đổi sau:** thấp.

<a id="q-10"></a>
#### Q-10. Kỳ đọc đồng hồ

- **Câu hỏi:** ngày đọc 29–31; chốt sớm, muộn; villa không có đồng hồ có kỳ không.
- **Nguồn:** 11#1, 11#16, 03#9, 03#11.
- **Quyết định (quyết định 29/11):**
  - Ngày đọc chỉ chọn 1–28. Ngày đóng kiểu cố định 1–28 hoặc "cuối tháng" (đã có ở 7.2b). Ngày phát hành 1–28.
  - Việc định kỳ của Cho thuê mở kỳ N vào ngày đọc nếu chưa mở. Người vận hành mở sớm được bằng tay. Mỗi lần đọc mang ngày đọc thật. Chốt kỳ N đòi kỳ N−1 đã chốt; chốt sớm hay muộn so với ngày cài đặt đều được.
  - **Mọi cơ sở đều có kỳ, kể cả villa không có đồng hồ.** Kỳ của villa không đòi chỉ số; người vận hành vẫn bấm chốt (một nút). Việc cần chú ý "chốt kỳ" nhắc như mọi cơ sở.
  - Không có sự kiện "đã đọc đủ"; việc "đọc đồng hồ" và "chốt kỳ" đóng cùng lúc khi kỳ chốt (chấp nhận 03#9).
- **Lý do:** một đường cho mọi cơ sở; không cần nhánh "cơ sở không có kỳ".
- **Ví dụ:** villa kỳ 11: chốt 25/11, `HD2611VILLA` 45.000.000 phát hành 26/11 như dữ liệu mẫu.
- **Cài đặt hay mã:** ngày đọc là cài đặt; quy tắc tuần tự trong mã.
- **Đổi sau:** thấp.
- **Sửa bản thiết kế:** không; chỉ trái đề xuất 11#16 của tài liệu nghiệp vụ.

### B. Tính tiền

<a id="q-11"></a>
#### Q-11. Đếm ngày và làm tròn

- **Nguồn:** 03#1, 01#7; 6.7, 8.2.
- **Quyết định (chủ dự án duyệt 29/11):**
  - Số ngày ở đếm cả ngày đầu và ngày cuối.
  - Khoản chia theo ngày = tiền trọn tháng × số ngày ở ÷ số ngày của tháng đó, nhân trước chia sau trên số nguyên `long`, làm tròn một lần ở phép chia, kiểu nửa lên (0,5 → lên). "Tháng đó" là tháng dương lịch, hoặc tháng tiền thuê với kiểu theo ngày bắt đầu.
  - Làm tròn từng dòng; tổng hóa đơn là tổng các dòng đã làm tròn. Khoản theo đồng hồ là số nguyên × đơn giá nên không cần làm tròn.
- **Ví dụ:** P.401: 7.000.000 × 22 ÷ 31 = 4.967.741,94 → **4.967.742**. P.304: 6.500.000 × 15 ÷ 30 = 3.250.000; phí dịch vụ 300.000 × 15 ÷ 30 = 150.000. Tháng 2/2027 (28 ngày), vào 15/02: 6.000.000 × 14 ÷ 28 = 3.000.000. Khớp dữ liệu mẫu.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp trong mã; hóa đơn cũ không tính lại.

<a id="q-12"></a>
#### Q-12. Hai con trỏ chống thu trùng

- **Câu hỏi:** chống thu trùng một tháng tiền thuê giữa hóa đơn đầu, hóa đơn kỳ, quyết toán, khi đổi lịch.
- **Nguồn:** 03#4, 01#4; 7.2b ("mỗi ngày ở tính đúng một lần").
- **Quyết định (quyết định 29/11):**
  - Mỗi dòng tiền thuê của một bản tính ghi khoảng ngày [từ, đến]. Cơ sở dữ liệu cấm hai dòng tiền thuê **còn hiệu lực** của cùng hợp đồng chồng ngày (ràng buộc loại trừ trên khoảng ngày, như lịch chiếm chỗ). T là ngày "đến" lớn nhất.
  - Phí cố định và phí theo đầu người có con trỏ riêng tính theo tháng dương lịch: "phí đã tính đến hết tháng".
  - Mỗi bản tính thu tiền thuê từ T + 1, cho mọi tháng tiền thuê được gán vào kỳ hiện tại hoặc kỳ trước ([Q-04](#q-04)), không vượt ngày kết thúc hay ngày ra. Bình thường là đúng một tháng; nhiều hơn là thu bù, mỗi tháng một dòng.
  - Tính lại một bản tính giữ nguyên khoảng ngày của nó, chỉ tính lại số tiền.
- **Ví dụ:** P.304: hóa đơn đầu thu 16/11–30/11, T = 30/11; kỳ 11 thu 01/12–31/12 = 6.500.000, T = 31/12.
- **Lý do:** một bất biến kiểm được bằng cơ sở dữ liệu thay cho nhiều quy tắc riêng từng ca.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** cao.

<a id="q-13"></a>
#### Q-13. Hóa đơn đầu

- **Câu hỏi:** mốc "chu kỳ đã chạy qua"; hóa đơn đầu nháp hay phát hành ngay; cọc là dòng hay yêu cầu riêng; hạn đóng.
- **Nguồn:** 01#2, 01#3, 01#4, 01#6, 01#9, 11#2; 8.1 bước 3.
- **Quyết định (quyết định 29/11):**
  - Hóa đơn đầu gồm dòng **cọc** (loại riêng, Tài chính ghi vào "cọc đang giữ") và tiền thuê:
    - Trả trước: tháng tiền thuê chứa ngày bắt đầu (tháng dương lịch thì chia ngày; tháng tính từ ngày bắt đầu thì trọn tháng), **cộng** mọi tháng sau đó mà kỳ được gán ([Q-04](#q-04)) đã chốt lúc kích hoạt.
    - Trả sau: chỉ cọc, cộng các tháng đã kết thúc mà kỳ được gán đã chốt (chỉ xảy ra khi kích hoạt muộn).
  - Hóa đơn đầu không có phí và điện nước; chúng vào hóa đơn kỳ.
  - Phát hành ngay khi Tài chính nhận (cờ "phát hành ngay" trong sự kiện), vì người vận hành đã xem các dòng trước khi bấm kích hoạt.
  - Hạn đóng = max(ngày bắt đầu, ngày kích hoạt).
  - Không chặn lập biên bản nhận phòng khi hóa đơn đầu chưa thu đủ.
- **Ví dụ:**
  - P.401 (kích hoạt sau 26/11, vào 10/12): cọc 7.000.000 + 4.967.742 = **11.967.742**, hạn 10/12. Khớp dữ liệu mẫu.
  - P.304 (vào 16/11, kỳ 11 chưa chốt): cọc 6.500.000 + 3.250.000 = **9.750.000**, hạn 16/11. Khớp.
  - Giá 7.000.000, vào 28/11, kích hoạt 28/11 (kỳ 11 đã chốt 25/11): cọc 7.000.000 + 28–30/11 700.000 + tháng 12 7.000.000 = 14.700.000. Cùng hợp đồng nhưng kích hoạt 20/11: cọc + 700.000 = 7.700.000; tháng 12 vào hóa đơn kỳ 11.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình.
- **Sửa bản thiết kế:** 8.1 bước 3, "tháng cuối cùng mà chu kỳ hàng tháng đã chạy qua" được định nghĩa là "các tháng mà kỳ được gán đã chốt lúc kích hoạt". 6.5 "yêu cầu thu cọc" là dòng cọc của hóa đơn đầu, không phải một chứng từ riêng.

<a id="q-14"></a>
#### Q-14. Phí cố định, phí theo đầu người, số người ở

- **Nguồn:** 03#2, 03#8, 11#6, 11#15.
- **Quyết định (quyết định 29/11):**
  - Phí cố định và phí theo đầu người tính theo **tháng dương lịch chứa ngày đọc của kỳ**, cho mọi kiểu lịch (một cơ sở một cách tính phí). Tháng có ngày ở không trọn thì chia ngày.
  - Thu tiếp từ con trỏ phí ([Q-12](#q-12)): tháng bị sót (hợp đồng bắt đầu sau ngày chốt) được thu ở kỳ sau.
  - Số người = khách đứng tên + người ở cùng ghi trên hợp đồng tại ngày đọc của kỳ. Muốn khác (trẻ em) thì ghi đè đơn giá.
- **Ví dụ:** P.304 kỳ 11: phí dịch vụ tháng 11 = 150.000 (khớp). Hợp đồng vào 28/11 kích hoạt sau chốt kỳ 11: kỳ 12 thu phí tháng 11 = 300.000 × 3 ÷ 30 = 30.000 và tháng 12 = 300.000.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình.

<a id="q-15"></a>
#### Q-15. Gửi xe theo số xe

- **Nguồn:** 11#10; 7.3.
- **Quyết định (quyết định 29/11):** kiểu "cố định mỗi tháng" có thêm **số lượng** trên từng hợp đồng. Cấu hình cơ sở cho mỗi khoản một số lượng mặc định (phí dịch vụ 1, gửi xe 0). Số lượng 0 thì không có dòng.
- **Ví dụ:** 2 xe × 100.000 = 200.000 mỗi tháng. Dữ liệu mẫu: chưa ai gửi xe, nên không đổi số nào.
- **Cài đặt hay mã:** cài đặt.
- **Đổi sau:** thấp.
- **Sửa bản thiết kế:** 7.3 bảng kiểu tính: "cố định mỗi tháng" = đơn giá × số lượng.

<a id="q-16"></a>
#### Q-16. Điện nước của nhiều kỳ chưa lên hóa đơn

- **Câu hỏi:** có hai kỳ đã chốt chưa lên hóa đơn; quyết toán gộp đoạn cuối thế nào.
- **Nguồn:** 03#16; 7.2b, 8.2, 8.5.
- **Quyết định (chủ dự án duyệt 29/11):** mỗi kỳ chưa lên hóa đơn là **một nhóm dòng riêng**, tính bậc thang riêng với ngưỡng đầy đủ. Khi trả phòng, đoạn từ lần đọc gần nhất đến chỉ số ngày ra cũng là một nhóm riêng. Ngưỡng bậc không chia theo ngày (giữ 8.2).
- **Lý do:** bậc thang lũy tiến nên tách không bao giờ làm khách trả nhiều hơn gộp. An toàn với tiền của khách.
- **Ví dụ (P.201, theo số đọc mẫu đã được duyệt ngày 29/11):** P.201 dùng 230 kWh đến 25/11 và 35 kWh đến 30/11: tách = (200.000 + 250.000 + 30 × 3.000) + 35 × 2.000 = 540.000 + 70.000 = **610.000**; gộp 265 kWh = 645.000.
- **Ảnh hưởng dữ liệu mẫu:** **làm sai** dòng điện của P.201 ở mục 7 (645.000) và các số kéo theo: tổng hóa đơn cuối 1.533.000, hoàn cọc 4.467.000, cọc đang giữ 109.067.000 (mục 6), hai bút toán 1.533.000 (mục 12), việc "hoàn 4.467.000" (mục 11). Phải thêm số đọc 25/11 của P.201 vào mục 5 rồi tính lại. Dòng nước (14 m³ × 17.000 = 238.000) không đổi vì một giá. Chủ dự án đã duyệt việc sửa này ngày 29/11 (mục 3, điểm 2); các số liệt kê ở đây là số cũ. Dữ liệu mẫu đã sửa cùng ngày: điện 610.000, hóa đơn cuối 1.498.000, hoàn cọc 4.502.000, cọc đang giữ 109.102.000.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp trong mã.

<a id="q-17"></a>
#### Q-17. Đơn giá có ngày hiệu lực

- **Nguồn:** 03#6, 11#4, 11#5; 7.3.
- **Quyết định (quyết định 29/11):** **mọi** đơn giá (bậc thang, một giá, đầu người, cố định) có ngày hiệu lực, cả ở cơ sở lẫn ghi đè của hợp đồng. Kỳ dùng đơn giá có hiệu lực tại ngày đọc cuối kỳ; không tách kỳ. Bỏ một khoản phí là "ngừng áp dụng từ ngày", không xóa; ghi đè của hợp đồng hết tác dụng theo. Mỗi bản tính lưu đơn giá đã dùng; tính lại một kỳ cũ dùng đơn giá có hiệu lực tại ngày đọc của kỳ đó.
- **Ví dụ:** bảng điện mới hiệu lực 15/11: kỳ 11 (26/10–25/11) dùng trọn bảng mới.
- **Cài đặt hay mã:** cài đặt (đơn giá); quy tắc chọn đơn giá trong mã.
- **Đổi sau:** thấp.
- **Sửa bản thiết kế:** 7.3 "Bảng giá bậc thang có ngày hiệu lực" mở rộng cho mọi đơn giá.

<a id="q-18"></a>
#### Q-18. Chỉ số và thay đồng hồ

- **Nguồn:** 03#5; 7.2.
- **Quyết định (quyết định 29/11):** chỉ số lưu số nguyên (kWh, m³), bỏ phần lẻ trên mặt đồng hồ. Lần đọc "thay đồng hồ" ghi cả chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; lượng dùng của kỳ = đoạn cũ + đoạn mới, tính bậc thang trên tổng.
- **Ví dụ:** đồng hồ cũ 5.300 → 5.350 (50), đồng hồ mới 0 → 20 (20): kỳ dùng 70 kWh = 140.000.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** đổi sang số lẻ là sửa kiểu cột và phép làm tròn; tốn trung bình.

<a id="q-19"></a>
#### Q-19. Chỉ số bất thường

- **Nguồn:** 03#7; 11b mục 4.
- **Quyết định (quyết định 29/11):** cảnh báo khi lượng dùng lệch quá 50% (lên hoặc xuống) so với trung bình các kỳ có được trong ba kỳ gần nhất; chưa có kỳ nào thì không cảnh báo. Cảnh báo không chặn; người vận hành bấm xác nhận, lần xác nhận được lưu.
- **Ví dụ:** P.305: 262 kWh so với 138 kWh (chỉ có một kỳ trước) → +90%, bị đánh dấu, khớp dữ liệu mẫu. P.203: 145 so với 135 → không.
- **Cài đặt hay mã:** hằng số trong mã (không ai cần chỉnh lúc này).
- **Đổi sau:** thấp.

<a id="q-20"></a>
#### Q-20. Giai đoạn giá thuê

- **Nguồn:** 05#3, 05#6, 05#4; 8.4.
- **Quyết định (chủ dự án duyệt 29/11):** ngày áp dụng giá mới phải là **ngày đầu của một tháng tiền thuê** của hợp đồng (ngày 1 với tháng dương lịch; ngày 16 với hợp đồng tính từ ngày 16). Chỉ quản trị thêm giai đoạn giá. Ngày áp dụng trong quá khứ được phép (quản trị); hệ thống liệt kê các bản tính bị ảnh hưởng, không tự tính lại. Thêm giai đoạn giá tăng số phiên bản hợp đồng và phát sự kiện hợp đồng như mọi lần sửa.
- **Ví dụ:** P.102: 5.800.000 từ 01/01/2027, xuất hiện ở hóa đơn kỳ 12 (phát hành 26/12) vì kỳ 12 thu tháng 1. Khớp dữ liệu mẫu.
- **Lý do:** không có tháng nào hai giá, nên không cần chia giá theo ngày.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp: bỏ ràng buộc thì phải thêm chia hai giá trong một tháng.

<a id="q-21"></a>
#### Q-21. Khoản phát sinh và cọc bổ sung

- **Nguồn:** 05#7, 09#9; 7.3, 11b mục 8.
- **Quyết định (chủ dự án duyệt 29/11):** khoản phát sinh thuộc một hợp đồng và một kỳ, có diễn giải, số tiền (được âm, ví dụ giảm trừ, bắt buộc lý do), mã sự cố tùy chọn. Nhập sau khi kỳ đã chốt thì vào kỳ đang mở; muốn đưa vào kỳ đã chốt thì tính lại bản tính kỳ đó. Có một loại phát sinh **"cọc bổ sung"** mà Tài chính ghi vào cọc đang giữ, không vào doanh thu. Tăng giá không tự sinh cọc bổ sung.
- **Ví dụ:** P.102 kỳ 11: "thay bản lề tủ, lỗi do khách" 120.000, khớp. Muốn cọc P.102 theo giá mới: cọc bổ sung 300.000 ở hóa đơn kỳ 12.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

### C. Vòng đời hợp đồng

<a id="q-22"></a>
#### Q-22. Hợp đồng nào được tính khi chốt kỳ, phòng nào phải có chỉ số

- **Nguồn:** 03#3, 10#1; 8.2 bước 2.
- **Quyết định (quyết định 29/11):**
  - Kỳ N tính hợp đồng ở trạng thái "có hiệu lực" hoặc "đã báo kết thúc" nếu có ít nhất một khoản: tháng tiền thuê chưa tính được gán vào kỳ N trở về trước, điện nước của phòng (ngày bắt đầu không sau ngày đọc), hoặc tháng phí chưa tính. Trừ hai ngoại lệ: [Q-23](#q-23) (đã báo trả) và [Q-25](#q-25) (quá hạn chưa xử lý).
  - Không tính: nháp, chờ xử lý cọc, đã kết thúc, đã hủy.
  - Chốt bị chặn khi phòng có đồng hồ thiếu chỉ số của kỳ, nếu phòng đó có hợp đồng "có hiệu lực" hoặc "đã báo kết thúc" bắt đầu không sau ngày đọc và chưa ra trước ngày đọc. Hợp đồng quá hạn chưa xử lý vẫn đòi chỉ số. Hợp đồng chưa có chỉ số đầu (từ biên bản nhận phòng hoặc khi nhập) cũng chặn chốt, nêu tên phòng.
- **Ví dụ:** kỳ 11: 10 hợp đồng Apartment được tính + villa; P.201 phải có chỉ số 25/11 nhưng không được tính (Q-23). Khớp dữ liệu mẫu (11 phòng đọc, 10 hóa đơn Apartment).
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình.

<a id="q-23"></a>
#### Q-23. Hóa đơn kỳ của hợp đồng đã báo trả phòng

- **Nguồn:** 03#3, 06#3; 8.5.
- **Quyết định (chủ dự án duyệt 29/11):** với hợp đồng "đã báo kết thúc" có ngày ra X, kỳ N **bỏ qua** hợp đồng khi T ≥ X (tiền thuê đã tính đến ngày ra) hoặc X trước ngày phát hành của hóa đơn kỳ N. Mọi khoản còn lại dồn vào quyết toán. Ngược lại kỳ lập hóa đơn bình thường, tiền thuê không vượt X.
- **Ví dụ:** P.201 ra 30/11, T = 30/11 → không có hóa đơn kỳ 11, khớp dữ liệu mẫu. Nếu P.201 ra 10/12: hóa đơn kỳ 11 thu 01/12–10/12 = 6.000.000 × 10 ÷ 31 = **1.935.484**, cộng điện nước kỳ 11 và phí tháng 11. Hợp đồng trả sau ra 30/11: X sau ngày phát hành 26/11 và T = 31/10 < X, nên kỳ 11 thu tiền thuê tháng 11; quyết toán còn điện nước 26/11–30/11.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

<a id="q-24"></a>
#### Q-24. Trả phòng trước hạn: phạt và hoàn tiền thuê

- **Nguồn:** 06#1, 06#2, 06#9.
- **Quyết định (chủ dự án duyệt 29/11):** hệ thống **không** tự tính phạt và **không** tự hoàn tiền thuê đã thu cho những ngày không ở. Màn quyết toán hiện một dòng thông tin: "đã thu tiền thuê đến T, ra ngày X, N ngày chưa ở, chia theo ngày là Y ₫". Người vận hành bấm "thêm dòng hoàn" (số điền sẵn Y, sửa được) hoặc "thêm dòng phạt", cả hai bắt buộc lý do. Không ràng buộc số ngày báo trước; hệ thống lưu ngày báo để đối chiếu.
- **Ví dụ:** khách thuê 6.000.000 đã đóng tháng 12, ra 10/12: gợi ý hoàn 21 ngày = 6.000.000 × 21 ÷ 31 = **4.064.516**, không tự thêm.
- **Lý do:** đây là khoản dễ tranh cãi và phụ thuộc điều khoản hợp đồng.
- **Cài đặt hay mã:** mã (chỉ là gợi ý).
- **Đổi sau:** thấp: thêm cài đặt "tự hoàn" theo cơ sở nếu cần.

<a id="q-25"></a>
#### Q-25. Qua ngày kết thúc mà không gia hạn, không báo trả

- **Nguồn:** 05#2.
- **Quyết định (chủ dự án duyệt 29/11):**
  - Hợp đồng giữ trạng thái "có hiệu lực". Không tự gia hạn. Dòng lịch chiếm chỗ vẫn kết thúc ở ngày kết thúc.
  - **Không tính tiền thuê sau ngày kết thúc.** Từ ngày sau ngày kết thúc, hợp đồng bị kỳ bỏ qua (không có hóa đơn kỳ); điện nước và phí tích lại theo con trỏ.
  - Người vận hành phải gia hạn ([Q-26](#q-26)) hoặc báo trả với ngày ra thật; khi đó các khoản tích lại được thu ở hóa đơn kế tiếp hoặc ở quyết toán.
  - Việc cần chú ý chuyển từ "sắp hết hạn" sang "đã hết hạn, chưa xử lý" và ở lại cho đến khi xử lý.
  - **Bổ sung (chủ dự án duyệt 29/11):** vì dòng lịch đã hết, ràng buộc chống chồng không còn giữ phòng. Hệ thống từ chối kích hoạt hợp đồng khác trên phòng còn hợp đồng "có hiệu lực" đã qua ngày kết thúc (409 `UNIT_HAS_EXPIRED_CONTRACT`), cho đến khi hợp đồng đó được gia hạn hoặc báo trả.
- **Ví dụ:** P.102 kết thúc 31/12/2026. Nếu đến lúc chốt kỳ 12 (25/12) chưa gia hạn: hóa đơn kỳ 12 không có tiền thuê tháng 1, chỉ có điện nước kỳ 12 và phí tháng 12. Gia hạn trước khi phát hành thì nháp tự tính lại có tháng 1 ([Q-30](#q-30)).
- **Lý do:** không có hợp đồng thì không có căn cứ thu; không tự gia hạn để tránh giữ chỗ sai.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

<a id="q-26"></a>
#### Q-26. Gia hạn, rút ngắn, ngày ra sau ngày kết thúc

- **Nguồn:** 05#5, 05#9; 8.4.
- **Quyết định (quyết định 29/11):** gia hạn lùi ngày kết thúc và dòng lịch trong một giao dịch, chịu ràng buộc chống chồng. Rút ngắn được, nhưng không sớm hơn hôm nay và không sớm hơn T; kết thúc sớm hơn nữa phải đi qua báo trả. Ngày ra được phép sau ngày kết thúc: hệ thống lùi dòng lịch đến ngày ra trong cùng giao dịch (chịu chống chồng) và quyết toán thu các ngày thêm theo giá giai đoạn cuối. Hợp đồng không thời hạn: không có cảnh báo hết hạn.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

<a id="q-27"></a>
#### Q-27. Hủy báo trả phòng

- **Nguồn:** 06#4, 05#9.
- **Quyết định (quyết định 29/11):** được quay về "có hiệu lực" khi quyết toán chưa chốt; xóa ngày ra. Kỳ đã bỏ qua trong lúc đó được thu bù ở kỳ kế tiếp nhờ con trỏ. Sau khi chốt quyết toán thì phải làm hợp đồng mới.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

<a id="q-28"></a>
#### Q-28. Hủy hợp đồng đã kích hoạt khi khách chưa vào

- **Nguồn:** 01#5.
- **Quyết định (quyết định 29/11):** không thêm trạng thái. Đi qua báo trả phòng với ngày ra = ngày bắt đầu (lịch giữ một ngày), quyết toán không có tiền thuê tự tính (T ≥ X), người vận hành nhập dòng hoàn hoặc giữ cọc theo thỏa thuận ([Q-24](#q-24)). Nếu khách chưa trả đồng nào của hóa đơn đầu, quản trị ghi đảo hóa đơn đầu ở Tài chính (kế hoạch 3), không để khách mang nợ.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình: thêm trạng thái "hủy sau kích hoạt" động tới Tài chính và Thông báo.

<a id="q-29"></a>
#### Q-29. Quyết toán, kể cả hợp đồng trả sau

- **Nguồn:** 06#3, 06#5, 06#7; 8.5, 7.2b.
- **Quyết định (quyết định 29/11):**
  - Quyết toán thu: tiền thuê từ T + 1 đến X (chia theo ngày ở tháng không trọn); điện nước của mọi kỳ chưa lên hóa đơn và đoạn cuối đến ngày ra ([Q-16](#q-16)); phí của các tháng chưa tính đến tháng chứa X, chia ngày; bồi thường và các dòng nhập tay. Một quy tắc cho cả trả trước lẫn trả sau.
  - Chốt quyết toán bị chặn khi: biên bản trả phòng chưa khóa (khách vắng thì khóa với ghi chú "khách không ký"); hoặc hợp đồng còn bản tính kỳ đã tạo mà **chưa phát hành** (người vận hành phát hành nó trước, sớm hơn ngày phát hành cũng được).
  - Hóa đơn cuối phát hành ngay khi Tài chính nhận (cờ "phát hành ngay").
  - Sau khi chốt quyết toán, hợp đồng không còn bản tính kỳ nào.
- **Ví dụ:** P.201 (trả trước, ra 30/11): tiền thuê 0 (T = 30/11), điện nước, phí tháng 11 300.000, bồi thường 350.000: khớp cấu trúc dữ liệu mẫu (số điện xem Q-16). Hợp đồng trả sau 6.000.000 ra 10/12, tháng 11 đã thu ở kỳ 11: quyết toán thu 01/12–10/12 = 1.935.484, phí tháng 12 = 300.000 × 10 ÷ 31 = 96.774, cộng điện nước.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.
- **Sửa bản thiết kế:** 8.5 bước 2–4 thêm hai điều kiện chặn.

<a id="q-30"></a>
#### Q-30. Tính lại

- **Nguồn:** 12#1, 12#6, 12#9, 12#11, 12#12; 8.2 "Sửa sai".
- **Quyết định (quyết định 29/11):**
  - **Bản tính chưa phát hành:** khi một thao tác đổi dữ liệu của hợp đồng (giai đoạn giá, ghi đè phí, lịch, số người, gia hạn, chỉ số, phát sinh), Cho thuê **tự tính lại** mọi bản tính chưa phát hành của hợp đồng đó trong cùng giao dịch (số lần tính +1). Người vận hành cũng bấm tính lại được.
  - **Bản tính đã phát hành:** chỉ quản trị tính lại, bắt buộc lý do. Cho thuê biết trạng thái phát hành nhờ nghe sự kiện hóa đơn của Tài chính ([Q-35](#q-35)).
  - Sửa chỉ số kỳ N khi kỳ N+1 đã tính: Cho thuê đánh dấu bản tính kỳ N+1 của phòng đó là "cần tính lại" (vì chỉ số đầu đổi); người vận hành bấm từng cái theo thứ tự thời gian. Không phát sự kiện dây chuyền.
  - Tính lại dùng lịch và khoảng ngày đã lưu trong bản tính, không đọc lại lịch hiện tại ([Q-08](#q-08)).
  - Bản tính trở thành rỗng (ví dụ hợp đồng được rút ngắn) thì được gửi với cờ "hủy"; Tài chính bỏ nháp hoặc ghi đảo hóa đơn.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình.

### D. Nhập hợp đồng đang chạy (8.1b)

<a id="q-31"></a>
#### Q-31. Mốc "tiền thuê đã trả đến"

- **Nguồn:** 02#3.
- **Quyết định (quyết định 29/11):** mốc phải là ngày cuối của một tháng tiền thuê theo lịch của hợp đồng nhập. Tiền của phần lệch người vận hành tự cộng vào "số còn nợ" mở đầu, kèm diễn giải. Mốc trở thành T ban đầu.
- **Ví dụ:** P.202: đã trả đến 30/09/2026, hợp lệ; kỳ 9 thu tháng 10. Nếu thật ra mới trả đến 15/09: nhập mốc 31/08 và nợ mở đầu 6.000.000 × 15 ÷ 30 = 3.000.000.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

<a id="q-32"></a>
#### Q-32. Sự kiện số dư mở đầu, nợ mở đầu, sửa và hủy

- **Nguồn:** 02#1, 02#2, 02#4, 02#6.
- **Quyết định (quyết định 29/11):**
  - Cho thuê phát `leasing.opening-balance.upserted.v1` mang trạng thái mở đầu đầy đủ: cọc đang giữ, số còn nợ, diễn giải, mốc T, trạng thái (hiệu lực / đã hủy). Không phát hóa đơn đầu.
  - Phía Tài chính (chốt chi tiết ở kế hoạch 3): bút toán mở sổ đối ứng với một tài khoản "số dư mở sổ"; nợ mở đầu > 0 thành một hóa đơn "nợ mở sổ" đã phát hành, một dòng, không qua doanh thu, để khách có mã chuyển khoản.
  - Sửa số mở đầu hoặc hủy hợp đồng nhập được khi hợp đồng **chưa có bản tính kỳ nào**: phát lại sự kiện với phiên bản mới; Tài chính ghi đảo bản cũ rồi ghi bản mới. Sau đó chỉ sửa bằng nghiệp vụ thường.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình.
- **Sửa bản thiết kế:** 7.4 thêm tài khoản "số dư mở sổ"; 6.5 thêm sự kiện.

<a id="q-33"></a>
#### Q-33. Chỉ số, phí, biên bản, tạm trú và quyền của hợp đồng nhập

- **Nguồn:** 02#5, 02#7, 02#8, 02#9.
- **Quyết định (quyết định 29/11):**
  - Chỉ số mở đầu (có ngày) bắt buộc với phòng có đồng hồ; đó là mốc đầu của kỳ đầu tiên trên hệ thống.
  - Phí tính từ tháng dương lịch của kỳ đầu tiên sau khi nhập; phí tháng trước đó coi như đã xử lý ngoài hệ thống (lệch thì đưa vào nợ mở đầu).
  - Biên bản nhận phòng không bắt buộc; được lập "bổ sung" sau, ghi ngày lập thật và ghi chú, để có bản so khi trả phòng.
  - Việc "đăng ký tạm trú" sinh từ trạng thái tạm trú trong sự kiện hợp đồng ([Q-36](#q-36)), như mọi hợp đồng.
  - Chỉ quản trị được nhập.
- **Ví dụ:** P.202: cọc 6.000.000, nợ 0, điện 3.906, nước 287 ngày 25/08; kỳ 9 thu điện nước 26/08–25/09, phí tháng 9, tiền thuê tháng 10. Khớp dữ liệu mẫu.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** thấp.

### E. Sự kiện

<a id="q-34"></a>
#### Q-34. Sự kiện Cho thuê phát

- **Nguồn:** 6.5; 01#1, 02#1, 07#4, 11#2.
- **Quyết định (quyết định 29/11):** bốn loại. Bản ghi đặt trong `vn.bmy.events.leasing`.

| Bản ghi, khóa định tuyến | aggregateId, aggregateVersion | Phát khi | Trường chính | Ai nghe |
|---|---|---|---|---|
| `ContractUpserted`, `leasing.contract.upserted.v1` | mã hợp đồng, `contract.version` | Tạo nháp, mọi lần sửa (kể cả giai đoạn giá, gia hạn, đổi trạng thái), sửa khách thuê (phát lại cho mọi hợp đồng của khách, ép tăng phiên bản) | `contractId, unitId, propertyId, ownerId, status, startDate, endDate, moveOutDate, tenant{tenantId, fullName, phone, email}, occupantCount, residence{status, registeredOn}` | Tài sản (chặn ngừng dùng), Thông báo, Bảo trì |
| `ReceivableCalculated`, `leasing.receivable.calculated.v1` | mã bản tính, số lần tính | Kích hoạt (hóa đơn đầu), chốt kỳ, tính lại, chốt quyết toán | `receivableId, contractId, unitId, propertyId, ownerId, kind (FIRST/PERIOD/SETTLEMENT), periodId, periodMonth, calcNo, issueDate, dueDate, issueImmediately, voided, tenantName, unitName, reason, lines[{type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo, meterId, readingFrom, readingTo}]` | Tài chính |
| `BillingPeriodUpserted`, `leasing.billing-period.upserted.v1` | mã kỳ, `period.version` | Mở kỳ, chốt kỳ | `periodId, propertyId, periodMonth, readingDate, status (OPEN/CLOSED), closedAt, receivableCount` | Thông báo (việc đọc đồng hồ, chốt kỳ), Tài chính (so lệch số) |
| `OpeningBalanceUpserted`, `leasing.opening-balance.upserted.v1` | mã hợp đồng, phiên bản riêng của số dư mở đầu | Nhập, sửa, hủy hợp đồng nhập | `contractId, unitId, propertyId, ownerId, depositHeldVnd, openingDebtVnd, debtDescription, rentPaidThrough, status (ACTIVE/CANCELLED), tenantName` | Tài chính |

  Loại dòng (`type`): `RENT, DEPOSIT, DEPOSIT_TOPUP, ELECTRICITY, WATER, FIXED_FEE, PER_HEAD_FEE, ONE_OFF, DAMAGE, REFUND, PENALTY, ADJUSTMENT`. Tiền là `long` đồng. Diễn giải tiếng Việt có dấu. Sự kiện hợp đồng không mang số giấy tờ, ảnh giấy tờ, ngày sinh.
- **Lý do:** gộp các sự kiện của bảng 6.5 về ít loại mang toàn bộ trạng thái, đúng lời khuyên của 6.5, phát lại được.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** cao sau khi bên nghe đã chạy (phải phát song song bản `.v2`).

<a id="q-35"></a>
#### Q-35. Sự kiện Cho thuê nghe

- **Quyết định (quyết định 29/11):**

| Sự kiện | Từ | Để làm gì |
|---|---|---|
| `property.owner.upserted.v1`, `property.property.upserted.v1`, `property.unit.upserted.v1` | Tài sản | Bản sao chủ nhà, cơ sở, phòng; từ chối kích hoạt hợp đồng trên phòng đã ngừng (6.8) |
| `property.unit-items.replaced.v1` | Tài sản | Mẫu biên bản bàn giao |
| `finance.invoice.upserted.v1` *(đặt tên tạm; Tài chính định nghĩa ở kế hoạch 3)* | Tài chính | Biết bản tính nào đã phát hành, đã ghi đảo: quyền tính lại ([Q-30](#q-30)), chặn quyết toán ([Q-29](#q-29)). Cho thuê chỉ cần `receivableId, calcNo, status` |
| `finance.deposit.settled.v1` ("Cọc đã xử lý xong") | Tài chính | Hợp đồng sang "đã kết thúc" |

  Kế hoạch 2 khai báo sẵn hai bản ghi của Tài chính trong `libs/events` với đúng các trường Cho thuê cần; kế hoạch 3 thêm trường. Trước khi có Tài chính, mọi bản tính được coi là chưa phát hành.
- **Cài đặt hay mã:** mã.
- **Đổi sau:** trung bình.

<a id="q-36"></a>
#### Q-36. Khác với bảng 6.5

- **Quyết định (quyết định 29/11):**
  - "Hợp đồng có hiệu lực, kèm các khoản của hóa đơn đầu", "Khoản phải thu của kỳ đã chốt", "Quyết toán trả phòng đã chốt" → một sự kiện `ReceivableCalculated` (ba loại) cùng với `ContractUpserted` mang trạng thái mới. Tài chính tạo phiếu xử lý cọc khi nhận loại quyết toán; Thông báo mở việc "cọc chờ hoàn" khi hợp đồng sang "chờ xử lý cọc" và mở việc "đăng ký tạm trú" khi hợp đồng có hiệu lực mà tạm trú chưa đăng ký.
  - "Tạm trú đã đăng ký" → trường `residence` của `ContractUpserted`.
  - "Hợp đồng sắp hết hạn" → bỏ sự kiện; Thông báo tự tính từ `endDate` trong bản sao (cả "đã hết hạn, chưa xử lý").
  - "Đến ngày đọc đồng hồ / kỳ đã chốt" → `BillingPeriodUpserted`.
  - Thêm: số dư mở đầu ([Q-32](#q-32)).
  - Hạn đóng có trong mọi `ReceivableCalculated`, kể cả hóa đơn đầu (11#2).
  - Ngoài phạm vi Cho thuê, ghi lại để kế hoạch 3–5 chốt: Tài chính nên phát `finance.invoice.upserted.v1` mang toàn bộ trạng thái thay cho các sự kiện "nháp đã tạo / đã phát hành / thu đủ / quá hạn / ghi đảo"; Bảo trì phát "sự cố được tạo, sửa" (08#1); Tài chính phát "tiền về đã đối soát" (04#4).
- **Sửa bản thiết kế:** bảng 6.5; 6.8 (cảnh báo hợp đồng sắp hết chuyển từ việc định kỳ của Cho thuê sang Thông báo).

<a id="q-37"></a>
#### Q-37. Quy tắc phiên bản

- **Nguồn:** 6.5 (quy tắc thêm 2026-11-28, chưa duyệt riêng); `docs/dich-vu/libs-events.md`.
- **Quyết định (quyết định 29/11):** giữ quy tắc so theo cặp (đối tượng, loại sự kiện). Mỗi loại sự kiện của Cho thuê có bộ đếm riêng (bảng [Q-34](#q-34)) nên quy tắc cặp tự thỏa. Bên nhận sự kiện bản tính: số lần tính nhỏ hơn bản đang giữ thì bỏ; bằng thì không làm gì (phát lại); lớn hơn thì thay nháp hoặc ghi đảo rồi tạo mới. Bên nhận không giả định bản sao cha đã có.
- **Đổi sau:** thấp.

<a id="q-38"></a>
#### Q-38. Phát lại toàn bộ của Cho thuê

- **Quyết định (quyết định 29/11):** `POST /v1/admin/republish` (quản trị) phát trạng thái hiện tại của mọi hợp đồng, kỳ, số dư mở đầu, và bản tính hiện hành (số lần tính lớn nhất) của mọi bản tính. Chạy ở `REPEATABLE READ` như property-service. Bên nhận chịu được nhờ Q-37.
- **Đổi sau:** thấp.

### F. Quyền

<a id="q-39"></a>
#### Q-39. Nhân viên (`STAFF`) được làm gì trong Cho thuê

- **Nguồn:** 05#1, 11#3, 02#7, 12#1; 6.6.
- **Quyết định (chủ dự án duyệt 29/11):** quản trị làm được mọi việc. Nhân viên:

| Việc | STAFF |
|---|---|
| Tạo, sửa khách thuê; tải ảnh giấy tờ | Được |
| Tạo, sửa hợp đồng nháp, kể cả lịch đóng tiền và ghi đè phí trên nháp | Được |
| Kích hoạt hợp đồng | Được |
| Gia hạn (cùng giá), rút ngắn | Được |
| Thêm giai đoạn giá (tăng, giảm giá) | Không |
| Ghi đè phí, sửa lịch đóng tiền trên hợp đồng đã kích hoạt | Không |
| Nhập hợp đồng đang chạy; sửa, hủy số dư mở đầu | Không |
| Mở kỳ, nhập chỉ số, xác nhận chỉ số bất thường, nhập khoản phát sinh, chốt kỳ | Được |
| Tính lại bản tính chưa phát hành | Được |
| Tính lại bản tính đã phát hành | Không |
| Báo trả, hủy báo trả, biên bản, tính và chốt quyết toán | Được |
| Tính lại quyết toán đã chốt | Không |
| Đánh dấu tạm trú đã đăng ký | Được |
| Cấu hình phí, đơn giá, lịch mặc định, ngày đọc của cơ sở; mẫu hợp đồng | Không |
| Phát lại toàn bộ | Không |

- **Cài đặt hay mã:** mã (`@PreAuthorize` từng API).
- **Đổi sau:** thấp.

<a id="q-40"></a>
#### Q-40. Chặn mặc định vai trò khác

- **Nguồn:** `CLAUDE.md` điểm còn mở; nhật ký "Cần chủ dự án quyết".
- **Quyết định (quyết định 29/11):** ở kế hoạch 2a, chuỗi bảo mật chung đổi mặc định: mọi đường `/v1/**` đòi `ADMIN` hoặc `STAFF`; đường cho vai trò khác phải mở rõ từng cái. `/public/**` và health giữ nguyên. Chưa kiểm `aud`.
- **Sửa khi xây (2026-11-29, việc 4 của kế hoạch 2a):** chặn mặc định áp dụng cho **mọi** đường dẫn, không riêng `/v1/**`. Người rà soát chỉ ra rằng nếu chỉ chặn `/v1/**` thì một đường `/v2/**` hay một trang actuator mở thêm sau này sẽ lọt cho mọi tài khoản đã đăng nhập. Đường mở không cần đăng nhập vẫn chỉ gồm `/public/**`, `/actuator/health/**`.
- **Lý do:** rẻ, chặn được lỗi quên kiểm vai trò trước khi `OWNER_VIEWER`, `TENANT` dùng thật.
- **Đổi sau:** thấp.

<a id="q-41"></a>
#### Q-41. Chống ghi đè khi hai người cùng sửa

- **Nguồn:** nhật ký "Cần chủ dự án quyết".
- **Quyết định (quyết định 29/11):** mọi API sửa của Cho thuê nhận số phiên bản người dùng đã thấy (trường `version` trong thân). Lệch thì 409 `CONCURRENT_UPDATE`. property-service làm theo khi tiện, không bắt buộc ở kế hoạch 2.
- **Đổi sau:** thấp.

### G. Tệp và ảnh

<a id="q-42"></a>
#### Q-42. Kho lưu tệp

- **Nguồn:** `CLAUDE.md` điểm còn mở; 6.4, 6.8; nhật ký Task 2, 10.
- **Quyết định (quyết định 29/11):**
  - `libs/common` có interface `FileStorage` (gói `vn.bmy.common.files`): ký đường tải lên, ký đường tải xuống, đọc thông tin tệp (kích thước, kiểu), xóa. Một cài đặt duy nhất dùng giao thức S3 (AWS SDK cho Java v2, đường dẫn kiểu path-style, địa chỉ cấu hình được). Mã nghiệp vụ không thấy S3.
  - Máy phát triển và CI tiếp tục dùng `pgsty/minio` đang có trong Compose; kiểm thử tích hợp dùng cùng ảnh qua Testcontainers.
  - Một bucket, mỗi dịch vụ một tiền tố (`leasing/`). Thông tin đăng nhập kho đọc từ biến môi trường của từng dịch vụ; máy phát triển có thể dùng chung một tài khoản, máy chủ thật tách tài khoản (6.8).
  - Chọn kho cho máy chủ thật để kế hoạch triển khai. Điều kiện: nói giao thức S3, có ký đường dẫn, sao lưu hằng đêm được.
- **Đổi sau:** thấp: đổi kho chỉ đổi cấu hình, nếu kho mới nói S3.

<a id="q-43"></a>
#### Q-43. Luồng tải lên, giới hạn, đường link có thời hạn

- **Nguồn:** 6.4, 6.8, mục 9.
- **Sửa khi xây (2026-11-29, việc 6 của kế hoạch 2a):** thư viện tự áp giới hạn loại và cỡ tệp ngay khi ký đường tải lên (không trông vào việc từng dịch vụ gọi bước kiểm trước), và mỗi khóa tệp chỉ ghi được một lần: đường `PUT` ký kèm `If-None-Match: *`, nên tải lần hai hoặc ký lại cho một khóa đã có tệp đều bị kho từ chối (412). Người tải phải gửi đúng ba tiêu đề đã ký. Hệ quả cho kho của máy chủ thật: phải hỗ trợ `If-None-Match` trên `PUT` và CORS cho phép tiêu đề đó.
- **Quyết định (quyết định 29/11):**
  - Luồng: giao diện xin đường tải lên (gửi loại tệp, kích thước) → dịch vụ kiểm giới hạn, tạo bản ghi tệp "chờ", ký đường `PUT` có kèm `Content-Type` và `Content-Length` (kho từ chối tệp khác kích thước đã khai), hạn 15 phút → giao diện tải thẳng lên kho → giao diện báo xong → dịch vụ đọc thông tin tệp trên kho, khớp kích thước và kiểu thì gắn vào đối tượng. Bản ghi "chờ" quá 24 giờ bị xóa cùng tệp.
  - Khóa tệp: `leasing/<loại>/<uuid>`; không chứa tên người hay số giấy tờ.
  - Giới hạn: ảnh JPEG, PNG, HEIC tối đa 10 MB mỗi ảnh (ảnh điện thoại thường 3–8 MB); tệp hợp đồng PDF hoặc DOCX tối đa 20 MB. Giao diện nên thu ảnh về JPEG khoảng 1600 px trước khi tải, vì mạng tại hiện trường chậm. Đường công khai của khách (ảnh sự cố) giữ giới hạn 5 MB của 6.8.
  - Đường tải xuống ký hạn 10 phút, chỉ cấp qua API có đăng nhập và kiểm vai trò.
- **Cài đặt hay mã:** giới hạn là thuộc tính cấu hình của dịch vụ.
- **Đổi sau:** thấp.

<a id="q-44"></a>
#### Q-44. Ảnh giấy tờ và dữ liệu cá nhân

- **Nguồn:** mục 9, mục 10.
- **Quyết định (quyết định 29/11):** ảnh giấy tờ, số giấy tờ, ngày sinh chỉ trả về qua API của Cho thuê cho `ADMIN`, `STAFF`; không đi theo sự kiện nào; không ghi vào log. Xóa ảnh giấy tờ sau khi hợp đồng kết thúc: chưa làm, chờ ý kiến pháp lý (mục 10).
- **Đổi sau:** thấp.

### H. Thư viện chung và Tài sản

<a id="q-45"></a>
#### Q-45. Củng cố thư viện chung trước bên nhận đầu tiên

- **Nguồn:** `docs/nhat-ky-xay-dung.md`, "Còn treo sau kế hoạch 1".
- **Quyết định (quyết định 29/11):** làm hết ở kế hoạch 2a, trước khi Cho thuê nghe sự kiện:
  1. Tách điều kiện bật của chống trùng và của factory hàng đợi lỗi; dịch vụ đặt `listener.type=direct` thì khởi động lỗi có lời rõ ràng.
  2. Bật plugin shovel trong Compose; thêm số đo độ sâu từng `.dlq`; ghi cách phát lại trong `libs-common.md`.
  3. Tiến trình đẩy: bật `mandatory`, nhận tin bị trả về, ghi log và đếm; bộ lập lịch riêng cho tiến trình đẩy.
  4. Bảng chờ gửi thêm cột số lần thử và lỗi cuối; ghi log `ERROR` mỗi lần; số đo số lần thử lớn nhất. Không bỏ qua dòng lỗi (giữ thứ tự).
  5. Chuyển `ConcurrencyHandler` vào `libs/common`.
  6. Không tới được Keycloak: 503 `AUTH_UNAVAILABLE` dạng problem+json; lỗi đi qua `/error` cũng theo dạng này.
  7. Test đầu cuối "gửi lại chỉ xử lý một lần" và "sai thứ tự giữ bản mới" với bên nhận bản sao phòng của Cho thuê.
  8. Gateway chỉ chuyển `/api/<dịch vụ>/v*/**`.
  9. Bản sao của Cho thuê không đặt khóa ngoại sang bản sao cha.
  10. Thêm `FileStorage` (Q-42), chặn mặc định vai trò (Q-40).
- Không làm ở kế hoạch 2: mỗi commit một ảnh riêng trên `main` (giữ như hiện nay); các mục "để kế hoạch triển khai".
- **Đổi sau:** thấp.

<a id="q-46"></a>
#### Q-46. "Dùng lại" chủ nhà, cơ sở, phòng đã ngừng

- **Nguồn:** `CLAUDE.md` điểm còn mở; 10#4.
- **Quyết định (quyết định 29/11):** thêm `POST /v1/owners/{id}/reactivate`, `/v1/properties/{id}/reactivate`, `/v1/units/{id}/reactivate`, chỉ `ADMIN`. Đã đang dùng thì 200, không sự kiện. Dùng lại cơ sở đòi chủ nhà đang dùng; dùng lại phòng đòi cơ sở đang dùng (409 `PARENT_INACTIVE`); phòng villa vẫn chịu chỉ mục "một đơn vị đang dùng". Phát sự kiện `...upserted` như mọi lần sửa. Vẫn không có xóa.
- **Đổi sau:** thấp.

<a id="q-47"></a>
#### Q-47. Ngừng dùng phòng đang có hợp đồng

- **Nguồn:** 10#1, 10#5; 6.8.
- **Quyết định (quyết định 29/11):** property-service nghe `ContractUpserted`, giữ bản sao tối thiểu (hợp đồng, phòng, trạng thái). "Đang có hợp đồng" = "có hiệu lực" hoặc "đã báo kết thúc". Ngừng dùng phòng hoặc cơ sở có hợp đồng như vậy: 409 `HAS_ACTIVE_CONTRACT`. Nhận hợp đồng có hiệu lực trên phòng đã ngừng: ghi log cảnh báo và đếm, không tự đảo.
- **Đổi sau:** thấp.

### I. Biên bản, tệp hợp đồng, tạm trú

<a id="q-48"></a>
#### Q-48. Biên bản bàn giao

- **Nguồn:** 01#8, 06#5; 11b mục 6.
- **Quyết định (quyết định 29/11):** biên bản lấy hạng mục từ bản sao đồ đạc của phòng; ảnh theo khu vực, có dấu thời gian chụp do máy chủ ghi lúc nhận ảnh; chữ ký khách là ảnh PNG vẽ trên màn hình; khóa sau khi ký hoặc sau khi người vận hành khóa với ghi chú "khách không ký". Bổ sung sau khi khóa: lập phụ lục mới gắn vào biên bản cũ, không mở khóa.
- **Đổi sau:** thấp.

<a id="q-49"></a>
#### Q-49. Tệp hợp đồng và mẫu hợp đồng

- **Nguồn:** 05#8, 11#9; 11b mục 7.
- **Quyết định (quyết định 29/11):** hợp đồng có danh sách tệp đính kèm (loại: hợp đồng đã ký, phụ lục, khác; ngày; người tải). Mẫu hợp đồng là tệp DOCX có chỗ điền dạng `{{ten_truong}}`; hệ thống sinh tệp DOCX đã điền, người vận hành in và ký. Không chuyển sang PDF ở phần 1. Danh sách trường điền sẵn chốt ở kế hoạch 2e.
- **Đổi sau:** thấp.

<a id="q-50"></a>
#### Q-50. Tạm trú

- **Nguồn:** 02#5; 8.1 bước 5.
- **Quyết định (quyết định 29/11):** trạng thái tạm trú (chưa / đã đăng ký, ngày đăng ký) là trường của hợp đồng, nhân viên đánh dấu được, đi theo `ContractUpserted`. Không có sự kiện riêng.
- **Đổi sau:** thấp.

### J. Bổ sung sau khi xây kế hoạch 2b (2026-11-30)

Các mục dưới đây đến từ rà soát toàn nhánh của kế hoạch 2b (xem `docs/nhat-ky-xay-dung.md`, "Kế hoạch 2b, còn treo"). Nhóm xây đề xuất; **chủ dự án đã duyệt cả năm mục Q-51…Q-55 ngày 2026-11-30** (cùng lúc duyệt kế hoạch 2c). Kế hoạch 2c xây theo.

<a id="q-51"></a>
#### Q-51. Bản tính không có dòng nào

- **Câu hỏi:** hợp đồng trả sau, cọc 0, kích hoạt đúng hạn cho ra hóa đơn đầu không có dòng; một kỳ cũng có thể không có khoản nào cho một hợp đồng.
- **Quyết định (quyết định 30/11):** Cho thuê **không tạo và không phát** bản tính rỗng ở lần tính đầu. Kích hoạt như vậy trả `firstReceivable: null`. Số bản tính trong sự kiện kỳ chỉ đếm bản tính có dòng. Riêng khi **tính lại** làm một bản tính đã phát thành rỗng thì vẫn phát với cờ "hủy" như Q-30.
- **Lý do:** Tài chính không phải nhận rồi bỏ một hóa đơn 0 đồng; khách không nhận hóa đơn trống.
- **Đổi sau:** thấp.

<a id="q-52"></a>
#### Q-52. Khách của hợp đồng đang chạy phải còn cách liên hệ

- **Quyết định (quyết định 30/11):** sửa khách thuê đang đứng tên một hợp đồng "có hiệu lực" hoặc "đã báo kết thúc" mà xóa cả điện thoại lẫn email thì bị từ chối (409 `TENANT_CONTACT_REQUIRED`). Cùng điều kiện với lúc kích hoạt.
- **Đổi sau:** thấp.

<a id="q-53"></a>
#### Q-53. Ai xóa được tệp

- **Quyết định (quyết định 30/11):** nhân viên xóa được ảnh giấy tờ, ảnh đồng hồ, và tệp đính kèm của hợp đồng còn **nháp**. Tệp đính kèm của hợp đồng đã kích hoạt chỉ quản trị xóa được. Mỗi lần xóa ghi một dòng log `INFO` gồm mã tệp, loại, mã chủ thể và người xóa (không có tên tệp hay dữ liệu cá nhân).
- **Lý do:** hợp đồng đã ký là chứng cứ; chưa có nhật ký thao tác (6.6) nên ít nhất phải còn dấu trong log.
- **Đổi sau:** thấp.

<a id="q-54"></a>
#### Q-54. Tệp tải dở không khóa việc tải ảnh

- **Quyết định (quyết định 30/11):** giới hạn số ảnh mỗi chủ thể chỉ đếm tệp đã gắn và tệp chờ còn trong hạn đường tải lên (15 phút). Tệp chờ quá hạn không còn tải lên được nên không tính; nó vẫn bị dọn sau 24 giờ.
- **Đổi sau:** thấp.

<a id="q-55"></a>
#### Q-55. Chỉ số đầu của hợp đồng và mốc tính điện nước

- **Câu hỏi:** kỳ đầu tiên của một hợp đồng tính điện nước từ chỉ số nào khi biên bản nhận phòng (2d) chưa có.
- **Quyết định (quyết định 30/11):** mỗi hợp đồng trên phòng có đồng hồ có một **lần đọc nhận phòng** cho từng đồng hồ (chỉ số, ngày, ảnh tùy chọn), nhập trên hợp đồng đã kích hoạt; biên bản nhận phòng của 2d ghi vào đúng chỗ này. Kỳ đầu của hợp đồng tính từ lần đọc nhận phòng; các kỳ sau tính từ lần đọc của kỳ trước. Thiếu lần đọc nhận phòng thì chốt kỳ bị chặn, nêu tên phòng (đúng Q-22).
- **Ví dụ:** P.304 nhận phòng 16/11 điện 2.740; đọc 25/11 là 2.770; kỳ 11 tính 30 kWh = 60.000. Khớp dữ liệu mẫu.
- **Đổi sau:** thấp.

**Chưa quyết, để chủ dự án:** hợp đồng đang chạy giữ chủ nhà chép lúc kích hoạt khi cơ sở đổi chủ (gắn với điểm mở 10#2); khoản phí đã đặt ngày ngừng ở tương lai chưa bỏ ngừng được; hợp đồng hết hạn mà không gia hạn được sẽ chặn phòng tới khi có báo trả và quyết toán (2d).

### Các điểm mở không thuộc Cho thuê

Để kế hoạch của dịch vụ tương ứng chốt, không quyết ở đây: 03#12, toàn bộ 04, 06#6, 06#8, 06#10, 07 (trừ 07#4, 07#9, 07#10 đã trả lời ở Q-04, Q-05, Q-34), 08 (trừ 08#6: Cho thuê không nhận sự kiện tự động từ Bảo trì; khoản phát sinh mang mã sự cố tùy chọn, Q-21), 09, 10#2, 10#3, 10#7, 11#7, 11#8, 11#12 (Cho thuê lưu cờ "hợp đồng đã sửa riêng lịch hoặc phí" để giao diện hiện "theo mặc định của cơ sở"; chưa có thao tác áp hàng loạt), 12#3, 12#4, 12#7, 12#8, 12#10.

## 3. Việc vẫn chưa quyết được

Chỉ những câu cần thông tin mà chỉ chủ dự án có (điểm 2 đã có lời đáp, giữ lại để số thứ tự không lệch):

1. **Mẫu hợp đồng thật** (tệp Word đang dùng): cần trước kế hoạch 2e để đặt danh sách trường điền sẵn.
2. **Sửa dữ liệu mẫu P.201** theo [Q-16](#q-16): **chủ dự án đã duyệt sửa ngày 2026-11-29**, không còn chờ quyết. Số đọc mẫu chọn theo ví dụ của Q-16: P.201 dùng 230 kWh đến lần đọc 25/11 và 35 kWh từ đó đến ngày ra 30/11, tiền điện 540.000 + 70.000 = 610.000 ₫ (thay cho 645.000 ₫). Việc còn lại là sửa `docs/man-hinh/du-lieu-mau.md` và các số kéo theo (liệt kê ở Q-16), đang được làm riêng.
3. **Pháp lý giá điện cho người thuê** (mục 10): không chặn mã, nhưng quyết định bảng giá nhập vào hệ thống trước khi dùng thật.
4. **Tên ngân hàng và tệp sao kê mẫu:** không chặn kế hoạch 2; cần trước kế hoạch 3.

## 4. Phạm vi đề xuất cho kế hoạch 2

Leasing-service chia thành năm kế hoạch nhỏ, theo thứ tự phụ thuộc. Mỗi kế hoạch kết thúc bằng `./mvnw -B verify` xanh, cụm Compose chạy được, tài liệu `docs/dich-vu/leasing-service.md` và nhật ký cập nhật.

**2a. Củng cố nền và khung leasing-service.** Mười việc của [Q-45](#q-45); thao tác dùng lại ở property-service ([Q-46](#q-46)); `FileStorage` với MinIO trong Testcontainers. Dựng module `leasing-service` (database, Flyway, Dockerfile, Compose, route gateway) và bên nhận bản sao chủ nhà, cơ sở, phòng, đồ đạc. Kiểm chứng: tạo phòng ở property-service, thấy bản sao ở leasing; test đầu cuối sự kiện trùng và sai thứ tự xanh; `smoke.sh` có bước kiểm leasing.

**2b. Khách thuê, hợp đồng, kích hoạt, hóa đơn đầu.** Khách thuê (kèm ảnh giấy tờ qua `FileStorage`), hợp đồng nháp, lịch đóng tiền (bốn tổ hợp), cấu hình phí có ngày hiệu lực ở cơ sở và ghi đè ở hợp đồng, giai đoạn giá, kích hoạt với ràng buộc chống chồng lịch, hóa đơn đầu, `ContractUpserted`, `ReceivableCalculated` loại hóa đơn đầu, gia hạn, rút ngắn, tệp đính kèm, API lịch phòng, phát lại toàn bộ. property-service nghe `ContractUpserted` và chặn ngừng dùng ([Q-47](#q-47)). Kiểm chứng: hóa đơn đầu của P.401 = 11.967.742 và P.304 = 9.750.000 trong test; bốn tổ hợp lịch cho đúng dòng tiền thuê; kích hoạt chồng lịch bị từ chối (test song song); ngừng dùng phòng có hợp đồng trả 409.

**2c. Đồng hồ, kỳ và tính tiền hằng tháng.** Đồng hồ, lần đọc (ảnh, thay đồng hồ, cảnh báo bất thường), kỳ (mở bằng việc định kỳ, chốt tuần tự), khoản phát sinh, bộ tính (gán kỳ, hai con trỏ, chia ngày, bậc thang theo từng kỳ, ngày 29–31), `BillingPeriodUpserted`, `ReceivableCalculated` loại kỳ, tính lại tự động và bằng tay, khai báo hai sự kiện của Tài chính và bên nghe trạng thái hóa đơn. Kiểm chứng: dựng lại kỳ 11 của dữ liệu mẫu trong một test tích hợp: 10 bản tính Apartment, tổng 67.004.500, số bản tính trong sự kiện kỳ = 10; hợp đồng đóng ngày 16 ra hạn 16/12, phát hành 07/12; ràng buộc "mỗi ngày tiền thuê một lần" bị cơ sở dữ liệu giữ.

**2d. Trả phòng và quyết toán.** Biên bản nhận và trả phòng (hạng mục, ảnh theo khu vực, chữ ký, khóa, phụ lục, so sánh), báo trả, hủy báo trả, quyết toán (con trỏ, đoạn cuối, dòng nhập tay, gợi ý hoàn), các điều kiện chặn, đóng dòng lịch, `ReceivableCalculated` loại quyết toán, nghe "cọc đã xử lý xong". Kiểm chứng: kịch bản P.201 (với số điện đã sửa theo Q-16) cho đúng hóa đơn cuối; phòng trống từ 01/12; hợp đồng trả sau ra giữa tháng thu đúng số ngày; sự kiện "cọc đã xử lý xong" giả lập chuyển hợp đồng sang "đã kết thúc".

**2e. Nhập hợp đồng đang chạy và mẫu hợp đồng.** Biểu mẫu nhập (cọc, nợ, mốc T, chỉ số mở đầu, lịch), `OpeningBalanceUpserted`, sửa và hủy trước kỳ đầu, biên bản bổ sung, sinh tệp DOCX từ mẫu. Kiểm chứng: nhập P.202 rồi chốt kỳ 9 cho đúng tiền thuê tháng 10, điện nước 26/08–25/09, phí tháng 9; sửa số dư mở đầu phát phiên bản mới; sinh hợp đồng từ mẫu thử có đủ trường, tiếng Việt nguyên dấu.

Mỗi kế hoạch viết sau khi kế hoạch trước xây xong. Tài chính (kế hoạch 3) bắt đầu sau 2d; 2e có thể làm song song với kế hoạch 3 nếu cần.
