# 14. Chi phí

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Expenses.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị, nhân viên |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Chi phí](../nghiep-vu/09-chi-phi.md), [Sự cố và bảo trì](../nghiep-vu/08-su-co-va-bao-tri.md), [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30, đang xem tháng 11/2026 (xem `du-lieu-mau.md`, mục 10) |

## Mục đích

Người vận hành xem mọi khoản đã chi trong một tháng, biết chi vào việc gì, gắn với phòng hay cơ sở nào, và ai chịu. Màn giúp không sót khoản chi sinh từ sự cố và không nhầm khoản khách đã trả lại qua hóa đơn với khoản chủ nhà thật sự chịu.

## Mở từ đâu, đi tới đâu

- Mở từ: thanh điều hướng, mục "Chi phí"; liên kết "Xem các khoản chi" ở `TicketDetail.dc.html`; nút "Hủy" ở `ExpenseForm.dc.html`.
- Đi tới: `ExpenseForm.dc.html` (nút "Ghi khoản chi"); `TicketDetail.dc.html` (liên kết "sự cố" trên dòng khoản chi sinh từ sự cố).

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Bộ chọn tháng: lùi, tháng đang xem, tới | Trạng thái của màn | Mặc định mở tháng hiện tại (đề xuất); bản phác đang lùi về tháng 11 |
| Bộ lọc cơ sở, bộ lọc chủ nhà | Tài chính: bản sao cơ sở, chủ nhà từ Tài sản (mục 6.5) | |
| Thẻ "Tổng chi": số tiền, số khoản | Tài chính: chi phí trong tháng, sau khi lọc | Không tính khoản đã hủy |
| Thẻ "Vận hành chung" | Tài chính: chi phí loại vận hành | |
| Thẻ "Sửa chữa và bảo trì": số tiền, số khoản, số khoản từ sự cố | Tài chính: chi phí loại sửa chữa và bảo trì; nguồn gốc khoản chi | |
| Thẻ "Ai chịu": phần chủ nhà, phần khách, và hóa đơn đã mang phần của khách | Tài chính: chi phí và dòng phát sinh trên hóa đơn | Xem "Điểm còn mở" |
| Bảng: ngày, tên khoản chi và ghi chú, loại, gắn với, chứng từ, số tiền | Tài chính: chi phí (mục 7.4) | Mới nhất ở trên |
| Liên kết "sự cố" trên dòng sinh từ sự cố | Tài chính: mã sự cố nhận kèm sự kiện của Bảo trì | |
| Dòng tổng tháng | Tài chính | Phải bằng thẻ "Tổng chi" |

## Thao tác

| Thao tác | Điều kiện được làm | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Đổi tháng, lọc cơ sở, lọc chủ nhà | Luôn được | Tải lại bốn thẻ và bảng theo phạm vi mới | ADMIN, STAFF |
| "Ghi khoản chi" | Luôn được | Mở hộp thoại `ExpenseForm.dc.html` | ADMIN, STAFF |
| "sự cố" | Dòng sinh từ sự cố | Mở chi tiết sự cố đã sinh ra khoản chi | ADMIN, STAFF |
| "Hủy" trên một dòng | Khoản chi chưa bị hủy | Hỏi xác nhận và lý do, rồi ghi bút toán đảo; khoản chi không bị xóa mà được đánh dấu đã hủy | ADMIN (mục 6.6: nhân viên không ghi đảo sổ) |

## Quy tắc và kiểm tra

- Mỗi khoản chi có số tiền, ngày, loại, gắn với một phòng hoặc một cơ sở, và ảnh chứng từ; chủ nhà suy ra từ phòng hoặc cơ sở, không nhập tay (mục 7.4).
- Mỗi khoản chi sinh bút toán trong cùng giao dịch (mục 7.4). Sổ cái chỉ thêm, không sửa; vì vậy khoản chi đã ghi không sửa số tiền được, muốn sửa thì hủy (ghi đảo) rồi ghi lại.
- Khoản chi từ sự cố do Tài chính tự ghi khi nhận sự kiện đóng sự cố có chi phí; không nhập tay ở màn này (mục 11b, phần 1b). Sự kiện đến trùng không được sinh hai khoản chi (mục 6.5).
- Nếu lỗi do khách, phần khách chịu đi vào hóa đơn như một khoản phát sinh của kỳ (mục 11b, phần 1b; mục 7.3).
- Tổng quan hiển thị chi phí trong tháng theo cơ sở và toàn bộ (mục 8.7); số ở đó phải khớp thẻ "Tổng chi" ở đây.
- Tiền là số nguyên đồng, không có phần lẻ (mục 6.7).
- Tài chính không gọi Bảo trì; liên kết "sự cố" chỉ dùng mã sự cố đã lưu kèm khoản chi (mục 6.5).

## Trạng thái lỗi và trống

- Tháng chưa có khoản nào: bốn thẻ hiện 0 ₫, bảng ghi "Chưa có khoản chi nào trong tháng này" và có nút "Ghi khoản chi" (đề xuất).
- Lọc không ra kết quả: bảng ghi "Không có khoản chi nào khớp bộ lọc", kèm liên kết bỏ lọc (đề xuất).
- Dịch vụ Tài chính không trả lời: hiện khối lỗi theo mẫu ở `States.dc.html`, có nút thử lại; không hiện 0 ₫ thay cho số chưa tải được (đề xuất).
- Không đủ quyền: STAFF không thấy liên kết "Hủy", hoặc thấy ở dạng tắt kèm lý do (đề xuất).

## Điểm còn mở

- Khoản khách chịu có phải là chi phí không. Dữ liệu mẫu tính 120.000 ₫ của P.102 vào tổng chi tháng 11, đồng thời khoản đó nằm trên hóa đơn kỳ 11 của khách. Thẻ "Ai chịu" tách hai phần ra, nhưng bản thiết kế không nói Tài chính có ghi khoản chi khi khách chịu không, và không có trường "ai chịu" trong mô hình chi phí (mục 7.4).
- Danh mục loại chi phí: bản thiết kế chỉ ghi "loại". Bản phác dùng Vận hành, Sửa chữa, Bảo trì, Khác (đề xuất).
- Thao tác hủy khoản chi chưa có trong bản thiết kế; bản phác suy ra từ quy tắc sổ cái chỉ thêm. Hộp xác nhận hủy và cách hiện khoản đã hủy (gạch ngang, hay ẩn mặc định) chưa vẽ. Liên kết "Hủy" trong bản phác chưa dẫn tới đâu.
- Hủy một khoản chi sinh từ sự cố thì sự cố có đổi gì không: chưa quyết (đề xuất: không, hai dịch vụ độc lập).
- Mô hình chi phí chưa có hình thức trả (chuyển khoản, tiền mặt), trong khi sổ cái cần biết ghi Có vào tài khoản ngân hàng hay tiền mặt. `ExpenseForm` có trường này (đề xuất: thêm vào mô hình).
- Bộ lọc chủ nhà là bước chuẩn bị cho phần 3; phần 1 chỉ có một chủ nhà có cơ sở.
- Dòng "Chưa có" ở cột chứng từ chưa có cách bổ sung ảnh sau khi đã lưu.
- Thẻ "Thu về trừ chi phí" đã bỏ khỏi màn này; nếu cần con số đó, nó thuộc Tổng quan hoặc báo cáo cho chủ nhà ở phần 3.
