# Kế hoạch 2b: Khách thuê, hợp đồng, kích hoạt và hóa đơn đầu

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** leasing-service giữ được khách thuê, hợp đồng và lịch đóng tiền; kích hoạt hợp đồng giữ chỗ trên lịch phòng mà không thể chồng, tính đúng hóa đơn đầu và phát sự kiện cho các dịch vụ khác; property-service không cho ngừng dùng phòng đang có hợp đồng.

**Architecture:** Phần tính ngày và tiền (lịch đóng tiền, tháng tiền thuê, chia ngày, hóa đơn đầu) là các lớp Java thuần không phụ thuộc Spring, kiểm bằng test đơn vị theo bảng ví dụ của tài liệu quyết định. Dữ liệu nghiệp vụ của leasing-service dùng JPA (`Auditable`, `@Version`) như property-service; bản sao dữ liệu Tài sản giữ nguyên `JdbcTemplate`. Chống chồng lịch và chống thu trùng tiền thuê do PostgreSQL giữ bằng ràng buộc loại trừ trên khoảng ngày. Mỗi thay đổi của hợp đồng ghi `ContractUpserted` vào bảng chờ gửi trong cùng giao dịch; kích hoạt ghi thêm `ReceivableCalculated` loại hóa đơn đầu.

**Tech Stack:** như kế hoạch 2a (Java 25, Spring Boot 4.2.0, `./mvnw`, PostgreSQL 18, Flyway, RabbitMQ 4.4, Testcontainers 2.0.5, JUnit 5, AssertJ, Awaitility), thêm `spring-boot-starter-data-jpa` và `software.amazon.awssdk:s3` trong leasing-service, extension `btree_gist` của PostgreSQL.

**Spec:** `docs/superpowers/specs/2026-11-25-nen-va-cho-thue-dai-han-design.md` (mục 6.5, 6.6, 7.2, 7.2b, 7.3, 8.1, 8.4) và `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md` (Q-01…Q-04, Q-08, Q-11…Q-15, Q-17, Q-20, Q-25, Q-26, Q-34…Q-41, Q-43, Q-44, Q-47, Q-49, Q-50). Tài liệu quyết định thắng bản thiết kế ở chỗ hai bên khác nhau. Mười quyết định trong bảng mục 1 của nó đã được chủ dự án duyệt ngày 2026-11-29. Người làm đọc cả hai, cùng `docs/dich-vu/leasing-service.md`, `libs-common.md`, `libs-events.md`, `property-service.md`.

## Vị trí trong chuỗi kế hoạch

Đây là **2b** trong năm kế hoạch 2a…2e (mục 4 của tài liệu quyết định). Ranh giới với các kế hoạch sau:

- **Kỳ đọc đồng hồ thuộc 2c.** Hóa đơn đầu cần biết "kỳ nào đã chốt lúc kích hoạt" (Q-13), nên 2b tạo sẵn bảng `billing_period` (đủ cột cho 2c) và chỉ **đọc** nó. Chưa có API mở hay chốt kỳ; test chèn dòng trực tiếp. Trên cụm thật ở 2b bảng này rỗng, nên hóa đơn đầu không bao giờ có "tháng sau".
- **Tính lại thuộc 2c** (Q-30), cùng lúc với bên nghe trạng thái hóa đơn của Tài chính. Ở 2b bản tính hóa đơn đầu được tạo đúng một lần lúc kích hoạt (`calcNo = 1`). Thêm giai đoạn giá có ngày áp dụng rơi vào khoảng đã tính thì API trả danh sách bản tính bị ảnh hưởng, không tự tính lại.
- **Cấu hình phí:** 2b lưu, kiểm và trả về (cơ sở và ghi đè của hợp đồng, có ngày hiệu lực). Chưa có phép tính nào dùng nó (hóa đơn đầu không có phí, Q-13); 2c dùng.
- **Biên bản bàn giao, báo trả, quyết toán** thuộc 2d. **Nhập hợp đồng đang chạy, sinh tệp từ mẫu** thuộc 2e. Trạng thái `NOTICE_GIVEN`, `DEPOSIT_PENDING`, `ENDED` có trong enum và sự kiện từ bây giờ nhưng chưa có thao tác nào đưa hợp đồng tới đó.
- "Liên hệ khẩn cấp" trên màn Khách thuê không có trong mục 7.2: không làm, giữ là điểm mở của màn hình.

## Global Constraints

- Mọi ràng buộc của kế hoạch 2a còn nguyên (phiên bản, Jackson 3 `tools.jackson.*`, `spring-boot-starter-rabbitmq`, Testcontainers 2, tiền `long` đồng, `Asia/Ho_Chi_Minh`, `LocalDate`/`Instant`, khóa `UUID`, bốn cột kiểm toán, problem+json có `code`, tiếng Việt có dấu nguyên vẹn, test tích hợp trên PostgreSQL và RabbitMQ thật, viết test trước). Lệnh chạy hẹp: `./mvnw -q -pl <module> -am verify -Dtest=<Lớp>`.
- **Gói chia theo tầng** trong `vn.bmy.leasing` và `vn.bmy.property`: `controller`, `service`, `repository`, `entity`, `dto`, `exception`, `config`, `listener`. Lớp tính toán thuần (`RentCalendar`, `Proration`, `FirstInvoiceCalculator`) là lớp thường trong `service`; kiểu giá trị dùng chung với thực thể (`PaymentSchedule`, các enum) ở `entity`. Test cùng gói với lớp nó kiểm.
- **Quyền theo Q-39.** Chặn mặc định của thư viện đã giới hạn mọi đường cho `ADMIN`, `STAFF`; đường chỉ quản trị ghi `@PreAuthorize("hasRole('ADMIN')")`. Mỗi API chỉ-quản-trị có một test `STAFF` nhận 403.
- **Q-41:** mọi API sửa của leasing-service nhận `version` trong thân; lệch với bản đang lưu thì 409 `CONCURRENT_UPDATE`. Số phiên bản liền nhau; yêu cầu không đổi gì thì không ghi, không phát sự kiện, trả 200.
- **Sự kiện:** `ContractUpserted` phát ở mọi lần hợp đồng đổi (kể cả đổi ở bảng con: giai đoạn giá, người ở cùng, lịch, ghi đè phí), với `aggregateVersion = contract.version` sau khi lưu. Thay đổi chỉ ở bảng con thì ép tăng phiên bản hợp đồng bằng `OPTIMISTIC_FORCE_INCREMENT` **chỉ khi thực thể hợp đồng không bẩn** (bài học kế hoạch 1: bẩn mà ép thì tăng 2). Thân tin qua `jsonb`: test khẳng định trên JSON đã phân tích.
- **Dữ liệu cá nhân (Q-44):** số giấy tờ, ngày sinh, ảnh giấy tờ không vào sự kiện nào, không vào log nào. Không ghi `getMessage()` của ngoại lệ đến từ dữ liệu; dùng `SafeExceptions`. Nhận diện ràng buộc bằng tên ràng buộc.
- **Tính tiền (Q-11):** nhân trước chia sau trên `long`, làm tròn một lần, nửa lên; đếm cả ngày đầu và ngày cuối; làm tròn từng dòng.
- **Tài liệu đi cùng mỗi task, cùng commit:** mục trong `docs/nhat-ky-xay-dung.md`; `docs/dich-vu/leasing-service.md` (API, bảng, sự kiện, cấu hình, mã lỗi), và `libs-events.md`, `libs-common.md`, `property-service.md`, `ha-tang.md` khi đụng tới. Task đổi điều màn hình mô tả thì sửa tệp `docs/man-hinh/` tương ứng (ghi ở từng task).

## Review Focus

1. **Hai người kích hoạt hai hợp đồng nháp chồng ngày trên cùng một phòng cùng lúc.** Mong đợi: đúng một yêu cầu 200, yêu cầu kia 409 `OCCUPANCY_OVERLAP`; không có dòng lịch, bản tính hay sự kiện nào của hợp đồng thua. (Test `concurrentActivationsOnSameUnitOnlyOneWins`, Task 9.)
2. **Hợp đồng bắt đầu ngày 29, 30, 31 với lịch "theo ngày bắt đầu".** Mong đợi: không tháng nào mất, không tháng nào hai hạn; hạn đóng 31/01, 28/02, 31/03, 30/04 (Q-03). (Test `startDay31NeverSkipsOrDoublesAMonth`, Task 3.)
3. **Kích hoạt sau khi kỳ được gán đã chốt.** Mong đợi: hóa đơn đầu thu luôn tháng kế tiếp (ví dụ 14.700.000 của Q-13), để tháng đó không bị bỏ sót vĩnh viễn; kích hoạt trước khi chốt thì không thu. (Test `activationAfterPeriodClosedAddsNextMonth`, Task 8.)
4. **Ảnh giấy tờ: báo "tải xong" cho một tệp chưa hề tải lên, hoặc tệp chờ bị bỏ quên.** Mong đợi: báo xong mà kho không có tệp thì 409 `FILE_NOT_UPLOADED` và bản ghi vẫn "chờ"; bản ghi chờ quá 24 giờ bị xóa cùng tệp. (Test `completeWithoutUploadIsRejected`, `stalePendingFilesAreRemoved`, Task 5.)
5. **Sửa khách thuê khi khách đang có hợp đồng; và dữ liệu cá nhân trong sự kiện.** Mong đợi: mỗi hợp đồng của khách phát một `ContractUpserted` mới mang tên và điện thoại mới, phiên bản tăng đúng 1; thân mọi sự kiện không chứa số giấy tờ hay ngày sinh. (Test `tenantEditRepublishesEveryContract`, `eventsCarryNoIdNumberOrBirthDate`, Task 10.)

---

## Bố cục tệp

```
libs/common/                          mặc định tắt log SqlExceptionHelper (Task 1)
libs/events/src/main/java/vn/bmy/events/leasing/   ContractUpserted, ReceivableCalculated (Task 2)
services/leasing-service/src/main/java/vn/bmy/leasing/
  entity/      Tenant, StoredFile, PropertySettings, PaymentSchedule, FeeItem, FeeRate, Contract, Occupant,
               RentPeriod, ContractFeeOverride, Occupancy, Receivable, ReceivableLine, BillingPeriod + enum
  service/     RentCalendar, Proration, FirstInvoiceCalculator (thuần); TenantService, FileService,
               PropertySettingsService, FeeService, ContractService, ActivationService, ContractEvents,
               OccupancyService, RepublishService
  repository/  một repository Spring Data cho mỗi thực thể gốc
  controller/  TenantController, FileController, PropertySettingsController, FeeController,
               ContractController, OccupancyController, RepublishController
  dto/         …Request, …Response
src/main/resources/db/migration/      V2__tenant_file.sql, V3__settings_fee.sql, V4__contract.sql,
                                      V5__occupancy_receivable.sql
services/property-service/            listener/ContractCopyListener, repository/ContractCopyRepository,
                                      V3__contract_copy.sql; chặn ngừng dùng (Task 13)
infra/docker-compose.yml, infra/postgres/init.sql, infra/smoke.sh, infra/.env.example
```

---

### Task 1: Tắt log dữ liệu dòng của Hibernate ở mọi dịch vụ JPA

Điểm còn mở trong `CLAUDE.md`: `org.hibernate.engine.jdbc.spi.SqlExceptionHelper` ghi thông báo vi phạm ràng buộc của PostgreSQL ("Failing row contains (…)", "Key (…)=(…)") có tên, liên hệ, tài khoản ngân hàng. Phải xong trước khi leasing-service có bảng khách thuê.

**Files:**
- Create: `libs/common/src/main/java/vn/bmy/common/logging/QuietSqlLoggingPostProcessor.java` (`EnvironmentPostProcessor`), đăng ký trong `libs/common/src/main/resources/META-INF/spring.factories`
- Test: `libs/common/src/test/java/vn/bmy/common/logging/QuietSqlLoggingPostProcessorTest.java`; `services/property-service/src/test/java/vn/bmy/property/controller/ConstraintLogRedactionTest.java`; thêm vào `libs/common/.../logging/SafeExceptionsTest.java`
- Docs: `docs/dich-vu/libs-common.md` (mục mới "Log không chứa dữ liệu dòng"), `docs/dich-vu/property-service.md`, `CLAUDE.md` (bỏ điểm còn mở), nhật ký.

**Interfaces:**
- Produces: mọi ứng dụng có `bmy-common` nhận mặc định `logging.level.org.hibernate.engine.jdbc.spi.SqlExceptionHelper=OFF` (nguồn thuộc tính ưu tiên thấp nhất, tên `bmyLoggingDefaults`); dịch vụ đặt giá trị khác trong `application.yml` thì giá trị của dịch vụ thắng.

- [ ] **Step 1: Viết test thất bại**

```java
// ConstraintLogRedactionTest extends IntegrationTestBase, @AutoConfigureMockMvc, @ExtendWith(OutputCaptureExtension.class)
@Test void uniqueViolationLogsNoRowData(CapturedOutput output) throws Exception {
    // tạo chủ nhà, cơ sở, phòng mã "P.LOG-7f3a"; tạo lại cùng mã trong cùng cơ sở → 409 UNIT_CODE_DUPLICATE
    assertThat(output.getAll()).doesNotContain("P.LOG-7f3a").doesNotContain("Key (").doesNotContain("Failing row");
}
@Test void notNullViolationThroughJpaLogsNoRowData(CapturedOutput output) {
    // chèn thẳng qua EntityManager một Owner có name = null nhưng contact = "MARK-51c9" (bỏ qua bước kiểm đầu vào),
    // flush → ngoại lệ; log không chứa "MARK-51c9"
}
```

```java
// QuietSqlLoggingPostProcessorTest (không container)
@Test void defaultIsOff()            // môi trường trống → thuộc tính = "OFF"
@Test void serviceValueWins()        // môi trường đã có giá trị "WARN" ở nguồn khác → vẫn "WARN"
// SafeExceptionsTest: thêm
@Test void describeIncludesConstraintNameButNotMessage()
// PSQLException dựng từ ServerErrorMessage có constraint "unit_code_uq" và detail "Key (code)=(SECRET)":
// chuỗi describe chứa "unit_code_uq", không chứa "SECRET"
```

- [ ] **Step 2: Chạy, thấy đỏ.** `./mvnw -q -pl services/property-service -am verify -Dtest=ConstraintLogRedactionTest` → FAIL (log có mã phòng).
- [ ] **Step 3: Viết `QuietSqlLoggingPostProcessor`** (thêm `MapPropertySource` bằng `addLast`). Không sửa `application.yml` của dịch vụ nào.
- [ ] **Step 4: Chạy lại ba lớp test, xanh.** Rồi `./mvnw -q -pl libs/common,services/property-service -am verify`.
- [ ] **Step 5: Tài liệu và commit** `fix(common): tắt log dữ liệu dòng của Hibernate ở mọi dịch vụ JPA`.

---

### Task 2: Sự kiện của Cho thuê trong `libs/events`

**Files:**
- Create: `libs/events/src/main/java/vn/bmy/events/leasing/ContractUpserted.java`, `ReceivableCalculated.java`
- Modify: `libs/events/src/main/java/vn/bmy/events/RoutingKeys.java`
- Test: `libs/events/src/test/java/vn/bmy/events/leasing/LeasingEventsJsonTest.java`
- Docs: `docs/dich-vu/libs-events.md`, nhật ký.

**Interfaces (Produces, đúng Q-34):**

```java
public record ContractUpserted(UUID contractId, UUID unitId, UUID propertyId, UUID ownerId, String status,
        LocalDate startDate, LocalDate endDate, LocalDate moveOutDate, Tenant tenant, int occupantCount,
        Residence residence) {
    public record Tenant(UUID tenantId, String fullName, String phone, String email) {}
    public record Residence(String status, LocalDate registeredOn) {}   // status: NOT_REGISTERED | REGISTERED
}
// status: DRAFT | ACTIVE | NOTICE_GIVEN | DEPOSIT_PENDING | ENDED | CANCELLED

public record ReceivableCalculated(UUID receivableId, UUID contractId, UUID unitId, UUID propertyId, UUID ownerId,
        String kind, UUID periodId, String periodMonth, int calcNo, LocalDate issueDate, LocalDate dueDate,
        boolean issueImmediately, boolean voided, String tenantName, String unitName, String reason,
        List<Line> lines) {
    public record Line(String type, String description, long quantity, long unitPriceVnd, long amountVnd,
            LocalDate periodFrom, LocalDate periodTo, UUID meterId, Long readingFrom, Long readingTo) {}
}
// kind: FIRST | PERIOD | SETTLEMENT; periodMonth dạng "2026-11", null với FIRST và SETTLEMENT
// type: RENT, DEPOSIT, DEPOSIT_TOPUP, ELECTRICITY, WATER, FIXED_FEE, PER_HEAD_FEE, ONE_OFF, DAMAGE, REFUND, PENALTY, ADJUSTMENT

RoutingKeys.CONTRACT_UPSERTED     = "leasing.contract.upserted.v1"
RoutingKeys.RECEIVABLE_CALCULATED = "leasing.receivable.calculated.v1"
```

- [ ] **Step 1: Test thất bại** `LeasingEventsJsonTest`: mỗi bản ghi đi một vòng qua `EventJson.mapper()` trong `EventEnvelope` và bằng bản gốc; `LocalDate` ra chuỗi `"2026-12-10"`; `endDate = null` giữ `null`; diễn giải `"Tiền thuê 10/12–31/12"` nguyên dấu; JSON của `ContractUpserted` có đúng tập khóa cấp một `contractId, unitId, propertyId, ownerId, status, startDate, endDate, moveOutDate, tenant, occupantCount, residence` (không hơn: chặn việc thêm trường cá nhân về sau).
- [ ] **Step 2: Chạy, đỏ** (lớp chưa có). **Step 3: Viết hai bản ghi và hai hằng số.** **Step 4: Xanh.** **Step 5: Tài liệu, commit** `feat(events): sự kiện hợp đồng và khoản phải thu của Cho thuê`.

---

### Task 3: Lịch đóng tiền và phép chia ngày (Java thuần)

Lõi của Q-01…Q-04 và Q-11. Không Spring, không database.

**Files:**
- Create: `services/leasing-service/src/main/java/vn/bmy/leasing/entity/PaymentSchedule.java`, `ScheduleKind.java`, `RentTiming.java`; `service/RentCalendar.java`, `service/Proration.java`
- Test: `services/leasing-service/src/test/java/vn/bmy/leasing/service/RentCalendarTest.java`, `ProrationTest.java`, `entity/PaymentScheduleTest.java`

**Interfaces (Produces):**

```java
public enum ScheduleKind { FIXED_DAY, START_DAY }      // Q-01: kiểu lịch gộp "kiểu ngày đóng" và "tháng tiền thuê"
public enum RentTiming { PREPAID, POSTPAID }

/** dueDay: 1–28, hoặc 0 = ngày cuối tháng; chỉ dùng với FIXED_DAY (START_DAY thì bỏ qua, lưu null). issueDay: 1–28. */
public record PaymentSchedule(ScheduleKind kind, Integer dueDay, RentTiming timing, int issueDay) {
    public static final PaymentSchedule DEFAULT = new PaymentSchedule(FIXED_DAY, 5, PREPAID, 26);
    // hàm dựng kiểm: FIXED_DAY đòi dueDay 0–28; START_DAY đòi dueDay == null; issueDay 1–28; sai → IllegalArgumentException
    public static int suggestedIssueDay(LocalDate startDate);   // Q-02: ngày bắt đầu − 9, nhỏ hơn 1 thì cộng 28; ngày 29–31 tính như 28
}

public record RentMonth(int index, LocalDate from, LocalDate to) { public int days(); }

public final class RentCalendar {
    public RentCalendar(PaymentSchedule schedule, LocalDate contractStart);
    /** Tháng tiền thuê chứa ngày d. FIXED_DAY: tháng dương lịch. START_DAY: start.plusMonths(k) … start.plusMonths(k+1) − 1 (Q-03). */
    public RentMonth monthContaining(LocalDate d);
    public RentMonth next(RentMonth m);
    /** Q-04 bước 1. PREPAID: hạn đầu tiên không trước m.from. POSTPAID: hạn đầu tiên sau m.to. */
    public LocalDate dueDateFor(RentMonth m);
    /** Q-02: ngày gần nhất mang số issueDay, không sau hạn. */
    public LocalDate issueDateFor(LocalDate dueDate);
    /** Q-04 bước 3: tháng của kỳ có ngày đọc gần nhất không sau ngày phát hành. */
    public static YearMonth periodMonthFor(LocalDate issueDate, int readingDay);
}

public final class Proration {
    /** Q-11: monthlyVnd × days ÷ daysInMonth, nửa lên. days == daysInMonth trả đúng monthlyVnd. */
    public static long prorate(long monthlyVnd, int days, int daysInMonth);
    public static int daysInclusive(LocalDate from, LocalDate to);
}
```

Với `START_DAY`, hạn đóng trả trước của tháng `m` là `m.from`; trả sau là `next(m).from`. Với `FIXED_DAY` và `dueDay = 0`, hạn là ngày cuối tháng.

- [ ] **Step 1: Viết test thất bại** (số lấy nguyên từ tài liệu quyết định)

```java
// ProrationTest
@Test void examplesFromDecisions() {
    assertThat(prorate(7_000_000, 22, 31)).isEqualTo(4_967_742);   // P.401
    assertThat(prorate(6_500_000, 15, 30)).isEqualTo(3_250_000);   // P.304
    assertThat(prorate(6_000_000, 14, 28)).isEqualTo(3_000_000);   // tháng 2/2027
    assertThat(prorate(6_000_000, 10, 31)).isEqualTo(1_935_484);   // Q-23
    assertThat(prorate(6_000_000, 21, 31)).isEqualTo(4_064_516);   // Q-24
    assertThat(prorate(300_000, 10, 31)).isEqualTo(96_774);        // Q-29
    assertThat(prorate(7_000_000, 31, 31)).isEqualTo(7_000_000);
}
@Test void halfRoundsUp()            { assertThat(prorate(1, 1, 2)).isEqualTo(1); assertThat(prorate(1, 1, 3)).isZero(); }
@Test void doesNotOverflowForLargeRent() { assertThat(prorate(900_000_000_000L, 30, 31)).isEqualTo(870_967_741_935L); }
@Test void rejectsDaysOutOfRange()   // days < 1 hoặc > daysInMonth → IllegalArgumentException

// RentCalendarTest
@Test void defaultScheduleDecemberBelongsToPeriod11() {
    var cal = new RentCalendar(PaymentSchedule.DEFAULT, LocalDate.of(2026, 11, 16));
    var dec = cal.monthContaining(LocalDate.of(2026, 12, 1));
    assertThat(cal.dueDateFor(dec)).isEqualTo("2026-12-05");
    assertThat(cal.issueDateFor(cal.dueDateFor(dec))).isEqualTo("2026-11-26");
    assertThat(periodMonthFor(LocalDate.of(2026, 11, 26), 25)).isEqualTo(YearMonth.of(2026, 11));
}
@Test void fixedDayPostpaidNovemberDueFifthDecember()      // tháng 11 → hạn 05/12 → phát hành 26/11 → kỳ 2026-11
@Test void startDay16PrepaidIssueDay7()                    // 16/12–15/01 → hạn 16/12 → phát hành 07/12 → kỳ 2026-11
@Test void issueDateForDue5March2027Is26February()         // Q-02
@Test void startDay31NeverSkipsOrDoublesAMonth() {         // Q-03
    var cal = new RentCalendar(new PaymentSchedule(START_DAY, null, PREPAID, 22), LocalDate.of(2027, 1, 31));
    // năm tháng liên tiếp: 31/01–27/02, 28/02–30/03, 31/03–29/04, 30/04–30/05, 31/05–29/06
    // hạn đóng: 31/01, 28/02, 31/03, 30/04, 31/05; m(k+1).from == m(k).to + 1 với mọi k trong 0..23
}
@Test void endOfMonthDueDay()                              // dueDay 0: hạn tháng 2/2027 là 28/02, tháng 3 là 31/03
@Test void everyDayBelongsToExactlyOneRentMonth()          // quét 800 ngày liên tiếp, cả hai kiểu lịch, bắt đầu 29, 30, 31
@Test void periodMonthWhenIssueDayBeforeReadingDay()       // phát hành 07/12, đọc ngày 25 → 2026-11; phát hành 25/11 → 2026-11; 24/11 → 2026-10

// PaymentScheduleTest
@Test void suggestedIssueDay()                             // bắt đầu 16 → 7; bắt đầu 5 → 24; bắt đầu 31 → 19
@Test void rejectsInvalidCombinations()                    // START_DAY kèm dueDay; FIXED_DAY thiếu dueDay; issueDay 29; dueDay 29
```

- [ ] **Step 2: Chạy, đỏ.** `./mvnw -q -pl services/leasing-service -am verify -Dtest='RentCalendarTest,ProrationTest,PaymentScheduleTest'`
- [ ] **Step 3: Viết các lớp.** `prorate` dùng `Math.multiplyExact` và công thức `(monthly × days × 2 + dim) ÷ (2 × dim)`; nếu tràn `long` thì chuyển sang `BigInteger` (test `doesNotOverflowForLargeRent` quyết định).
- [ ] **Step 4: Xanh.** **Step 5: Nhật ký, `leasing-service.md` (mục "Lịch đóng tiền": bảng bốn tổ hợp, ba bước ánh xạ kèm ví dụ), commit** `feat(leasing): lịch đóng tiền, tháng tiền thuê và phép chia ngày`.

---

### Task 4: JPA trong leasing-service và khách thuê

**Files:**
- Modify: `services/leasing-service/pom.xml` (thêm `spring-boot-starter-data-jpa`; driver PostgreSQL sang phạm vi `compile` để đọc tên ràng buộc), `application.yml` (`spring.jpa.hibernate.ddl-auto: validate`, `open-in-view: false`, như property-service)
- Create: `db/migration/V2__tenant_file.sql`; `entity/Tenant.java`; `repository/TenantRepository.java`; `service/TenantService.java`; `controller/TenantController.java`; `dto/TenantRequest.java`, `TenantResponse.java`, `TenantSummaryResponse.java`
- Test: `controller/TenantApiTest.java`
- Docs: `leasing-service.md`, nhật ký; `docs/man-hinh/23-tenants.md` (ghi rõ trường nào đã có API).

**Bảng `tenant`:** `id uuid pk`, `full_name text not null`, `phone text`, `email text`, `id_number text`, `date_of_birth date`, `nationality text`, `search_text text not null` (tên bỏ dấu, chữ thường, kèm điện thoại; mã Java tính bằng `Normalizer` NFD rồi bỏ dấu, `đ` → `d`), `version bigint not null`, bốn cột kiểm toán. Chỉ mục `tenant_search_idx` trên `search_text text_pattern_ops`. (`V2` cũng tạo bảng `stored_file` của Task 5; xem đó.)

**Interfaces (Produces):**

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `POST /v1/tenants` | ADMIN, STAFF | `TenantRequest{fullName*, phone, email, idNumber, dateOfBirth, nationality}` → 201 `TenantResponse` |
| `GET /v1/tenants?q=&page=&size=` | ADMIN, STAFF | trang `TenantSummaryResponse{id, fullName, phone, idPhotoCount}`; `q` tìm trong `search_text` (không dấu, không phân biệt hoa thường); `size` 1–100, mặc định 20 |
| `GET /v1/tenants/{id}` | ADMIN, STAFF | `TenantResponse{id, fullName, phone, email, idNumber, dateOfBirth, nationality, idPhotos:[{fileId, sizeBytes, contentType}], version}` |
| `PUT /v1/tenants/{id}` | ADMIN, STAFF | `TenantRequest` + `version*` → 200; lệch `version` → 409 `CONCURRENT_UPDATE` |

Kiểm đầu vào: `fullName` 1–200 ký tự sau khi cắt khoảng trắng; `phone` khớp `^\+?[0-9]{8,15}$` sau khi bỏ khoảng trắng, dấu chấm, gạch; `email` đúng dạng; `dateOfBirth` trong quá khứ. Mã lỗi: `TENANT_NOT_FOUND` (404). `TenantService.update` ở Task 10 mới phát lại sự kiện hợp đồng; Task 4 chưa.

- [ ] **Step 1: Test thất bại** `TenantApiTest` (MockMvc, `TestJwt`): `createReturns201AndKeepsVietnamese` ("Nguyễn Thị Ánh Tuyết" đọc lại nguyên vẹn, `created_by` = `test-user`); `searchIgnoresDiacriticsAndCase` (`q=nguyen thi anh` và `q=ÁNH` đều thấy; `q=0903` thấy theo điện thoại); `updateWithStaleVersionIs409`; `updateWithoutChangesKeepsVersion`; `invalidPhoneIs400WithFieldError`; `unknownIdIs404TenantNotFound`; `tenantRoleIs403`; `noTokenIs401`; `createdTenantIsNotInAnyLogLine` (số giấy tờ `MARK-ID-77` và ngày sinh không có trong `CapturedOutput`, kể cả khi yêu cầu sai làm 400).
- [ ] **Step 2: Chạy, đỏ.** **Step 3: Viết migration, thực thể (`extends Auditable`, `@Version`), service, controller.** **Step 4: Xanh; `./mvnw -q -pl services/leasing-service -am verify` (các test bản sao của 2a vẫn xanh với JPA trên classpath).** **Step 5: Tài liệu, commit** `feat(leasing): khách thuê`.

---

### Task 5: Tệp: tải lên qua đường ký, báo xong, tải xuống, dọn tệp chờ

Q-43, Q-44. Dùng `FileStorage` của `libs/common`; không tự gọi S3.

**Files:**
- Modify: `services/leasing-service/pom.xml` (thêm `software.amazon.awssdk:s3`, loại `netty-nio-client`, như `libs-common.md`; test: `testcontainers` MinIO như `S3FileStorageIntegrationTest`), `application.yml` (khối `bmy.files` đúng mẫu ở `libs-common.md`, thêm loại `contract-file`), `infra/docker-compose.yml` (biến `BMY_FILES_*` cho `leasing-service`, phụ thuộc `minio`), `infra/.env.example`
- Create: `entity/StoredFile.java`, `FileStatus.java`, `FileOwnerType.java`; `repository/StoredFileRepository.java`; `service/FileService.java`, `service/PendingFileCleanup.java`; `controller/FileController.java`; `dto/UploadRequest.java`, `UploadTicketResponse.java`, `DownloadUrlResponse.java`
- Test: `controller/FileApiTest.java` (MinIO thật), lớp cha `LeasingFilesTestBase` (container MinIO tĩnh + `@DynamicPropertySource`, tạo bucket một lần)
- Docs: `leasing-service.md` (mục "Tệp"), `ha-tang.md`, nhật ký.

**Bảng `stored_file`:** `id uuid pk`, `object_key text not null unique`, `kind text not null` (`id-photo` | `contract-file`), `owner_type text not null` (`TENANT` | `CONTRACT`), `owner_id uuid not null`, `label text` (cho tệp hợp đồng: `SIGNED_CONTRACT` | `APPENDIX` | `OTHER`), `content_type text not null`, `size_bytes bigint not null`, `status text not null` (`PENDING` | `ATTACHED`), `attached_at timestamptz`, bốn cột kiểm toán. Chỉ mục `(owner_type, owner_id)` và `(status, created_at)`.

**Interfaces (Produces):**

```java
public class FileService {
    /** Kiểm chủ thể tồn tại, UploadPolicy.check, newKey, lưu bản ghi PENDING, ký. */
    UploadTicketResponse requestUpload(FileOwnerType ownerType, UUID ownerId, String kind, String label,
                                       String contentType, long sizeBytes);
    /** stat; không có tệp → 409 FILE_NOT_UPLOADED; khác kích thước hay kiểu → xóa tệp, giữ PENDING, 409 FILE_MISMATCH; khớp → ATTACHED. Gọi lần hai khi đã ATTACHED: 200, không đổi gì. */
    StoredFile complete(UUID fileId);
    URI downloadUrl(UUID fileId);          // chỉ ATTACHED; PENDING → 409 FILE_NOT_READY
    void delete(UUID fileId);              // xóa bản ghi rồi xóa tệp trên kho
    List<StoredFile> attachedOf(FileOwnerType ownerType, UUID ownerId);
}
```

| Đường | Quyền | Ghi chú |
|---|---|---|
| `POST /v1/tenants/{id}/id-photos` | ADMIN, STAFF | thân `{contentType, sizeBytes}` → 201 `{fileId, url, headers, expiresAt}`; tối đa 6 ảnh `ATTACHED` + `PENDING` mỗi khách, quá thì 409 `FILE_LIMIT_REACHED` |
| `POST /v1/files/{fileId}/complete` | ADMIN, STAFF | 200 `{fileId, sizeBytes, contentType}` |
| `GET /v1/files/{fileId}/download-url` | ADMIN, STAFF | 200 `{url, expiresAt}`; đường này không được ghi vào log |
| `DELETE /v1/files/{fileId}` | ADMIN, STAFF | 204 |

`PendingFileCleanup`: `@Scheduled(cron = "${bmy.leasing.pending-file-cleanup-cron:0 15 4 * * *}", zone = "Asia/Ho_Chi_Minh")`, xóa bản ghi `PENDING` có `created_at` quá 24 giờ cùng tệp trên kho (xóa tệp trước, lỗi kho thì giữ bản ghi cho lượt sau, ghi `WARN` bằng `SafeExceptions`). Có phương thức `int runOnce(Instant now)` để test gọi. Mã lỗi mới: `FILE_NOT_FOUND` (404), `FILE_NOT_UPLOADED`, `FILE_MISMATCH`, `FILE_NOT_READY`, `FILE_LIMIT_REACHED` (409).

- [ ] **Step 1: Test thất bại** `FileApiTest`: `uploadCompleteAndDownloadRoundTrip` (xin đường, `PUT` bằng `HttpClient` với `headers` trả về, báo xong, lấy đường tải xuống, tải về đúng byte; `GET /v1/tenants/{id}` có 1 ảnh); `completeWithoutUploadIsRejected` (409 `FILE_NOT_UPLOADED`, bản ghi vẫn `PENDING`); `htmlContentTypeIsRejectedBeforeAnyRecord` (400 `FILE_TYPE_NOT_ALLOWED`, bảng không thêm dòng); `elevenMegabytePhotoIs400FileTooLarge`; `seventhPhotoIs409`; `downloadOfPendingFileIs409`; `deleteRemovesRecordAndObject` (`FileStorage.stat` rỗng); `stalePendingFilesAreRemoved` (bản ghi `PENDING` có `created_at` lùi 25 giờ và có tệp trên kho → `runOnce` trả 1, mất cả hai; bản ghi 23 giờ còn nguyên; bản ghi `ATTACHED` cũ còn nguyên); `objectKeyHasNoPersonalData` (khóa khớp `^leasing/id-photo/[0-9a-f-]{36}$`); `downloadUrlNeverLogged`; `unknownTenantIs404`.
- [ ] **Step 2: Chạy, đỏ.** **Step 3: Viết.** **Step 4: Xanh; dựng lại Compose và kiểm `leasing-service` khỏe:** `docker compose -f infra/docker-compose.yml up -d --build --wait leasing-service`. **Step 5: Tài liệu, commit** `feat(leasing): tải ảnh giấy tờ qua đường ký, dọn tệp chờ`.

---

### Task 6: Cài đặt cơ sở và cấu hình phí

7.2b, 7.3, Q-01, Q-02, Q-10 (ngày đọc 1–28), Q-15, Q-17. Chỉ quản trị sửa (Q-39).

**Files:**
- Create: `db/migration/V3__settings_fee.sql`; `entity/PropertySettings.java`, `FeeItem.java`, `FeeRate.java`, `FeeKind.java`, `MeterType.java`; repository tương ứng; `service/PropertySettingsService.java`, `FeeService.java`; `controller/PropertySettingsController.java`, `FeeController.java`; dto
- Test: `controller/PropertySettingsApiTest.java`, `FeeApiTest.java`
- Docs: `leasing-service.md`, nhật ký; `docs/man-hinh/11-settings.md` (lịch lưu "ngày phát hành", bốn tổ hợp).

**Bảng:**
- `property_settings`: `property_id uuid pk` (không khóa ngoại sang bản sao), `reading_day int not null check (1..28)`, `schedule_kind text not null`, `due_day int` (0–28, null khi `START_DAY`), `rent_timing text not null`, `issue_day int not null check (1..28)`, `version`, kiểm toán. Ràng buộc `property_settings_schedule_ck` giữ đúng tổ hợp của `PaymentSchedule`.
- `fee_item`: `id`, `property_id`, `name text not null`, `kind text not null` (`METERED_TIERED` | `METERED_FLAT` | `PER_HEAD` | `FIXED`), `meter_type text` (`ELECTRICITY` | `WATER`, bắt buộc với hai kiểu theo đồng hồ, null với kiểu khác), `default_quantity int not null default 1` (chỉ có nghĩa với `FIXED`, Q-15), `ended_on date` (Q-17: "ngừng áp dụng từ ngày"), `version`, kiểm toán. Duy nhất `(property_id, lower(name))` trong các khoản chưa ngừng: `fee_item_name_uq`.
- `fee_rate`: `id`, `fee_item_id uuid` (null khi là giá ghi đè của hợp đồng, Task 7), `contract_fee_override_id uuid` (null ở task này), `effective_from date not null`, `unit_price_vnd bigint` (kiểu một giá, đầu người, cố định), `tiers jsonb` (bậc thang: `[{"upTo":100,"priceVnd":2000},{"upTo":200,"priceVnd":2500},{"upTo":null,"priceVnd":3000}]`), kiểm toán. Duy nhất `(fee_item_id, effective_from)`.

**Interfaces (Produces):**

```java
public class PropertySettingsService {
    /** Chưa có dòng thì trả mặc định (đọc ngày 25, PaymentSchedule.DEFAULT), không ghi. */
    PropertySettings get(UUID propertyId);
    PropertySettings put(UUID propertyId, PropertySettingsRequest request);   // ADMIN; cơ sở phải có trong property_copy
}
public class FeeService {
    List<FeeItem> list(UUID propertyId, boolean includeEnded);
    /** Đơn giá của khoản phí có hiệu lực tại ngày d (effective_from lớn nhất không sau d); rỗng nếu chưa có. */
    Optional<FeeRate> rateAt(UUID feeItemId, LocalDate d);
}
```

| Đường | Quyền |
|---|---|
| `GET /v1/properties/{id}/settings` → `{propertyId, readingDay, schedule:{kind, dueDay, timing, issueDay}, isDefault, version}` | ADMIN, STAFF |
| `PUT /v1/properties/{id}/settings` | ADMIN |
| `GET /v1/properties/{id}/fees?includeEnded=` → mỗi khoản kèm `currentRate` (tại hôm nay, giờ Việt Nam) và `rates` | ADMIN, STAFF |
| `POST /v1/properties/{id}/fees` `{name, kind, meterType, defaultQuantity, rate:{effectiveFrom, unitPriceVnd \| tiers}}` | ADMIN |
| `PUT /v1/fees/{id}` `{name, defaultQuantity, version}` (không đổi `kind`) | ADMIN |
| `POST /v1/fees/{id}/rates` `{effectiveFrom, unitPriceVnd \| tiers}` | ADMIN |
| `POST /v1/fees/{id}/end` `{endedOn, version}` | ADMIN |

Kiểm: bậc thang có ít nhất một bậc, `upTo` tăng dần, đúng bậc cuối có `upTo = null`, giá mỗi bậc > 0; kiểu không bậc đòi `unitPriceVnd` ≥ 0 và không có `tiers`. Mã lỗi: `PROPERTY_NOT_FOUND` (đã có), `FEE_NOT_FOUND` (404), `FEE_NAME_DUPLICATE`, `FEE_RATE_DATE_DUPLICATE`, `FEE_ENDED` (409, sửa khoản đã ngừng), `SCHEDULE_INVALID` (400, tổ hợp lịch sai; `detail` nêu tổ hợp được phép).

- [ ] **Step 1: Test thất bại.** `PropertySettingsApiTest`: `unknownSettingsReturnDefaultsWithoutWriting` (`isDefault: true`, ngày đọc 25, hạn 5, trả trước, phát hành 26; bảng vẫn rỗng); `adminPutsAndReadsBack`; `staffPutIs403`; `startDayWithDueDayIs400ScheduleInvalid`; `readingDay29Is400`; `putForUnknownPropertyIs404`; `staleVersionIs409`. `FeeApiTest`: `createTieredElectricityFromSampleData` (bậc 2.000/2.500/3.000 của `du-lieu-mau.md`, đọc lại đúng thứ tự); `rateAtPicksLatestNotAfterDate` (giá hiệu lực 01/01 và 15/11: ngày 14/11 lấy giá cũ, 15/11 và 25/11 lấy giá mới, Q-17); `rateBeforeFirstEffectiveDateIsEmpty`; `tiersMustEndWithOpenTier` (400); `duplicateNameIs409ButAllowedAfterEnding`; `endedFeeIsHiddenUnlessIncluded`; `fixedFeeKeepsDefaultQuantity` (gửi xe 0, phí dịch vụ 1); `staffCannotCreateEditOrEnd` (ba lệnh, 403).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): cài đặt cơ sở và cấu hình phí có ngày hiệu lực`.

---

### Task 7: Hợp đồng nháp

7.2, 7.2b. Nháp chưa giữ chỗ, chưa có bản tính, nhưng **có** phát `ContractUpserted` (Q-34: "tạo nháp, mọi lần sửa").

**Files:**
- Create: `db/migration/V4__contract.sql`; `entity/Contract.java`, `ContractStatus.java`, `Occupant.java`, `RentPeriod.java`, `ContractFeeOverride.java`, `FeeOverrideMode.java`, `ResidenceStatus.java`; repository; `service/ContractService.java`, `service/ContractEvents.java`; `controller/ContractController.java`; dto (`ContractDraftRequest`, `ContractResponse`, `ContractSummaryResponse`, `FeeOverrideRequest`, `ScheduleRequest`…)
- Test: `controller/ContractDraftApiTest.java`, `service/ContractEventsTest.java`
- Docs: `leasing-service.md`, nhật ký; `docs/man-hinh/09-contract.md`, `15-contracts.md`.

**Bảng (`V4`):**
- `contract`: `id`, `unit_id`, `property_id`, `owner_id` (chép từ `unit_copy` lúc tạo, cập nhật lại lúc kích hoạt), `tenant_id uuid not null references tenant`, `status text not null`, `start_date date not null`, `end_date date` (null = không thời hạn), `move_out_date date`, `deposit_vnd bigint not null check (>= 0)`, bốn cột lịch (`schedule_kind`, `due_day`, `rent_timing`, `issue_day`, cùng ràng buộc tổ hợp), `schedule_customized boolean not null`, `fees_customized boolean not null`, `residence_status text not null default 'NOT_REGISTERED'`, `residence_registered_on date`, `activated_at timestamptz`, `version`, kiểm toán. `check (end_date is null or end_date >= start_date)`. Chỉ mục `(unit_id)`, `(tenant_id)`, `(property_id, status)`.
- `contract_occupant`: `id`, `contract_id references contract on delete cascade`, `full_name text not null`, `id_number text`, `relation text`, `position int`.
- `rent_period`: `id`, `contract_id`, `effective_from date not null`, `rent_vnd bigint not null check (> 0)`, kiểm toán; duy nhất `(contract_id, effective_from)` tên `rent_period_date_uq`.
- `contract_fee_override`: `id`, `contract_id`, `fee_item_id references fee_item`, `mode text not null` (`OVERRIDE` | `EXCLUDED`), `quantity int` (ghi đè số lượng của khoản `FIXED`); duy nhất `(contract_id, fee_item_id)`. Giá ghi đè nằm ở `fee_rate.contract_fee_override_id`, có `effective_from` (Q-17).

**Interfaces (Produces):**

```java
public class ContractEvents {     // nơi duy nhất dựng và ghi ContractUpserted
    /** Gọi trong giao dịch, sau khi flush để contract.getVersion() là số mới. occupantCount = 1 + số người ở cùng. */
    void publish(Contract contract);
}
public class ContractService {
    Contract createDraft(ContractDraftRequest r);
    Contract updateDraft(UUID id, ContractDraftRequest r);     // chỉ DRAFT; khác → 409 CONTRACT_NOT_DRAFT
    Contract cancelDraft(UUID id, long version);               // DRAFT → CANCELLED
    Contract get(UUID id);
    Page<ContractSummaryResponse> list(UUID propertyId, ContractStatus status, String q, Pageable p);
    /** Giá thuê có hiệu lực tại ngày d. */
    long rentAt(Contract c, LocalDate d);
}
```

| Đường | Quyền |
|---|---|
| `POST /v1/contracts` `{unitId*, tenantId*, startDate*, endDate, rentVnd*, depositVnd, occupants[], schedule, feeOverrides[]}` → 201 | ADMIN, STAFF |
| `PUT /v1/contracts/{id}` (cùng thân + `version`) | ADMIN, STAFF (chỉ nháp) |
| `POST /v1/contracts/{id}/cancel` `{version}` | ADMIN, STAFF |
| `GET /v1/contracts/{id}` → hợp đồng đủ: khách (tên, điện thoại), phòng (mã, tên từ bản sao), `rentPeriods`, `occupants`, `schedule` + `scheduleCustomized`, phí áp dụng (khoản của cơ sở đã trộn ghi đè, đánh dấu `overridden`/`excluded`), `residence`, `version` | ADMIN, STAFF |
| `GET /v1/contracts?propertyId=&status=&q=&page=&size=` | ADMIN, STAFF |

Quy tắc: `depositVnd` bỏ trống thì = `rentVnd` (7.2). `schedule` bỏ trống thì chép `PropertySettingsService.get(propertyId).schedule`, `scheduleCustomized = false`; có gửi mà khác bộ mặc định thì `true`. Với `START_DAY` mà không gửi `issueDay` thì dùng `PaymentSchedule.suggestedIssueDay(startDate)`. `rentVnd` thành giai đoạn giá đầu với `effective_from = startDate`; sửa nháp đổi `startDate` thì dời theo. Phòng phải có trong `unit_copy` (404 `UNIT_NOT_FOUND`) và đang dùng (409 `UNIT_INACTIVE`); khách phải có (404 `TENANT_NOT_FOUND`). `feeOverrides[].feeItemId` phải thuộc cơ sở của phòng và chưa ngừng (400 `FEE_NOT_IN_PROPERTY`). Nháp **không** kiểm chồng lịch. Mã lỗi mới: `CONTRACT_NOT_FOUND` (404), `CONTRACT_NOT_DRAFT` (409).

- [ ] **Step 1: Test thất bại.** `ContractDraftApiTest`: `createDraftCopiesDefaultScheduleAndDeposit` (cọc = giá thuê, `scheduleCustomized: false`, một giai đoạn giá từ ngày bắt đầu); `createDraftPublishesContractUpsertedV0` (qua `relay.relayOnce()` và `TestQueue`: khóa `leasing.contract.upserted.v1`, `status: DRAFT`, `tenant.fullName` nguyên dấu, `occupantCount` = 1 + người ở cùng, `aggregateVersion` = `version` trong phản hồi); `customScheduleStartDaySuggestsIssueDay` (bắt đầu 16/12 → phát hành ngày 7); `invalidScheduleIs400`; `draftOnInactiveUnitIs409`; `draftForUnknownUnitIs404`; `overlappingDraftsAreAllowed` (hai nháp cùng phòng cùng ngày đều 201); `updateDraftChangesRentPeriodStart`; `updateWithStaleVersionIs409`; `updateWithoutChangesPublishesNothing`; `occupantChangeAloneBumpsVersionByExactlyOne`; `cancelDraftThenUpdateIs409`; `feeOverrideOfOtherPropertyIs400`; `excludedFeeShowsAsExcludedInDetail`; `listFiltersByStatusAndSearchesTenantName`; `eventsCarryNoIdNumberOrBirthDate` (thân sự kiện không chứa số giấy tờ của khách, của người ở cùng, hay ngày sinh).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): hợp đồng nháp, giai đoạn giá, ghi đè phí, sự kiện hợp đồng`.

---

### Task 8: Bộ tính hóa đơn đầu và xem trước

Q-13, trên nền Task 3. Bộ tính là lớp thuần; việc "kỳ nào đã chốt" đi qua một interface.

**Files:**
- Create: `db/migration/V5__occupancy_receivable.sql` (ở task này chỉ phần `billing_period`; Task 9 thêm phần còn lại **vào cùng tệp trước khi tệp được gộp lên `main`**, hoặc tách `V6` nếu `V5` đã chạy trên cụm chung: người làm Task 9 chọn và ghi nhật ký); `entity/BillingPeriod.java`, `PeriodStatus.java`; `repository/BillingPeriodRepository.java`; `service/FirstInvoiceCalculator.java`, `service/ClosedPeriods.java`, `service/FirstInvoice.java` (record kết quả), `service/FirstInvoicePreviewService.java`
- Modify: `controller/ContractController.java` (đường xem trước)
- Test: `service/FirstInvoiceCalculatorTest.java` (thuần), `controller/FirstInvoicePreviewApiTest.java`
- Docs: `leasing-service.md` (mục "Hóa đơn đầu", kèm bảng ví dụ), `docs/nghiep-vu/01-khach-moi-vao.md` nếu lệch, nhật ký.

**Bảng `billing_period`** (2c sẽ ghi): `id`, `property_id`, `period_month text not null` (dạng `2026-11`), `reading_date date not null`, `status text not null` (`OPEN` | `CLOSED`), `closed_at timestamptz`, `receivable_count int`, `version`, kiểm toán; duy nhất `(property_id, period_month)`.

**Interfaces (Produces):**

```java
@FunctionalInterface public interface ClosedPeriods { boolean isClosed(YearMonth periodMonth); }

public record FirstInvoice(LocalDate issueDate, LocalDate dueDate, List<Line> lines, long totalVnd) {
    public record Line(String type, String description, long quantity, long unitPriceVnd, long amountVnd,
                       LocalDate periodFrom, LocalDate periodTo) {}
}

public final class FirstInvoiceCalculator {
    /**
     * @param rentAt giá thuê có hiệu lực tại một ngày
     * @param activationDate ngày kích hoạt theo giờ Việt Nam
     */
    public static FirstInvoice calculate(PaymentSchedule schedule, int readingDay, LocalDate startDate,
            LocalDate endDate, long depositVnd, ToLongFunction<LocalDate> rentAt,
            LocalDate activationDate, ClosedPeriods closedPeriods);
}
```

Thuật toán (Q-13):
1. Dòng `DEPOSIT` = `depositVnd` (bỏ dòng khi cọc bằng 0), không có khoảng ngày.
2. **Trả trước.** `m0 = monthContaining(startDate)`. Dòng `RENT` cho `[startDate, min(m0.to, endDate)]`: `FIXED_DAY` chia ngày theo số ngày của tháng dương lịch; `START_DAY` thu trọn tháng (chia ngày theo `m0.days()` chỉ khi `endDate` nằm trong `m0`). Giá = `rentAt(startDate)`. Rồi lặp `m = next(m)`: dừng khi `m.from > endDate`; tính `periodMonthFor(issueDateFor(dueDateFor(m)), readingDay)`; nếu kỳ đó **chưa chốt** thì dừng; nếu đã chốt thì thêm một dòng `RENT` cho `[m.from, min(m.to, endDate)]`, giá `rentAt(m.from)`, chia ngày khi không trọn.
3. **Trả sau.** Không có dòng tiền thuê của tháng chứa ngày bắt đầu. Lặp từ `m0`: tháng nào đã kết thúc trước `activationDate` **và** kỳ được gán đã chốt thì thêm dòng (phần từ `startDate`, chia ngày ở tháng đầu với `FIXED_DAY`); dừng ở tháng đầu tiên không thỏa.
4. `issueDate = activationDate`; `dueDate = max(startDate, activationDate)`.
5. Diễn giải: cọc `"Tiền cọc"`; tiền thuê `"Tiền thuê dd/MM/yyyy–dd/MM/yyyy"`, thêm `" (N/M ngày)"` khi chia ngày. `quantity = 1`, `unitPriceVnd` = giá tháng, `amountVnd` = số đã chia.

`GET /v1/contracts/{id}/first-invoice-preview?activationDate=` (ADMIN, STAFF; mặc định hôm nay giờ Việt Nam; chỉ hợp đồng nháp, khác thì 409 `CONTRACT_NOT_DRAFT`) → `{issueDate, dueDate, lines, totalVnd}`. `ClosedPeriods` thật đọc `billing_period` của cơ sở (`status = CLOSED`).

- [ ] **Step 1: Test thất bại** `FirstInvoiceCalculatorTest` (mặc định: đọc ngày 25, `PaymentSchedule.DEFAULT`, không kỳ nào chốt trừ khi nêu):

```java
@Test void p401() {   // 7.000.000, bắt đầu 10/12/2026, kích hoạt 04/12, kỳ 2026-11 đã chốt
    // dòng: DEPOSIT 7.000.000; RENT 10/12–31/12 = 4.967.742 "(22/31 ngày)"; tổng 11.967.742; hạn 10/12; tháng 1 không có (kỳ 12 chưa chốt)
}
@Test void p304() {   // 6.500.000, bắt đầu và kích hoạt 16/11/2026, chưa kỳ nào chốt → 6.500.000 + 3.250.000 = 9.750.000; hạn 16/11
}
@Test void activationAfterPeriodClosedAddsNextMonth() {   // 7.000.000, bắt đầu 28/11, kích hoạt 28/11, kỳ 11 đã chốt
    // DEPOSIT 7.000.000 + RENT 28–30/11 700.000 + RENT 01/12–31/12 7.000.000 = 14.700.000
}
@Test void activationBeforePeriodClosedDoesNotAddNextMonth()  // cùng hợp đồng, kích hoạt 20/11, kỳ 11 chưa chốt → 7.700.000
@Test void startOnFirstDayChargesFullMonthWithoutProrationNote()
@Test void postpaidHasDepositOnly()                            // trả sau, kích hoạt đúng ngày bắt đầu
@Test void postpaidLateActivationCollectsEndedMonthsWhosePeriodIsClosed()
// trả sau, 6.000.000, bắt đầu 10/10, kích hoạt 28/11, kỳ 10 và 11 đã chốt:
// tháng 10 (hạn 05/11, phát hành 26/10, kỳ 10): 10/10–31/10 = 6.000.000×22÷31 = 4.258.065; tháng 11 chưa kết thúc → không thu
@Test void startDayPrepaidChargesFullFirstMonth()              // START_DAY, bắt đầu 16/12: RENT 16/12–15/01 trọn 6.000.000, hạn 16/12
@Test void endDateInsideFirstMonthStopsThere()                 // bắt đầu 10/12, kết thúc 20/12 → 11 ngày ÷ 31
@Test void endDateInsideSecondMonthProratesIt()                // kỳ đã chốt, kết thúc giữa tháng sau
@Test void zeroDepositHasNoDepositLine()
@Test void rentChangeAtMonthStartUsesNewPriceForThatMonth()    // giá mới từ 01/12, hóa đơn đầu thu cả 28–30/11 (giá cũ) và tháng 12 (giá mới)
@Test void lateActivationDueDateIsActivationDate()             // bắt đầu 01/12, kích hoạt 03/12 → hạn 03/12
@Test void rentLinesAreContiguousAndNeverOverlap()             // tính chất: với 200 tổ hợp (kiểu lịch × ngày bắt đầu 1..31 × số kỳ đã chốt 0..3), các dòng RENT nối liền từ startDate, không chồng, không hở
```

`FirstInvoicePreviewApiTest`: `previewMatchesP401` (chèn `billing_period` 2026-11 `CLOSED` cho cơ sở); `previewOfActiveContractIs409` (bổ sung sau Task 9 nếu cần trạng thái); `previewDoesNotWriteOrPublish`.

- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): bộ tính hóa đơn đầu và xem trước`.

---

### Task 9: Kích hoạt: giữ chỗ trên lịch, bản tính hóa đơn đầu, sự kiện

8.1 bước 2 và 3, Q-06, Q-12, Q-13, Q-35 (từ chối phòng đã ngừng).

**Files:**
- Modify/Create: `db/migration/V5__occupancy_receivable.sql`; `infra/postgres/init.sql` chỉ khi tài khoản `leasing_db` không tạo được extension (xem Step 3)
- Create: `entity/Occupancy.java`, `Receivable.java`, `ReceivableLine.java`, `ReceivableKind.java`; repository; `service/ActivationService.java`, `service/ReceivableEvents.java`
- Modify: `controller/ContractController.java`
- Test: `controller/ActivationApiTest.java`, `service/ActivationRaceTest.java`
- Docs: `leasing-service.md` (bảng, ràng buộc, mã lỗi, sự kiện), `ha-tang.md` (extension), nhật ký.

**Bảng (`V5`):** đầu tệp `create extension if not exists btree_gist;`
- `occupancy`: `id`, `unit_id uuid not null`, `source_type text not null` (`CONTRACT`), `source_id uuid not null unique`, `during daterange not null`, kiểm toán. Ràng buộc `occupancy_no_overlap`: `exclude using gist (unit_id with =, during with &&)`. Khoảng ngày lưu dạng `[start, end + 1)`; không thời hạn là `[start, infinity)`.
- `receivable`: `id` (là `receivableId`, sinh một lần), `contract_id`, `kind text not null`, `period_id uuid`, `calc_no int not null`, `issue_date date not null`, `due_date date not null`, `issue_immediately boolean not null`, `voided boolean not null default false`, lịch đã dùng (bốn cột, Q-30: tính lại sau này dùng lịch đã lưu), `total_vnd bigint not null`, kiểm toán. Duy nhất `receivable_contract_kind_period_uq` trên `(contract_id, kind, period_id)` với `nulls not distinct` (Q-06).
- `receivable_line`: `id`, `receivable_id references receivable on delete cascade`, `contract_id uuid not null`, `position int`, `type text not null`, `description text not null`, `quantity bigint`, `unit_price_vnd bigint`, `amount_vnd bigint not null`, `period_from date`, `period_to date`, `meter_id uuid`, `reading_from bigint`, `reading_to bigint`. Ràng buộc `receivable_line_rent_no_overlap`: `exclude using gist (contract_id with =, daterange(period_from, period_to, '[]') with &&) where (type = 'RENT')` (Q-12: mỗi ngày tiền thuê một lần; bảng chỉ giữ dòng của lần tính hiện hành).

**Interfaces (Produces):**

```java
public class ActivationService {
    /** Một giao dịch: khóa hợp đồng (for update), kiểm, chèn occupancy, tính và lưu bản tính FIRST (calcNo 1),
     *  đổi trạng thái, phát ContractUpserted rồi ReceivableCalculated. */
    Contract activate(UUID contractId, long version);
}
public class ReceivableEvents { void publish(Receivable r, Contract c); }   // aggregateId = receivable.id, aggregateVersion = calcNo
```

`POST /v1/contracts/{id}/activate` `{version}` (ADMIN, STAFF) → 200 `ContractResponse` kèm `firstReceivable{receivableId, dueDate, totalVnd, lines}`. Kiểm theo thứ tự: trạng thái `DRAFT` (khác → 409 `CONTRACT_NOT_DRAFT`); `unit_copy` có và `active` (409 `UNIT_INACTIVE`; đọc lại `owner_id`, `property_id` từ bản sao và ghi vào hợp đồng); khách có `phone` hoặc `email` (409 `CONTRACT_INCOMPLETE`, `detail` nêu thiếu gì); có giai đoạn giá; phòng không còn hợp đồng **khác** ở trạng thái `ACTIVE` có `end_date` trước hôm nay (hợp đồng "đã hết hạn, chưa xử lý" của Q-25: dòng lịch của nó đã hết nên ràng buộc lịch không chặn được, dù khách có thể còn ở) → 409 `UNIT_HAS_EXPIRED_CONTRACT`, `detail` "Phòng còn hợp đồng đã hết hạn chưa xử lý. Gia hạn hoặc báo trả hợp đồng đó trước." (chủ dự án duyệt 2026-11-29; kiểm sau khi khóa các hợp đồng `ACTIVE` của phòng). Vi phạm `occupancy_no_overlap` → 409 `OCCUPANCY_OVERLAP`, `detail` "Phòng đã có hợp đồng khác trong khoảng ngày này" (nhận diện bằng tên ràng buộc; không nêu tên khách của hợp đồng kia). `activated_at` = bây giờ; ngày kích hoạt = hôm nay giờ Việt Nam (đi qua một bean `Clock` để test đặt được). Sự kiện `ReceivableCalculated`: `kind FIRST`, `periodId` và `periodMonth` null, `issueImmediately true`, `voided false`, `tenantName`, `unitName` (tên phòng từ bản sao), `reason` null.

- [ ] **Step 1: Test thất bại.** `ActivationApiTest`: `activateP401ProducesOccupancyReceivableAndTwoEvents` (đặt `Clock` 04/12/2026, kỳ 11 đã chốt; sau `relayOnce`: `ContractUpserted` `status ACTIVE`; `ReceivableCalculated` `calcNo 1`, `dueDate 2026-12-10`, hai dòng, tổng **11.967.742**, diễn giải nguyên dấu; `aggregateVersion` của nó = 1; bảng `occupancy` có khoảng `[2026-12-10, …)`); `activateP304Totals9750000`; `overlappingActivationIs409AndLeavesNoTrace` (hợp đồng 2 chồng một ngày cuối của hợp đồng 1: 409 `OCCUPANCY_OVERLAP`; hợp đồng 2 vẫn `DRAFT`, không `receivable`, không sự kiện mới); `backToBackContractsAreAllowed` (hợp đồng 1 kết thúc 30/11, hợp đồng 2 bắt đầu 01/12 → 200); `openEndedContractBlocksAnyLaterStart`; `activateOnDeactivatedUnitIs409` (gửi `UnitUpserted active=false` bằng `EventSender`, chờ bản sao, rồi kích hoạt); `activateTwiceIs409NotDraft`; `staleVersionIs409`; `tenantWithoutPhoneOrEmailIs409Incomplete`; `activationOnUnitWithExpiredUnhandledContractIs409` (hợp đồng 1 `ACTIVE` kết thúc hôm qua theo `Clock`; hợp đồng 2 bắt đầu hôm nay → 409 `UNIT_HAS_EXPIRED_CONTRACT`; sau khi gia hạn hợp đồng 1 thì hợp đồng 2 nhận 409 `OCCUPANCY_OVERLAP`; hợp đồng 1 kết thúc đúng hôm nay thì chưa bị coi là hết hạn); `rentLineOverlapIsRejectedByDatabase` (chèn thẳng hai dòng `RENT` chồng ngày cho cùng hợp đồng → `receivable_line_rent_no_overlap`; hai dòng `DEPOSIT` thì được); `secondFirstReceivableForSameContractIsRejectedByDatabase`. `ActivationRaceTest`: `concurrentActivationsOnSameUnitOnlyOneWins` (hai nháp chồng ngày, hai luồng cùng `CountDownLatch`, lặp 20 lượt với phòng mới mỗi lượt: mỗi lượt đúng một 200 và một 409 `OCCUPANCY_OVERLAP`; đếm `occupancy`, `receivable`, và sự kiện `leasing.receivable.calculated.v1` trong `outbox_event` đều bằng 1).
- [ ] **Step 2: Đỏ.**
- [ ] **Step 3: Viết.** Trước tiên kiểm tài khoản `leasing_db` của cụm Compose tạo được `btree_gist` (extension tin cậy từ PostgreSQL 13, chủ database tạo được): `docker compose -f infra/docker-compose.yml exec postgres psql -U leasing_db -d leasing_db -c "create extension if not exists btree_gist"`. Nếu bị từ chối: thêm lệnh tạo extension vào `infra/postgres/init.sql` cho `leasing_db`, giữ `create extension if not exists` trong migration, và ghi vào `ha-tang.md` lệnh phải chạy tay trên cụm đã có dữ liệu.
- [ ] **Step 4: Xanh; chạy `ActivationRaceTest` 5 lần liên tiếp đều xanh.**
- [ ] **Step 5: Tài liệu, commit** `feat(leasing): kích hoạt hợp đồng, chống chồng lịch, hóa đơn đầu`.

---

### Task 10: Sửa hợp đồng đang chạy, tạm trú, sửa khách thuê

8.4, Q-08, Q-20, Q-25, Q-26, Q-39, Q-50.

**Files:**
- Modify: `service/ContractService.java`, `service/TenantService.java`, `controller/ContractController.java`; dto mới (`ExtendRequest`, `ShortenRequest`, `RentPeriodRequest`, `ResidenceRequest`…)
- Test: `controller/ContractChangeApiTest.java`, `controller/TenantContractEventsTest.java`
- Docs: `leasing-service.md`, `docs/man-hinh/16-contractdetail.md`, `23-tenants.md`, nhật ký.

**Interfaces (Produces):**

| Đường | Quyền | Quy tắc |
|---|---|---|
| `POST /v1/contracts/{id}/extend` `{newEndDate, version}` (`newEndDate` null = thành không thời hạn) | ADMIN, STAFF | chỉ `ACTIVE`; ngày mới sau ngày cũ; cập nhật `occupancy.during` cùng giao dịch; chồng → 409 `OCCUPANCY_OVERLAP`; hợp đồng đang không thời hạn → 409 `CONTRACT_OPEN_ENDED` |
| `POST /v1/contracts/{id}/shorten` `{newEndDate, version}` | ADMIN, STAFF | chỉ `ACTIVE`; không sớm hơn hôm nay và không sớm hơn T (ngày `period_to` lớn nhất của dòng `RENT`), sai → 409 `END_DATE_TOO_EARLY` với `detail` nêu ngày sớm nhất được phép; hợp đồng không thời hạn rút về có thời hạn cũng đi đường này |
| `POST /v1/contracts/{id}/rent-periods` `{effectiveFrom, rentVnd, version}` | ADMIN | `ACTIVE`; `effectiveFrom` phải là ngày đầu một tháng tiền thuê của hợp đồng (`RentCalendar.monthContaining(d).from == d`), sai → 400 `RENT_PERIOD_NOT_MONTH_START` với `detail` nêu hai ngày hợp lệ gần nhất; trùng ngày → 409 `RENT_PERIOD_DATE_DUPLICATE`; phản hồi kèm `affectedReceivables` (bản tính có dòng `RENT` với `period_to >= effectiveFrom`), không tính lại |
| `PUT /v1/contracts/{id}/payment-schedule` `{schedule, version}` | ADMIN (hợp đồng `ACTIVE`; nháp sửa qua `PUT /v1/contracts/{id}`) | lưu lịch mới, `scheduleCustomized` tính lại; bản tính đã có giữ lịch đã lưu trong nó (Q-08) |
| `PUT /v1/contracts/{id}/fee-overrides` `{feeOverrides[], version}` | ADMIN (hợp đồng `ACTIVE`) | thay cả danh sách |
| `PUT /v1/contracts/{id}/occupants` `{occupants[], version}` | ADMIN, STAFF | |
| `PUT /v1/contracts/{id}/residence` `{status, registeredOn, version}` | ADMIN, STAFF | `REGISTERED` đòi `registeredOn` không ở tương lai |

Mỗi thao tác có đổi dữ liệu: phiên bản hợp đồng tăng đúng 1, phát một `ContractUpserted`. `TenantService.update`: sau khi lưu khách, với mỗi hợp đồng của khách (mọi trạng thái trừ `CANCELLED`, `ENDED`) ép tăng phiên bản và phát `ContractUpserted` (Q-34); chỉ khi `fullName`, `phone` hoặc `email` đổi.

- [ ] **Step 1: Test thất bại.** `ContractChangeApiTest`: `extendMovesEndDateAndOccupancy`; `extendIntoNextContractIs409AndChangesNothing`; `shortenBeforeTodayIs409`; `shortenBeforeRentPaidThroughIs409` (hóa đơn đầu đã thu đến 31/12 → rút về 20/12 bị từ chối, `detail` có "31/12/2026"); `shortenFreesTheCalendarForAnotherContract`; `rentPeriodMustStartOnRentMonthStart` (15/01 → 400; 01/01 → 201; hợp đồng `START_DAY` bắt đầu 16: 16/01 được, 01/01 không); `staffCannotAddRentPeriod` (403); `rentPeriodInsideInvoicedRangeListsAffectedReceivable`; `staffCannotChangeScheduleOrFeesOfActiveContract` (403, hai lệnh); `adminChangesScheduleAndFirstReceivableKeepsOldSchedule`; `residenceRegisteredNeedsDate`; `residenceChangeIsInEvent`; `everyChangeBumpsVersionByOneAndPublishesOnce` (chạy lần lượt sáu thao tác, phiên bản tăng 1 mỗi lần, đúng sáu sự kiện); `changesOnDraftOrCancelledAre409`. `TenantContractEventsTest`: `tenantEditRepublishesEveryContract` (khách có một nháp và một hợp đồng `ACTIVE`: đổi điện thoại → hai sự kiện mang điện thoại mới, mỗi hợp đồng tăng đúng 1); `tenantEditOfBirthDateOnlyPublishesNothing`; `eventsCarryNoIdNumberOrBirthDate`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): gia hạn, rút ngắn, giai đoạn giá, tạm trú, phát lại khi sửa khách`.

---

### Task 11: Tệp đính kèm của hợp đồng và lịch phòng

Q-49 (danh sách tệp; sinh tệp từ mẫu để 2e), API lịch phòng cho màn Lịch phòng và dòng "kiểm tra lịch" của màn Tạo hợp đồng.

**Files:**
- Modify: `controller/ContractController.java`, `service/FileService.java` (dùng lại); Create: `service/OccupancyService.java`, `controller/OccupancyController.java`, dto
- Test: `controller/ContractAttachmentApiTest.java` (kế thừa `LeasingFilesTestBase`), `controller/OccupancyApiTest.java`
- Docs: `leasing-service.md`, `docs/man-hinh/06-timeline.md`, `09-contract.md`, nhật ký.

**Interfaces (Produces):**

| Đường | Quyền | Ghi chú |
|---|---|---|
| `POST /v1/contracts/{id}/attachments` `{label, contentType, sizeBytes}` | ADMIN, STAFF | loại tệp `contract-file`; `label` ∈ `SIGNED_CONTRACT`, `APPENDIX`, `OTHER`; mọi trạng thái trừ `CANCELLED`; báo xong và tải xuống dùng đường của Task 5 |
| `GET /v1/contracts/{id}/attachments` → `[{fileId, label, contentType, sizeBytes, attachedAt, attachedBy}]` | ADMIN, STAFF | chỉ tệp `ATTACHED` |
| `GET /v1/units/{id}/occupancy?from=&to=` → `[{sourceType, contractId, from, to, tenantName, status}]` (`to` null = không thời hạn) | ADMIN, STAFF | khoảng hỏi tối đa 24 tháng (400 `RANGE_TOO_LONG`) |
| `GET /v1/properties/{id}/occupancy?from=&to=` → theo từng phòng của cơ sở, kể cả phòng không có dòng nào | ADMIN, STAFF | phòng ngừng dùng không liệt kê |
| `GET /v1/units/{id}/availability?from=&to=` → `{available, conflicts:[{from, to}], freeFrom}` | ADMIN, STAFF | `to` bỏ trống = không thời hạn; `freeFrom` = ngày trống sớm nhất từ `from` |

- [ ] **Step 1: Test thất bại.** `ContractAttachmentApiTest`: `attachSignedPdfAndListIt`; `imageAsContractFileIs400`; `attachmentOnCancelledContractIs409`; `pendingAttachmentIsNotListed`. `OccupancyApiTest`: `unitOccupancyReturnsOnlyOverlappingRows`; `openEndedContractHasNullTo`; `propertyOccupancyListsEmptyUnitsToo`; `availabilityReportsConflictAndFreeFrom` (phòng bận đến 30/11: hỏi 20/11–20/12 → `available false`, `freeFrom 2026-12-01`); `availabilityIsTrueForBackToBack`; `draftContractsDoNotOccupy`; `rangeOver24MonthsIs400`.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): tệp đính kèm hợp đồng và lịch phòng`.

---

### Task 12: Phát lại toàn bộ của Cho thuê

Q-38 (phần có ở 2b: hợp đồng và bản tính hiện hành; kỳ và số dư mở đầu thêm ở 2c, 2e).

**Files:** Create `service/RepublishService.java`, `controller/RepublishController.java`; Test `controller/RepublishApiTest.java`, `service/RepublishConsistencyTest.java`; Docs `leasing-service.md`, nhật ký.

**Interfaces:** `POST /v1/admin/republish` (ADMIN) → 202 `{contracts, receivables}`. Một giao dịch `REPEATABLE READ`, chỉ đọc dữ liệu nghiệp vụ, ghi vào bảng chờ gửi: mỗi hợp đồng (mọi trạng thái) một `ContractUpserted` với `aggregateVersion` hiện tại (không tăng phiên bản); mỗi bản tính một `ReceivableCalculated` với `calcNo` hiện tại. Làm theo `RepublishService` của property-service.

- [ ] **Step 1: Test thất bại.** `RepublishApiTest`: `republishEmitsEveryContractAndCurrentReceivable` (2 nháp + 1 `ACTIVE` → 3 + 1 sự kiện, phiên bản không đổi); `staffIs403`; `republishTwiceIsHarmlessForVersionRule` (cùng `aggregateVersion` hai lần). `RepublishConsistencyTest`: sửa hợp đồng song song với phát lại (như `RepublishConsistencyTest` của property-service): với mỗi hợp đồng, sự kiện có `aggregateVersion` lớn nhất mang đúng trạng thái cuối trong database.
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh. Step 5: Tài liệu, commit** `feat(leasing): phát lại toàn bộ hợp đồng và bản tính`.

---

### Task 13: property-service không cho ngừng dùng phòng đang có hợp đồng

Q-47. property-service trở thành bên nhận sự kiện lần đầu.

**Files:**
- Create: `services/property-service/src/main/resources/db/migration/V3__contract_copy.sql`; `listener/ContractCopyListener.java`; `repository/ContractCopyRepository.java` (`JdbcTemplate`, upsert có điều kiện phiên bản như leasing); `config/MessagingConfig.java`
- Modify: `service/UnitService.java`, `service/PropertyService.java`
- Test: `listener/ContractCopyListenerTest.java`, `controller/DeactivateWithContractApiTest.java`, `listener/ContractCopyListenerBindingsTest.java` (như của leasing)
- Docs: `property-service.md`, `docs/nghiep-vu/10-tai-san-va-chu-nha.md`, `docs/man-hinh/21-propertyedit.md`, nhật ký.

**Interfaces (Produces):**
- Bảng `contract_copy`: `contract_id uuid pk`, `unit_id`, `property_id`, `status text`, `version bigint`, kiểm toán; chỉ mục `(unit_id)`, `(property_id)`.
- Hàng đợi `property.contract-copy` (+ `.dlq`) gắn `leasing.contract.upserted.v1`; rẽ theo `type` của phong bì; `IdempotentConsumer.runOnce(eventId, "property.contract-copy", …)`.
- "Đang có hợp đồng" = `status` ∈ {`ACTIVE`, `NOTICE_GIVEN`}. `UnitService.deactivate` và `PropertyService.deactivate`: có hợp đồng như vậy → 409 `HAS_ACTIVE_CONTRACT`, `detail` "Phòng đang có hợp đồng, chưa ngừng dùng được" / "Cơ sở còn phòng đang có hợp đồng". Kiểm sau khi khóa dòng phòng (hay cơ sở), thứ tự khóa như hiện có.
- Nhận hợp đồng `ACTIVE` trên phòng đang ngừng dùng: ghi bản sao, log `WARN` (chỉ mã hợp đồng và mã phòng), tăng counter `bmy.property.contract.on.inactive.unit`; không tự đảo.

- [ ] **Step 1: Test thất bại.** `ContractCopyListenerTest`: `activeContractIsCopied`; `olderVersionIsIgnored`; `sameVersionOverwrites`; `duplicateEventIdRunsOnce`; `contractForUnknownUnitIsStillCopied`; `activeContractOnInactiveUnitWarnsAndCounts`; `brokenMessageGoesToDlq`. `DeactivateWithContractApiTest`: `deactivateUnitWithActiveContractIs409`; `deactivateUnitWithNoticeGivenIs409`; `deactivateUnitWithDraftOrEndedContractIs200`; `deactivatePropertyWithContractOnAUnitIs409`; `afterContractEndsDeactivateWorks` (gửi `ENDED` phiên bản cao hơn).
- [ ] **Step 2: Đỏ. Step 3: Viết. Step 4: Xanh; `./mvnw -q -pl services/property-service -am verify`. Step 5: Tài liệu, commit** `feat(property): bản sao hợp đồng, chặn ngừng dùng phòng đang có hợp đồng`.

---

### Task 14: Cả cụm: `smoke.sh`, CI, tài liệu tổng

**Files:**
- Modify: `infra/smoke.sh` (bước 14–18), `infra/docker-compose.yml` nếu còn thiếu, `.github/workflows/ci.yml` chỉ khi job `smoke` cần MinIO sẵn sàng
- Docs: `README.md`, `docs/dich-vu/ha-tang.md` (bảng bước của `smoke.sh`), `docs/dich-vu/leasing-service.md` (rà toàn tệp: bỏ câu "chưa có bảng nghiệp vụ", bảng "Cấu trúc mã", danh sách test và số lượng), `docs/dich-vu/ci.md`, `CLAUDE.md` (trạng thái: 2b xong; việc kế tiếp 2c), nhật ký (mục "Kế hoạch 2b, còn treo").

**Bước thêm vào `smoke.sh`** (dùng lại hàm sẵn có, mỗi bước một `step` và một khẳng định):

14. Tạo khách thuê "Nguyễn Văn Kiểm Thử" qua gateway; đọc lại, tên nguyên dấu.
15. Xin đường tải ảnh giấy tờ, `PUT` một tệp JPEG nhỏ bằng `curl` với đúng các tiêu đề trả về, báo xong: 200; `GET` khách có 1 ảnh.
16. Tạo hợp đồng nháp trên phòng P.101 (giá 5.500.000, bắt đầu ngày 10 tháng sau), xem trước hóa đơn đầu: tổng = cọc + tiền thuê chia ngày, script tự tính lại bằng `awk` theo số ngày của tháng đó và so bằng.
17. Kích hoạt: 200; hàng đợi tạm (gắn thêm khóa `leasing.#`) nhận `leasing.contract.upserted.v1` có `status ACTIVE` và một `leasing.receivable.calculated.v1` có `kind FIRST`; tạo nháp thứ hai chồng ngày rồi kích hoạt: 409 `OCCUPANCY_OVERLAP`.
18. Ngừng dùng phòng P.101 ở property-service (chờ tối đa `WAIT_SECONDS` cho bản sao hợp đồng): 409 `HAS_ACTIVE_CONTRACT`.

- [ ] **Step 1:** Viết năm bước; chạy `infra/smoke.sh` trên cụm dựng lại từ đầu (`down -v` rồi `up -d --build --wait`), thấy `OK`; chạy lần hai trên cùng cụm (dữ liệu đã có) vẫn `OK` (bước 16–18 phải chọn phòng hoặc khoảng ngày mới mỗi lần chạy).
- [ ] **Step 2:** Cố ý làm hỏng ba chỗ để thấy script đỏ đúng bước rồi hoàn lại: bỏ ràng buộc `occupancy_no_overlap` (bước 17 đỏ); tắt `ContractCopyListener` (bước 18 đỏ); đổi `prorate` thành làm tròn xuống với một ngày bắt đầu cho ra phần lẻ ≥ 0,5 (bước 16 đỏ). Ghi kết quả vào nhật ký.
- [ ] **Step 3:** `./mvnw -B clean verify` toàn kho xanh; ghi số test từng module vào nhật ký.
- [ ] **Step 4:** Rà tài liệu theo danh sách ở "Files"; commit `test(infra): smoke.sh qua khách thuê, hợp đồng, kích hoạt; tài liệu kế hoạch 2b`.

---

## Tự rà (đã làm khi viết)

- **Phủ phạm vi 2b của mục 4:** khách thuê và ảnh (Task 4, 5); hợp đồng nháp, bốn tổ hợp lịch (3, 6, 7); phí có ngày hiệu lực và ghi đè (6, 7, 10); giai đoạn giá (7, 10); kích hoạt chống chồng (9); hóa đơn đầu P.401 = 11.967.742, P.304 = 9.750.000 (8, 9); `ContractUpserted`, `ReceivableCalculated` (2, 7, 9); gia hạn, rút ngắn (10); tệp đính kèm, lịch phòng (11); phát lại (12); Q-47 (13). Việc đầu tiên là lỗ log của Hibernate (1).
- **Chưa làm ở 2b, có chủ ý:** tính lại (2c); mở và chốt kỳ (2c); hủy hợp đồng đã kích hoạt khi khách chưa vào (đi qua báo trả, 2d, Q-28); "đã hết hạn, chưa xử lý" là việc của Thông báo tính từ `endDate` (Q-36).
- **Tên dùng xuyên task:** `PaymentSchedule`, `RentCalendar`, `RentMonth`, `Proration.prorate`, `FirstInvoiceCalculator.calculate`, `ClosedPeriods`, `ContractEvents.publish`, `ReceivableEvents.publish`, `FileService`, `LeasingFilesTestBase`, ràng buộc `occupancy_no_overlap`, `receivable_line_rent_no_overlap`, `receivable_contract_kind_period_uq`.
