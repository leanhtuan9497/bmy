# Kế hoạch 2c: Đồng hồ, kỳ và tính tiền hằng tháng

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** leasing-service đọc đồng hồ, mở và chốt kỳ theo cơ sở, tính đúng khoản phải thu hằng tháng của từng hợp đồng (tiền thuê theo lịch đóng tiền, điện nước bậc thang theo từng kỳ, phí, khoản phát sinh), tính lại khi dữ liệu đổi, và phát sự kiện cho Tài chính.

**Architecture:** Phép tính là lớp Java thuần (`TariffCalculator`, `PeriodCalculator`) nhận đầu vào đã gom sẵn, kiểm bằng số của `docs/man-hinh/du-lieu-mau.md`. Chốt kỳ là một giao dịch: khóa theo cơ sở, tính mọi hợp đồng, lưu bản tính loại `PERIOD` và hai con trỏ chống thu trùng, phát `BillingPeriodUpserted` và `ReceivableCalculated`. Trạng thái "đã phát hành" của một bản tính đến từ sự kiện hóa đơn của Tài chính (bản ghi khai sẵn; Tài chính chưa có nên mọi bản tính coi là chưa phát hành). Thay đổi dữ liệu hợp đồng tự tính lại các bản tính chưa phát hành trong cùng giao dịch.

**Tech Stack:** như kế hoạch 2b. Không thêm thư viện.

**Spec:** `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md` (7.2, 7.2b, 7.3, 8.2) và `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md` (Q-04, Q-05, Q-06, Q-07, Q-10, Q-11, Q-12, Q-14…Q-19, Q-21, Q-22, Q-25, Q-30, Q-34…Q-38, Q-51…Q-55). Tài liệu quyết định thắng. Người làm đọc cả hai, `docs/dich-vu/leasing-service.md`, và `docs/man-hinh/du-lieu-mau.md` mục 3, 4, 5.

## Vị trí trong chuỗi kế hoạch

Đây là **2c**. Ranh giới:

- **Báo trả phòng, quyết toán, biên bản bàn giao thuộc 2d.** Trạng thái `NOTICE_GIVEN` chưa tới được, nên quy tắc Q-23 (bỏ hóa đơn kỳ của hợp đồng đã báo trả) và đoạn điện nước cuối đến ngày ra để 2d. Bộ tính của 2c chỉ xét hợp đồng `ACTIVE`.
- **Lần đọc nhận phòng** (Q-55) nhập qua API trên hợp đồng ở 2c; biên bản nhận phòng của 2d ghi vào cùng bảng.
- **Tài chính chưa có.** 2c khai hai bản ghi sự kiện của Tài chính và viết bên nghe trạng thái hóa đơn; test gửi sự kiện giả. Hạn đóng khi phát hành trễ (Q-07) là việc của Tài chính.
- **Nhập hợp đồng đang chạy** (số dư mở đầu, chỉ số mở đầu) thuộc 2e.
- Màn hình: không vẽ lại bản phác; chỉ cập nhật `docs/man-hinh/` ở chỗ API khác điều tài liệu đang mô tả.

## Global Constraints

- Mọi ràng buộc của kế hoạch 2b còn nguyên: gói theo tầng; quyền theo Q-39 (mỗi API chỉ-quản-trị có test `STAFF` nhận 403); Q-41 (`version` trong thân, 409 `CONCURRENT_UPDATE`, không đổi thì không ghi, không sự kiện); một `ContractUpserted` mỗi lần hợp đồng đổi, phiên bản +1; dữ liệu cá nhân không vào sự kiện hay log (Q-44); nhận ràng buộc bằng tên (`exception.Constraints`); tiền `long`, nhân trước chia sau, làm tròn nửa lên một lần mỗi dòng (Q-11); ngày "hôm nay" lấy từ bean `Clock` (giờ Việt Nam); viết test trước và ghi lại lần chạy đỏ; tài liệu sửa bằng công cụ soạn thảo, không dùng `sed` hay thay chuỗi bằng kịch bản.
- **Mỗi việc tự thêm tệp Flyway số kế tiếp** trong `db/migration` của module (hiện tới `V7`); không sửa migration đã có. Mọi ràng buộc đặt tên rõ.
- **Bài học 2b:** lớp test dùng đồng hồ cố định (như `ActivationApiTest.FixedClock`), không dựa ngày thật; `refresh(…, PESSIMISTIC_WRITE)` của Hibernate đọc trước khóa sau, muốn đọc dưới khóa thì dùng truy vấn `@Lock` hoặc `for update` riêng; thao tác đổi `occupancy` hay cần xếp hàng theo phòng thì khóa dòng hợp đồng rồi dòng `unit_copy`, đúng thứ tự đó.
- **Khóa theo cơ sở (mới):** chốt kỳ, kích hoạt, và mọi thao tác tự tính lại bản tính lấy `pg_advisory_xact_lock` theo mã cơ sở (một hàm dùng chung `PropertyLock.acquire(propertyId)`). Thứ tự: dòng hợp đồng → dòng `unit_copy` (nếu cần) → khóa cơ sở. Chốt kỳ chỉ lấy khóa cơ sở, không khóa dòng hợp đồng.
- **Bản tính rỗng không được tạo** (Q-51).
- **Tài liệu đi cùng mỗi việc, cùng commit:** `docs/nhat-ky-xay-dung.md`, `docs/dich-vu/leasing-service.md`, `docs/dich-vu/libs-events.md` khi đụng sự kiện; `docs/man-hinh/03-billing.md`, `04-meter.md` khi API khác tài liệu.

## Review Focus

1. **Chốt kỳ N khi kỳ N−1 chưa chốt, hoặc còn phòng thiếu chỉ số.** Mong đợi: 409 nêu rõ kỳ hay phòng còn thiếu; không bản tính, không sự kiện nào được ghi. (`closeRequiresPreviousPeriodClosed`, `closeBlockedByMissingReadingNamesTheUnit`, việc 8.)
2. **Hợp đồng kích hoạt đúng lúc kỳ đang chốt.** Mong đợi: tháng tiền thuê của kỳ đó được thu đúng một lần, hoặc ở hóa đơn đầu, hoặc ở hóa đơn kỳ; không bao giờ cả hai, không bao giờ không bên nào. (`activationRacingCloseChargesTheMonthExactlyOnce`, việc 8.)
3. **Chỉ số mới nhỏ hơn chỉ số trước, và chỉ số tăng vọt.** Mong đợi: nhỏ hơn thì từ chối trừ khi ghi là thay đồng hồ; lệch quá 50% so với trung bình thì nhận nhưng đánh dấu, chốt kỳ đòi xác nhận. (`decreasingReadingIsRejectedUnlessReplacement`, `anomalousReadingNeedsConfirmationBeforeClose`, việc 5.)
4. **Hợp đồng vào giữa tháng, sau ngày chốt kỳ.** Mong đợi: phí tháng bị sót được thu ở kỳ sau, chia đúng số ngày (ví dụ 30.000 ₫ của Q-14); điện nước tính từ lần đọc nhận phòng. (`feeMonthMissedByLateStartIsChargedNextPeriod`, việc 7.)
5. **Sửa chỉ số sau khi kỳ đã chốt.** Mong đợi: bản tính chưa phát hành của hợp đồng được tính lại ngay (số lần tính +1, sự kiện mới); bản tính đã phát hành chỉ quản trị tính lại và phải có lý do; bản tính của kỳ sau được đánh dấu "cần tính lại". (`correctingReadingRecalculatesUnissuedAndFlagsNextPeriod`, việc 10.)

---

### Task 1: Dọn nợ của 2b theo Q-51…Q-54

**Files:** Modify `service/ActivationService.java`, `service/TenantService.java`, `service/FileService.java`, `controller/FileController.java`, `controller/ContractController.java`, `service/ContractService.java`, `dto/ContractActivationResponse.java`; Test `ActivationApiTest`, `TenantApiTest`, `FileApiTest`, `ContractAttachmentApiTest`, `ContractDraftApiTest`; Docs `leasing-service.md`, `docs/man-hinh/23-tenants.md`, nhật ký (bỏ các mục đã xử lý khỏi "Kế hoạch 2b, còn treo").

**Interfaces (Produces):**
- Kích hoạt mà bộ tính trả không dòng nào: không lưu `receivable`, không phát `ReceivableCalculated`; phản hồi `firstReceivable: null` (Q-51).
- Phản hồi kích hoạt dựng trong chính giao dịch kích hoạt: `ActivationService.activate` trả một kết quả đủ để controller không mở giao dịch thứ hai (M5 của rà soát 2b).
- `TenantService.update`: 409 `TENANT_CONTACT_REQUIRED`, `detail` "Khách đang đứng tên hợp đồng còn hiệu lực nên phải có số điện thoại hoặc email." khi khách có hợp đồng `ACTIVE`/`NOTICE_GIVEN` và yêu cầu để trống cả hai (Q-52).
- `FileService.delete`: tệp `contract-file` của hợp đồng không còn `DRAFT` đòi `ADMIN` (403 `FORBIDDEN` cho `STAFF`); mỗi lần xóa ghi một dòng `INFO` "Xóa tệp {fileId} loại {kind} của {ownerType} {ownerId} bởi {userId}" (Q-53).
- Giới hạn 6 ảnh giấy tờ: đếm tệp `ATTACHED` cộng tệp `PENDING` có `created_at` trong vòng `bmy.files.upload-ttl` (Q-54).
- `ContractService.createDraft` và đổi khách trên nháp khóa `for share` dòng khách trước khi đọc (M2).

- [ ] **Step 1: Test thất bại.** `postpaidZeroDepositActivationCreatesNoReceivable` (200, `firstReceivable` null, bảng `receivable` rỗng, chỉ một sự kiện `ContractUpserted`); `activationResponseIsBuiltInsideTheTransaction` (spy làm lần đọc sau giao dịch ném lỗi không còn ảnh hưởng: xóa đường đọc phụ là đủ, khẳng định bằng số câu lệnh hoặc bằng việc controller không gọi `ContractService.get`); `removingBothContactsOfTenantWithActiveContractIs409` và `…WithOnlyDraftContractIsAllowed`; `staffCannotDeleteAttachmentOfActiveContract` (403), `staffDeletesAttachmentOfDraftContract` (204), `adminDeletesAttachmentOfActiveContract` (204), `deleteIsLoggedWithoutPersonalData`; `expiredPendingUploadsDoNotCountTowardLimit` (6 bản ghi `PENDING` lùi 16 phút → xin đường mới được 201; 6 bản ghi mới → 409 `FILE_LIMIT_REACHED`).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh, chạy trọn module. Step 5: Tài liệu, commit** `fix(leasing): không tạo bản tính rỗng, giữ cách liên hệ của khách, quyền xóa tệp, giới hạn ảnh`.

---

### Task 2: Sự kiện kỳ và hai sự kiện của Tài chính trong `libs/events`

**Files:** Create `libs/events/src/main/java/vn/bmy/events/leasing/BillingPeriodUpserted.java`, `vn/bmy/events/finance/InvoiceUpserted.java`, `vn/bmy/events/finance/DepositSettled.java`; Modify `RoutingKeys.java`; Test `LeasingEventsJsonTest` (thêm), `finance/FinanceEventsJsonTest.java`; Docs `libs-events.md`, nhật ký.

**Interfaces (Produces, Q-34, Q-35):**

```java
public record BillingPeriodUpserted(UUID periodId, UUID propertyId, String periodMonth, LocalDate readingDate,
        String status, Instant closedAt, Integer receivableCount) {}          // status: OPEN | CLOSED
public record InvoiceUpserted(UUID invoiceId, UUID receivableId, int calcNo, String status) {}
// status: DRAFT | ISSUED | VOIDED  (Tài chính thêm trường ở kế hoạch 3; Cho thuê chỉ đọc ba trường sau)
public record DepositSettled(UUID contractId, LocalDate settledOn) {}

RoutingKeys.BILLING_PERIOD_UPSERTED = "leasing.billing-period.upserted.v1"
RoutingKeys.INVOICE_UPSERTED        = "finance.invoice.upserted.v1"
RoutingKeys.DEPOSIT_SETTLED         = "finance.deposit.settled.v1"
```

- [ ] **Step 1: Test thất bại:** mỗi bản ghi đi một vòng qua `EventEnvelope` và `EventJson.mapper()`; `receivableCount` null giữ null; JSON của `InvoiceUpserted` **đọc được khi có thêm trường lạ** (Tài chính sẽ thêm trường: `{"invoiceId":…,"receivableId":…,"calcNo":2,"status":"ISSUED","totalVnd":1}` → bản ghi đúng); bổ sung kiểm đúng tập khóa cho `tenant`, `residence` của `ContractUpserted` và cho `ReceivableCalculated.Line` (nợ của 2b).
- [ ] **Step 2: Đỏ. Step 3: Viết (kiểm `EventJson.mapper()` đã bỏ qua trường lạ chưa; chưa thì bật ở đó và ghi vào `libs-events.md`). Step 4: Xanh; chạy cả `libs/common`, hai dịch vụ dùng `EventJson`. Step 5: Tài liệu, commit** `feat(events): sự kiện kỳ tính phí, hóa đơn và cọc của Tài chính`.

---

### Task 3: Bộ tính đơn giá (Java thuần)

7.3, Q-11, Q-15, Q-16, Q-17. Bảng giá mẫu ở `du-lieu-mau.md` mục 3.

**Files:** Create `service/TariffCalculator.java`, `service/TariffLine.java`; Test `service/TariffCalculatorTest.java`; Docs `leasing-service.md` (mục "Tính từng khoản"), nhật ký.

**Interfaces (Produces):**

```java
public record TariffLine(String description, long quantity, long unitPriceVnd, long amountVnd) {}

public final class TariffCalculator {
    /** Mỗi bậc có lượng dùng > 0 thành một dòng "…bậc 1 (0–100)". Ngưỡng bậc không chia theo ngày. usage >= 0. */
    public static List<TariffLine> tiered(String label, long usage, List<FeeTier> tiers);
    public static TariffLine flat(String label, long usage, long unitPriceVnd);
    /** Phí cố định: đơn giá × số lượng × days ÷ daysInMonth (làm tròn một lần). quantity 0 → null (không có dòng). */
    public static TariffLine fixed(String label, long unitPriceVnd, int quantity, int days, int daysInMonth);
    public static TariffLine perHead(String label, long unitPriceVnd, int heads, int days, int daysInMonth);
}
```

- [ ] **Step 1: Test thất bại** (bậc mẫu 100 kWh × 2.000, 100 kWh × 2.500, còn lại × 3.000; nước 17.000):

```java
@Test void tieredMatchesSampleData() {      // tổng các dòng
    assertThat(total(tiered("Điện", 112, TIERS))).isEqualTo(230_000);
    assertThat(total(tiered("Điện", 96,  TIERS))).isEqualTo(192_000);
    assertThat(total(tiered("Điện", 141, TIERS))).isEqualTo(302_500);
    assertThat(total(tiered("Điện", 262, TIERS))).isEqualTo(636_000);   // P.305: 200.000 + 250.000 + 62 × 3.000
    assertThat(total(tiered("Điện", 30,  TIERS))).isEqualTo(60_000);    // P.304
    assertThat(total(tiered("Điện", 230, TIERS))).isEqualTo(540_000);   // P.201 kỳ 11 (Q-16)
}
@Test void tieredSplitsIntoOneLinePerUsedTier()     // 262 → ba dòng: 100, 100, 62; 96 → một dòng
@Test void usageExactlyOnTierBoundary()             // 100 → một dòng 200.000; 200 → hai dòng 450.000
@Test void zeroUsageHasNoLines()
@Test void flatWater()                              // 9 m³ → 153.000; 12 → 204.000
@Test void fixedFeeProration()                      // 300.000 × 1 × 15 ÷ 30 = 150.000; × 3 ÷ 30 = 30.000; trọn tháng 300.000
@Test void fixedFeeQuantity()                       // 100.000 × 2 xe = 200.000; quantity 0 → null
@Test void perHeadRoundsOncePerLine()               // 50.000 × 3 người × 10 ÷ 31 = 48.387
@Test void rejectsNegativeUsageAndMalformedTiers()
```

- [ ] **Step 2: Đỏ. Step 3: Viết (dùng `Proration` cho phần chia ngày). Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): bộ tính bậc thang, một giá, cố định, đầu người`.

---

### Task 4: Đồng hồ và lần đọc nhận phòng

7.2, Q-18, Q-55.

**Files:** Create migration `V8__meter.sql`; `entity/Meter.java`, `MeterReading.java`, `ReadingKind.java`; repository; `service/MeterService.java`; `controller/MeterController.java`; dto; Modify `FileService` (loại `meter-photo`, chủ thể `METER_READING`), `application.yml` (`bmy.files.kinds.meter-photo`: JPEG, PNG, HEIC, 10MB); Test `controller/MeterApiTest.java`; Docs.

**Bảng:**
- `meter`: `id`, `unit_id`, `type` (`ELECTRICITY` | `WATER`), `label`, `active boolean`, `version`, kiểm toán. `meter_unit_type_uq`: duy nhất `(unit_id, type)` trong đồng hồ `active`.
- `meter_reading`: `id`, `meter_id` (khóa ngoại), `kind` (`MOVE_IN` | `PERIOD`), `contract_id` (bắt buộc với `MOVE_IN`), `period_id` (bắt buộc với `PERIOD`), `reading_date`, `value bigint` (≥ 0, số nguyên, Q-18), `replaced boolean`, `old_final_value`, `new_start_value` (cùng có khi `replaced`), `usage bigint` (lượng dùng so với lần đọc trước, null với `MOVE_IN`), `anomaly boolean`, `anomaly_confirmed_by`, `anomaly_confirmed_at`, `photo_file_id`, `version`, kiểm toán. `meter_reading_period_uq` duy nhất `(meter_id, period_id)`; `meter_reading_move_in_uq` duy nhất `(meter_id, contract_id)` với `kind = 'MOVE_IN'`; `meter_reading_kind_ck`.

**Interfaces (Produces):**

| Đường | Quyền | Ghi chú |
|---|---|---|
| `GET /v1/units/{id}/meters` | ADMIN, STAFF | kèm lần đọc gần nhất |
| `POST /v1/units/{id}/meters` `{type, label}` | ADMIN | phòng phải có trong bản sao; trùng loại: 409 `METER_DUPLICATE` |
| `POST /v1/meters/{id}/deactivate` `{version}` | ADMIN | |
| `PUT /v1/contracts/{id}/move-in-readings` `{readings:[{meterId, value, readingDate}], version}` | ADMIN, STAFF | hợp đồng `ACTIVE`; đồng hồ phải thuộc phòng của hợp đồng; `readingDate` từ 7 ngày trước ngày bắt đầu đến hôm nay; sửa được cho tới khi hợp đồng có bản tính `PERIOD` đầu tiên (sau đó 409 `MOVE_IN_READING_LOCKED`); không tăng phiên bản hợp đồng, không phát sự kiện |
| `POST /v1/meter-readings/{id}/photo` `{contentType, sizeBytes}` | ADMIN, STAFF | qua `FileService`, một ảnh mỗi lần đọc (ảnh mới thay ảnh cũ) |

```java
public class MeterService {
    List<Meter> activeMetersOf(UUID unitId);
    /** Lần đọc làm mốc cho kỳ đầu của hợp đồng trên đồng hồ này; rỗng nếu chưa nhập. */
    Optional<MeterReading> moveInReading(UUID contractId, UUID meterId);
}
```

- [ ] **Step 1: Test thất bại** `MeterApiTest`: `adminCreatesElectricityAndWaterMeters`; `duplicateActiveMeterOfSameTypeIs409ButAllowedAfterDeactivate`; `staffCannotCreateMeter` (403); `moveInReadingsOfP304` (16/11: điện 2.740, nước 198); `moveInReadingForMeterOfAnotherUnitIs400`; `moveInReadingOnDraftContractIs409`; `moveInReadingDateOutOfWindowIs400`; `moveInReadingCanBeCorrectedBeforeFirstPeriodReceivable`; `photoRoundTripAndReplacement`; `negativeOrFractionalValueIs400`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): đồng hồ và lần đọc nhận phòng`.

---

### Task 5: Kỳ: mở, nhập chỉ số, cảnh báo bất thường

8.2 bước 1, Q-10, Q-18, Q-19.

**Files:** Create migration `V9__…` chỉ khi cần cột mới cho `billing_period`; `service/BillingPeriodService.java`, `service/PeriodOpener.java` (việc định kỳ), `service/ReadingService.java`, `service/BillingPeriodEvents.java`; `controller/BillingPeriodController.java`; dto; Modify `entity/BillingPeriod.java` (thêm thao tác), `listener`/`MessagingConfig` không đổi; Test `controller/BillingPeriodApiTest.java`, `controller/PeriodReadingApiTest.java`, `service/PeriodOpenerTest.java`; Docs (`leasing-service.md`, `docs/man-hinh/04-meter.md`).

**Interfaces (Produces):**

| Đường | Quyền | Ghi chú |
|---|---|---|
| `GET /v1/properties/{id}/periods?page=&size=` | ADMIN, STAFF | mới trước |
| `POST /v1/properties/{id}/periods` `{periodMonth}` | ADMIN, STAFF | mở tay; `reading_date` = ngày đọc cài đặt của tháng đó; chỉ mở được kỳ ngay sau kỳ mới nhất (hoặc kỳ đầu tiên bất kỳ); trùng: 409 `PERIOD_EXISTS`; nhảy cóc: 409 `PERIOD_NOT_NEXT` |
| `GET /v1/periods/{id}` | ADMIN, STAFF | kỳ và từng phòng phải đọc: `{unitId, unitCode, contractId, tenantName, meters:[{meterId, type, previous{value, date}, reading{id, value, readingDate, usage, anomaly, anomalyConfirmed, replaced, hasPhoto, version}}]}`, cùng `missingReadings`, `unconfirmedAnomalies` |
| `PUT /v1/periods/{id}/readings/{meterId}` `{value, readingDate, replaced, oldFinalValue, newStartValue, version}` | ADMIN, STAFF | chỉ kỳ `OPEN` (đã chốt: việc 10) |
| `POST /v1/meter-readings/{id}/confirm-anomaly` `{version}` | ADMIN, STAFF | lưu người và lúc xác nhận |

- Phòng **phải đọc** trong kỳ N (Q-22): phòng đang dùng, có đồng hồ `active`, có hợp đồng `ACTIVE` với `start_date` không sau `reading_date` của kỳ (kể cả hợp đồng đã qua ngày kết thúc chưa xử lý).
- Mốc trước của một lần đọc kỳ: lần đọc `PERIOD` của kỳ liền trước nếu hợp đồng đã ở từ đó, không thì lần đọc `MOVE_IN` của hợp đồng (Q-55); chưa có mốc: `previous` null, lần đọc vẫn nhập được, `usage` null (chốt kỳ sẽ chặn, việc 8).
- `value` nhỏ hơn mốc trước: 400 `READING_DECREASED`, trừ khi `replaced = true` (khi đó `usage = (oldFinalValue − trước) + (value − newStartValue)`, mỗi vế ≥ 0; Q-18).
- Bất thường (Q-19): `usage` lệch quá 50% (trên hoặc dưới) so với trung bình `usage` của tối đa ba kỳ gần nhất của **cùng hợp đồng, cùng đồng hồ**; chưa có kỳ nào thì không đánh dấu. Sửa chỉ số thì tính lại cờ và bỏ xác nhận cũ.
- `PeriodOpener`: `@Scheduled(cron = "${bmy.leasing.period-open-cron:0 5 0 * * *}", zone = "Asia/Ho_Chi_Minh")`, với mỗi cơ sở có trong `property_copy` đang dùng và có ít nhất một hợp đồng `ACTIVE`: nếu hôm nay ≥ ngày đọc của tháng này và kỳ tháng này chưa có, và kỳ tháng trước đã có hoặc cơ sở chưa có kỳ nào, thì mở. `int runOnce(LocalDate today)` cho test. Mở kỳ (tay hay tự động) phát `BillingPeriodUpserted` `status OPEN`, phiên bản của kỳ.
- Villa không có đồng hồ vẫn có kỳ (Q-10): `GET` trả danh sách phòng rỗng.

- [ ] **Step 1: Test thất bại.** `BillingPeriodApiTest`: `openFirstPeriodManuallyPublishesEvent`; `openingSamePeriodTwiceIs409`; `skippingAMonthIs409`; `periodListsUnitsThatMustBeRead` (hợp đồng bắt đầu sau ngày đọc không có trong danh sách; phòng trống không có); `villaPeriodHasNoUnitsToRead`. `PeriodReadingApiTest`: `enterReadingComputesUsageFromPreviousPeriod` (P.203: 4.182 → 4.327 = 145); `firstPeriodUsesMoveInReading` (P.304: 2.740 → 2.770 = 30); `decreasingReadingIsRejectedUnlessReplacement` (thay đồng hồ: cũ 5.300 → 5.350, mới 0 → 20 = 70, đúng ví dụ Q-18); `anomalousReadingIsFlagged` (P.305: 138 rồi 262 → cờ bật; P.203: 135 rồi 145 → không); `noHistoryMeansNoAnomaly`; `confirmAnomalyStoresWhoAndWhen`; `editingReadingClearsConfirmation`; `readingOnClosedPeriodIs409` (đặt `status` bằng SQL); `staleVersionIs409`. `PeriodOpenerTest`: `opensOnReadingDayOnceForPropertiesWithActiveContracts`; `doesNotOpenBeforeReadingDay`; `doesNotOpenWhenPreviousMonthMissing`; `runningTwiceOpensOnce`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): mở kỳ, nhập chỉ số, cảnh báo bất thường`.

---

### Task 6: Khoản phát sinh

Q-21.

**Files:** Create migration (`one_off_charge`); `entity/OneOffCharge.java`, `OneOffKind.java`; repository; `service/OneOffChargeService.java`; `controller/OneOffChargeController.java`; dto; Test `controller/OneOffChargeApiTest.java`; Docs.

**Bảng `one_off_charge`:** `id`, `contract_id` (khóa ngoại), `period_id` (khóa ngoại `billing_period`), `kind` (`ONE_OFF` | `DEPOSIT_TOPUP` | `ADJUSTMENT`), `description text not null`, `amount_vnd bigint not null` (khác 0), `reason text` (bắt buộc khi âm), `ticket_id uuid` (mã sự cố, không khóa ngoại), `version`, kiểm toán. `DEPOSIT_TOPUP` phải dương.

**Interfaces:** `POST /v1/contracts/{id}/one-off-charges` `{kind, description, amountVnd, reason, ticketId}` (ADMIN, STAFF): gắn vào kỳ `OPEN` mới nhất của cơ sở; không có kỳ mở: 409 `NO_OPEN_PERIOD`. `PUT /v1/one-off-charges/{id}`, `DELETE /v1/one-off-charges/{id}`: chỉ khi kỳ của nó còn `OPEN` (đã chốt: 409 `PERIOD_CLOSED`; sửa khoản của kỳ đã chốt đi qua tính lại ở việc 10). `GET /v1/periods/{id}/one-off-charges`. Hợp đồng phải `ACTIVE`.

- [ ] **Step 1: Test thất bại:** `addChargeToOpenPeriod` (P.102: "Thay bản lề tủ, lỗi do khách" 120.000, nguyên dấu); `negativeAmountNeedsReason`; `depositTopUpMustBePositive`; `noOpenPeriodIs409`; `editAndDeleteOnlyWhilePeriodOpen`; `chargeOnDraftContractIs409`; `zeroAmountIs400`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): khoản phát sinh theo kỳ`.

---

### Task 7: Bộ tính của một hợp đồng trong một kỳ (Java thuần)

Lõi của 2c: Q-04, Q-05, Q-11, Q-12, Q-14, Q-15, Q-16, Q-17, Q-25. Không Spring, không database.

**Files:** Create `service/PeriodCalculator.java`, `service/PeriodInput.java`, `service/PeriodResult.java`; Test `service/PeriodCalculatorTest.java`; Docs `leasing-service.md` (mục "Hóa đơn kỳ", bảng ví dụ), nhật ký.

**Interfaces (Produces):**

```java
public record PeriodInput(
        YearMonth periodMonth, LocalDate readingDate, int readingDay,
        PaymentSchedule schedule, LocalDate startDate, LocalDate endDate,     // endDate null = không thời hạn
        LocalDate rentCalculatedThrough,                                      // T; null = chưa tính tiền thuê nào
        YearMonth feesChargedThrough,                                         // null = chưa tính phí tháng nào
        ToLongFunction<LocalDate> rentAt,
        int heads,                                                            // khách đứng tên + người ở cùng
        List<MeterUsage> utilities,                                           // mọi kỳ chưa lên hóa đơn, cũ trước
        List<FeeCharge> monthlyFees,                                          // khoản FIXED, PER_HEAD đang áp dụng
        List<OneOff> oneOffs) {
    public record MeterUsage(YearMonth periodMonth, UUID meterId, MeterType type, String feeName, FeeKind kind,
            long readingFrom, long readingTo, long usage, Long unitPriceVnd, List<FeeTier> tiers,
            LocalDate from, LocalDate to) {}
    /** rateAt: đơn giá hiệu lực tại một ngày (đã trộn ghi đè của hợp đồng); null = chưa có giá hoặc khoản đã ngừng. */
    public record FeeCharge(String feeName, FeeKind kind, int quantity, Function<LocalDate, Long> rateAt) {}
    public record OneOff(String type, String description, long amountVnd) {}
}
public record PeriodResult(LocalDate issueDate, LocalDate dueDate, List<ReceivableLine.Value> lines, long totalVnd,
        LocalDate rentCalculatedThrough, YearMonth feesChargedThrough) {
    public boolean isEmpty();
}
public final class PeriodCalculator { public static PeriodResult calculate(PeriodInput in); }
```

Quy tắc:
1. **Ngày phát hành và hạn đóng:** `issueDate` = ngày đầu tiên không trước `readingDate` có số ngày bằng `issueDay`; `dueDate` = hạn đóng đầu tiên không trước `issueDate` (theo `RentCalendar` với `startDate`). Mặc định, kỳ 11: 26/11 và 05/12. Lịch theo ngày bắt đầu 16, phát hành ngày 7: 07/12 và 16/12 (Q-04).
2. **Tiền thuê (Q-04, Q-12):** bắt đầu từ ngày sau T (chưa có T: từ `startDate`). Với từng tháng tiền thuê `m` liên tiếp: dừng khi `m.from` vượt `endDate`; tính kỳ được gán của `m` (hạn đóng → ngày phát hành → `periodMonthFor`); kỳ được gán sau `periodMonth` thì dừng; không thì một dòng `RENT` cho `[max(m.from, T+1), min(m.to, endDate)]`, giá `rentAt(đầu khoảng)`, chia ngày theo `m.days()` khi không trọn. Trả sau thêm điều kiện của `dueDateFor` sẵn có (không tự xử lý riêng).
3. **Hợp đồng đã qua ngày kết thúc chưa xử lý (Q-25):** `endDate` trước `readingDate` → kết quả rỗng và hai con trỏ giữ nguyên (điện nước, phí tích lại cho lần sau). Bên gọi vẫn đòi chỉ số.
4. **Điện nước (Q-16, Q-17):** mỗi `MeterUsage` là một nhóm dòng riêng, tính bằng `TariffCalculator` với đơn giá đã đặt sẵn trong bản ghi (bên gọi chọn đơn giá hiệu lực tại ngày đọc của **kỳ đó**); diễn giải có tháng kỳ và chỉ số ("Điện kỳ 11/2026: 4.182 → 4.327, bậc 1"); mọi dòng mang `meterId`, `readingFrom`, `readingTo`, `periodFrom`, `periodTo`.
5. **Phí tháng (Q-14, Q-15):** với từng tháng dương lịch từ sau `feesChargedThrough` (chưa có: từ tháng chứa `startDate`) đến `periodMonth`: số ngày ở trong tháng = giao của tháng với `[startDate, endDate]`; 0 ngày thì bỏ; mỗi khoản một dòng `FIXED_FEE` hoặc `PER_HEAD_FEE` với đơn giá `rateAt(ngày đọc của kỳ hiện tại)` cho tháng hiện tại và `rateAt(ngày cuối tháng đó)` cho tháng thu bù; `rateAt` trả null thì không có dòng.
6. **Phát sinh:** mỗi khoản một dòng, loại theo `type`.
7. Thứ tự dòng: tiền thuê, điện, nước, phí, phát sinh. `totalVnd` = tổng dòng. Con trỏ mới: T = `period_to` lớn nhất của dòng `RENT` (không có dòng thì giữ), phí = `periodMonth` (trừ trường hợp 3).

- [ ] **Step 1: Test thất bại** (lịch mặc định, đọc ngày 25, kỳ 2026-11 trừ khi nêu; bậc và giá mẫu):

```java
@Test void p203Period11()   // T = 30/11; thuê T12 6.000.000 + điện 145 kWh 312.500 + nước 11 m³ 187.000 + phí T11 300.000 = 6.799.500; phát hành 26/11, hạn 05/12; T mới 31/12; phí mới 2026-11
@Test void p102WithOneOff() // 5.500.000 + 192.000 + 136.000 + 300.000 + 120.000 = 6.248.000
@Test void p304FirstPeriod()// vào 16/11, T = 30/11 (hóa đơn đầu); thuê T12 6.500.000 + 60.000 + 34.000 + phí T11 300.000 × 15 ÷ 30 = 150.000 → 6.744.000
@Test void p305Tiered()     // 5.800.000 + 636.000 + 170.000 + 300.000 = 6.906.000; ba dòng điện
@Test void villaRentOnly()  // 45.000.000, không đồng hồ, không phí
@Test void feeMonthMissedByLateStartIsChargedNextPeriod()
// vào 28/11, hóa đơn đầu đã thu đến 31/12 (kỳ 11 đã chốt lúc kích hoạt); kỳ 12: thuê tháng 1 + phí T11 300.000 × 3 ÷ 30 = 30.000 + phí T12 300.000 (Q-14)
@Test void twoUnbilledUtilityPeriodsAreTieredSeparately()   // 230 kWh kỳ 11 + 35 kWh kỳ 12 → 540.000 + 70.000, không phải 645.000 (Q-16)
@Test void rentCatchUpAfterSkippedPeriodIsOneLinePerMonth() // T = 30/11, tính ở kỳ 12: hai dòng tháng 12 và tháng 1
@Test void expiredUnhandledContractYieldsEmptyResultAndKeepsPointers()  // kết thúc 31/10, kỳ 11 (Q-25)
@Test void contractEndingMidMonthProratesLastRentAndFees()  // kết thúc 20/12: thuê 01–20/12 = × 20 ÷ 31
@Test void rentNeverGoesPastEndDate()                       // kết thúc 31/12, kỳ 12: không có dòng tháng 1 (ví dụ P.102 của Q-25)
@Test void startDay16ScheduleDatesAndMonth()                // phát hành 07/12, hạn 16/12; dòng thuê 16/12–15/01
@Test void postpaidChargesTheMonthJustEnded()               // trả sau, kỳ 11: thuê tháng 11
@Test void fixedFeeQuantityAndEndedFee()                    // gửi xe 2 × 100.000; khoản rateAt trả null không có dòng
@Test void feeRateEffectiveMidPeriodAppliesWholePeriod()    // Q-17: giá mới từ 15/11 → kỳ 11 dùng giá mới
@Test void rentLinesNeverOverlapAcrossConsecutivePeriods()  // tính chất: chạy 18 kỳ liên tiếp cho 4 tổ hợp lịch × ngày bắt đầu 1, 15, 16, 28, 31 × có/không bỏ một kỳ: các dòng RENT nối liền từ T đầu, không chồng, không hở
@Test void emptyWhenNothingToCharge()                       // isEmpty()
```

- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): bộ tính hóa đơn kỳ của một hợp đồng`.

---

### Task 8: Chốt kỳ

8.2 bước 2 và 3, Q-05, Q-06, Q-10, Q-22, Q-51; M6 của rà soát 2b.

**Files:** Create migration (`contract_billing_state`); `entity/ContractBillingState.java`; repository; `service/PeriodCloseService.java`, `service/PeriodInputAssembler.java`, `service/PropertyLock.java`; Modify `service/ActivationService.java` (lấy khóa cơ sở trước khi đọc kỳ đã chốt), `service/ReceivableEvents.java` (loại `PERIOD`), `entity/Receivable.java`, `controller/BillingPeriodController.java`; Test `controller/PeriodCloseApiTest.java`, `service/PeriodCloseSampleDataTest.java`, `service/PeriodCloseRaceTest.java`; Docs.

**Bảng `contract_billing_state`:** `contract_id` (khóa, khóa ngoại), `fees_charged_through text` (dạng `2026-11`), kiểm toán. (T không lưu: suy từ dòng `RENT`. Điện nước "đã lên hóa đơn" suy từ dòng bản tính có `meter_id` và kỳ.)

**Interfaces (Produces):**

```java
public final class PropertyLock {        // pg_advisory_xact_lock(hashtextextended('leasing.property:' || id, 0))
    void acquire(UUID propertyId);       // MANDATORY transaction
}
public class PeriodInputAssembler {      // gom PeriodInput từ database cho một hợp đồng và một kỳ; dùng lại ở việc 10
    PeriodInput assemble(Contract contract, BillingPeriod period);
}
public class PeriodCloseService { BillingPeriod close(UUID periodId, long version); }
```

`POST /v1/periods/{id}/close` `{version}` (ADMIN, STAFF) → 200 `{period, receivables:[{receivableId, contractId, unitCode, tenantName, issueDate, dueDate, totalVnd}], skipped:[{contractId, unitCode, reason}]}`. Một giao dịch:
1. `PropertyLock.acquire`; tải kỳ `for update`; so phiên bản; phải `OPEN` (409 `PERIOD_CLOSED`); kỳ liền trước của cơ sở phải `CLOSED` hoặc không có (409 `PREVIOUS_PERIOD_OPEN`).
2. Chặn (409 `PERIOD_NOT_READY`, `detail` liệt kê tối đa 10 mã phòng, `errors[]` đủ danh sách): phòng phải đọc còn thiếu lần đọc; lần đọc chưa có mốc trước (thiếu lần đọc nhận phòng, Q-55); lần đọc bất thường chưa xác nhận.
3. Với mỗi hợp đồng `ACTIVE` của cơ sở (theo mã): `assemble` → `PeriodCalculator.calculate`; rỗng thì ghi vào `skipped` (lý do `EXPIRED_UNHANDLED` hoặc `NOTHING_TO_CHARGE`); có dòng thì lưu `receivable` loại `PERIOD` (`period_id`, `calcNo` 1, `issueImmediately` false, lịch của hợp đồng), cập nhật `contract_billing_state`.
4. Kỳ: `CLOSED`, `closed_at`, `receivable_count`; phát `BillingPeriodUpserted` rồi từng `ReceivableCalculated` (`periodId`, `periodMonth`).
- `ActivationService`: gọi `PropertyLock.acquire(propertyId)` sau khóa `unit_copy`, trước khi tính hóa đơn đầu.

- [ ] **Step 1: Test thất bại.** `PeriodCloseSampleDataTest` (đồng hồ cố định 25/11/2026 17:40): dựng Apartment theo `du-lieu-mau.md` mục 3–5 (10 hợp đồng của bảng mục 5 với T phù hợp, P.201 không dựng vì báo trả thuộc 2d, bảng giá, phí dịch vụ 300.000, gửi xe số lượng 0, chỉ số 25/10 và 25/11, lần đọc nhận phòng của P.304, khoản phát sinh của P.102, xác nhận bất thường P.305), mở kỳ 2026-10 và chốt bằng SQL, mở kỳ 2026-11, chốt qua API: **10 bản tính, tổng 67.004.500**, từng phòng đúng cột "Tổng" của bảng (6.183.000 … 6.906.000), `receivable_count` = 10, sự kiện kỳ `CLOSED` mang 10, mười sự kiện `ReceivableCalculated` `kind PERIOD` `issueDate 2026-11-26` `dueDate 2026-12-05`. Thêm `villaPeriodClosesWithOneRentOnlyReceivable` (45.000.000). `PeriodCloseApiTest`: `closeRequiresPreviousPeriodClosed`; `closeBlockedByMissingReadingNamesTheUnit` (không ghi gì, không sự kiện); `closeBlockedByMissingMoveInReading`; `closeBlockedByUnconfirmedAnomaly`; `closingTwiceIs409`; `staleVersionIs409`; `expiredUnhandledContractIsSkippedButStillNeedsReading`; `contractWithNothingToChargeIsSkippedAndNotCounted`; `customScheduleContractGetsItsOwnIssueAndDueDate` (hạn 16/12, phát hành 07/12); `secondPeriodChargesNextRentMonthOnlyOnce` (chốt 11 rồi 12: ràng buộc `receivable_line_rent_no_overlap` không bị chạm, T tiến đúng một tháng); `rentLineOverlapIsStillRejectedByDatabase`. `PeriodCloseRaceTest`: `activationRacingCloseChargesTheMonthExactlyOnce` (hợp đồng nháp bắt đầu 28/11; hai luồng: kích hoạt và chốt kỳ 11, 20 lượt: sau cả hai, tháng 12 của hợp đồng nằm trong đúng một dòng `RENT`, ở hóa đơn đầu hoặc không ở đâu trong kỳ 11 nếu kích hoạt xong sau chốt và khi đó hóa đơn đầu có tháng 12).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh; `PeriodCloseRaceTest` 5 lần liên tiếp; `ActivationRaceTest` vẫn xanh. Step 5: Tài liệu, commit** `feat(leasing): chốt kỳ, bản tính hóa đơn kỳ, khóa theo cơ sở`.

---

### Task 9: Nghe trạng thái hóa đơn của Tài chính

Q-35, Q-37.

**Files:** Create migration (cột `receivable.issued_calc_no int`, `receivable.invoice_status text`); `listener/FinanceInvoiceListener.java`; Modify `config/MessagingConfig.java` (hàng đợi `leasing.finance-invoice` gắn `finance.invoice.upserted.v1`), `entity/Receivable.java`, `repository/ReceivableRepository.java`; Test `listener/FinanceInvoiceListenerTest.java`, `listener/FinanceInvoiceListenerBindingsTest.java`; Docs.

**Interfaces (Produces):** `Receivable.isIssued()` = `invoice_status = 'ISSUED'` và `issued_calc_no = calc_no`. Bên nghe: theo mẫu `PropertyCopyListener` (rẽ theo `type`, `IdempotentConsumer.runOnce`, không ghi thông điệp ngoại lệ). Cập nhật bằng một câu lệnh có điều kiện: chỉ ghi khi `calcNo` của sự kiện ≥ `issued_calc_no` đang lưu (bằng thì ghi đè trạng thái: `ISSUED` rồi `VOIDED` cùng `calcNo` là hợp lệ); `receivableId` không có trong bảng: bỏ qua, log `WARN` chỉ có mã. `DRAFT` ghi `invoice_status = 'DRAFT'`.

- [ ] **Step 1: Test thất bại:** `issuedEventMarksReceivableIssued`; `olderCalcNoIsIgnored`; `voidedAfterIssuedSameCalcNo`; `issuedForOlderCalcNoThanCurrentIsNotIssued` (bản tính đã tính lại lên `calcNo` 2, sự kiện `ISSUED` của 1 → `isIssued()` false); `unknownReceivableIsSkippedWithWarn`; `duplicateEventRunsOnce`; `brokenMessageGoesToDlq`; test liên kết hàng đợi (mẫu `PropertyCopyListenerBindingsTest`).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): nghe trạng thái hóa đơn của Tài chính`.

---

### Task 10: Tính lại

8.2 "Sửa sai", Q-30, Q-20, Q-39, Q-51.

**Files:** Create migration (cột `receivable.needs_recalc boolean not null default false`, `receivable.last_reason text`); `service/RecalculationService.java`; Modify `service/ContractService.java` (gọi tự tính lại), `service/ReadingService.java`, `service/OneOffChargeService.java`, `service/MeterService.java`, `controller/…` (đường tính lại), `service/ReceivableEvents.java`; Test `controller/RecalculationApiTest.java`, `service/AutoRecalculationTest.java`; Docs (`leasing-service.md`, `docs/nghiep-vu/12-sua-sai-va-ghi-dao.md` nếu lệch).

**Interfaces (Produces):**

```java
public class RecalculationService {
    /** Tính lại một bản tính bằng lịch đã lưu trong nó và dữ liệu hiện tại; dòng thay cả bộ; khác trước thì calcNo + 1 và phát sự kiện, giống hệt thì không làm gì. Rỗng → voided = true, vẫn phát (Q-30). */
    Receivable recalculate(UUID receivableId, String reason);
    /** Mọi bản tính chưa phát hành của hợp đồng, theo thứ tự thời gian. Gọi trong giao dịch đã giữ khóa hợp đồng; tự lấy khóa cơ sở. */
    void recalculateUnissued(Contract contract, String reason);
}
```

- `POST /v1/receivables/{id}/recalculate` `{reason}`: bản tính chưa phát hành: ADMIN, STAFF, `reason` tùy chọn; đã phát hành: chỉ ADMIN và `reason` bắt buộc (403 `FORBIDDEN` cho STAFF; thiếu lý do 400). `GET /v1/periods/{id}/receivables` (kèm `issued`, `needsRecalc`, `calcNo`, `voided`).
- **Tự tính lại** (Q-30) trong cùng giao dịch, sau khi dữ liệu đổi: thêm giai đoạn giá, sửa ghi đè phí, sửa người ở cùng, gia hạn, rút ngắn, sửa lịch (bản tính giữ lịch đã lưu nên thường không đổi), sửa lần đọc nhận phòng, sửa chỉ số của kỳ đã chốt, thêm hay sửa khoản phát sinh của kỳ đã chốt. Chỉ bản tính **chưa phát hành**; bản tính đã phát hành không bị đụng và được trả trong `affectedReceivables` của phản hồi.
- **Sửa dữ liệu của kỳ đã chốt:** `PUT /v1/periods/{id}/readings/{meterId}` và các đường khoản phát sinh nay nhận kỳ `CLOSED` cho ADMIN, STAFF khi bản tính của hợp đồng đó ở kỳ ấy chưa phát hành; đã phát hành thì chỉ ADMIN. Sửa chỉ số kỳ N khi hợp đồng đã có bản tính kỳ N+1: bản tính kỳ N+1 được đặt `needs_recalc = true` (không tự tính, không sự kiện); tính lại nó thì cờ tắt.
- Tính lại hóa đơn đầu (`FIRST`): giữ khoảng ngày của các dòng `RENT`, tính lại số tiền theo giá hiện tại; cọc theo hợp đồng.
- Tính lại bản tính kỳ: dùng `PeriodInputAssembler` với con trỏ "trước bản tính này" (T và con trỏ phí lùi về giá trị trước khi bản tính này được tạo; suy từ chính các dòng của nó).

- [ ] **Step 1: Test thất bại.** `RecalculationApiTest`: `manualRecalcWithoutChangesDoesNothing` (calcNo giữ, không sự kiện); `staffRecalculatesUnissued`; `staffCannotRecalculateIssued` (403), `adminRecalculatesIssuedWithReason` (calcNo 2, sự kiện mang `reason`), `adminWithoutReasonIs400`; `recalcKeepsStoredScheduleAndDateRanges` (đổi lịch hợp đồng rồi tính lại: hạn và khoảng ngày như cũ); `recalcThatEmptiesReceivableSendsVoided`. `AutoRecalculationTest`: `correctingReadingRecalculatesUnissuedAndFlagsNextPeriod` (sửa chỉ số kỳ 11 của P.203 từ 4.327 xuống 4.317: bản tính kỳ 11 thành điện 135 kWh = 287.500, calcNo 2, một sự kiện; bản tính kỳ 12 `needsRecalc` true, không sự kiện); `retroactiveRentPeriodRecalculatesUnissuedReceivables` (thay cho hành vi "chỉ liệt kê" của 2b: bản tính chưa phát hành được tính lại, bản đã phát hành nằm trong `affectedReceivables`); `issuedReceivableIsNotTouchedByAutoRecalc`; `oneOffAddedToClosedPeriodRecalculates`; `occupantChangeRecalculatesPerHeadFee`; `changeThatDoesNotAffectAmountsPublishesNoReceivableEvent`; `contractEventAndReceivableEventAreBothInOutboxOrNeither` (ép lỗi ở bước tính lại: cả thay đổi hợp đồng cũng hủy).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh; trọn module. Step 5: Tài liệu, commit** `feat(leasing): tính lại bằng tay và tự động, đánh dấu kỳ sau cần tính lại`.

---

### Task 11: Phát lại, và API đọc cho màn Chốt kỳ

Q-38.

**Files:** Modify `service/RepublishService.java`, `controller/RepublishController.java`, `controller/BillingPeriodController.java`; Test `RepublishApiTest` (thêm), `controller/PeriodSummaryApiTest.java`; Docs (`leasing-service.md`, `docs/man-hinh/03-billing.md`).

**Interfaces:** phát lại thêm mọi kỳ (`BillingPeriodUpserted`, phiên bản hiện tại) trước các bản tính; phản hồi `{contracts, periods, receivables}`. `GET /v1/periods/{id}/summary` → `{period, readingProgress{required, entered, anomaliesUnconfirmed}, receivables{count, totalVnd, issued, needsRecalc}, byType[{type, totalVnd}], skipped[]}` cho dòng "Đối chiếu" và các cột của màn Chốt kỳ.

- [ ] **Step 1: Test thất bại:** `republishIncludesPeriodsBeforeReceivables` (thứ tự trong `outbox_event.seq`); `summaryOfSamplePeriod11` (10 bản tính, 67.004.500, theo loại: thuê 59.600.000, điện 2.870.500, nước 1.564.000, phí 2.850.000, phát sinh 120.000); `summaryOfOpenPeriodShowsReadingProgress`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): phát lại kỳ, tóm tắt kỳ cho màn chốt kỳ`.

---

### Task 12: Cả cụm: `smoke.sh`, tài liệu tổng

**Files:** Modify `infra/smoke.sh` (bước 19–23), Docs `README.md`, `docs/dich-vu/ha-tang.md`, `docs/dich-vu/leasing-service.md` (rà toàn tệp, bảng cấu trúc mã, danh sách test), `CLAUDE.md` (trạng thái: 2c xong; kế tiếp 2d), nhật ký ("Kế hoạch 2c, còn treo").

**Bước thêm:**
19. Tạo khoản điện bậc thang, nước một giá, phí dịch vụ cho cơ sở; tạo hai đồng hồ cho phòng P.101.
20. Nhập lần đọc nhận phòng cho hợp đồng đã kích hoạt ở bước 17.
21. Mở kỳ của tháng hiện tại (hoặc tháng kỳ kế tiếp hợp lệ), nhập chỉ số điện nước lớn hơn lần đọc nhận phòng; nhập thử chỉ số nhỏ hơn: 400 `READING_DECREASED`.
22. Chốt kỳ: 200; hàng đợi tạm nhận `leasing.billing-period.upserted.v1` `CLOSED` và `leasing.receivable.calculated.v1` `kind PERIOD`; tổng bản tính bằng số script tự tính (điện theo bậc, nước, phí chia ngày, tiền thuê nếu tháng được gán vào kỳ).
23. Sửa chỉ số của kỳ đã chốt: bản tính có `calcNo` 2 và tổng mới bằng số script tính lại.

- [ ] **Step 1:** viết các bước; `smoke.sh` in `OK` trên cụm dựng lại từ đầu, và lần hai trên cùng cụm.
- [ ] **Step 2:** cố ý làm hỏng ba chỗ, thấy đỏ đúng bước, hoàn lại: bỏ điều kiện "kỳ trước đã chốt" (thêm một bước kiểm vào 22 nếu cần); cho bậc thang tính một giá (22 đỏ); tắt tự tính lại (23 đỏ).
- [ ] **Step 3:** `./mvnw -B clean verify` toàn kho xanh; ghi số test từng module.
- [ ] **Step 4:** rà tài liệu; commit `test(infra): smoke.sh qua đồng hồ, kỳ, chốt kỳ, tính lại; tài liệu kế hoạch 2c`.

---

## Tự rà (đã làm khi viết)

- **Phủ phạm vi 2c của mục 4 tài liệu quyết định:** đồng hồ, lần đọc, ảnh, thay đồng hồ, bất thường (4, 5); kỳ mở bằng việc định kỳ, chốt tuần tự (5, 8); khoản phát sinh (6); bộ tính với gán kỳ, hai con trỏ, chia ngày, bậc thang từng kỳ, ngày 29–31 (3, 7); `BillingPeriodUpserted`, `ReceivableCalculated` loại kỳ (2, 5, 8); tính lại tự động và bằng tay (10); hai sự kiện Tài chính và bên nghe (2, 9). Kiểm chứng của mục 4: kỳ 11 dữ liệu mẫu 10 bản tính, 67.004.500, số bản tính trong sự kiện = 10 (8); hợp đồng đóng ngày 16 (7, 8); ràng buộc mỗi ngày tiền thuê một lần (8).
- **Để lại có chủ ý:** Q-23 và đoạn điện nước cuối (2d); số dư và chỉ số mở đầu của hợp đồng nhập (2e); hạn đóng khi phát hành trễ, nút phát hành (kế hoạch 3).
- **Tên dùng xuyên việc:** `TariffCalculator`, `PeriodCalculator`, `PeriodInput`, `PeriodResult`, `PeriodInputAssembler`, `PropertyLock.acquire`, `PeriodCloseService.close`, `RecalculationService.recalculate`/`recalculateUnissued`, `Receivable.isIssued`, `MeterService.moveInReading`, `contract_billing_state.fees_charged_through`.
