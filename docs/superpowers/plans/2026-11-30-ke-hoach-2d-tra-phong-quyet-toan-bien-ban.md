# Kế hoạch 2d: Báo trả phòng, biên bản bàn giao và quyết toán

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** leasing-service ghi nhận khách báo trả phòng, lập và khóa biên bản nhận, trả phòng, tính và chốt quyết toán (khoản phải thu cuối cùng của hợp đồng), trả phòng về lịch trống, và kết thúc hợp đồng khi Tài chính báo cọc đã xử lý xong.

**Architecture:** Bộ tính quyết toán là lớp Java thuần dùng lại các mảnh của bộ tính kỳ (tiền thuê từ T + 1, điện nước từng kỳ chưa lên hóa đơn cộng đoạn cuối, phí chia ngày), kiểm bằng kịch bản P.201 của dữ liệu mẫu (1.498.000 ₫). Chốt quyết toán là một giao dịch theo đúng thứ tự khóa của 2c (dòng hợp đồng → dòng `unit_copy` → khóa cơ sở → bản tính): lưu bản tính loại `SETTLEMENT`, thu ngắn dòng lịch về ngày ra, chuyển hợp đồng sang "chờ xử lý cọc", phát hai sự kiện. Biên bản bàn giao lấy hạng mục từ bản sao đồ đạc của phòng, ảnh và chữ ký đi qua `FileService`, chỉ số nhận và trả phòng ghi vào bảng lần đọc sẵn có.

**Tech Stack:** như kế hoạch 2c. Không thêm thư viện.

**Spec:** `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md` (7.2, 8.1 bước 4, 8.5) và `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md` (Q-16, Q-22, Q-23, Q-24, Q-26, Q-27, Q-28, Q-29, Q-30, Q-34, Q-35, Q-36, Q-39, Q-48, Q-53, Q-55). Tài liệu quyết định thắng. Người làm đọc cả hai, `docs/dich-vu/leasing-service.md`, và `docs/man-hinh/du-lieu-mau.md` mục 5, 7, 8.

## Vị trí trong chuỗi kế hoạch

Đây là **2d**. Ranh giới:

- **Tài chính chưa có.** "Bản tính kỳ đã phát hành" và "cọc đã xử lý xong" đến từ sự kiện của Tài chính; test và `smoke.sh` tự gửi các sự kiện đó. Phiếu xử lý cọc, hoàn cọc, hóa đơn cuối là việc của kế hoạch 3.
- **Nhập hợp đồng đang chạy, biên bản bổ sung cho hợp đồng nhập, sinh tệp từ mẫu** thuộc 2e.
- **Việc cần chú ý** ("cọc chờ hoàn", "lập biên bản") do Thông báo tính từ sự kiện hợp đồng (kế hoạch 4); 2d chỉ bảo đảm sự kiện mang đủ trạng thái.
- Màn hình: không vẽ lại bản phác; cập nhật `docs/man-hinh/12-handover.md`, `13-settlement.md`, `18-checkin.md`, `31-handovermobile.md`, `33-moveoutnotice.md` ở chỗ API khác hoặc chốt điều tài liệu đang để mở.

## Global Constraints

- Mọi ràng buộc của kế hoạch 2c còn nguyên: gói theo tầng; quyền theo Q-39 (mỗi API chỉ-quản-trị có test `STAFF` nhận 403); Q-41 (`version` trong thân, 409 `CONCURRENT_UPDATE`, không đổi thì không ghi, không sự kiện); một `ContractUpserted` mỗi lần hợp đồng đổi, phiên bản +1 qua `ContractService.commit`/`bumpVersionIfRowClean`; `ContractEvents`, `ReceivableEvents` là nơi duy nhất dựng thân sự kiện; dữ liệu cá nhân không vào sự kiện hay log (Q-44); nhận ràng buộc bằng tên (`exception.Constraints`); tiền `long`, nhân trước chia sau, làm tròn nửa lên một lần mỗi dòng (Q-11); "hôm nay" từ bean `Clock`; test viết trước, ghi lại lần chạy đỏ; lớp test dùng đồng hồ cố định sẵn có (04/12/2026 hoặc 25/11/2026), hạn chế tạo ngữ cảnh Spring mới (hồ kết nối test giới hạn 5).
- **Thứ tự khóa (không đổi):** dòng hợp đồng (`ContractRepository.findForUpdate`) → dòng `unit_copy` (khi thao tác đổi lịch phòng) → `PropertyLock.acquire` → đọc bản tính bằng truy vấn có khóa. Chốt kỳ chỉ lấy khóa cơ sở rồi khóa dòng kỳ, không khóa hợp đồng. **Thực thể phải được tải lần đầu bằng chính truy vấn có khóa**, không tải rồi mới khóa.
- Mỗi việc tự thêm tệp Flyway số kế tiếp (hiện tới `V13`); không sửa migration đã có; ràng buộc đặt tên rõ.
- Bản tính rỗng không được tạo (Q-51), trừ quyết toán: quyết toán **luôn** được tạo khi chốt, kể cả không có dòng nào (tổng 0), vì Tài chính cần nó để lập phiếu xử lý cọc (Q-36).
- **Tài liệu đi cùng mỗi việc, cùng commit**, chỉ sửa bằng công cụ soạn thảo (không `sed`, không heredoc, không thay chuỗi bằng kịch bản): `docs/nhat-ky-xay-dung.md`, `docs/dich-vu/leasing-service.md`, `docs/dich-vu/libs-events.md` khi đụng sự kiện, tệp `docs/man-hinh/` nêu ở từng việc.

## Review Focus

1. **Khách ra giữa tháng đã đóng tiền thuê, hoặc ra sau ngày kết thúc hợp đồng.** Mong đợi: quyết toán không tự hoàn, không tự phạt, chỉ gợi ý số ngày và số tiền (4.064.516 ₫ của Q-24); ngày ra sau ngày kết thúc thì các ngày thêm được thu theo giá cuối. (`earlyMoveOutSuggestsRefundButChargesNothing`, `moveOutAfterEndDateChargesExtraDays`, việc 5.)
2. **Hai người chốt quyết toán và chốt kỳ cùng lúc.** Mong đợi: điện nước, phí và tiền thuê của kỳ đó nằm trong đúng một bản tính; không bao giờ cả hai, không bao giờ không bên nào. (`settlementRacingPeriodCloseBillsEachAmountOnce`, việc 7.)
3. **Chốt quyết toán khi biên bản trả phòng chưa khóa, thiếu chỉ số cuối, hoặc còn hóa đơn kỳ chưa phát hành.** Mong đợi: 409 nêu rõ thiếu gì; không ghi gì, lịch phòng không đổi. (`closeBlockedBy…`, việc 7.)
4. **Hủy báo trả sau khi một kỳ đã bỏ qua hợp đồng.** Mong đợi: hợp đồng về "có hiệu lực", kỳ kế tiếp thu bù đúng các tháng thiếu, mỗi tháng một dòng. (`cancelNoticeThenNextPeriodCatchesUp`, việc 2.)
5. **Phòng đổi khách trong một kỳ còn mở.** Mong đợi: chỉ số kỳ thuộc về hợp đồng đang ở tại ngày đọc; lượng dùng của khách cũ dừng ở chỉ số trả phòng, của khách mới bắt đầu từ chỉ số nhận phòng; không lẫn. (`newTenantInSamePeriodStartsFromOwnMoveIn`, việc 2.)

---

### Task 1: Báo trả phòng, sửa và hủy báo trả

8.5 bước 1, Q-24, Q-26, Q-27, Q-28.

**Files:** migration (cột `contract.notice_given_on date`); Modify `entity/Contract.java`, `service/ContractService.java` hoặc lớp mới `service/MoveOutService.java`, `controller/ContractController.java`, `service/ContractEvents.java` (đã mang `moveOutDate`); dto; Test `controller/MoveOutNoticeApiTest.java`; Docs `leasing-service.md`, `docs/man-hinh/33-moveoutnotice.md`.

**Interfaces (Produces):**

| Đường | Quyền | Quy tắc |
|---|---|---|
| `POST /v1/contracts/{id}/notice` `{moveOutDate, noticeGivenOn, version}` | ADMIN, STAFF | `ACTIVE` → `NOTICE_GIVEN`; `moveOutDate` không trước `start_date` (bằng ngày bắt đầu là hủy khi khách chưa vào, Q-28); được ở quá khứ và được sau `end_date`; `noticeGivenOn` mặc định hôm nay, không ở tương lai |
| `PUT /v1/contracts/{id}/notice` (cùng thân) | ADMIN, STAFF | `NOTICE_GIVEN`, chưa có bản tính `SETTLEMENT`: đổi ngày ra hoặc ngày báo |
| `POST /v1/contracts/{id}/notice/cancel` `{version}` | ADMIN, STAFF | `NOTICE_GIVEN` → `ACTIVE`, xóa `move_out_date`, `notice_given_on`; chỉ khi chưa có bản tính `SETTLEMENT` (đã có: 409 `SETTLEMENT_CLOSED`) |

- Khóa: hợp đồng → `unit_copy` → khóa cơ sở (như gia hạn). Dòng lịch: `moveOutDate` sau `end_date` (hoặc hợp đồng không thời hạn thì không đổi) → kéo dòng lịch tới ngày ra, chồng thì 409 `OCCUPANCY_OVERLAP` và không đổi gì; `moveOutDate` không sau `end_date` → dòng lịch **giữ nguyên** (chỉ thu ngắn lúc chốt quyết toán). Hủy báo trả hoặc đổi ngày ra về trong hạn → dòng lịch về lại `[start, end]`.
- Mỗi thao tác có đổi: phiên bản +1, một `ContractUpserted` (`status`, `moveOutDate`). Tự tính lại bản tính chưa phát hành theo Q-30 (dùng `RecalculationService.recalculateUnissued` như các thao tác sửa hợp đồng).
- Gia hạn, rút ngắn, thêm giai đoạn giá, sửa lịch, sửa phí trên hợp đồng `NOTICE_GIVEN`: giữ 409 `CONTRACT_NOT_ACTIVE` (muốn sửa thì hủy báo trả trước).
- Mã lỗi mới: `CONTRACT_NOT_NOTICE_GIVEN` (409), `SETTLEMENT_CLOSED` (409), `MOVE_OUT_BEFORE_START` (400).

- [ ] **Step 1: Test thất bại:** `noticeMovesContractToNoticeGivenAndPublishes`; `moveOutBeforeStartIs400`; `moveOutOnStartDateIsAllowed` (Q-28); `moveOutAfterEndDateExtendsOccupancy` và `…IntoNextContractIs409AndChangesNothing`; `moveOutBeforeEndDateKeepsOccupancy`; `editNoticeChangesDateAndOccupancy`; `cancelNoticeRestoresActiveAndOccupancy`; `noticeOnDraftIs409`; `changesOnNoticeGivenContractAre409` (gia hạn, rút ngắn, giá, lịch, phí); `staleVersionIs409`; `unchangedEditPublishesNothing`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh, trọn module. Step 5: Tài liệu, commit** `feat(leasing): báo trả phòng, sửa và hủy báo trả`.

---

### Task 2: Kỳ với hợp đồng đã báo trả; phòng đổi khách trong kỳ; đọc lần đọc nhận phòng

Q-22, Q-23, Q-27; các điểm chuyển tiếp của 2c.

**Files:** Modify `service/PeriodCalculator.java` (ngày kết thúc hiệu dụng), `service/PeriodInputAssembler.java`, `service/PeriodCloseService.java`, `service/ReadingService.java`, `service/BillingPeriodService.java`, `controller/MeterController.java` hoặc `ContractController.java`; Test `controller/PeriodCloseNoticeApiTest.java`, `PeriodCalculatorTest` (thêm), `PeriodReadingApiTest` (thêm), `MeterApiTest` (thêm); Docs `leasing-service.md`, `docs/man-hinh/03-billing.md`, `04-meter.md`.

**Interfaces (Produces):**
- **Hợp đồng được chốt kỳ xét:** `ACTIVE` và `NOTICE_GIVEN`. Với `NOTICE_GIVEN` có ngày ra X (Q-23): kỳ N **bỏ qua** hợp đồng khi T ≥ X hoặc X trước ngày phát hành của hóa đơn kỳ N (lý do bỏ qua `MOVE_OUT_SETTLEMENT`); ngược lại tính bình thường với ngày kết thúc hiệu dụng = ngày sớm hơn của `end_date` và X, tức tiền thuê và phí không vượt X.
- **Phòng phải đọc (Q-22):** phòng có hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN` bắt đầu không sau ngày đọc và ngày ra (nếu có) không trước ngày đọc. Hợp đồng đã ra trước ngày đọc không đòi chỉ số kỳ.
- **Phòng đổi khách trong một kỳ:** mỗi đồng hồ mỗi kỳ vẫn một lần đọc; nó thuộc hợp đồng đang ở tại ngày đọc theo định nghĩa trên. Lần đọc đã lưu mang `contract_id` khác hợp đồng đang ở được coi là **chưa đọc** (hiện ở `GET /v1/periods/{id}` với `reading: null` và một cờ `staleReading: true`); nhập lại thì ghi đè và gắn hợp đồng đang ở. Mốc trước của hợp đồng mới là lần đọc nhận phòng của chính nó.
- `GET /v1/contracts/{id}/move-in-readings` (ADMIN, STAFF) → `[{meterId, type, value, readingDate, hasPhoto, version}]`.

- [ ] **Step 1: Test thất bại.** `PeriodCalculatorTest`: `effectiveEndIsEarlierOfEndDateAndMoveOut` (ra 10/12, kỳ 11: thuê 01–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.484; phí T11 trọn). `PeriodCloseNoticeApiTest`: `noticeGivenWithRentPaidThroughMoveOutIsSkipped` (P.201: ra 30/11, T = 30/11 → không có bản tính kỳ 11, `skipped` lý do `MOVE_OUT_SETTLEMENT`, vẫn phải có chỉ số 25/11); `noticeGivenMovingOutAfterIssueDateIsBilled` (ra 10/12: 1.935.484 + điện nước kỳ 11 + phí T11); `postpaidNoticeGivenIsBilledForTheMonthEnded` (ví dụ trả sau của Q-23); `contractMovedOutBeforeReadingDateNeedsNoReading`; `cancelNoticeThenNextPeriodCatchesUp` (báo trả, kỳ 11 bỏ qua, hủy báo trả, chốt kỳ 12: tiền thuê tháng 12 và tháng 1 hai dòng, điện nước kỳ 11 và 12 hai nhóm, phí T11 và T12). `PeriodReadingApiTest`: `newTenantInSamePeriodStartsFromOwnMoveIn`; `readingOfPreviousTenantIsShownAsStaleAndMustBeReentered`. `MeterApiTest`: `getMoveInReadings`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh; `PeriodCloseSampleDataTest` và các test đua vẫn xanh. Step 5: Tài liệu, commit** `feat(leasing): chốt kỳ với hợp đồng đã báo trả, phòng đổi khách trong kỳ`.

---

### Task 3: Biên bản bàn giao: hạng mục, khóa, phụ lục, so sánh

8.1 bước 4, 8.5 bước 2, Q-48.

**Files:** migration (`handover`, `handover_item`); `entity/Handover.java`, `HandoverItem.java`, `HandoverKind.java`, `HandoverStatus.java`; repository; `service/HandoverService.java`; `controller/HandoverController.java`; dto; Test `controller/HandoverApiTest.java`; Docs `leasing-service.md`, `docs/man-hinh/18-checkin.md`, `12-handover.md`.

**Bảng:**
- `handover`: `id`, `contract_id` (khóa ngoại), `kind` (`CHECK_IN` | `CHECK_OUT`), `parent_id` (phụ lục của biên bản nào; null là biên bản chính), `status` (`DRAFT` | `LOCKED`), `performed_on date`, `notes text`, `signature_file_id`, `locked_at`, `locked_by`, `lock_note text`, `version`, kiểm toán. `handover_main_uq`: duy nhất `(contract_id, kind)` trong các dòng `parent_id is null`. `handover_lock_ck`: `LOCKED` thì có `locked_at`, và có chữ ký **hoặc** `lock_note`.
- `handover_item`: `id`, `handover_id` (xóa theo), `position`, `area text` (khu vực, có thể trống), `name`, `quantity`, `condition text`, `note text`, kiểm toán.

**Interfaces (Produces):**

| Đường | Quyền | Ghi chú |
|---|---|---|
| `POST /v1/contracts/{id}/handovers` `{kind, performedOn}` | ADMIN, STAFF | hợp đồng `ACTIVE`/`NOTICE_GIVEN` (nhận phòng: cả hai; trả phòng: chỉ `NOTICE_GIVEN`); hạng mục chép từ `unit_items_copy` của phòng (tên, số lượng, tình trạng); biên bản trả phòng chép hạng mục từ biên bản nhận phòng đã khóa nếu có; đã có biên bản chính cùng loại: 409 `HANDOVER_EXISTS` |
| `PUT /v1/handovers/{id}` `{performedOn, notes, items[{area, name, quantity, condition, note}], version}` | ADMIN, STAFF | chỉ `DRAFT`; thay cả danh sách hạng mục |
| `POST /v1/handovers/{id}/lock` `{lockNote, version}` | ADMIN, STAFF | cần chữ ký đã tải (việc 4) hoặc `lockNote` không rỗng (ví dụ "khách không ký"); sau đó không sửa được (409 `HANDOVER_LOCKED`) |
| `POST /v1/handovers/{id}/appendices` `{performedOn}` | ADMIN, STAFF | chỉ trên biên bản chính đã khóa; tạo biên bản `DRAFT` có `parent_id`, không chép hạng mục |
| `GET /v1/contracts/{id}/handovers` , `GET /v1/handovers/{id}` | ADMIN, STAFF | kèm phụ lục, ảnh theo khu vực (việc 4), chỉ số (việc 4) |
| `GET /v1/contracts/{id}/handovers/compare` | ADMIN, STAFF | từng hạng mục theo tên: tình trạng lúc nhận, lúc trả, `changed`; hạng mục chỉ có ở một bên |

Biên bản không đổi dòng hợp đồng, không phát sự kiện. Không chặn kích hoạt hay kỳ khi chưa có biên bản nhận phòng (Q-13).

- [ ] **Step 1: Test thất bại:** `checkInCopiesItemsFromUnitCopy` (tên có dấu nguyên vẹn); `secondMainCheckInIs409`; `checkOutRequiresNoticeGiven`; `checkOutCopiesItemsFromLockedCheckIn`; `editReplacesItemsWhileDraft`; `lockNeedsSignatureOrNote`; `lockedHandoverCannotBeEdited`; `appendixOnlyOnLockedMain`; `compareShowsChangedAndMissingItems`; `handoverOnDraftContractIs409`; `staleVersionIs409`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): biên bản bàn giao, khóa, phụ lục, so sánh`.

---

### Task 4: Biên bản: ảnh theo khu vực, chữ ký, chỉ số nhận và trả phòng

Q-48, Q-53, Q-55.

**Files:** migration (nới `meter_reading_kind_ck` thêm `MOVE_OUT`; cột `meter_reading.handover_id`; ràng buộc duy nhất lần đọc `MOVE_OUT` theo `(meter_id, contract_id)`; nới ràng buộc loại tệp và chủ thể của `stored_file`); Modify `service/FileService.java` (chủ thể `HANDOVER`, loại `handover-photo` và `handover-signature`), `application.yml`, `service/HandoverService.java`, `service/MeterService.java`, `entity/ReadingKind.java`; Test `controller/HandoverFilesApiTest.java` (kế thừa `LeasingFilesTestBase`), `controller/HandoverReadingsApiTest.java`; Docs `leasing-service.md`, `docs/man-hinh/12-handover.md`, `31-handovermobile.md`.

**Interfaces (Produces):**
- `POST /v1/handovers/{id}/photos` `{area, contentType, sizeBytes}` → vé tải lên (`handover-photo`: JPEG, PNG, HEIC, 10MB; `label` = khu vực; tối đa 60 ảnh mỗi biên bản); thời điểm chụp là `attached_at` do máy chủ ghi lúc báo xong (Q-48). `POST /v1/handovers/{id}/signature` `{contentType, sizeBytes}` (`handover-signature`: PNG, 1MB; một chữ ký, cái mới thay cái cũ). Cả hai chỉ khi biên bản `DRAFT`; xóa ảnh, chữ ký của biên bản đã khóa: không ai xóa được (409 `HANDOVER_LOCKED`).
- `PUT /v1/handovers/{id}/readings` `{readings:[{meterId, value}], version}`: biên bản nhận phòng ghi lần đọc `MOVE_IN` (đúng bảng và quy tắc của `PUT /v1/contracts/{id}/move-in-readings`, ngày đọc = `performed_on`); biên bản trả phòng ghi lần đọc `MOVE_OUT` (ngày đọc = `performed_on`; không nhỏ hơn lần đọc gần nhất của hợp đồng trên đồng hồ đó trừ khi `replaced`, như lần đọc kỳ). Chỉ khi biên bản `DRAFT`.
- `MeterService.moveOutReading(contractId, meterId): Optional<MeterReading>`.
- Khóa biên bản trả phòng đòi đủ lần đọc `MOVE_OUT` cho mọi đồng hồ đang dùng của phòng (409 `HANDOVER_INCOMPLETE`, nêu đồng hồ thiếu).

- [ ] **Step 1: Test thất bại.** `HandoverFilesApiTest`: `photoByAreaRoundTrip` (khu vực "Phòng tắm" nguyên dấu; `GET` biên bản gom ảnh theo khu vực, có `attachedAt`); `signatureReplacesPreviousOne`; `lockWithSignatureSucceedsWithoutNote`; `filesOfLockedHandoverCannotBeDeletedEvenByAdmin`; `uploadOnLockedHandoverIs409`. `HandoverReadingsApiTest`: `checkInReadingsBecomeMoveInReadings` (P.304 16/11: điện 2.740, nước 198; `GET /v1/contracts/{id}/move-in-readings` trả đúng); `checkOutReadingsBecomeMoveOutReadings` (P.201 30/11: 5.475, 416); `moveOutBelowLatestReadingIs400`; `lockingCheckOutWithoutAllMeterReadingsIs409`; `readingsOnLockedHandoverAre409`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): ảnh, chữ ký và chỉ số của biên bản bàn giao`.

---

### Task 5: Bộ tính quyết toán (Java thuần)

Q-16, Q-24, Q-29. Không Spring, không database.

**Files:** Create `service/SettlementCalculator.java`, `service/SettlementInput.java`, `service/SettlementResult.java`; Modify `service/PeriodCalculator.java` chỉ để mở các hàm dùng chung (tiền thuê từ T, phí theo tháng, nhóm điện nước) cho lớp mới gọi, không đổi hành vi; Test `service/SettlementCalculatorTest.java`; Docs `leasing-service.md` (mục "Quyết toán", bảng ví dụ).

**Interfaces (Produces):**

```java
public record SettlementInput(
        LocalDate settlementDate,                 // ngày chốt, làm ngày phát hành và hạn đóng
        PaymentSchedule schedule, LocalDate startDate, LocalDate endDate, LocalDate moveOutDate,
        LocalDate rentCalculatedThrough, YearMonth feesChargedThrough,
        ToLongFunction<LocalDate> rentAt, int heads,
        List<PeriodInput.MeterUsage> utilities,   // mọi kỳ chưa lên hóa đơn, rồi đoạn cuối đến chỉ số trả phòng (periodMonth null)
        List<PeriodInput.FeeCharge> monthlyFees,
        List<PeriodInput.OneOff> oneOffs,         // khoản phát sinh chưa lên hóa đơn
        List<ManualLine> manualLines) {
    public record ManualLine(String type, String description, long amountVnd) {}   // DAMAGE, REFUND, PENALTY, ADJUSTMENT
}
public record SettlementResult(List<ReceivableLine.Value> lines, long totalVnd,
        LocalDate rentCalculatedThrough, YearMonth feesChargedThrough, RefundHint refundHint) {
    /** Q-24: có khi T > ngày ra. paidThrough = T, unusedDays, suggestedRefundVnd (dương). null khi không có ngày nào đã thu mà chưa ở. */
    public record RefundHint(LocalDate paidThrough, int unusedDays, long suggestedRefundVnd) {}
}
public final class SettlementCalculator { public static SettlementResult calculate(SettlementInput in); }
```

Quy tắc (Q-29, một quy tắc cho trả trước lẫn trả sau):
1. **Tiền thuê:** từ T + 1 đến X = `moveOutDate` (chưa có T: từ `startDate`); mỗi tháng tiền thuê một dòng, chia ngày theo số ngày của tháng tiền thuê khi không trọn; giá `rentAt(đầu khoảng)`. X sau `end_date` vẫn tính tới X. T ≥ X: không có dòng tiền thuê.
2. **Gợi ý hoàn (Q-24):** T > X → `unusedDays` = số ngày từ X + 1 đến T; `suggestedRefundVnd` = tổng theo từng tháng tiền thuê của (giá tháng × số ngày chưa ở trong tháng ÷ số ngày của tháng), làm tròn từng tháng. **Không** tạo dòng nào.
3. **Điện nước (Q-16):** mỗi `MeterUsage` một nhóm dòng, bậc thang tính riêng; đoạn cuối ghi nhãn "… đến ngày trả dd/MM/yyyy".
4. **Phí tháng:** từ sau con trỏ phí đến tháng chứa X, chia theo số ngày ở trong từng tháng (đến X).
5. **Phát sinh chưa lên hóa đơn**, rồi **dòng nhập tay** theo thứ tự nhập; `REFUND` phải âm, `DAMAGE` và `PENALTY` dương, `ADJUSTMENT` khác 0.
6. `totalVnd` = tổng dòng (được âm: khi đó Tài chính hoàn thêm cùng cọc). Con trỏ mới: T = `period_to` lớn nhất của dòng thuê (không có thì giữ), phí = tháng chứa X.

- [ ] **Step 1: Test thất bại:**

```java
@Test void p201() {   // du-lieu-mau mục 7: ra 30/11, T = 30/11, phí đã tính đến 2026-10
    // điện kỳ 11: 230 kWh = 540.000; điện đoạn cuối 26–30/11: 35 kWh = 70.000; nước 12 m³ = 204.000 và 2 m³ = 34.000;
    // phí dịch vụ T11 300.000; bồi thường rèm (DAMAGE) 350.000 → tổng 1.498.000; không có dòng thuê; refundHint null
}
@Test void postpaidMoveOutMidMonth()                // Q-29: thuê 01–10/12 = 1.935.484; phí T12 = 300.000 × 10 ÷ 31 = 96.774
@Test void earlyMoveOutSuggestsRefundButChargesNothing()   // đã thu đến 31/12, ra 10/12: không dòng thuê; hint 21 ngày, 4.064.516
@Test void refundHintAcrossTwoRentMonths()          // đã thu đến 31/01, ra 20/12: 11 ngày tháng 12 + 31 ngày tháng 1
@Test void moveOutAfterEndDateChargesExtraDays()    // kết thúc 30/11, T = 30/11, ra 05/12: thuê 01–05/12 chia 31
@Test void cancelBeforeMoveInHasNoRent()            // Q-28: ra = ngày bắt đầu, hóa đơn đầu đã thu tháng đầu → không dòng thuê, hint đủ số ngày còn lại
@Test void rentCatchUpAfterSkippedPeriods()         // T cách X hai tháng: mỗi tháng một dòng
@Test void manualLinesSignRules()                   // REFUND dương → IllegalArgumentException; DAMAGE âm → như vậy
@Test void totalCanBeNegativeWithRefund()
@Test void finalSegmentIsTieredSeparately()         // 230 + 35 không gộp thành 265 (610.000 chứ không phải 645.000)
@Test void emptySettlementHasNoLinesAndZeroTotal()
@Test void startDay16ScheduleProratesByRentMonth()  // tháng tiền thuê 16/11–15/12, ra 30/11: 15 ngày ÷ 30
```

- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh; `PeriodCalculatorTest` không đổi kết quả. Step 5: Tài liệu, commit** `feat(leasing): bộ tính quyết toán`.

---

### Task 6: Dòng nhập tay và xem trước quyết toán

Q-24, Q-29.

**Files:** migration (`settlement_line`); `entity/SettlementLine.java`; repository; `service/SettlementService.java`, `service/SettlementInputAssembler.java`; `controller/SettlementController.java`; dto; Test `controller/SettlementPreviewApiTest.java`; Docs `leasing-service.md`, `docs/man-hinh/13-settlement.md`.

**Bảng `settlement_line`:** `id`, `contract_id` (khóa ngoại), `position`, `type` (`DAMAGE` | `REFUND` | `PENALTY` | `ADJUSTMENT`), `description`, `amount_vnd` (khác 0; dấu theo loại), `reason text` (bắt buộc với `REFUND`, `PENALTY`, `ADJUSTMENT`), `handover_item_id uuid` (tùy chọn, hạng mục hư hỏng), `version`, kiểm toán.

**Interfaces (Produces):**

| Đường | Quyền | Ghi chú |
|---|---|---|
| `GET /v1/contracts/{id}/settlement` | ADMIN, STAFF | hợp đồng `NOTICE_GIVEN` (hoặc đã chốt: trả bản tính đã lưu). Xem trước tính tại chỗ, không ghi: `{moveOutDate, lines[], totalVnd, depositVnd, refundHint{paidThrough, unusedDays, suggestedRefundVnd}, blockers[{code, message}], manualLines[], closed}` |
| `POST /v1/contracts/{id}/settlement/lines` `{type, description, amountVnd, reason, handoverItemId}` | ADMIN, STAFF | chỉ khi chưa chốt |
| `PUT /v1/settlement-lines/{id}`, `DELETE /v1/settlement-lines/{id}?version=` | ADMIN, STAFF | chỉ khi chưa chốt |

- `SettlementInputAssembler.assemble(contract, settlementDate)`: T, con trỏ phí, điện nước của mọi kỳ **đã chốt** chưa lên hóa đơn của hợp đồng (quy tắc phủ kỳ của 2c) cộng đoạn cuối từ lần đọc gần nhất của hợp đồng đến lần đọc `MOVE_OUT` (đơn giá hiệu lực tại ngày ra), phí, khoản phát sinh chưa lên hóa đơn, dòng nhập tay.
- `blockers` (cũng là điều kiện chặn của việc 7): `HANDOVER_NOT_LOCKED` (chưa có biên bản trả phòng chính đã khóa); `MOVE_OUT_READING_MISSING` (phòng có đồng hồ đang dùng mà thiếu lần đọc trả phòng); `PERIOD_RECEIVABLE_NOT_ISSUED` (còn bản tính kỳ chưa hủy của hợp đồng mà chưa phát hành, Q-29); `OPEN_PERIOD_HAS_READING` (kỳ đang mở của cơ sở đã có chỉ số của hợp đồng này với ngày đọc không sau ngày ra: phải chốt kỳ đó trước, để chỉ số không bị bỏ rơi).
- Mã lỗi: `SETTLEMENT_LINE_NOT_FOUND` (404), `SETTLEMENT_CLOSED` (409), `CONTRACT_NOT_NOTICE_GIVEN` (409).

- [ ] **Step 1: Test thất bại:** `previewOfP201` (dựng P.201 theo dữ liệu mẫu: kỳ 11 đã chốt và bỏ qua hợp đồng, biên bản trả phòng đã khóa với chỉ số 5.475 và 416, dòng `DAMAGE` 350.000 → tổng 1.498.000, cọc 6.000.000, không `blockers`); `previewShowsRefundHint`; `blockersListMissingHandoverReadingAndUnissuedReceivable`; `manualLineRules` (REFUND dương 400, thiếu lý do 400); `linesCannotChangeAfterClose` (đặt bằng SQL một bản tính `SETTLEMENT`); `previewWritesNothing`; `previewOnActiveContractIs409`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): dòng nhập tay và xem trước quyết toán`.

---

### Task 7: Chốt quyết toán và tính lại quyết toán

8.5 bước 4, Q-29, Q-30, Q-36.

**Files:** Modify `service/SettlementService.java`, `service/RecalculationService.java`, `service/ReceivableEvents.java`, `entity/Receivable.java`, `entity/Occupancy.java`, `controller/SettlementController.java`; Test `controller/SettlementCloseApiTest.java`, `service/SettlementRaceTest.java`, `RecalculationApiTest` (thêm); Docs `leasing-service.md`, `docs/nghiep-vu/06-tra-phong-va-xu-ly-coc.md` nếu lệch.

**Interfaces (Produces):** `POST /v1/contracts/{id}/settlement/close` `{version}` (ADMIN, STAFF) → 200 hợp đồng (trạng thái mới) cộng `settlement{receivableId, totalVnd, lines}`. Một giao dịch:
1. Hợp đồng `for update`; so phiên bản; `NOTICE_GIVEN` (khác: 409 `CONTRACT_NOT_NOTICE_GIVEN`); khóa `unit_copy`; `PropertyLock.acquire`; đọc bản tính có khóa.
2. Kiểm `blockers` của việc 6 dưới khóa (409 `SETTLEMENT_NOT_READY`, `errors[]` đủ danh sách); đã có bản tính `SETTLEMENT`: 409 `SETTLEMENT_CLOSED`.
3. Tính bằng `SettlementInputAssembler` + `SettlementCalculator` với ngày chốt = hôm nay; lưu bản tính `SETTLEMENT` (`period_id` null, `calcNo` 1, `issueImmediately` true, `issueDate` = `dueDate` = hôm nay, lịch của hợp đồng, hai con trỏ trước), kể cả khi không có dòng.
4. Dòng lịch thu về `[start, X]` (phòng trống từ X + 1); hợp đồng sang `DEPOSIT_PENDING`; cập nhật `contract_billing_state`.
5. Flush; `ContractEvents.publish` rồi `ReceivableEvents.publish` (`kind SETTLEMENT`).
- Sau khi chốt: chốt kỳ không xét hợp đồng nữa; mọi thao tác sửa hợp đồng trả 409.
- **Tính lại quyết toán** (thay 409 `RECEIVABLE_KIND_NOT_SUPPORTED` của 2c): `POST /v1/receivables/{id}/recalculate` cho loại `SETTLEMENT`: chỉ ADMIN, bắt buộc `reason`; sau khi chốt, ADMIN sửa được dòng nhập tay (`PUT`/`POST`/`DELETE` dòng trả 403 cho STAFF, và đánh dấu `needs_recalc`); tính lại dùng ngày ra và khoảng ngày tiền thuê đã lưu, tính lại điện nước, phí, dòng nhập tay; khác trước thì `calcNo + 1` và phát sự kiện. Đường tự động (`recalculateUnissued`) vẫn bỏ qua quyết toán.

- [ ] **Step 1: Test thất bại.** `SettlementCloseApiTest`: `closeP201` (bản tính `SETTLEMENT` 1.498.000; hai sự kiện theo thứ tự; `ContractUpserted` `status DEPOSIT_PENDING`, `moveOutDate 2026-11-30`; dòng lịch `[…, 2026-12-01)`; kích hoạt hợp đồng mới trên phòng từ 01/12 thành công); `closeBlockedByUnlockedHandover`, `…ByMissingMoveOutReading`, `…ByUnissuedPeriodReceivable` (rồi gửi `InvoiceUpserted ISSUED` thì chốt được), `…ByReadingInOpenPeriod` (mỗi ca: 409, không ghi gì, lịch không đổi); `emptySettlementStillCreatesReceivable` (tổng 0, có sự kiện); `closingTwiceIs409`; `periodCloseAfterSettlementSkipsContract`; `changesAfterSettlementAre409`; `negativeTotalIsAllowed`. `SettlementRaceTest`: `settlementRacingPeriodCloseBillsEachAmountOnce` (20 lượt: sau cả hai, mỗi lần đọc và mỗi tháng phí của hợp đồng nằm trong đúng một bản tính). `RecalculationApiTest`: `adminRecalculatesSettlementAfterEditingManualLine` (calcNo 2, sự kiện mang `reason`); `staffCannotEditLinesOrRecalculateClosedSettlement`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh; test đua 5 lần; các test đua cũ vẫn xanh. Step 5: Tài liệu, commit** `feat(leasing): chốt quyết toán, trả phòng về lịch trống, tính lại quyết toán`.

---

### Task 8: Nghe "cọc đã xử lý xong"

8.5 bước 6, Q-35.

**Files:** Modify `config/MessagingConfig.java` (gắn `finance.deposit.settled.v1` vào hàng đợi `leasing.finance-invoice`), `listener/FinanceInvoiceListener.java` (thêm nhánh) hoặc lớp mới cùng hàng đợi theo mẫu bảng `type` → nhánh; `service/ContractService.java`/`MoveOutService`; migration (cột `contract.ended_on date`); Test `listener/DepositSettledListenerTest.java`, cập nhật test liên kết hàng đợi; Docs `leasing-service.md`, `libs-events.md`.

**Interfaces:** nhận `DepositSettled{contractId, settledOn}`: trong `IdempotentConsumer.runOnce`, khóa hợp đồng `for update`; `DEPOSIT_PENDING` → `ENDED`, `ended_on` = `settledOn`, phiên bản +1, `ContractUpserted`. Hợp đồng đã `ENDED`: không làm gì. Trạng thái khác (`ACTIVE`, `NOTICE_GIVEN`, `DRAFT`…) hoặc không có hợp đồng: bỏ qua, một dòng `WARN` chỉ có mã, không lỗi. Tin sai dạng: thử 3 lần rồi sang hàng đợi lỗi.

- [ ] **Step 1: Test thất bại:** `depositSettledEndsContract` (sự kiện `ContractUpserted` `status ENDED`); `duplicateEventRunsOnce`; `settledForEndedContractDoesNothing`; `settledForActiveContractIsIgnoredWithWarn`; `unknownContractIsIgnoredWithWarn`; `brokenMessageGoesToDlq`; test liên kết hàng đợi phủ khóa mới; `propertyServiceCopySeesEnded` không cần (đã có ở 2b).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): kết thúc hợp đồng khi cọc đã xử lý xong`.

---

### Task 9: Cả cụm: `smoke.sh`, tài liệu tổng

**Files:** Modify `infra/smoke.sh` (bước 24–28), Docs `README.md`, `docs/dich-vu/ha-tang.md`, `docs/dich-vu/leasing-service.md` (rà toàn tệp), `CLAUDE.md` (trạng thái: 2d xong; kế tiếp 2e), nhật ký ("Kế hoạch 2d, còn treo").

**Bước thêm** (trên hợp đồng của phòng P.102 đã qua một kỳ ở bước 19–23):
24. Báo trả phòng với ngày ra = hôm nay: 200, `status NOTICE_GIVEN`; sự kiện hợp đồng mang `moveOutDate`.
25. Lập biên bản trả phòng, nhập chỉ số trả phòng lớn hơn chỉ số kỳ, khóa với ghi chú "khách không ký".
26. Xem trước quyết toán: có `blockers` `PERIOD_RECEIVABLE_NOT_ISSUED`; gửi sự kiện `finance.invoice.upserted.v1` `ISSUED` cho bản tính kỳ qua API quản trị của RabbitMQ; xem lại: hết chặn; tổng bằng số script tự tính (đoạn điện nước cuối, phí chia ngày, tiền thuê nếu T trước ngày ra; nếu T sau ngày ra thì có `refundHint`).
27. Thêm một dòng bồi thường, chốt quyết toán: 200, `status DEPOSIT_PENDING`; hàng đợi tạm nhận `leasing.receivable.calculated.v1` `kind SETTLEMENT`; `GET` tình trạng trống của phòng từ ngày mai: `available true`.
28. Gửi `finance.deposit.settled.v1`: hợp đồng thành `ENDED` (chờ tối đa `WAIT_SECONDS`); ngừng dùng phòng ở property-service nay được (200).

- [ ] **Step 1:** viết các bước; `smoke.sh` in `OK` trên cụm dựng lại từ đầu và lần hai trên cùng cụm.
- [ ] **Step 2:** cố ý làm hỏng ba chỗ, thấy đỏ đúng bước, hoàn lại: bỏ điều kiện chặn "bản tính kỳ chưa phát hành" (26 đỏ); không thu ngắn dòng lịch khi chốt (27 đỏ); tắt nhánh nghe `DepositSettled` (28 đỏ).
- [ ] **Step 3:** `./mvnw -B clean verify` toàn kho xanh; ghi số test từng module.
- [ ] **Step 4:** rà tài liệu; commit `test(infra): smoke.sh qua báo trả, biên bản, quyết toán, kết thúc hợp đồng; tài liệu kế hoạch 2d`.

---

## Tự rà (đã làm khi viết)

- **Phủ phạm vi 2d của mục 4 tài liệu quyết định:** biên bản nhận và trả phòng với hạng mục, ảnh theo khu vực, chữ ký, khóa, phụ lục, so sánh (3, 4); báo trả, hủy báo trả (1); quyết toán với con trỏ, đoạn cuối, dòng nhập tay, gợi ý hoàn (5, 6); các điều kiện chặn, đóng dòng lịch, `ReceivableCalculated` loại quyết toán (7); nghe "cọc đã xử lý xong" (8). Kiểm chứng của mục 4: P.201 cho đúng hóa đơn cuối 1.498.000 (5, 6, 7); phòng trống từ 01/12 (7); hợp đồng trả sau ra giữa tháng (5); sự kiện cọc giả lập chuyển hợp đồng sang "đã kết thúc" (8).
- **Trả nợ của 2c:** hợp đồng đã báo trả ở chốt kỳ, phòng đổi khách trong kỳ, `GET` lần đọc nhận phòng (2); tính lại quyết toán (7); quyết toán thu tiền thuê từ T + 1 kể cả phần trả sau bị Q-25 bỏ qua (5).
- **Để lại có chủ ý:** nhập hợp đồng và chỉ số mở đầu (2e); phiếu xử lý cọc, hoàn cọc, ghi đảo hóa đơn đầu khi hủy trước khi vào ở (kế hoạch 3); việc cần chú ý (kế hoạch 4).
- **Tên dùng xuyên việc:** `MoveOutService` (nếu tách), `HandoverService`, `MeterService.moveOutReading`, `SettlementCalculator`, `SettlementInput`, `SettlementResult.RefundHint`, `SettlementInputAssembler`, `SettlementService`, `settlement_line`, lý do bỏ qua `MOVE_OUT_SETTLEMENT`, mã `SETTLEMENT_NOT_READY`, `SETTLEMENT_CLOSED`.
