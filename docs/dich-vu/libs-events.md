# libs/events: định nghĩa sự kiện

Thư viện thuần (artifact `vn.bmy:bmy-events`): không Spring, không phụ thuộc `libs/common`. Chỉ có các bản ghi sự kiện, tên routing key và `ObjectMapper` chung. Mọi dịch vụ phát hoặc nhận sự kiện đều dùng nó.

## ObjectMapper

`EventJson.mapper()` trả `tools.jackson.databind.ObjectMapper` (Jackson 3, Spring Boot 4 mặc định dùng bản này; không phải `com.fasterxml.jackson.databind.ObjectMapper`). Cấu hình: `Instant` ghi dạng chuỗi ISO-8601 (`2026-11-25T03:00:00Z`), bỏ qua trường lạ khi đọc. Ngoại lệ của Jackson 3 là loại không kiểm tra (unchecked). Đọc phong bì có kiểu: `new tools.jackson.core.type.TypeReference<EventEnvelope<UnitUpserted>>() {}`.

## Phong bì `EventEnvelope<T>`

| Trường | Ý nghĩa |
|---|---|
| `eventId` | Mã duy nhất của sự kiện; bên nhận dùng để loại sự kiện trùng. |
| `type` | Loại sự kiện, bằng routing key. |
| `version` | Phiên bản định dạng sự kiện (hiện là 1). |
| `occurredAt` | Thời điểm xảy ra (`Instant`). |
| `aggregateId` | Mã đối tượng: chủ nhà, cơ sở hoặc phòng. |
| `aggregateVersion` | Số phiên bản của đối tượng, tăng một sau mỗi lần sửa. |
| `payload` | Nội dung sự kiện. |

## Sự kiện của property-service (gói `vn.bmy.events.property`)

| Bản ghi | Routing key | aggregateId | Trường |
|---|---|---|---|
| `OwnerUpserted` | `property.owner.upserted.v1` | `ownerId` | `ownerId, name, kind (SELF/EXTERNAL), active` |
| `PropertyUpserted` | `property.property.upserted.v1` | `propertyId` | `propertyId, ownerId, name, kind (APARTMENT_BUILDING/VILLA), address, active` |
| `UnitUpserted` | `property.unit.upserted.v1` | `unitId` | `unitId, propertyId, ownerId, code, name, kind (ROOM/WHOLE_VILLA), listedRentVnd, active` |
| `UnitItemsReplaced` | `property.unit-items.replaced.v1` | `unitId` | `unitId, items[{name, quantity, condition}]` |

## Sự kiện của leasing-service (gói `vn.bmy.events.leasing`)

| Bản ghi | Routing key | aggregateId | Trường |
|---|---|---|---|
| `ContractUpserted` | `leasing.contract.upserted.v1` | `contractId` | `contractId, unitId, propertyId, ownerId, status (DRAFT/ACTIVE/NOTICE_GIVEN/DEPOSIT_PENDING/ENDED/CANCELLED), startDate, endDate, moveOutDate, tenant{tenantId, fullName, phone, email}, occupantCount, residence{status (NOT_REGISTERED/REGISTERED), registeredOn}` |
| `ReceivableCalculated` | `leasing.receivable.calculated.v1` | `receivableId` | `receivableId, contractId, unitId, propertyId, ownerId, kind (FIRST/PERIOD/SETTLEMENT), periodId, periodMonth ("2026-11", null với FIRST và SETTLEMENT), calcNo, issueDate, dueDate, issueImmediately, voided, tenantName, unitName, reason, lines[{type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo, meterId, readingFrom, readingTo}]` |

| `BillingPeriodUpserted` | `leasing.billing-period.upserted.v1` | `periodId` | `periodId, propertyId, periodMonth ("2026-11"), readingDate, status (OPEN/CLOSED), closedAt, receivableCount` (`closedAt`, `receivableCount` là `null` khi còn mở) |
| `OpeningBalanceUpserted` | `leasing.opening-balance.upserted.v1` | `contractId` (`aggregateVersion` = phiên bản riêng của số dư mở đầu, không phải của hợp đồng) | `contractId, unitId, propertyId, ownerId, depositHeldVnd, openingDebtVnd, debtDescription (null khi không nợ), rentPaidThrough, status (ACTIVE/CANCELLED), tenantName` (Q-32, Q-34; kế hoạch 2e, việc 1; chỉ tên khách là dữ liệu cá nhân). Test: `LeasingEventsJsonTest.openingBalanceUpsertedRoundTripsWithVietnameseText` |

Loại dòng (`type`): RENT, DEPOSIT, DEPOSIT_TOPUP, ELECTRICITY, WATER, FIXED_FEE, PER_HEAD_FEE, ONE_OFF, DAMAGE, REFUND, PENALTY, ADJUSTMENT. Ngày là `LocalDate` (chuỗi `2026-12-10`), có thể `null`. `ContractUpserted` chỉ mang đúng tập khóa trên; test `LeasingEventsJsonTest` chặn việc thêm trường cá nhân (giấy tờ, ngày sinh...) về sau, kiểm cả khóa của `tenant`, `residence` và của `ReceivableCalculated.Line`. Từ kế hoạch 2b việc 7, leasing-service phát `ContractUpserted` (qua `ContractEvents`) khi tạo, sửa, hủy hợp đồng nháp; `aggregateVersion` = `contract.version` sau khi lưu (nháp mới là 0), `occupantCount` = 1 + số người ở cùng (xem `leasing-service.md`, mục "Hợp đồng nháp").

## Sự kiện của finance-service (gói `vn.bmy.events.finance`)

Khai báo trước khi dịch vụ Tài chính ra đời (Q-35) để Cho thuê nghe được. Tài chính sẽ thêm trường ở kế hoạch 3; Cho thuê chỉ đọc các trường dưới đây và bỏ qua trường lạ (`EventJson.mapper()` đã tắt `FAIL_ON_UNKNOWN_PROPERTIES`, có test `InvoiceUpsertedToleratesFieldsAddedLater`).

| Bản ghi | Routing key | aggregateId | Trường |
|---|---|---|---|
| `InvoiceUpserted` | `finance.invoice.upserted.v1` | `invoiceId` | `invoiceId, receivableId, calcNo, status (DRAFT/ISSUED/VOIDED)`. Tài chính phải tăng `aggregateVersion` của phong bì mỗi lần hóa đơn đổi (Q-37): Cho thuê xếp các sự kiện cùng `calcNo` theo số này, không theo thứ tự giao tin |
| `DepositSettled` | `finance.deposit.settled.v1` | `contractId` | `contractId, settledOn` (cả hai bắt buộc). Cho thuê nghe từ kế hoạch 2d việc 8 (hàng đợi `leasing.finance-invoice`): hợp đồng `DEPOSIT_PENDING` sang `ENDED`, `ended_on` = `settledOn`; tin đến sau cho hợp đồng đã `ENDED` không đổi gì, nên `aggregateVersion` không được so (xem `leasing-service.md`) |

`RoutingKeys.EXCHANGE = "bmy.events"`, `RoutingKeys.DEAD_LETTER_EXCHANGE = "bmy.events.dlx"`. Tiền tính bằng đồng (`long`).

## Quy tắc phiên bản cho bên nhận

- Bỏ qua sự kiện có `aggregateVersion` nhỏ hơn bản đang giữ của cùng `aggregateId`. Bằng nhau thì vẫn ghi: đó là sự kiện phát lại, ghi đè vô hại (`VersionGuard.isStale` trong `libs/common`).
- **So theo từng loại sự kiện.** Khi nhiều loại sự kiện dùng chung dãy số của một đối tượng, bên nhận lưu số đã áp dụng riêng cho từng cặp (`aggregateId`, `type`) và so với đúng số đó. Hiện có: phòng phát `UnitUpserted` và `UnitItemsReplaced` cùng dãy `unit.version`, mỗi loại mang một phần trạng thái. Ví dụ: thay đồ đạc (v1, `UnitItemsReplaced`), rồi sửa phòng (v2, `UnitUpserted`); RabbitMQ giao v2 trước. Nếu chỉ giữ một số cho mỗi phòng, v1 bị coi là cũ và danh mục đồ đạc mất đến lần thay hay phát lại sau. Dãy số tăng trong từng loại, nên so theo từng loại là đúng.
- Phải chịu được sự kiện trùng (cùng `eventId`).
- Sự kiện của các đối tượng khác nhau không có thứ tự với nhau. `UnitUpserted` có thể đến trước `PropertyUpserted` hay `OwnerUpserted` của nó; bên nhận không được giả định bản sao của đối tượng cha đã có (ví dụ: không đặt khóa ngoại từ bản sao phòng sang bản sao cơ sở, không từ chối sự kiện phòng vì chưa thấy cơ sở).
- Bên phát có thể thêm trường mới vào bản ghi mà không đổi `version`; bên nhận bỏ qua trường lạ. Đổi nghĩa hoặc bỏ trường thì tăng `version` và routing key (`.v2`), giữ phát song song bản cũ cho đến khi mọi bên nhận đã chuyển.

## Thêm sự kiện mới

1. Thêm `record` vào gói của dịch vụ phát (`vn.bmy.events.<dịch vụ>`).
2. Thêm hằng số vào `RoutingKeys` theo mẫu `<dịch vụ>.<đối tượng>.<hành động>.v1`.
3. Thêm test khứ hồi (ghi rồi đọc lại) vào `EventJsonTest`.
4. Cập nhật bảng trong tài liệu này.

## Chạy test

`./mvnw -pl libs/events test`
