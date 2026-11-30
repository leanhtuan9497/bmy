# 23. Khách thuê

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Tenants.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (khách thuê, hợp đồng, tạm trú), Tài chính (công nợ) |
| Nghiệp vụ liên quan | [Khách mới vào](../nghiep-vu/01-khach-moi-vao.md), [Việc cần chú ý và tổng quan](../nghiep-vu/07-viec-can-chu-y-va-tong-quan.md), [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 (`du-lieu-mau.md`, mục 4 và 6) |

## Mục đích

Danh bạ khách đang ở: tìm một người theo tên, điện thoại hoặc phòng, xem hồ sơ có đủ chưa và đang nợ bao nhiêu. Màn này là nơi đánh dấu đã đăng ký tạm trú, và là nơi thấy khách nào còn thiếu ảnh giấy tờ.

## Mở từ đâu, đi tới đâu

- Mở từ: thẻ "Khách thuê" ở Danh sách hợp đồng; tên khách ở Chi tiết hợp đồng; việc "tạm trú chưa đăng ký" ở Tổng quan.
- Đi tới: Chi tiết hợp đồng (`ContractDetail`, "Xem hợp đồng"); Chi tiết hóa đơn (`InvoiceDetail`, "Hóa đơn còn nợ"); Danh sách hợp đồng (thẻ bên cạnh).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Dòng tóm tắt: số khách đang ở, số chưa đăng ký tạm trú, số thiếu giấy tờ | Cho thuê: khách đứng tên của hợp đồng có hiệu lực hoặc đã báo kết thúc | Khách của hợp đồng chờ xử lý cọc không tính là đang ở |
| Danh sách: tên, phòng, điện thoại | Cho thuê: khách thuê, hợp đồng | Khách nợ xếp trước, rồi khách thiếu hồ sơ (đề xuất) |
| Nhãn hồ sơ: "Đủ hồ sơ", "Chưa tạm trú", "Thiếu ảnh giấy tờ" | Cho thuê: trạng thái tạm trú, ảnh giấy tờ | |
| Công nợ từng khách | Tài chính: tổng còn nợ theo hợp đồng | Gồm cả hóa đơn chưa đến hạn |
| Dòng cuối: đang hiện mấy trên mấy khách | Cho thuê | |
| Bảng chi tiết khách đang chọn: điện thoại, email, ngày sinh, quốc tịch, giấy tờ và số ảnh | Cho thuê: khách thuê (mục 7.2) | Thông tin riêng để dạng `[...]` |
| Tạm trú và ngày đăng ký | Cho thuê: hợp đồng | |
| Người ở cùng | Cho thuê: hợp đồng | |
| Liên hệ khẩn cấp | Chưa có trong mô hình dữ liệu | Xem "Điểm còn mở" |
| Công nợ và phần quá hạn | Tài chính | |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Tìm khách | Luôn được | Lọc theo tên, điện thoại, phòng | ADMIN, STAFF |
| Chọn một khách | Luôn được | Hiện bảng chi tiết bên phải | ADMIN, STAFF |
| Thêm khách | Luôn được | Tạo bản ghi khách thuê chưa có hợp đồng | ADMIN, STAFF |
| Đánh dấu đã đăng ký tạm trú | Hợp đồng đang ở trạng thái chưa đăng ký | Hỏi ngày đăng ký, lưu vào hợp đồng; việc tương ứng trong danh sách cần chú ý tự biến mất | ADMIN, STAFF |
| Sửa trạng thái tạm trú | Luôn được | Đổi đã/chưa và ngày đăng ký | ADMIN, STAFF |
| Sửa thông tin | Luôn được | Sửa các trường của khách | ADMIN, STAFF |
| Xem ảnh giấy tờ | Có ảnh | Mở ảnh qua đường link có thời hạn | ADMIN, STAFF |
| Xem hợp đồng / Hóa đơn còn nợ | Có hợp đồng / có nợ | Mở màn tương ứng | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Khách thuê gồm: họ tên, điện thoại, email, số giấy tờ, ảnh giấy tờ, ngày sinh, quốc tịch (mục 7.2).
- Trạng thái tạm trú thuộc hợp đồng, không thuộc khách: chưa, đã đăng ký, ngày đăng ký (mục 7.2). Một khách có hợp đồng mới thì phải đăng ký lại.
- Việc "đăng ký tạm trú" nằm trong danh sách cần chú ý cho đến khi được đánh dấu xong (mục 8.1, 8.6).
- Dữ liệu cá nhân và ảnh giấy tờ chỉ truy cập được khi đã đăng nhập; đường link ảnh có thời hạn (mục 9).
- Mỗi khách là một bản ghi riêng có số điện thoại, để sau này gắn được với tài khoản đăng nhập (phần "Hướng tới ứng dụng cho người thuê").
- Ghi lại ai sửa cuối và lúc nào; lịch sử từng lần sửa chưa có ở phần 1 (mục 6.6).

## Trạng thái lỗi và trống

- Chưa có khách: "Chưa có khách thuê" và nút Thêm khách (đề xuất).
- Tìm không thấy: "Không có khách nào khớp" (đề xuất).
- Chưa chọn khách: cột phải ghi "Chọn một khách để xem chi tiết" (đề xuất).
- Tài chính không trả lời: danh sách vẫn hiện, cột công nợ ghi "không tải được" (đề xuất).
- Nhập sai khi sửa (điện thoại, email, ngày): báo dưới ô nhập.
- Không đủ quyền: không áp dụng ở phần 1.

## Trạng thái API (kế hoạch 2b, việc 4)

Đã có: thêm khách, tìm khách (tên, điện thoại; không có "phòng" vì chưa có hợp đồng), xem và sửa họ tên, điện thoại, email, số giấy tờ, ngày sinh, quốc tịch (`docs/dich-vu/leasing-service.md`, mục "Khách thuê"). Sửa khách đang đứng tên hợp đồng có hiệu lực hoặc đã báo trả phòng mà xóa cả điện thoại lẫn email bị từ chối (409 `TENANT_CONTACT_REQUIRED`, "Khách đang đứng tên hợp đồng còn hiệu lực nên phải có số điện thoại hoặc email."; Q-52): màn nên hiện thông báo này dưới hai ô. Ảnh giấy tờ: tối đa 6 ảnh mỗi khách, ảnh tải dở quá 15 phút không còn tính vào giới hạn (Q-54); nhân viên xóa được ảnh giấy tờ (Q-53). Chưa có: ảnh giấy tờ (số ảnh luôn 0), tạm trú, hợp đồng, người ở cùng, công nợ, nhãn hồ sơ.

Việc 10: tạm trú và người ở cùng sửa qua hợp đồng (`PUT /v1/contracts/{id}/residence`, `PUT /v1/contracts/{id}/occupants`; hợp đồng có hiệu lực hoặc đã báo trả phòng; ADMIN, STAFF). "Đánh dấu đã đăng ký tạm trú" gửi `REGISTERED` kèm ngày đăng ký, ngày ở tương lai bị từ chối (400). Sửa họ tên, điện thoại hoặc email của khách thì Cho thuê phát lại sự kiện hợp đồng cho mọi hợp đồng của khách trừ hợp đồng đã hủy, đã kết thúc (Q-34), để Thông báo và Bảo trì có liên hệ mới; sửa số giấy tờ, ngày sinh, quốc tịch thì không.

## Điểm còn mở

- "Liên hệ khẩn cấp" có trên màn phác nhưng không có trong mục 7.2. Cần thêm vào mô hình hoặc bỏ khỏi màn.
- Khách của hợp đồng chờ xử lý cọc (trong dữ liệu mẫu là khách P.201) và khách cũ không còn trong danh sách. Chưa có bộ lọc "khách đã rời" để tra lại (đề xuất: thêm).
- Danh sách chỉ có khách đứng tên; người ở cùng có phải là bản ghi khách thuê riêng không thì bản thiết kế chưa nói.
- Quy định khai báo tạm trú cho khách nước ngoài chưa xác minh (mục 10); trường quốc tịch có thể kéo theo yêu cầu khác.
- "Đủ hồ sơ" nghĩa là gì chưa định nghĩa (đề xuất: có số giấy tờ, có ảnh giấy tờ, đã đăng ký tạm trú).
- Công nợ theo khách cần Tài chính trả theo hợp đồng; giao diện ghép hai nguồn. Người xây quyết định cách ghép.
- Phân trang hay cuộn ("Hiện 9 trên 11") chưa quyết.
