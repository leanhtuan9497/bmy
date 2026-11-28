# Tài liệu màn hình

Mỗi màn hình có một tệp mô tả: mục đích, dữ liệu hiển thị và nguồn của nó, thao tác, quy tắc phải giữ, trạng thái lỗi và trống, điểm còn mở. Bản phác tương ứng nằm ở `docs/ui-mockups/`.

- Khung của một tệp: [MAU-TAI-LIEU.md](MAU-TAI-LIEU.md)
- Số liệu mẫu dùng chung cho mọi màn phác: [du-lieu-mau.md](du-lieu-mau.md)
- Tài liệu nghiệp vụ: [../nghiep-vu/](../nghiep-vu/README.md)

Sửa một màn thì sửa tệp của nó trong cùng commit. Thêm màn mới thì thêm một dòng vào bảng dưới và một board vào `docs/ui-mockups/canvas.json`.

## Của người vận hành, trên máy tính

| # | Màn hình | Tài liệu | Mục điều hướng |
|---|---|---|---|
| 1 | Tổng quan và việc cần chú ý | [01-main.md](01-main.md) | Tổng quan |
| 6 | Lịch phòng | [06-timeline.md](06-timeline.md) | Lịch phòng |
| 2 | Cơ sở và phòng | [02-rooms.md](02-rooms.md) | Cơ sở và phòng |
| 21 | Sửa cơ sở, phòng và đồ đạc | [21-propertyedit.md](21-propertyedit.md) | Cơ sở và phòng |
| 22 | Chủ nhà | [22-owners.md](22-owners.md) | Cơ sở và phòng |
| 15 | Danh sách hợp đồng | [15-contracts.md](15-contracts.md) | Hợp đồng |
| 16 | Chi tiết hợp đồng, gia hạn và tăng giá | [16-contractdetail.md](16-contractdetail.md) | Hợp đồng |
| 9 | Tạo hợp đồng | [09-contract.md](09-contract.md) | Hợp đồng |
| 17 | Nhập hợp đồng đang chạy | [17-importcontract.md](17-importcontract.md) | Hợp đồng |
| 23 | Khách thuê | [23-tenants.md](23-tenants.md) | Hợp đồng |
| 18 | Biên bản nhận phòng | [18-checkin.md](18-checkin.md) | Hợp đồng |
| 12 | Biên bản trả phòng | [12-handover.md](12-handover.md) | Hợp đồng |
| 13 | Quyết toán trả phòng | [13-settlement.md](13-settlement.md) | Hợp đồng |
| 3 | Chốt kỳ và hóa đơn nháp | [03-billing.md](03-billing.md) | Chốt kỳ và hóa đơn |
| 19 | Chi tiết hóa đơn | [19-invoicedetail.md](19-invoicedetail.md) | Chốt kỳ và hóa đơn |
| 10 | Thu tiền và đối soát | [10-reconcile.md](10-reconcile.md) | Thu tiền và đối soát |
| 20 | Kết quả nạp sao kê | [20-statementimport.md](20-statementimport.md) | Thu tiền và đối soát |
| 29 | Sổ cái | [29-ledger.md](29-ledger.md) | Thu tiền và đối soát |
| 14 | Chi phí | [14-expenses.md](14-expenses.md) | Chi phí |
| 8 | Sự cố và bảo trì | [08-tickets.md](08-tickets.md) | Sự cố và bảo trì |
| 24 | Chi tiết sự cố | [24-ticketdetail.md](24-ticketdetail.md) | Sự cố và bảo trì |
| 11 | Cài đặt phí, chu kỳ, lịch nhắc | [11-settings.md](11-settings.md) | Cài đặt |

## Của người vận hành, trên điện thoại

| # | Màn hình | Tài liệu |
|---|---|---|
| 26 | Tổng quan | [26-mainmobile.md](26-mainmobile.md) |
| 4 | Đọc đồng hồ | [04-meter.md](04-meter.md) |
| 27 | Thu tiền | [27-reconcilemobile.md](27-reconcilemobile.md) |
| 31 | Biên bản bàn giao | [31-handovermobile.md](31-handovermobile.md) |

Các màn máy tính khác chưa có bản vẽ riêng cho điện thoại; bố cục của chúng tự xếp lại thành một cột khi màn hình hẹp.

## Hộp thoại

| # | Màn hình | Tài liệu | Mở từ |
|---|---|---|---|
| 28 | Ghi thu bằng tay | [28-manualpayment.md](28-manualpayment.md) | Chi tiết hóa đơn, Thu tiền và đối soát |
| 32 | Ghi khoản chi | [32-expenseform.md](32-expenseform.md) | Chi phí |
| 33 | Báo trả phòng | [33-moveoutnotice.md](33-moveoutnotice.md) | Chi tiết hợp đồng, Cơ sở và phòng |

## Của khách thuê, công khai, không đăng nhập

| # | Màn hình | Tài liệu |
|---|---|---|
| 5 | Hóa đơn gửi khách | [05-invoice.md](05-invoice.md) |
| 7 | Báo sự cố | [07-report.md](07-report.md) |
| 25 | Xem trạng thái sự cố | [25-ticketstatus.md](25-ticketstatus.md) |

## Mẫu dùng chung

| # | Màn hình | Tài liệu |
|---|---|---|
| 30 | Trạng thái lỗi và trống | [30-states.md](30-states.md) |

Màn đăng nhập do Keycloak cung cấp, không vẽ riêng.
