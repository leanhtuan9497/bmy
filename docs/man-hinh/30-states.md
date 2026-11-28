# 30. Trạng thái lỗi và trống

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/States.dc.html` |
| Thiết bị | Cả hai (vẽ trên khung máy tính 1360×1000) |
| Ai dùng | Người xây giao diện dùng làm mẫu; lời báo là thứ quản trị, nhân viên và khách thuê sẽ thấy |
| Dịch vụ cấp dữ liệu | Không có dữ liệu riêng; mỗi mẫu ghi dịch vụ sinh ra lỗi |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Chu kỳ hàng tháng](../nghiep-vu/03-chu-ky-hang-thang.md), [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md) |
| Thời điểm của dữ liệu mẫu | Không gắn một thời điểm; mỗi khung là một ví dụ rời (xem `du-lieu-mau.md`) |

## Mục đích

Một bảng mẫu gồm 9 tình huống lỗi và trống hay gặp, để mọi màn báo cùng một kiểu. Đây không phải một màn của sản phẩm và không có đường vào từ thanh điều hướng. Mỗi mẫu trả lời ba câu cho người dùng: chuyện gì xảy ra, vì sao, làm gì tiếp.

## Mở từ đâu, đi tới đâu

- Mở từ: không có; chỉ nằm trên canvas của bộ màn phác. Thanh điều hướng được vẽ nhưng không mục nào đang chọn.
- Đi tới: "Nhập chỉ số còn thiếu" → [Đọc đồng hồ](04-meter.md); "Ghi khoản chi" → [Ghi khoản chi](32-expenseform.md); "Về Cơ sở và phòng" → [Cơ sở và phòng](02-rooms.md).

## Hiển thị

Mỗi thẻ có: tên tình huống, khung minh họa, một dòng "dùng ở màn nào".

| # | Tình huống | Dịch vụ sinh lỗi | Dùng ở màn |
|---|---|---|---|
| 1 | Kích hoạt hợp đồng bị chồng lịch | Cho thuê | Tạo hợp đồng, Nhập hợp đồng đang chạy, gia hạn ở Chi tiết hợp đồng |
| 2 | Chưa chốt kỳ được vì thiếu chỉ số, kèm danh sách phòng thiếu | Cho thuê | Chốt kỳ và hóa đơn |
| 3 | Chỉ số mới nhỏ hơn chỉ số trước, kèm lựa chọn "Đây là đồng hồ mới thay" | Cho thuê | Đọc đồng hồ, Biên bản nhận phòng và trả phòng |
| 4 | Tệp sao kê không đọc được | Tài chính | Thu tiền và đối soát, Kết quả nạp sao kê |
| 5 | Danh sách trống: chưa có dữ liệu (có nút hành động chính) và đã xong việc (không có nút) | Bất kỳ | Chi phí, Tổng quan, mọi bảng và danh sách |
| 6 | Dịch vụ phía sau tạm ngưng, mã `UPSTREAM_UNAVAILABLE` | Cổng | Mọi màn ghép dữ liệu từ nhiều dịch vụ |
| 7 | Không đủ quyền | Dịch vụ nhận yêu cầu | Sửa cơ sở, Chủ nhà, Cài đặt, ghi đảo ở Sổ cái |
| 8 | Mất mạng trên điện thoại khi đọc đồng hồ (đề xuất) | Phía giao diện | Đọc đồng hồ, Biên bản bàn giao trên điện thoại |
| 9 | Đường link công khai hết hạn hoặc sai mã | Tài chính, Bảo trì | Hóa đơn gửi khách, Khách báo sự cố, Khách xem trạng thái sự cố |

Màu: lỗi chặn việc dùng nền đỏ nhạt; cảnh báo còn làm tiếp được dùng nền vàng nhạt; thông tin trung tính dùng nền xám.

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Sửa ngày bắt đầu, Chọn phòng khác (mẫu 1) | Hợp đồng còn là nháp | Quay lại biểu mẫu, giữ nguyên dữ liệu đã nhập | ADMIN, STAFF |
| Nhập chỉ số còn thiếu (mẫu 2) | Còn phòng thiếu chỉ số | Mở Đọc đồng hồ ở phòng thiếu đầu tiên | ADMIN, STAFF |
| Đánh dấu "Đây là đồng hồ mới thay" (mẫu 3) | Chỉ số mới nhỏ hơn chỉ số trước | Cho lưu; ghi nhận lần đọc này là mốc đầu của đồng hồ mới | ADMIN, STAFF |
| Chọn tệp khác (mẫu 4) | Luôn được | Mở lại hộp chọn tệp | ADMIN, STAFF |
| Thử lại (mẫu 6) | Luôn được | Gọi lại riêng phần dữ liệu bị thiếu | Mọi người dùng |
| Gửi lại ngay (mẫu 8) | Có chỉ số đang lưu tạm | Thử gửi các chỉ số đang chờ | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Chồng lịch: cơ sở dữ liệu từ chối, người dùng thấy báo lỗi rõ ràng (mục 8.1); ràng buộc cấm hai dòng lịch cùng phòng chồng ngày (mục 7.2). Gia hạn cũng chịu ràng buộc này (mục 8.4).
- Không cho chốt kỳ khi còn phòng đang có hợp đồng mà thiếu chỉ số bắt buộc (mục 8.2).
- Chỉ số mới không được nhỏ hơn chỉ số trước, trừ khi ghi rõ là thay đồng hồ (mục 7.2).
- Tệp sao kê đọc qua bộ đọc riêng của từng ngân hàng (mục 8.3). Tệp sai định dạng thì không ghi dòng nào. (đề xuất: bỏ cả tệp, không ghi một phần)
- Lỗi trả về dạng `application/problem+json` có trường `code` ổn định (quy ước của dự án). Giao diện chọn lời báo theo `code`, không hiện nguyên văn lỗi của máy chủ.
- Giao diện gọi từng dịch vụ qua cổng (mục 6.5). Một dịch vụ ngưng thì chỉ khối dùng dữ liệu của nó báo lỗi.
- Nhân viên không sửa cấu hình và không ghi đảo sổ; vai trò được kiểm tra ở từng dịch vụ (mục 6.6). Ẩn nút ở giao diện chỉ là tiện, không thay cho kiểm tra ở dịch vụ.
- Trang công khai truy cập bằng mã ngẫu nhiên khó đoán (mục 8.3); đường link theo hợp đồng hết hiệu lực 30 ngày sau khi hợp đồng kết thúc (mục 6.8). Trang lỗi không lộ tên khách, phòng, số tiền (mục 9), và không cho biết mã sai hay đã hết hạn.
- Trang hóa đơn công khai hiển thị song ngữ Việt–Anh (mục 6.7); mẫu 9 vì vậy có cả hai thứ tiếng.

## Trạng thái lỗi và trống

Màn này chính là bảng mẫu của các trạng thái đó. Bản thân nó không có trạng thái lỗi hay trống.

## Điểm còn mở

- Mẫu 8 là đề xuất. Bản thiết kế mới chỉ yêu cầu dùng được khi mạng chậm (mục 9), chưa yêu cầu lưu tạm trên máy khi mất mạng. Nếu nhận, phải quyết cả việc lưu tạm ảnh đồng hồ.
- Chỉ mã `UPSTREAM_UNAVAILABLE` đã có tên. Mã của các lỗi còn lại (chồng lịch, thiếu chỉ số, chỉ số lùi, tệp sai định dạng, không đủ quyền) do người xây đặt khi làm từng dịch vụ.
- Ví dụ ở mẫu 2 lấy bốn phòng chưa đọc tại thời điểm của màn Đọc đồng hồ (25/11); ví dụ ở mẫu 3 dùng một số nhập sai giả định cho P.203. Hai số này không có trong `du-lieu-mau.md`.
- Mẫu 5 dùng "tháng 12" làm ví dụ dù dữ liệu mẫu đã có một khoản chi trong tháng 12; đây là minh họa lời văn, không phải trạng thái thật của màn Chi phí.
- Mẫu 9 dùng chung một lời cho trang hóa đơn và trang sự cố. Hóa đơn của hợp đồng đã kết thúc có hết hạn đường link hay không: mục 6.8 chỉ nói về đường link báo sự cố theo hợp đồng.
- Chưa có mẫu cho: nhập sai định dạng trong biểu mẫu thường, phiên đăng nhập hết hạn, hai người sửa cùng một bản ghi, ảnh tải lên quá 5 MB hoặc sai loại (mục 6.8). (đề xuất: bổ sung khi xây giao diện)
- Khi thay đồng hồ, chỉ số cuối của đồng hồ cũ nhập ở đâu để tính đủ lượng dùng của kỳ: bản thiết kế chưa nói.
