# 29. Sổ cái

| | |
|---|---|
| Tệp phác | `docs/ui-mockups/Ledger.dc.html` |
| Thiết bị | Máy tính |
| Ai dùng | Quản trị; nhân viên (xem "Điểm còn mở") |
| Dịch vụ cấp dữ liệu | Tài chính |
| Nghiệp vụ liên quan | [Sửa sai và ghi đảo](../nghiep-vu/12-sua-sai-va-ghi-dao.md), [Thu tiền và đối soát](../nghiep-vu/04-thu-tien-va-doi-soat.md) |
| Thời điểm của dữ liệu mẫu | 04/12/2026 10:30 |

## Mục đích

Xem mọi bút toán mà các nghiệp vụ đã sinh ra, để đối chiếu và trả lời câu hỏi "con số này từ đâu ra". Sổ ghi kép và chỉ thêm, nên một lần ghi nhầm và lần ghi đảo của nó đều còn nguyên và nhìn thấy được. Màn này không tạo, không sửa, không xóa gì.

## Mở từ đâu, đi tới đâu

- Mở từ: liên kết "Sổ cái" ở đầu màn Thu tiền và đối soát; liên kết "Xem bút toán trong sổ cái" ở Chi tiết hóa đơn. Không có mục riêng trên thanh điều hướng; mục "Thu tiền và đối soát" được đánh dấu đang mở.
- Đi tới: chứng từ gốc của từng bút toán qua cột "Chứng từ" (Kết quả nạp sao kê, Thu tiền và đối soát, Chi phí, Quyết toán trả phòng, Chốt kỳ và hóa đơn); Chi tiết hóa đơn và danh sách tiền về qua khối chú thích; quay lại Thu tiền và đối soát.

## Hiển thị

| Thông tin | Lấy từ đâu | Ghi chú |
|---|---|---|
| Bộ lọc: từ ngày, đến ngày, cơ sở, chủ nhà, tài khoản | Tài chính: bản sao cơ sở và chủ nhà (6.5); danh mục tài khoản (7.4) | Mỗi bút toán gắn phòng, cơ sở, chủ nhà khi có |
| Thời điểm | Tài chính: bút toán | Mới nhất ở trên |
| Diễn giải | Tài chính: bút toán, kèm mã chứng từ | |
| Nhãn "Ghi đảo" và "Đã ghi đảo", dòng chỉ sang bút toán kia | Tài chính: liên kết giữa bút toán đảo và bút toán gốc | Hai dòng có nền và viền riêng; diễn giải của dòng gốc bị gạch ngang |
| Tài khoản Nợ, tài khoản Có, số tiền | Tài chính: sổ cái (7.4) | |
| Phòng | Tài chính: phòng gắn với bút toán | Bút toán của cả tòa ghi tên cơ sở |
| Người ghi | Tài chính: người tạo (6.6) | Khoản tự khớp ghi là hệ thống |
| Chứng từ | Tài chính: nghiệp vụ sinh ra bút toán | Liên kết sang màn của nghiệp vụ đó |
| Thẻ "Số dư các tài khoản" | Tài chính: cộng dồn sổ cái theo tài khoản | Sáu tài khoản tối thiểu ở 7.4 |
| Khối chú thích | Cố định | Nói rõ nút ghi đảo nằm ở đâu |

Số liệu mẫu: `du-lieu-mau.md` mục 12 (bút toán), mục 6 (phải thu), mục 4 và 7 (cọc đang giữ). Trên bản phác, số dư "Cọc đang giữ" được cộng bằng hàm từ cọc của các hợp đồng đang hiệu lực và phần còn giữ của hợp đồng chờ xử lý cọc. Các tài khoản chưa có số trong dữ liệu mẫu ghi "xem theo khoảng ngày".

## Thao tác

| Thao tác | Điều kiện | Hệ thống làm gì | Ai được làm |
|---|---|---|---|
| Lọc theo khoảng ngày, cơ sở, chủ nhà, tài khoản | Luôn được | Nạp lại danh sách bút toán | Xem "Điểm còn mở" |
| Mở chứng từ | Luôn được | Mở màn của nghiệp vụ gốc | Như trên |

Không có thao tác ghi. Ghi đảo làm ở Chi tiết hóa đơn (hủy hóa đơn, tính lại) và ở danh sách tiền về ("Hủy ghi nhận").

## Quy tắc và kiểm tra

- Sổ cái ghi kép, chỉ thêm, không sửa (7.4).
- Mọi nghiệp vụ tài chính sinh bút toán trong cùng giao dịch với nghiệp vụ (7.4).
- Mỗi bút toán gắn phòng, cơ sở, chủ nhà khi có (7.4).
- Tài khoản tối thiểu: phải thu của khách, tiền mặt và ngân hàng, doanh thu, cọc đang giữ, tiền khách trả thừa, chi phí (7.4).
- Cọc đang giữ và tiền khách trả thừa là nợ phải trả, không phải doanh thu (7.4).
- Hóa đơn nháp chưa sinh bút toán; hóa đơn đã phát hành chỉ hủy bằng ghi đảo (7.4).
- Khoản "không liên quan" không sinh bút toán doanh thu (8.3).
- Nhân viên không ghi đảo sổ (6.6). Riêng tiền thì sổ cái là lịch sử đầy đủ (6.6).
- Tổng Nợ bằng tổng Có ở mọi thời điểm (hệ quả của ghi kép).

## Trạng thái lỗi và trống

- Khoảng ngày không có bút toán: bảng trống, ghi "không có bút toán trong khoảng này"; thẻ số dư vẫn hiện.
- Khoảng ngày sai (từ ngày sau đến ngày): báo lỗi tại bộ lọc.
- Quá nhiều bút toán: phân trang hoặc tải thêm (đề xuất).
- Dịch vụ không trả lời: báo lỗi chung. Mẫu ở màn 30 (`States`).
- Không đủ quyền: xem "Điểm còn mở".

## Điểm còn mở

- Bản thiết kế không có màn Sổ cái trong danh sách 28 màn (11c); đây là màn thêm sau vòng rà soát.
- STAFF có được xem sổ cái không: bản thiết kế chỉ cấm nhân viên ghi đảo, không nói về xem. Nếu lọc theo chủ nhà cho thấy doanh thu của từng chủ thì nên chỉ ADMIN (đề xuất).
- Mục 7.4 gộp "tiền mặt và ngân hàng" thành một tài khoản tối thiểu; dữ liệu mẫu mục 12 tách "Tiền mặt" và "Ngân hàng". Bản phác tách ở bảng bút toán và ở bộ lọc, gộp ở thẻ số dư. Cần chốt danh mục tài khoản.
- Thẻ số dư tính tại thời điểm hiện tại hay theo bộ lọc khoảng ngày chưa quyết. Tài khoản tích lũy (phải thu, cọc) hợp với số dư hiện tại; doanh thu và chi phí hợp với khoảng ngày (đề xuất, và là lý do bản phác ghi "xem theo khoảng ngày").
- Một bút toán của bản phác có đúng một dòng Nợ và một dòng Có. Nghiệp vụ nhiều dòng (một khoản thu vừa trừ nợ vừa tạo số dư trả thừa) hiển thị thế nào chưa vẽ.
- "Phát hành 11 hóa đơn" là một dòng gộp trong dữ liệu mẫu. Sổ thật nên có một bút toán cho mỗi hóa đơn, để gắn được phòng và chủ nhà (đề xuất).
- Bút toán chưa có số hiệu; dòng ghi đảo đang trỏ về dòng gốc bằng thời điểm. Sổ thật cần số bút toán (đề xuất).
- Chưa có bộ lọc theo hóa đơn hoặc hợp đồng, nên liên kết từ Chi tiết hóa đơn mở sổ chưa lọc.
- Chưa có xuất tệp cho kế toán.
- Bút toán mở sổ của các hợp đồng nhập từ trước (8.1b) nằm ngoài khoảng ngày của dữ liệu mẫu.
