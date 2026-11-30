# 33. Báo trả phòng

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/MoveOutNotice.dc.html` |
| Thiết bị | Cả hai (hộp thoại 640×760) |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Cho thuê (hợp đồng, lịch chiếm chỗ) |
| Nghiệp vụ liên quan | [Trả phòng và xử lý cọc](../nghiep-vu/06-tra-phong-va-xu-ly-coc.md) |
| Thời điểm của dữ liệu mẫu | 31/10/2026, ngày khách P.201 báo trước 30 ngày (`du-lieu-mau.md`, mục 7) |

## Mục đích

Ghi nhận việc khách báo sẽ trả phòng và ngày ra dự kiến. Đây là bước 1 của luồng trả phòng. Hộp thoại nói trước hệ thống sẽ làm gì sau khi ghi nhận, để người vận hành biết phòng sẽ hiện là sắp trả và hóa đơn kỳ tới sẽ không thu tiền thuê cho tháng khách không còn ở.

## Mở từ đâu, đi tới đâu

- Mở từ: nút "Báo trả phòng" ở Chi tiết hợp đồng (`ContractDetail`).
- Đi tới: về Chi tiết hợp đồng, cả khi ghi nhận và khi hủy.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Phòng, khách, thời hạn hợp đồng | Cho thuê: hợp đồng | |
| Ngày khách báo | Người dùng nhập; mặc định hôm nay | API: `noticeGivenOn`, bỏ trống thì hôm nay; không được sau hôm nay |
| Ngày ra dự kiến | Người dùng nhập; mặc định ngày kết thúc hợp đồng (đề xuất) | API: `moveOutDate` |
| Dòng so sánh: báo trước bao nhiêu ngày, ngày ra so với ngày kết thúc hợp đồng | Tính tại chỗ | |
| Lý do (tùy chọn) | Người dùng chọn | Danh sách lý do là đề xuất. API chưa lưu (xem "Điểm còn mở") |
| Ghi chú | Người dùng nhập | API chưa lưu (xem "Điểm còn mở") |
| Khối "Sau khi ghi nhận, hệ thống sẽ" | Cố định, điền phòng, kỳ và ngày của hợp đồng | Bốn việc, xem "Quy tắc và kiểm tra" |
| Cảnh báo ra trước hạn | Cố định | Hệ thống không tự tính phạt |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Ghi nhận báo trả phòng | Hợp đồng có hiệu lực (kể cả "đã hết hạn, chưa xử lý", Q-25); ngày ra không trước ngày bắt đầu hợp đồng (bằng ngày bắt đầu được: hủy hợp đồng khi khách chưa vào, Q-28); ngày báo không sau hôm nay | `POST /api/leasing/v1/contracts/{id}/notice` `{moveOutDate, noticeGivenOn, version}`: lưu ngày báo, ngày ra; chuyển hợp đồng sang "đã báo kết thúc" (`NOTICE_GIVEN`); ngày ra sau ngày kết thúc thì kéo lịch phòng tới ngày ra; phát sự kiện thay đổi hợp đồng | ADMIN, STAFF |
| Sửa báo trả (mở lại hộp thoại trên hợp đồng đã báo trả) | Hợp đồng "đã báo kết thúc", quyết toán chưa chốt | `PUT /api/leasing/v1/contracts/{id}/notice` (cùng thân): đổi ngày ra hoặc ngày báo; bỏ trống ngày báo thì giữ ngày đã lưu | ADMIN, STAFF |
| Hủy báo trả (nút ở Chi tiết hợp đồng, chưa vẽ) | Hợp đồng "đã báo kết thúc", quyết toán chưa chốt (Q-27) | `POST /api/leasing/v1/contracts/{id}/notice/cancel` `{version}`: về "có hiệu lực", xóa ngày ra và ngày báo, lịch phòng về thời hạn hợp đồng | ADMIN, STAFF |
| Hủy | Luôn được | Đóng hộp thoại, không lưu | ADMIN, STAFF |

## Quy tắc và kiểm tra

- Bước 1 của luồng trả phòng: ghi nhận báo trả phòng và ngày ra (mục 8.5).
- Hợp đồng chuyển từ "có hiệu lực" sang "đã báo kết thúc" (mục 7.2).
- Ngày kết thúc hợp đồng không đổi khi báo trả.
- Dòng lịch chiếm chỗ không thu ngắn ở bước này: ngày ra không sau ngày kết thúc (hay hợp đồng không thời hạn) thì dòng lịch giữ nguyên, chỉ đóng ở ngày ra khi chốt quyết toán (mục 8.5, bước 4). Ngày ra sau ngày kết thúc thì dòng lịch kéo tới ngày ra ngay khi ghi nhận (Q-26); phòng đã có hợp đồng khác trong khoảng đó thì báo lỗi, không ghi gì. Lịch phòng chỉ hiện phòng là "sắp trả" (đề xuất).
- Sau khi báo trả, gia hạn, rút ngắn, đổi giá, đổi lịch đóng tiền, đổi phí của hợp đồng bị từ chối; muốn sửa thì hủy báo trả trước. Người ở cùng và tạm trú vẫn sửa được.
- Với hợp đồng trả trước (lịch đóng tiền mặc định, như hợp đồng mẫu), hóa đơn kỳ phát hành sau khi báo không thu tiền thuê của tháng khách không còn ở. Với hợp đồng trả sau, tiền thuê tháng cuối nằm ở quyết toán (mục 7.2b, 8.2; cách xử lý là đề xuất).
- Đến ngày ra, việc lập biên bản trả phòng xuất hiện trong danh sách cần chú ý (đề xuất; mục 8.6 chưa liệt kê loại việc này).
- Ra trước ngày kết thúc hợp đồng: hệ thống không tự tính phạt, không tự hoàn; nếu có, người vận hành thêm dòng "phạt" hoặc "hoàn" kèm lý do khi quyết toán (Q-24).
- Hệ thống không kiểm tra số ngày báo trước; chỉ hiện con số để người vận hành tự đối chiếu với hợp đồng giấy (Q-24).

## Trạng thái lỗi và trống

- Ngày sai định dạng hoặc bỏ trống ngày ra: báo dưới ô nhập (API: 400 `VALIDATION_FAILED`).
- Ngày ra trước ngày bắt đầu hợp đồng: báo dưới ô nhập (API: 400 `MOVE_OUT_BEFORE_START`). Ngày khách báo sau hôm nay: báo dưới ô nhập (400 `VALIDATION_FAILED`).
- Ngày ra trước ngày khách báo: API không chặn (ghi muộn một lần khách đã đi là hợp lệ); giao diện chỉ nên cảnh báo, không chặn (đề xuất).
- Ngày ra sau ngày kết thúc hợp đồng: được ghi nhận (Q-26); dòng so sánh nên nói rõ lịch phòng sẽ giữ tới ngày ra. Chồng hợp đồng sau trên cùng phòng: 409 `OCCUPANCY_OVERLAP`, báo "Phòng đã có hợp đồng khác trong khoảng ngày này", không ghi gì.
- Hợp đồng không còn ở trạng thái có hiệu lực (người khác vừa báo trả phòng): 409 `CONTRACT_NOT_ACTIVE`; báo "hợp đồng đã được báo trả phòng" và đóng hộp thoại. Sửa hay hủy báo trả trên hợp đồng không ở "đã báo kết thúc": 409 `CONTRACT_NOT_NOTICE_GIVEN`; quyết toán đã chốt: 409 `SETTLEMENT_CLOSED` (phải làm hợp đồng mới).
- Dịch vụ không trả lời: giữ dữ liệu đã nhập, cho thử lại; bấm lại không tạo hai lần báo (lần sau mang số phiên bản cũ: 409 `CONCURRENT_UPDATE`, hoặc `CONTRACT_NOT_ACTIVE`; tải lại hợp đồng để xem).
- Không đủ quyền: không áp dụng ở phần 1.

## Điểm còn mở

- Phạt khi ra trước hạn và số ngày báo trước tối thiểu: đã chốt ở Q-24 (chủ dự án duyệt 29/11): hệ thống không tự tính phạt, không tự hoàn, không ràng buộc số ngày báo trước; lưu ngày báo để đối chiếu.
- Phòng đã báo trả thì hóa đơn kỳ cuối xử lý thế nào: đã chốt ở Q-23 (chủ dự án duyệt 29/11); làm ở kế hoạch 2d, việc 2.
- Ngày ra giữa tháng trong khi tiền thuê tháng đó đã thu trước: đã chốt ở Q-24: màn quyết toán gợi ý số hoàn, người vận hành tự thêm dòng.
- Hợp đồng không thời hạn (ngày kết thúc trống): báo trả phòng là cách duy nhất để kết thúc; dòng so sánh với ngày kết thúc khi đó không có; lịch phòng giữ "không hết" cho tới khi chốt quyết toán.
- Sửa và hủy báo trả: đã có API (Q-27, kế hoạch 2d việc 1); màn phác chưa vẽ nút "Sửa báo trả" và "Hủy báo trả" ở Chi tiết hợp đồng.
- Nhận hợp đồng mới trên phòng "sắp trả" từ sau ngày ra: theo kế hoạch 2d, dòng lịch giữ tới ngày kết thúc (hay không hết) cho tới khi chốt quyết toán, nên hợp đồng mới bắt đầu sau ngày ra mà trước ngày kết thúc chỉ kích hoạt được sau khi quyết toán chốt. Đề xuất cũ "rút ngắn dòng lịch về ngày ra khi ghi nhận" không theo.
- Lý do và ghi chú: API báo trả chưa nhận, chưa lưu hai trường này. Có cần lưu (và thống kê theo lý do) không thì chưa quyết.
