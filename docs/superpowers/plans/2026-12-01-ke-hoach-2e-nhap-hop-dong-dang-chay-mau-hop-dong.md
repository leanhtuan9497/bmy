# Kế hoạch 2e: Nhập hợp đồng đang chạy và sinh hợp đồng từ mẫu

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** leasing-service nhập được hợp đồng đã chạy từ trước khi có hệ thống (cọc đang giữ, số còn nợ, mốc tiền thuê đã trả, chỉ số mở đầu) để hợp đồng đó đi tiếp chu kỳ hằng tháng và trả phòng như mọi hợp đồng khác, và sinh được tệp hợp đồng DOCX từ mẫu của cơ sở.

**Architecture:** Hợp đồng nhập là một hợp đồng thường, vào thẳng trạng thái `ACTIVE` qua một đường riêng của quản trị, không có bản tính hóa đơn đầu. Trạng thái mở đầu nằm ở bảng mới `opening_balance` (một dòng mỗi hợp đồng, có phiên bản riêng) và đi sang Tài chính bằng sự kiện mới `OpeningBalanceUpserted`. Hai con trỏ của bộ tính được gieo lúc nhập: T (tiền thuê đã tính đến) là số lớn hơn giữa dòng `RENT` xa nhất và `opening_balance.rent_paid_through`; con trỏ phí là dòng `contract_billing_state`. Chỉ số mở đầu dùng lại lần đọc loại `MOVE_IN` (Q-55), nên bộ tính kỳ, tính lại và quyết toán không cần biết hợp đồng là hợp đồng nhập. Sinh hợp đồng là một lớp Java thuần đọc tệp DOCX như tệp zip, thay chỗ điền `{{ten_truong}}` trong XML rồi trả tệp về, không lưu.

**Tech Stack:** như kế hoạch 2d. **Không thêm thư viện** (xem "Quy ước cần chủ dự án biết").

**Spec:** `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md` (8.1b, 7.2, 7.2b, 7.4, 6.5) và `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md` (Q-09, Q-31, Q-32, Q-33, Q-34, Q-37, Q-38, Q-39, Q-41, Q-44, Q-49, Q-55). Tài liệu quyết định thắng. Người làm đọc cả hai, `docs/nghiep-vu/02-nhap-hop-dong-dang-chay.md`, `docs/dich-vu/leasing-service.md`, `docs/man-hinh/17-importcontract.md`, và `docs/man-hinh/du-lieu-mau.md` mục 4 (đoạn "Nhập hợp đồng đang chạy").

## Vị trí trong chuỗi kế hoạch

Đây là **2e**, kế hoạch cuối của leasing-service. Ranh giới:

- **Tài chính chưa có.** Bút toán mở sổ, hóa đơn "nợ mở sổ", ghi đảo khi sửa hoặc hủy là việc của kế hoạch 3; 2e chỉ phát sự kiện mang đủ trạng thái và phiên bản.
- **Nhập hàng loạt từ tệp** không làm (8.1b cho phép để sau); nhập từng hợp đồng qua API.
- **Mẫu hợp đồng thật của chủ dự án chưa có.** Danh sách trường điền sẵn ở việc 6 là đề xuất của nhóm xây theo dữ liệu hệ thống đang giữ; kiểm bằng một mẫu thử dựng trong test. Có mẫu thật thì chỉ thêm trường, không đổi cơ chế.
- **Chuyển PDF, ký điện tử** không làm (Q-49).
- Màn hình: không vẽ lại bản phác; cập nhật `docs/man-hinh/17-importcontract.md`, `16-contractdetail.md`, `09-contract.md`, `18-checkin.md` ở chỗ API chốt điều tài liệu đang để mở.

## Quy ước cần chủ dự án biết

- **Sinh DOCX không dùng thư viện ngoài.** DOCX là tệp zip chứa XML; mã dùng `java.util.zip` và bộ đọc XML của JDK. Nguồn của lựa chọn: tránh kéo Apache POI (hơn 10 MB phụ thuộc) cho một việc thay chữ. Giá phải trả: chỗ điền chỉ được nằm trong thân văn bản, đầu trang, chân trang và ô bảng; không hỗ trợ lặp dòng bảng theo danh sách (người ở cùng được điền thành một đoạn chữ).
- **Tên bảng và sự kiện:** `opening_balance`, `OpeningBalanceUpserted` (đúng Q-34). **Cờ trên hợp đồng:** cột `contract.imported`.
- **Loại tệp mới** của `FileService`: `contract-template`, chủ là cơ sở.

## Global Constraints

- Mọi ràng buộc của kế hoạch 2d còn nguyên: gói theo tầng; quyền theo Q-39 (mỗi API chỉ-quản-trị có test `STAFF` nhận 403); Q-41 (`version` trong thân, 409 `CONCURRENT_UPDATE`, không đổi thì không ghi, không sự kiện); một `ContractUpserted` mỗi lần hợp đồng đổi qua `ContractService.commit`; `ContractEvents`, `ReceivableEvents` và lớp mới `OpeningBalanceEvents` là nơi duy nhất dựng thân sự kiện; dữ liệu cá nhân không vào sự kiện hay log ngoài các trường Q-34 đã liệt kê (Q-44); nhận ràng buộc bằng tên (`exception.Constraints`); tiền `long`, nhân trước chia sau, làm tròn nửa lên một lần mỗi dòng; "hôm nay" từ bean `Clock`; test viết trước, ghi lại lần chạy đỏ; hạn chế tạo ngữ cảnh Spring mới (hồ kết nối test giới hạn 5).
- **Thứ tự khóa (không đổi):** biên bản → dòng hợp đồng (`findForUpdate`, thực thể phải được tải lần đầu bằng chính truy vấn có khóa) → dòng `unit_copy` → `PropertyLock.acquire` → các kỳ đang mở theo tháng tăng dần → bản tính có khóa → tệp → lần đọc. Chốt kỳ: khóa cơ sở → dòng kỳ.
- Mỗi việc tự thêm tệp Flyway số kế tiếp (hiện tới `V19`); không sửa migration đã có; ràng buộc đặt tên rõ.
- **Phán quyết của kế hoạch 2d còn hiệu lực** (R3: tính lại không thu hẹp tiền thuê đã lưu; quyết toán chỉ gợi ý hoàn). Hợp đồng nhập phải đi qua được mọi đường của 2c và 2d mà không cần nhánh riêng, trừ chỗ kế hoạch này nêu.
- **Tài liệu đi cùng mỗi việc, cùng commit**, chỉ sửa bằng công cụ soạn thảo (không `sed`, không heredoc, không thay chuỗi bằng kịch bản): `docs/nhat-ky-xay-dung.md`, `docs/dich-vu/leasing-service.md`, `docs/dich-vu/libs-events.md` khi đụng sự kiện, `docs/nghiep-vu/02-…` khi chốt điều đang mở, tệp `docs/man-hinh/` nêu ở từng việc. Quy tắc mới của nhóm xây ghi rõ "mặc định của nhóm xây, chờ chủ dự án duyệt".

## Review Focus

1. **Tiền thuê của hợp đồng nhập bị thu trùng hoặc bỏ sót quanh mốc T.** Mong đợi: kỳ đầu thu tiền thuê bắt đầu đúng ngày T + 1 với cả bốn tổ hợp lịch; không có dòng `RENT` nào phủ ngày ≤ T. (`firstPeriodBillsRentFromDayAfterPaidThrough…`, việc 3.)
2. **Hợp đồng nhập trả phòng khi tiền thuê đã trả trước qua ngày ra, mà không có dòng `RENT` nào được lưu cho quãng đó.** Mong đợi: quyết toán vẫn ra gợi ý hoàn đúng số ngày, tính theo giá của hợp đồng; không lỗi 500. (`importedContractMoveOutBeforePaidThroughShowsRefundHint`, việc 3.)
3. **Sửa mốc T hoặc hủy hợp đồng nhập sau khi kỳ đầu đã chốt.** Mong đợi: 409, không ghi gì, không sự kiện. (`editAfterFirstPeriodReceivableIs409`, `cancelAfter…Is409`, việc 4.)
4. **Sự kiện số dư mở đầu đến Tài chính sai thứ tự hoặc trùng.** Mong đợi: mỗi lần đổi tăng đúng một phiên bản; không đổi thì không phát; phát lại toàn bộ mang phiên bản hiện tại. (việc 2, 4.)
5. **Mẫu DOCX do Word lưu tách một chỗ điền thành nhiều đoạn chữ, hoặc giá trị có ký tự `&`, `<`, dấu tiếng Việt.** Mong đợi: chỗ điền vẫn được thay; tệp sinh ra mở được, chữ nguyên dấu. (`placeholderSplitAcrossRunsIsFilled`, `valuesAreXmlEscapedAndKeepDiacritics`, việc 5.)

---

### Task 1: Sự kiện `OpeningBalanceUpserted` và bảng `opening_balance`

Q-32, Q-34.

**Files:** Create `libs/events/src/main/java/vn/bmy/events/leasing/OpeningBalanceUpserted.java`; migration `V20__opening_balance.sql`; Create `entity/OpeningBalance.java`, `entity/OpeningBalanceStatus.java` (`ACTIVE`, `CANCELLED`), `repository/OpeningBalanceRepository.java`, `service/OpeningBalanceEvents.java`; Modify `entity/Contract.java` (cột `imported boolean not null default false`), `dto/ContractResponse.java` (`imported`); Test `libs/events` (tuần tự hóa), `service/OpeningBalanceEventsTest.java`; Docs `libs-events.md`, `leasing-service.md`.

**Interfaces (Produces):**

- `OpeningBalanceUpserted` (`leasing.opening-balance.upserted.v1`): `contractId, unitId, propertyId, ownerId, depositHeldVnd, openingDebtVnd, debtDescription, rentPaidThrough, status, tenantName`. `aggregateId` = mã hợp đồng, `aggregateVersion` = `opening_balance.version`.
- Bảng `opening_balance`: `contract_id uuid` (khóa chính, khóa ngoại tới `contract`), `deposit_held_vnd bigint` ≥ 0, `opening_debt_vnd bigint` ≥ 0, `debt_description varchar(500)` (bắt buộc khi nợ > 0: ràng buộc `opening_balance_debt_description_ck`), `rent_paid_through date not null`, `status`, `version bigint`, bốn cột kiểm toán. Ràng buộc đặt tên: `opening_balance_deposit_ck`, `opening_balance_debt_ck`.
- `OpeningBalanceEvents.publish(OpeningBalance, Contract)`: ghi một dòng outbox trong giao dịch hiện tại.

- [ ] **Step 1: Test thất bại:** `openingBalanceUpsertedRoundTripsWithVietnameseText` (libs/events); `publishWritesOneOutboxRowWithBalanceVersion`; `debtWithoutDescriptionViolatesNamedConstraint`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh (`libs/events` và trọn module leasing). Step 5: Tài liệu, commit** `feat(leasing): bảng số dư mở đầu và sự kiện OpeningBalanceUpserted`.

---

### Task 2: Nhập một hợp đồng đang chạy

8.1b, Q-09, Q-31, Q-33, Q-39.

**Files:** Create `service/ContractImportService.java`, `dto/ContractImportRequest.java`, `dto/OpeningBalanceRequest.java`, `dto/OpeningBalanceResponse.java`, `dto/ContractImportResponse.java`; Modify `controller/ContractController.java`, `repository/ReceivableRepository.java` hoặc nơi tính T (xem việc 3; ở việc này chỉ lưu), `service/MeterService.java` (đường ghi lần đọc `MOVE_IN` dùng lại được từ nhập); Test `controller/ContractImportApiTest.java`; Docs `leasing-service.md`, `nghiep-vu/02`, `man-hinh/17-importcontract.md`.

**Interfaces (Produces):**

`POST /v1/contracts/import` (chỉ ADMIN). Thân:

| Trường | Quy tắc |
|---|---|
| `unitId`, `tenantId`, `occupants[]`, `residence`, `feeOverrides[]` | như tạo hợp đồng nháp (dùng lại kiểm tra của `ContractService`) |
| `startDate` | bắt buộc, không sau hôm nay (ngày thật trong quá khứ) |
| `endDate` | tùy chọn; có thì không trước hôm nay (hợp đồng đã hết hạn không nhập bằng đường này: 400 `IMPORT_ALREADY_ENDED`) |
| `rentPeriods[]` | ít nhất giai đoạn giá đang áp dụng; giai đoạn đầu bắt đầu đúng `startDate` |
| `schedule` | khối lịch đóng tiền; bỏ trống thì lấy mặc định của cơ sở (Q-09) |
| `openingBalance.depositHeldVnd`, `openingDebtVnd`, `debtDescription` | ≥ 0; nợ > 0 thì diễn giải bắt buộc (400 `OPENING_DEBT_DESCRIPTION_REQUIRED`) |
| `openingBalance.rentPaidThrough` | bắt buộc; phải là `startDate − 1` (chưa trả tháng nào) hoặc ngày cuối của một tháng tiền thuê theo `RentCalendar` của lịch vừa nhập; sai thì 400 `RENT_PAID_THROUGH_NOT_MONTH_END`, thân lỗi nêu hai ngày hợp lệ gần nhất |
| `openingReadings[] {meterId, value, readingDate}` | bắt buộc đủ mọi đồng hồ đang dùng của phòng (thiếu: 400 `OPENING_READING_REQUIRED` nêu tên đồng hồ); `readingDate` không sau hôm nay, không trước `startDate − 7`; phòng không có đồng hồ thì để trống |
| `feesChargedThrough` (`yyyy-MM`) | tùy chọn. Mặc định: tháng liền trước tháng của kỳ đang mở của cơ sở; cơ sở chưa có kỳ nào thì tháng liền trước tháng hiện tại (Q-33) |

Một giao dịch, theo thứ tự khóa: dòng `unit_copy` → khóa cơ sở. Ghi: hợp đồng `ACTIVE` với `imported = true`, `deposit_vnd = depositHeldVnd`; giai đoạn giá, người ở cùng, ghi đè phí; dòng lịch chiếm chỗ từ `startDate` (chồng lịch: 409 `OCCUPANCY_OVERLAP`; phòng còn hợp đồng hết hạn chưa xử lý: 409 `UNIT_HAS_EXPIRED_CONTRACT`; phòng đã ngừng: như kích hoạt); `opening_balance` phiên bản 0 (bộ đếm bắt đầu từ 0 như hợp đồng; sửa lần đầu là 1); lần đọc `MOVE_IN` cho từng đồng hồ; dòng `contract_billing_state`. **Không** tạo bản tính `FIRST`, không phát `ReceivableCalculated`. Phát đúng một `ContractUpserted` và một `OpeningBalanceUpserted` (luôn phát, kể cả cọc 0 và nợ 0; Tài chính tự bỏ qua số 0).

Phản hồi 201: hợp đồng (như `ContractResponse`) kèm `openingBalance {depositHeldVnd, openingDebtVnd, debtDescription, rentPaidThrough, status, version}` và `feesChargedThrough`.

`GET /v1/contracts/{id}` của hợp đồng nhập trả thêm `openingBalance` (ADMIN, STAFF đều đọc được).

- [ ] **Step 1: Test thất bại:** `importP202CreatesActiveContractWithOpeningState` (P.202: bắt đầu 01/06/2026, giá 6.000.000, cọc 6.000.000, nợ 0, trả đến 30/09/2026, điện 3.906 và nước 287 ngày 25/08/2026; kiểm hợp đồng `ACTIVE`, `imported`, dòng lịch, `opening_balance`, hai lần đọc `MOVE_IN`, con trỏ phí, không có `receivable`, đúng hai dòng outbox); `staffIs403`; `rentPaidThroughMidMonthIs400` (15/09) và `…AcceptsMonthEndAndDayBeforeStart`; `rentPaidThroughFollowsStartDaySchedule` (lịch theo ngày bắt đầu 16: 15/10 hợp lệ, 30/09 không); `debtWithoutDescriptionIs400`; `missingOpeningReadingIs400NamingMeter`; `unitWithoutMetersNeedsNoReadings`; `overlappingImportIs409AndWritesNothing`; `secondImportOnSameUnitRacesToOneWinner` (hai luồng); `futureStartIs400`; `endedContractIs400`; `zeroDepositAndDebtStillPublishes`; `vietnameseTenantNameSurvives`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh, trọn module. Step 5: Tài liệu, commit** `feat(leasing): nhập hợp đồng đang chạy`.

---

### Task 3: Hợp đồng nhập trong chu kỳ hằng tháng và quyết toán

Q-31, Q-33; 02 mục "Kiểm thử cần có".

**Files:** Modify `repository/ReceivableRepository.java` (T), các nơi gọi `rentCalculatedThrough` nếu cần, `service/SettlementInputAssembler.java`, `service/SettlementCalculator.java` hoặc `SettlementInput.java` (gợi ý hoàn cho quãng đã trả ngoài hệ thống), `service/HandoverService.java` (biên bản bổ sung); Test `controller/ImportedContractBillingApiTest.java`, `SettlementCalculatorTest` (thêm), `HandoverApiTest` (thêm); Docs `leasing-service.md`, `nghiep-vu/02`, `man-hinh/18-checkin.md`.

**Quy tắc:**

- **T của hợp đồng** = ngày lớn hơn giữa `period_to` lớn nhất của dòng `RENT` và `opening_balance.rent_paid_through` (chỉ khi số dư mở đầu `ACTIVE`). Sửa ở **một** chỗ để mọi nơi dùng T (chốt kỳ, tính lại, rút ngắn, gia hạn, quyết toán) cùng thấy. Tính lại vẫn chỉ định giá lại các dòng `RENT` đã lưu và nối thêm từ T (R3, phán quyết R6 của 2c).
- **Gợi ý hoàn ở quyết toán:** các ngày trong (X, T] không có dòng `RENT` nào phủ (tiền thuê đã trả ngoài hệ thống) được tính theo giá của hợp đồng tại đầu tháng tiền thuê chứa ngày đó, chia theo số ngày của tháng tiền thuê, làm tròn một lần mỗi tháng. Các ngày có dòng `RENT` phủ vẫn tính theo giá của dòng (phán quyết R5 của 2d). Không còn ném `IllegalStateException` khi quãng (X, T] không được phủ kín bởi dòng đã lưu **nếu** phần hở nằm trọn trong quãng ≤ `rent_paid_through`.
- **Phí:** kỳ đầu sau khi nhập tính phí từ tháng `feesChargedThrough + 1`; không tính lùi.
- **Điện nước:** kỳ đầu tính từ lần đọc `MOVE_IN` (chỉ số mở đầu) đến lần đọc của kỳ.
- **Biên bản nhận phòng bổ sung (Q-33):** `POST /v1/contracts/{id}/handovers` loại `CHECK_IN` trên hợp đồng `imported` tạo biên bản có `supplementary = true` (cột mới ở `handover`, migration số kế tiếp), `performedOn` là ngày lập thật (không sau hôm nay), `note` bắt buộc (400 `SUPPLEMENTARY_NOTE_REQUIRED`). Biên bản bổ sung **không nhận chỉ số**: `PUT …/readings` trả 409 `HANDOVER_SUPPLEMENTARY_NO_READINGS` (chỉ số mở đầu là mốc tính tiền, sửa qua đường của việc 4). Hạng mục, ảnh, chữ ký, khóa, so sánh khi trả phòng như biên bản thường.

- [ ] **Step 1: Test thất bại:**
  - `p202FirstPeriodBillsOctoberRentSeptemberFeeAndUsageFromOpeningReadings`: nhập P.202 ngày 20/09/2026, mở kỳ 9 (ngày đọc 25/09), nhập điện 4.039 và nước 297, chốt. Mong: tiền thuê 01/10–31/10 = 6.000.000; điện 133 kWh = 282.500; nước 10 m³ = 170.000; phí tháng 9 = 300.000; tổng 6.752.500; không có dòng nào của tháng 8 hay của tiền thuê tháng 9; `receivableCount` của sự kiện kỳ đếm cả hợp đồng nhập.
  - `postpaidImportPaidThroughLastMonthBillsCurrentMonth`; `startDayScheduleImportBillsNextRentMonthOnce`; `firstPeriodBillsRentFromDayAfterPaidThroughForAllFourSchedules` (tham số hóa: không ngày nào ≤ T có dòng `RENT`, không hở ngày nào sau T).
  - `paidFarAheadImportGetsNoRentLineUntilCaughtUp` (trả đến 31/12, kỳ 9 và 10 không có dòng tiền thuê; nếu bản tính rỗng thì không tạo, Q-51).
  - `recalculationOfFirstPeriodKeepsOpeningBaseline`.
  - `importedContractMoveOutBeforePaidThroughShowsRefundHint` (trả đến 31/10, ra 20/10: gợi ý 6.000.000 × 11 ÷ 31 = 2.129.032, không dòng `RENT`); `importedContractFullMoveOutFlowEndsContract` (báo trả → biên bản trả → chốt quyết toán → `DepositSettled` → `ENDED`).
  - `supplementaryCheckInIsMarkedAndNeedsNote`; `supplementaryCheckInRejectsReadings`; `regularContractCheckInIsNotSupplementary`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh, trọn module. Step 5: Tài liệu, commit** `feat(leasing): hợp đồng nhập trong chốt kỳ và quyết toán, biên bản bổ sung`.

---

### Task 4: Sửa số dư mở đầu, hủy hợp đồng nhập, phát lại

Q-32, Q-38, Q-39.

**Files:** Modify `service/ContractImportService.java`, `controller/ContractController.java`, `service/RepublishService.java`, `controller/RepublishController.java` (đếm thêm), `service/MeterService.java` nếu cần; Test `controller/OpeningBalanceApiTest.java`, `RepublishConsistencyTest` (thêm); Docs `leasing-service.md`, `nghiep-vu/02`, `man-hinh/16-contractdetail.md`.

**Interfaces (Produces):**

| Đường | Quyền | Quy tắc |
|---|---|---|
| `PUT /v1/contracts/{id}/opening-balance` `{depositHeldVnd, openingDebtVnd, debtDescription, rentPaidThrough, feesChargedThrough, version}` | ADMIN | `version` là phiên bản của số dư mở đầu. Chỉ khi hợp đồng `imported`, `ACTIVE`, và **chưa có bản tính nào** (kỳ hay quyết toán; có rồi: 409 `OPENING_BALANCE_LOCKED`). Kiểm như lúc nhập. Có đổi: phiên bản số dư +1, một `OpeningBalanceUpserted`; đổi cọc thì `contract.deposit_vnd` đổi theo và phát thêm một `ContractUpserted` chỉ khi hợp đồng thật sự đổi. Không đổi gì: không ghi, không sự kiện |
| `POST /v1/contracts/{id}/import/cancel` `{version}` (phiên bản hợp đồng) | ADMIN | Cùng điều kiện "chưa có bản tính nào"; thêm: không có biên bản đã khóa (409 `IMPORT_HAS_LOCKED_HANDOVER`). Hợp đồng → `CANCELLED`; xóa dòng lịch, lần đọc `MOVE_IN` và ảnh của chúng (tệp trước, lần đọc sau), biên bản nháp, dòng `contract_billing_state`; số dư mở đầu → `CANCELLED`, phiên bản +1. Phát `ContractUpserted` và `OpeningBalanceUpserted` |

- Khóa: hợp đồng → `unit_copy` → khóa cơ sở → bản tính (đọc có khóa để chắc "chưa có bản tính" không đua với chốt kỳ, vốn giữ khóa cơ sở).
- Chỉ số mở đầu sửa bằng đường sẵn có `PUT /v1/contracts/{id}/move-in-readings` (đã chặn khi lần đọc đang được dùng); việc này chỉ thêm test cho hợp đồng nhập.
- Hợp đồng `CANCELLED` do hủy nhập: phòng nhập lại được ngay.
- **Phát lại toàn bộ (Q-38):** `RepublishService` phát thêm `OpeningBalanceUpserted` của mọi số dư mở đầu (cả `CANCELLED`) với phiên bản hiện tại; kết quả trả thêm số đếm `openingBalances`.

- [ ] **Step 1: Test thất bại:** `editBeforeFirstPeriodBumpsBalanceVersionAndPublishes`; `editRentPaidThroughMovesFirstRentLine` (đổi 30/09 → 31/10, chốt kỳ 9 không có dòng tiền thuê tháng 10); `unchangedEditPublishesNothing`; `staleVersionIs409`; `editAfterFirstPeriodReceivableIs409`; `editRacingPeriodCloseIsSerialized` (kết quả: hoặc sửa xong rồi kỳ tính theo số mới, hoặc 409; không bao giờ kỳ tính theo số cũ mà sửa vẫn 200); `staffIs403` (cả hai đường); `cancelRemovesOccupancyAndPublishesCancelled`; `cancelAfterFirstPeriodReceivableIs409`; `cancelWithLockedHandoverIs409`; `unitCanBeImportedAgainAfterCancel`; `editOnNonImportedContractIs409`; `republishIncludesOpeningBalances`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh, trọn module. Step 5: Tài liệu, commit** `feat(leasing): sửa số dư mở đầu, hủy hợp đồng nhập, phát lại số dư mở đầu`.

---

### Task 5: Bộ điền mẫu DOCX (lớp thuần)

Q-49.

**Files:** Create `service/DocxTemplate.java`, `service/VietnameseAmountWords.java`; Test `service/DocxTemplateTest.java`, `service/VietnameseAmountWordsTest.java` (mẫu thử dựng bằng mã trong test: zip có `[Content_Types].xml`, `word/document.xml`, `word/header1.xml`; không đưa tệp nhị phân vào kho).

**Interfaces (Produces):**

- `DocxTemplate.placeholders(byte[] docx) → Set<String>`: tên mọi chỗ điền `{{ten_truong}}` (chữ thường, số, gạch dưới) trong `word/document.xml`, `word/header*.xml`, `word/footer*.xml`.
- `DocxTemplate.fill(byte[] docx, Map<String,String> values) → byte[]`: thay mọi chỗ điền; trường không có trong `values` ném `IllegalArgumentException` nêu tên. Các mục khác của zip chép nguyên.
- `VietnameseAmountWords.of(long vnd) → String`: `6000000` → `Sáu triệu đồng`; `11967742` → `Mười một triệu chín trăm sáu mươi bảy nghìn bảy trăm bốn mươi hai đồng`; `0` → `Không đồng`; đúng các ca "lẻ", "mốt", "lăm", "tư" (`1005000` → `Một triệu không trăm linh năm nghìn đồng`, `21` → `Hai mươi mốt đồng`, `15` → `Mười lăm đồng`).

**Cách làm (phần chữ ký và test không tự quyết định):** xử lý từng đoạn `w:p`. Nối chữ của mọi `w:t` trong đoạn thành một chuỗi, tìm chỗ điền trên chuỗi nối; với mỗi chỗ điền, ghi giá trị vào `w:t` chứa ký tự `{{` đầu tiên của nó và xóa phần còn lại của chỗ điền khỏi các `w:t` kế tiếp. Đoạn chữ không dính chỗ điền giữ nguyên định dạng. Ghi qua DOM để giá trị được thoát XML; đặt `xml:space="preserve"` cho `w:t` đã sửa. Giá trị có xuống dòng thì thay bằng `w:br`.

**An toàn:** từ chối (ném `IllegalArgumentException` có mã lý do) khi: không phải zip hợp lệ hoặc thiếu `word/document.xml`; có `word/vbaProject.bin` (tệp có macro); tổng dung lượng sau giải nén quá 20 MB hoặc quá 2.000 mục (chống bom nén); XML có DOCTYPE (tắt thực thể ngoài, `FEATURE_SECURE_PROCESSING`).

- [ ] **Step 1: Test thất bại:** `fillsSimplePlaceholder`; `placeholderSplitAcrossRunsIsFilled` (`{{ten_` / `khach}}` ở hai `w:r` khác định dạng); `twoPlaceholdersInOneParagraph`; `fillsHeaderFooterAndTableCell`; `valuesAreXmlEscapedAndKeepDiacritics` (`Nguyễn Thị Ánh & con <1>`); `unknownPlaceholderIsReported`; `otherZipEntriesAreByteIdentical`; `multilineValueBecomesLineBreaks`; `rejectsMacroFile`, `rejectsZipBomb`, `rejectsDoctype`, `rejectsNonZip`; `placeholdersListsDistinctNames`; các ca của `VietnameseAmountWordsTest` nêu trên và `900000000000`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu (`leasing-service.md`), commit** `feat(leasing): bộ điền mẫu DOCX và số tiền bằng chữ`.

---

### Task 6: Mẫu hợp đồng của cơ sở và sinh tệp hợp đồng

Q-49, Q-39, Q-53.

**Files:** Create `service/ContractDocumentService.java`, `controller/ContractTemplateController.java` hoặc thêm vào `PropertySettingsController`/`ContractController`, dto; Modify `service/FileService.java` (loại `contract-template`, chủ là cơ sở: thêm vào `FileOwnerType` nếu chưa có), migration nếu ràng buộc loại tệp nằm trong database; Test `controller/ContractDocumentApiTest.java`; Docs `leasing-service.md`, `nghiep-vu/11-cau-hinh-phi-va-lich-nhac.md` (điểm 9), `man-hinh/09-contract.md`, `16-contractdetail.md`, màn Cài đặt.

**Interfaces (Produces):**

| Đường | Quyền | Quy tắc |
|---|---|---|
| `GET /v1/contract-template/fields` | ADMIN, STAFF | Danh sách trường: `name`, `description`, `example` |
| Tải mẫu lên: vé tải của `FileService` với `kind = contract-template`, chủ là cơ sở | ADMIN | Chỉ `.docx`, tối đa 2 MB. Lúc hoàn tất (`complete`): đọc tệp bằng `DocxTemplate.placeholders`; tệp hỏng, có macro, hoặc có trường lạ thì 422 `TEMPLATE_INVALID` nêu lý do và tên trường lạ, tệp không được gắn. Mỗi cơ sở một mẫu hiện hành: mẫu mới thay mẫu cũ (mẫu cũ bị xóa) |
| `GET /v1/properties/{id}/contract-template` | ADMIN, STAFF | Thông tin mẫu hiện hành (tên tệp, ngày, người tải, danh sách trường dùng trong mẫu) hoặc 404 `TEMPLATE_NOT_FOUND` |
| `DELETE` mẫu qua đường xóa tệp sẵn có | ADMIN | |
| `POST /v1/contracts/{id}/document` | ADMIN, STAFF | Hợp đồng ở mọi trạng thái trừ `CANCELLED`. Trả tệp DOCX (`application/vnd.openxmlformats-officedocument.wordprocessingml.document`, `Content-Disposition` tên `hop-dong-<mã phòng>-<yyyyMMdd ngày bắt đầu>.docx`, tên tệp mã hóa UTF-8 đúng chuẩn). Cơ sở chưa có mẫu: 409 `TEMPLATE_NOT_FOUND`. Không lưu tệp sinh ra; ghi một dòng `INFO` có mã hợp đồng và người sinh, không có dữ liệu cá nhân |

**Trường điền sẵn (đề xuất của nhóm xây, theo dữ liệu hệ thống đang giữ; chờ mẫu thật của chủ dự án):**

| Trường | Nội dung |
|---|---|
| `ten_chu_nha`, `ten_co_so`, `dia_chi_co_so`, `ma_phong`, `ten_phong` | từ bản sao của Tài sản |
| `ten_khach`, `so_giay_to`, `ngay_sinh`, `quoc_tich`, `dien_thoai`, `email` | khách thuê; thiếu thì để chuỗi rỗng |
| `so_nguoi_o`, `nguoi_o_cung` | số người ở (kể cả khách đứng tên); danh sách người ở cùng, mỗi người một dòng "Họ tên, số giấy tờ, quan hệ" |
| `ngay_bat_dau`, `ngay_ket_thuc` | `dd/MM/yyyy`; không thời hạn thì `không thời hạn` |
| `tien_thue`, `tien_thue_bang_chu`, `tien_coc`, `tien_coc_bang_chu` | giá thuê tại ngày bắt đầu và cọc: `6.000.000` và bằng chữ |
| `lich_dong_tien` | một câu theo lịch của hợp đồng, ví dụ "Trả trước, hạn đóng ngày 5 hằng tháng" |
| `cac_khoan_phi` | mỗi khoản phí áp cho hợp đồng một dòng: tên và giá hiện hành (đã tính ghi đè); điện nước bậc thang ghi "theo bảng giá bậc thang của cơ sở" |
| `ngay_lap` | hôm nay `dd/MM/yyyy`; `ngay_lap_chu` dạng "ngày 01 tháng 12 năm 2026" |

- [ ] **Step 1: Test thất bại:** `fieldsEndpointListsEveryFieldTheServiceFills` (không trường nào trong bảng thiếu ở bản đồ giá trị, và ngược lại); `uploadTemplateThenGenerateFillsEveryField` (mẫu thử dùng đủ mọi trường; giải nén tệp trả về, đọc `word/document.xml`, không còn `{{`, có `Phạm Quốc Bảo`, `6.000.000`, `Sáu triệu đồng`); `templateWithUnknownFieldIs422AndNotAttached`; `macroTemplateIs422`; `staffCannotUploadOrDeleteTemplate`; `staffCanGenerate`; `newTemplateReplacesOld`; `generateWithoutTemplateIs409`; `generateForCancelledContractIs409`; `generatedFileNameIsUtf8Safe`; `generateForImportedContractWorks`; `logLineHasNoPersonalData`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh, trọn module. Step 5: Tài liệu, commit** `feat(leasing): mẫu hợp đồng của cơ sở và sinh tệp hợp đồng`.

---

### Task 7: `smoke.sh` bước 29 đến 32, tài liệu, đóng kế hoạch 2

**Files:** Modify `infra/smoke.sh`, `README.md`, `docs/dich-vu/ha-tang.md`, `docs/dich-vu/leasing-service.md` (rà toàn tệp), `docs/nghiep-vu/02-…` (điểm còn mở, kiểm thử đã có), `docs/nhat-ky-xay-dung.md` (mục "Kế hoạch 2e, còn treo"), `CLAUDE.md` (trạng thái: 2e xây trên nhánh, chờ rà soát cuối; không ghi là đã gộp).

**Bước thêm vào `smoke.sh`** (dùng phòng mới của lượt chạy, mọi ngày suy từ ngày chạy, thông tin đăng nhập RabbitMQ chỉ qua `env_value`):

- 29. Nhập một hợp đồng đang chạy bằng ADMIN (bắt đầu đầu tháng trước, trả đến cuối tháng này, cọc và nợ khác 0): 201; `staff` nhận 403; hàng đợi tạm có đúng một `leasing.opening-balance.upserted.v1` phiên bản 0 và một `ContractUpserted`.
- 30. Sửa số dư mở đầu (đổi nợ): 200, sự kiện phiên bản 1; sửa lại y hệt: không thêm sự kiện.
- 31. Tải mẫu thử lên (script dựng tệp DOCX tối thiểu bằng công cụ sẵn có trên máy CI; nếu thiếu `zip` thì dùng tệp mẫu thử có sẵn trong `infra/`), sinh hợp đồng, kiểm tệp trả về là zip hợp lệ và `word/document.xml` chứa tên khách có dấu, không còn `{{`.
- 32. Hủy hợp đồng nhập: 200, sự kiện số dư mở đầu trạng thái `CANCELLED` phiên bản 2; nhập lại cùng phòng: 201.

- [ ] **Step 1:** viết các bước, chạy trên cụm dựng mới; làm hỏng có chủ ý từng bước (ba lần) để thấy đỏ đúng bước.
- [ ] **Step 2:** `./mvnw -B clean verify` toàn kho xanh; ghi số test từng module.
- [ ] **Step 3:** rà tài liệu; mục "Kế hoạch 2e, còn treo" gom mọi điểm để lại và câu hỏi cho chủ dự án (trường của mẫu thật, mặc định `feesChargedThrough`, quy tắc gợi ý hoàn cho quãng trả ngoài hệ thống, biên bản bổ sung không nhận chỉ số).
- [ ] **Step 4: Commit** `test(infra): smoke.sh qua nhập hợp đồng và sinh hợp đồng; tài liệu kế hoạch 2e`.

---

## Để lại có chủ ý

- Phía Tài chính của số dư mở đầu (bút toán mở sổ, hóa đơn "nợ mở sổ", ghi đảo): kế hoạch 3.
- Nhập hàng loạt từ tệp; tiến độ nhập của cơ sở (suy ra ở giao diện từ "phòng chưa có hợp đồng", không lưu).
- Nhập hợp đồng đã hết hạn hoặc đã kết thúc (vì thế chưa cần ghi `ended_on` khi nhập).
- Lặp dòng bảng trong mẫu DOCX; chuyển PDF; lưu tệp đã sinh.
- Các điểm của "Kế hoạch 2d, còn treo" không thuộc phạm vi 2e.
