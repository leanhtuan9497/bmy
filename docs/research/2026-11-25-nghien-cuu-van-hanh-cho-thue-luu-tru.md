# Nghiên cứu: quản lý và vận hành villa, căn hộ cho thuê ngắn hạn và dài hạn

Ngày: 2026-11-25

Bối cảnh: chủ sở hữu tự vận hành khoảng 3–4 căn, đang làm thủ công, dự định nhận vận hành hộ cho các chủ nhà khác (chủ nhà chỉ quan tâm doanh thu) và tự xây phần mềm để dùng.

Lưu ý về độ tin cậy: phần lớn nguồn là blog của các hãng phần mềm hoặc của chính các công ty được nhắc tới, nên là lời tự giới thiệu. Phần thuế và pháp lý Việt Nam có nguồn mâu thuẫn nhau, phải đối chiếu văn bản gốc hoặc hỏi kế toán, luật sư trước khi áp dụng.

---

## 1. Bản đồ phần mềm có sẵn

| Nhóm | Ví dụ | Mạnh ở | Yếu ở |
|---|---|---|---|
| Cho thuê ngắn hạn (kiểu Airbnb) | Guesty, Hostaway, Lodgify, Hospitable, Hostfully | Đồng bộ kênh bán, nhắn tin khách, giao việc dọn dẹp, báo cáo cho chủ nhà | Hợp đồng dài hạn, điện nước |
| Khách sạn / căn hộ dịch vụ | Mews, RMS Cloud, Cloudbeds | Một hệ thống cho cả đêm lẻ lẫn ở nhiều tháng, giá ngày/tuần/tháng, hóa đơn hàng tháng | Nặng, thiết kế cho khách sạn |
| Cho thuê dài hạn | Buildium, AppFolio; Việt Nam có Resident, LOZIDO | Hợp đồng, thu tiền định kỳ, chỉ số điện nước, yêu cầu sửa chữa | Không có lịch đặt phòng hay kênh bán |

Phần mềm Việt Nam tìm được chỉ thuộc hai đầu: khách sạn/homestay (Sapo, KiotViet Hotel, ezCloud) hoặc nhà trọ/dài hạn (Resident). Không tìm thấy sản phẩm Việt nào làm tốt cả ngắn hạn lẫn dài hạn.

### Các khối chức năng lặp lại ở mọi hệ thống

- **Tài sản:** tòa nhà → villa/căn hộ → phòng, kèm tiện nghi và trạng thái.
- **Lịch và đặt phòng:** lịch trống, giữ chỗ, check-in/out, chống đặt trùng.
- **Giá:** theo đêm, tuần, tháng, mùa, số đêm tối thiểu.
- **Hợp đồng dài hạn:** kỳ thanh toán, đặt cọc, gia hạn, điện nước theo chỉ số đầu–cuối kỳ.
- **Kênh bán:** đồng bộ Airbnb, Booking.com, Agoda về một kho phòng chung.
- **Vận hành:** dọn phòng, bảo trì, giao việc qua điện thoại.
- **Tài chính:** hóa đơn, công nợ, thu chi, bảng kê cho chủ nhà (doanh thu trừ phí quản lý và chi phí).
- **Khách:** hồ sơ, giấy tờ, nhắn tin.

### Ghi chú kỹ thuật

- **Chống đặt trùng:** villa và căn hộ là từng căn cụ thể, nên khóa theo từng căn và khoảng ngày ngay trong cơ sở dữ liệu (ràng buộc loại trừ theo khoảng ngày). Cách đếm số phòng theo loại của khách sạn không hợp bằng.
- **Thao tác đặt phòng:** kiểm tra trống và ghi nhận phải nằm trong một giao dịch; dùng mã đặt phòng làm khóa chống gửi trùng.
- **Đồng bộ kênh bán:** đặt trùng thường do đồng bộ chậm 10–15 phút hoặc sửa tay ở nhiều nơi. Giải pháp chung là một kho phòng duy nhất, mọi thay đổi giá và lịch chỉ làm ở một chỗ.

---

## 2. Vận hành khách ngắn hạn

### Vòng đời một lượt khách

1. **Đặt phòng:** gửi xác nhận ngay.
2. **Trước ngày đến 3 ngày:** gửi hướng dẫn check-in, giờ nhận phòng, nội quy.
3. **Sáng ngày đến:** gửi mã cửa riêng cho khách (nếu dùng khóa thông minh), kiểm tra mã kích hoạt đúng giờ.
4. **Sáng hôm sau:** hỏi thăm.
5. **Trả phòng:** kiểm tra hư hỏng ngay. Các nền tảng giới hạn thời gian khiếu nại (Vrbo cho 14 ngày, số tiền không vượt quá tiền cọc).
6. **Dọn phòng giữa hai lượt khách.**
7. **Xin đánh giá.**

### Dọn phòng

- **Hạn xong:** ít nhất 2 giờ trước khi khách mới đến.
- **Xác nhận bằng ảnh:** checklist từng phòng kèm ảnh và giờ hoàn thành. Người dọn báo "xong" chưa chứng minh phòng sẵn sàng.
- **Đồ vải:** một nguồn khuyên 3 bộ cho mỗi giường (trên giường, dự trữ, đang giặt).
- **Trước khi dọn:** xác nhận giờ trả phòng thực tế, giờ khách kế tiếp đến, yêu cầu trả phòng muộn, cách vào nhà và phương án dự phòng.

### Tiền cọc hư hỏng

- Chính sách phải viết rõ: thu bao nhiêu, khi nào, bao gồm và không bao gồm gì, hạn báo hư hỏng, hạn hoàn cọc.
- Nói với khách từ sớm trong quá trình đặt.
- Hao mòn thông thường không được trừ cọc.
- Cọc nhỏ có thể không đủ: một chủ nhà kể cọc 200 EUR trong khi thiệt hại hơn 800 EUR.

---

## 3. Vận hành khách dài hạn

- **Đặt cọc:** phổ biến 1–2 tháng tiền thuê. Ghi rõ khi nào hoàn, khi nào khấu trừ, hạn hoàn sau bàn giao.
- **Điện nước:** đồng hồ riêng hay chung, giá nhà nước hay giá tự đặt; ai chịu phí quản lý, gửi xe, rác.
- **Tăng giá:** thời điểm và tỷ lệ tăng ghi ngay trong hợp đồng.
- **Chấm dứt sớm:** thời hạn báo trước và xử lý cọc cho cả hai phía.
- **Chưa tìm được:** quy trình biên bản bàn giao, chốt chỉ số khi trả phòng.

---

## 4. Nhận vận hành hộ chủ nhà

### Ba mô hình tính phí

| Mô hình | Cách tính | Ai chịu rủi ro phòng trống |
|---|---|---|
| Hoa hồng | % doanh thu, phổ biến nhất. Một nguồn nêu 10–50%, trung bình 25–30% (thị trường nước ngoài) | Chủ nhà |
| Thu nhập đảm bảo | Trả chủ nhà số cố định hàng tháng, giữ phần vượt | Người vận hành |
| Kết hợp | Phí cố định cộng % thấp hơn, ví dụ 300 USD + 10% | Chia đôi |

Ví dụ Việt Nam duy nhất tìm được: một dự án villa nghỉ dưỡng có tổng khấu trừ khoảng 30–45% doanh thu cho thuê (bài đã cũ).

### Phải chốt trong hợp đồng với chủ nhà

- Phí tính trên doanh thu gộp hay sau khi trừ phí nền tảng.
- Chi phí nào chủ nhà chịu: dọn dẹp, sửa chữa, vật tư, điện nước.
- Kỳ đối soát và ngày trả tiền.
- Các khoản phụ thu, để chủ nhà không bị bất ngờ.

### Giữ tiền hộ

- Không trộn tiền của chủ nhà và tiền cọc của khách với tiền hoạt động.
- Mỗi chủ nhà một sổ riêng, dù tiền nằm chung một tài khoản ngân hàng.
- Theo dõi tiền cọc riêng, kèm hạn hoàn.
- Đối soát định kỳ.
- Các nguồn này nói về luật Mỹ; chưa tìm được quy định tương ứng ở Việt Nam.

### Bảng kê cho chủ nhà thường gồm

Doanh thu đặt phòng, phí nền tảng, phí dọn dẹp, hoa hồng quản lý, chi phí (sửa chữa, làm vườn, vật tư), số tiền thực trả.

---

## 5. Giá và chỉ số

### Chỉ số

- **Tỷ lệ lấp đầy:** số đêm có khách chia số đêm có thể bán.
- **Giá trung bình mỗi đêm (ADR):** doanh thu chia số đêm đã bán.
- **Doanh thu trên mỗi đêm có thể bán (RevPAR):** lấp đầy nhân ADR. Nên nhìn đầu tiên vì tính cả đêm trống.
- **Số đêm trung bình mỗi lượt:** ở lâu hơn thì ít lượt dọn hơn với cùng doanh thu.

### Nguyên tắc quản lý doanh thu (từ ngành khách sạn)

- **Kiểm soát kho phòng, không chỉ giá:** số đêm tối thiểu và chặn ngày đến là công cụ chọn booking nào được nhận, dùng để giữ ngày cao điểm khỏi bị lấp sớm bằng booking giá trị thấp.
- **Đêm lẻ kẹt giữa hai booking:** nới số đêm tối thiểu cho các khe này.
- **Giảm giá theo độ dài lưu trú:** giảm sâu hơn cho 3+ hoặc 5+ đêm để bớt lượt dọn.
- **Tốc độ bán:** ngày bán nhanh hơn bình thường thì tăng giá; ngày bán chậm thì khuyến mãi hoặc đổi kênh. Bán hết quá nhanh nghĩa là giá đang thấp.
- **Đặt sát ngày:** một phần đáng kể doanh thu đến trong 7–14 ngày cuối.
- **Giảm giá đặt sớm:** đi kèm điều kiện hủy chặt và thanh toán trước, tránh khách hủy rồi đặt lại rẻ hơn.

---

## 6. Bảo trì villa

- **Hàng ngày:** vớt rác hồ bơi, kiểm tra côn trùng.
- **Mỗi 3 tháng:** vệ sinh máy lạnh, cả dàn nóng lẫn dàn lạnh.
- **Mỗi 6 tháng:** kiểm tra bơm lọc hồ bơi, hệ thống điện, vệ sinh bồn nước và cống.
- **Hàng tháng:** kiểm tra tổng thể, kiểm kê đồ đạc và vật tư.
- **Lịch sử theo thiết bị:** không ghi lại thì cùng một máy hỏng đi hỏng lại mà không ai nhận ra.

---

## 7. Cách các tập đoàn và nhà vận hành lớn làm

### Sonder: thuê lại rồi cho thuê, phá sản tháng 11/2025

- Mô hình: ký hợp đồng thuê dài hạn với giá cố định, rồi cho thuê ngắn hạn.
- Vì sao sụp: nghĩa vụ trả tiền thuê cố định dài hạn không khớp với nhu cầu lưu trú ngắn hạn, biến động theo mùa. Tăng trưởng bằng cách ký thêm hợp đồng thuê làm doanh thu tăng ngay cả khi từng căn không có lãi.
- Bài học theo CEO của Kasa (đối thủ, nên có lợi ích riêng): dùng hợp đồng quản lý thu phí như các công ty quản lý khách sạn, không ôm tiền thuê cố định.

### Vacasa: tăng trưởng bằng mua lại, bị bán cho Casago tháng 4/2025

- Mua nhiều công ty quản lý địa phương, gộp vào mô hình tập trung.
- Hậu quả: chất lượng dịch vụ giảm, chủ nhà bỏ đi, đánh giá của khách kém. Định giá giảm khoảng 97% so với đỉnh.
- Casago vận hành theo kiểu nhượng quyền cho đội địa phương.
- Bài học: chất lượng tại chỗ và giữ chân chủ nhà quan trọng hơn quy mô.

### AvantStay: kiểm soát chất lượng (theo tài liệu của chính họ)

- Ba lần kiểm tra giữa hai lượt khách: sau khi khách trả phòng, sau khi dọn, trước khi khách đến.
- Checklist dọn phòng 100 điểm, bắt buộc chụp ảnh trong quá trình dọn.
- Người kiểm tra tách riêng khỏi người dọn.
- Kiểm tra định kỳ mỗi quý để phát hiện sớm việc cần bảo trì.
- Lỗi được ghi kèm ảnh và gắn mức ưu tiên.
- Một ứng dụng riêng cho đội hiện trường và thợ: phiếu việc, lịch, điều phối, duyệt chi phí, hướng dẫn và tiêu chuẩn.
- Người dọn được trả cao hơn thị trường và thưởng theo điểm chất lượng.
- Phản hồi của khách quay về đội vận hành để tìm lỗi lặp lại.

### Blueground: căn hộ đủ nội thất cho thuê từ một tháng

- Ký thuê 1–3 năm với chủ nhà, trang bị nội thất, cho thuê lại từ một tháng trở lên, trung bình khoảng 6 tháng.
- Khách: chuyên gia chuyển công tác, người làm việc từ xa, khách công ty.
- Phần mềm tự xây: đặt phòng trực tuyến, ứng dụng cho khách báo sự cố và thanh toán.
- Sau này thêm mô hình nhượng quyền.
- Cùng loại rủi ro tiền thuê cố định như Sonder, nhưng lượt khách dài hơn nên nhu cầu ổn định hơn.

### M Village (Việt Nam)

- Bắt đầu bằng thuê lại dài hạn các căn chưa khai thác tốt, tự cải tạo, cho thuê cả ngắn hạn lẫn dài hạn.
- Theo Forbes Việt Nam 2023, khoảng một phần ba cơ sở vận hành theo mô hình thu phí: chủ nhà bỏ tiền đầu tư theo thiết kế của M Village, M Village lo tuyển người, trả lương, tiếp thị và hưởng phí dịch vụ.
- Hướng mới là tập trung vào năng lực vận hành, chủ nhà tự đầu tư.
- Rủi ro được nêu: bỏ tiền cải tạo trước, chỉ thu tiền phòng sau khi đạt lấp đầy ổn định.

### Ascott, Elite Havens

- **Ascott:** mô hình linh hoạt, cùng một cơ sở phục vụ từ vài đêm đến ở dài hạn, kèm dọn phòng và lễ tân. Không tìm được tiêu chuẩn vận hành chi tiết.
- **Elite Havens (villa cao cấp Bali, Phuket):** là đại diện duy nhất của chủ villa, các đại lý khác đặt qua họ. Mỗi villa có quản lý villa điều phối ăn uống, nhân viên, hoạt động; một chuyên viên làm việc với khách trước khi đến. Không tìm được mức phí.

### Tiêu chuẩn nghề: VRMA

- Hiệp hội quản lý nhà nghỉ dưỡng có bộ tiêu chuẩn công nhận, chia bốn mảng: hành chính, quan hệ khách, dịch vụ cho chủ nhà, tiếp thị.
- Có hướng dẫn dọn phòng riêng và chứng chỉ cho người dọn, người kiểm tra.
- Tài liệu gốc: https://www.vrma.org/Portals/0/Images/Industry/VRMA%20Accreditation%20Standards.pdf

### Điểm chung rút ra

- **Mô hình thu phí an toàn hơn mô hình thuê lại:** hai công ty lớn nhất theo kiểu thuê lại hoặc tăng trưởng nóng đều gãy; M Village cũng đang chuyển sang thu phí.
- **Chất lượng đến từ quy trình kiểm tra có bằng chứng**, không đến từ lòng tin vào người dọn.
- **Giữ chân chủ nhà là sống còn:** báo cáo minh bạch, đúng hạn.
- **Vận hành tại chỗ không tập trung hóa được hoàn toàn.**

---

## 8. Bắt đầu và mở rộng

- Công ty quản lý bỏ qua việc dựng quy trình và nhận khách quá sớm thường thất bại trong 12–18 tháng đầu.
- Dựng trước: sổ riêng cho từng chủ nhà, theo dõi tiền cọc kèm hạn hoàn, quy trình bảo trì.
- Chọn công cụ trước căn đầu tiên, vì đổi về sau rất tốn công.
- Thuê thêm người khi vượt khoảng 10–15 căn, nhưng quy trình phải có trước.
- Excel, nhóm chat và dặn miệng thường chịu được đến khoảng 40–60 căn (số liệu từ hãng phần mềm).
- Mỗi căn mới đi qua một quy trình nhập cố định: danh mục tài sản, mẫu dọn phòng, thợ phụ trách.
- Một người vận hành khuyên dành 12–18 tháng tự làm mọi khâu trước khi mở rộng.
- Chủ nhà thường hỏi nhiều công ty cùng lúc; bên trả lời trước có lợi thế.

---

## 9. Thuế và pháp lý Việt Nam (chưa kiểm chứng)

- **Khai báo lưu trú:** chủ cơ sở phải khai báo tạm trú cho khách nước ngoài và thông báo lưu trú cho khách Việt, kể cả căn hộ cho thuê. Các nguồn nói từ 2026 Bộ Công an dùng chung một hệ thống điện tử; ngày hiệu lực giữa các nguồn chưa thống nhất.
- **Mức phạt:** một nguồn dẫn Nghị định 282/2025, phạt 3–5 triệu đồng khi không khai báo cho 1–3 khách nước ngoài.
- **Thuế cho thuê nhà 2026:** phần lớn nguồn nói doanh thu từ 500 triệu đồng/năm trở xuống không phải nộp GTGT và TNCN (Nghị định 68/2026); trên ngưỡng thì GTGT 5% doanh thu, TNCN 5% phần vượt. Một nguồn nêu ngưỡng 1 tỷ đồng theo Nghị định 141/2026. Hai nguồn mâu thuẫn.
- **Lưu trú ngắn ngày:** một nguồn lưu ý quy định cho thuê nhà không bao gồm dịch vụ lưu trú, nên thuê ngắn hạn có thể thuộc chế độ thuế khác. Chưa xác nhận được.
- **Cho thuê ngắn ngày trong chung cư ở TP.HCM:** đang được đưa vào khuôn khổ, yêu cầu đăng ký cơ sở lưu trú.
- **Hóa đơn điện tử cho thuê ngắn hạn:** chưa tìm được thông tin.
- **Giữ tiền hộ chủ nhà:** chưa tìm được quy định.

---

## 10. Những chỗ còn trống

- Quy trình bàn giao và chốt chỉ số khi khách dài hạn trả phòng.
- Mức phí quản lý thực tế ở Việt Nam cho villa và căn hộ.
- Thuế đối với lưu trú ngắn ngày và hóa đơn điện tử.
- Tiêu chuẩn vận hành chi tiết của Ascott, Oakwood, Frasers.
- Cách kết nối kỹ thuật với Airbnb, Booking.com, Agoda cho một hệ thống tự xây.

---

## 11. Quy trình hàng tháng cho phòng thuê dài hạn (Việt Nam)

### Lịch cố định hàng tháng

Một nguồn đề xuất lịch chuẩn, áp dụng chung cho mọi phòng thay vì mỗi phòng một ngày:

- **Ngày 25:** đọc đồng hồ điện nước.
- **Ngày 26–27:** gửi hóa đơn.
- **Ngày 5 tháng sau:** hạn đóng tiền.
- **Ngày 6:** bắt đầu nhắc phòng chưa đóng.

Sai sót khi ghi chỉ số và tính tiền hàng tháng được nêu là nguyên nhân hàng đầu gây tranh chấp. Cách minh bạch nhất là đồng hồ riêng từng phòng, chốt theo kỳ cố định.

### Giá điện: rủi ro pháp lý lớn

- Nghị định 133/2026/NĐ-CP (hiệu lực 25/5/2026): chủ nhà thu tiền điện của người thuê cao hơn quy định có thể bị phạt 20–30 triệu đồng và buộc hoàn trả phần thu sai.
- Chủ nhà không được tự đặt một mức giá cố định cho mọi người thuê; phải tính theo phương pháp quy định (biểu giá bậc thang của ngành điện).
- Ghi phần chênh lệch vào mục "chi phí khác" vẫn bị coi là vi phạm, theo một luật sư được báo dẫn lời.
- Điện dùng chung (bơm nước, đèn hành lang, camera) phải tách thành phí dịch vụ hoặc phí quản lý theo thỏa thuận, không cộng vào đơn giá điện.
- TP.HCM đã giao cấp xã kiểm tra và xử lý.
- Thực tế báo chí ghi nhận nhiều chủ trọ vẫn thu 3.800–4.000 đồng/kWh; đây chính là hành vi đang bị siết.
- Tiền nước: chưa tìm được quy định phạt tương ứng.

### Hợp đồng nên ghi rõ

Giá điện nước và cách tính, phí dịch vụ, ngày chốt và hạn đóng, phí trễ hạn, thời gian báo trước khi trả phòng, điều kiện giữ và hoàn cọc.

### Nhận phòng và trả phòng

- Biên bản bàn giao là căn cứ pháp lý: danh sách thiết bị, nội thất, hiện trạng, có chữ ký hai bên.
- Biên bản và bằng chứng hiện trạng (ảnh) là cơ sở để trừ hoặc không trừ cọc.
- Phân biệt hao mòn tự nhiên với hư hỏng do lỗi.
- Khi kết thúc: biên bản thanh lý hợp đồng.
- Chưa tìm được hạn hoàn cọc theo luật.

### Đăng ký tạm trú cho người thuê

- Người ở từ 30 ngày trở lên phải đăng ký tạm trú. Nghĩa vụ thuộc về người thuê, chủ nhà có thể làm hộ qua VNeID.
- Một nguồn nêu thời hạn giải quyết 3 ngày làm việc; miễn lệ phí khi nộp qua VNeID đến hết 31/12/2026.
- Văn bản được nhắc: Nghị định 58/2026/NĐ-CP, Thông tư 116/2026/TT-BCA.

### Thu tiền và thông báo tự động

- **Đối soát chuyển khoản:** SePay, Casso, payOS báo về hệ thống mỗi khi có tiền vào tài khoản. Tạo mã QR chuyển khoản có sẵn số tiền và nội dung là mã hóa đơn; khi tiền về thì hệ thống tự đánh dấu đã thu.
- **Lưu ý:** nội dung chuyển khoản tối đa 19 ký tự, không dấu; khách có thể sửa nội dung nên phải đối chiếu thêm số tiền; thông báo có thể bị gửi trùng hoặc rớt nên cần đối soát định kỳ.
- **Zalo ZNS:** gửi hóa đơn và nhắc thanh toán qua Zalo bằng mẫu tin được duyệt trước, tính phí theo tin gửi thành công, cần tài khoản Zalo OA. Chưa có bảng giá và điều kiện chính thức.

### Chỉ số nên xem hàng tháng

Doanh thu, chi phí vận hành, tỷ lệ lấp đầy, công nợ.

### Nguồn của mục này

- https://enha.vn/blog/cach-quan-ly-nha-tro-hieu-qua
- https://resident.vn/kinh-nghiem-quan-ly-nha-tro-hieu-qua-cho-nguoi-moi-bat-dau/
- https://tromoi.com/blog/danh-cho-chu-tro/cach-quan-ly-nha-tro
- https://vnexpress.net/nhieu-chu-tro-lo-lo-neu-thu-tien-dien-dung-gia-quy-dinh-5071123.html
- https://luatvietnam.vn/tin-van-ban-moi/tu-25-5-2026-chu-nha-thu-tien-dien-cua-nguoi-thue-cao-hon-quy-dinh-bi-phat-den-30-trieu-dong-186-108536-article.html
- https://tuoitre.vn/chu-tro-thu-tien-dien-sai-se-bi-phat-nang-nguoi-thue-va-chu-nha-deu-co-noi-niem-rieng-20260503075052179.htm
- https://thuvienphapluat.vn/hoi-dap-phap-luat/quy-dinh-ve-thu-tien-dien-nha-tro-2026-nhu-the-nao-138089756.html
- https://vnbusiness.vn/nguoi-thue-tro-chu-y-gia-dien-vuot-3460-dong-la-sai-quy-dinh.html
- https://thesaigontimes.vn/saigontimes/tphcm-siet-tinh-trang-doi-gia-dien-nha-tro-thu-sai-phat-den-30-trieu-dong/
- https://luatminhkhue.vn/mau-bien-ban-ban-giao-nha-cho-thue.aspx
- https://wiki.batdongsan.com.vn/wiki/bien-ban-thanh-ly-hop-dong-thue-nha-825670
- https://luatlongphan.vn/?p=84645
- https://thuvienphapluat.vn/ma-so-thue/phap-luat-thue/huong-dan-dang-ky-tam-tru-tren-ung-dung-vneid-don-gian-nhat-44587-214332.html
- https://hatinh.gov.vn/vi/bai-viet/dang-ky-tam-tru-online-qua-vneid-theo-quy-dinh-moi
- https://www.thegioididong.com/hoi-dap/dang-ky-tam-tru-tren-vneid-1603078
- https://developer.sepay.vn/en/sepay-webhooks/doi-soat-giao-dich
- https://developer.casso.vn/webhook/thiet-lap-webhook-thu-cong
- https://api.vietqr.vn/vi/cac-dich-vu-api-khac/host-to-client
- https://fptshop.com.vn/tin-tuc/thu-thuat/zalo-zns-la-gi-174686
- https://www.brandsvietnam.com/congdong/topic/338455-Loi-ich-ma-ZNS-mang-den-cho-khach-hang-cua-doanh-nghiep

---

## 12. Tham khảo để cải thiện sản phẩm và giao diện

### Màn hình tổng quan

- Các nguồn nhấn mạnh ba thứ nên thấy đầu tiên: tỷ lệ thu (đã thu chia đã phát hành), công nợ chia theo tuổi nợ, và tỷ lệ lấp đầy theo từng cơ sở.
- Một nguồn coi tỷ lệ thu dưới 95% là dấu hiệu quy trình thu tiền có vấn đề (con số từ blog của hãng, không phải nghiên cứu).
- Không dồn mọi vai trò vào một màn hình; mỗi vai trò (chủ nhà, kế toán, vận hành) một cách nhìn riêng.

### Phần mềm Việt Nam cùng loại

- **Resident:** web và ứng dụng, nhiều cơ sở, tự gạch nợ, hướng kết nối công tơ điện tử.
- **iTro:** nhắm thuê dài ngày, vài phòng đến vài chục phòng.
- **LOZIDO:** miễn phí; trên App Store 4,6/5 với 367 đánh giá; một người dùng phàn nàn phải làm hợp đồng từng phòng một và muốn xuất hợp đồng.
- **eNha:** dùng AI đọc chỉ số đồng hồ từ ảnh.
- Phần lớn bài so sánh do chính các hãng viết.

### Điều người dùng phần mềm nước ngoài phàn nàn (Capterra)

- **Buildium:** kết nối ngân hàng phức tạp là phàn nàn hàng đầu; hỗ trợ chậm; cổng chủ nhà khó dùng.
- **AppFolio:** phân quyền rắc rối; ứng dụng điện thoại thiếu nhiều chức năng so với bản máy tính.

### Đọc đồng hồ bằng ảnh

- Kiểm tra cơ bản: chỉ số mới không nhỏ hơn chỉ số cũ; so với các kỳ trước để bắt bất thường.
- Lưu ảnh để kiểm tra lại về sau.
- Ảnh mờ, thiếu sáng làm kết quả đọc tự động kém; cần khung ngắm hướng dẫn khi chụp và cho người dùng xác nhận số.

### Nhắc đóng tiền

- Nhắc trước hạn vài ngày, ngắn gọn, đủ thông tin: tên, phòng, số tiền, hạn, cách trả.
- Quá hạn: nhắc lại qua một kênh khác, hỏi lý do trước khi phạt.
- Khảo sát của RentRedi (qua báo dẫn lại): khoảng 25% chủ nhà phạt ngay, khoảng 20% bắt đầu bằng trao đổi.
- Khách hay trễ: cân nhắc đổi ngày đóng cho khớp ngày nhận lương.

### Lịch phòng dạng dòng thời gian

- Người dùng Mews có khách ở dài phàn nàn không thu nhỏ được theo chiều ngang; họ muốn thấy 2–3 tháng cùng lúc.
- Họ cũng muốn phân biệt loại booking bằng màu, và kéo để đổi ngày.
- Lịch dạng này là màn hình vận hành; việc kiểm tra còn trống hay không phải dựa vào dữ liệu gốc.

### Báo sự cố và bảo trì

- Bộ tính năng chung của các ứng dụng: khách báo sự cố kèm ảnh, chọn loại (điện, nước, máy lạnh), theo dõi trạng thái đã nhận, đã giao, đã xong.
- Giữ bảo trì và tiền thuê trong cùng một hệ thống để mọi việc gắn đúng phòng.

### Biên bản nhận và trả phòng

- Chụp theo từng phòng, ảnh có dấu thời gian.
- Hai bên ký điện tử; biên bản khóa lại sau khi ký.
- So sánh cạnh nhau lúc nhận và lúc trả.
- Một người vận hành lưu ý: checklist có chữ ký và ngày quan trọng hơn số lượng ảnh.

### Nguồn của mục này

- https://www.usedatabrain.com/blog/property-management-dashboards
- https://www.rentvine.com/blog/property-management-reporting-dashboards
- https://www.appfolio.com/blog/best-financial-dashboards-for-real-estate-owners-2026
- https://resident.vn/so-sanh-phan-mem-quan-ly-phong-tro/
- https://magenest.com/vi/phan-mem-quan-ly-nha-tro/
- https://hunonic.com/top-10-phan-mem-quan-ly-nha-tro-dang-tham-khao-nam-2026/
- https://apps.apple.com/vn/app/lozido-qu%E1%BA%A3n-l%C3%BD-tr%E1%BB%8D-c%C4%83n-h%E1%BB%99/id1560928216
- https://www.capterra.com/p/47428/Buildium-Property-Management-Software/reviews/
- https://www.capterra.com/p/92228/AppFolio-Property-Manager/reviews/?page=3
- https://nanonets.com/blog/sub-meter-reading-using-deep-learning
- https://apps.apple.com/us/app/meterpix/id6743858065
- https://www.turbotenant.com/rent-collection/rent-reminder/
- https://landlordstudio.com/blog/7-ways-for-landlords-to-reduce-late-payments
- https://rentredi.com/blog/the-data-behind-encouraging-on-time-rent-payments/
- https://feedback.mews.com/forums/918232/suggestions/47159095?page=7
- https://feedback.mews.com/forums/918232-property-operations-pms/suggestions/37466977-zoom-out-timeline
- https://www.hospitalitynet.org/opinion/4127256.html
- https://www.cloudbeds.com/articles/pms-user-experience
- https://www.buildium.com/blog/mobile-property-maintenance-app-tips/
- https://www.landlordstudio.com/features/property-maintenance
- https://apps.apple.com/za/app/pendo-rental/id1170272824
- https://www.biggerpockets.com/posts/7281525

---

## Nguồn

### Phần mềm
- https://www.guesty.com/blog/best-str-software-in-2026/
- https://www.guesty.com/blog/guesty-vs-hostaway-vs-lodgify/
- https://hospitable.com/best-vacation-rental-software
- https://www.guideflow.com/blog/vacation-rental-software
- https://rentalsunited.com/blog/the-7-best-vacation-rental-software-comparison/
- https://mews.com/en/solutions/serviced-apartment-software
- https://mews.com/en/solutions/extended-stay-hotel-software
- https://rmscloud.com/industries/apartment
- https://cloudbeds.com/vacation-rentals
- https://go.clearlyip.com/articles/pms-features-extended-stay-lodging
- https://www.hostfully.com/blog/vacation-rental-software-vs-hotel-software/
- https://buildium.com/blog/buildium-vs-appfolio/
- https://www.g2.com/products/appfolio/features
- https://www.sapo.vn/blog/phan-mem-quan-ly-khach-san-nha-nghi-homestay
- https://sapo.vn/blog/phan-mem-quan-ly-bat-dong-san
- https://apps.apple.com/us/app/-/id1352848785 (Resident)
- https://apps.apple.com/vn/app/id1560928216 (LOZIDO)

### Kỹ thuật
- https://www.red-gate.com/blog/a-database-model-for-a-hotel-reservation-booking-app-and-channel-manager/
- https://dev.to/sumedhbala/hotel-booking-schema-design-comparison-g3h
- https://bytebytego.com/courses/system-design-interview/hotel-reservation-system
- https://www.smartness.com/en/blog/channel-manager-sync-errors-overbooking
- https://help-platform.siteminder.com/en/articles/8672950-overview-how-inventory-and-reservations-sync-with-your-pms-rms-crs

### Vận hành ngắn hạn
- https://hostify.com/blog/short-term-rental-operations
- https://www.rentalready.com/blog/improving-cleaning-operations/
- https://wyostays.com/owner-resources/turnover-cleaning-sop-checklist
- https://theshorttermshop.com/short-term-rental-cleaning/
- https://www.stayful.co.uk/airbnb-management-blog-serviced-accommodation-stayful/operations-manual-for-short-term-rentals-sops-turnovers-amp-maintenance-made-simple
- https://hospitable.com/pre-check-in-message-examples
- https://hospitable.com/automate-check-in-smart-locks
- https://www.guesty.com/blog/creating-automated-messages-with-guesty
- https://help.vrbo.com/articles/How-do-I-file-a-damage-deposit-claim
- https://minut.com/blog/short-term-rental-security-deposit
- https://eviivo.com/trade-secrets/vacation-rental-damage-deposits

### Vận hành dài hạn
- https://resident.vn/kinh-nghiem-cho-thue-can-ho-chung-cu-giup-han-che-80-rui-ro/
- https://silaliving.com/vi/10-dieu-phai-nam-khi-lap-hop-dong-thue-can-ho-dich-vu/
- https://mtv.vn/kinh-nghiem-thue-nha-dai-han/
- https://www.pos365.vn/kinh-doanh-can-ho-dich-vu-7044.html

### Vận hành hộ chủ nhà
- https://learn.roofstock.com/blog/vacation-rental-management-fees
- https://www.hostaway.com/airbnb-management-fees-a-complete-breakdown
- https://hospitable.com/vacation-rental-management-fees
- https://www.avantstay.com/blog/revenue-share-vs-fixed-rent-luxury-vacation-properties/
- https://vpq.vn/cac-loai-chi-phi-trong-quan-ly-van-hanh-biet-thu-nghi-duong-5-sao-11447.html
- https://www.buildium.com/dictionary/property-management-trust-account/
- https://www.guesty.com/blog/handle-str-owner-payouts-trust-accounting/
- https://eviivo.com/products/owner-manager
- https://lodgify.com/accounting/

### Giá và chỉ số
- https://hello.pricelabs.co/vacation-rental-kpis/
- https://www.hostfully.com/blog/vacation-rental-kpis
- https://your.rentals/blog/revpar-vacation-rental-metric/
- https://hospitalityinsights.ehl.edu/revenue-management-in-hotels
- https://www.mews.com/en/blog/hotel-minimum-length-of-stay
- https://hello.pricelabs.co/blog/hotel-room-revenue-management/

### Bảo trì
- https://goaudits.com/checklist/villa-maintenance-checklist/922/73/
- https://vmatchconsulting.com/the-ultimate-villa-maintenance-plan
- https://oxmaint.com/industries/hospitality/vacation-rental-case-study-200-properties-automated-maintenance-cmms

### Tập đoàn và nhà vận hành lớn
- https://www.hoteldive.com/news/kasa-ceo-talks-sonder-bankruptcy-master-lease-model/806166/
- https://www.rentalscaleup.com/sonder-shutdown-tech-hospitality-collapse/
- https://creti.org/insights/sonders-2-billion-meltdown
- https://hotelsmag.com/news/how-the-demise-of-sonder-shared-much-in-common-with-wework/
- https://www.phocuswire.com/str-management-casago-acquires-vacasa
- https://skift.com/2025/01/02/new-details-after-casago-vacasa-deal-property-manager-to-sell-some-local-operations/
- https://www.rentalscaleup.com/casago-vacasa-acquisition-2025/
- https://newsletters.skift.com/p/vacasa-s-swan-song
- https://vrmintel.com/shakeup-at-casago-or-is-it-vacasa/
- https://avantstay.com/blog/best-in-class-vacation-rental-care
- https://avantstay.com/blog/vacation-rental-cleaning-checklist
- https://www.breakingtravelnews.com/news/article/how-avantstay-designs-reliability-at-scale/
- https://techcrunch.com/2019/03/05/blueground-raises-20-million-for-flexible-apartment-rentals
- https://www.theblueground.com/rent-your-property/singapore
- https://forbes.vn/m-village-cua-nguyen-hai-ninh-xay-lang-trong-pho/
- https://chuyennhasanglap.substack.com/p/m-village
- https://vietnambusinessinsider.vn/suy-nghi-ve-cau-noi-giao-toa-nha-cho-m-village-van-hanh-toi-co-the-yen-tam-ngu-ngon-cua-chu-nha-a31907.html
- https://www.hotelinvestmenttoday.com/HICAP2025Conferences/Adaptable-Ascott-leans-in-to-new-models
- https://www.elitehavens.com/property_management.aspx
- https://www.elitehavens.com/eh_difference.aspx
- https://www.vrma.org/Portals/0/Images/Industry/VRMA%20Accreditation%20Standards.pdf
- https://arrival.vrma.org/Blog/standards-are-the-competitive-advantage-vacation-rental-managers-are-missing

### Bắt đầu và mở rộng
- https://www.buildium.com/blog/starting-a-property-management-company/
- https://www.startblox.com/industries/property-management
- https://www.hostaway.com/blog/pms-to-scale-from-5-to-50/
- https://www.hostfully.com/blog/property-management-software-for-growth/
- https://www.streamlinevrs.com/?p=8289

### Thuế và pháp lý Việt Nam
- https://thuvienphapluat.vn/phap-luat/chu-de/khai-bao-tam-tru
- https://lsvn.vn/cong-an-xa-se-tiep-nhan-thong-tin-24-7-khai-bao-tam-tru-truc-tuyen-cho-nguoi-nuoc-ngoai-a181466.html
- https://24hmoney.vn/news/cong-an-phat-thong-bao-dac-biet-toi-tat-ca-chu-nha-cho-thue-cho-muon-nha-c26a2849537.html
- https://thuviennhadat.vn/phap-ly-nha-dat/07-loai-hinh-co-so-luu-tru-du-lich-nam-2026-gom-nhung-gi-732596.html
- https://diendandoanhnghiep.vn/print/10177257.html
- https://thuvienphapluat.vn/hoi-dap-phap-luat/quy-dinh-moi-ve-thue-cho-thue-nha-tu-2026-nhu-the-nao-138077137.html
- https://thuvienphapluat.vn/phap-luat-doanh-nghiep/bai-viet/cach-tinh-thue-cho-thue-nha-2026-va-vi-du-theo-nghi-dinh-141-va-nghi-dinh-68-20963.html
- https://tuoitre.vn/nam-2026-nguoi-cho-thue-nha-phai-chiu-thue-gia-tri-gia-tang-nhu-the-nao-20260114165921867.htm
- https://cafef.vn/tu-nam-2026-nguong-nop-thue-cho-thue-nha-co-thay-doi-lon-nguoi-cho-thue-can-dac-biet-chu-y-188260113073414325.chn
