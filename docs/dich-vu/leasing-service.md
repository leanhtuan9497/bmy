# leasing-service

Dịch vụ Cho thuê: giữ khách thuê, hợp đồng và các khoản khách nợ (xem bản thiết kế, phần Cho thuê). Kế hoạch 2a dựng khung, một hàng đợi, bốn bản sao dữ liệu Tài sản (chủ nhà, cơ sở, phòng, đồ đạc) và ba API đọc. **Kế hoạch 2b đã thêm** khách thuê (việc 4), ảnh giấy tờ (5), cài đặt cơ sở và cấu hình phí (6), hợp đồng nháp và `ContractUpserted` (7), bộ tính và xem trước hóa đơn đầu (8), kích hoạt với lịch chiếm chỗ chống chồng và bản tính `FIRST` (9), sửa hợp đồng đang chạy (10), tệp đính kèm và lịch phòng chỉ đọc (11), phát lại toàn bộ (12); property-service giữ bản sao hợp đồng để chặn ngừng dùng phòng (13), và `infra/smoke.sh` kiểm cả luồng trên cụm thật (14). **Kế hoạch 2c đã thêm** (xong) bộ tính từng khoản: điện bậc thang, nước một giá, phí chia ngày (việc 3), đồng hồ và lần đọc nhận phòng (4), mở kỳ, nhập chỉ số của kỳ và cảnh báo bất thường (5), khoản phát sinh (6), bộ tính hóa đơn kỳ (7), chốt kỳ với bản tính kỳ và khóa theo cơ sở (8), bên nghe trạng thái hóa đơn từ Tài chính (9), tính lại bằng tay và tự động (10), tóm tắt kỳ cho màn Chốt kỳ và phát lại kỳ (11), và `infra/smoke.sh` bước 19 đến 23 kiểm vòng tính tiền hằng tháng trên cụm thật (12). **Kế hoạch 2d đã thêm** (xây xong trên nhánh `ke-hoach-2d`, chờ rà soát cuối và gộp) báo trả, sửa và hủy báo trả (việc 1), chốt kỳ với hợp đồng đã báo trả và ngày kết thúc hiệu dụng (2), biên bản bàn giao với hạng mục, so sánh, phụ lục (3), ảnh theo khu vực, chữ ký, chỉ số nhận và trả phòng của biên bản (4), bộ tính quyết toán (5), xem trước quyết toán và dòng nhập tay (6), chốt và tính lại quyết toán (7), kết thúc hợp đồng khi Tài chính báo cọc đã xử lý xong (8), và `infra/smoke.sh` bước 24 đến 28 kiểm cả luồng trả phòng trên cụm thật (9). **Chưa có:** nhập dữ liệu cũ (2e), hóa đơn và thanh toán (Tài chính, kế hoạch 3).

Trạng thái hợp đồng (`ContractStatus`) và đường chuyển đã có: `DRAFT` → `ACTIVE` (kích hoạt) hay `CANCELLED` (hủy nháp); `ACTIVE` → `NOTICE_GIVEN` (báo trả), `NOTICE_GIVEN` → `ACTIVE` (hủy báo trả, khi quyết toán chưa chốt); `NOTICE_GIVEN` → `DEPOSIT_PENDING` (chốt quyết toán); `DEPOSIT_PENDING` → `ENDED` (tin "cọc đã xử lý xong" của Tài chính). `ENDED` và `CANCELLED` là trạng thái cuối.

Gói gốc `vn.bmy.leasing`, cổng **8102**, database `leasing_db` (tài khoản `leasing_db`, mật khẩu `LEASING_DB_PASSWORD`). Đường dẫn dịch vụ phục vụ là `/v1/...`; qua gateway là `/api/leasing/v1/...`. Trong Docker không mở cổng ra máy.

## Chạy dịch vụ

Cần PostgreSQL, RabbitMQ (xem `ha-tang.md`) và Keycloak (hoặc hai địa chỉ giả để khởi động):

```bash
export LEASING_DB_PASSWORD=...             # mật khẩu trong infra/.env
export BMY_ISSUER_URI=http://localhost:8081/realms/bmy
export BMY_JWK_SET_URI=http://localhost:8081/realms/bmy/protocol/openid-connect/certs
./mvnw -pl services/leasing-service spring-boot:run
```

Trong Compose: `docker compose -f infra/docker-compose.yml up -d --build --wait`; gọi thử qua gateway (`/api/leasing/v1/khong-co` trả 404 `NOT_FOUND` do chính dịch vụ này, còn `ROUTE_NOT_FOUND` là do gateway chưa có route).

## Cấu hình (`application.yml`)

Giống `property-service`, trừ tên, cổng và database; có phần JPA (từ kế hoạch 2b, việc 4) và khối `bmy.files` (việc 5). Log của `org.hibernate.orm.jdbc.error` bị tắt mặc định bởi `libs/common` (việc 1), để thông báo ràng buộc của PostgreSQL không đưa dữ liệu của dòng vào log.

| Thuộc tính | Giá trị |
|---|---|
| `spring.application.name` | `leasing-service` |
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/leasing_db` |
| `spring.datasource.username` / `password` | `leasing_db` / biến `LEASING_DB_PASSWORD` |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` / `jwk-set-uri` | biến `BMY_ISSUER_URI` / `BMY_JWK_SET_URI` |
| `server.port` | `8102` |
| `bmy.files.*` | kho tệp (xem mục "Tệp"): `endpoint`, `public-endpoint`, `access-key`, `secret-key` từ biến `BMY_FILES_*` (bắt buộc), `prefix: leasing`, sáu loại `id-photo`, `contract-file`, `meter-photo`, `handover-photo` (JPEG, PNG, HEIC, 10 MB), `handover-signature` (PNG, 1 MB) và `contract-template` (DOCX, 2 MB; kế hoạch 2e việc 6) |
| `bmy.leasing.contract-document.max-concurrent` | số lượt điền mẫu hợp đồng chạy cùng lúc (`FillPermits`), mặc định `2`; phải từ 1 |
| `bmy.leasing.contract-document.permit-wait` | thời gian một lượt sinh tệp chờ chỗ trước khi nhận 503 `DOCUMENT_BUSY`, mặc định `5s` |
| `bmy.leasing.pending-file-cleanup-cron` | lịch dọn tệp chờ, mặc định `0 15 4 * * *` (04:15 giờ `Asia/Ho_Chi_Minh`) |
| `bmy.leasing.period-open-cron` | lịch mở kỳ (`PeriodOpener`, mục "Kỳ và chỉ số"), mặc định `0 5 0 * * *` (00:05 giờ `Asia/Ho_Chi_Minh`); `-` là tắt (test đặt `-` trong `src/test/resources/application.properties`) |
| `management.*` | chỉ mở `/actuator/health`; dấu vết và số đo xuất OTLP khi `BMY_OTLP_ENABLED=true` (`BMY_OTLP_URL`, mặc định `http://localhost:4318`) |

Bảo mật, bảng chờ gửi, bảng `processed_event`, lượt Flyway chung, kiểm tra cấu hình RabbitMQ và số đo hàng đợi lỗi đến từ `bmy-common` (xem `libs-common.md`): mọi đường dẫn bị từ chối với vai trò không phải `ADMIN`/`STAFF`, trừ `/public/**` và `/actuator/health/**`. Khi khởi động, lượt Flyway chung áp 3 migration của `libs/common`; lượt của dịch vụ áp hai mươi hai migration `V1__property_copies` đến `V22__contract_template` (V7 mở đầu bằng `create extension if not exists btree_gist`): V1 bản sao Tài sản, V2 khách, V3 tệp, V4 cài đặt và phí, V5 hợp đồng, V6 kỳ, V7 lịch chiếm chỗ và bản tính, V8 đồng hồ và lần đọc, V9 khoản phát sinh, V10 con trỏ phí (`contract_billing_state`) và con trỏ đầu vào của bản tính, V11 trạng thái hóa đơn, V12 phiên bản hóa đơn, V13 cờ và lý do tính lại, V14 báo trả phòng, V15 biên bản bàn giao, V16 ảnh, chữ ký và chỉ số của biên bản, V17 dòng nhập tay của quyết toán, V18 chốt quyết toán (con trỏ của bản tính quyết toán, khoản phát sinh đã lên quyết toán), V19 ngày kết thúc thật của hợp đồng (`ended_on`), V20 số dư mở đầu và cờ `contract.imported` (kế hoạch 2e, việc 1), V21 cờ `handover.supplementary` của biên bản nhận phòng bổ sung (kế hoạch 2e, việc 3), V22 loại tệp `contract-template` với chủ là cơ sở và chỉ mục "một mẫu mỗi cơ sở" (kế hoạch 2e, việc 6). Kế hoạch 2d việc 9 không thêm migration.

Compose (`infra/docker-compose.yml`): container `leasing-service`, `mem_limit: 512m`, healthcheck `/actuator/health`, phụ thuộc PostgreSQL, RabbitMQ, Keycloak, MinIO, bộ thu OTLP. Gateway nhận `BMY_LEASING_URL=http://leasing-service:8102`. Ảnh CI: `ghcr.io/<chủ kho>/bmy-leasing-service` (xem `ci.md`).

## Chạy test

```bash
./mvnw -q -pl services/leasing-service -am verify
```

Cần Docker (Testcontainers: PostgreSQL và RabbitMQ thật). Hiện có `ContextLoadsTest` (1), `OwnerPropertyCopyTest` (13), `UnitCopyTest` (9), `PropertyCopyListenerBindingsTest` (1) và `CopyEndToEndTest` (6) (xem "Bản sao"), `FinanceInvoiceListenerTest` (13) và `FinanceInvoiceListenerBindingsTest` (1) (xem "Trạng thái hóa đơn từ Tài chính"), `DepositSettledListenerTest` (12, xem "Kết thúc hợp đồng khi cọc đã xử lý xong"), các test API của từng mục bên dưới, chạy trên `IntegrationTestBase` (hoặc `LeasingFilesTestBase` khi cần MinIO): `TenantApiTest` (11), `TenantContractEventsTest` (3), `FileApiTest` (18), `ContractAttachmentApiTest` (8), `PropertySettingsApiTest` (8), `FeeApiTest` (11), `ContractDraftApiTest` (20), `FirstInvoicePreviewApiTest` (9), `ActivationApiTest` (20), `ContractChangeApiTest` (23), `OccupancyApiTest` (7), `RepublishApiTest` (4), `PeriodSummaryApiTest` (3), `MeterApiTest` (12), `BillingPeriodApiTest` (6), `PeriodReadingApiTest` (18), `OneOffChargeApiTest` (13), `PeriodOpenerTest` (5), `PeriodCloseApiTest` (21), `PeriodCloseSampleDataTest` (2) và `PeriodCloseNoticeApiTest` (12) (xem "Chốt kỳ"), `RecalculationApiTest` (12) và `AutoRecalculationTest` (19) (xem "Tính lại"), `MoveOutNoticeApiTest` (17, xem "Báo trả phòng"), `HandoverApiTest` (24), `HandoverFilesApiTest` (13, `LeasingFilesTestBase`), `HandoverReadingsApiTest` (17) và `MeterPhotoLockOrderApiTest` (2, `LeasingFilesTestBase`) (xem "Biên bản bàn giao"), `SettlementPreviewApiTest` (15, xem "Xem trước quyết toán và dòng nhập tay"), `SettlementCloseApiTest` (28, xem "Chốt quyết toán"), `OpeningBalanceEventsTest` (7, xem "Số dư mở đầu") và `ContractImportApiTest` (32, xem "Nhập hợp đồng đang chạy"); cùng `ActivationRaceTest` (1, luồng thật), `PeriodCloseRaceTest` (1, kích hoạt đua với chốt kỳ), `SettlementRaceTest` (3, chốt quyết toán đua với chốt kỳ, với chính nó, với hủy báo trả) và `RepublishConsistencyTest` (2, phát lại song song với sửa hợp đồng, với sửa số dư mở đầu); và các lớp test đơn vị Java thuần, không cần Docker: `PaymentScheduleTest` (4), `ProrationTest` (6), `RentCalendarTest` (9) (xem "Lịch đóng tiền"), `ContractEventsTest` (3), `ConstraintsTest` (3), `FirstInvoiceCalculatorTest` (16, xem "Hóa đơn đầu"), `TariffCalculatorTest` (10, xem "Tính từng khoản"), `PeriodCalculatorTest` (22, xem "Hóa đơn kỳ"), `SettlementCalculatorTest` (30, xem "Quyết toán"). Kế hoạch 2e thêm `ImportedContractBillingApiTest` (17, việc 3 và 4, xem "Hợp đồng nhập trong chu kỳ hằng tháng và quyết toán"), `OpeningBalanceApiTest` (28, việc 4, xem "Sửa, hủy số dư mở đầu và phát lại"), các lớp Java thuần `DocxTemplateTest` (61 sau vòng sửa 1 của việc 6), `VietnameseAmountWordsTest` (40) và `ContractTemplateCheckTest` (14 sau vòng sửa 1 của việc 6) (việc 5 và hai vòng sửa của nó, xem "Bộ điền mẫu DOCX và số tiền bằng chữ"); `ContractDocumentApiTest` (27 sau vòng sửa 1, `LeasingFilesTestBase`) và các lớp Java thuần `ContractTemplateFieldsTest` (4), `FillPermitsTest` (3), `FileServiceTemplateConflictTest` (2) (việc 6, xem "Mẫu hợp đồng và sinh tệp hợp đồng"); `HandoverApiTest` lên 24. Mọi số theo lớp ở đoạn này đếm lại từ báo cáo surefire của lần chạy cuối. Tổng 782 test (lần chạy `./mvnw -B -pl services/leasing-service -am clean verify` của vòng sửa 1 kế hoạch 2e việc 6, ngày 2026-12-01; libs/common 139).

`CopyEndToEndTest` kiểm đầu cuối các bảo đảm của bên nhận: sự kiện gửi lại (cùng `eventId`) sau khi dịch vụ khởi động lại chỉ xử lý một lần; sai thứ tự giữ bản mới; phát lại cũ hơn bản sao giữ bản sao; phát lại bằng bản sao vô hại; hàng đợi bị xóa lúc dịch vụ dừng (tin lúc đó mất) được khai lại khi khởi động và dữ liệu về lại nhờ phát lại; tin hỏng sang hàng đợi lỗi, tin sau vẫn được ghi, gauge `bmy.consumer.dlq.depth` = 1. "Khởi động lại" mô hình bằng `RabbitListenerEndpointRegistry.stop()`/`start()` và `RabbitAdmin.initialize()` (việc RabbitAdmin làm khi mở kết nối), không dừng container dùng chung; `@AfterEach` luôn khai lại hàng đợi và chạy lại listener. Viết test mới cần dừng listener hay xóa hàng đợi thì giữ cách dọn đó: ngữ cảnh dùng chung với các lớp test khác. `src/test/resources/application.properties` đặt `bmy.consumer.retry-initial=10ms` để test bên nhận sự kiện (2b) không phải chờ lâu giữa các lần thử lại. Phụ thuộc test gồm `awaitility`.

## Cấu trúc mã

Chia gói theo tầng, như `property-service`. Chỉ tạo gói khi có lớp.

| Gói | Hiện có | Các kế hoạch sau thêm |
|---|---|---|
| `vn.bmy.leasing` | `LeasingServiceApplication` | |
| `listener` | `PropertyCopyListener`, `FinanceInvoiceListener` (trạng thái hóa đơn và "cọc đã xử lý xong" từ Tài chính) | bên nhận sự kiện của Tài chính và Bảo trì (kế hoạch 3, 5) |
| `config` | `MessagingConfig`, `ClockConfig` (bean `Clock` giờ Việt Nam; test thay bằng đồng hồ cố định) | |
| `service` | `PropertyCopyService`, `TenantService`, `FileService`, `PendingFileCleanup`, `PropertySettingsService`, `FeeService`, `ContractService`, `ContractEvents`, `ActivationService`, `ReceivableEvents`, `FirstInvoicePreviewService`, `OccupancyService`, `RepublishService`, `MeterService`, `BillingPeriodService`, `ReadingService`, `BillingPeriodEvents`, `PeriodOpener` (việc định kỳ), `OneOffChargeService`, `PropertyLock` (khóa theo cơ sở), `PeriodInputAssembler`, `PeriodCloseService`, `RecalculationService`, `PeriodSummaryService`, `MoveOutService` (báo trả phòng), `HandoverService` (biên bản bàn giao), `SettlementService`, `SettlementInputAssembler` (xem trước, dòng nhập tay, chốt quyết toán), `ContractDocumentService` (mẫu hợp đồng của cơ sở, sinh tệp hợp đồng), `FillPermits` (giới hạn lượt điền mẫu cùng lúc); Java thuần: `ContractTemplateFields` (danh sách trường và bản đồ giá trị của mẫu hợp đồng), `ContractTemplateCheck` (kiểm mẫu, câu hướng dẫn cho từng lý do), `RentCalendar`, `RentMonth`, `Proration`, `TariffCalculator`, `TariffLine`, `FirstInvoiceCalculator`, `FirstInvoice`, `ClosedPeriods`, `PeriodCalculator`, `PeriodInput`, `PeriodResult`, `SettlementCalculator`, `SettlementInput`, `SettlementResult`, `DocxTemplate` (điền mẫu DOCX), `VietnameseAmountWords` (số tiền bằng chữ) | 2e: nhập dữ liệu cũ |
| `repository` | `OwnerCopyRepository`, `PropertyCopyRepository`, `UnitCopyRepository`, `UnitItemsCopyRepository`, `TenantRepository`, `StoredFileRepository`, `PropertySettingsRepository`, `FeeItemRepository`, `FeeRateRepository`, `ContractRepository`, `BillingPeriodRepository`, `OccupancyRepository`, `OccupancyQueryRepository`, `ReceivableRepository`, `MeterRepository`, `MeterReadingRepository`, `OneOffChargeRepository`, `ContractBillingStateRepository`, `PeriodSummaryRepository` (`JdbcTemplate`, các tổng của màn Chốt kỳ), `HandoverRepository`, `SettlementLineRepository` | |
| `controller` | `PropertyCopyController`, `TenantController`, `FileController`, `PropertySettingsController`, `FeeController`, `ContractController`, `OccupancyController`, `RepublishController`, `MeterController`, `BillingPeriodController`, `OneOffChargeController`, `ReceivableController`, `HandoverController`, `SettlementController`, `ContractTemplateController` | |
| `dto` | bản sao: `OwnerCopyResponse`, `PropertyCopyResponse`, `UnitCopyResponse`; khách: `TenantRequest`, `TenantResponse`, `TenantSummaryResponse`; tệp: `UploadRequest`, `UploadTicketResponse`, `DownloadUrlResponse`, `FileResponse`, `AttachmentRequest`, `AttachmentResponse`; cài đặt và phí: `PaymentScheduleRequest`, `PaymentScheduleResponse`, `PropertySettingsRequest`, `PropertySettingsResponse`, `FeeCreateRequest`, `FeeUpdateRequest`, `FeeEndRequest`, `FeeRateRequest`, `FeeResponse`, `FeeRateResponse`; hợp đồng: `ContractDraftRequest`, `ScheduleRequest`, `OccupantRequest`, `FeeOverrideRequest`, `ContractCancelRequest`, `ContractResponse`, `ContractFeeResponse`, `ContractSummaryResponse`; kích hoạt: `ContractActivateRequest`, `ContractActivationResponse`, `FirstReceivableResponse`; sửa hợp đồng: `ExtendRequest`, `ShortenRequest`, `RentPeriodRequest`, `ContractChangeResponse` (tên cũ `RentPeriodAddedResponse`), `ContractScheduleRequest`, `FeeOverridesRequest`, `OccupantsRequest`, `ResidenceRequest`; báo trả phòng: `MoveOutNoticeRequest` (hủy báo trả dùng `ContractCancelRequest`); lịch phòng: `OccupancyEntryResponse`, `UnitOccupancyResponse`, `AvailabilityResponse`; đồng hồ: `MeterCreateRequest`, `MeterDeactivateRequest`, `MeterResponse`, `MeterReadingResponse`, `MoveInReadingsRequest`, `MoveInReadingsResponse`, `MoveInReadingResponse`; kỳ và chỉ số: `PeriodOpenRequest`, `PeriodResponse`, `PeriodDetailResponse`, `PeriodUnitResponse`, `PeriodMeterResponse`, `PeriodReadingRequest`, `PeriodReadingResponse`, `AnomalyConfirmRequest`, `PeriodCloseRequest`, `PeriodCloseResponse`; khoản phát sinh: `OneOffChargeRequest`, `OneOffChargeResponse`; tính lại: `RecalculateRequest`, `ReceivableResponse`; tóm tắt kỳ: `PeriodSummaryResponse`; quyết toán: `SettlementResponse`, `SettlementLineRequest`, `SettlementLineResponse`, `SettlementCloseRequest`, `SettlementCloseResponse`; mẫu hợp đồng: `ContractTemplateUploadRequest`, `ContractTemplateResponse`, `TemplateFieldResponse` | |
| `entity` | `PaymentSchedule`, `ScheduleKind`, `RentTiming`, `Tenant`, `StoredFile`, `FileStatus`, `FileOwnerType`, `PaymentScheduleColumns` (bốn cột lịch, `@Embeddable` dùng chung), `PropertySettings`, `FeeItem`, `FeeRate`, `FeeTier`, `FeeKind`, `MeterType`, `Contract`, `ContractStatus`, `Occupant`, `RentPeriod`, `ContractFeeOverride`, `FeeOverrideMode`, `ResidenceStatus`, `BillingPeriod`, `PeriodStatus`, `Occupancy`, `Receivable`, `ReceivableLine`, `ReceivableKind`, `Meter`, `MeterReading`, `ReadingKind`, `OneOffCharge`, `OneOffKind`, `ContractBillingState`, `SettlementLine`, `SettlementLineType` | thực thể (2b trở đi) |
| `exception` | `Constraints` (nhận ràng buộc bị vi phạm theo tên; giữ tên các ràng buộc của `settlement_line`), `OccupancyOverlap` (`occupancy_no_overlap` thành 409 `OCCUPANCY_OVERLAP`), `PeriodNotReadyException` và `PeriodNotReadyHandler` (409 `PERIOD_NOT_READY` kèm `errors[]`), `ReadingBelowBaselineException` (400 `READING_DECREASED` khi gom đầu vào bản tính kỳ; chốt kỳ đổi thành một dòng của `PERIOD_NOT_READY`), `SettlementNotReadyException` và `SettlementNotReadyHandler` (409 `SETTLEMENT_NOT_READY` kèm `errors[{code, message}]`), `DocxTemplateException` (mẫu DOCX bị từ chối, `reason()` với 14 mã, `detailKind()` và `detail()` máy đọc được; không có bộ xử lý riêng: `ContractTemplateCheck` đổi thành `TemplateInvalidException`), `TemplateInvalidException` và `TemplateInvalidHandler` (`TEMPLATE_INVALID` kèm `reason`, `fields`; 422 khi tải mẫu, 409 khi sinh tệp) | lỗi riêng (2b trở đi) |

Có `spring-boot-starter-data-jpa` (từ 2b việc 4; `ddl-auto: validate` chỉ kiểm các thực thể đã ánh xạ, `open-in-view: false`) và trình điều khiển PostgreSQL ở phạm vi `compile`. Bản sao dữ liệu của Tài sản vẫn dùng `JdbcTemplate`; thực thể mới dùng JPA, kế thừa `Auditable`, khóa lạc quan `@Version`.

## Bản sao chủ nhà, cơ sở, phòng và đồ đạc (Task 9, Task 10)

Leasing không gọi property-service; nó giữ bản sao dữ liệu cha, cập nhật từ sự kiện (Q-37, Q-45 mục 9).

### Bảng (`V1__property_copies.sql`)

Bốn bảng, mỗi bảng có bốn cột kiểm toán (người ghi luôn là `system`) và một cột `version` cho đúng một loại sự kiện. **Không có khóa ngoại** giữa chúng: tin của con có thể đến trước tin của cha. Task 9 tạo cả bốn; Task 10 bắt đầu ghi `unit_copy` và `unit_items_copy` mà không cần migration mới (hình bảng đã khớp).

`unit_items_copy.items` là mảng JSON `[{"name", "quantity", "condition"}]` (đúng thứ tự trong sự kiện), ghi bằng `EventJson.mapper()`. Danh sách rỗng ghi thành `[]` (không bỏ qua): nghĩa là phòng không còn đồ nào.

| Bảng | Cột chính | Chỉ mục |
|---|---|---|
| `owner_copy` | `id` (khóa), `name`, `kind`, `active`, `version` | |
| `property_copy` | `id`, `owner_id`, `name`, `kind`, `address` (có thể rỗng), `active`, `version` | `property_copy_owner_idx(owner_id)` |
| `unit_copy` | `id`, `property_id`, `owner_id`, `code`, `name`, `kind`, `listed_rent_vnd`, `active`, `version` | `unit_copy_property_idx(property_id, code)` |
| `unit_items_copy` | `unit_id` (khóa), `items` (jsonb), `version` | |

### Hàng đợi và sự kiện nghe

`MessagingConfig.PROPERTY_COPY_QUEUE = "leasing.property-copy"`, khai bằng `ConsumerQueues.declare`, kèm `leasing.property-copy.dlq`. Một hàng đợi cho cả bốn loại (một luồng nhận, ít hàng đợi phải theo dõi). Hàng đợi đã có trên broker được thêm liên kết mới khi dịch vụ khởi động, không cần xóa. Gắn với:

| Routing key | Việc | Phương thức |
|---|---|---|
| `property.owner.upserted.v1` | ghi `owner_copy` | `PropertyCopyService.applyOwner` |
| `property.property.upserted.v1` | ghi `property_copy` | `applyProperty` |
| `property.unit.upserted.v1` | ghi `unit_copy` | `applyUnit` |
| `property.unit-items.replaced.v1` | thay `unit_items_copy` của phòng | `applyUnitItems` |

`PropertyCopyListener.onMessage` đọc phong bì bằng `EventJson.mapper()` và rẽ theo `type` của phong bì (không theo routing key của tin, vì tin phát lại từ hàng đợi lỗi mang routing key khác) qua một bảng `type` → nhánh xử lý, rồi gọi trong `IdempotentConsumer.runOnce(eventId, "leasing.property-copy", ...)` (dấu đã xử lý và lệnh ghi chung một giao dịch). **Thêm routing key vào `MessagingConfig` thì phải thêm nhánh vào bảng đó:** `PropertyCopyListenerBindingsTest` đọc mọi liên kết tới `leasing.property-copy` trong ngữ cảnh và thất bại nếu khóa nào không có nhánh (hoặc nhánh nào không có khóa); không có test này, tin của khóa thiếu nhánh rơi vào "loại lạ", được xác nhận và mất.

**Gỡ một routing key khỏi `MessagingConfig` không gỡ liên kết trên broker.** `RabbitAdmin` chỉ khai thêm, không xóa liên kết đã có: hàng đợi bền `leasing.property-copy` vẫn nhận tin của khóa cũ. Nếu nhánh của khóa đó cũng bị bỏ, tin của nó thành "loại lạ": ghi log `WARN`, được xác nhận và mất. Khi gỡ một khóa, gỡ tay liên kết trên broker (trang quản trị RabbitMQ → Exchanges → `bmy.events` → Bindings → "Unbind" dòng tới `leasing.property-copy`, hoặc `rabbitmqadmin delete binding source=bmy.events destination=leasing.property-copy destination_type=queue properties_key=<khóa>`) cùng lúc triển khai bản mới.

**Phiên bản theo từng cặp (đối tượng, loại sự kiện).** `UnitUpserted` và `UnitItemsReplaced` dùng chung dãy `unit.version` của property-service nhưng mỗi loại so với cột `version` của bảng mình ghi: `unit_copy.version` cho phòng, `unit_items_copy.version` cho đồ đạc. Ví dụ: `UnitUpserted` v2 tới trước `UnitItemsReplaced` v1 thì giữ cả hai; `UnitItemsReplaced` v0 sau v1 bị bỏ dù phòng đang ở v4, `UnitUpserted` v3 sau v4 bị bỏ dù đồ đạc chỉ ở v1.

| Tình huống | Xử lý |
|---|---|
| Sự kiện trùng (cùng `eventId`) | `runOnce` thấy dấu trong `processed_event`, không làm gì (cả sau khi dịch vụ khởi động lại: dấu nằm trong database) |
| Hàng đợi `leasing.property-copy` bị xóa | khai lại khi dịch vụ khởi động (và khi listener kết nối lại: container của Spring AMQP tự gọi `RabbitAdmin.initialize()` khi thấy thiếu hàng đợi); tin gửi lúc không có hàng đợi đã mất, nạp lại bằng "phát lại toàn bộ" của property-service |
| Tin cũ hơn bản đang giữ (`aggregateVersion` nhỏ hơn) | không ghi (số dòng của câu upsert là 0) |
| Cùng số phiên bản (phát lại, hay sự kiện khác cùng số) | ghi đè |
| Tin của con đến trước tin của cha | ghi bình thường; `ownerName` của cơ sở, `propertyName`/`ownerName` của phòng là `null` tới khi cha về (nối trái lúc đọc, không cần phát lại tin của con) |
| Đồ đạc đến trước phòng | ghi `unit_items_copy`; `GET /v1/units/{id}` vẫn 404 tới khi `UnitUpserted` về, rồi trả kèm đồ đạc |
| `UnitItemsReplaced` có `items` rỗng | ghi `[]` (xóa hết đồ) |
| `UnitItemsReplaced` thiếu `items` (`null`) | tin sai dạng: ném lỗi, thử 3 lần rồi sang hàng đợi lỗi; không ghi |
| `type` lạ trên hàng đợi này | log `WARN` "Bỏ qua tin loại lạ ...", bỏ qua, không lỗi, không vào hàng đợi lỗi |
| Tin hỏng (không phải JSON, không có `type`, thân sai dạng) | log `WARN` "Không đọc được tin trên leasing.property-copy (messageId=..., routingKey=...): <tên lớp ngoại lệ>" mỗi lần, ném lỗi; thử 3 lần rồi sang `leasing.property-copy.dlq`; tin sau vẫn được xử lý. Dòng này chỉ có tên lớp ngoại lệ, không có thông điệp: lỗi phân tích JSON chép một mẩu thân tin vào thông điệp |
| Lỗi khi ghi (database chết, vi phạm ràng buộc) | thử 3 lần rồi sang hàng đợi lỗi. Dòng `ERROR` của thư viện ("Bỏ tin sang hàng đợi lỗi ...") chỉ có hàng đợi, `messageId`, routing key và chuỗi tên lớp ngoại lệ kèm `SQLState`, tên ràng buộc; không có "Failing row contains (...)" của PostgreSQL (`OwnerPropertyCopyTest.databaseFailureGoesToDlqWithoutRowDataInLog`) |

So phiên bản nằm trong một câu lệnh, không đọc rồi ghi: `insert ... on conflict (id) do update set ... where <bảng>.version <= excluded.version`. Hai tin song song của cùng đối tượng không vượt nhau; nghĩa giống `VersionGuard.isStale`.

### API

Chỉ `ADMIN`, `STAFF` (chặn mặc định của thư viện); vai trò khác nhận 403 `FORBIDDEN`.

| Đường | Trả về |
|---|---|
| `GET /v1/owners/{id}` | `{id, name, kind, active}` |
| `GET /v1/properties/{id}` | `{id, ownerId, ownerName, name, kind, address, active}`; `ownerName` là `null` khi chưa có bản sao chủ nhà |
| `GET /v1/units/{id}` | `{id, propertyId, propertyName, ownerId, ownerName, code, name, kind, listedRentVnd, active, items: [{name, quantity, condition}]}`; tên cha `null` khi chưa có bản sao cha; `items` rỗng khi chưa có đồ đạc; phòng ngừng dùng vẫn đọc được (`active: false`) |

### Mã lỗi

| `code` | HTTP | Khi nào |
|---|---|---|
| `OWNER_NOT_FOUND` | 404 | "Chưa có chủ nhà này trong dữ liệu Cho thuê" |
| `PROPERTY_NOT_FOUND` | 404 | "Chưa có cơ sở này trong dữ liệu Cho thuê" |
| `UNIT_NOT_FOUND` | 404 | "Chưa có phòng này trong dữ liệu Cho thuê" (cả khi đồ đạc đã về mà phòng chưa) |

Thiếu bản sao có thể do sự kiện chưa tới hoặc property-service chưa có đối tượng đó; dịch vụ ra đời sau nạp dữ liệu bằng "phát lại toàn bộ" của property-service.

## Khách thuê (kế hoạch 2b, việc 4)

Bảng `tenant` (`V2__tenant.sql`): `id`, `full_name`, `phone`, `email`, `id_number`, `date_of_birth`, `nationality`, `search_text`, `version`, bốn cột kiểm toán. `search_text` = tên và điện thoại, chữ thường, bỏ dấu (`đ` thành `d`), tính trong `Tenant.fold` mỗi lần ghi; chỉ mục `tenant_search_idx` (`text_pattern_ops`). Tìm kiếm là `like %q%` (ký tự đại diện của `q` được thoát), nên chỉ mục chưa giúp tìm giữa chuỗi; đủ cho vài trăm khách. Bảng `stored_file` (ảnh giấy tờ): xem mục "Tệp".

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `POST /v1/tenants` | ADMIN, STAFF | `{fullName*, phone, email, idNumber, dateOfBirth, nationality}` → 201 `{id, fullName, phone, email, idNumber, dateOfBirth, nationality, idPhotos, version}` |
| `GET /v1/tenants?q=&page=&size=` | ADMIN, STAFF | trang (`content`, `page`) các `{id, fullName, phone, idPhotoCount}`, xếp theo tên; `size` 1–100, mặc định 20 |
| `GET /v1/tenants/{id}` | ADMIN, STAFF | như bản tạo |
| `PUT /v1/tenants/{id}` | ADMIN, STAFF | thân như tạo, thêm `version*`; lệch phiên bản đang lưu: 409 `CONCURRENT_UPDATE` (so sánh rõ ràng trong `TenantService.update`); không đổi gì thì không ghi, phiên bản giữ nguyên |

Kiểm đầu vào: `fullName` 1–200 ký tự sau khi cắt khoảng trắng; `phone` khớp `^\+?[0-9]{8,15}$` sau khi bỏ khoảng trắng, dấu chấm, gạch (lưu bản đã bỏ); `email` đúng dạng; `dateOfBirth` trong quá khứ. Chuỗi rỗng của trường tùy chọn lưu là null. `TENANT_NOT_FOUND` (404). Khách đang đứng tên hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN` mà yêu cầu sửa bỏ trống cả điện thoại lẫn email: 409 `TENANT_CONTACT_REQUIRED`, "Khách đang đứng tên hợp đồng còn hiệu lực nên phải có số điện thoại hoặc email." (Q-52, cùng điều kiện với lúc kích hoạt; khách chỉ có hợp đồng nháp thì được; kiểm sau so phiên bản, trước khi ghi). `idPhotos` là các ảnh `ATTACHED` `[{fileId, sizeBytes, contentType}]` và `idPhotoCount` là số ảnh đó (ảnh `PENDING` không tính); xem mục "Tệp". Sửa tên, điện thoại hay email của khách thì phát lại `ContractUpserted` cho các hợp đồng của khách: xem gạch đầu dòng "Sửa khách thuê" ở mục "Sửa hợp đồng đang chạy", phần "Khóa, phiên bản, sự kiện". Thân yêu cầu không vào log (`TenantApiTest.createdTenantIsNotInAnyLogLine`).

## Tệp (kế hoạch 2b, việc 5)

Ảnh giấy tờ của khách (Q-43, Q-44). Dịch vụ không tự gọi S3: mọi thứ đi qua `FileStorage` và `UploadPolicy` của `libs/common` (xem `libs-common.md`, mục "Lưu tệp"). Cấu hình `bmy.files.*` ở `application.yml` (bảng ở mục "Cấu hình"); Docker Compose đặt `BMY_FILES_*` và chờ MinIO. Test không dùng kho (lớp kế thừa thẳng `IntegrationTestBase`) lấy cấu hình hợp lệ nhưng trỏ tới địa chỉ không ai nghe từ `src/test/resources/application.properties`: lúc khởi động không gọi kho nên đủ chạy.

**Bảng `stored_file`** (`V3__stored_file.sql`): `id`, `object_key` (duy nhất), `kind` (`id-photo` | `contract-file`), `owner_type` (`TENANT` | `CONTRACT`), `owner_id` (không có khóa ngoại vì trỏ tới hai bảng), `label` (`SIGNED_CONTRACT` | `APPENDIX` | `OTHER`, dành cho tệp hợp đồng ở việc 11), `content_type`, `size_bytes`, `status` (`PENDING` | `ATTACHED`), `attached_at`, bốn cột kiểm toán; chỉ mục `(owner_type, owner_id)` và `(status, created_at)`. `content_type` lưu là kiểu đã chuẩn hóa mà thư viện ký.

**Luồng:** (1) giao diện xin đường, dịch vụ kiểm khách tồn tại, `UploadPolicy.check`, giới hạn 6 ảnh (đếm tệp `ATTACHED` cộng tệp `PENDING` có `created_at` trong vòng `bmy.files.upload-ttl`, mặc định 15 phút, tính theo bean `Clock`: ảnh chờ đã quá hạn đường tải lên không tải xong được nữa nên không khóa việc xin đường mới, Q-54), sinh khóa `leasing/id-photo/<uuid>` (không có dữ liệu cá nhân), lưu bản ghi `PENDING`, ký; (2) giao diện `PUT` tới `url` với mọi mục của `headers` trừ `content-length`; (3) giao diện báo xong: `stat` trên kho, khớp kích thước và kiểu thì `ATTACHED`; (4) tải xuống qua đường ký có hạn (`download-ttl`, mặc định 10 phút).

| Đường | Quyền | Kết quả |
|---|---|---|
| `POST /v1/tenants/{id}/id-photos` | ADMIN, STAFF | thân `{contentType, sizeBytes}` → 201 `{fileId, url, headers, expiresAt}` |
| `POST /v1/files/{fileId}/complete` | ADMIN, STAFF | 200 `{fileId, sizeBytes, contentType}`; gọi lần hai khi đã `ATTACHED` vẫn 200, không đổi gì |
| `GET /v1/files/{fileId}/download-url` | ADMIN, STAFF | 200 `{url, expiresAt}`; chỉ tệp `ATTACHED` |
| `DELETE /v1/files/{fileId}` | ADMIN, STAFF | 204; khóa dòng tệp, xóa bản ghi rồi xóa tệp trên kho, trong một giao dịch (kho lỗi thì bản ghi còn nguyên). Tệp `contract-file` của hợp đồng không còn `DRAFT` chỉ ADMIN xóa được: STAFF nhận 403 `FORBIDDEN` (Q-53; controller truyền cờ `admin` vào `FileService.delete(fileId, admin)`). Ảnh giấy tờ và tệp của hợp đồng nháp: cả hai vai trò. Mỗi lần xóa ghi một dòng `INFO` "Xóa tệp {fileId} loại {kind} của {ownerType} {ownerId} bởi {userId}" (`CurrentUser.id()`), không có tên tệp, nhãn, khóa kho hay dữ liệu cá nhân |

Mã lỗi: `TENANT_NOT_FOUND` (404), `FILE_NOT_FOUND` (404), `FILE_NOT_UPLOADED` (409, kho chưa có tệp; bản ghi vẫn `PENDING`), `FILE_MISMATCH` (409, khác kích thước hay kiểu: tệp bị xóa khỏi kho, bản ghi giữ `PENDING`, phải xin đường mới), `FILE_NOT_READY` (409, tải xuống tệp `PENDING`), `FILE_LIMIT_REACHED` (409, đủ 6 ảnh đã gắn hoặc còn hạn tải lên), `FORBIDDEN` (403, xóa tệp của hợp đồng đã kích hoạt khi không phải quản trị), cùng `FILE_KIND_UNKNOWN`, `FILE_TYPE_NOT_ALLOWED`, `FILE_SIZE_INVALID`, `FILE_TOO_LARGE` (400, từ `UploadPolicy`; kiểm trước khi tạo bản ghi). Đường tải xuống không được ghi vào log (`downloadUrlNeverLogged`); thân trả về không vào log vì dịch vụ không log thân.

`TenantResponse.idPhotos` và `TenantSummaryResponse.idPhotoCount` chỉ tính tệp `ATTACHED` (đếm gộp một truy vấn cho cả trang danh sách).

**`PendingFileCleanup`:** `@Scheduled` theo `bmy.leasing.pending-file-cleanup-cron` (mặc định `0 15 4 * * *`, giờ `Asia/Ho_Chi_Minh`) xóa bản ghi `PENDING` có `created_at` quá 24 giờ cùng tệp trên kho. Danh sách đọc đầu lượt chỉ là ứng viên; mỗi tệp được xử lý trong một giao dịch riêng (`TransactionTemplate`): khóa dòng và đọc lại bằng `StoredFileRepository.findStalePendingForUpdate` (`for update`, điều kiện còn `PENDING` và quá hạn), không còn thì bỏ qua; còn thì xóa tệp trên kho rồi xóa bản ghi và xác nhận. Kho lỗi ở tệp nào thì giao dịch đó quay lại, bản ghi còn cho lượt sau, ghi `WARN` qua `SafeExceptions`. `FileService.complete` và `FileService.delete` cũng khóa dòng tệp (`findForUpdate`), nên chạy lần lượt với lượt dọn: tệp vừa được báo xong (`ATTACHED`) thì lượt dọn đọc lại thấy không còn `PENDING` và bỏ qua, nên bản ghi `ATTACHED` không bao giờ bị dọn (`cleanupSkipsFileAttachedAfterItsListWasRead`); tệp đã bị dọn thì báo xong nhận 404 `FILE_NOT_FOUND`. `runOnce(Instant now)` trả số bản ghi đã xóa.

**Điểm mở rộng:** `FileService.requestUpload` nhận `ownerType`, `kind`, `label`; bốn chủ thể có đường: `TENANT`/`id-photo` (ở trên), `CONTRACT`/`contract-file` (mục "Tệp đính kèm của hợp đồng và lịch phòng"), `METER_READING`/`meter-photo` (mục "Đồng hồ và lần đọc"; `complete` gắn ảnh vào lần đọc và thay ảnh cũ) và `HANDOVER`/`handover-photo`, `handover-signature` (mục "Biên bản bàn giao", kế hoạch 2d việc 4: giới hạn 60 ảnh mỗi biên bản, `label` là khu vực; `complete` gắn chữ ký vào biên bản và thay chữ ký cũ), và `PROPERTY`/`contract-template` (mục "Mẫu hợp đồng và sinh tệp hợp đồng", kế hoạch 2e việc 6: chỉ quản trị tải lên, báo xong, xóa; `complete` lấy khóa cơ sở, đọc và kiểm tệp, thay mẫu cũ; `V22__contract_template.sql` nới lại ba ràng buộc dưới đây, thêm `stored_file_template_owner_ck` và chỉ mục `stored_file_contract_template_uq`). `FileService.complete(fileId, admin)` nhận cờ quản trị từ bộ điều khiển (từ việc 6). `V16__handover_files_readings.sql` nới ba ràng buộc có tên của `stored_file` bằng cách bỏ rồi thêm lại: `stored_file_kind_check`, `stored_file_owner_type_check` và `stored_file_label_check` (nhãn tệp hợp đồng như cũ; ảnh biên bản bắt buộc có nhãn 1 đến 100 ký tự).

**Test:** `FileApiTest` (18 test, gồm `expiredPendingUploadsDoNotCountTowardLimit`; MinIO thật qua `LeasingFilesTestBase`: một container tĩnh cho cả JVM, `@DynamicPropertySource` đặt `bmy.files.*`; lớp này có Spring context riêng, không tắt `spring.test.context.cache.pause`).

## Cài đặt cơ sở và cấu hình phí (kế hoạch 2b, việc 6)

Migration `V4__settings_fee.sql` (V2, V3 đã dùng cho khách và tệp).

| Bảng | Cột chính | Ràng buộc |
|---|---|---|
| `property_settings` | `property_id` (khóa, không khóa ngoại sang `property_copy`), `reading_day`, `schedule_kind`, `due_day`, `rent_timing`, `issue_day`, `version`, kiểm toán | `reading_day` và `issue_day` 1–28; `property_settings_schedule_ck`: `FIXED_DAY` đi với `due_day` 0–28, `START_DAY` với `due_day` null, `rent_timing` là `PREPAID`/`POSTPAID` |
| `fee_item` | `id`, `property_id`, `name`, `kind`, `meter_type`, `default_quantity`, `ended_on`, `version`, kiểm toán | `fee_item_name_uq`: duy nhất `(property_id, lower(name))` trong khoản chưa ngừng (`ended_on` null); hai kiểu theo đồng hồ bắt buộc có `meter_type`, kiểu khác thì null |
| `fee_rate` | `id`, `fee_item_id`, `effective_from`, `unit_price_vnd`, `tiers` (jsonb: `[{"upTo":100,"priceVnd":2000},...,{"upTo":null,"priceVnd":3000}]`), kiểm toán; từ `V5`: `contract_fee_override_id` | duy nhất `(fee_item_id, effective_from)`; đúng một trong `unit_price_vnd`, `tiers` có giá trị; từ `V5`: `fee_item_id` nới thành có thể null, `fee_rate_owner_ck` (đúng một trong `fee_item_id`, `contract_fee_override_id`), `fee_rate_override_date_uq` (duy nhất `(contract_fee_override_id, effective_from)`) |

Việc 7 (`V5__contract.sql`) cho `fee_rate` chứa cả đơn giá ghi đè của hợp đồng (xem "Hợp đồng nháp"). `FeeService.list`, `ratesOf`, `rateAt` chỉ đọc theo `fee_item_id`, nên không thấy đơn giá ghi đè. Bốn cột lịch của `property_settings` ánh xạ qua `PaymentScheduleColumns` (`@Embeddable`), dùng lại cho hợp đồng. Đơn giá không sửa, chỉ thêm bản mới.

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `GET /v1/properties/{id}/settings` | ADMIN, STAFF | `{propertyId, readingDay, schedule:{kind, dueDay, timing, issueDay}, isDefault, version}`; chưa có dòng: mặc định (đọc ngày 25, `PaymentSchedule.DEFAULT`), `isDefault: true`, `version` null, không ghi |
| `PUT /v1/properties/{id}/settings` | ADMIN | `{readingDay*, schedule*, version}`; `version` bỏ trống khi chưa có dòng, bắt buộc khi đã có (thiếu: 400; lệch: 409 `CONCURRENT_UPDATE`); không đổi gì thì không ghi |
| `GET /v1/properties/{id}/fees?includeEnded=` | ADMIN, STAFF | danh sách `{id, propertyId, name, kind, meterType, defaultQuantity, endedOn, version, currentRate, rates}` theo tên; `currentRate` là giá hiệu lực hôm nay (giờ Việt Nam, bean `Clock`), null nếu chưa có; `rates` cũ đến mới |
| `POST /v1/properties/{id}/fees` | ADMIN | `{name*, kind*, meterType, defaultQuantity, rate*:{effectiveFrom*, unitPriceVnd \| tiers}}` → 201 |
| `PUT /v1/fees/{id}` | ADMIN | `{name*, defaultQuantity*, version*}`; không đổi `kind`; số lượng chỉ đổi với `FIXED` (Q-15) |
| `POST /v1/fees/{id}/rates` | ADMIN | `{effectiveFrom*, unitPriceVnd \| tiers}` → 201 |
| `POST /v1/fees/{id}/end` | ADMIN | `{endedOn*, version*}` (Q-17) |

Cơ sở phải có trong `property_copy` (404 `PROPERTY_NOT_FOUND`, kể cả `GET`). `FeeService.rateAt(feeItemId, d)`: đơn giá có `effective_from` lớn nhất không sau `d`, rỗng nếu chưa có (Q-17). Danh sách mặc định ẩn khoản đã ngừng, nghĩa là `ended_on` không sau hôm nay (giờ Việt Nam, bean `Clock`); khoản sẽ ngừng vào ngày sau vẫn hiện như đang áp dụng và mang `endedOn` (R7, Q-17); `includeEnded=true` hiện tất cả. Khoản đã có `ended_on` (kể cả ngày tương lai) không sửa, không thêm giá, không ngừng lại được (409 `FEE_ENDED`) và không tính vào tên trùng (chỉ mục `fee_item_name_uq` có điều kiện `ended_on is null`). Vi phạm ràng buộc được nhận bằng tên ràng buộc (`vn.bmy.leasing.exception.Constraints`: `fee_item_name_uq` thành `FEE_NAME_DUPLICATE`, `fee_rate_date_uq` thành `FEE_RATE_DATE_DUPLICATE`, `property_settings_pkey` thành `CONCURRENT_UPDATE`); ràng buộc khác được ném lại, không đội lốt mã trùng. Kiểu bậc thang cần `tiers` (ít nhất một bậc, `upTo` dương tăng dần, chỉ bậc cuối `upTo` null, giá mỗi bậc > 0); kiểu khác cần `unitPriceVnd` ≥ 0 và không có `tiers`.

Mã lỗi: `PROPERTY_NOT_FOUND` (404), `FEE_NOT_FOUND` (404), `FEE_NAME_DUPLICATE` (409), `FEE_RATE_DATE_DUPLICATE` (409), `FEE_ENDED` (409), `CONCURRENT_UPDATE` (409), `SCHEDULE_INVALID` (400, kèm các tổ hợp được phép), `FEE_RATE_INVALID` (400), `FEE_KIND_INVALID` (400, thiếu hoặc thừa `meterType` so với `kind`), `VALIDATION_FAILED` (400, ví dụ `readingDay` ngoài 1–28).

## Hợp đồng nháp (kế hoạch 2b, việc 7)

Bản thiết kế 7.2, 7.2b, 7.3; Q-01, Q-02, Q-17, Q-34, Q-39, Q-41, Q-44. Nháp chưa giữ chỗ trên lịch phòng, không kiểm chồng ngày với hợp đồng khác (hai nháp cùng phòng cùng ngày đều được), chưa có bản tính; nhưng mỗi lần tạo, sửa, hủy đều phát `ContractUpserted`. Kích hoạt: mục "Kích hoạt" (việc 9). Gia hạn, rút ngắn, thêm giai đoạn giá, sửa lịch và phí của hợp đồng đang chạy, người ở cùng, tạm trú: mục "Sửa hợp đồng đang chạy" (việc 10).

### Bảng (`V5__contract.sql`)

| Bảng | Cột chính | Ràng buộc |
|---|---|---|
| `contract` | `id`, `unit_id`, `property_id`, `owner_id`, `tenant_id` (khóa ngoại sang `tenant`), `status`, `start_date`, `end_date` (null: không thời hạn), `move_out_date`, `notice_given_on` (V14, mục "Báo trả phòng"), `ended_on` (V19, mục "Kết thúc hợp đồng khi cọc đã xử lý xong"), `deposit_vnd`, bốn cột lịch (`schedule_kind`, `due_day`, `rent_timing`, `issue_day`), `schedule_customized`, `fees_customized`, `residence_status` (mặc định `NOT_REGISTERED`), `residence_registered_on`, `activated_at`, `version`, kiểm toán | `contract_schedule_ck` (như `property_settings_schedule_ck`), `issue_day` 1–28, `contract_dates_ck` (`end_date` null hoặc không trước `start_date`), `deposit_vnd >= 0`, `status` và `residence_status` trong danh sách enum; chỉ mục `(unit_id)`, `(tenant_id)`, `(property_id, status)` |
| `contract_occupant` | `id`, `contract_id` (xóa theo hợp đồng), `full_name`, `id_number`, `relation`, `position`, kiểm toán | |
| `rent_period` | `id`, `contract_id` (xóa theo hợp đồng), `effective_from`, `rent_vnd` (> 0), kiểm toán | `rent_period_date_uq` duy nhất `(contract_id, effective_from)` |
| `contract_fee_override` | `id`, `contract_id` (xóa theo hợp đồng), `fee_item_id` (khóa ngoại sang `fee_item`), `mode` (`OVERRIDE` \| `EXCLUDED`), `quantity` (≥ 0), kiểm toán | `contract_fee_override_uq` duy nhất `(contract_id, fee_item_id)`; `EXCLUDED` thì `quantity` null |

`unit_id`, `property_id`, `owner_id` không có khóa ngoại (bản sao của Tài sản không có khóa ngoại, Q-45 mục 9); chúng được chép từ `unit_copy` lúc tạo và mỗi lần sửa nháp. Đơn giá ghi đè nằm ở `fee_rate.contract_fee_override_id` (xóa theo ghi đè), có ngày hiệu lực (Q-17); xem bảng `fee_rate` ở mục trên. Mọi bảng con kế thừa `Auditable`.

**Thực thể:** `Contract` (`@Version`, ba bộ sưu tập `mappedBy`: `occupants` theo `position`, `rentPeriods` theo ngày, `feeOverrides`; lịch qua `PaymentScheduleColumns`), `Occupant`, `RentPeriod`, `ContractFeeOverride` (bộ sưu tập một chiều `rates` → `FeeRate` qua cột `contract_fee_override_id`). Enum `ContractStatus` (`DRAFT`, `ACTIVE`, `NOTICE_GIVEN`, `DEPOSIT_PENDING`, `ENDED`, `CANCELLED`), `ResidenceStatus`, `FeeOverrideMode`. `Occupant.Value.toString()` không in số giấy tờ.

### API

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `POST /v1/contracts` | ADMIN, STAFF | `{unitId*, tenantId*, startDate*, endDate, rentVnd*, depositVnd, occupants[{fullName*, idNumber, relation}], schedule{kind*, dueDay, timing*, issueDay}, feeOverrides[{feeItemId*, mode*, quantity, rates[{effectiveFrom*, unitPriceVnd \| tiers}]}]}` → 201 hợp đồng đầy đủ |
| `PUT /v1/contracts/{id}` | ADMIN, STAFF | cùng thân, thêm `version*`; thay toàn bộ nội dung nháp |
| `POST /v1/contracts/{id}/cancel` | ADMIN, STAFF | `{version*}` → nháp sang `CANCELLED` |
| `GET /v1/contracts/{id}` | ADMIN, STAFF | hợp đồng đầy đủ (dưới đây) |
| `GET /v1/contracts?propertyId=&status=&q=&page=&size=` | ADMIN, STAFF | trang (`content`, `page`) các `{id, unitId, unitCode, unitName, propertyId, tenantId, tenantName, status, startDate, endDate, rentVnd, depositVnd, version}`; mới bắt đầu sau lên trước; `size` 1–100, mặc định 20 |

Hợp đồng đầy đủ: `{id, status, unit{id, code, name}, propertyId, ownerId, tenant{id, fullName, phone}, startDate, endDate, moveOutDate, noticeGivenOn, endedOn, depositVnd, rentPeriods[{effectiveFrom, rentVnd}], occupants[{fullName, idNumber, relation}], schedule{kind, dueDay, timing, issueDay}, scheduleCustomized, feesCustomized, imported, openingBalance, fees[...], residence{status, registeredOn}, activatedAt, version}`; `openingBalance` chỉ có ở hợp đồng nhập (xem "Nhập hợp đồng đang chạy"), hợp đồng thường là `null`. Khách chỉ có tên và điện thoại; số giấy tờ, ngày sinh của khách xem ở `/v1/tenants/{id}`. `unit.code`, `unit.name` từ bản sao phòng (null nếu bản sao không còn). `fees`: mỗi khoản đang áp dụng của cơ sở (chưa ngừng tính đến hôm nay, R7) là `{feeItemId, name, kind, meterType, quantity, rate, overridden, excluded, overrideRates}`; `quantity` chỉ với kiểu `FIXED` (của ghi đè nếu có, không thì mặc định của khoản); `rate` là đơn giá hiệu lực tại ngày bắt đầu hợp đồng hoặc hôm nay, ngày nào sau hơn: đơn giá ghi đè nếu đã có hiệu lực, không thì của cơ sở. Danh sách tìm (`q`) theo tên hoặc điện thoại của khách đứng tên, không dấu, không phân biệt hoa thường; `rentVnd` là giá áp dụng hôm nay (hoặc giá đầu nếu chưa bắt đầu).

### Quy tắc

- **Cọc:** `depositVnd` bỏ trống thì bằng `rentVnd` (7.2), cả khi sửa.
- **Lịch (Q-01, Q-02):** `schedule` bỏ trống thì chép lịch mặc định của cơ sở (dòng `property_settings`; chưa có dòng, hay bản sao cơ sở chưa về, thì `PaymentSchedule.DEFAULT`), `scheduleCustomized = false`. Có gửi thì `scheduleCustomized` = lịch khác bộ mặc định (gửi đúng bộ mặc định vẫn là `false`). `START_DAY` mà không gửi `issueDay` thì lấy `PaymentSchedule.suggestedIssueDay(startDate)` (bắt đầu 16/12 → phát hành ngày 7); `FIXED_DAY` phải gửi `issueDay`. Tổ hợp sai: 400 `SCHEDULE_INVALID`. Không lưu "ngày bắt đầu" riêng cho lịch `START_DAY`: ai dựng `RentCalendar` thì truyền `startDate` của hợp đồng.
- **Giá thuê:** `rentVnd` thành giai đoạn giá duy nhất của nháp, từ `startDate`; sửa nháp đổi `startDate` thì giai đoạn dời theo (sửa tại chỗ, không thêm dòng). `ContractService.rentAt(c, d)`: giá của giai đoạn có ngày áp dụng lớn nhất không sau `d` (ném `IllegalArgumentException` nếu `d` trước giai đoạn đầu).
- **Phòng, khách:** phòng phải có trong `unit_copy` (404 `UNIT_NOT_FOUND`) và đang dùng (409 `UNIT_INACTIVE`); khách phải có (404 `TENANT_NOT_FOUND`); dòng khách được tải bằng `TenantRepository.findForShare` (`select ... for share`, tới hết giao dịch) nên nháp tạo hoặc sửa không chạy song song với lượt sửa khách (lượt sửa ghi dòng khách, phải chờ) và sự kiện của nháp mang đúng tên, điện thoại, email vừa khóa. `endDate` trước `startDate`: 400 `VALIDATION_FAILED`.
- **Ghi đè phí:** `feeItemId` phải thuộc cơ sở của phòng và chưa ngừng tính đến hôm nay (`ended_on` null hoặc sau hôm nay, R7), không thì 400 `FEE_NOT_IN_PROPERTY`. 400 `FEE_OVERRIDE_INVALID` khi: một khoản xuất hiện hai lần; `EXCLUDED` mà gửi `quantity` hay `rates`; `OVERRIDE` mà không gửi gì; `quantity` cho khoản không phải `FIXED`; hai đơn giá cùng ngày hiệu lực. Đơn giá sai dạng của kiểu tính: 400 `FEE_RATE_INVALID` (cùng luật với đơn giá của cơ sở, `FeeService.validateRate`). `feesCustomized` = có ít nhất một ghi đè. Đổi ghi đè thì thay cả danh sách (dòng cũ và đơn giá của nó bị xóa, kể cả khi chỉ đổi một khoản): chỉ đúng với nháp; hợp đồng đang chạy giữ lịch sử đơn giá (mục "Sửa hợp đồng đang chạy").
- **Phiên bản (Q-41):** sửa và hủy nhận `version`; lệch bản đang lưu: 409 `CONCURRENT_UPDATE` (so sánh rõ ràng). Không phải nháp: 409 `CONTRACT_NOT_DRAFT` (kiểm sau phiên bản). Không có: 404 `CONTRACT_NOT_FOUND`. Sửa mà không đổi gì: 200, không ghi, không sự kiện, phiên bản giữ nguyên.

### Sự kiện và phiên bản

Mỗi lần tạo, sửa có đổi, hủy: phiên bản tăng đúng 1 (nháp mới là 0) và `ContractEvents.publish` ghi đúng một `ContractUpserted` (`leasing.contract.upserted.v1`, `aggregateId` = mã hợp đồng, `aggregateVersion` = `contract.version` sau flush) vào bảng chờ gửi trong cùng giao dịch. `ContractEvents` là nơi duy nhất dựng thân tin: `tenant{tenantId, fullName, phone, email}`, `occupantCount` = 1 + số người ở cùng, `residence{status, registeredOn}`; không có số giấy tờ, ngày sinh, quốc tịch của khách, không có tên hay số giấy tờ của người ở cùng (Q-44; `eventsCarryNoIdNumberOrBirthDate`, `ContractEventsTest`).

Thay đổi chỉ ở bảng con (người ở cùng, giai đoạn giá, nội dung ghi đè) không làm dòng hợp đồng bẩn, nên `updateDraft` ép tăng phiên bản bằng `PESSIMISTIC_FORCE_INCREMENT` chỉ khi dòng hợp đồng không đổi (bẩn mà ép thì tăng 2). Dùng khóa bi quan như `UnitService.replaceItems` của property-service, không dùng `OPTIMISTIC_FORCE_INCREMENT` như kế hoạch ghi: bản lạc quan chỉ tăng lúc xác nhận giao dịch, nên lúc ghi sự kiện `getVersion()` còn là số cũ. Đổi ghi đè phí cần một lần flush giữa chừng (xóa dòng cũ trước khi chèn dòng mới, vì ràng buộc `(contract_id, fee_item_id)` và Hibernate mặc định xóa sau chèn); cờ `feesCustomized` và các cột khác được đặt trước lần flush đó để dòng hợp đồng chỉ ghi một lần (`ownAndChildChangesTogetherBumpVersionByExactlyOne`).

Mã lỗi mới: `CONTRACT_NOT_FOUND` (404), `CONTRACT_NOT_DRAFT` (409), `UNIT_INACTIVE` (409), `FEE_NOT_IN_PROPERTY` (400), `FEE_OVERRIDE_INVALID` (400); dùng lại `UNIT_NOT_FOUND`, `TENANT_NOT_FOUND`, `SCHEDULE_INVALID`, `FEE_RATE_INVALID`, `CONCURRENT_UPDATE`, `VALIDATION_FAILED`.

**Test:** `ContractDraftApiTest` (20 test, đồng hồ cố định 04/12/2026 10:30): mọi trường hợp trên, đọc sự kiện qua `relay.relayOnce()` và `TestQueue` (khẳng định trên JSON đã phân tích). Lớp này xóa `contract` cả trước và sau mỗi test, vì `TenantApiTest`, `FileApiTest`, `FeeApiTest` xóa `tenant`, `fee_item` mà khóa ngoại của hợp đồng chặn. `ContractEventsTest` (3, Java thuần): thân tin và số người.

## Lịch đóng tiền (kế hoạch 2b, việc 3)

Lõi ngày và tiền của mọi phép tính hóa đơn: Java thuần, không Spring, không database. Nguồn: Q-01…Q-04 và Q-11 của `docs/superpowers/specs/2026-11-29-quyet-dinh-truoc-ke-hoach-2.md`.

### `PaymentSchedule` (gói `entity`)

`record PaymentSchedule(ScheduleKind kind, Integer dueDay, RentTiming timing, int issueDay)`; hàm dựng ném `IllegalArgumentException` khi sai:

| Trường | Giá trị hợp lệ |
|---|---|
| `kind` | `FIXED_DAY` (ngày cố định, tháng tiền thuê là tháng dương lịch) hoặc `START_DAY` (theo ngày bắt đầu); bắt buộc |
| `dueDay` | `FIXED_DAY`: 1–28, hoặc `0` (`END_OF_MONTH`) = ngày cuối tháng. `START_DAY`: phải là `null` |
| `timing` | `PREPAID` hoặc `POSTPAID`; bắt buộc |
| `issueDay` | 1–28, cho cả hai kiểu (Q-02: lưu ngày phát hành, không lưu "số ngày trước hạn") |

`PaymentSchedule.DEFAULT` = ngày cố định, ngày 5, trả trước, phát hành ngày 26. `suggestedIssueDay(start)`: ngày bắt đầu − 9, nhỏ hơn 1 thì cộng 28, ngày 29–31 tính như 28 (bắt đầu 16 → 7; 5 → 24; 31 → 19). Chỉ là đề xuất cho giao diện khi chọn `START_DAY`.

### Bốn tổ hợp (Q-01)

| Kiểu lịch | Trả | Tháng tiền thuê | Hạn đóng của tháng `m` |
|---|---|---|---|
| `FIXED_DAY` | `PREPAID` | tháng dương lịch | ngày `dueDay` đầu tiên không trước `m.from` (tức ngày `dueDay` của chính tháng đó) |
| `FIXED_DAY` | `POSTPAID` | tháng dương lịch | ngày `dueDay` đầu tiên sau `m.to` (tức ngày `dueDay` của tháng sau) |
| `START_DAY` | `PREPAID` | `start + k tháng` … `start + (k+1) tháng − 1 ngày` | `m.from` |
| `START_DAY` | `POSTPAID` | như trên | `next(m).from` |

Với `START_DAY`, tháng thứ k luôn tính từ ngày bắt đầu gốc (`start.plusMonths(k)`, không cộng nối tiếp), tháng thiếu ngày thì lấy ngày cuối tháng (Q-03). Bắt đầu 31/01/2027: 31/01–27/02, 28/02–30/03, 31/03–29/04, 30/04–30/05, 31/05–29/06; hạn trả trước 31/01, 28/02, 31/03, 30/04, 31/05. Không tháng nào mất, không tháng nào có hai hạn.

### `RentCalendar` (gói `service`)

`new RentCalendar(schedule, contractStart)`:

- `monthContaining(d)`: tháng tiền thuê chứa `d`, kiểu `RentMonth(index, from, to)`; `index` = 0 cho tháng chứa ngày bắt đầu, tăng một mỗi tháng (âm với ngày trước đó). `RentMonth.days()` đếm cả hai đầu.
- `next(m)`: tháng tiền thuê kế tiếp (`next(m).from == m.to + 1`).
- `dueDateFor(m)`, `issueDateFor(due)`, `periodMonthFor(issue, readingDay)` (tĩnh): ba bước ánh xạ của Q-04.

### Ba bước ánh xạ (Q-04)

1. **Tháng tiền thuê → hạn đóng** (`dueDateFor`): theo bảng bốn tổ hợp.
2. **Hạn đóng → ngày phát hành** (`issueDateFor`): ngày gần nhất mang số `issueDay`, không sau hạn. Hạn 05/03/2027, phát hành ngày 26 → 26/02/2027.
3. **Ngày phát hành → kỳ** (`periodMonthFor`): tháng của kỳ có ngày đọc gần nhất không sau ngày phát hành (`readingDay` 1–28). Phát hành 07/12, đọc ngày 25 → kỳ 2026-11; 25/11 → 2026-11; 24/11 → 2026-10.

Ví dụ (kỳ 11, đọc 25/11):

| Lịch | Tháng tiền thuê | Hạn | Phát hành | Kỳ |
|---|---|---|---|---|
| Mặc định (ngày 5, trả trước, phát hành 26) | 01/12–31/12 | 05/12 | 26/11 | 2026-11 |
| Ngày 5, trả sau, phát hành 26 | 01/11–30/11 | 05/12 | 26/11 | 2026-11 |
| Theo ngày bắt đầu 16, trả trước, phát hành 7 | 16/12–15/01 | 16/12 | 07/12 | 2026-11 |

### `Proration` (gói `service`, Q-11)

- `prorate(monthlyVnd, days, daysInMonth)` = `monthlyVnd × days ÷ daysInMonth`, nhân trước chia sau, làm tròn một lần ở phép chia, nửa lên: tính `(monthly × days × 2 + dim) ÷ (2 × dim)` trên `long` với `Math.multiplyExact`/`addExact`, tràn thì tính lại bằng `BigInteger`. `days == daysInMonth` trả đúng `monthlyVnd`. Ném `IllegalArgumentException` khi `days` < 1 hoặc > `daysInMonth`, `daysInMonth` < 1, hay tiền âm. "Tháng" là tháng dương lịch, hoặc tháng tiền thuê (`RentMonth.days()`) với `START_DAY`.
- `daysInclusive(from, to)`: số ngày đếm cả hai đầu; `to` trước `from` thì ném `IllegalArgumentException`.
- Ví dụ: 7 000 000 × 22 ÷ 31 = 4 967 742 (P.401); 6 500 000 × 15 ÷ 30 = 3 250 000 (P.304); 6 000 000 × 14 ÷ 28 = 3 000 000; 300 000 × 10 ÷ 31 = 96 774.

## Tính từng khoản (kế hoạch 2c, việc 3)

`TariffCalculator` và `TariffLine(description, quantity, unitPriceVnd, amountVnd)` (gói `service`, Java thuần): bản thiết kế 7.3; Q-11, Q-15, Q-16. Đơn giá được chọn theo ngày hiệu lực (Q-17) ở lớp gọi, bộ tính chỉ nhận đơn giá đã chọn.

- `tiered(label, usage, tiers)`: mỗi bậc có lượng dùng lớn hơn 0 thành một dòng `"<label> bậc n (từ–đến)"`, bậc cuối mở ghi `"(trên <mức bậc trước>)"`. Bậc 1 ghi từ 0, các bậc sau ghi từ mức bậc trước + 1 (đúng bảng mẫu: 0–100, 101–200, trên 200). `quantity` là lượng dùng trong bậc, `unitPriceVnd` giá bậc. Ngưỡng không chia theo ngày. Lượng 0 thì danh sách rỗng. `FeeTier.upTo` là mức tối đa cộng dồn (100, 200, null), như `FeeService` kiểm.
- `flat(label, usage, unitPriceVnd)`: một dòng `usage × đơn giá`, kể cả khi lượng 0.
- `fixed(label, unitPriceVnd, quantity, days, daysInMonth)` và `perHead(label, unitPriceVnd, heads, days, daysInMonth)`: `Proration.prorate(đơn giá × số lượng, days, daysInMonth)`, nhân trước, làm tròn một lần cho cả dòng. Số lượng 0 trả `null` (không có dòng). Khi `days < daysInMonth` mô tả có hậu tố `" (N/M ngày)"`.
- Ném `IllegalArgumentException` khi lượng dùng, đơn giá hay số lượng âm, hoặc bảng bậc sai dạng (rỗng, bậc cuối có giới hạn, bậc giữa không giới hạn, mức không tăng dần, giá không dương).
- Ví dụ (bảng mẫu): 262 kWh = 200 000 + 250 000 + 62 × 3 000 = 636 000; 230 kWh = 540 000 (P.201, Q-16); nước 9 m³ = 153 000; phí dịch vụ 300 000 × 15 ÷ 30 = 150 000; gửi xe 2 × 100 000 = 200 000; 50 000 × 3 người × 10 ÷ 31 = 48 387.

**Test:** `TariffCalculatorTest` (10, Java thuần).

## Hóa đơn đầu (kế hoạch 2b, việc 8)

Q-13 (trên nền Q-04, Q-11, Q-12); bản thiết kế 8.1 bước 3. Bộ tính là lớp Java thuần; ở việc này mới có đường xem trước cho hợp đồng nháp. Việc 9 dùng cùng bộ tính lúc kích hoạt để ghi bản tính và phát "khoản phải thu đã tính".

### Bộ tính (gói `service`)

```java
FirstInvoice FirstInvoiceCalculator.calculate(PaymentSchedule schedule, int readingDay, LocalDate startDate,
        LocalDate endDate /* null: không thời hạn */, long depositVnd, ToLongFunction<LocalDate> rentAt,
        LocalDate activationDate, ClosedPeriods closedPeriods)
```

- `ClosedPeriods` (`@FunctionalInterface`, `boolean isClosed(YearMonth)`): kỳ nào của cơ sở đã chốt lúc kích hoạt. Bộ tính không đọc database.
- `FirstInvoice(issueDate, dueDate, lines, totalVnd)`, `Line(type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo)`. `type` là `DEPOSIT` hoặc `RENT` (hằng số `FirstInvoiceCalculator.DEPOSIT`, `RENT`).

Thuật toán:

1. Dòng `DEPOSIT` = tiền cọc, diễn giải `Tiền cọc`, không có khoảng ngày. Cọc bằng 0 thì không có dòng.
2. **Trả trước:** tháng tiền thuê chứa `startDate` luôn thu, từ `startDate` đến cuối tháng (hoặc `endDate` nếu sớm hơn), giá `rentAt(startDate)`. Rồi lần lượt từng tháng sau: dừng khi tháng bắt đầu sau `endDate`, hoặc khi kỳ được gán của tháng đó (Q-04: tháng → hạn đóng → ngày phát hành → kỳ) **chưa chốt**; chốt rồi thì thêm một dòng cho tháng đó, giá `rentAt(ngày đầu tháng)`.
3. **Trả sau:** lần lượt từ tháng chứa `startDate`: tháng nào kết thúc trước `activationDate` **và** kỳ được gán đã chốt thì thêm dòng (tháng đầu tính từ `startDate`); dừng ở tháng đầu tiên không thỏa.
4. Chia ngày (Q-11) khi dòng không phủ trọn tháng tiền thuê: chia theo số ngày của tháng dương lịch (`FIXED_DAY`) hoặc của tháng tiền thuê (`START_DAY`, chỉ xảy ra khi `endDate` nằm trong tháng). Dòng chia ngày có thêm ` (N/M ngày)`. Mỗi dòng nằm trọn trong một tháng tiền thuê và không vượt `endDate`.
5. `issueDate` = `activationDate`; `dueDate` = max(`startDate`, `activationDate`); `totalVnd` = tổng các dòng đã làm tròn.
6. Diễn giải tiền thuê: `Tiền thuê dd/MM/yyyy–dd/MM/yyyy` (gạch ngang `–`), ví dụ `Tiền thuê 10/12/2026–31/12/2026 (22/31 ngày)`. `quantity` = 1, `unitPriceVnd` = giá trọn tháng, `amountVnd` = số đã chia.

Tham số sai (ngày kết thúc trước ngày bắt đầu, cọc âm, ngày đọc ngoài 1–28) ném `IllegalArgumentException`. Trả trước quá 1 200 tháng (chỉ khi `ClosedPeriods` báo mọi kỳ đã chốt và hợp đồng không thời hạn) ném `IllegalStateException` thay vì lặp mãi.

### Ví dụ (đọc ngày 25; lịch mặc định trừ khi nêu)

| Ca | Kích hoạt, kỳ đã chốt | Dòng | Tổng | Hạn |
|---|---|---|---|---|
| P.401: 7.000.000, vào 10/12/2026 | 04/12; kỳ 11 | cọc 7.000.000; 10/12–31/12 (22/31) 4.967.742. Tháng 1 → hạn 05/01 → phát hành 26/12 → kỳ 12 chưa chốt | 11.967.742 | 10/12 |
| P.304: 6.500.000, vào 16/11/2026 | 16/11; chưa kỳ nào | cọc 6.500.000; 16/11–30/11 (15/30) 3.250.000 | 9.750.000 | 16/11 |
| 7.000.000, vào 28/11 | 28/11; kỳ 11 | cọc; 28–30/11 (3/30) 700.000; 01/12–31/12 7.000.000 (tháng 12 thuộc kỳ 11) | 14.700.000 | 28/11 |
| như trên | 20/11; chưa kỳ nào | cọc; 28–30/11 700.000 (tháng 12 vào hóa đơn kỳ 11) | 7.700.000 | 28/11 |
| như trên, giá 7.500.000 từ 01/12 | 28/11; kỳ 11 | cọc 7.000.000; 28–30/11 700.000 (giá cũ); tháng 12 7.500.000 (giá mới) | 15.200.000 | 28/11 |
| 7.000.000, vào 28/11, kết thúc 15/12 | 28/11; kỳ 11 | cọc; 28–30/11 700.000; 01/12–15/12 (15/31) 3.387.097 | 11.087.097 | 28/11 |
| 7.000.000, vào 10/12, kết thúc 20/12 | 04/12; kỳ 11, 12 | cọc; 10/12–20/12 (11/31) 2.483.871 | 9.483.871 | 10/12 |
| Theo ngày bắt đầu 16, trả trước, phát hành 7; 6.000.000, vào 16/12 | 16/12; kỳ 11 | cọc; 16/12–15/01 trọn 6.000.000 (tháng sau → hạn 16/01 → phát hành 07/01 → kỳ 12) | 12.000.000 | 16/12 |
| Ngày 5, trả sau; 6.000.000, vào 10/12 | 10/12; kỳ 11 | chỉ cọc | 6.000.000 | 10/12 |
| Ngày 5, trả sau; 6.000.000, vào 10/10 | 28/11; kỳ 10, 11 | cọc; 10/10–31/10 (22/31) 4.258.065 (hạn 05/11, phát hành 26/10, kỳ 10). Tháng 11 chưa kết thúc trước 28/11 | 10.258.065 | 28/11 |

### Bảng `billing_period` (`V6__billing_period.sql`)

Kỳ đọc đồng hồ của cơ sở (Q-04, Q-10). Ở 2b chỉ được đọc; kế hoạch 2c mở kỳ (việc 5, mục "Kỳ và chỉ số", `BillingPeriod.open`) và chốt kỳ (việc 8). Thực thể `BillingPeriod`, enum `PeriodStatus` (`OPEN`, `CLOSED`), `BillingPeriodRepository.findPeriodMonths(propertyId, status)`.

| Cột | Ghi chú |
|---|---|
| `id` | khóa |
| `property_id` | không khóa ngoại sang `property_copy` (như `property_settings`) |
| `period_month` | mã kỳ dạng `2026-11`, kiểm bằng biểu thức chính quy |
| `reading_date` | ngày đọc của kỳ |
| `status` | `OPEN` \| `CLOSED` |
| `closed_at` | có giá trị khi và chỉ khi `CLOSED` (`billing_period_closed_ck`) |
| `receivable_count` | số bản tính tạo lúc chốt (Q-05), ≥ 0, có thể null |
| `version`, kiểm toán | |

Duy nhất `(property_id, period_month)` (`billing_period_month_uq`).

### API

| Đường | Quyền | Kết quả |
|---|---|---|
| `GET /v1/contracts/{id}/first-invoice-preview?activationDate=` | ADMIN, STAFF | `{issueDate, dueDate, lines[{type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo}], totalVnd}`; dòng cọc không có `periodFrom`, `periodTo` |

`FirstInvoicePreviewService.preview`: `activationDate` bỏ trống thì là hôm nay theo bean `Clock` (giờ Việt Nam); sai dạng (không phải `yyyy-MM-dd`): 400. Phần gom đầu vào và gọi bộ tính nằm ở `FirstInvoicePreviewService.calculate(contract, activationDate)` (chạy trong giao dịch của người gọi, không kiểm trạng thái), dùng chung với kích hoạt để xem trước và bản tính thật không lệch nhau. Ngày đọc lấy từ `property_settings` của cơ sở (đọc thẳng repository, chưa có dòng thì 25), kỳ đã chốt là các dòng `billing_period` `CLOSED` của cơ sở, giá từ `ContractService.rentAt`. Giao dịch chỉ đọc: không ghi gì, không phát sự kiện. Mã lỗi: `CONTRACT_NOT_FOUND` (404), `CONTRACT_NOT_DRAFT` (409, hợp đồng không phải nháp). Kết quả trả thẳng record `FirstInvoice` (không có lớp `dto` riêng: hình JSON trùng hệt record).

**Test:** `FirstInvoiceCalculatorTest` (16, Java thuần): mọi ca ở bảng trên với số tính tay, cọc 0, `START_DAY` kết thúc trong tháng đầu (chia theo 31 ngày của tháng tiền thuê), trả sau dừng ở tháng có kỳ chưa chốt, và một test tính chất `rentLinesAreContiguousAndNeverOverlap` (kiểu lịch × ngày bắt đầu 1..31 của tháng 1/2027 × số kỳ đã chốt 0..3 × có/không ngày kết thúc, hơn 1.700 tổ hợp: trả trước nối liền từ `startDate`, không chồng, không hở; trả sau tăng dần, không chồng; mọi dòng không vượt `endDate`). `FirstInvoicePreviewApiTest` (8, đồng hồ cố định 04/12/2026): P.401 qua API, `activationDate` truyền vào, kỳ chốt của cơ sở khác không tính, ngày đọc lấy từ cài đặt cơ sở, hợp đồng đã hủy 409, không có 404, ngày sai dạng 400, quyền, và `previewDoesNotWriteOrPublish`. Việc 9 thêm `previewOfActiveContractIs409` (9 test).

## Kích hoạt (kế hoạch 2b, việc 9)

Bản thiết kế 7.2 ("Lịch chiếm chỗ"), 8.1 bước 2 và 3; Q-06, Q-12, Q-13, Q-25 (cả mục "Bổ sung"), Q-34, Q-35. Migration `V7__occupancy_receivable.sql` (đầu tệp `create extension if not exists btree_gist`, xem `ha-tang.md`).

### Bảng (`V7__occupancy_receivable.sql`)

| Bảng | Cột chính | Ràng buộc |
|---|---|---|
| `occupancy` (lịch chiếm chỗ) | `id`, `unit_id`, `source_type` (`CONTRACT`), `source_id`, `during` (`daterange`), kiểm toán | `occupancy_no_overlap`: `exclude using gist (unit_id with =, during with &&)`; `occupancy_source_uq` duy nhất `source_id`; `during` không rỗng, có cận dưới. Khoảng lưu `[start, end + 1)`; không thời hạn là `[start, infinity)`. Không khóa ngoại (bản sao phòng không có khóa ngoại; nguồn có nhiều loại về sau) |
| `receivable` (bản tính khoản phải thu) | `id` (= `receivableId`, sinh một lần), `contract_id` (khóa ngoại sang `contract`), `kind` (`FIRST` \| `PERIOD` \| `SETTLEMENT`), `period_id` (khóa ngoại sang `billing_period`), `calc_no` (≥ 1), `issue_date`, `due_date`, `issue_immediately`, `voided` (mặc định `false`), bốn cột lịch đã dùng (`schedule_kind`, `due_day`, `rent_timing`, `issue_day`; Q-08, Q-30), `total_vnd` (tổng các dòng), kiểm toán | `receivable_contract_kind_period_uq`: duy nhất `(contract_id, kind, period_id)` **`nulls not distinct`** (Q-06: một hóa đơn đầu, một quyết toán mỗi hợp đồng); `receivable_period_ck`: chỉ `PERIOD` có `period_id`; `receivable_schedule_ck` như `contract_schedule_ck` |
| `receivable_line` | `id`, `receivable_id` (xóa theo bản tính), `contract_id` (chép từ bản tính), `position`, `type` (12 loại của Q-34), `description`, `quantity`, `unit_price_vnd`, `amount_vnd`, `period_from`, `period_to`, `meter_id`, `reading_from`, `reading_to`, kiểm toán | `receivable_line_rent_no_overlap`: `exclude using gist (contract_id with =, daterange(period_from, period_to, '[]') with &&) where (type = 'RENT')` (Q-12: mỗi ngày tiền thuê một lần; bảng chỉ giữ dòng của lần tính hiện hành); `receivable_line_period_ck` (hai ngày cùng có hoặc cùng trống, `period_to >= period_from`); `receivable_line_rent_period_ck` (dòng `RENT` phải có khoảng ngày) |

**Thực thể:** `Occupancy` (`during` giữ dạng chữ của PostgreSQL, ví dụ `[2026-12-10,infinity)`, ghi qua `@ColumnTransformer(write = "cast(? as daterange)")`; `Occupancy.forContract(contract)`), `Receivable` (lịch qua `PaymentScheduleColumns`; bộ sưu tập `lines` theo `position`; hàm dựng đặt `calcNo` 1 và `totalVnd` = tổng dòng), `ReceivableLine` (`Value` record), enum `ReceivableKind`. `ContractRepository.findForUpdate` (`PESSIMISTIC_WRITE`), `existsByUnitIdAndStatusAndEndDateBeforeAndIdNot`; `UnitCopyRepository.findByIdForUpdate` (`select ... for update of u`); `ReceivableRepository.findByContractIdAndKindAndPeriodIdIsNull`.

### API

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `POST /v1/contracts/{id}/activate` | ADMIN, STAFF | `{version*}` → 200 hợp đồng đầy đủ (như `GET /v1/contracts/{id}`, `status` `ACTIVE`, `activatedAt`) cộng `firstReceivable{receivableId, dueDate, totalVnd, lines[{type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo}]}`, hoặc `firstReceivable: null` khi bộ tính không ra dòng nào (Q-51; trả sau, cọc 0, kích hoạt đúng hạn) (lớp `ContractActivationResponse`: `ContractResponse` trải phẳng bằng `@JsonUnwrapped`, `FirstReceivableResponse`) |

### Luồng (`ActivationService.activate`, một giao dịch)

1. Tải hợp đồng `for update` (404 `CONTRACT_NOT_FOUND`); so `version` (409 `CONCURRENT_UPDATE`); trạng thái `DRAFT` (409 `CONTRACT_NOT_DRAFT`); `end_date` của chính nó trước hôm nay (bean `Clock`, giờ Việt Nam) → 409 `CONTRACT_ALREADY_EXPIRED`, "Hợp đồng đã qua ngày kết thúc. Sửa ngày kết thúc trước khi kích hoạt." (phán quyết R9: kích hoạt nó sẽ tạo đúng tình trạng "đã hết hạn, chưa xử lý" mà Q-25 chặn; hợp đồng đã xong thuộc đường nhập của kế hoạch sau). Kết thúc đúng hôm nay vẫn kích hoạt được.
2. Đọc và **khóa dòng bản sao phòng** (`unit_copy ... for update`): không có hoặc `active = false` → 409 `UNIT_INACTIVE` (Q-35, 6.8). Rồi lấy **khóa cơ sở** (`PropertyLock.acquire(propertyId của bản sao phòng)`, kế hoạch 2c việc 8; mục "Chốt kỳ") trước mọi bước đọc kỳ đã chốt.
3. Khách đứng tên có `phone` hoặc `email`, hợp đồng có giai đoạn giá; thiếu → 409 `CONTRACT_INCOMPLETE` (`detail` nêu thiếu gì).
4. Phòng còn hợp đồng **khác** `ACTIVE` có `end_date` trước hôm nay (Q-25, "đã hết hạn, chưa xử lý": dòng lịch của nó đã hết nên ràng buộc lịch không chặn) → 409 `UNIT_HAS_EXPIRED_CONTRACT`. Kết thúc đúng hôm nay thì chưa hết hạn.
5. Chèn dòng `occupancy` và flush ngay: database quyết chồng ngày. Vi phạm `occupancy_no_overlap` (nhận bằng tên qua `OccupancyOverlap.translate`, dùng chung với gia hạn và rút ngắn) → 409 `OCCUPANCY_OVERLAP`, "Phòng đã có hợp đồng khác trong khoảng ngày này" (không nêu hợp đồng hay khách kia). Không có câu `select` kiểm trước.
6. Hợp đồng: `status` `ACTIVE`, `activated_at` = bây giờ, `property_id`, `owner_id` chép lại từ bản sao phòng. Ngày kích hoạt = hôm nay theo bean `Clock` (giờ Việt Nam).
7. `FirstInvoicePreviewService.calculate(contract, hôm nay)` (cùng đường với xem trước) → lưu `receivable` `FIRST`, `calcNo` 1, `issueImmediately` true, lịch của hợp đồng, các dòng (dòng cọc không có khoảng ngày). **Không có dòng nào (Q-51): không lưu bản tính và không phát `ReceivableCalculated`**; xem trước (`first-invoice-preview`) vẫn trả `FirstInvoice` rỗng.
8. Flush (phiên bản hợp đồng +1, vì dòng hợp đồng bẩn: không ép tăng), rồi `ContractEvents.publish` và (khi có bản tính) `ReceivableEvents.publish` theo thứ tự đó.
9. Dựng phản hồi `ContractActivationResponse` (`ContractService.view` và `FirstReceivableResponse.of` của bản tính vừa lưu) ngay trong giao dịch này và trả từ `ActivationService.activate`; controller không mở giao dịch đọc thứ hai (`activationResponseIsBuiltInsideTheTransaction`: `ContractService.view` chạy trong giao dịch của `activate`).

Lỗi ở bất kỳ bước nào làm cả giao dịch hủy: không còn dòng lịch, bản tính, sự kiện hay đổi trạng thái (`overlappingActivationIs409AndLeavesNoTrace`).

**Đồng thời.** Hai kích hoạt trên cùng phòng chạy lần lượt nhờ khóa dòng `unit_copy` lấy ở bước 2 (khóa dòng hợp đồng lấy trước, mỗi giao dịch một hợp đồng khác nhau, nên không có vòng chờ). Chọn khóa này thay cho khóa "các hợp đồng `ACTIVE` của phòng" vì phòng chưa có hợp đồng nào đang chạy thì không có dòng nào để khóa: hai kích hoạt (một hợp đồng đã qua ngày kết thúc, một bắt đầu sau đó, lịch không chồng) có thể cùng vượt bước 4. Dòng bản sao phòng luôn có (đã kiểm ở bước 2). Hệ quả: tin `UnitUpserted` của phòng đó chờ giao dịch kích hoạt xong rồi mới ghi; sửa hay gia hạn hợp đồng (việc 10) cũng nên lấy cùng khóa. Chồng ngày vẫn do ràng buộc quyết; khóa chỉ để bước 4 đúng. Bên thua nhận 409 `OCCUPANCY_OVERLAP` sạch (`ActivationRaceTest`).

**Đồng thời với chốt kỳ** (kế hoạch 2c, việc 8; phán quyết R2). Hóa đơn đầu thu thêm các tháng mà kỳ được gán đã chốt lúc kích hoạt (Q-13); chốt kỳ chỉ tính hợp đồng đã `ACTIVE`. Không có khóa chung thì kích hoạt (đọc kỳ 11 còn mở) và chốt kỳ 11 (thấy hợp đồng còn nháp) có thể cùng bỏ tháng 12. Vì vậy kích hoạt lấy khóa cơ sở `PropertyLock` sau dòng hợp đồng và dòng bản sao phòng, trước khi tính hóa đơn đầu; chốt kỳ lấy cùng khóa trước khi đọc gì. Hai giao dịch chạy lần lượt: kích hoạt sau chốt thì hóa đơn đầu có tháng 12; kích hoạt trước thì bản tính kỳ 11 có tháng 12; không bao giờ cả hai, không bao giờ không có (`PeriodCloseRaceTest`; bỏ khóa thì test đỏ: tháng 12 không ở đâu). Không có vòng chờ: chốt kỳ không khóa dòng hợp đồng hay bản sao phòng của hợp đồng đang kích hoạt (hợp đồng đó còn nháp trong ảnh chụp của chốt kỳ, nên chốt kỳ không ghi gì trỏ tới nó).

### Sự kiện

- `ContractUpserted` (`leasing.contract.upserted.v1`): như mục "Hợp đồng nháp", `status` `ACTIVE`, `aggregateVersion` = phiên bản mới.
- `ReceivableCalculated` (`leasing.receivable.calculated.v1`), dựng duy nhất ở `ReceivableEvents.publish(receivable, contract)`: `aggregateId` = `receivableId`, `aggregateVersion` = `calcNo` (1). Thân: `receivableId, contractId, unitId, propertyId, ownerId, kind` (`FIRST`), `periodId` và `periodMonth` null, `calcNo`, `issueDate` (ngày kích hoạt), `dueDate` (max(ngày bắt đầu, ngày kích hoạt)), `issueImmediately` true, `voided` false, `tenantName`, `unitName` (tên phòng từ bản sao), `reason` null, `lines[{type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo, meterId, readingFrom, readingTo}]`. Số lượng, đơn giá trống trong bảng thành 0 trong sự kiện (sự kiện dùng `long`).

Mã lỗi mới: `CONTRACT_ALREADY_EXPIRED` (409), `CONTRACT_INCOMPLETE` (409), `UNIT_HAS_EXPIRED_CONTRACT` (409), `OCCUPANCY_OVERLAP` (409); dùng lại `CONTRACT_NOT_FOUND`, `CONCURRENT_UPDATE`, `CONTRACT_NOT_DRAFT`, `UNIT_INACTIVE`, `VALIDATION_FAILED` (thiếu `version`).

**Test:** `ActivationApiTest` (20, gồm `postpaidZeroDepositActivationCreatesNoReceivable` và `activationResponseIsBuiltInsideTheTransaction`; đồng hồ cố định 04/12/2026): nháp đã qua ngày kết thúc (409, không ghi gì, không sự kiện; kết thúc đúng hôm nay thì được), P.401 (kỳ 11 đã chốt: hai dòng, 11.967.742, hạn 10/12, hai sự kiện theo thứ tự, dòng lịch `[2026-12-10,infinity)`, lịch đã lưu), P.304 (9.750.000), chồng một ngày (409, không để lại gì, không sự kiện mới), nối liền 30/11 và 01/12 được, không thời hạn chặn mọi ngày sau, phòng ngừng dùng qua `UnitUpserted` thật, chép lại chủ nhà từ bản sao (cả trong `ContractUpserted`: `ownerId` mới, `propertyId`), kích hoạt hai lần, phiên bản cũ, không có hợp đồng, thiếu `version`, quyền, khách thiếu điện thoại và email, hợp đồng đã hết hạn chưa xử lý (kích hoạt khi còn hạn rồi ghi thẳng ngày kết thúc 03/12 để mô phỏng thời gian trôi, vì kích hoạt không nhận nháp đã qua ngày kết thúc; rồi gia hạn bằng cách ghi thẳng: `OCCUPANCY_OVERLAP`; kết thúc đúng hôm nay: không chặn), hợp đồng hết hạn ở phòng khác không chặn, và hai ràng buộc chèn thẳng bằng SQL (`receivable_line_rent_no_overlap`, `receivable_contract_kind_period_uq`). `ActivationRaceTest` (1, đồng hồ cố định 04/12/2026: các ngày hợp đồng là hằng số năm 2027, nên với đồng hồ thật từ 01/07/2027 bên thua sẽ nhận `UNIT_HAS_EXPIRED_CONTRACT`): 20 lượt, mỗi lượt một phòng mới, hai nháp chồng ngày, hai luồng MockMvc mở cùng lúc bằng `CountDownLatch`: đúng một 200 và một 409 `OCCUPANCY_OVERLAP`; một dòng lịch, một bản tính, một hợp đồng `ACTIVE`, một sự kiện `leasing.receivable.calculated.v1` mới trong `outbox_event`. Các lớp test có kích hoạt hợp đồng (hai lớp trên, `FirstInvoicePreviewApiTest`) xóa `receivable`, `occupancy` trước `contract` sau mỗi test (khóa ngoại `receivable.contract_id`).

## Sửa hợp đồng đang chạy (kế hoạch 2b, việc 10)

Bản thiết kế 7.2b, 8.4; Q-08, Q-17, Q-20, Q-25, Q-26, Q-34, Q-39, Q-41, Q-50. Không có bảng mới; migration không đổi. `ContractFeeOverride.quantity` bỏ `updatable = false` (số lượng sửa được trên hợp đồng đang chạy).

### API

Mọi thân có `version*` (Q-41). Kết quả là hợp đồng đầy đủ (như `GET /v1/contracts/{id}`), 200, trừ thêm giai đoạn giá (201). Sáu đường có thể đổi số tiền (gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí, người ở cùng) trả thêm `affectedReceivables[{receivableId, kind, periodId, calcNo, issueDate, dueDate, totalVnd}]` (lớp `ContractChangeResponse`, `ContractResponse` trải phẳng; trước việc 10 là `RentPeriodAddedResponse` chỉ của giai đoạn giá): các bản tính **đã phát hành** mà thay đổi làm chúng khác đi; bản chưa phát hành đã được tự tính lại (mục "Tính lại"). Tạm trú trả hợp đồng như cũ.

| Đường | Quyền | Trạng thái | Thân, quy tắc |
|---|---|---|---|
| `POST /v1/contracts/{id}/extend` | ADMIN, STAFF | `ACTIVE` | `{newEndDate, version*}`; `newEndDate` null là thành không thời hạn. Hợp đồng đang không thời hạn: 409 `CONTRACT_OPEN_ENDED`. Ngày mới trước ngày cũ: 400 `VALIDATION_FAILED`. Ngày mới trước hôm nay: 409 `END_DATE_TOO_EARLY`, `detail` "Ngày kết thúc mới không được trước hôm nay (dd/MM/yyyy)."; đúng hôm nay được. Lùi `end_date` và `occupancy.during` trong một giao dịch; chồng lịch: 409 `OCCUPANCY_OVERLAP` |
| `POST /v1/contracts/{id}/shorten` | ADMIN, STAFF | `ACTIVE` | `{newEndDate*, version*}`; cả hợp đồng không thời hạn rút về có thời hạn. Hợp đồng đã qua ngày kết thúc (ngày kết thúc trước hôm nay): 409 `END_DATE_TOO_EARLY`, `detail` "Hợp đồng đã qua ngày kết thúc: gia hạn hoặc báo trả phòng.", ngày mới là gì cũng vậy. Ngày sớm nhất = ngày muộn nhất trong (hôm nay, ngày bắt đầu, T); sớm hơn: 409 `END_DATE_TOO_EARLY`, `detail` "Ngày kết thúc sớm nhất được phép là dd/MM/yyyy (…)". Ngày mới sau ngày cũ: 400 `VALIDATION_FAILED` |
| `POST /v1/contracts/{id}/rent-periods` | ADMIN | `ACTIVE` | `{effectiveFrom*, rentVnd* (> 0), version*}` → 201 hợp đồng cộng `affectedReceivables`. Thứ tự kiểm: trong thời hạn hợp đồng (từ ngày bắt đầu đến ngày kết thúc nếu có), sai: 400 `RENT_PERIOD_OUT_OF_RANGE`; chưa có giai đoạn cùng ngày, trùng: 409 `RENT_PERIOD_DATE_DUPLICATE`; `RentCalendar(lịch hiện tại, ngày bắt đầu).monthContaining(d).from == d`, sai: 400 `RENT_PERIOD_NOT_MONTH_START`, `detail` nêu `from` của tháng chứa `d` và của tháng sau |
| `PUT /v1/contracts/{id}/payment-schedule` | ADMIN | `ACTIVE` | `{schedule*{kind*, dueDay, timing*, issueDay}, version*}`; như lịch của nháp (`START_DAY` không gửi `issueDay` thì lấy ngày đề xuất theo ngày bắt đầu; sai: 400 `SCHEDULE_INVALID`). `scheduleCustomized` tính lại so với lịch mặc định của cơ sở. Nháp sửa lịch qua `PUT /v1/contracts/{id}` |
| `PUT /v1/contracts/{id}/fee-overrides` | ADMIN | `ACTIVE` | `{feeOverrides*[...], version*}` (cùng dạng ghi đè của nháp, tối đa 50, rỗng là bỏ mọi ghi đè); kiểm từng ghi đè như nháp (`FEE_NOT_IN_PROPERTY`, `FEE_OVERRIDE_INVALID`, `FEE_RATE_INVALID`) |
| `PUT /v1/contracts/{id}/occupants` | ADMIN, STAFF | `ACTIVE`, `NOTICE_GIVEN` | `{occupants*[{fullName*, idNumber, relation}], version*}` (tối đa 20); nháp sửa qua `PUT /v1/contracts/{id}` |
| `PUT /v1/contracts/{id}/residence` | ADMIN, STAFF | `ACTIVE`, `NOTICE_GIVEN` | `{status* (NOT_REGISTERED \| REGISTERED), registeredOn, version*}`; `REGISTERED` đòi `registeredOn` không sau hôm nay, `NOT_REGISTERED` không nhận `registeredOn`; sai: 400 `VALIDATION_FAILED` |

Thứ tự kiểm chung: không có hợp đồng 404 `CONTRACT_NOT_FOUND`; phiên bản lệch 409 `CONCURRENT_UPDATE`; sai trạng thái 409 `CONTRACT_NOT_ACTIVE` (kể cả nháp và hợp đồng đã hủy); rồi quy tắc riêng. Không đủ quyền: 403. Yêu cầu không đổi gì (ví dụ gia hạn hay rút ngắn về đúng ngày đang có, gửi lại đúng lịch, đúng danh sách): 200, không ghi, không sự kiện, phiên bản giữ nguyên.

### Quy tắc

- **T** (ngày cuối cùng đã tính tiền thuê) = ngày lớn hơn giữa `max(period_to)` của các dòng `RENT` của hợp đồng và `opening_balance.rent_paid_through` khi số dư mở đầu `ACTIVE` (hợp đồng nhập; kế hoạch 2e, việc 3), tính ở một chỗ duy nhất: `ReceivableRepository.rentCalculatedThrough` (phương thức mặc định trên hai truy vấn `maxRentLineTo` và `openingRentPaidThrough`). Mọi nơi dùng T gọi hàm này: chốt kỳ (`PeriodInputAssembler.assemble`, quyết định Q-23 `goesToSettlement` của `PeriodCloseService`, cột `rent_through_before` lưu trên bản tính), tính lại (`assembleAsOf`), rút ngắn, quyết toán (`SettlementInputAssembler.assemble`, cột `rent_through_before` của bản tính quyết toán). Chưa có cả hai thì không tính vào giới hạn rút ngắn.
- **Gia hạn hợp đồng đã hết hạn chưa xử lý** (Q-25): hợp đồng `ACTIVE` có `end_date` trước hôm nay vẫn gia hạn được; gia hạn chính là cách xử lý nó. Ngày kết thúc mới không được trước hôm nay (409 `END_DATE_TOO_EARLY` nêu hôm nay; gia hạn tới đúng hôm nay được), nên sau khi gia hạn thành công hợp đồng không còn "đã hết hạn" và phòng hết bị chặn `UNIT_HAS_EXPIRED_CONTRACT` (`extendHandlesExpiredUnhandledContract`, `extendOfExpiredContractMustReachToday`). Gia hạn về đúng ngày kết thúc đã qua cũng nhận 409 đó, không phải "không đổi gì". Hợp đồng như vậy không rút ngắn được: mọi ngày mới đều nhận một 409 `END_DATE_TOO_EARLY` "Hợp đồng đã qua ngày kết thúc: gia hạn hoặc báo trả phòng." (`shortenOfExpiredContractIs409WithOneMessage`).
- **Giai đoạn giá** (Q-20, Q-30): ngày áp dụng trong quá khứ được phép. Từ việc 10 (kế hoạch 2c), bản tính chưa phát hành được tự tính lại trong cùng giao dịch; `affectedReceivables` chỉ còn các bản đã phát hành mà giá mới làm chúng khác đi (chúng được đánh dấu `needs_recalc`, không bị đụng). Trước việc 10 đường này chỉ liệt kê các bản tính có dòng `RENT` với `period_to >= effectiveFrom` và không tính lại (`findWithRentEndingOnOrAfter`, đã bỏ). Ngày bắt đầu hợp đồng luôn trùng giai đoạn đầu (409), nên với `FIXED_DAY` bắt đầu giữa tháng không có trường hợp "ngày bắt đầu không phải đầu tháng" ở đây.
- **Lịch** (Q-08): bản tính đã có giữ bốn cột lịch đã lưu trong nó; không có thao tác áp lịch lùi. Đổi lịch vẫn chạy tự tính lại như năm thao tác kia, nhưng tính lại dùng lịch đã lưu nên thường không bản nào đổi, không có `ReceivableCalculated`.
- **Tự tính lại** (Q-30, việc 10): sau khi ghi thay đổi và phát `ContractUpserted`, cùng giao dịch gọi `RecalculationService.recalculateUnissued`; tính lại lỗi thì cả thay đổi hợp đồng cũng hủy (không còn sự kiện nào trong outbox).
- **Ghi đè phí trên hợp đồng đang chạy** (Q-17): khác nháp (xóa rồi chèn lại cả danh sách), ở đây giữ lịch sử đơn giá. Khoản không còn trong danh sách: bỏ ghi đè (và đơn giá của nó). Khoản còn trong danh sách với cùng `mode`: giữ dòng ghi đè (cùng `id`), đặt `quantity` theo yêu cầu, và chỉ thêm các đơn giá có `effectiveFrom` chưa có; đơn giá đã lưu giữ nguyên kể cả khi yêu cầu không nhắc tới (`ContractFeeOverride.revise`). Đơn giá gửi lên trùng ngày với đơn giá đã lưu mà khác giá: 409 `FEE_RATE_DATE_DUPLICATE` (đơn giá đã lưu không sửa được, như đơn giá của cơ sở). Khoản đổi `mode` (`OVERRIDE` ↔ `EXCLUDED`): thay cả ghi đè. Khoản mới: thêm. `feesCustomized` = danh sách mới không rỗng (`activeFeeOverridesKeepPastRates`).

### Khóa, phiên bản, sự kiện

- Mọi thao tác tải hợp đồng bằng `ContractRepository.findForUpdate` (khóa dòng tới hết giao dịch) rồi so phiên bản, nên chúng chạy lần lượt với nhau và với kích hoạt.
- Sáu thao tác có thể đổi số tiền lấy khóa cơ sở (`PropertyLock`) ngay sau khóa dòng hợp đồng (gia hạn, rút ngắn: sau cả dòng bản sao phòng), kể cả khi hợp đồng chưa có bản tính nào, để không đan xen với chốt kỳ (việc 10). Rút ngắn lấy khóa này trước khi đọc T. Tạm trú không lấy.
- Gia hạn và rút ngắn lấy khóa theo đúng thứ tự của kích hoạt: dòng hợp đồng rồi dòng bản sao phòng (`UnitCopyRepository.findByIdForUpdate`), để chạy lần lượt với kích hoạt trên cùng phòng (bước kiểm `UNIT_HAS_EXPIRED_CONTRACT` của kích hoạt không bị vượt). Dòng lịch đổi bằng `Occupancy.cover(start, end)` rồi flush; chồng ngày do ràng buộc `occupancy_no_overlap` quyết (nhận bằng tên qua `OccupancyOverlap.translate`, cùng chỗ với kích hoạt; không có câu `select` kiểm trước), vi phạm thì 409 và cả giao dịch hủy: ngày kết thúc, dòng lịch, phiên bản, sự kiện đều như cũ (`extendIntoNextContractIs409AndChangesNothing`). `ActivationService` không đổi.
- Phiên bản (R8): mỗi thao tác có đổi tăng phiên bản đúng 1 và phát đúng một `ContractUpserted`. Đổi cột của hợp đồng (ngày kết thúc, lịch, tạm trú, cờ `feesCustomized`) thì flush tự tăng; chỉ bảng con đổi (giai đoạn giá, người ở cùng, nội dung ghi đè) thì ép tăng bằng `PESSIMISTIC_FORCE_INCREMENT`. Cả `updateDraft` lẫn các thao tác mới dùng chung một chỗ: `ContractService.bumpVersionIfRowClean` (và `commit` = ép nếu cần, flush, phát) (`everyChangeBumpsVersionByOneAndPublishesOnce`).
- **Sửa khách thuê** (Q-34): `TenantService.update`, sau khi flush khách, nếu `fullName`, `phone` hoặc `email` đổi thì gọi `ContractService.republishForTenant` trong cùng giao dịch: mọi hợp đồng của khách trừ `CANCELLED`, `ENDED` (theo mã, thứ tự khóa cố định) được ép tăng phiên bản đúng 1 và phát `ContractUpserted` mang liên hệ mới. Chỉ đổi số giấy tờ, ngày sinh, quốc tịch thì không phát gì (`TenantContractEventsTest`).

Mã lỗi mới: `CONTRACT_NOT_ACTIVE` (409), `CONTRACT_OPEN_ENDED` (409), `END_DATE_TOO_EARLY` (409), `RENT_PERIOD_OUT_OF_RANGE` (400), `RENT_PERIOD_NOT_MONTH_START` (400), `RENT_PERIOD_DATE_DUPLICATE` (409); dùng lại `CONTRACT_NOT_FOUND`, `CONCURRENT_UPDATE`, `OCCUPANCY_OVERLAP`, `FEE_RATE_DATE_DUPLICATE`, `SCHEDULE_INVALID`, `FEE_NOT_IN_PROPERTY`, `FEE_OVERRIDE_INVALID`, `FEE_RATE_INVALID`, `VALIDATION_FAILED`.

**Test:** `ContractChangeApiTest` (23, đồng hồ cố định 04/12/2026): gia hạn (ngày kết thúc, dòng lịch, sự kiện; thành không thời hạn), gia hạn chồng hợp đồng sau (409, không đổi gì, không sự kiện), quy tắc gia hạn (không thời hạn, ngày lùi, phiên bản cũ, quyền), gia hạn hợp đồng đã hết hạn chưa xử lý, gia hạn hợp đồng hết hạn 30/11 tới 02/12 (409 `END_DATE_TOO_EARLY` nêu 04/12/2026, không ghi, không sự kiện; tới đúng 04/12 được), rút ngắn trước hôm nay và trước T (`detail` nêu 04/12/2026, 31/12/2026), rút ngắn hợp đồng đã qua ngày kết thúc (một thông báo cho cả ngày sớm hơn lẫn muộn hơn), rút ngắn mở lịch cho hợp đồng khác, ngày áp dụng giá (15/01 → 400, 01/01 → 201; `START_DAY` từ 16: 16/01 được, 01/01 không), quy tắc ngày giá (ngoài thời hạn, trùng), quyền giai đoạn giá, lịch và phí (403 với STAFF), `affectedReceivables` (hóa đơn đầu đã phát hành: nêu, không tính lại, đánh dấu cần tính lại), giai đoạn giá tính lại hóa đơn đầu chưa phát hành (giữ khoảng ngày, giá mới), đổi lịch mà bản tính đầu giữ lịch cũ, ghi đè phí giữ đơn giá cũ, tạm trú (ngày bắt buộc, không ở tương lai; có trong sự kiện), sáu thao tác lần lượt (phiên bản 2…7, sáu sự kiện), yêu cầu không đổi gì, nháp và hợp đồng đã hủy (409 `CONTRACT_NOT_ACTIVE` cho cả bảy đường), không có hợp đồng 404. `TenantContractEventsTest` (3): khách có một nháp, một hợp đồng `ACTIVE`, một hợp đồng đã hủy, đổi điện thoại → hai sự kiện mang số mới, mỗi hợp đồng tăng đúng 1, hợp đồng đã hủy không đổi; chỉ đổi ngày sinh → không sự kiện; sự kiện không có số giấy tờ, ngày sinh, quốc tịch.

## Tệp đính kèm của hợp đồng và lịch phòng (kế hoạch 2b, việc 11)

Q-49, Q-43; bản thiết kế 7.2 ("Lịch chiếm chỗ"). Không có bảng hay migration mới. Sinh tệp từ mẫu hợp đồng để kế hoạch 2e.

## Số dư mở đầu của hợp đồng nhập (kế hoạch 2e, việc 1)

Q-32, Q-34. Nền dữ liệu và sự kiện; API nhập hợp đồng đang chạy ở mục "Nhập hợp đồng đang chạy" (việc 2).

### Bảng (`V20__opening_balance.sql`)

| Bảng | Cột | Ràng buộc |
|---|---|---|
| `opening_balance` | `contract_id` (khóa chính, khóa ngoại sang `contract`), `deposit_held_vnd`, `opening_debt_vnd`, `debt_description` (`varchar(500)`), `rent_paid_through` (date), `status` (`ACTIVE`/`CANCELLED`), `version`, kiểm toán | `opening_balance_deposit_ck` (cọc >= 0), `opening_balance_debt_ck` (nợ >= 0), `opening_balance_debt_description_ck` (nợ > 0 thì diễn giải không rỗng), `opening_balance_status_ck`; tên ràng buộc có ở `Constraints` |

V20 cũng thêm cột `contract.imported boolean not null default false` (cùng migration, không tách V21). `Contract.isImported()`, `markImported()`; `ContractResponse` có thêm `imported`. `ContractUpserted` không đổi.

### Sự kiện

`OpeningBalanceEvents.publish(balance, contract)` ghi đúng một `OpeningBalanceUpserted` (`leasing.opening-balance.upserted.v1`, `aggregateId` = mã hợp đồng, `aggregateVersion` = `opening_balance.version`) vào bảng chờ gửi trong giao dịch hiện tại. Hàm tự ghi và flush số dư (`saveAndFlush`) trước khi đọc phiên bản, nên không phụ thuộc người gọi đã flush chưa: số dư mới được chèn và mang phiên bản 0, số dư vừa sửa mang phiên bản trước + 1 (việc 2, theo rà soát việc 1). Thân tin: xem `libs-events.md`; chỉ có tên khách, không số giấy tờ, ngày sinh.

**Phiên bản bắt đầu từ 0** (phán quyết R1 của kế hoạch 2e, mặc định của nhóm xây, chờ chủ dự án duyệt): bộ đếm riêng của số dư là `@Version` JPA thường như `Contract`; tin của lần nhập mang `aggregateVersion` 0, lần sửa đầu 1, hủy sau đó 2. Bên nhận (Tài chính, kế hoạch 3) phải coi 0 là phiên bản đầu hợp lệ, không coi là "chưa có".

**Test:** `OpeningBalanceEventsTest` (7 test): một dòng outbox với phiên bản và thân tin, không dữ liệu cá nhân; hủy tăng phiên bản; sửa rồi phát không flush tay vẫn mang phiên bản trước + 1; phát số dư mới chưa lưu mang phiên bản 0; nợ không diễn giải và số âm vi phạm đúng ràng buộc đặt tên; `imported` mặc định `false`. Các test dọn dữ liệu phải xóa `opening_balance` trước `contract` (`PeriodTestData.cleanUp` đã làm).

## Nhập hợp đồng đang chạy (kế hoạch 2e, việc 2)

8.1b, Q-09, Q-31, Q-33, Q-39. `ContractImportService.importContract`, `POST /v1/contracts/import`. Không có migration mới.

### API

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `POST /v1/contracts/import` | ADMIN (STAFF: 403) | `{unitId*, tenantId*, startDate*, endDate, rentPeriods*[{effectiveFrom*, rentVnd*}], occupants[...], residence{status*, registeredOn}, schedule{...}, feeOverrides[...], openingBalance*{depositHeldVnd*, openingDebtVnd*, debtDescription, rentPaidThrough*}, openingReadings[{meterId*, value*, readingDate*}], feesChargedThrough}` → 201 hợp đồng đầy đủ (kèm `openingBalance`) cộng `feesChargedThrough` (`yyyy-MM`) |

`occupants`, `schedule`, `feeOverrides` cùng dạng và cùng kiểm như `POST /v1/contracts`; `schedule` bỏ trống thì chép lịch mặc định của cơ sở (Q-09). `residence` bỏ trống: chưa đăng ký. `GET /v1/contracts/{id}` của hợp đồng nhập trả thêm `openingBalance{depositHeldVnd, openingDebtVnd, debtDescription, rentPaidThrough, status, version}` (ADMIN, STAFF); hợp đồng thường có `openingBalance: null`.

### Quy tắc (thứ tự kiểm)

1. `startDate` không sau hôm nay: 400 `VALIDATION_FAILED`.
2. `endDate` (nếu có) không trước hôm nay: 400 `IMPORT_ALREADY_ENDED` (kết thúc đúng hôm nay vẫn nhập được); trước `startDate`: 400 `VALIDATION_FAILED`.
3. `openingDebtVnd` > 0 mà diễn giải trống hay chỉ có khoảng trắng: 400 `OPENING_DEBT_DESCRIPTION_REQUIRED`. Cọc, nợ âm hay diễn giải quá 500 ký tự: 400 `VALIDATION_FAILED` (kiểm ở thân yêu cầu). Diễn giải được cắt khoảng trắng hai đầu; trống thì lưu `null`.
4. `rentPeriods` xếp theo ngày: giai đoạn đầu bắt đầu đúng `startDate`, không hai giai đoạn cùng ngày (400 `VALIDATION_FAILED`); ngày sau `endDate`: 400 `RENT_PERIOD_OUT_OF_RANGE`.
5. `residence`: như `PUT /residence` (400 `VALIDATION_FAILED`).
6. `feesChargedThrough` gửi lên phải từ tháng liền trước tháng bắt đầu đến tháng hiện tại (400 `VALIDATION_FAILED`); cận dưới thứ hai (không trước giá trị mặc định) kiểm ở bước 13.
7. Khóa dòng `unit_copy` (`for update`): không có 404 `UNIT_NOT_FOUND`, đã ngừng 409 `UNIT_INACTIVE`.
8. Phòng, khách (khóa chia sẻ dòng khách), lịch: dùng lại `ContractService.terms` (404 `TENANT_NOT_FOUND`, 400 `SCHEDULE_INVALID`…). Cọc của hợp đồng (`deposit_vnd`) = `depositHeldVnd`. Khách không có cả điện thoại lẫn email: 409 `CONTRACT_INCOMPLETE`, như kích hoạt (Q-52; việc 3, phán quyết R3 của 2e, mặc định của nhóm xây, chờ chủ dự án duyệt).
9. `rentPaidThrough` (`ContractImportService.requireRentPaidThrough(schedule, start, end, paidThrough)`, tĩnh, phạm vi gói: việc 4 dùng lại khi sửa số dư, với lịch hiện tại của hợp đồng): trước hết không sau `endDate` khi có (400 `RENT_PAID_THROUGH_AFTER_END`, `detail` nêu ngày kết thúc; việc 3, phán quyết R2 của 2e; hợp đồng không thời hạn không có cận trên). Rồi (Q-31) bằng `startDate − 1` (chưa trả tháng nào), là ngày cuối một tháng tiền thuê theo `RentCalendar` của lịch vừa nhập, hoặc đúng `endDate` (tháng tiền thuê cuối dừng ở ngày kết thúc; việc 3, mặc định của nhóm xây); sai: 400 `RENT_PAID_THROUGH_NOT_MONTH_END`, `detail` nêu hai ngày hợp lệ gần nhất (trước và sau ngày gửi lên; ngày gửi lên trước `startDate − 1` thì nêu `startDate − 1` và ngày cuối tháng tiền thuê đầu). Ví dụ lịch mặc định, bắt đầu 01/06/2026: 15/09 sai, nêu 31/08/2026 và 30/09/2026. Lịch theo ngày bắt đầu, bắt đầu 16/06/2026: 15/10 đúng, 30/09 sai (nêu 15/09 và 15/10). Mốc lưu ở `opening_balance.rent_paid_through` và là T ban đầu (mục "Hợp đồng nhập trong chu kỳ hằng tháng và quyết toán").
10. Giai đoạn giá sau giai đoạn đầu phải là ngày đầu một tháng tiền thuê (400 `RENT_PERIOD_NOT_MONTH_START`, dùng chung `ContractService.requireRentMonthStart` với thêm giai đoạn giá); ghi đè phí kiểm như nháp.
11. Khóa cơ sở (`PropertyLock`). Phòng còn hợp đồng `ACTIVE` khác đã qua ngày kết thúc: 409 `UNIT_HAS_EXPIRED_CONTRACT` (`ActivationService.requireNoExpiredContract`, dùng chung với kích hoạt).
12. Chỉ số mở đầu (`MeterService.validateOpeningReadings`): mỗi đồng hồ một lần, ngày đọc từ `startDate − 7` đến hôm nay (400 `VALIDATION_FAILED`); đồng hồ phải có (404 `METER_NOT_FOUND`), thuộc phòng và đang dùng (400 `METER_NOT_IN_UNIT`); thiếu đồng hồ đang dùng nào: 400 `OPENING_READING_REQUIRED`, `detail` nêu nhãn và loại đồng hồ. Phòng không có đồng hồ: không cần gửi. Ngày đọc không sau ngày đọc của kỳ `OPEN` sớm nhất của cơ sở mà hợp đồng phải đọc (ngày đọc của kỳ không trước `startDate`; `BillingPeriodRepository.earliestOpenReadingDateFrom`, chỉ đọc cột): 400 `OPENING_READING_AFTER_PERIOD`, `detail` nêu ngày đọc của kỳ (việc 3, phán quyết R4 của 2e, mặc định của nhóm xây, chờ chủ dự án duyệt). Lý do: nhập ngày 27/09 với chỉ số đọc 27/09 khi kỳ 9 (ngày đọc 25/09) đang mở thì chỉ số thật ngày 25/09 nhỏ hơn mốc (`READING_DECREASED`), kỳ không chốt đúng được. Sau ngày đọc của kỳ đã chốt thì được.
13. Con trỏ phí mặc định (Q-33): tháng liền trước tháng của kỳ `OPEN` sớm nhất của cơ sở; không có kỳ mở mà có kỳ đã chốt thì tháng của kỳ mới nhất (mặc định của nhóm xây, chờ chủ dự án duyệt; đọc bằng `BillingPeriodRepository.latestPeriodMonth`, không nạp thực thể kỳ); cơ sở chưa có kỳ nào thì tháng liền trước tháng hiện tại. `feesChargedThrough` gửi lên trước giá trị mặc định này: 400 `FEES_CHARGED_THROUGH_TOO_EARLY` (không thu lùi phí; phí các tháng trước coi như đã xử lý ngoài hệ thống, thiếu thì vào nợ mở đầu; việc 3, phán quyết R5 của 2e, mặc định của nhóm xây, chờ chủ dự án duyệt). Hai trường hợp biên: cơ sở còn một kỳ mở đã cũ thì kỳ đó thu phí từ tháng của nó trở đi; cơ sở chưa có kỳ nào mà kỳ đầu được mở tay cho tháng hiện tại thì theo mặc định tháng đó không thu phí (nhập tay tháng sớm hơn để thu).
14. Ghi: hợp đồng `ACTIVE`, `imported = true`, `activated_at` = bây giờ, phiên bản 0; giai đoạn giá, người ở cùng, ghi đè phí, tạm trú; dòng lịch từ `startDate` (`ActivationService.reserve`; chồng: 409 `OCCUPANCY_OVERLAP`, cả giao dịch hủy); lần đọc `MOVE_IN` cho từng đồng hồ (`MeterService.recordOpeningReadings`, không có biên bản); dòng `contract_billing_state`; `opening_balance` phiên bản 0. Không tạo bản tính `FIRST`, không phát `ReceivableCalculated`.

### Khóa, phiên bản, sự kiện

Thứ tự khóa: `unit_copy` → (khóa chia sẻ dòng khách) → khóa cơ sở → ghi. Hai lần nhập (hoặc nhập và kích hoạt) trên cùng phòng chạy lần lượt nhờ khóa dòng `unit_copy`, nên lần sau thấy kết quả của lần trước: nó gặp 409 `OCCUPANCY_OVERLAP` khi ngày chồng nhau, 409 `UNIT_HAS_EXPIRED_CONTRACT` khi hợp đồng trước là hợp đồng đã hết hạn chưa xử lý; ngày không chồng thì cả hai đều được (`importAndActivationOnSameUnitWithoutOverlapBothSucceed`). Phát đúng hai tin trong giao dịch nhập: `ContractUpserted` (phiên bản 0 của hợp đồng, trạng thái `ACTIVE`) rồi `OpeningBalanceUpserted` (phiên bản 0 của số dư), kể cả khi cọc và nợ đều 0.

Sửa, hủy số dư mở đầu, phát lại số dư mở đầu: mục "Sửa, hủy số dư mở đầu và phát lại" (việc 4).

**Thông báo của `RENT_PAID_THROUGH_NOT_MONTH_END`** (rà soát việc 3, phán quyết R8 của nhóm xây, sửa ví dụ của Q-31, chờ chủ dự án xác nhận): ngoài hai ngày hợp lệ gần nhất, thông báo nói "tháng tiền thuê mới trả một phần thì chọn [ngày sau] và chỉ ghi phần chưa trả của tháng tiền thuê đó vào số còn nợ mở đầu"; ngày gửi lên trước ngày bắt đầu thì nói rõ "chưa trả tháng nào, không ghi tiền thuê vào số còn nợ mở đầu". Lý do: hệ thống thu tiền thuê từ T + 1, nên tiền thuê đó không được nằm thêm trong nợ mở đầu. Ví dụ giá 6.000.000, khách trả đến 15/09: mốc 30/09, nợ 3.000.000 (16–30/09); kỳ 9 thu tháng 10 (`partlyPaidMonthRecipeBillsOnlyFromNextRentMonth`). Cách cũ (mốc 31/08 cộng nợ 3.000.000) làm kỳ 9 thu thêm cả tháng 9: đòi 9.000.000.

**Test:** `ContractImportApiTest` (31; việc 3 thêm 10): P.202 (hợp đồng, dòng lịch, số dư, hai lần đọc `MOVE_IN`, con trỏ phí `2026-08` khi kỳ 9 đang mở, không bản tính, đúng hai tin với phiên bản 0); `GET` cho nhân viên thấy `openingBalance`; hợp đồng thường không có; nhân viên 403; mốc giữa tháng, mốc cuối tháng và ngày liền trước ngày bắt đầu, mốc theo lịch ngày bắt đầu 16; nợ không diễn giải, diễn giải quá dài, cọc âm; thiếu chỉ số nêu tên đồng hồ; ngày đọc ngoài khoảng, đồng hồ phòng khác; phòng không đồng hồ; con trỏ phí gửi lên; chồng lịch 409 không ghi gì; phòng còn hợp đồng hết hạn 409; phòng ngừng dùng 409; hai lần nhập đua nhau chỉ một thắng; ngày bắt đầu tương lai; hợp đồng đã kết thúc; giai đoạn giá; cọc 0 nợ 0 vẫn phát; tên tiếng Việt và tạm trú trong tin. Việc 3 thêm: mốc sau ngày kết thúc 400, mốc bằng ngày kết thúc giữa tháng và mốc xa của hợp đồng không thời hạn được; bên thua của cuộc đua nhận `OCCUPANCY_OVERLAP`, đúng một dòng `contract_billing_state` và một `ContractUpserted`; nhập và kích hoạt cùng phòng không chồng ngày đều được; khách không điện thoại, email 409; chỉ số mở đầu sau ngày đọc của kỳ mở 400, sau kỳ đã chốt được; ba trường hợp cận dưới của con trỏ phí; chỉ số mở đầu sửa qua đường nhận phòng (nhân viên 403, thiếu đồng hồ 400, ngày sau kỳ mở 400, quản trị được). Việc 4 thêm `extendOfExpiredContractRacingImportOnSameUnitNeverLetsImportThrough` (hợp đồng A đã hết hạn chưa xử lý; gia hạn A đua nhập B cùng phòng: gia hạn luôn 200, nhập luôn 409 `OCCUPANCY_OVERLAP` hoặc `UNIT_HAS_EXPIRED_CONTRACT`) và đổi dữ liệu mẫu "nợ 36.000.000, chưa đóng tháng nào, mốc 31/05" thành nợ không phải tiền thuê (phán quyết R8).

## Hợp đồng nhập trong chu kỳ hằng tháng và quyết toán (kế hoạch 2e, việc 3)

Q-31, Q-33; bản thiết kế 8.1b. Hợp đồng nhập không có nhánh riêng trong bộ tính: hai con trỏ được gieo lúc nhập (T qua số dư mở đầu, con trỏ phí qua `contract_billing_state`) và chỉ số mở đầu là lần đọc `MOVE_IN` (Q-55).

- **T** (mục "Sửa hợp đồng đang chạy", "Quy tắc"): `ReceivableRepository.rentCalculatedThrough` = ngày lớn hơn giữa dòng `RENT` xa nhất và `opening_balance.rent_paid_through` khi số dư `ACTIVE`. Kỳ đầu thu tiền thuê từ T + 1 với cả bốn tổ hợp lịch; không dòng `RENT` nào phủ ngày ≤ T. Đã trả xa (ví dụ đến 31/12) thì các kỳ trước đó không có dòng tiền thuê; bản tính rỗng thì không tạo (Q-51). Tính lại vẫn chỉ định giá lại dòng `RENT` đã lưu và nối thêm từ T (phán quyết R3 của 2d, R6 của 2c): tính lại bản tính kỳ đầu không thu lùi ngày ≤ mốc. Hợp đồng nhập đã báo trả với ngày ra không sau mốc: kỳ bỏ qua (`MOVE_OUT_SETTLEMENT`, Q-23). Rút ngắn về trước mốc: 409 `END_DATE_TOO_EARLY`. Đổi lịch sau khi nhập làm mốc không còn là cuối tháng tiền thuê: kỳ đầu thu T + 1 đến cuối tháng tiền thuê đó bằng một dòng chia ngày (`scheduleChangeAfterImportBillsFromDayAfterPaidThroughWithOneProratedLine`).
- **Phí, điện nước:** kỳ đầu thu phí từ tháng sau con trỏ đã gieo (P.202: con trỏ 08/2026, kỳ 9 thu phí tháng 9); điện nước từ chỉ số mở đầu đến lần đọc của kỳ.
- **Gợi ý hoàn ở quyết toán** (`SettlementCalculator.refundHint`): `SettlementInput` có thêm thành phần cuối `rentPaidOutsideThrough` (mốc của số dư `ACTIVE`, `SettlementInputAssembler` đọc bằng `ReceivableRepository.openingRentPaidThrough`; hàm dựng 14 tham số cũ giữ nguyên, truyền null; không được sau T). Ngày trong (X, T] có dòng `RENT` đã lưu phủ: giá của dòng (phán quyết R5 của 2d). Ngày không dòng nào phủ và không sau mốc: giá thuê của hợp đồng tại đầu tháng tiền thuê chứa chúng (không trước ngày bắt đầu), chia theo số ngày của tháng tiền thuê, làm tròn một lần mỗi tháng tiền thuê (mặc định của nhóm xây, chờ chủ dự án duyệt). Còn ngày nào không phủ (hở thật): vẫn `IllegalStateException`. Gợi ý không thành dòng (R3). P.202 đã trả đến 31/10, ra 20/10: 11 ngày, 2.129.032.
- **Trả phòng không có biên bản nhận phòng:** biên bản trả phòng chép hạng mục từ bản sao đồ đạc; `GET .../handovers/compare` trả so sánh một phía (`checkInId` null); quyết toán đoạn cuối điện nước tính từ chỉ số mở đầu. Luồng đầy đủ báo trả → biên bản trả → chốt quyết toán → `DepositSettled` → `ENDED` đã kiểm (`importedContractFullMoveOutFlowEndsContract`).
- **Chỉ số mở đầu sửa qua `PUT /v1/contracts/{id}/move-in-readings`** trên hợp đồng nhập (phán quyết R6 của 2e, mặc định của nhóm xây, chờ chủ dự án duyệt): chỉ quản trị (nhân viên 403 `FORBIDDEN`, Q-39), phải đủ mọi đồng hồ đang dùng (400 `OPENING_READING_REQUIRED`), ngày đọc theo R4 (400 `OPENING_READING_AFTER_PERIOD`). Hợp đồng thường không đổi.
- **Biên bản nhận phòng bổ sung:** mục "Biên bản bàn giao", "Biên bản nhận phòng bổ sung".

**Test:** `ImportedContractBillingApiTest` (14, đồng hồ dời được `MutableTestClock`, hôm nay 20/09/2026 rồi 26/09): P.202 kỳ 9 (tiền thuê 01/10–31/10 6.000.000, điện 133 kWh 282.500 từ 3.906, nước 10 m³ 170.000, phí tháng 9 300.000, tổng 6.752.500, `receivableCount` 1); trả sau; lịch theo ngày bắt đầu qua hai kỳ; bốn tổ hợp lịch (tham số hóa); trả xa không dòng tiền thuê và bản tính rỗng không tạo; tính lại kỳ đầu; đổi lịch sau khi nhập; báo trả trước mốc dồn quyết toán; rút ngắn trước mốc; gợi ý hoàn 2.129.032; luồng trả phòng đến `ENDED`. `SettlementCalculatorTest` thêm 6. Trước khi sửa, kỳ 9 của P.202 thu tiền thuê tháng 6 đến tháng 10 (30.000.000).

Rà soát việc 3, làm ở việc 4: `firstPeriodBillsRentFromDayAfterPaidThroughForAllFourSchedules` kiểm thêm đúng một dòng, ngày cuối và giá của dòng (m2); `noticeAfterPaidThroughBeforeNextPeriodBillsRemainderInSettlement` (đã trả đến 30/09, ra 10/10, chưa kỳ nào chốt: quyết toán có dòng 01/10–10/10 = 1.935.484, không gợi ý hoàn; m3); `openingReadingCannotBeRedatedAfterClosedReadingThatUsesIt` (m1, dưới); `partlyPaidMonthRecipeBillsOnlyFromNextRentMonth` (R8). `ImportedContractBillingApiTest` lên 17.

**Hạn ngày đọc khi sửa chỉ số mở đầu** (rà soát việc 3, m1; mặc định của nhóm xây, chờ chủ dự án duyệt): trên `PUT /v1/contracts/{id}/move-in-readings` của hợp đồng nhập, ngày đọc không sau ngày sớm hơn giữa ngày đọc của kỳ `OPEN` sớm nhất mà hợp đồng phải đọc và ngày đọc sớm nhất trong các lần đọc kỳ của chính hợp đồng (kể cả kỳ đã chốt; `MeterReadingRepository.earliestPeriodReadingDate`), 400 `OPENING_READING_AFTER_PERIOD`. Trước đây chỉ xét kỳ mở, nên sau khi kỳ 9 chốt (đọc 25/09) chỉ số mở đầu dời được sang 26/09, sau lần đọc đang lấy nó làm mốc. Lúc nhập (hợp đồng mới, chưa có lần đọc kỳ) không đổi.

**Đồng hồ test dời được:** `vn.bmy.leasing.config.MutableTestClock` (bean `@Primary`, cấu hình `MutableTestClock.Config`, mặc định 20/09/2026 10:00 giờ Việt Nam); một Spring context mới, dùng chung cho mọi test của kế hoạch 2e cần dời ngày; mỗi test đặt lại ngày trong `@BeforeEach`.

## Sửa, hủy số dư mở đầu và phát lại (kế hoạch 2e, việc 4)

Q-32, Q-38, Q-39, Q-41; bản thiết kế 8.1b. `ContractImportService.editOpeningBalance`, `ContractImportService.cancelImport`. Không có migration mới. Các quy tắc dưới đây là mặc định của nhóm xây, chờ chủ dự án duyệt, trừ chỗ ghi khác.

### API

| Đường | Quyền | Thân, kết quả |
|---|---|---|
| `PUT /v1/contracts/{id}/opening-balance` | ADMIN (STAFF: 403 `FORBIDDEN`) | `{depositHeldVnd*, openingDebtVnd*, debtDescription, rentPaidThrough*, feesChargedThrough, version*}`; `version` là phiên bản của **số dư mở đầu**; `feesChargedThrough` (`yyyy-MM`) bỏ trống là giữ nguyên → 200 như nhập: hợp đồng đầy đủ (kèm `openingBalance`) cộng `feesChargedThrough` |
| `POST /v1/contracts/{id}/import/cancel` | ADMIN (STAFF: 403 `FORBIDDEN`) | `{version*}`, phiên bản của **hợp đồng** → 200 hợp đồng đầy đủ (`status: CANCELLED`, `openingBalance.status: CANCELLED`) |

### Sửa (thứ tự kiểm)

1. Thân: cọc, nợ không âm, diễn giải tối đa 500 ký tự (400 `VALIDATION_FAILED`); nợ > 0 mà diễn giải trống: 400 `OPENING_DEBT_DESCRIPTION_REQUIRED` (diễn giải cắt khoảng trắng, trống lưu `null`, như lúc nhập).
2. Khóa dòng hợp đồng (`findForUpdate`, lần nạp đầu): không có 404 `CONTRACT_NOT_FOUND`; không phải hợp đồng nhập 409 `CONTRACT_NOT_IMPORTED`.
3. Nạp số dư (sau khóa hợp đồng); `version` lệch: 409 `CONCURRENT_UPDATE`.
4. Hợp đồng và số dư phải `ACTIVE`: không thì 409 `CONTRACT_NOT_ACTIVE` (đã báo trả: hủy báo trả trước; đã hủy: không sửa được).
5. Khóa dòng `unit_copy`, khóa cơ sở (`ContractService.lockUnitAndProperty`), rồi đòi hợp đồng **chưa có bản tính nào**, mọi loại, kể cả bản đã hủy (`ReceivableRepository.existsByContractId`): có thì 409 `OPENING_BALANCE_LOCKED`. Q-32 nói "chưa có bản tính kỳ nào"; nhóm xây hiểu chặt hơn (rà soát việc 3): khi đã có dòng `RENT`, nâng mốc thì thu trùng, hạ mốc thì hở (xem trước quyết toán lỗi), sau khi chốt quyết toán mốc lớn hơn làm tính lại quyết toán lỗi. Bản đã hủy vẫn tính: nó đã đi sang Tài chính và giữ khoảng kỳ của nó.
6. `rentPaidThrough` **chỉ kiểm khi khác giá trị đang lưu**: `requireRentPaidThrough` với lịch, ngày bắt đầu và ngày kết thúc hiện tại của hợp đồng (400 `RENT_PAID_THROUGH_AFTER_END`, `RENT_PAID_THROUGH_NOT_MONTH_END`; R2, R7). Lý do (rà soát việc 3): đổi lịch sau khi nhập có thể làm mốc cũ không còn là cuối tháng tiền thuê; sửa riêng số nợ không được bị chặn vì thế.
7. `feesChargedThrough` **chỉ kiểm khi gửi lên và khác giá trị đang lưu**: từ tháng liền trước tháng bắt đầu đến tháng hiện tại (400 `VALIDATION_FAILED`), không trước giá trị mặc định tính lại lúc sửa (400 `FEES_CHARGED_THROUGH_TOO_EARLY`; R5).
8. Ghi: `OpeningBalance.set`; cọc của hợp đồng theo `depositHeldVnd` (`Contract.changeDeposit`); con trỏ phí ghi vào `contract_billing_state`. Không đổi gì: 200, không ghi, không sự kiện (`updated_at` giữ nguyên).

**Phiên bản, sự kiện:** có đổi thì số dư tăng đúng 1 và phát đúng một `OpeningBalanceUpserted` (`OpeningBalanceEvents.publish`, tự flush). Chỉ con trỏ phí đổi (dòng số dư không bẩn): ép tăng phiên bản số dư (`PESSIMISTIC_FORCE_INCREMENT`) và vẫn phát một tin, để lần sửa sau với phiên bản cũ nhận 409 (Q-41), như quy ước "chỉ bảng con đổi" của hợp đồng. Cọc đổi: thêm một `ContractUpserted` qua `ContractService.commit` (phiên bản hợp đồng + 1). `ContractUpserted` không mang cọc, nên thân tin giống bản trước trừ phiên bản; làm theo quy ước sẵn có (đổi lịch, ghi đè phí cũng phát dù thân tin không mang các cột đó). Cọc không đổi: hợp đồng không đổi, không `ContractUpserted`. Không có bản tính nên không có gì để tính lại.

### Hủy hợp đồng nhập

Thứ tự khóa: các dòng biên bản của hợp đồng (`HandoverRepository.findIdsByContractId`, theo mã, rồi `findForUpdate` từng dòng) → dòng hợp đồng (`findForUpdate`, lần nạp đầu) → `unit_copy` → khóa cơ sở → tệp → lần đọc. Khóa biên bản **trước** hợp đồng đúng thứ tự chung (biên bản → hợp đồng). Nếu chỉ đọc biên bản không khóa sau khi giữ hợp đồng như bản giao việc gợi ý, việc xóa biên bản nháp sẽ chờ khóa dòng biên bản trong khi khóa biên bản (`POST /v1/handovers/{id}/lock`, giờ lấy biên bản rồi hợp đồng) chờ hợp đồng: khóa chéo. Vì vậy `HandoverService.lock` giờ khóa dòng hợp đồng với **mọi** biên bản và từ chối hợp đồng `CANCELLED` (409 `CONTRACT_NOT_ACTIVE`): hoặc hủy thấy biên bản đã khóa, hoặc khóa thấy hợp đồng đã hủy (hay biên bản đã bị xóa: 404).

Thứ tự kiểm: 404 `CONTRACT_NOT_FOUND`; phiên bản hợp đồng, hoặc danh sách biên bản đọc lại sau khi khóa hợp đồng khác danh sách đã khóa (409 `CONCURRENT_UPDATE`; vòng sửa 1, minor 1); 409 `CONTRACT_NOT_IMPORTED`; hợp đồng và số dư `ACTIVE` (409 `CONTRACT_NOT_ACTIVE`; đã báo trả thì hủy báo trả trước); dưới khóa cơ sở, chưa có bản tính nào (409 `OPENING_BALANCE_LOCKED`; có rồi thì T lùi về ngày bắt đầu và tính lại từ đầu); khóa ghi các dòng kỳ đang mở theo tháng (`BillingPeriodRepository.lockOpenOfProperty`, như chốt quyết toán); không có biên bản đã khóa (409 `IMPORT_HAS_LOCKED_HANDOVER`; phụ lục chỉ có trên biên bản đã khóa nên cũng bị chặn theo); không có khoản phát sinh nào (409 `IMPORT_HAS_CHARGES`; phán quyết R10, mặc định của nhóm xây, chờ chủ dự án duyệt: khoản của hợp đồng đã hủy không lên hóa đơn nào, nên người vận hành xóa khoản trước; khoản của kỳ đang mở xóa được).

**"Chưa có bản tính" không phải "chưa có kỳ nào tính tới":** kỳ đã chốt mà bỏ qua hợp đồng vì không có gì để thu (`NOTHING_TO_CHARGE`, Q-51; ví dụ đã trả tiền thuê xa và phòng không đồng hồ, không phí) không tạo bản tính, nên vẫn sửa, hủy được.

**Lập biên bản và thêm khoản phát sinh chạy lần lượt với hủy** (vòng sửa 1): `HandoverService.create` nạp hợp đồng bằng `findForUpdate` (lúc đó chưa giữ khóa biên bản nào; sau đó chỉ chèn biên bản mới); hủy đang giữ hợp đồng thì lập chờ rồi thấy `CANCELLED` (409 `CONTRACT_NOT_ACTIVE`); lập xong trước thì hủy thấy danh sách biên bản đổi (409 `CONCURRENT_UPDATE`) hoặc đã khóa luôn biên bản mới và xóa nó. `OneOffChargeService.add` (kỳ đang mở) đọc lại trạng thái hợp đồng từ database sau khi lấy khóa chia sẻ dòng kỳ (`ContractRepository.findStatus`): hủy giữ khóa ghi dòng kỳ nên lần thêm chờ, rồi thấy hợp đồng đã hủy (409 `CONTRACT_NOT_ACTIVE`, không chèn); lần thêm xong trước thì hủy (chờ dòng kỳ) thấy khoản đó (409 `IMPORT_HAS_CHARGES`).

Ghi: khóa một lượt (theo mã) mọi tệp sắp xóa (tệp mọi trạng thái của biên bản nháp, `StoredFileRepository.findIdsByOwners`, và ảnh của lần đọc nhận phòng, `MeterService.moveInPhotos`); xóa lần đọc `MOVE_IN` (`MeterService.removeMoveInReadings`, như `removeMoveOutReadings`), xóa biên bản nháp (hạng mục theo), rồi xóa tệp của chúng (bản ghi rồi kho; kho lỗi thì cả giao dịch quay lại); xóa dòng lịch (phòng nhập lại được ngay) và dòng `contract_billing_state`; hợp đồng `CANCELLED` qua `ContractService.commit` (một `ContractUpserted`, phiên bản + 1); số dư `CANCELLED` (một `OpeningBalanceUpserted`, phiên bản + 1). Sau khi hủy T của hợp đồng không còn chịu ảnh hưởng của mốc (chỉ số dư `ACTIVE` được tính; `rentCalculatedThrough` trả null).

Lần đọc kỳ đã nhập cho hợp đồng ở kỳ đang mở (nếu có) được giữ: chúng mang mã hợp đồng đã hủy nên thành "của khách trước" với hợp đồng sau trên phòng (quy tắc lần đọc cũ của `ReadingService.isStale`: chốt kỳ đòi nhập lại cho hợp đồng đang ở, nên giữ là an toàn). Khoản phát sinh thì chặn hủy (R10, trên).

### Đua với chốt kỳ

Chốt kỳ tạo bản tính khi giữ khóa cơ sở; sửa và hủy đọc "có bản tính chưa" sau khi lấy khóa đó. Nên: sửa xong trước thì kỳ tính theo mốc mới; kỳ chốt trước thì sửa nhận 409 `OPENING_BALANCE_LOCKED`; không bao giờ kỳ tính theo mốc cũ mà sửa vẫn 200 (`editRacingPeriodCloseIsSerialized`, luồng thật, kiểm dòng tiền thuê nối liền từ mốc cuối cùng + 1). Tương tự hủy (`cancelRacingPeriodCloseIsSerialized`: hoặc hợp đồng đã hủy và kỳ không có bản tính của nó, hoặc hủy 409).

### Phát lại (Q-38)

`RepublishService.republishAll` phát thêm `OpeningBalanceUpserted` của mọi số dư mở đầu (cả `CANCELLED`, theo mã hợp đồng) với phiên bản đang lưu, sau bản tính, trong cùng giao dịch `REPEATABLE READ`; `publish` gọi `saveAndFlush` nhưng số dư không đổi nên không có câu lệnh nào, phiên bản giữ nguyên. Kết quả và thân 202 thêm `openingBalances`. `infra/smoke.sh` không gọi phát lại của leasing nên không phải sửa.

### Mã lỗi mới

`CONTRACT_NOT_IMPORTED` (409), `OPENING_BALANCE_LOCKED` (409), `IMPORT_HAS_LOCKED_HANDOVER` (409), `IMPORT_HAS_CHARGES` (409, vòng sửa 1); dùng lại `CONTRACT_NOT_FOUND`, `CONCURRENT_UPDATE`, `CONTRACT_NOT_ACTIVE`, `VALIDATION_FAILED`, `OPENING_DEBT_DESCRIPTION_REQUIRED`, `RENT_PAID_THROUGH_AFTER_END`, `RENT_PAID_THROUGH_NOT_MONTH_END`, `FEES_CHARGED_THROUGH_TOO_EARLY`, `FORBIDDEN`.

**Cho kế hoạch 3:** sửa chỉ con trỏ phí phát `OpeningBalanceUpserted` với phiên bản cao hơn mà thân tin (cọc, nợ, diễn giải, mốc, trạng thái) giống hệt bản trước: Tài chính không được ghi đảo rồi ghi lại khi số tiền không đổi.

Vòng sửa 1 thêm 6 test vào `OpeningBalanceApiTest` (lên 28): hủy khi còn khoản phát sinh 409 rồi xóa khoản thì hủy được; một kết nối riêng giữ khóa chia sẻ dòng kỳ và chèn khoản, hủy phải chờ rồi 409 `IMPORT_HAS_CHARGES`; một kết nối riêng giữ khóa ghi dòng kỳ và đổi hợp đồng sang `CANCELLED`, lần thêm khoản đang chờ nhận 409 `CONTRACT_NOT_ACTIVE`, không chèn; thêm khoản đua hủy (chỉ hai kết quả hợp lệ); lập biên bản đua hủy (không bao giờ còn biên bản trên hợp đồng đã hủy; trước khi sửa thì có); sửa với phiên bản số dư cũ sau lần sửa chỉ con trỏ phí 409.

**Test:** `OpeningBalanceApiTest` (22 ở lần đầu, đồng hồ `MutableTestClock`, cùng context với `ImportedContractBillingApiTest`): sửa trước kỳ đầu (phiên bản 1, một tin mỗi loại, cọc hợp đồng theo, `GET` thấy phiên bản mới); sửa không đổi cọc không đụng hợp đồng; dời mốc 30/09 → 31/10 thì kỳ 9 không có dòng tiền thuê; sửa không đổi gì không ghi, không tin; phiên bản lệch 409; đã có bản tính 409 (cả khi bản tính đã hủy, cho cả sửa và hủy); kiểm như nhập theo lịch hiện tại, mốc cũ không còn hợp lệ vẫn giữ được khi chỉ sửa cọc; con trỏ phí (cận, chỉ con trỏ đổi vẫn tăng phiên bản, kỳ 9 không thu phí tháng 9; giá trị không đổi không bị kiểm lại khi mặc định đã dời); hợp đồng thường 409, không có 404; đã báo trả 409; nhân viên 403 cả hai đường; sửa đua chốt kỳ; hủy (dòng lịch, lần đọc, biên bản nháp, con trỏ phí bị xóa, hai tin `CANCELLED` phiên bản 1, T null, sửa và hủy lại 409); phiên bản hợp đồng lệch 409; hủy sau bản tính 409; biên bản đã khóa 409; biên bản lập xen trên hợp đồng đã hủy không khóa được; phòng nhập lại ngay và kỳ 9 chỉ tính hợp đồng mới; hủy đua chốt kỳ; phát lại gồm hai số dư (một đã hủy) với phiên bản đang lưu. `HandoverFilesApiTest` thêm 1 (kho MinIO thật: hủy xóa ảnh đồng hồ của lần đọc mở đầu, ảnh và chữ ký của biên bản nháp, cả bản ghi lẫn tệp trên kho). `RepublishConsistencyTest` thêm 1 (sửa số dư giữa lúc phát lại: tin phát lại mang phiên bản 0 với cọc cũ, tin của lần sửa phiên bản 1 với cọc mới). `RepublishApiTest` kiểm `openingBalances` 0.

### Tệp đính kèm (Q-49)

Dùng lại `FileService` và đường `/v1/files/{id}/complete`, `/download-url`, `DELETE` của mục "Tệp". Loại tệp `contract-file` (PDF, DOCX, tối đa 20 MB; cấu hình `bmy.files.kinds`), khóa kho `leasing/contract-file/<uuid>`.

| Đường | Quyền | Kết quả |
|---|---|---|
| `POST /v1/contracts/{id}/attachments` | ADMIN, STAFF | thân `{label*, contentType*, sizeBytes*}`; `label` ∈ `SIGNED_CONTRACT`, `APPENDIX`, `OTHER` (khác: 400 `VALIDATION_FAILED`) → 201 `{fileId, url, headers, expiresAt}` như tệp của khách |
| `GET /v1/contracts/{id}/attachments` | ADMIN, STAFF | `[{fileId, label, contentType, sizeBytes, attachedAt, attachedBy}]`, chỉ tệp `ATTACHED`, theo thứ tự đính kèm |

Quy tắc: đính được ở mọi trạng thái hợp đồng trừ `CANCELLED` (409 `CONTRACT_CANCELLED`); không có hợp đồng: 404 `CONTRACT_NOT_FOUND` (cả khi xem danh sách; hợp đồng đã hủy vẫn xem được danh sách). Không giới hạn số tệp mỗi hợp đồng. Xóa (`DELETE /v1/files/{id}`, Q-53): STAFF chỉ xóa được tệp của hợp đồng còn `DRAFT`; hợp đồng đã kích hoạt (mọi trạng thái khác `DRAFT`) chỉ ADMIN xóa được, STAFF nhận 403 `FORBIDDEN`; mỗi lần xóa có một dòng log `INFO` (mục "Tệp"). `attachedBy` là `created_by` của bản ghi tệp, tức người xin đường tải lên. Kiểu không phải PDF/DOCX: 400 `FILE_TYPE_NOT_ALLOWED` (từ `UploadPolicy`, kiểm trước khi tạo bản ghi). `FileService.requireOwner` có nhánh `CONTRACT` kiểm hợp đồng tồn tại và chưa hủy; `FileService.attachedOfContract` trả danh sách. Tệp `PENDING` không hiện trong danh sách và bị `PendingFileCleanup` dọn sau 24 giờ như mọi tệp.

### Lịch phòng chỉ đọc (`OccupancyController`, `OccupancyService`, `OccupancyQueryRepository`)

Chỉ đọc từ bảng `occupancy` (xem mục "Kích hoạt"): chỉ hợp đồng đã kích hoạt có dòng, nháp không chiếm chỗ. Truy vấn dùng toán tử khoảng của PostgreSQL (`during && daterange(từ, đến + 1)`), không tải cả bảng. Mọi ngày trong yêu cầu và phản hồi là ngày **bao gồm cả hai đầu** (`to` của dòng lịch = cận trên lưu trừ một ngày; không thời hạn, tức cận trên `infinity`, thì `to` là `null`). Lưu ý: ở PostgreSQL, `daterange` với `infinity` là cận hữu hạn nên `upper_inf` là `false`; mã so `upper(during) = 'infinity'`.

| Đường | Quyền | Kết quả |
|---|---|---|
| `GET /v1/units/{id}/occupancy?from=&to=` | ADMIN, STAFF | `[{sourceType, contractId, from, to, tenantName, status}]`, dòng chồng khoảng hỏi, theo ngày bắt đầu. `tenantName` chỉ là họ tên (không điện thoại, không giấy tờ) |
| `GET /v1/properties/{id}/occupancy?from=&to=` | ADMIN, STAFF | `[{unitId, code, name, occupancy[...]}]` theo mã phòng; phòng không có dòng nào vẫn có mặt (`occupancy` rỗng); phòng ngừng dùng (`active = false`) bị bỏ |
| `GET /v1/units/{id}/availability?from=&to=` | ADMIN, STAFF | `{available, conflicts[{from, to}], freeFrom}` |

- `from` bắt buộc; `to` bắt buộc ở hai đường `occupancy`, tùy chọn ở `availability` (bỏ trống là hỏi không thời hạn). `from > to`: 400 `VALIDATION_FAILED`. Hai đường `occupancy`: `to` quá `from` cộng 24 tháng: 400 `RANGE_TOO_LONG` (đúng 24 tháng vẫn được); `availability` không giới hạn khoảng.
- Phòng hoặc cơ sở không có trong bản sao: 404 `UNIT_NOT_FOUND`, `PROPERTY_NOT_FOUND`.
- **`available`** là `conflicts` rỗng. **`conflicts`** là các dòng lịch chồng khoảng hỏi. Hai dòng liền kề không chồng: phòng bận đến 30/11 thì hỏi 01/12 trở đi là trống.
- **`freeFrom`** là ngày đầu tiên không nhỏ hơn `from` mà không dòng lịch nào phủ (đi từ `from`, gặp dòng bắt đầu không sau con trỏ thì đẩy con trỏ tới ngày sau ngày cuối dòng đó); `null` khi một dòng không thời hạn phủ tới vô cùng. Ví dụ: bận đến 30/11, hỏi 20/11 đến 20/12 → `available false`, `freeFrom 2026-12-01`. Khi `from` đã trống thì `freeFrom = from`, dù sau đó còn dòng lịch khác (đó là việc của `conflicts`).

**Test:** `ContractAttachmentApiTest` (4 ở việc 11, nay 8; MinIO thật qua `LeasingFilesTestBase`), `OccupancyApiTest` (7, đồng hồ cố định 15/08/2026).

## Bộ điền mẫu DOCX và số tiền bằng chữ (kế hoạch 2e, việc 5; Q-49)

Hai lớp Java thuần ở gói `service`, không Spring, không trạng thái, không thêm thư viện: DOCX đọc như tệp zip bằng `java.util.zip`, XML đọc bằng bộ đọc luồng (SAX) và DOM của JDK, ghi bằng bộ biến đổi của JDK (`newDefaultInstance`, nên không bị thư viện XML khác trên classpath thay chỗ). Bản thân hai lớp không có API, không lưu gì; việc 6 dùng chúng cho mẫu hợp đồng của cơ sở (mục ngay sau). Với đầu vào hỏng hay nguy hiểm, `inspect`, `placeholders`, `unfillablePlaceholders` và `fill` chỉ ném `DocxTemplateException` (lỗi đọc zip bất kỳ thành `NOT_ZIP`, lỗi đọc XML bất kỳ thành `INVALID_XML`).

**Tính hợp lệ của tệp ra chỉ được kiểm về cấu trúc** (đọc lại zip theo tiêu đề cục bộ và theo thư mục trung tâm bằng `ZipFile`, kiểm kích thước và CRC, phân tích lại mọi phần XML, duyệt tiêu đề cục bộ: không data descriptor, không zip64). **Chưa ai mở một tệp sinh ra bằng Word**; việc 7 hoặc chủ dự án mở thử một tệp sinh từ mẫu thật.

### `DocxTemplate`

| Phương thức | Kết quả |
|---|---|
| `placeholders(byte[] docx)` | `Set<String>` tên mọi chỗ điền `{{ten}}` (`ten` gồm `a-z`, `0-9`, `_`), không trùng, xếp theo tên |
| `unfillablePlaceholders(byte[] docx)` | Tên có ít nhất một chỗ điền nằm ở chỗ bộ điền không xử lý được (dưới đây); mẫu tốt thì rỗng |
| `inspect(byte[] docx)` | `Inspection(placeholders, unfillable, malformed)` trong một lần đọc (việc 6 dùng khi tải mẫu lên, từ chối khi `unfillable` hoặc `malformed` khác rỗng) |
| `fill(byte[] docx, Map<String,String> values)` | `byte[]` tệp DOCX đã điền |

- **Nơi tìm:** `word/document.xml`, `word/header*.xml`, `word/footer*.xml` (tên so không phân biệt hoa thường), và mọi phần có loại nội dung đầu trang hay chân trang (`…wordprocessingml.header+xml`, `…footer+xml`) dù tên gì (ví dụ `word/f1.bin`); trong từng đoạn `w:p`, kể cả đoạn trong ô bảng và trong ô chữ của hình vẽ (đoạn lồng được xử lý riêng; ô chữ thật của Word nằm trong `mc:AlternateContent` với hai bản `mc:Choice` và `mc:Fallback`, cả hai được điền). Chỗ điền không vượt ranh giới đoạn. Phần khác (`docProps/core.xml`, chú thích cuối trang...) không được tìm.
- **Chữ sai dạng (`malformed`):** một *cặp* ngoặc là một dãy dấu mở `{` (tính từ đầu dãy) + chữ không có ngoặc nhọn + một dãy dấu đóng `}`. Cặp là chỗ điền khi đúng hai dấu mở, đúng hai dấu đóng và phần giữa là tên hợp lệ (1–64 ký tự `a-z0-9_`); mọi cặp khác là sai dạng: phần giữa có khoảng trắng, chữ hoa, gạch ngang, rỗng (`{{}}`) hay quá 64 ký tự; dãy ngoặc dài hơn hai (`{{{a}}}`, `{{b}}}`). Một cặp lồng trong cặp khác (`{{ {{a}} }}`) cũng sai dạng. Hai lỗi gõ hay gặp cũng là sai dạng (vòng sửa 1 của việc 6): thiếu một ngoặc đóng `{{ten_khach}` và thiếu một ngoặc mở `{ten_khach}}` (tên hợp lệ, đúng hai ngoặc một bên và một ngoặc bên kia); `{{a}}` đứng sát ngoặc của chữ thường (`{x}{{a}}{y}`) không bị ảnh hưởng. Chữ sai dạng dài quá 80 ký tự được báo bằng 64 ký tự đầu và `…`. **Ngoặc đứng lẻ được phép:** `{{` hay `}}` không thành cặp (ví dụ "ký hiệu {{ trong văn bản", kể cả khi sau nó có một chỗ điền thật nhưng không có `}}` đóng bên ngoài) là chữ thường, không báo, không đụng (mặc định của nhóm xây, chờ chủ dự án duyệt). Sai dạng không phải chỗ điền, được báo để việc 6 từ chối mẫu.
- **Cách điền:** nối chữ của các `w:t` trong đoạn, tìm chỗ điền trên chuỗi nối; giá trị ghi vào `w:t` chứa `{{` của chỗ điền (giữ định dạng của đoạn chữ đó), phần còn lại của chỗ điền bị xóa khỏi các `w:t` sau (các `w:t` rỗng còn lại, hợp lệ). Chữ ngoài chỗ điền giữ nguyên đoạn chữ và định dạng. `w:t` đã sửa có `xml:space="preserve"`. Giá trị ghi qua DOM nên `&`, `<`, `>` được thoát; dấu tiếng Việt giữ nguyên byte, cả dạng dựng sẵn lẫn dạng tổ hợp (không chuẩn hóa Unicode). `\n` và `\r\n` thành `w:br`, `\t` thành `w:tab` (thêm so với kế hoạch, mặc định của nhóm xây, chờ chủ dự án duyệt), là phần tử anh em trong cùng `w:r`. Ký tự XML 1.0 không cho phép (mã dưới 0x20 trừ tab, xuống dòng; nửa cặp thay thế lẻ; U+FFFE, U+FFFF): `IllegalArgumentException` nêu tên trường.
- **Điền được khi chỗ điền bị tách:** giữa các `w:t` của nó chỉ có ranh giới đoạn chữ (`w:r`, `w:rPr`), `w:proofErr`, dấu trang (`w:bookmarkStart`, `w:bookmarkEnd`), `w:lastRenderedPageBreak`, `w:permStart`/`End`, dấu vùng chú thích và vùng di chuyển, chữ đã xóa khi theo dõi thay đổi (`w:del`, `w:moveFrom`: cả cây con bị bỏ qua, chữ trong đó không ghép vào chỗ điền, không được tìm, không bị lưới an toàn báo, và giữ nguyên trong tệp ra), hoặc vỏ `w:hyperlink`, `w:smartTag`, `w:sdt`/`w:sdtContent`, `w:ins`, `w:moveTo`, `w:customXml`, `w:dir`, `w:bdo`.
- **Báo nhưng không điền (nằm trong `unfillable`):** chỗ điền vắt qua bất kỳ phần tử nào khác: `w:tab`, `w:br`, `w:cr`, `w:sym`, mã trường (`w:fldChar`, `w:instrText`, ranh giới `w:fldSimple`), hình vẽ, phần tử không thuộc không gian tên WordprocessingML; và chỗ điền nằm trong phần tử bộ điền không đi vào (`mc:AlternateContent` đặt thẳng ở mức đoạn, `w:ruby`...; tìm được nhờ lưới an toàn quét mọi `w:t` của đoạn, trừ chữ trong `w:del`/`w:moveFrom`, mà lối duyệt không tới). Một tên vừa có chỗ điền được vừa có chỗ không điền được thì nằm trong `unfillable`. Việc 6 từ chối mẫu có `unfillable` khác rỗng với thông báo nêu tên; người soạn gõ lại chỗ điền liền một mạch trong Word.
- **`fill` không bao giờ ra hợp đồng điền dở:** mẫu có `unfillable` hoặc `malformed` khác rỗng thì `DocxTemplateException` `UNFILLABLE_PLACEHOLDER`, thông báo nêu từng tên. Sau đó kiểm thiếu giá trị: tên nào không có trong `values` hoặc mang `null` thì `IllegalArgumentException` (không phải `DocxTemplateException`) "Thiếu giá trị cho chỗ điền: {{a}}, {{b}}". Giá trị thừa bị bỏ qua. Giá trị được chèn nguyên văn: `{{x}}`, `$1`, `\` trong giá trị không bị hiểu thành cú pháp, không bị tìm chỗ điền lần nữa; giá trị rỗng xóa chỗ điền.
- **Độ phức tạp:** tìm chỗ điền, kiểm ranh giới (tìm nhị phân), điền (hai con trỏ trên hai danh sách đã xếp) và tìm chữ sai dạng (biểu thức chính quy với lượng từ chiếm hữu, chỉ bắt đầu ở đầu dãy ngoặc) đều tuyến tính theo kích thước đoạn. Một đoạn 100.000 `w:t` `{{a}}` (hoặc 99.000 kèm `w:tab`): khoảng 0,35 đến 0,55 s cho soát và điền (bản đầu, bậc hai, với 50.000 đoạn chữ: 6,5 đến 7,8 s và 35 s).
- **Bộ nhớ:** chỉ các phần được tìm chỗ điền được dựng cây DOM (không hoãn: `defer-node-expansion` tắt, để không giữ hai bản), **cộng lại** tối đa 5 MB và **100.000** phần tử XML (đếm ở lượt đọc luồng, trước khi dựng cây; vượt: `TOO_LARGE`; phán quyết R12 hạ từ 200.000 xuống ở vòng sửa 1 của việc 6). Đoạn không có ký tự `{` không được dựng cấu trúc nào; lưới an toàn chạy một lượt cho cả phần. Đo ở vòng sửa 2 của việc 5 bằng một JVM riêng (`-Xmx`, gồm cả bản sao tài liệu của bộ thử, khoảng 10–20 MB), khi giới hạn còn 200.000: trường hợp xấu nhất được nhận lúc đó (66.600 đoạn, đoạn nào cũng có chỗ điền, 199.803 phần tử, 3,4 MB; hoặc 40.000 đoạn dài, 5,1 MB) soát và điền xong với `-Xmx128m`, hỏng với `-Xmx96m`. Với 100.000 phần tử, cây DOM của trường hợp xấu nhất nhỏ đi khoảng một nửa (chưa đo lại riêng); trường hợp 40.000 đoạn dài (120.000 phần tử) nay bị từ chối. Việc 6 cho tối đa 2 lượt điền cùng lúc (`FillPermits`, dùng cả cho bước kiểm khi tải mẫu lên), nên hai lượt xấu nhất vừa heap 384 MB còn dư; tệp 5,4 MB toàn `<w:p/>` (nén còn vài KB) bị từ chối ngay ở bước đếm kích thước.
- **Tệp ra:** mục zip giữ thứ tự, tên, cách nén (`STORED` vẫn `STORED`) và thời gian; nội dung mọi mục không có chỗ điền được sửa chép nguyên byte (phần XML không có chỗ điền không bị ghi lại). Phần đã sửa giữ nguyên byte khai báo `<?xml ... standalone="yes"?>`, BOM nếu có và khoảng trắng sau khai báo; thân do bộ biến đổi của JDK ghi (UTF-8, không thụt dòng): mọi khai báo không gian tên còn nguyên nhưng thứ tự thuộc tính có thể đổi, ký tự ngoài mặt phẳng cơ bản (biểu tượng cảm xúc) ghi thành tham chiếu số `&#128512;`. Kích thước và CRC đặt trước khi ghi (kích thước nén tính trước bằng cùng bộ nén của `ZipOutputStream`), nên không mục nào có data descriptor; không có zip64 (dưới giới hạn). Mục chỉ có trong thư mục trung tâm mà không có tiêu đề cục bộ bị bỏ (zip đọc tuần tự bằng `ZipInputStream`).
- **Hạn của mẫu (biết trước):** không lặp dòng bảng theo danh sách (người ở cùng điền thành một đoạn chữ, nhiều dòng thì dùng `\n`); phần XML chứa chỗ điền phải mã hóa UTF-8 (Word luôn ghi UTF-8); thân, đầu trang và chân trang cộng lại không quá 5 MB và 200.000 phần tử; **mọi phần XML lồng quá 100 tầng bị báo `INVALID_XML`** (100 tầng vẫn nhận); **mẫu có biểu đồ Word (chart) hoặc đối tượng nhúng bị từ chối** (`ACTIVE_CONTENT`, quan hệ `package` của biểu đồ, `oleObject`); trường trong hộp chữ của Word (nằm trong `mc:AlternateContent`, ví dụ số trang trong hộp chữ ở chân trang) bị từ chối; ảnh SVG có `DOCTYPE` bị từ chối (`DOCTYPE`, vì mọi phần có loại nội dung chứa `xml` đều được quét).

**Thứ tự kiểm khi nạp** (ở cả `inspect` lẫn `fill`): đọc zip (số mục, tổng dung lượng, tên, trùng tên) → macro → có `word/document.xml` → đọc luồng `[Content_Types].xml` (loại nội dung `oleObject`/`activeX` bị từ chối) → tổng byte các phần được tìm chỗ điền (quá 5 MB: `TOO_LARGE`) → một lượt đọc luồng (SAX, không dựng cây) **mọi phần có tên `.xml`/`.rels` hoặc có loại nội dung (Override cho đúng phần, không có thì Default theo đuôi) là XML thật: `application/xml`, `text/xml` hay kết thúc bằng `+xml`** (bỏ tham số sau `;`, không phân biệt hoa thường), dù tên gì; loại nhị phân của OOXML có chữ "openxmlformats" (phông nhúng `obfuscatedFont` `.odttf`, `printerSettings` `.bin`, bảng tính `.xlsx` nhúng của biểu đồ) không bị quét nữa (vòng sửa 1 của việc 6; trước đó bị từ chối nhầm là `INVALID_XML`). Mục thư mục (tên kết thúc bằng `/`) mang dữ liệu, hoặc có loại nội dung của phần được tìm chỗ điền: `UNSAFE_ENTRY_NAME` (nó lọt lượt đọc luồng mà vẫn được dựng cây); thư mục rỗng thì được. Lượt đọc luồng kiểm cú pháp, `DOCTYPE`, độ sâu, mã trường (gồm cả `w:delInstrText`, mã đã xóa khi theo dõi thay đổi; mã trường xuất hiện sau `separate` trong cùng trường được nối vào và trường được kiểm lại ở `end`), trộn thư, quan hệ; đếm phần tử của các phần được tìm chỗ điền (quá 100.000: `TOO_LARGE`, dừng ngay) → phần chính đúng là tài liệu Word → đọc thành cây DOM chỉ các phần được tìm chỗ điền. Phần không được tìm chỗ điền (kiểu dáng, đánh số, chủ đề, chú thích cuối trang...) không bao giờ được dựng cây, chỉ chịu giới hạn tổng 20 MB, nhưng vẫn được quét trường và quan hệ.

**Quan hệ (`.rels`):** một quan hệ là *ra ngoài* khi `TargetMode` (sau `strip()`) có mặt và khác `Internal` (không phân biệt hoa thường), hoặc khi `Target` có lược đồ URI (`xxx:`, kể cả ổ đĩa `C:`) hay bắt đầu bằng `\\` hoặc `//`, dù khai chế độ gì. Quan hệ ra ngoài loại `hyperlink` chỉ được với lược đồ `http`, `https`, `mailto`, `tel`; mọi đích khác (`file:`, UNC, `javascript:`, `ms-…:`, đường dẫn tương đối) và mọi quan hệ ra ngoài loại khác: `EXTERNAL_RELATIONSHIP`. Quan hệ trong tệp loại `oleObject`, `package`, `control`, `aFChunk`: `ACTIVE_CONTENT`.

**Mã trường (danh sách cho phép, mặc định của nhóm xây theo phán quyết của người điều phối, chờ chủ dự án duyệt):** từ đầu tiên của mã trường (gom mọi `w:instrText` của một trường, hoặc `w:fldSimple/@w:instr`, bỏ khoảng trắng đầu, không phân biệt hoa thường) phải là một trong `PAGE`, `NUMPAGES`, `SECTIONPAGES`, `SECTION`, `DATE`, `TIME`, `CREATEDATE`, `SAVEDATE`, `PRINTDATE`, `TOC`, `TC`, `REF`, `PAGEREF`, `NOTEREF`, `SEQ`, `STYLEREF`, `HYPERLINK`, `FORMTEXT`, `FORMCHECKBOX`, `FORMDROPDOWN`, `SYMBOL`, `EQ`, `QUOTE`, hoặc là công thức bắt đầu bằng `=`. Mọi tên khác (`LINK`, `DATABASE`, `DDE`, `DDEAUTO`, `INCLUDETEXT`, `INCLUDEPICTURE`, `IMPORT`, `MERGEFIELD` và họ trộn thư, `IF`, `ASK`, `FILLIN`, `MACROBUTTON`, `GOTOBUTTON`, `AUTOTEXT`, tên rỗng...): `ACTIVE_CONTENT`. Trường `HYPERLINK`: **mọi** đối số không phải công tắc (trong ngoặc kép hoặc tới khoảng trắng; chữ trong ngoặc kép không bao giờ là công tắc, nên `"\\srv\x"` là đích) đều là đích và phải theo đúng luật lược đồ của quan hệ `hyperlink` (`EXTERNAL_RELATIONSHIP`); đối số ngay sau `\o`, `\t`, `\l`, `\m` bị bỏ qua (chú thích, khung, chỗ đánh dấu), nên `HYPERLINK \o "tip" "file:///C:/x.docx"` bị từ chối còn chỉ `\l "neo"` thì không có đích (vòng sửa 1 của việc 6; trước đó chỉ xét đối số đầu). **Trường lồng:** một trường (hay `w:fldSimple`) bắt đầu khi trường ngoài còn ở phần mã (chưa tới `separate`) bị từ chối (`ACTIVE_CONTENT`, vì tên có thể do trường trong dựng ra), không có ngoại lệ nào, kể cả công thức `= { NUMPAGES } - 1`; trường nằm trong *kết quả* của trường khác (sau `separate`, như `HYPERLINK` và `PAGEREF` trong kết quả của `TOC`) thì được. `w:instrText` nằm trong `mc:AlternateContent`: `ACTIVE_CONTENT`. `w:mailMerge` (trong `word/settings.xml`): `ACTIVE_CONTENT`.

**Từ chối** (`vn.bmy.leasing.exception.DocxTemplateException`, lớp con của `IllegalArgumentException`, `reason()` là mã ổn định; thông báo có tên mã). **Chi tiết máy đọc được:** `detailKind()` và `detail()` (không phải câu tiếng Việt), để tầng gọi chọn lời nhắn: `ENTRY` (tên mục, ví dụ `word/vbaProject.bin`), `RELATIONSHIP` (đoạn cuối loại quan hệ: `attachedTemplate`, `image`, `hyperlink`, `package`, `oleObject`...), `CONTENT_TYPE`, `FIELD` (tên trường viết hoa; rỗng khi trường không tên), `NESTED_FIELD` (tên trường ngoài), `ELEMENT` (`mailMerge`, `AlternateContent`), `LIMIT` (`2000`, `20 MB`, `5 MB`, `100000`), `NONE`. `detail()` là chữ lấy từ tệp tải lên nên được làm sạch ngay trong `DocxTemplateException` (vòng sửa 1 của việc 6): ký tự điều khiển C0, C1, ký tự định dạng ẩn (điều hướng hai chiều...), nửa cặp thay thế, ngắt dòng/đoạn Unicode thành `?`; dài quá 64 ký tự thì 63 ký tự đầu và `…`.

| Mã | Khi nào |
|---|---|
| `NOT_ZIP` | `null`, rỗng, không phải zip, zip hỏng hoặc cụt; mọi lỗi khi đọc zip |
| `MISSING_DOCUMENT` | Không có `word/document.xml` (không phân biệt hoa thường) |
| `NOT_DOCUMENT` | `_rels/.rels` không có quan hệ `officeDocument` trỏ tới `word/document.xml` (bỏ `/` đầu), hoặc loại nội dung của `/word/document.xml` (lấy `Override` trước, không có thì `Default` của đuôi `xml`) khác `application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml`: tệp mẫu `.dotx` đổi đuôi, phần chính đặt chỗ khác với `word/document.xml` làm mồi, thiếu `_rels/.rels` |
| `MACRO_ENABLED` | Có mục tên kết thúc `vbaProject.bin` hoặc `vbaData.xml` (không phân biệt hoa thường), hoặc `[Content_Types].xml` có `macroEnabled` hay `vbaProject` (bắt cả phần vba đổi tên) |
| `EXTERNAL_RELATIONSHIP` | Quan hệ ra ngoài (định nghĩa ở trên) không phải `hyperlink`: mẫu đính kèm (`attachedTemplate`), ảnh liên kết (`image`), khung, tài liệu con, liên kết OLE...; quan hệ `hyperlink` hay trường `HYPERLINK` có đích không phải `http`, `https`, `mailto`, `tel` |
| `ACTIVE_CONTENT` | Quan hệ trong tệp loại `oleObject`, `package` (cả biểu đồ Word), `control` (ActiveX), `aFChunk` (altChunk); loại nội dung có `oleObject` hay `activeX`; trường ngoài danh sách cho phép, trường lồng trong mã trường, `w:instrText` trong `mc:AlternateContent`, `w:mailMerge`; ở bất kỳ phần nào được quét |
| `TOO_MANY_ENTRIES` | Quá 2.000 mục (đếm khi đọc, trước khi đọc nội dung mục thứ 2.001) |
| `TOO_LARGE` | Tổng byte giải nén quá 20 MB, đếm byte thật trong lúc giải nén (không tin kích thước khai báo, dừng ngay khi vượt); các phần được tìm chỗ điền cộng lại quá 5 MB; hoặc quá 100.000 phần tử XML trong các phần đó (phán quyết R12) |
| `UNSAFE_ENTRY_NAME` | Tên mục rỗng, có đoạn `..` (tách theo `/` và `\`), bắt đầu bằng `/` hay `\`, có ổ đĩa (`C:`), có ký tự điều khiển (kể cả NUL) |
| `DUPLICATE_ENTRY` | Hai mục trùng tên, không phân biệt hoa thường (`Word/Document.xml` cạnh `word/document.xml`) |
| `DOCTYPE` | Một phần được quét có `DOCTYPE` |
| `INVALID_XML` | Một phần được quét hỏng, lồng quá 100 tầng, hoặc lỗi bất kỳ khi đọc XML |
| `UNSUPPORTED_ENCODING` | Phần chứa chỗ điền không mã hóa UTF-8 |
| `UNFILLABLE_PLACEHOLDER` | Chỉ ở `fill`: mẫu có chỗ điền không điền được hoặc sai dạng |

`EXTERNAL_RELATIONSHIP` và `ACTIVE_CONTENT` là quyết định của người điều phối ở vòng sửa 1 và 2 (mặc định của nhóm xây, chờ chủ dự án duyệt). Lưu ý: tài liệu Word tạo từ một mẫu riêng trên máy người soạn thường mang quan hệ `attachedTemplate` ra ngoài và sẽ bị từ chối (phán quyết R11); người soạn gỡ mẫu đính kèm trong Word (Developer → Document Template) rồi lưu lại.

Mọi bộ đọc XML (SAX và DOM): `FEATURE_SECURE_PROCESSING` bật, `disallow-doctype-decl`, tắt thực thể ngoài chung và tham số, không tải DTD ngoài, `ACCESS_EXTERNAL_DTD` và `ACCESS_EXTERNAL_SCHEMA` rỗng, không XInclude, `jdk.xml.maxElementDepth` 100 và `jdk.xml.elementAttributeLimit` 10.000 đặt tường minh (không phụ thuộc cấu hình của máy chạy, nên lối duyệt đệ quy không tràn ngăn xếp), bộ báo lỗi ném lỗi (không in `[Fatal Error]` ra stderr) và bộ giải thực thể luôn từ chối. JDK không nhận một thuộc tính `jdk.xml.*` là lỗi nội bộ: lớp hỏng ngay khi nạp (`ExceptionInInitializerError` bọc `IllegalStateException`), không biến mọi lần tải lên thành `INVALID_XML`. Mỗi phần dùng một bộ đọc mới, không `reset()` (vì `reset()` bỏ mất bộ báo lỗi và bộ giải thực thể). Bộ biến đổi: `FEATURE_SECURE_PROCESSING` bật, `ACCESS_EXTERNAL_DTD` và `ACCESS_EXTERNAL_STYLESHEET` rỗng.

### `VietnameseAmountWords.of(long vnd)`

`6000000` → "Sáu triệu đồng"; `11967742` → "Mười một triệu chín trăm sáu mươi bảy nghìn bảy trăm bốn mươi hai đồng"; `0` → "Không đồng"; `1005000` → "Một triệu không trăm linh năm nghìn đồng"; `21` → "Hai mươi mốt đồng"; `15` → "Mười lăm đồng"; `24` → "Hai mươi tư đồng"; `900000000000` → "Chín trăm tỷ đồng"; `1000000000000` → "Một nghìn tỷ đồng". Quy tắc: nhóm ba chữ số với "nghìn", "triệu", "tỷ" (trên 999 tỷ đọc lặp "nghìn tỷ", "tỷ tỷ"); nhóm toàn 0 bỏ qua; nhóm không đứng đầu đọc đủ "không trăm", hàng chục 0 có hàng đơn vị đọc "linh" (không dùng "lẻ"); "mốt" và "tư" sau hàng chục từ 2, "lăm" sau hàng chục từ 1; chữ đầu viết hoa, cuối có " đồng". Số âm: `IllegalArgumentException`. Cách đọc "linh", "nghìn", "tỷ" là mặc định của nhóm xây theo cách đọc phổ biến trên chứng từ, chờ chủ dự án duyệt.

**Test (Java thuần, không cần Docker):** `DocxTemplateTest` (53 sau vòng sửa 2, 61 sau vòng sửa 1 của việc 6; mẫu thử dựng bằng mã, không có tệp nhị phân trong kho; mẫu cơ bản có `[Content_Types].xml`, `_rels/.rels`, thân, đầu trang, chân trang và ảnh `STORED`). Điền: `fillsSimplePlaceholder`, `placeholderSplitAcrossRunsIsFilled` (ba đoạn chữ đậm, nghiêng, chen `w:proofErr` và dấu trang), `bracesSplitOneCharacterPerRun`, `twoPlaceholdersInOneParagraph`, `valuesAreInsertedLiterallyAndEmptyValueRemovesPlaceholder`, `placeholdersInsideTransparentWrappersAreFilled` (`w:hyperlink`, `w:sdt`, `w:ins`, `w:smartTag`, tách qua ranh giới liên kết), `deletedAndMovedFromTextDoesNotLeakIntoMatches`, `fillsHeaderFooterAndTableCell`, `realisticTextBoxFillsBothAlternateCopies`, `valuesAreXmlEscapedAndKeepDiacritics` (`Nguyễn Thị Ánh & con <1>`, dạng tổ hợp, biểu tượng cảm xúc, khai báo XML giữ nguyên), `namespaceUsedOnlyByIgnorableSurvivesRewrite`, `utf8ByteOrderMarkIsKept`, `storedDocumentIsRewrittenWithCorrectSizeAndCrc`, `largeDeflatedPartIsWrittenCorrectly` (trên 64 KB), `multilineValueBecomesLineBreaks`, `unknownPlaceholderIsReported`, `invalidCharacterInValueIsRejected`, `otherZipEntriesAreByteIdentical`, `placeholdersListsDistinctNamesAndMalformedOnes`, `manyPlaceholdersInOneParagraphIsLinear` và `manyPlaceholdersWithTabsInOneParagraphIsLinear` (90.000 `w:t` trần, hoặc 45.000 kèm `w:tab`, để ở dưới 100.000 phần tử; giới hạn 10 s), `strictNamespaceDocumentIsFilled`, `emptyTextInsidePlaceholderIsFilled`, `worstAcceptedCaseFitsInModestHeap` (90.000 đoạn ngắn với vài chỗ điền; 33.300 đoạn đều có chỗ điền, sát 100.000 phần tử). Không điền được: `placeholderAcrossTabBreakOrFieldIsReportedAndFillRefuses`, `placeholderInsideUnsupportedElementIsReported`, `nameBothFillableAndUnfillableIsUnfillable`, `malformedPlaceholderMakesFillRefuse`. An toàn: `rejectsNonZip`, `rejectsTemplateAndMisplacedMainPart`, `rejectsMacroFile` (cả `vbaData.xml`, phần vba đổi tên, tên viết hoa), `rejectsExternalRelationships`, `rejectsActiveContent`, `rejectsDangerousFieldCodes` (trường tách hai `w:instrText`, `w:fldSimple`, ở chú thích cuối trang; `HYPERLINK`/`PAGEREF` trong kết quả của `TOC` và "Trang X / Y" thì nhận), `fieldNamesFollowAnAllowlist`, `fieldNestedInAnInstructionIsRejected`, `instructionInsideAlternateContentIsRejected`, `hyperlinkFieldTargetFollowsTheSchemeRule`, `relationshipModeAndTargetRules`, `mailMergeIsRejected`, `partsWithXmlContentTypeAreScannedWhateverTheirName`, `malformedCoversBraceRunsNestingAndLength`, `searchedPartsTogetherAreCappedBySizeAndElements` (5,4 MB `<w:p/>` và 700.000 `<w:p/>` bị từ chối dưới 3 s; tổng ba phần quá 5 MB; đúng 100.000 phần tử nhận, 100.001 từ chối), vòng sửa 1 của việc 6 thêm `embeddedFontAndPrinterSettingsAreBinaryNotXml`, `chartWithEmbeddedWorkbookIsActiveContentNotInvalidXml`, `directoryEntryMayOnlyBeEmptyAndNotASearchedPart`, `hyperlinkFieldChecksEveryNonSwitchArgument`, `instructionTextAfterSeparateIsRecheckedAtEnd`, `deletedInstructionTextCounts`, `detailIsCleanedAndCappedAtTheSource`, `commonBraceTyposAreMalformed` (lên 61), `depthBoundaryIs100Levels` (99 và 100 tầng nhận, 101 tầng `INVALID_XML`), `unknownParserPropertyIsAnInternalError`, `rejectsZipBomb` (21 MB số 0 nén còn dưới 200 KB; 2.001 mục; đúng 2.000 mục thì nhận), `searchedPartOver5MbIsRejectedButOtherLargeXmlIsStreamed`, `rejectsUnsafeEntryNames` (kể cả NUL), `rejectsDuplicateEntriesIgnoringCase`, `rejectsNonUtf8SearchedPart`, `rejectsDoctype`, `rejectsMalformedXml`, `deeplyNestedXmlIsInvalidNotStackOverflow` (5.000 tầng). Mọi tệp ra qua `assertValidDocx` (kiểm cấu trúc, không mở bằng Word). `VietnameseAmountWordsTest` (40). `ContractTemplateCheckTest` (10, Java thuần, vòng sửa 2: lời nhắn theo `detail()` cho `attachedTemplate`, ảnh liên kết, liên kết sai lược đồ, quan hệ ra ngoài khác, biểu đồ và gói nhúng, trường bị cấm, trường lồng, trộn thư, OLE, quá nhiều phần tử).

## Mẫu hợp đồng và sinh tệp hợp đồng (kế hoạch 2e, việc 6; Q-49, Q-39, Q-53)

Mỗi cơ sở một mẫu hợp đồng hiện hành: tệp `.docx` có chỗ điền `{{ten_truong}}`, là một tệp loại `contract-template` của `FileService`, chủ là cơ sở (`owner_type = PROPERTY`, `label` = tên tệp gốc). Hệ thống sinh tệp DOCX đã điền cho một hợp đồng và trả thẳng về, không lưu. Mã: `ContractTemplateController`, `ContractDocumentService`, `ContractTemplateFields`, `ContractTemplateCheck`, `FillPermits`, `TemplateInvalidException`/`TemplateInvalidHandler`; đọc tệp trên kho bằng `FileStorage.read` (thêm vào `libs/common` ở việc này, `libs-common.md` mục "Lưu tệp"); điền bằng `DocxTemplate` (mục trên). **Danh sách trường và cách đọc (định dạng tiền, ngày, câu lịch đóng tiền, dòng phí) là đề xuất của nhóm xây, chờ mẫu thật và duyệt của chủ dự án.** Tệp sinh ra mới được kiểm về cấu trúc, **chưa ai mở bằng Word**.

### API

| Đường | Quyền | Kết quả |
|---|---|---|
| `GET /v1/contract-template/fields` | ADMIN, STAFF | `[{name, description, example}]`, 23 trường theo thứ tự cố định của bảng dưới |
| `POST /v1/properties/{id}/contract-template` | ADMIN | thân `{fileName*, contentType*, sizeBytes*}` → 201 `{fileId, url, headers, expiresAt}` như mọi vé tải lên. `fileName` 1–200 ký tự, đuôi `.docx` (không phân biệt hoa thường), không có `/`, `\`, ký tự điều khiển C0, C1, ký tự định dạng ẩn (điều hướng hai chiều U+202A–U+202E, U+2066–U+2069, U+200E, U+200F...) hay ngắt dòng/đoạn Unicode (sai: 400 `VALIDATION_FAILED`); chỉ kiểu `application/vnd.openxmlformats-officedocument.wordprocessingml.document` (khác: 400 `FILE_TYPE_NOT_ALLOWED`), tối đa 2 MB (400 `FILE_TOO_LARGE`), từ `bmy.files.kinds.contract-template`. Cơ sở không có trong bản sao: 404 `PROPERTY_NOT_FOUND` |
| `POST /v1/files/{fileId}/complete` (đường chung) | ADMIN với tệp mẫu (STAFF: 403 `FORBIDDEN`) | 200 `{fileId, sizeBytes, contentType}`; mẫu không hợp lệ: 422 `TEMPLATE_INVALID` (dưới đây); quá nhiều lượt kiểm, sinh tệp cùng lúc: 503 `DOCUMENT_BUSY`; tranh chấp hiếm ở chỉ mục một mẫu mỗi cơ sở: 409 `CONCURRENT_UPDATE` |
| `GET /v1/properties/{id}/contract-template` | ADMIN, STAFF | `{fileId, fileName, sizeBytes, uploadedAt, uploadedBy, fields}`; `uploadedBy` là người xin vé (`created_by`), `fields` là tên các trường mẫu dùng, xếp theo tên (đọc lại tệp trên kho mỗi lần xem; tệp không đọc được thì rỗng và log `WARN`). Chưa có mẫu: 404 `TEMPLATE_NOT_FOUND`; không có cơ sở: 404 `PROPERTY_NOT_FOUND` |
| `DELETE /v1/files/{fileId}` (đường chung) | ADMIN với tệp mẫu (STAFF: 403 `FORBIDDEN`) | 204; xóa bản ghi rồi tệp trên kho, dòng log `INFO` như mọi lần xóa tệp (Q-53) |
| `POST /v1/contracts/{id}/document` | ADMIN, STAFF | 200, thân là tệp DOCX: `Content-Type: application/vnd.openxmlformats-officedocument.wordprocessingml.document`, `Content-Disposition: attachment; filename="<bản ASCII>"; filename*=UTF-8''<bản UTF-8>` (dựng bằng `ContentDisposition` của Spring, RFC 6266/5987; bản ASCII do Spring chuyển tự), `Cache-Control: no-store`. Tên tệp `hop-dong-<mã phòng>-<yyyyMMdd ngày bắt đầu>.docx`; ký tự `/ \ : * ? " < >` `|` và ký tự điều khiển trong mã phòng thành `-`, không có bản sao phòng thì `phong`. Lỗi trả `application/problem+json` cả khi `Accept` là kiểu DOCX |

### Tải mẫu lên và một mẫu mỗi cơ sở

`FileService.complete(fileId, admin)` với tệp `contract-template` chạy hai bước (vòng sửa 1 của việc 6; loại tệp khác vẫn một giao dịch như trước). Không phải quản trị thì 403 trước mọi việc khác.

1. **Bước kiểm, không giao dịch, không giữ khóa nào:** đọc bản ghi (đã gắn thì trả nguyên); `stat` trên kho (chưa có: 409 `FILE_NOT_UPLOADED`; lệch kích thước hay kiểu: xóa tệp, 409 `FILE_MISMATCH`). Rồi **trong `FillPermits`** (cùng giới hạn với sinh tệp; hết chờ: 503 `DOCUMENT_BUSY`, không gắn gì, tệp còn trên kho nên báo xong lại được) đọc tệp (`FileStorage.read`, tối đa kích thước đã khai) và kiểm bằng `ContractTemplateCheck.check` (dưới). Không hợp lệ: xóa tệp trên kho, ghi `INFO` "Từ chối mẫu hợp đồng {fileId} của cơ sở {propertyId} bởi {userId}: {reason}", ném 422; bản ghi còn `PENDING` (không gắn), `PendingFileCleanup` dọn sau 24 giờ; báo xong lại nhận 409 `FILE_NOT_UPLOADED`. Tệp trên kho chỉ ghi được một lần (Q-43), nên byte đã kiểm ở bước này chính là byte được gắn ở bước sau.
2. **Bước gắn, một giao dịch ngắn:** **`PropertyLock` của cơ sở** (khóa tư vấn trong giao dịch, cùng khóa chốt kỳ, mở kỳ, kích hoạt dùng) **rồi khóa dòng tệp**, đúng thứ tự khóa chung (khóa cơ sở → tệp); tệp đã được một lượt song song gắn thì trả nguyên; `stat` lại (tệp còn trên kho không; không: 409 `FILE_NOT_UPLOADED`); khóa và xóa bản ghi từng mẫu cũ đã gắn của cơ sở (theo mã, log `INFO` "Xóa tệp ..." như mọi lần xóa); gắn mẫu mới. Tệp của mẫu cũ chỉ bị xóa trên kho **sau khi giao dịch xác nhận** (kho lỗi: log `WARN` chỉ có mã tệp; tệp mồ côi trên kho, bản ghi đã mất).

Khóa cơ sở là thứ làm hai lượt báo xong mẫu của cùng một cơ sở gắn lần lượt: lượt sau chỉ đọc danh sách mẫu đã gắn sau khi lượt trước xác nhận, nên thấy và xóa mẫu của lượt trước (`concurrentCompletesLeaveExactlyOneTemplate`: hai lượt song song, ba vòng, luôn đúng một mẫu, cả hai 200; bỏ khóa thì một lượt 500 vì chỉ mục duy nhất). Đọc, kiểm tệp và xóa tệp cũ không còn nằm trong lúc giữ khóa cơ sở, nên chốt kỳ, mở kỳ, kích hoạt, quyết toán và mọi lần sửa hợp đồng của cơ sở không phải chờ chúng (`propertyLockAndFileRowAreNotHeldDuringValidation`: khi lượt báo xong đang chờ chỗ trong `FillPermits`, một kết nối khác lấy được khóa cơ sở và khóa dòng tệp ngay). Chỉ mục duy nhất có điều kiện `stored_file_contract_template_uq (owner_id) where kind = 'contract-template' and status = 'ATTACHED'` là lưới an toàn: vi phạm thành 409 `CONCURRENT_UPDATE` (`Constraints.CONTRACT_TEMPLATE_CURRENT`); ràng buộc `stored_file_template_owner_ck` buộc mẫu chỉ thuộc cơ sở và cơ sở chỉ giữ mẫu.

### Kiểm mẫu (`ContractTemplateCheck.check`) và mã lý do

Thứ tự: lỗi tệp (`DocxTemplate.inspect` ném `DocxTemplateException`) → chỗ điền sai dạng → chỗ điền không điền được → trường không có trong danh sách. Mẫu không có chỗ điền nào vẫn hợp lệ. Thân lỗi: `code = TEMPLATE_INVALID`, `reason`, `fields` (chỉ khi có), `detail` là câu tiếng Việt nói người vận hành phải làm gì trong Word; không chép thông báo của bộ đọc XML hay zip.

| `reason` | Khi nào | `fields` | Câu hướng dẫn (tóm tắt) |
|---|---|---|---|
| `NOT_ZIP` | tệp hỏng, tải dở, không phải `.docx` | | Lưu thành "Word Document (*.docx)" rồi tải lại |
| `MISSING_DOCUMENT`, `NOT_DOCUMENT` | không phải tài liệu Word thường (mẫu `.dotx` đổi đuôi...) | | Lưu thành "Word Document (*.docx)", không chọn "Word Template" |
| `MACRO_ENABLED` | có macro | | Lưu lại thành `.docx` không macro |
| `EXTERNAL_RELATIONSHIP` | gắn mẫu Word bên ngoài (`attachedTemplate`), ảnh, khung, tài liệu con liên kết ra ngoài (phán quyết R11: từ chối, không tự gỡ); liên kết tới đích không phải `http`, `https`, `mailto`, `tel` | | Chọn theo `detail()` (kế hoạch 2e việc 5, vòng sửa 2): `attachedTemplate` → Developer → Document Template, xóa đường dẫn mẫu đính kèm; `image` → chèn ảnh thật, không dùng Link to File; `hyperlink` (quan hệ hay trường) → sửa hoặc gỡ liên kết, chỉ dùng http, https, mailto, tel; loại khác → câu chung nêu loại, nhúng nội dung hoặc Break Link |
| `ACTIVE_CONTENT` | OLE, ActiveX, `altChunk`, biểu đồ Word và gói nhúng (`package`), trường ngoài danh sách cho phép, trường lồng trong mã trường, trường trong hộp chữ (`mc:AlternateContent`), trộn thư (`w:mailMerge`) | | Chọn theo `detail()`: `package` → biểu đồ Word và đối tượng nhúng chưa được hỗ trợ trong mẫu, xóa hoặc dán lại dưới dạng ảnh; tên trường → nêu tên trường, Alt+F9 hiện mã trường, xóa hoặc Ctrl+Shift+F9 đổi thành chữ; trường lồng hoặc trong hộp chữ → như trên (Alt+F9); `mailMerge` → Mailings → Start Mail Merge → Normal Word Document; còn lại → xóa đối tượng nhúng |
| `TOO_MANY_ENTRIES`, `TOO_LARGE` | quá 2.000 thành phần, quá 20 MB giải nén, thân/đầu/chân trang cộng lại quá 5 MB hoặc quá 100.000 phần tử | | Câu nêu đủ các giới hạn đó; bớt đoạn trống thừa, bớt hoặc nén ảnh (Compress Pictures) |
| `UNSAFE_ENTRY_NAME`, `DUPLICATE_ENTRY`, `DOCTYPE`, `INVALID_XML`, `UNSUPPORTED_ENCODING` | cấu trúc bên trong hỏng (không do Word lưu) | | Mở bằng Word, lưu lại thành `.docx` |
| `MALFORMED_PLACEHOLDER` | cặp ngoặc sai dạng (`{{ ten_khach }}`, `{{Ten}}`, `{{ten-khach}}`, `{{}}`, `{{{a}}}`, `{{ {{a}} }}`, tên quá 64 ký tự; lỗi gõ `{{ten_khach}` và `{ten_khach}}`; xem mục "Bộ điền mẫu DOCX") | chữ nguyên văn (quá 80 ký tự thì rút gọn) | Viết liền dạng `{{ten_truong}}`: chữ thường không dấu, số, gạch dưới |
| `UNFILLABLE_PLACEHOLDER` | chỗ điền vắt qua tab, xuống dòng, trường, hình... hoặc nằm chỗ bộ điền không vào được | tên | Xóa rồi gõ lại từng chỗ điền liền một mạch; chấp nhận hết thay đổi đang theo dõi (Accept All Changes) |
| `UNKNOWN_FIELD` | trường không có trong danh sách | tên | Xem danh sách trường, sửa tên |
| `FILL_FAILED` | chỉ khi sinh tệp: điền lỗi mà kiểm lại không ra lý do nào (không nên xảy ra) | | |

Lúc tải lên: 422. Lúc sinh tệp từ mẫu đã lưu (mẫu không còn qua được, ví dụ một trường bị bỏ khỏi danh sách về sau): 409, `detail` là "Mẫu hợp đồng hiện hành của cơ sở không dùng được nữa; nhờ quản trị tải mẫu mới ở màn Cài đặt. Hướng dẫn cho quản trị: " rồi câu hướng dẫn của lý do (một lần, không lặp); log `WARN` "Mẫu hợp đồng {fileId} của cơ sở {propertyId} không điền được cho hợp đồng {contractId}: {reason}" (chỉ mã). Lỗi do nội dung mẫu luôn ra 422 hoặc 409; lỗi của kho tệp (không nối được, tệp lớn hơn kích thước đã lưu) vẫn có thể ra 5xx.

**Chép lại chữ từ tệp (vòng sửa 1):** `fields` và lời nhắn chỉ chép tối đa 10 mục (thừa thì thêm "(và N mục khác)"), mỗi mục tối đa 80 ký tự (79 ký tự và `…`), đã bỏ ký tự điều khiển (C0, C1), ký tự định dạng ẩn (U+202A–U+202E, U+2066–U+2069, U+200E, U+200F...), ngắt dòng/đoạn Unicode (`ContractTemplateCheck.clean`); áp cho tên trường lạ, chỗ điền không điền được, chữ sai dạng, và chi tiết (`detail()`) chép vào câu (tên trường, loại quan hệ). Lời nhắn không chứa đường dẫn API. Câu riêng thêm ở vòng sửa 1: `attachedTemplate` nói thêm cách bật thẻ Developer (File → Options → Customize Ribbon → đánh dấu Developer); trường không tên (thường do mã trường bị xóa dở khi theo dõi thay đổi) nói chấp nhận hết thay đổi (Review → Accept All Changes) rồi lưu lại; `DOCTYPE`/`INVALID_XML` ở một ảnh `.svg`: chèn ảnh dạng PNG hoặc JPG thay cho SVG.

### Trường điền sẵn (`ContractTemplateFields`; đề xuất của nhóm xây, chờ mẫu thật và duyệt của chủ dự án)

Một danh sách duy nhất (`DEFINITIONS`) vừa là nội dung `GET /v1/contract-template/fields` (tên, mô tả, ví dụ), vừa dựng bản đồ giá trị lúc sinh tệp, nên hai bên không lệch nhau (`fieldsEndpointListsEveryFieldTheServiceFills`). Mọi trường luôn có trong bản đồ, không bao giờ `null`: thiếu dữ liệu thì chuỗi rỗng. Mọi giá trị bỏ ký tự XML 1.0 không cho phép và ký tự điều khiển C0 trừ tab, xuống dòng (bỏ cả `\r`, nửa cặp thay thế lẻ, U+FFFE, U+FFFF). Tiền: dấu chấm ngăn nghìn (`6.000.000`); bằng chữ qua `VietnameseAmountWords`. Ngày `dd/MM/yyyy`. Nhiều dòng thì nối bằng `\n` (bộ điền đổi thành ngắt dòng trong cùng đoạn).

| Trường | Nội dung | Ví dụ (P.202) |
|---|---|---|
| `ten_chu_nha` | tên chủ nhà (bản sao chủ nhà theo `contract.owner_id`) | `[TÊN CỦA BẠN]` |
| `ten_co_so`, `dia_chi_co_so` | tên, địa chỉ cơ sở (bản sao; địa chỉ chưa có thì rỗng) | Apartment |
| `ma_phong`, `ten_phong` | mã, tên phòng (bản sao) | P.202, Phòng 202 |
| `ten_khach`, `so_giay_to`, `ngay_sinh`, `quoc_tich`, `dien_thoai`, `email` | khách đứng tên; thiếu thì rỗng | Phạm Quốc Bảo |
| `so_nguoi_o` | 1 + số người ở cùng | 2 |
| `nguoi_o_cung` | mỗi người một dòng "Họ tên, số giấy tờ, quan hệ"; phần thiếu bị bỏ (không để dấu phẩy thừa) | |
| `ngay_bat_dau`, `ngay_ket_thuc` | `dd/MM/yyyy`; không thời hạn: `không thời hạn` | 01/06/2026, 31/05/2027 |
| `tien_thue`, `tien_thue_bang_chu` | giá của **giai đoạn giá có hiệu lực tại ngày bắt đầu hợp đồng** (`Contract.rentAt(startDate)`; giá tăng sau này thuộc phụ lục) | 6.000.000, Sáu triệu đồng |
| `tien_coc`, `tien_coc_bang_chu` | `contract.deposit_vnd` (hợp đồng nhập: cọc đang giữ; không đọc bản tính hóa đơn đầu) | 6.000.000, Sáu triệu đồng |
| `lich_dong_tien` | một câu theo lịch của hợp đồng: ngày cố định trả trước "Trả trước, hạn đóng ngày 5 hằng tháng"; trả sau "Trả sau, hạn đóng ngày 5 tháng kế tiếp"; ngày 0: "Trả trước, hạn đóng vào ngày cuối mỗi tháng", "Trả sau, hạn đóng vào ngày cuối của tháng kế tiếp"; theo ngày bắt đầu "Trả trước, hạn đóng ngày 16 hằng tháng (tháng thuê tính từ ngày bắt đầu hợp đồng)", trả sau thêm ", khi hết mỗi tháng thuê", ngày bắt đầu 29–31 thêm "; tháng không có ngày 31 thì đóng ngày cuối tháng" | Trả trước, hạn đóng ngày 5 hằng tháng |
| `cac_khoan_phi` | mỗi khoản phí áp cho hợp đồng một dòng, chọn khoản và đơn giá **bằng chính `PeriodInputAssembler.Fees` của bộ tính hóa đơn kỳ** tại ngày lấy giá = ngày sau hơn giữa hôm nay và ngày bắt đầu, nhưng không sau ngày kết thúc khi hợp đồng có ngày kết thúc (hợp đồng đã kết thúc hay đã hết hạn in phí của ngày cuối; `ContractDocumentService.priceDate`): điện, nước là khoản theo đồng hồ đầu tiên chưa ngừng, không bị hợp đồng bỏ; phí tháng trừ khoản bị bỏ, đã ngừng hay chưa có giá; đơn giá ghi đè của hợp đồng nếu đã có hiệu lực. Bậc thang: "Điện: theo bảng giá bậc thang của cơ sở"; một giá: "Nước: 17.000 đồng/m³" (điện một giá: `đồng/kWh`); cố định: "Phí dịch vụ: 300.000 đồng/tháng", số lượng trên 1 thêm " × 2", số lượng 0 không ghi (không thu); đầu người: "Rác: 30.000 đồng/người/tháng". Không có khoản nào: rỗng | Điện: theo bảng giá bậc thang của cơ sở↵Nước: 17.000 đồng/m³↵Phí dịch vụ: 300.000 đồng/tháng |
| `ngay_lap`, `ngay_lap_chu` | hôm nay theo bean `Clock`, giờ `Asia/Ho_Chi_Minh`: `dd/MM/yyyy` và "ngày 04 tháng 12 năm 2026" | 04/12/2026 |

### Sinh tệp (`ContractDocumentService.generate`)

1. Một giao dịch **chỉ đọc, không khóa bi quan** (`TransactionTemplate` read-only): hợp đồng (không có: 404 `CONTRACT_NOT_FOUND`; `CANCELLED`: 409 `CONTRACT_CANCELLED`; mọi trạng thái khác được, kể cả nháp và hợp đồng nhập), mẫu đã gắn của cơ sở (không có: 409 `TEMPLATE_NOT_FOUND`), khách, bản sao phòng, cơ sở, chủ nhà, phí; dựng bản đồ giá trị và tên tệp. Giao dịch kết thúc ở đây.
2. Ngoài mọi giao dịch, trong `FillPermits.call` (semaphore công bằng, `bmy.leasing.contract-document.max-concurrent` chỗ, mặc định 2; chờ tối đa `permit-wait`, mặc định 5 giây, quá thì 503 `DOCUMENT_BUSY`): đọc tệp mẫu (`FileStorage.read`, tối đa kích thước đã lưu; không còn trên kho thì tìm lại mẫu hiện hành của cơ sở một lần, vì mẫu có thể vừa bị thay, và đọc mẫu đó; vẫn không có: log `WARN` mã, 409 `TEMPLATE_NOT_FOUND`), `DocxTemplate.fill`. Lỗi điền: kiểm lại mẫu bằng `ContractTemplateCheck` để có lý do, 409 `TEMPLATE_INVALID`, log `WARN` chỉ có mã. Lý do giới hạn: một lượt điền giữ tệp mẫu, cây DOM của các phần được tìm và tệp ra, có thể tới vài chục MB, dịch vụ chạy với `mem_limit: 512m`.
3. Một dòng `INFO` "Sinh tệp hợp đồng {contractId} bởi {userId}", không có tên khách, số giấy tờ, tên tệp hay số tiền (`logLineHasNoPersonalData`). Tệp sinh ra không được lưu.

**Gateway:** đã đọc `services/gateway` (`RouteConfig`, `UpstreamErrorHandler`) và `gateway.md`: route `/api/leasing/v*/**` chỉ bỏ tiền tố, không có bộ lọc đệm (cache) hay ghi thân; log của gateway chỉ có phương thức và đường dẫn khi không nối được dịch vụ. Tiêu đề `Cache-Control: no-store` và `Content-Disposition` đi nguyên qua gateway. Không sửa gì ở gateway.

### Mã lỗi mới

`TEMPLATE_INVALID` (422 khi tải mẫu, 409 khi sinh tệp; kèm `reason`, `fields`), `TEMPLATE_NOT_FOUND` (404 khi xem mẫu, 409 khi sinh tệp), `DOCUMENT_BUSY` (503); dùng lại `CONTRACT_NOT_FOUND`, `CONTRACT_CANCELLED`, `PROPERTY_NOT_FOUND`, `FILE_NOT_UPLOADED`, `FILE_MISMATCH`, `FILE_TYPE_NOT_ALLOWED`, `FILE_TOO_LARGE`, `VALIDATION_FAILED`, `FORBIDDEN`.

**Vòng sửa 1** thêm vào `ContractDocumentApiTest` (lên 27): kiểm mẫu đi qua `FillPermits` (giữ hết chỗ: báo xong và sinh tệp đều 503 `DOCUMENT_BUSY` dạng problem+json, không gắn gì; nhả chỗ thì báo xong lại được), khóa cơ sở và dòng tệp không bị giữ khi kiểm mẫu, báo xong lại sau khi bị từ chối 409, sinh tệp sau khi quản trị xóa mẫu 409, tệp mẫu mất trên kho 409 kèm `WARN`, hợp đồng có giai đoạn giá thứ hai in giá ngày bắt đầu, xem mẫu của cơ sở không có 404, tên tệp có ký tự điều khiển hay định dạng ẩn 400, dòng phí đủ mọi kiểu (một giá điện `đồng/kWh`, nước `đồng/m³`, đầu người, cố định `× 2`, ghi đè chưa tới ngày hiệu lực thì in giá cơ sở, khoản đã ngừng không in), ngày lấy giá (hợp đồng tương lai: ngày bắt đầu; đã hết hạn: ngày kết thúc; bậc thang chưa có giá thì bỏ). `ContractTemplateCheckTest` lên 14 (giới hạn chép lại, `clean`, câu quá nhiều phần tử), `FileServiceTemplateConflictTest` (2, Java thuần: chỉ mục "một mẫu mỗi cơ sở" thành 409 `CONCURRENT_UPDATE`).

**Test:** `ContractDocumentApiTest` (17 ở lần đầu, MinIO thật qua `LeasingFilesTestBase`, cùng context với `HandoverFilesApiTest`, đồng hồ 04/12/2026): danh sách trường đúng bảng và mẫu dùng mọi trường sinh ra không còn `{{`; sinh đủ trường (tên có dấu, `6.000.000`, `Sáu triệu đồng`, câu lịch, phí theo ghi đè và bỏ khoản, gửi xe số lượng 0 không ghi, ngắt dòng giữa các khoản, `Cache-Control`, không lưu gì); ký tự điều khiển bị bỏ; trường lạ 422 và không gắn, tệp bị xóa khỏi kho; macro 422; chỗ điền vắt qua tab, sai dạng, mẫu đính kèm bên ngoài (câu có "Document Template"), không phải zip: 422 với đúng `reason`; vé tải lên bị kiểm (đuôi, kiểu, cỡ, cơ sở); nhân viên 403 ở xin vé, báo xong, xóa; nhân viên sinh được; mẫu mới thay mẫu cũ (bản ghi và tệp cũ mất); hai lượt báo xong song song còn đúng một mẫu; chưa có mẫu 409 (cả khi `Accept` là DOCX vẫn ra problem+json); hợp đồng đã hủy 409; tên tệp UTF-8 an toàn; hợp đồng nhập; mẫu đã lưu không còn qua được 409 kèm `WARN` chỉ có mã; dòng log không có dữ liệu cá nhân. `ContractTemplateFieldsTest` (4, Java thuần): bản đồ đủ trường, không `null`; tiền, chữ, câu lịch bốn tổ hợp; bỏ ký tự cấm. `FillPermitsTest` (3, Java thuần): hết chờ 503 `DOCUMENT_BUSY`, chỗ được trả cả khi lỗi, cấu hình sai bị từ chối.

## Đồng hồ và lần đọc (kế hoạch 2c, việc 4)

Bản thiết kế 7.2 ("Đồng hồ và chỉ số"), Q-18, Q-55. Việc này làm đồng hồ và **lần đọc nhận phòng** (`MOVE_IN`): chỉ số từng đồng hồ lúc khách vào ở, mốc mà kỳ tính phí đầu tiên của hợp đồng tính điện nước từ đó (các kỳ sau tính từ lần đọc của kỳ trước). Lần đọc theo kỳ (`PERIOD`), lượng dùng, cảnh báo bất thường và thay đồng hồ là việc 5 (mục "Kỳ và chỉ số"): các cột và ràng buộc đã có từ `V8`, việc 5 ánh xạ chúng vào `MeterReading`.

### Bảng (`V8__meter.sql`)

- `meter`: `id`, `unit_id` (không có khóa ngoại, như mọi bảng trỏ tới bản sao phòng), `type` (`ELECTRICITY` | `WATER`, enum `MeterType` dùng chung với `FeeItem`), `label`, `active`, `version`, bốn cột kiểm toán. Chỉ mục duy nhất từng phần `meter_unit_type_uq` trên `(unit_id, type) where active`: mỗi phòng một đồng hồ đang dùng mỗi loại; ngừng dùng rồi thì thêm cái mới cùng loại được. Đồng hồ không bao giờ bị xóa.
- `meter_reading`: `id`, `meter_id` (khóa ngoại), `kind` (`MOVE_IN` | `PERIOD`), `contract_id` (khóa ngoại), `period_id` (khóa ngoại `billing_period`), `reading_date`, `value` (số nguyên `bigint`, không âm; Q-18), `replaced`, `old_final_value`, `new_start_value`, `usage`, `anomaly`, `anomaly_confirmed_by`, `anomaly_confirmed_at`, `photo_file_id` (khóa ngoại `stored_file`, `on delete set null`), `version`, bốn cột kiểm toán. Ràng buộc: `meter_reading_kind_ck` (`MOVE_IN`: có `contract_id`, không có `period_id`, không có `usage`, không thay đồng hồ; `PERIOD`: có `period_id`), `meter_reading_replaced_ck` (`replaced` đúng khi có cả chỉ số cuối đồng hồ cũ và chỉ số đầu đồng hồ mới), `meter_reading_anomaly_ck` (người và giờ xác nhận đi cùng nhau, chỉ khi có cờ bất thường), `meter_reading_period_uq` duy nhất `(meter_id, period_id)`, `meter_reading_move_in_uq` duy nhất `(meter_id, contract_id)` với `kind = 'MOVE_IN'`.
- `stored_file`: `V8` nới hai ràng buộc kiểm của `V3` cho loại tệp `meter-photo` và chủ thể `METER_READING`.
- **Lần đọc trả phòng `MOVE_OUT` và `handover_id`** (kế hoạch 2d, việc 4, `V16__handover_files_readings.sql`; Q-18, Q-55): `meter_reading.kind` thêm `MOVE_OUT` (`meter_reading_kind_ck` viết lại: `MOVE_OUT` có `contract_id`, không có `period_id`, không có `usage`; được thay đồng hồ); cột `handover_id` (khóa ngoại `handover`, chỉ cho `MOVE_IN`/`MOVE_OUT`, ràng buộc `meter_reading_handover_ck`) ghi biên bản đã nhập lần đọc; chỉ mục duy nhất `meter_reading_move_out_uq` trên `(meter_id, contract_id)` với `kind = 'MOVE_OUT'`. Lần đọc trả phòng do biên bản trả phòng ghi (mục "Biên bản bàn giao"); lượng dùng để trống, việc quyết toán tính đoạn từ lần đọc kỳ gần nhất đến ngày ra. `MeterService.moveOutReading(contractId, meterId): Optional<MeterReading>` cho bên dùng. Lần đọc trả phòng không thuộc kỳ nào nên không vào tính kỳ, chốt kỳ hay tính lại.

### API

| Đường | Quyền | Kết quả |
|---|---|---|
| `GET /v1/units/{id}/meters` | ADMIN, STAFF | mảng `[{id, unitId, type, label, active, version, latestReading}]`, chỉ đồng hồ đang dùng, theo loại; `latestReading` là `{id, meterId, kind, readingDate, value, photoFileId}` của lần đọc có ngày mới nhất (cùng ngày thì ghi sau cùng) hoặc null. Phòng không có trong bản sao: 404 `UNIT_NOT_FOUND` |
| `POST /v1/units/{id}/meters` `{type, label}` | ADMIN | 201 đồng hồ; đã có đồng hồ đang dùng cùng loại: 409 `METER_DUPLICATE` (do chỉ mục duy nhất, nên đua giữa hai người cũng đúng); `type` khác điện, nước: 400 |
| `POST /v1/meters/{id}/deactivate` `{version}` | ADMIN | 200 đồng hồ; phiên bản lệch: 409 `CONCURRENT_UPDATE`; đã ngừng rồi: 200, không đổi gì |
| `GET /v1/contracts/{id}/move-in-readings` | ADMIN, STAFF | (kế hoạch 2d, việc 2; việc 4 thêm `id`, để xin ảnh qua `POST /v1/meter-readings/{id}/photo`) mảng `[{id, meterId, type, value, readingDate, hasPhoto, version}]` các lần đọc nhận phòng của hợp đồng, kể cả của đồng hồ đã ngừng, theo loại (điện trước nước) rồi mã đồng hồ; chưa có: `[]`. Mọi trạng thái trừ nháp và đã hủy (hợp đồng đã báo trả, chờ xử lý cọc, đã kết thúc đọc được, để biên bản trả phòng so với chỉ số lúc nhận). Không có: 404 `CONTRACT_NOT_FOUND`; nháp, đã hủy: 409 `CONTRACT_NOT_ACTIVE`. `MeterService.moveInReadingsOf`, giao dịch chỉ đọc |
| `PUT /v1/contracts/{id}/move-in-readings` `{readings:[{meterId, value, readingDate}], version}` | ADMIN, STAFF (hợp đồng nhập: chỉ ADMIN, STAFF 403 `FORBIDDEN`; kế hoạch 2e việc 3, phán quyết R6) | 200 `{version, readings:[{id, meterId, kind, readingDate, value, photoFileId}]}`. Hợp đồng nhập: bộ mới phải đủ mọi đồng hồ đang dùng (400 `OPENING_READING_REQUIRED`), ngày đọc không sau ngày đọc của kỳ mở sớm nhất mà hợp đồng phải đọc, cũng không sau ngày đọc sớm nhất trong các lần đọc kỳ của chính hợp đồng (kế hoạch 2e việc 4, m1) (400 `OPENING_READING_AFTER_PERIOD`), kiểm dưới khóa cơ sở |
| `POST /v1/meter-readings/{id}/photo` `{contentType, sizeBytes}` | ADMIN, STAFF | 201 `{fileId, url, headers, expiresAt}` như tệp của khách |

**`PUT .../move-in-readings`** (`MeterService.replaceMoveIn`, một giao dịch):

- Thay **cả bộ của các đồng hồ đang dùng**: đồng hồ có trong yêu cầu thì thêm hoặc sửa lần đọc, đồng hồ đang dùng không có thì bỏ lần đọc (cùng ảnh của nó). Gửi lại đúng nội dung đang lưu: 200 và không ghi gì (phiên bản các lần đọc không đổi, không kiểm quyền phát hành, không tính lại). Danh sách rỗng là xóa hết lần đọc của đồng hồ đang dùng.
- **Đồng hồ đã ngừng dùng** (đợt sửa sau rà soát toàn nhánh): lần đọc nhận phòng của nó không bao giờ bị bỏ ở đây và không cần gửi. Gửi kèm thì phải đúng như đang lưu (giá trị và ngày; nhận như không đổi gì); khác đi, hay chưa có lần đọc nào để so: 400 `METER_NOT_IN_UNIT`. Nhờ vậy quản trị ngừng đồng hồ cũ, lắp đồng hồ mới giữa thời hạn, rồi đặt mốc cho đồng hồ mới mà mốc của đồng hồ cũ (và các bản tính đã dùng nó) giữ nguyên.
- Khóa dòng hợp đồng bằng `ContractRepository.findForUpdate`, nên chạy lần lượt với kích hoạt và mọi thao tác sửa hợp đồng; so `version` của thân với phiên bản hợp đồng (Q-41): lệch thì 409 `CONCURRENT_UPDATE`. **Không đổi dòng hợp đồng**: phiên bản hợp đồng không tăng, không phát `ContractUpserted`, không có sự kiện nào.
- **Mốc không vượt chỉ số trả phòng (vòng sửa 2 của kế hoạch 2d việc 4):** khi hợp đồng đã báo trả và đồng hồ đã có lần đọc trả phòng `MOVE_OUT` mà chưa có lần đọc kỳ nào (`MeterService.requireMoveInFitsMoveOut`), mốc nhận phòng mới lớn hơn chỉ số trả phòng (với lần đọc trả phòng có thay đồng hồ: chỉ số cuối của đồng hồ cũ) bị 400 `READING_DECREASED`; **bỏ** lần đọc nhận phòng của đồng hồ đó bị 409 `MOVE_IN_READING_IN_USE` (lần đọc trả phòng mất mốc). Có lần đọc kỳ thì `ReadingService.refreshAfterMoveIn` giữ quy tắc cũ (mốc không vượt lần đọc kỳ đầu, cùng mã `READING_DECREASED`). Áp cho cả đường hợp đồng lẫn `PUT /v1/handovers/{id}/readings` nhận phòng.
- Thứ tự kiểm: hợp đồng có (404 `CONTRACT_NOT_FOUND`), phiên bản, hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN` (phán quyết R4; 409 `CONTRACT_NOT_ACTIVE` với nháp, đã hủy, chờ xử lý cọc, đã kết thúc); lấy khóa cơ sở và khóa các bản tính của hợp đồng (`RecalculationService.lockForPeriodData`, chưa xét quyền); rồi từng lần đọc: mỗi đồng hồ một lần (400 `VALIDATION_FAILED`), `readingDate` từ **7 ngày trước ngày bắt đầu hợp đồng đến hôm nay** theo bean `Clock` (400 `VALIDATION_FAILED`), đồng hồ có (404 `METER_NOT_FOUND`), thuộc phòng của hợp đồng (400 `METER_NOT_IN_UNIT`), đồng hồ đã ngừng thì như trên; rồi quy tắc tính lại (việc 10, thay cho 409 `MOVE_IN_READING_LOCKED` "đã có bản tính `PERIOD`" của việc 4): lần đọc nhận phòng là mốc của lần đọc kỳ đầu tiên trên đồng hồ đó, nên với các đồng hồ **đổi mốc** (thêm, sửa, bỏ; `MeterReadingRepository.firstPeriodMonthsOfMeters`), nếu bản tính phủ kỳ đầu của chúng đã phát hành thì chỉ ADMIN (STAFF: 403 `FORBIDDEN`). Lần gọi `lockForPeriodData` thứ hai này không lấy khóa mới (cùng khóa cơ sở, cùng các dòng bản tính đã khóa). Đồng hồ mới chưa có lần đọc kỳ nào nên đặt mốc cho nó không vướng bản tính đã phát hành của đồng hồ khác.
- `value` là số nguyên không âm tối đa 15 chữ số: âm, có phần lẻ (`12.5`) hoặc quá lớn: 400 `VALIDATION_FAILED` (DTO nhận `BigDecimal` rồi kiểm `@Digits(fraction = 0)`, vì Jackson mặc định cắt phần lẻ của số khi đọc vào `Long`).
- `PUT /v1/handovers/{id}/readings` của biên bản **nhận phòng** đi qua đúng đường này (`MeterService.replaceMoveInOfHandover` → cùng thân hàm `replaceMoveIn`: cùng kiểm, cùng khóa, cùng tính lại, cùng cổng "đã phát hành") với ngày đọc là ngày lập biên bản và `handover_id` ghi trên các lần đọc; chỉ khác là không so phiên bản hợp đồng (phiên bản biên bản đã được kiểm). `MeterService.activeMetersOf(unitId)` và `moveInReading(contractId, meterId)` là hai hàm cho bên dùng ngoài (việc 5 đọc thẳng repository để tránh phụ thuộc vòng, xem "Kỳ và chỉ số").
- **Sửa lần đọc nhận phòng khi kỳ đầu đã có chỉ số** (việc 5, phán quyết R3; việc 10): sau khi ghi bộ mới, cùng giao dịch, `ReadingService.refreshAfterMoveIn(contractId)` (tên cũ `refreshOpenReadings`) tính lại lượng dùng và cờ bất thường của mọi lần đọc kỳ của hợp đồng, mỗi kỳ dưới khóa chia sẻ (mục "Kỳ và chỉ số", "Tính lại theo dây chuyền"), **kể cả kỳ đã chốt** (trước việc 10: 409 `PERIOD_CLOSED`). Rồi bản tính phủ kỳ đầu được tự tính lại nếu chưa phát hành, đánh dấu cần tính lại nếu đã phát hành (mục "Tính lại"). Mốc mới lớn hơn một chỉ số kỳ đã nhập: 400 `READING_DECREASED`, không đổi gì. Bỏ lần đọc nhận phòng: lượng dùng của kỳ đầu về null nếu kỳ đó còn mở; nếu lần đọc đó thuộc kỳ **đã chốt** (đã lên bản tính) thì 409 `MOVE_IN_READING_IN_USE`, không đổi gì (`ReadingService.refreshAfterMoveIn`; đồng hồ đã thay thì ngừng dùng đồng hồ cũ, mốc của nó được giữ). Chỉ bản tính phủ kỳ đầu của các đồng hồ đổi mốc được tự tính lại.

### Ảnh đồng hồ (loại tệp `meter-photo`)

**Thứ tự khóa (vòng sửa 2): luôn khóa tệp trước, lần đọc sau.** `DELETE /v1/files/{ảnh}` khóa tệp, rồi khóa ngoại `on delete set null` cập nhật dòng lần đọc (cần khóa dòng đó). Mọi đường khác đi cùng thứ tự: báo xong ảnh mới (`linkMeterPhoto`: tệp mới → tệp cũ → lần đọc), thay bộ lần đọc nhận phòng và trả phòng (`MeterService.replaceMoveIn`, `replaceMoveOutOfHandover`: `FileService.lockForRemoval` khóa ảnh của các lần đọc sắp bỏ, theo mã, **trước khi** xóa lần đọc, rồi `deleteQuietly` xóa tệp). Các đường lần đọc kỳ (`ReadingService`) không đụng tệp. Kiểm bằng `MeterPhotoLockOrderApiTest`: giữ khóa dòng tệp ở một kết nối riêng, yêu cầu phải chờ ở tệp mà dòng lần đọc vẫn khóa được (`for update nowait`); thứ tự ngược làm `nowait` lỗi (đã đỏ ở mã cũ). Còn một cửa sổ rất hẹp: ảnh cũ đọc để khóa có thể đã bị ảnh khác thay giữa hai bước; khi đó ảnh cũ thật được khóa sau lần đọc như trước, và nếu đúng lúc đó có đường khóa theo chiều tệp → lần đọc thì PostgreSQL phát hiện khóa chết, hủy một bên: bên đó nhận 409 `CONCURRENT_UPDATE` (`PessimisticLockingFailureException`, gồm `CannotAcquireLockException`, ánh xạ ở `ConcurrencyHandler` của `libs/common` từ đợt sửa sau rà soát toàn nhánh 2d; trước đó là 500), không ghi gì; khóa chết → 409, thử lại. Hủy báo trả bỏ lần đọc trả phòng cùng ảnh của chúng theo cùng thứ tự (`MeterService.removeMoveOutReadings`, R10).

Cấu hình `bmy.files.kinds.meter-photo` ở `application.yml`: JPEG, PNG, HEIC, tối đa 10 MB; khóa kho `leasing/meter-photo/<uuid>`. Dùng lại `FileService` và các đường `/v1/files/{id}/complete`, `/download-url`, `DELETE` của mục "Tệp"; chủ thể là `FileOwnerType.METER_READING`, và `FileService.requireOwner` kiểm lần đọc có (404 `READING_NOT_FOUND`).

- **Một ảnh mỗi lần đọc, ảnh mới thay ảnh cũ.** Xin đường (`POST .../photo`) chỉ tạo bản ghi tệp `PENDING`; ảnh chỉ gắn vào lần đọc khi **báo xong** (`FileService.complete`): trong cùng giao dịch với việc đánh dấu `ATTACHED`, `linkMeterPhoto` khóa tệp cũ (đọc bằng truy vấn giá trị `MeterReadingRepository.findPhotoFileId`) rồi khóa dòng lần đọc (`findForUpdate`), đặt `photo_file_id` bằng tệp mới, rồi xóa bản ghi và tệp trên kho của ảnh cũ (`FileService.remove`, ghi log như mọi lần xóa). Lần đọc đã bị bỏ trước lúc báo xong: 404 `READING_NOT_FOUND`, tệp ở lại `PENDING` cho `PendingFileCleanup`. Vì ảnh chưa báo xong chưa gắn vào lần đọc nên `photoFileId` chỉ bao giờ trỏ tới tệp `ATTACHED`; ảnh cũ vẫn dùng được cho tới lúc ảnh mới báo xong.
- Xóa ảnh bằng `DELETE /v1/files/{id}`: ADMIN và STAFF đều được (Q-53 chỉ hạn chế tệp của hợp đồng đã kích hoạt); khóa ngoại `on delete set null` đưa lần đọc về không ảnh.
- Bỏ một lần đọc khỏi bộ nhận phòng thì ảnh của nó bị xóa theo (`FileService.deleteQuietly`, sau khi bản ghi lần đọc đã xóa).

### Mã lỗi mới

`METER_NOT_FOUND` (404), `METER_DUPLICATE` (409), `METER_NOT_IN_UNIT` (400), `READING_NOT_FOUND` (404), `MOVE_IN_READING_IN_USE` (409, đợt sửa sau rà soát toàn nhánh) (`MOVE_IN_READING_LOCKED` của việc 4 đã bỏ ở việc 10, thay bằng 403 `FORBIDDEN` theo quy tắc tính lại); dùng lại `UNIT_NOT_FOUND`, `CONTRACT_NOT_FOUND`, `CONTRACT_NOT_ACTIVE`, `CONCURRENT_UPDATE`, `VALIDATION_FAILED`, `FILE_TYPE_NOT_ALLOWED`, `FILE_TOO_LARGE`.

**Test:** `MeterApiTest` (12 test; kế hoạch 2d việc 2 thêm `getMoveInReadings`: rỗng, hai lần đọc theo loại, hợp đồng đã báo trả vẫn đọc được, nháp 409, không có 404, `TENANT`/`OWNER_VIEWER` 403; kế thừa `LeasingFilesTestBase` để có MinIO thật, dùng `ActivationApiTest.FixedClock` nên hôm nay là 04/12/2026; một Spring context riêng). Cả lớp dọn `meter_reading`, `meter` trước và sau mỗi test.

## Kỳ và chỉ số (kế hoạch 2c, việc 5)

Bản thiết kế 8.2 bước 1; Q-10, Q-18, Q-19, Q-22, Q-34, Q-55. Mở kỳ (tay hoặc theo lịch), nhập chỉ số của kỳ, cảnh báo bất thường và xác nhận. Không có migration mới: dùng `billing_period` (`V6`) và các cột kỳ của `meter_reading` (`V8`). Chốt kỳ: mục "Chốt kỳ" (việc 8).

### API

| Đường | Quyền | Kết quả |
|---|---|---|
| `GET /v1/properties/{id}/periods?page=&size=` | ADMIN, STAFF | trang `PagedModel` (`content`, `page`) các kỳ `{id, propertyId, periodMonth, readingDate, status, closedAt, receivableCount, version}`, mới trước; `size` 1…100 (mặc định 20). Cơ sở không có trong bản sao: 404 `PROPERTY_NOT_FOUND` |
| `POST /v1/properties/{id}/periods` `{periodMonth}` | ADMIN, STAFF | 201 kỳ `OPEN`. `periodMonth` dạng `yyyy-MM` (sai: 400 `VALIDATION_FAILED`) |
| `GET /v1/periods/{id}` | ADMIN, STAFF | kỳ (các trường trên, trải phẳng) cùng `units[{unitId, unitCode, contractId, tenantName, meters[{meterId, type, previous{value, date}, reading{id, value, readingDate, usage, anomaly, anomalyConfirmed, replaced, oldFinalValue, newStartValue, hasPhoto, version}, staleReading, staleReadingVersion}]}]`, `missingReadings`, `unconfirmedAnomalies`. `contractId` là hợp đồng đang ở tại ngày đọc. `staleReading` (kế hoạch 2d, việc 2): lần đọc đã lưu là của khách trước, khi đó `reading` null, `staleReadingVersion` là phiên bản của dòng đã lưu (gửi làm `version` khi nhập lại), lần đọc được đếm vào `missingReadings`; còn lại `staleReading` false, `staleReadingVersion` null. Không có: 404 `PERIOD_NOT_FOUND` |
| `PUT /v1/periods/{id}/readings/{meterId}` `{value, readingDate, replaced, oldFinalValue, newStartValue, version}` | ADMIN, STAFF | 200 một dòng đồng hồ `{meterId, type, previous, reading, staleReading, staleReadingVersion}` như trong `GET` (hai trường cuối luôn false, null) |
| `POST /v1/meter-readings/{id}/confirm-anomaly` `{version}` | ADMIN, STAFF | 200 dòng đồng hồ như trên, `anomalyConfirmed` true |

### Mở kỳ (`BillingPeriodService`, `PeriodOpener`)

- **Mở tay** (`open`): kỳ đã có: 409 `PERIOD_EXISTS`; cơ sở đã có kỳ thì chỉ mở được kỳ ngay sau kỳ mới nhất, khác đi (nhảy cóc hay lùi): 409 `PERIOD_NOT_NEXT` (`detail` nêu kỳ được mở); cơ sở chưa có kỳ nào thì mở được kỳ bất kỳ. Trong mọi trường hợp kỳ không được sau tháng sau của tháng hiện tại theo bean `Clock` (hôm nay 04/12/2026: tối đa 01/2027): sau nữa thì 400 `VALIDATION_FAILED`, `detail` nêu kỳ muộn nhất được mở; kiểm trước khóa cơ sở; không có cận dưới (đợt sửa sau rà soát toàn nhánh: một lần gõ nhầm `2027-11` ở cơ sở chưa có kỳ nào từng tạo được kỳ mà việc định kỳ không bao giờ theo được). Mở sớm hơn ngày đọc được (Q-10). `reading_date` = ngày đọc trong cài đặt của cơ sở (`property_settings`, chưa có dòng thì 25) của tháng đó.
- **Việc định kỳ** `PeriodOpener` (`@Scheduled(cron = "${bmy.leasing.period-open-cron:0 5 0 * * *}", zone = "Asia/Ho_Chi_Minh")`, ngày lấy từ bean `Clock`; `runOnce(LocalDate today)` cho test): với mỗi cơ sở đang dùng trong `property_copy` có ít nhất một hợp đồng `ACTIVE` hoặc (kế hoạch 2d việc 2, vòng sửa 1) `NOTICE_GIVEN` (`PropertyCopyRepository.findActiveWithActiveContracts`; cơ sở chỉ còn hợp đồng đã báo trả vẫn phải đọc đồng hồ và chốt kỳ, Q-22, Q-23), theo mã, mỗi cơ sở một giao dịch (`BillingPeriodService.openIfDue`): mở kỳ tháng của hôm nay nếu hôm nay không trước ngày đọc của tháng đó, kỳ đó chưa có, và kỳ tháng trước đã có hoặc cơ sở chưa có kỳ nào. Kỳ tháng trước thiếu thì không tự mở (người vận hành mở tay theo thứ tự). Một cơ sở lỗi chỉ ghi một dòng log `WARN` (mã cơ sở và loại lỗi, không dữ liệu cá nhân) rồi sang cơ sở sau; `PERIOD_EXISTS` (người khác vừa mở) bỏ qua lặng lẽ. Trả số kỳ đã mở.
- **Đồng thời:** mở tay và việc định kỳ (`open`, `openIfDue`) lấy khóa cơ sở `PropertyLock` (việc 8, mục "Chốt kỳ") trước mọi bước kiểm, rồi mới hỏi "kỳ này đã có chưa, có phải kỳ kế tiếp không, cơ sở đã có kỳ nào chưa". Hai người mở **hai tháng khác nhau** cho một cơ sở chưa có kỳ nào chạy lần lượt: người sau thấy kỳ của người trước và nhận 409 `PERIOD_NOT_NEXT`. Hai người mở cùng kỳ: người sau nhận 409 `PERIOD_EXISTS` (ràng buộc `billing_period_month_uq`, nhận bằng tên, vẫn là chốt chặn cuối).
- Mở kỳ không đụng hợp đồng nào (không `ContractUpserted`). Sau flush, `BillingPeriodEvents.publish` ghi `BillingPeriodUpserted` (`leasing.billing-period.upserted.v1`, `aggregateId` = mã kỳ, `aggregateVersion` = `version` của kỳ, 0 khi mới mở; thân `periodId, propertyId, periodMonth, readingDate, status OPEN, closedAt null, receivableCount null`). `BillingPeriodEvents` là nơi duy nhất dựng thân tin này; việc 8 dùng lại khi chốt.

### Phòng phải đọc và mốc trước (`ReadingService`)

- **Phòng phải đọc** trong kỳ (Q-22; `requiredUnits`): phòng đang dùng (`unit_copy.active`), có ít nhất một đồng hồ đang dùng, có hợp đồng của cơ sở **đang ở tại ngày đọc**: `ACTIVE` hoặc `NOTICE_GIVEN` (kế hoạch 2d, việc 2), `start_date` không sau `reading_date` của kỳ, `move_out_date` null hoặc không trước `reading_date` (`ContractRepository.findOccupying`); kể cả hợp đồng đã qua ngày kết thúc chưa xử lý. Khách đã ra trước ngày đọc không đòi chỉ số kỳ. Ràng buộc chống chồng lịch cho mỗi phòng tối đa một hợp đồng như vậy (nếu có hơn, lấy hợp đồng bắt đầu sau cùng). Theo mã phòng; đồng hồ theo loại. Villa không có đồng hồ vẫn có kỳ, danh sách rỗng (Q-10). Danh sách tính từ dữ liệu hiện tại, kể cả khi xem kỳ cũ. Cùng một định nghĩa "hợp đồng đang ở" dùng cho: danh sách này, hợp đồng mà lần đọc kỳ thuộc về (nhập chỉ số), mốc trước, chặn chốt kỳ, màn kỳ và tóm tắt kỳ.
- **Phòng đổi khách trong kỳ** (kế hoạch 2d, việc 2): mỗi đồng hồ mỗi kỳ vẫn một lần đọc (`meter_reading_period_uq`), thuộc hợp đồng đang ở. Lần đọc đã lưu mang `contract_id` khác hợp đồng đang ở là của khách trước (`ReadingService.isStale`; ví dụ: khách cũ hết hạn 24/11 chưa xử lý, chỉ số 25/11 đã nhập cho nó, rồi báo trả ra 24/11 và khách mới vào 25/11): coi như **chưa đọc** ở màn kỳ (`staleReading`), ở `missingReadings`, ở chặn chốt kỳ và ở `readingProgress` của tóm tắt kỳ. Hợp đồng đã ra trước ngày đọc bị chốt kỳ bỏ qua (Q-23), nên lần đọc cũ đó không lên bản tính nào của khách cũ lẫn khách mới.
- `missingReadings`: số đồng hồ phải đọc chưa có lần đọc của kỳ (hoặc chỉ có lần đọc của khách trước); `unconfirmedAnomalies`: số lần đọc của các đồng hồ đó (của hợp đồng đang ở) có cờ bất thường chưa xác nhận. Chốt kỳ (việc 8) dựa trên hai số này.
- **Mốc trước** (`baseline`, Q-55): lần đọc `PERIOD` của cùng hợp đồng trên đồng hồ đó ở kỳ liền trước (tháng N−1) của cơ sở; không có thì lần đọc nhận phòng (`MOVE_IN`) của hợp đồng; không có nữa thì `previous` null, lần đọc vẫn nhập được, `usage` null (chốt kỳ sẽ chặn, việc 8). Lần đọc của khách trước trên cùng đồng hồ không bao giờ là mốc.

### Nhập chỉ số (`ReadingService.enter`, một giao dịch)

1. Tải kỳ với khóa chia sẻ (`BillingPeriodRepository.findForShare`, `for share`): không có 404 `PERIOD_NOT_FOUND`; `CLOSED`: sang **sửa chỉ số của kỳ đã chốt** (dưới đây, việc 10). Chốt kỳ ghi dòng kỳ nên chờ các lần nhập đang chạy xong; lần nhập đến sau thấy kỳ đã chốt.
2. Đồng hồ có (404 `METER_NOT_FOUND`). `replaced = true` đòi cả `oldFinalValue` và `newStartValue`; không thay thì không được gửi hai số đó (400 `VALIDATION_FAILED`). `value` và hai số kia là số nguyên không âm tối đa 15 chữ số (DTO nhận `BigDecimal`, `@Digits(fraction = 0)`, như lần đọc nhận phòng; `4327.5`: 400). `readingDate` từ 7 ngày trước `reading_date` của kỳ đến hôm nay theo bean `Clock` (400 `VALIDATION_FAILED`).
3. Đồng hồ phải thuộc một phòng phải đọc của kỳ: không thì 400 `READING_NOT_REQUIRED` (phòng trống, hợp đồng bắt đầu sau ngày đọc, đồng hồ đã ngừng, đồng hồ của cơ sở khác).
4. Tạo hoặc sửa (Q-41): chưa có lần đọc thì không gửi `version`; đã có thì phải gửi đúng phiên bản (kể cả lần đọc của khách trước: phiên bản của dòng đã lưu, màn kỳ trả trong `staleReadingVersion`). Gửi phiên bản khi chưa có, không gửi hay gửi lệch khi đã có: 409 `CONCURRENT_UPDATE`. Hai người cùng tạo: `meter_reading_period_uq` (nhận bằng tên) cho bên sau 409 `CONCURRENT_UPDATE`. Lần đọc luôn mang `contract_id` của hợp đồng đang ở phòng tại ngày đọc: lần đọc của khách trước bị ghi đè (chỉ số, ngày) và gắn hợp đồng đang ở (`MeterReading.belongTo`, bỏ xác nhận bất thường cũ; kế hoạch 2d, việc 2; cột `contract_id` thôi `updatable = false`); mốc trước và lịch sử bất thường ở bước 5, 6 là của hợp đồng đang ở. Ảnh của lần đọc cũ (nếu có) vẫn gắn với dòng đó cho tới khi chụp ảnh mới.
5. Lượng dùng (Q-18): không thay đồng hồ: `usage = value − mốc`; `value` nhỏ hơn mốc: 400 `READING_DECREASED` (`detail` gợi ý ghi thay đồng hồ). Thay đồng hồ: `usage = (oldFinalValue − mốc) + (value − newStartValue)`, mỗi vế không âm, âm thì 400 `READING_DECREASED` (Q-18: cũ 5.300 → 5.350, mới 0 → 20 = 70). Chưa có mốc: `usage` null, chỉ kiểm vế đồng hồ mới.
6. **Cờ bất thường** (Q-19, hằng số trong mã): so với trung bình `usage` của tối đa ba lần đọc `PERIOD` gần nhất có lượng dùng, ở các kỳ trước, của **cùng hợp đồng, cùng đồng hồ** (`MeterReadingRepository.findEarlierUsages`, `Limit.of(3)`). Lệch quá 50%: `usage > 1,5 × tb` hoặc `usage < 0,5 × tb`, so bằng số nguyên (`2 × usage × n > 3 × tổng` hoặc `2 × usage × n < tổng`); đúng biên không đánh dấu. Chưa có kỳ nào: không đánh dấu. Cờ không chặn nhập.
7. Phép tính chạy **trước** khi sửa thực thể (các câu truy vấn của nó tự flush thực thể bẩn, sẽ tăng phiên bản hai lần), rồi `MeterReading.record` và `assess`. Đổi chỉ số (`value`, hai số thay đồng hồ), hay lượng dùng, cờ đổi: bỏ xác nhận cũ. Chỉ đổi ngày đọc: giữ xác nhận. Không đổi gì: 200, không ghi, phiên bản giữ nguyên. Mỗi lần sửa tăng phiên bản đúng 1.
8. Có đổi: tính lại các lần đọc của cùng hợp đồng, cùng đồng hồ ở các kỳ **sau** kỳ này (mốc và lịch sử của chúng đổi theo); chỉ số kỳ sau trở thành nhỏ hơn mốc: 400 `READING_DECREASED`, cả giao dịch hủy.

**Tính lại theo dây chuyền** (`ReadingService.recompute`, dùng cho bước 8 và cho việc sửa lần đọc nhận phòng): mỗi lần đọc bị tính lại, kỳ của nó được khóa chia sẻ (`findForShare`) **trước** khi xét trạng thái, theo `period_month` tăng dần (danh sách `MeterReadingRepository.findPeriodReadingsOfContract` đã theo thứ tự đó; không tải kỳ nào trước khi khóa). Từ việc 10: người gọi đi đường của kỳ đã chốt (sửa chỉ số kỳ đã chốt, sửa lần đọc nhận phòng), đã giữ khóa dòng hợp đồng và khóa cơ sở, thì lần đọc của kỳ đã chốt được đổi như kỳ mở (`closedAllowed`); đường nhập chỉ số kỳ mở không bao giờ gặp kỳ sau đã chốt (chốt theo thứ tự), nhưng vẫn giữ chốt chặn cũ: lần đọc của kỳ đã chốt bị đổi thì 409 `PERIOD_CLOSED`. Thứ tự khóa: dòng hợp đồng → khóa cơ sở (hai đường của kỳ đã chốt) hoặc kỳ vừa sửa (nhập chỉ số kỳ mở), rồi các kỳ tăng dần; chốt kỳ lấy khóa cơ sở trước dòng kỳ và không khóa hợp đồng nên không có vòng chờ.

**Sửa chỉ số của kỳ đã chốt** (`ReadingService.correctClosed`, việc 10; Q-30, Q-39): cùng đường `PUT /v1/periods/{id}/readings/{meterId}`.

1. Đồng hồ có (404); kiểm thân như bước 2; chỉ sửa lần đọc đã có (không có: 409 `PERIOD_CLOSED`, "chỉ sửa được chỉ số đã nhập"). Không kiểm "phòng phải đọc" (tính theo hợp đồng hiện tại, không còn đúng với kỳ cũ).
2. Khóa dòng hợp đồng của lần đọc (`findForUpdate`), rồi `RecalculationService.lockForPeriodData`: khóa cơ sở, khóa các bản tính của hợp đồng, và nếu bản tính phủ kỳ này đã phát hành thì chỉ ADMIN (STAFF: 403 `FORBIDDEN`). Rồi phiên bản (409 `CONCURRENT_UPDATE`). Khóa chia sẻ trên dòng kỳ đã chốt giữ từ bước 1 không gây khóa chéo: không ai khóa ghi dòng kỳ đã chốt.
3. Lượng dùng, cờ, ghi như bước 5–7. Có đổi: lần đọc của các kỳ sau được tính lại (kể cả kỳ đã chốt); bản tính phủ kỳ này được tự tính lại (chưa phát hành) hoặc đánh dấu cần tính lại (đã phát hành, nếu khác đi); bản tính phủ kỳ của lần đọc kế tiếp trên cùng đồng hồ (`MeterReadingRepository.nextPeriodMonth`; mốc của nó vừa đổi) được đánh dấu `needs_recalc`, không tính lại, không sự kiện (Q-30). Lượng dùng đã lưu của lần đọc kỳ sau được ghi lại ngay cả khi bản tính phủ nó đã phát hành (bản đó chỉ bị đánh dấu; hóa đơn đã phát hành vẫn mang lượng dùng cũ cho tới khi quản trị tính lại). Ví dụ (`correctingReadingRecalculatesUnissuedAndFlagsNextPeriod`): P.203 kỳ 11 sửa 4.327 → 4.317: bản tính kỳ 11 điện 135 kWh = 287.500, `calcNo` 2, một `ReceivableCalculated`; lần đọc kỳ 12 (4.400) lượng dùng 73 → 83; bản tính kỳ 12 `needsRecalc` true.

Không phát sự kiện nào khi nhập hay sửa chỉ số (Q-10: không có sự kiện "đã đọc đủ").

### Xác nhận bất thường (`ReadingService.confirmAnomaly`)

Khóa dòng lần đọc (`findForUpdate`); không có: 404 `READING_NOT_FOUND`; phiên bản lệch: 409 `CONCURRENT_UPDATE`; lần đọc không phải `PERIOD` hoặc không có cờ: 409 `READING_NOT_ANOMALOUS`. Lưu `anomaly_confirmed_by` (`CurrentUser.id()`, như cột kiểm toán) và `anomaly_confirmed_at` (giờ của bean `Clock`); phiên bản +1. Đã xác nhận: 200, không đổi gì. Không đòi kỳ còn mở. Kỳ đã chốt (việc 10, sửa vòng 1): theo quy tắc phát hành của sửa chỉ số kỳ đã chốt (bản tính phủ kỳ đã phát hành: STAFF 403 `FORBIDDEN`), cùng thứ tự khóa: mã kỳ và hợp đồng đọc bằng `MeterReadingRepository.findRef` (không nạp thực thể), kỳ khóa chia sẻ, dòng hợp đồng, khóa cơ sở và bản tính, rồi mới khóa và nạp lần đọc (`findForUpdate`). Xác nhận không đổi số tiền nên không tính lại gì.

### Ảnh

Ảnh của lần đọc kỳ dùng đúng đường `POST /v1/meter-readings/{id}/photo` và cách gắn ảnh của mục "Đồng hồ và lần đọc"; `hasPhoto` cho biết đã có ảnh. Thiếu ảnh không chặn nhập.

### Mã lỗi mới

`PERIOD_EXISTS` (409), `PERIOD_NOT_NEXT` (409), `PERIOD_NOT_FOUND` (404), `PERIOD_CLOSED` (409; từ việc 10 chỉ còn khi nhập chỉ số mới vào kỳ đã chốt), `READING_NOT_REQUIRED` (400), `READING_DECREASED` (400), `READING_NOT_ANOMALOUS` (409); dùng lại `PROPERTY_NOT_FOUND`, `METER_NOT_FOUND`, `READING_NOT_FOUND`, `CONCURRENT_UPDATE`, `VALIDATION_FAILED`.

**Test** (cùng một Spring context với `OccupancyApiTest`, `RepublishApiTest`: `IntegrationTestBase` và `ActivationApiTest.FixedClock`, hôm nay 04/12/2026; `ActivationApiTest` và `FixedClock` thành `public` để `PeriodOpenerTest` ở gói `service` dùng chung; dữ liệu dựng qua `PeriodTestData`, lịch sử kỳ 7…10 chèn thẳng ở trạng thái `CLOSED`): `BillingPeriodApiTest` (6: mở tay phát sự kiện, ngày đọc theo cài đặt, mở trùng, nhảy cóc và lùi, cơ sở không có, kỳ sai dạng, danh sách mới trước, phòng phải đọc theo Q-22, villa không đồng hồ, mở tay tối đa tháng hiện tại + 1), `PeriodReadingApiTest` (18; kế hoạch 2d việc 2 thêm 2: khách mới vào giữa kỳ tính từ lần đọc nhận phòng của mình (khách cũ đã báo trả ra trước ngày đọc không còn trong danh sách); lần đọc của khách trước hiện `staleReading` với `reading` null, chặn chốt kỳ, nhập lại phải gửi phiên bản của dòng cũ, ghi đè và gắn hợp đồng mới, lượng dùng 9 không bị đánh dấu bất thường theo lịch sử 230 của khách cũ. Hợp đồng của khách cũ kích hoạt với ngày kết thúc 31/12 rồi lùi ngày kết thúc và dòng lịch bằng SQL, vì kích hoạt hợp đồng đã qua ngày kết thúc bị chặn. Các test cũ: gồm tính lại kỳ sau đang mở (lượng dùng, cờ, và từ chối khi kỳ sau thành âm), chỉ đổi ngày giữ xác nhận, sửa nhận phòng khi kỳ đầu đã chốt mà chưa có bản tính phát hành phủ nó (từ việc 10: được, lần đọc của kỳ đó tính lại lượng dùng); P.203 4.182 → 4.327 = 145, P.304 2.740 → 2.770 = 30, chưa có mốc, giảm và thay đồng hồ, P.305 262 so với 138 bị đánh dấu và P.203 145 so với 135 không, lệch xuống, đúng biên, trung bình ba kỳ gần nhất, lịch sử của khách trước không tính, xác nhận lưu người và giờ, sửa bỏ xác nhận, kỳ đã chốt, đồng hồ không phải đọc, phiên bản, sửa lần đọc nhận phòng tính lại kỳ đầu), `PeriodOpenerTest` (5: cơ sở chỉ còn hợp đồng đã báo trả vẫn được mở kỳ (kế hoạch 2d việc 2, vòng sửa 1); mở đúng ngày cho cơ sở có hợp đồng `ACTIVE` (không cho cơ sở chỉ có nháp, cơ sở ngừng dùng), ngày đọc 20; chưa tới ngày đọc; thiếu kỳ tháng trước; chạy hai lần chỉ mở một). `src/test/resources/application.properties` đặt `bmy.leasing.period-open-cron=-`.

## Khoản phát sinh (kế hoạch 2c, việc 6)

Q-21, Q-34. Khoản thu hay giảm trừ thêm vào một hợp đồng trong một kỳ (ví dụ P.102 kỳ 11: "Thay bản lề tủ, lỗi do khách" 120.000). Việc này chỉ lưu và quản lý khoản; việc 8 đưa chúng lên bản tính kỳ (dòng `ONE_OFF`, `DEPOSIT_TOPUP`, `ADJUSTMENT`), việc 10 cho sửa, xóa khoản của kỳ đã chốt và tự tính lại bản tính phủ kỳ đó. Khoản phát sinh không đổi dòng hợp đồng (không tăng `version` hợp đồng) và không có sự kiện riêng (lên bản tính kỳ).

### Bảng `one_off_charge` (`V9__one_off_charge.sql`)

`id`, `contract_id` (khóa ngoại `contract`), `period_id` (khóa ngoại `billing_period`), `kind` (`ONE_OFF` | `DEPOSIT_TOPUP` | `ADJUSTMENT`), `description` (không rỗng), `amount_vnd` (`bigint`, khác 0), `reason`, `ticket_id` (mã sự cố của maintenance-service, không khóa ngoại), `version`, bốn cột kiểm toán. Ràng buộc đặt tên: `one_off_charge_kind_ck`, `_amount_ck` (khác 0), `_deposit_topup_ck` (`DEPOSIT_TOPUP` phải dương), `_reason_ck` (âm thì `reason` không rỗng). Chỉ mục `one_off_charge_period_idx`, `one_off_charge_contract_idx`.

### API (ADMIN, STAFF)

| Đường | Kết quả |
|---|---|
| `POST /v1/contracts/{id}/one-off-charges` `{kind, description, amountVnd, reason, ticketId, periodId}` | 201 `{id, contractId, periodId, kind, description, amountVnd, reason, ticketId, version}`; `periodId` bỏ trống: gắn vào kỳ `OPEN` mới nhất của cơ sở (kỳ `OPEN` có `period_month` lớn nhất); có: gắn vào kỳ đó, kể cả kỳ đã chốt (việc 10, sửa vòng 1; Q-21) |
| `PUT /v1/one-off-charges/{id}` cùng thân, thêm `version` (bắt buộc) | 200 khoản sau khi sửa |
| `DELETE /v1/one-off-charges/{id}?version=` (`version` bắt buộc) | 204 |
| `GET /v1/periods/{id}/one-off-charges` | mảng các khoản của kỳ, theo thứ tự nhập, mỗi khoản có thêm `unitCode`, `tenantName` (họ tên, không số điện thoại, không số giấy tờ) |

### Quy tắc

- `description` 1 đến 200 ký tự sau khi cắt khoảng trắng; `amountVnd` khác 0; số âm phải có `reason` không rỗng (sau khi cắt); `DEPOSIT_TOPUP` phải dương; `ADJUSTMENT` dương hay âm đều được (âm vẫn cần lý do). Sai: 400 `VALIDATION_FAILED`. `reason` rỗng được lưu `null`.
- Thêm: hợp đồng phải `ACTIVE` (không có: 404 `CONTRACT_NOT_FOUND`; trạng thái khác: 409 `CONTRACT_NOT_ACTIVE`); cơ sở của hợp đồng không có kỳ `OPEN`: 409 `NO_OPEN_PERIOD`. Cách khóa: truy vấn tìm kỳ `OPEN` mới nhất chỉ trả **mã** kỳ (`findLatestIdByStatus`), rồi kỳ được nạp lần đầu bằng `findForShare` (`for share`, giữ tới hết giao dịch). Không nạp thực thể trước khi khóa, vì Hibernate trả lại bản đã nạp với trạng thái cũ dù khóa đã chờ xong. Chốt kỳ (việc 8) khóa dòng kỳ `for update` nên chờ các lần thêm đang chạy; lần thêm đến sau thấy kỳ đã chốt. Nếu kỳ vừa bị chốt trong lúc chờ khóa thì tìm lại một lần kỳ `OPEN` mới hơn; không còn: 409 `NO_OPEN_PERIOD` (không phải `PERIOD_CLOSED`). Sửa và xóa nạp khoản trước, nạp kỳ lần đầu dưới khóa nên không có lỗi này.
- Sửa, xóa: kỳ của khoản còn `OPEN` thì được (như việc 6). Kỳ đã chốt (việc 10; Q-21, Q-30, Q-39; trước đó 409 `PERIOD_CLOSED`): kiểm ở **một chỗ** là `OneOffChargeService.lockForEdit`: khóa dòng hợp đồng của khoản, rồi `RecalculationService.lockForPeriodData` (khóa cơ sở, khóa các bản tính); bản tính phủ kỳ đó đã phát hành thì chỉ ADMIN (STAFF: 403 `FORBIDDEN`). Ghi xong (sửa có đổi, hay xóa), cùng giao dịch: bản tính phủ kỳ đó được tự tính lại (chưa phát hành) hoặc đánh dấu cần tính lại (đã phát hành, nếu khác đi). Hợp đồng không cần còn `ACTIVE` khi sửa, xóa.
- **Thêm vào kỳ chỉ định** (`periodId`, `OneOffChargeService.addToPeriod`; Q-21 chủ dự án duyệt: "muốn đưa vào kỳ đã chốt thì tính lại bản tính kỳ đó"): kỳ không có 404 `PERIOD_NOT_FOUND` (kỳ nạp lần đầu dưới khóa chia sẻ); hợp đồng không có 404, giá trị sai 400, hợp đồng không `ACTIVE` 409 `CONTRACT_NOT_ACTIVE`; kỳ không thuộc cơ sở của hợp đồng 400 `VALIDATION_FAILED`. Kỳ còn mở: như thêm thường. Kỳ đã chốt: hợp đồng khóa `for update` (kỳ → hợp đồng → khóa cơ sở → bản tính, như sửa); hợp đồng không có bản tính ở đúng kỳ đó (bị bỏ vì rỗng, Q-51): 409 `PERIOD_CLOSED` "hãy thêm khoản vào kỳ đang mở" (không tự sinh hóa đơn cho nó); bản tính đó đã phát hành: STAFF 403 `FORBIDDEN`, ADMIN được (bản tính chỉ bị đánh dấu `needs_recalc`); chưa phát hành: lưu rồi tự tính lại (`calcNo` + 1, một `ReceivableCalculated`). Sửa được loại, diễn giải, số tiền, lý do, mã sự cố; kỳ và hợp đồng cố định từ lúc thêm.
- Q-41: `version` lệch: 409 `CONCURRENT_UPDATE` (so rõ ràng); `PUT` không đổi gì: 200, không ghi, phiên bản giữ nguyên; mỗi lần sửa thật tăng phiên bản đúng 1.

### Mã lỗi mới

`ONE_OFF_NOT_FOUND` (404), `NO_OPEN_PERIOD` (409); dùng lại `CONTRACT_NOT_FOUND`, `CONTRACT_NOT_ACTIVE`, `PERIOD_NOT_FOUND`, `FORBIDDEN` (từ việc 10, thay `PERIOD_CLOSED`), `CONCURRENT_UPDATE`, `VALIDATION_FAILED`.

**Test:** `OneOffChargeApiTest` (13, gồm test đua: một kết nối giữ khóa ghi dòng kỳ, luồng thêm khoản chờ khóa chia sẻ, kết nối kia chốt kỳ rồi nhả; cùng Spring context với `PeriodReadingApiTest`: `IntegrationTestBase` và `ActivationApiTest.FixedClock`). `PeriodTestData.cleanUp` xóa thêm `one_off_charge`.

## Hóa đơn kỳ (kế hoạch 2c, việc 7)

Bộ tính bản tính kỳ N của **một** hợp đồng: Q-04, Q-11, Q-12, Q-14, Q-15, Q-16, Q-17, Q-23, Q-25; bản thiết kế 7.2b, 8.2. Lớp Java thuần (gói `service`), không Spring, không database: bên gọi (chốt kỳ, việc 8; tính lại, việc 10) đọc dữ liệu, chọn sẵn đơn giá điện nước của từng kỳ, rồi ghi kết quả và hai con trỏ. Hợp đồng `ACTIVE` và (kế hoạch 2d, việc 2) `NOTICE_GIVEN`: bộ tính chỉ nhận một `endDate`, là **ngày kết thúc hiệu dụng** do bên gom đầu vào đặt (quy tắc 8).

```java
PeriodResult PeriodCalculator.calculate(PeriodInput in)                                // chốt kỳ: = calculate(in, true)
PeriodResult PeriodCalculator.calculate(PeriodInput in, boolean skipExpiredUnhandled)  // tính lại: false (quy tắc 2)
LocalDate PeriodCalculator.effectiveEnd(LocalDate endDate, LocalDate moveOutDate)     // quy tắc 8
boolean PeriodCalculator.goesToSettlement(PaymentSchedule schedule, LocalDate readingDate,
        LocalDate rentThrough, LocalDate moveOutDate)                                  // quy tắc 9 (chốt kỳ)

record PeriodInput(YearMonth periodMonth, LocalDate readingDate, int readingDay, PaymentSchedule schedule,
        LocalDate startDate, LocalDate endDate /* null: không thời hạn */,
        LocalDate rentCalculatedThrough /* T; null: chưa tính tiền thuê nào */,
        YearMonth feesChargedThrough /* null: chưa tính phí tháng nào */,
        ToLongFunction<LocalDate> rentAt, int heads /* khách đứng tên + người ở cùng */,
        List<MeterUsage> utilities /* mọi kỳ chưa lên hóa đơn, cũ trước, trong kỳ điện trước nước */,
        List<FeeCharge> monthlyFees /* FIXED, PER_HEAD đang áp dụng */, List<OneOff> oneOffs)
record MeterUsage(YearMonth periodMonth, UUID meterId, MeterType type, String feeName, FeeKind kind,
        long readingFrom, long readingTo, long usage, Long unitPriceVnd, List<FeeTier> tiers, LocalDate from, LocalDate to)
record FeeCharge(String feeName, FeeKind kind, int quantity, Function<LocalDate, Long> rateAt) // null: chưa có giá, đã ngừng
record OneOff(String type, String description, long amountVnd)
record PeriodResult(LocalDate issueDate, LocalDate dueDate, List<ReceivableLine.Value> lines, long totalVnd,
        LocalDate rentCalculatedThrough, YearMonth feesChargedThrough) // isEmpty(): không dòng nào (Q-51)
```

### Quy tắc

1. **Ngày phát hành, hạn đóng:** `issueDate` = ngày đầu tiên không trước `readingDate` mang số `issueDay`. `dueDate` = hạn đóng đầu tiên của lịch không trước `issueDate`: ngày cố định thì ngày `dueDay` (0 = cuối tháng) của tháng đó hoặc tháng sau; theo ngày bắt đầu thì ngày đầu một tháng tiền thuê theo `RentCalendar` (Q-03: ngày bắt đầu 31 cho ra 28/02, 30/04...). Mặc định, kỳ 11: 26/11 và 05/12.
2. **Quá ngày kết thúc chưa xử lý (Q-25):** `endDate` trước `readingDate` thì kết quả rỗng, hai con trỏ trả lại nguyên (điện nước, phí, phát sinh tích lại cho lần sau); hai ngày vẫn tính. Bên gọi vẫn đòi chỉ số (Q-22). Đây là quyết định **lúc chốt kỳ**: tính lại một bản tính đã có (mục "Tính lại") gọi `calculate(in, false)`, bỏ qua bước này, nên khi hợp đồng bị rút ngắn về trước ngày đọc của một kỳ đã chốt sớm, bản tính kỳ đó giữ điện nước và khoản phát sinh, phí tháng chia ngày đến ngày kết thúc mới (trước đợt sửa sau rà soát toàn nhánh: mất lặng lẽ, không lần chốt nào thu lại).
3. **Tiền thuê (Q-04, Q-12):** từ T + 1 (chưa có T: `startDate`), lần lượt từng tháng tiền thuê: dừng khi ngày đầu dòng vượt `endDate`, hoặc khi kỳ được gán của tháng (`dueDateFor` → `issueDateFor` → `periodMonthFor`) sau kỳ N. Mỗi tháng còn lại một dòng `RENT` [max(đầu tháng, T + 1), min(cuối tháng, `endDate`)], giá `rentAt(ngày đầu dòng)`, chia ngày theo số ngày của tháng tiền thuê khi không trọn (Q-11). Diễn giải như hóa đơn đầu: `Tiền thuê dd/MM/yyyy–dd/MM/yyyy`, thêm ` (N/M ngày)` khi chia. Kỳ bị bỏ thì kỳ sau thu bù, mỗi tháng một dòng. Trả sau dùng đúng `dueDateFor` (hạn đầu tiên sau cuối tháng), không xử lý riêng.
4. **Điện nước (Q-16, Q-17):** mỗi `MeterUsage` một nhóm dòng, theo thứ tự đưa vào; `METERED_TIERED` qua `TariffCalculator.tiered` (ngưỡng đầy đủ cho từng kỳ), `METERED_FLAT` qua `flat`. Nhãn `"<tên khoản> kỳ MM/yyyy"`, ví dụ `Điện kỳ 11/2026 bậc 1 (0–100)`, `Nước kỳ 11/2026`. Loại dòng `ELECTRICITY` hoặc `WATER` theo `MeterType`; mọi dòng mang `meterId`, `readingFrom`, `readingTo`, `periodFrom` = `from`, `periodTo` = `to` của kỳ đó. Lượng dùng 0 thì không có dòng.
5. **Phí tháng (Q-14, Q-15, Q-17):** mỗi tháng dương lịch từ sau `feesChargedThrough` (chưa có: tháng chứa `startDate`) đến `periodMonth`. Số ngày = giao của tháng với [`startDate`, `endDate`]; 0 ngày thì bỏ tháng. Đơn giá `rateAt(readingDate)` cho tháng N, `rateAt(ngày cuối tháng)` cho tháng thu bù; null thì không dòng. `FIXED` → `FIXED_FEE` (đơn giá × `quantity`, số lượng 0 không dòng), `PER_HEAD` → `PER_HEAD_FEE` (đơn giá × `heads`). Nhãn `"<tên khoản> tháng MM/yyyy"`, thêm ` (N/M ngày)` khi chia; `periodFrom`/`periodTo` = phần tháng hợp đồng phủ.
6. **Phát sinh:** mỗi `OneOff` một dòng loại `type` (`ONE_OFF`, `DEPOSIT_TOPUP`, `ADJUSTMENT`), `quantity` 1, đơn giá = số tiền (được âm), không khoảng ngày.
7. **Thứ tự và con trỏ:** tiền thuê, điện nước (thứ tự đưa vào), phí (theo tháng, rồi thứ tự đưa vào), phát sinh. `totalVnd` = tổng các dòng đã làm tròn. T mới = `periodTo` lớn nhất của dòng `RENT` (không có thì giữ T cũ); con trỏ phí mới = tháng sau hơn giữa con trỏ vào và `periodMonth` (không bao giờ lùi; việc 8, `feePointerNeverMovesBackwards`), trừ quy tắc 2.
8. **Ngày kết thúc hiệu dụng** (kế hoạch 2d, việc 2; Q-23, Q-26): `effectiveEnd` = ngày ra nếu hợp đồng đã báo trả (có `move_out_date`), kể cả khi ngày ra **sau** ngày kết thúc (khách ở và trả đến ngày ra; brief viết "ngày sớm hơn của hai ngày", nhưng ví dụ của Q-23 "P.201 ra 10/12" có ngày kết thúc 30/11 và thu 01/12–10/12, nên ngày ra thắng); chưa báo trả thì ngày kết thúc. `PeriodInputAssembler` là nơi duy nhất đặt `PeriodInput.endDate` bằng hàm này, cho cả `assemble` (chốt kỳ) lẫn `assembleAsOf` (tính lại): tiền thuê (quy tắc 3), phí tháng chia ngày (quy tắc 5) và kiểm Q-25 (quy tắc 2) đều dừng ở ngày ra. Ví dụ P.201 ra 10/12, kỳ 11: thuê 01/12–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.484, phí tháng 11 trọn.
9. **Bỏ qua để quyết toán** (Q-23; `goesToSettlement`, chỉ chốt kỳ gọi): hợp đồng có ngày ra X bị kỳ bỏ qua khi T ≥ X hoặc X trước ngày phát hành của bản tính kỳ đó theo lịch **hiện tại** của hợp đồng (cùng hàm ngày phát hành của quy tắc 1). Chưa báo trả: không bao giờ. Ví dụ kỳ 11 (phát hành 26/11): P.201 ra 30/11, T = 30/11: bỏ qua; ra 10/12, T = 30/11: lập hóa đơn; trả sau ra 30/11, T = 31/10: lập hóa đơn (thu tháng 11); ra 25/11: bỏ qua, ra 26/11: không; lịch phát hành ngày 7 ra 05/12: bỏ qua.

Hệ quả của Q-25 với **trả sau**: hợp đồng ngày cố định ngày 5, kết thúc 14/01/2027: tháng 01–14/01 thuộc kỳ 01/2027 (đọc 25/01, sau ngày kết thúc), nên kỳ đó bỏ qua hợp đồng; phần này để quyết toán (2d) hoặc gia hạn.

Tham số thiếu (`null` ở kỳ, ngày đọc, lịch, ngày bắt đầu, `rentAt`), ngày kết thúc trước ngày bắt đầu, số người âm, khoản đồng hồ đưa vào làm phí tháng hay ngược lại, `METERED_FLAT` thiếu đơn giá: ném ngoại lệ.

### Ví dụ (đọc ngày 25, lịch mặc định, bảng giá mẫu, kỳ 11 trừ khi nêu)

| Ca | T, con trỏ phí vào | Dòng | Tổng | Phát hành, hạn | T, phí ra |
|---|---|---|---|---|---|
| P.203 | 30/11, 10/2026 | tháng 12 6.000.000; điện 145 kWh 200.000 + 112.500; nước 11 m³ 187.000; phí T11 300.000 | 6.799.500 | 26/11, 05/12 | 31/12, 11/2026 |
| P.102 | 30/11, 10/2026 | 5.500.000; điện 96 kWh 192.000; nước 8 m³ 136.000; phí 300.000; thay bản lề 120.000 | 6.248.000 | 26/11, 05/12 | 31/12, 11/2026 |
| P.304, vào 16/11 | 30/11 (hóa đơn đầu), chưa có | 6.500.000; điện 30 kWh 60.000; nước 2 m³ 34.000; phí T11 (15/30) 150.000 | 6.744.000 | 26/11, 05/12 | 31/12, 11/2026 |
| P.305 | 30/11, 10/2026 | 5.800.000; điện 262 kWh ba dòng 200.000 + 250.000 + 186.000; nước 170.000; phí 300.000 | 6.906.000 | 26/11, 05/12 | 31/12, 11/2026 |
| Villa | 30/11, 10/2026, không phí | 45.000.000 | 45.000.000 | 26/11, 05/12 | 31/12, 11/2026 |
| 7.000.000, vào 28/11, kích hoạt sau chốt kỳ 11; **kỳ 12** | 31/12, chưa có | tháng 1 7.000.000; điện 20 kWh từ lần đọc nhận phòng 40.000; phí T11 (3/30) 30.000; phí T12 300.000 | 7.370.000 | 26/12, 05/01 | 31/01, 12/2026 |
| P.201 kỳ 11 và 12 chưa lên hóa đơn; **kỳ 12** | | điện kỳ 11 230 kWh 540.000 (ba dòng), kỳ 12 35 kWh 70.000 (không gộp 645.000) | | | |
| Bỏ kỳ 11; **kỳ 12** | 30/11, 10/2026 | tháng 12, tháng 1 (mỗi tháng một dòng); phí T11, T12 | 12.600.000 | 26/12, 05/01 | 31/01, 12/2026 |
| Kết thúc 31/10 (Q-25) | 31/10, 10/2026 | không dòng nào | 0 | 26/11, 05/12 | 31/10, 10/2026 |
| Kết thúc 20/12 | 30/11, 10/2026 | 01/12–20/12 (20/31) 3.870.968; phí T11 300.000 | 4.170.968 | 26/11, 05/12 | 20/12, 11/2026 |
| Kết thúc 28/12; **kỳ 12** | 28/12, 11/2026 | phí T12 (28/31) 270.968 | 270.968 | 26/12, 05/01 | 28/12, 12/2026 |
| P.102 kết thúc 31/12 chưa gia hạn; **kỳ 12** | 31/12, 11/2026 | không có tháng 1; điện nước kỳ 12, phí T12 | | 26/12, 05/01 | 31/12, 12/2026 |
| Theo ngày bắt đầu 16, trả trước, phát hành 7 | 15/12 | 16/12–15/01 trọn tháng | | 07/12, 16/12 | 15/01 |
| Ngày 5, trả sau | 31/10, 10/2026 | tháng 11 6.000.000; phí T11 300.000 | 6.300.000 | 26/11, 05/12 | 30/11, 11/2026 |
| Gửi xe 2 xe; phí đã ngừng; rác 2 người × 50.000 | 31/12, 10/2026 | gửi xe 200.000; rác 100.000 | 300.000 | | |
| Phí 350.000 từ 15/11 (Q-17) | 31/12, 10/2026 | phí T11 350.000 (giá tại ngày đọc) | 350.000 | | |

**Test:** `PeriodCalculatorTest` (22, Java thuần; kế hoạch 2d việc 2 thêm `effectiveEndIsEarlierOfEndDateAndMoveOut` (P.201 ra 10/12: 1.935.484, điện nước kỳ 11, phí tháng 11 trọn, tổng 2.979.484) và `moveOutGoesToSettlementWhenRentReachesItOrBeforeIssueDate` (các ví dụ của quy tắc 9)): các ca trên, lượng dùng 0, con trỏ phí không lùi, tính lại không áp quy tắc 2 (kết thúc 20/11, kỳ 11: điện, phát sinh, phí tháng 11 20/30 = 200.000), và một test tính chất chạy 18 kỳ liên tiếp (con trỏ kỳ trước làm đầu vào kỳ sau) cho 4 tổ hợp lịch × ngày bắt đầu 1, 15, 16, 28, 31 × có/không bỏ một kỳ × có/không ngày kết thúc: các dòng `RENT` nối liền từ ngày bắt đầu, không chồng, không hở, không vượt ngày kết thúc; phần cuối chưa thu chỉ được phép khi kỳ được gán của nó có ngày đọc sau ngày kết thúc (Q-25).

## Chốt kỳ (kế hoạch 2c, việc 8)

Bản thiết kế 8.2 bước 2–4; Q-05, Q-06, Q-10, Q-12, Q-14, Q-16, Q-17, Q-22, Q-23, Q-25, Q-27, Q-34, Q-51, Q-55; phán quyết R1, R2. Chốt kỳ N của một cơ sở: trong **một giao dịch**, tính bản tính kỳ của mọi hợp đồng `ACTIVE` và `NOTICE_GIVEN` (kế hoạch 2d, việc 2) của cơ sở bằng `PeriodCalculator` (mục "Hóa đơn kỳ"), lưu bản tính và con trỏ phí, đánh dấu kỳ `CLOSED`, phát sự kiện.

### Bảng (`V10__contract_billing_state.sql`)

- `contract_billing_state`: `contract_id` (khóa `contract_billing_state_pkey`, khóa ngoại `contract_billing_state_contract_fk` sang `contract`, xóa theo hợp đồng), `fees_charged_through` (dạng `2026-11`, `contract_billing_state_month_ck`), bốn cột kiểm toán. Con trỏ phí tháng (Q-12): phí cố định và phí theo đầu người đã tính đến hết tháng này. Chỉ chốt kỳ ghi, và chỉ khi tạo bản tính. Thực thể `ContractBillingState`.
- `receivable` thêm `rent_through_before` (`date`) và `fees_through_before` (`text`, `receivable_fees_through_before_ck`): T và con trỏ phí đã đưa vào bộ tính khi tạo bản tính kỳ (phán quyết R1), để tính lại (việc 10) chạy lại đúng phép tính (từ phán quyết R6, tính lại dùng `fees_through_before` và T hiện tại; `rent_through_before` chỉ còn là dấu vết). `receivable_pointers_period_ck`: loại khác `PERIOD` thì cả hai null. Null nghĩa là "lúc đó chưa tính gì" (ví dụ P.304: chưa có phí tháng nào).

T không lưu: vẫn là `period_to` lớn nhất của dòng `RENT` (`ReceivableRepository.rentCalculatedThrough`).

### API

| Đường | Quyền | Kết quả |
|---|---|---|
| `POST /v1/periods/{id}/close` `{version*}` | ADMIN, STAFF | 200 `{period{...như GET kỳ}, receivables[{receivableId, contractId, unitCode, tenantName, issueDate, dueDate, totalVnd}], skipped[{contractId, unitCode, reason}]}`. `receivables` theo mã hợp đồng; `reason` là `EXPIRED_UNHANDLED` (hợp đồng `ACTIVE` đã qua ngày kết thúc trước ngày đọc, chưa xử lý, Q-25), `MOVE_OUT_SETTLEMENT` (đã báo trả, kỳ này bỏ qua để quyết toán, Q-23; kế hoạch 2d, việc 2) hoặc `NOTHING_TO_CHARGE` (không có khoản nào, Q-51). Phản hồi dựng trong giao dịch chốt (không đọc lại sau khi xác nhận) |

### Luồng (`PeriodCloseService.close`, một giao dịch)

1. Lấy mã cơ sở của kỳ bằng câu chỉ đọc cột (`BillingPeriodRepository.findPropertyId`, không nạp thực thể); không có: 404 `PERIOD_NOT_FOUND`. Lấy **khóa cơ sở** `PropertyLock.acquire(propertyId)`. Rồi nạp kỳ **lần đầu** dưới khóa ghi (`findForUpdate`, `for update`): Hibernate trả lại bản đã nạp với trạng thái cũ nếu nạp trước rồi mới khóa (bài học của việc 5, 6).
2. So `version` (409 `CONCURRENT_UPDATE`); kỳ phải `OPEN` (409 `PERIOD_CLOSED`); kỳ tháng N−1 của cơ sở phải `CLOSED` hoặc không có (409 `PREVIOUS_PERIOD_OPEN`, `detail` nêu kỳ phải chốt trước).
3. **Chặn** (409 `PERIOD_NOT_READY`): theo đúng "phòng phải đọc" của `ReadingService.requiredUnits` (Q-22, kể cả hợp đồng quá hạn chưa xử lý và hợp đồng đã báo trả mà ngày ra không trước ngày đọc), mỗi đồng hồ phải đọc: chưa có lần đọc của kỳ ("Thiếu chỉ số điện của kỳ"); lần đọc đã lưu là của khách trước (kế hoạch 2d, việc 2: "Chỉ số điện của kỳ là của khách trước: nhập lại cho hợp đồng đang ở"); lần đọc có `usage` null, tức chưa có mốc trước vì thiếu lần đọc nhận phòng (Q-55); lần đọc bất thường chưa xác nhận (Q-19); và (đợt sửa sau rà soát toàn nhánh) mọi lần đọc sẽ lên bản tính của kỳ này mà chỉ số đã lưu nhỏ hơn mốc trước hiện tại ("Chỉ số điện kỳ MM/yyyy nhỏ hơn mốc trước", từ `ReadingBelowBaselineException` của bộ gom; bước 4 tính hết mọi hợp đồng trước khi ghi gì, nên các lỗi này nằm cùng danh sách, sau các lỗi trên). `errors[{field, message}]` đủ danh sách (`field` = mã phòng, `message` = lý do tiếng Việt), `detail` nêu tối đa 10 mã phòng (thêm "và N phòng khác"). Lỗi này do `PeriodNotReadyException` + `PeriodNotReadyHandler` (`@RestControllerAdvice` đứng trước bộ xử lý chung) trả, vì `DomainException` của `libs/common` không mang `errors`.
4. Mỗi hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN` của cơ sở, theo mã (`ContractRepository.findByPropertyIdAndStatusInOrderById`): trước hết, hợp đồng có ngày ra mà `PeriodCalculator.goesToSettlement(lịch hiện tại, ngày đọc, T, ngày ra)` (Q-23; T = `rentCalculatedThrough`) thì bỏ qua, không gom đầu vào, `skipped` lý do `MOVE_OUT_SETTLEMENT`: không bản tính, không phát, không đếm, hai con trỏ giữ nguyên; điện nước, phí, khoản phát sinh của kỳ dồn vào quyết toán (hoặc vào kỳ kế tiếp nếu hủy báo trả, Q-27: con trỏ chưa đi nên kỳ sau thu bù tiền thuê từng tháng một dòng, điện nước mỗi kỳ một nhóm, phí từng tháng). Còn lại: `PeriodInputAssembler.assemble(hợp đồng, kỳ)` (ngày kết thúc hiệu dụng, mục "Hóa đơn kỳ" quy tắc 8) → `PeriodCalculator.calculate` (tính cho mọi hợp đồng trước, rồi mới ghi; đầu vào của một hợp đồng chỉ đọc dữ liệu của chính nó nên kết quả như tính xen giữa các lần ghi). Rỗng: không tạo, không phát, không đếm (Q-51), hai con trỏ giữ nguyên, ghi vào `skipped` (`EXPIRED_UNHANDLED` chỉ với hợp đồng `ACTIVE` có ngày kết thúc trước ngày đọc; hợp đồng đã báo trả mà ngày kết thúc đã qua, ngày ra còn tới thì không phải "đã hết hạn, chưa xử lý" và được thu đến ngày ra). Có dòng: lưu `receivable` (`Receivable.period`: loại `PERIOD`, `period_id`, `calc_no` 1, `issue_immediately` false, lịch của hợp đồng, hai con trỏ đầu vào), rồi đặt `contract_billing_state.fees_charged_through` = con trỏ phí mới (thêm dòng nếu chưa có).
5. Kỳ: `CLOSED`, `closed_at` = bây giờ (bean `Clock`), `receivable_count` = số bản tính đã tạo. Flush (phiên bản kỳ +1), rồi `BillingPeriodEvents.publish` (`BillingPeriodUpserted`, `status CLOSED`, `closedAt`, `receivableCount`), rồi `ReceivableEvents.publish` từng bản tính theo thứ tự trên.

Lỗi ở bất kỳ bước nào làm cả giao dịch hủy: kỳ còn `OPEN`, phiên bản giữ nguyên, không bản tính, không con trỏ, không sự kiện.

### Gom đầu vào (`PeriodInputAssembler`, dùng lại ở việc 10)

- Kỳ, ngày đọc của kỳ, ngày đọc trong cài đặt cơ sở (mặc định 25), lịch, ngày bắt đầu của hợp đồng, ngày kết thúc hiệu dụng (`PeriodCalculator.effectiveEnd`: ngày ra của hợp đồng đã báo trả, không thì ngày kết thúc; kế hoạch 2d, việc 2; chỉ đặt ở đây, cho cả chốt kỳ lẫn tính lại); giá thuê `Contract.rentAt`; số người = 1 + số người ở cùng đang ghi trên hợp đồng.
- T = `rentCalculatedThrough`; con trỏ phí = `contract_billing_state` (chưa có dòng: null).
- **"Đã lên hóa đơn"** của điện nước và khoản phát sinh: kỳ M = kỳ lớn nhất trong các bản tính `PERIOD` của hợp đồng (`ReceivableRepository.lastPeriodBilled`; chưa có: trước mọi kỳ). Mỗi bản tính kỳ N gom **mọi** lần đọc kỳ của hợp đồng và mọi khoản phát sinh của hợp đồng ở các kỳ sau M đến hết N (`MeterReadingRepository.findPeriodReadingsBetween`, `OneOffChargeRepository.findBetween`), nên mọi thứ của kỳ không sau M đã được xét ở một bản tính, kể cả lần đọc lượng dùng 0 hay khoản điện bị hợp đồng bỏ (chúng không ra dòng nào và không bị xét lại). Kỳ bị bỏ qua (Q-25, rỗng) không tạo bản tính nên lần đọc, khoản phát sinh của nó tích lại cho bản tính kế tiếp (Q-16: mỗi kỳ một nhóm dòng). Không cần cột mới trên `receivable_line`; dòng điện nước vẫn mang `meter_id`, `reading_from`, `reading_to`, `period_from`, `period_to`.
- **Điện nước** (Q-16, Q-17): mỗi lần đọc có lượng dùng thành một `MeterUsage`: khoản phí theo đồng hồ cùng loại (`meter_type`) của cơ sở, chưa ngừng tại ngày đọc của kỳ P của lần đọc (`ended_on` null hoặc sau ngày đó) và không bị hợp đồng bỏ (`EXCLUDED`); đơn giá hiệu lực tại ngày đọc của P: đơn giá ghi đè của hợp đồng nếu có cái hiệu lực, không thì của cơ sở. Không có khoản hay đơn giá: lần đọc đó không lên dòng nào. `readingFrom` = mốc trước (`ReadingService.baseline`), `readingTo` = chỉ số đã lưu. **Lượng dùng** = tính lại từ hai số đó bằng `ReadingService.usage` (cùng quy tắc với lúc nhập, thay đồng hồ thì vế cũ cộng vế mới), không lấy cột `usage` đã lưu: số lượng trên hóa đơn luôn khớp hai chỉ số in trên nó, kể cả khi `usage` đã lưu lệch (đua giữa hai lần nhập ở kỳ mở, hay nhập đua với sửa lần đọc nhận phòng). Cột `usage` vẫn quyết định lần đọc có lên dòng không (null: chưa có mốc, bỏ qua). Chỉ số nhỏ hơn mốc: `ReadingBelowBaselineException` (chốt kỳ: một dòng của `PERIOD_NOT_READY`; tính lại: 400 `READING_DECREASED` nêu mã phòng). `from` = ngày sau ngày của mốc, nhưng không sau `to` (mốc cùng ngày hay sau ngày đọc: lần đọc nhận phòng đúng ngày đọc, lần đọc kỳ trước nhập muộn; trước đợt sửa sau rà soát toàn nhánh: vi phạm `receivable_line_period_ck`, chốt kỳ 500), `to` = ngày đọc. Thứ tự: kỳ cũ trước, trong kỳ điện trước nước.
- **Phí tháng** (Q-14, Q-15, Q-17): mọi khoản `FIXED`, `PER_HEAD` của cơ sở (cả khoản đã ngừng, theo tên) trừ khoản hợp đồng bỏ; số lượng của ghi đè nếu có (chỉ `FIXED`), không thì số lượng mặc định; `rateAt(d)` = null khi khoản đã ngừng tại `d` (`ended_on <= d`), không thì đơn giá ghi đè hiệu lực tại `d`, không thì của cơ sở.
- Khoản phát sinh: `ONE_OFF`, `DEPOSIT_TOPUP`, `ADJUSTMENT` theo kỳ rồi thứ tự nhập.
- **Tính lại** (`assembleAsOf(contract, period, receivable)`, việc 10): như trên nhưng "tại bản tính đó": lịch đã lưu trong bản tính; con trỏ phí = `fees_through_before`; T = T **hiện tại** của hợp đồng (`rentCalculatedThrough`, phán quyết R6; không phải `rent_through_before`): dòng tiền thuê bộ tính trả ra là các tháng mới thu được từ T + 1, nối sau khoảng ngày đã lưu; "đã lên hóa đơn" = kỳ của bản tính `PERIOD` gần nhất **trước** nó (`lastPeriodBilledBefore`, kể cả bản đã hủy). Xem mục "Tính lại".

### Khóa và thứ tự khóa

- `PropertyLock.acquire(propertyId)`: `select pg_advisory_xact_lock(hashtextextended('leasing.property:' || id, 0))`, khóa tư vấn trong giao dịch (nhả khi giao dịch kết thúc); gọi ngoài giao dịch ném `IllegalStateException`. Ai lấy: chốt kỳ (đầu tiên), kích hoạt (sau dòng hợp đồng và dòng bản sao phòng, trước khi tính hóa đơn đầu), mở kỳ tay và việc định kỳ (trước mọi bước kiểm), và từ việc 10 mọi đường tính lại (sau dòng hợp đồng, xem mục "Tính lại").
- Chốt kỳ: khóa cơ sở → dòng kỳ `for update`. Nhập chỉ số, tính lại theo dây chuyền và thêm khoản phát sinh giữ khóa chia sẻ (`findForShare`) trên dòng kỳ rồi kiểm lại `OPEN`: chốt kỳ chờ chúng xong, chúng chờ chốt kỳ xong rồi thấy kỳ đã chốt. Kích hoạt: dòng hợp đồng → dòng bản sao phòng → khóa cơ sở. Chốt kỳ chỉ ghi dòng trỏ tới hợp đồng đã `ACTIVE` (hay `NOTICE_GIVEN`) trong ảnh chụp của nó, nên không chờ khóa của kích hoạt đang chạy; không có vòng chờ. Báo trả, sửa và hủy báo trả (mục "Báo trả phòng") lấy khóa cơ sở trước khi xác nhận, nên chạy lần lượt với chốt kỳ: chốt kỳ thấy trạng thái và ngày ra hoặc trước hẳn, hoặc sau hẳn thao tác đó. Việc 2 của kế hoạch 2d không thêm khóa nào.

### Sự kiện

- `BillingPeriodUpserted` (`leasing.billing-period.upserted.v1`): `aggregateVersion` = phiên bản kỳ sau khi chốt (mở là 0, chốt là 1), `status CLOSED`, `closedAt`, `receivableCount` (chỉ bản tính có dòng; Tài chính so với số nháp của kỳ, Q-05). Phát trước các bản tính.
- `ReceivableCalculated` (`leasing.receivable.calculated.v1`) mỗi bản tính: như hóa đơn đầu (mục "Kích hoạt"), với `kind PERIOD`, `periodId`, `periodMonth` (dạng `2026-11`), `issueDate` và `dueDate` theo lịch của hợp đồng (mặc định 26/11 và 05/12 cho kỳ 11; theo ngày bắt đầu 16 phát hành ngày 7: 07/12 và 16/12), `issueImmediately` false, `calcNo` 1. `ReceivableEvents` không đổi: nó đã đọc các trường này từ bản tính.

### Mã lỗi mới

`PREVIOUS_PERIOD_OPEN` (409), `PERIOD_NOT_READY` (409, kèm `errors[]`); dùng lại `PERIOD_NOT_FOUND` (404), `PERIOD_CLOSED` (409), `CONCURRENT_UPDATE` (409), `VALIDATION_FAILED` (thiếu `version`).

**Test:** `PeriodCloseSampleDataTest` (2; đồng hồ cố định 25/11/2026 17:40 giờ Việt Nam, `PeriodCloseSampleDataTest.FixedClock` công khai cho các test sau dùng chung, một Spring context mới): dựng Apartment theo `du-lieu-mau.md` mục 3–5 (10 hợp đồng, P.201 không dựng) rồi chốt kỳ 11 qua API: 10 bản tính, tổng 67.004.500, từng phòng đúng cột "Tổng", các dòng của P.203 và P.304, hai con trỏ ra và vào, `receivable_count` 10, sự kiện kỳ `CLOSED` mang 10 đứng trước mười `ReceivableCalculated` `kind PERIOD` phát hành 26/11, hạn 05/12; villa kỳ 11 một dòng tiền thuê 45.000.000. Qua API: bảng giá, đồng hồ, khách, hợp đồng và kích hoạt, lần đọc nhận phòng P.304, mở kỳ 11, chỉ số 25/11, khoản phát sinh P.102, xác nhận bất thường P.305. Bằng SQL: cơ sở và bản sao phòng, kỳ 10 đã chốt, chỉ số 25/10 (kỳ 10), bản tính kỳ 10 có dòng tiền thuê tháng 11 và con trỏ phí 2026-10 của chín hợp đồng cũ. `PeriodCloseApiTest` (21; đồng hồ 04/12/2026, cùng Spring context với `PeriodReadingApiTest`; đợt sửa sau rà soát toàn nhánh thêm 5: lần đọc nhận phòng cùng ngày với lần đọc kỳ và mốc ghi ngày sau ngày đọc đều cho dòng điện 25/11–25/11; lượng dùng đã lưu lệch (điện 70 thay vì 50, nước thay đồng hồ 99 thay vì 3 + 4) thì hóa đơn vẫn 50 và 7; chỉ số nhỏ hơn mốc chặn chốt (`PERIOD_NOT_READY` nêu P.101) và tính lại (400 `READING_DECREASED` nêu P.101); trả sau hạn 28 phát hành 27, kỳ 12 chốt sớm rồi rút ngắn về 20/12: bản tính kỳ 12 giữ điện, phí tháng 12 thành 193.548): cách gom đầu vào, mỗi ca một hợp đồng và số tiền từng dòng tính tay (giá riêng của hợp đồng thắng từ ngày hiệu lực, giá riêng có hiệu lực sau ngày đọc không dùng, tháng thu bù lấy giá ngày cuối tháng; khoản bị hợp đồng bỏ cho cả điện và phí tháng; khoản ngừng đúng hay trước ngày đọc không lên dòng, ngừng sau ngày đọc vẫn tính; số lượng riêng 2 xe và 0; phí đầu người với hai người ở cùng = 3 người), lỗi ở hợp đồng thứ hai làm cả lượt chốt hủy (không bản tính, con trỏ phí như cũ, không sự kiện, kỳ còn mở), kỳ trước còn mở, thiếu chỉ số nêu đúng phòng (không ghi gì, không sự kiện), thiếu lần đọc nhận phòng, bất thường chưa xác nhận, chốt hai lần, phiên bản cũ và kỳ không có, hợp đồng quá hạn bị bỏ qua nhưng vẫn đòi chỉ số, hợp đồng không có gì để tính không được đếm, lịch riêng (07/12, 16/12), hai kỳ liên tiếp (tháng 12 rồi tháng 1, không chồng, con trỏ đúng), ràng buộc chồng ngày tiền thuê vẫn chặn. `PeriodCloseNoticeApiTest` (11; kế hoạch 2d việc 2; cùng đồng hồ 25/11 và cùng Spring context; hợp đồng sang `NOTICE_GIVEN` qua `POST /v1/contracts/{id}/notice`; lịch sử P.201 bằng SQL: chỉ số 25/10 (5.210, 402), bản tính kỳ 10 đặt T, con trỏ phí 2026-10, hóa đơn đầu và kỳ 10 đã phát hành): dữ liệu mẫu kỳ 11 cộng P.201 ra 30/11 (11 phòng phải đọc, thiếu chỉ số P.201 chặn chốt, rồi 10 bản tính 67.004.500 và P.201 trong `skipped` `MOVE_OUT_SETTLEMENT`, con trỏ giữ); P.201 ra 10/12 (2.979.484 = 1.935.484 + 540.000 + 204.000 + 300.000, T = 10/12); trả sau ra 30/11 (7.044.000, thu tháng 11); ra 20/11 trước ngày đọc (không có trong màn kỳ, đồng hồ của nó `READING_NOT_REQUIRED`, chốt không đòi chỉ số, bỏ qua); kết thúc 20/11 báo trả ra 10/12 (không `EXPIRED_UNHANDLED`; 21/11–30/11 2.000.000 và 01/12–10/12 1.935.484); hủy báo trả rồi chốt kỳ 12 (13.448.000: tháng 12 và tháng 1 hai dòng, điện nước kỳ 11 và 12 hai nhóm, phí tháng 11 và 12); báo trả ra 20/11 sau khi kỳ 11 đã chốt (bản tính chưa phát hành tự tính lại: tháng 12 giữ nguyên, phí tháng 11 thành 200.000, `calcNo` 2, một sự kiện; hủy báo trả: phí 300.000, `calcNo` 3, thêm một sự kiện; T = 31/12 suốt). Các vòng sửa thêm 4: cùng ca với bản tính kỳ 11 đã phát hành (không đổi, `needs_recalc`, có trong `affectedReceivables`); ra 10/12 sau khi chốt (dòng 01/12–31/12 không bị cắt, bản tính không đổi); hóa đơn đầu không đổi khi ra đúng ngày bắt đầu (Q-28); hồi quy R2: bản tính kỳ 11 chưa phát hành, kỳ 12 đã phát hành, báo trả ra 20/12 rồi hủy: từ 01/11 đến 31/01 mỗi ngày đúng một dòng tiền thuê, T = 31/01 ở mỗi bước. `PeriodCloseRaceTest` (1; cùng đồng hồ 25/11): 20 lượt, mỗi lượt một cơ sở mới, hợp đồng nháp bắt đầu 28/11, hai luồng MockMvc mở cùng lúc kích hoạt và chốt kỳ 11: cả hai 200, tháng 12 nằm trong đúng một dòng `RENT` (phán quyết R2). `PeriodTestData.cleanUp` xóa thêm `contract_billing_state`, `fee_rate`, `fee_item`.

## Trạng thái hóa đơn từ Tài chính (kế hoạch 2c, việc 9)

Leasing nghe `finance.invoice.upserted.v1` (`InvoiceUpserted(invoiceId, receivableId, calcNo, status)`, `status` là `DRAFT`, `ISSUED` hoặc `VOIDED`) và ghi vào `receivable` việc "lần tính hiện hành đã phát hành chưa": dữ kiện này sau đó quyết định ai được tính lại (Q-35, Q-37). Tài chính chưa có (kế hoạch 3); test tự gửi sự kiện.

### Bảng (`V11__receivable_invoice_status.sql`)

`receivable.invoice_status text`, `receivable.issued_calc_no int` (V11) và `receivable.invoice_version bigint` (`V12__receivable_invoice_version.sql`, phán quyết R4), cả ba cùng null (chưa có hóa đơn nào báo về). Ràng buộc: `receivable_invoice_status_ck` (ba giá trị), `receivable_issued_calc_no_ck` (>= 1), `receivable_invoice_version_ck` (>= 0), `receivable_invoice_triple_ck` (ba cột cùng null hoặc cùng có; V12 thay `receivable_invoice_pair_ck` của V11). `invoice_version` là `aggregateVersion` của sự kiện hóa đơn đã ghi gần nhất.

`Receivable` không có `@Version`. Bên nghe không va chạm với một lần tính lại đang chạy vì hai việc: thực thể ánh xạ ba cột chỉ đọc (`insertable = false, updatable = false`) nên JPA không bao giờ ghi chúng, và bên nghe ghi bằng một câu lệnh có điều kiện, không nạp rồi lưu thực thể. Bên nghe cũng không đổi `updated_at`, `updated_by`. `Receivable.isIssued()` = `invoice_status = 'ISSUED'` và `issued_calc_no = calc_no`.

### Hàng đợi và cách ghi

| Hàng đợi | Gắn với | Bên nhận |
|---|---|---|
| `leasing.finance-invoice` (`MessagingConfig.FINANCE_INVOICE_QUEUE`, kèm `.dlq`) | `finance.invoice.upserted.v1`; `finance.deposit.settled.v1` (từ kế hoạch 2d việc 8, mục "Kết thúc hợp đồng khi cọc đã xử lý xong") | `FinanceInvoiceListener` |

Làm theo `PropertyCopyListener`: rẽ theo `type` của phong bì qua bảng `type` → nhánh (test liên kết `FinanceInvoiceListenerBindingsTest`), `IdempotentConsumer.runOnce(eventId, "leasing.finance-invoice", …)`, log chỉ có tên lớp ngoại lệ (`SafeExceptions`). Tin hỏng, thiếu `receivableId`, `calcNo` < 1 hoặc `status` lạ: ném lỗi, thử 3 lần rồi sang `leasing.finance-invoice.dlq`.

Ghi bằng một câu lệnh có điều kiện (`ReceivableRepository.recordInvoiceStatus`), không nạp rồi lưu thực thể:

```sql
update receivable
   set invoice_status = :status, issued_calc_no = :calcNo, invoice_version = :version
 where id = :id and :calcNo <= calc_no
   and (issued_calc_no is null or (:calcNo, :version) >= (issued_calc_no, invoice_version))
```

`:version` là `aggregateVersion` của phong bì (bộ đếm của chính hóa đơn, tăng mỗi lần hóa đơn đổi; Q-37). Cặp (`calcNo`, `aggregateVersion`) so theo thứ tự từ điển: `calcNo` mới hơn thắng bất kể phiên bản; cùng `calcNo` thì phiên bản cao hơn thắng, nên `DRAFT` đến muộn sau `ISSUED`, hay `ISSUED` đến muộn sau `VOIDED`, không đảo được trạng thái (kể cả khi tin được đẩy lại từ hàng đợi lỗi); `ISSUED` rồi `VOIDED` cùng `calcNo` với phiên bản cao hơn là hợp lệ; trùng cả hai (tin giao lại với `eventId` mới) thì ghi lại cùng giá trị. Sự kiện có `calcNo` lớn hơn `calc_no` hiện hành của khoản phải thu bị bỏ, log một dòng `WARN` (chỉ mã và số) và không phải lỗi (không thử lại, không sang hàng đợi lỗi), nên không chặn các sự kiện đúng về sau. `receivableId` không có trong bảng: bỏ qua, log `WARN` "không có khoản phải thu <mã>" (chỉ mã). Bản tính tính lại lên `calcNo` 2 mà Tài chính mới báo `ISSUED` của 1 thì `isIssued()` false.

**Test:** `FinanceInvoiceListenerTest` (13: phát hành, nháp, `calcNo` cũ bị bỏ dù phiên bản lớn, phiên bản cao hơn cùng `calcNo` ghi đè, `DRAFT` đến muộn sau `ISSUED` bị bỏ, `ISSUED` đến muộn sau `VOIDED` bị bỏ, `calcNo` mới thắng bất kể phiên bản, `calcNo` vượt hiện hành bị bỏ kèm `WARN` rồi sự kiện đúng vẫn áp, phát hành của số cũ hơn bản tính hiện hành, khoản phải thu lạ, tin trùng, tin hỏng, trạng thái lạ sang hàng đợi lỗi), `FinanceInvoiceListenerBindingsTest` (1).

## Tính lại (kế hoạch 2c, việc 10)

Bản thiết kế 8.2 "Sửa sai"; Q-06, Q-08, Q-12, Q-20, Q-21, Q-30, Q-39, Q-51. Lớp `RecalculationService` (gói `service`), `ReceivableController` (gói `controller`).

### Bảng (`V13__receivable_recalc.sql`)

- `receivable.needs_recalc boolean not null default false`: dữ liệu bản tính phụ thuộc đã đổi mà chưa ai tính lại nó. Bật khi: sửa chỉ số kỳ N làm đổi mốc của lần đọc kế tiếp (bản tính phủ kỳ đó, Q-30); một thay đổi làm bản tính **đã phát hành** khác đi (nó không được tự tính lại). Tắt khi bản tính được tính lại (kể cả khi kết quả giống hệt).
- `receivable.last_reason text` (ràng buộc `receivable_last_reason_ck`: null hoặc không rỗng): lý do của lần tính lại gần nhất; đi vào trường `reason` của `ReceivableCalculated` (`ReceivableEvents.publish` đọc nó). Null ở lần tính đầu, khi tự tính lại và khi tính lại bằng tay không kèm lý do.

### API (ADMIN, STAFF)

| Đường | Kết quả |
|---|---|
| `POST /v1/receivables/{id}/recalculate` `{reason}` (tối đa 500 ký tự, cắt khoảng trắng) | 200 bản tính sau khi tính lại `{receivableId, contractId, kind, periodId, unitCode, tenantName, calcNo, issueDate, dueDate, totalVnd, voided, issued, needsRecalc, lastReason, lines[{type, description, quantity, unitPriceVnd, amountVnd, periodFrom, periodTo, meterId, readingFrom, readingTo}]}` (lớp `ReceivableResponse`). Không có: 404 `RECEIVABLE_NOT_FOUND`. Đã phát hành: STAFF 403 `FORBIDDEN`; ADMIN thiếu lý do (trống, chỉ khoảng trắng): 400 `VALIDATION_FAILED`. Chưa phát hành: lý do tùy chọn. Không có `version` trong thân |
| `GET /v1/periods/{id}/receivables` | mảng `ReceivableResponse` các bản tính của kỳ, theo mã phòng (kể cả bản đã hủy). Kỳ không có: 404 `PERIOD_NOT_FOUND` |

`issued` = hóa đơn của đúng lần tính hiện hành đã phát hành (`Receivable.isIssued()`, mục "Trạng thái hóa đơn từ Tài chính"); sau một lần tính lại thì false cho tới khi Tài chính báo lần tính mới.

### Quy tắc tính lại

- **Dùng gì:** lịch đã lưu trong bản tính, ngày phát hành và hạn đóng đã lưu, khoảng ngày tiền thuê; số tiền theo dữ liệu hiện tại (giá thuê, phí, ghi đè, số người, chỉ số, khoản phát sinh, ngày kết thúc hiệu dụng: ngày ra của hợp đồng đã báo trả, kế hoạch 2d việc 2) (Q-08, Q-12, Q-30). Quy tắc bỏ qua của Q-23 chỉ quyết lúc chốt kỳ, như Q-25: bản tính đã có của hợp đồng vừa báo trả vẫn được tính lại (không bị hủy vì Q-23).
  - **Tiền thuê đã tính không bao giờ bị thu hẹp** (việc 2, vòng sửa 2, phán quyết R3, thay R2 của vòng sửa 1): ngày ra không cắt dòng `RENT` đã lưu của bản tính nào, đã phát hành hay chưa, hóa đơn đầu hay bản tính kỳ; dòng chỉ được áp giá lại như mọi lần (R6 của 2c). Quyết toán (việc 5 đến 7) hiện gợi ý hoàn cho các ngày sau ngày ra, người vận hành quyết (Q-24). Ngày kết thúc hiệu dụng chỉ đổi phần **tính từ dữ liệu hiện tại**: phí tháng chia đến ngày ra (hủy báo trả thì trọn trở lại), không nối tháng tiền thuê nào sau ngày ra; điện nước không đổi. Bất biến: phạm vi tiền thuê của một hợp đồng là một khoảng liền từ ngày bắt đầu đến T, và T (`rentCalculatedThrough`) không bao giờ lùi. Ví dụ: P.201 đến 28/02/2027, kỳ 11 chốt (tháng 12 6.000.000, phí tháng 11 300.000), chưa phát hành; báo trả ra 20/11: tháng 12 giữ nguyên, phí tháng 11 200.000, `calcNo` 2, một sự kiện; hủy báo trả: phí 300.000, `calcNo` 3, thêm một sự kiện; T = 31/12 suốt. Ra 10/12: không đổi gì (dòng 01/12–31/12 giữ trọn giá).
  - **Vì sao bỏ R2:** cắt dòng đã lưu làm T lùi; khi bản tính kỳ N (tháng 12) chưa phát hành còn kỳ N+1 (tháng 1) đã phát hành, báo trả ra 20/12 cắt N về 20/12 trong khi T vẫn là 31/01 (lấy lớn nhất trên mọi bản tính); hủy báo trả thì N nối từ T + 1 = 01/02 (không có gì thuộc kỳ của nó), nên 21/12–31/12 không bao giờ được thu và không bản nào bị đánh dấu (test hồi quy `cancelNoticeLeavesNoRentGapWhenLaterReceivableIsIssued`).
  - Hóa đơn đầu (`FIRST`): dòng `DEPOSIT` theo tiền cọc của hợp đồng (0 thì không dòng); mỗi dòng `RENT` đã lưu giữ `period_from`, `period_to`, tính lại số tiền bằng giá tại `period_from`, chia ngày theo tháng tiền thuê chứa `period_from` của lịch đã lưu (`FirstInvoiceCalculator.rentLine`, dùng chung với kích hoạt).
  - Bản tính kỳ (`PERIOD`, phán quyết R5 sau rà soát, R6 sau rà soát toàn nhánh): dòng `RENT` đã lưu giữ đúng khoảng ngày, tính lại giá như hóa đơn đầu (giá tại `period_from`; trọn tháng tiền thuê thì trọn giá, không trọn thì chia theo số ngày của tháng tiền thuê đó, theo lịch đã lưu và ngày bắt đầu hợp đồng). Rồi **nối thêm** các dòng `RENT` mà `PeriodCalculator` trả ra khi chạy với `PeriodInputAssembler.assembleAsOf` (mục "Chốt kỳ"): T **hiện tại** của hợp đồng (`rentCalculatedThrough`), lịch đã lưu, kỳ của chính bản tính; tức các tháng tiền thuê từ T + 1, có kỳ được gán không sau kỳ của bản tính, không vượt ngày kết thúc hiện tại. Điện nước, phí tháng và khoản phát sinh cũng từ lần chạy đó: `fees_through_before`, các kỳ (kỳ của bản tính `PERIOD` đứng trước nó, kỳ của nó]. Bộ tính chạy với `skipExpiredUnhandled = false` (mục "Hóa đơn kỳ", quy tắc 2): Q-25 chỉ quyết lúc chốt kỳ. Thứ tự dòng: tiền thuê đã lưu, tiền thuê nối thêm, điện nước, phí, phát sinh. Không ghi `contract_billing_state`: con trỏ phí ra của bộ tính chỉ phụ thuộc con trỏ vào và tháng của kỳ. `rent_through_before` vẫn được lưu lúc chốt nhưng tính lại không dùng nó nữa (dấu vết "bản tính này bắt đầu từ T nào").
  - **Vì sao R6 (Q-25, chủ dự án duyệt 29/11):** "gia hạn trước khi phát hành thì nháp tự tính lại có tháng 1". Ví dụ (`extensionAddsJanuaryToUnissuedPeriod12Draft`): hợp đồng dáng P.102 kết thúc 31/12, lịch mặc định; kỳ 12 chốt, bản tính kỳ 12 chỉ có phí tháng 12 (T = 31/12 từ kỳ 11); gia hạn đến 30/06/2027: bản tính kỳ 12 chưa phát hành tự tính lại, nối thêm tháng 1 (kỳ được gán 12), `calcNo` 2, một `ReceivableCalculated`. Đã phát hành (`extensionFlagsIssuedPeriod12AndNextCloseBillsJanuary`): không bị đụng, `needs_recalc`, nêu trong `affectedReceivables`; chốt kỳ 01 thu tháng 1 và tháng 2; tính lại kỳ 12 sau đó giống hệt (T đã qua tháng 1), cờ tắt.
  - **Không bao giờ chồng ngày:** dòng nối thêm bắt đầu từ T + 1, T là ngày lớn nhất của mọi dòng `RENT` của hợp đồng (mọi bản tính), đọc sau khi bản tính trước trong cùng lượt đã được ghi và flush; nên `receivable_line_rent_no_overlap` không thể bị chạm qua tính lại. Bản tính không phải mới nhất: bản sau lúc chốt đã thu mọi tháng có kỳ được gán không sau kỳ của nó (trong ngày kết thúc lúc đó), nên T đã qua chúng và thường không nối gì; chỉ những ngày lúc đó còn ngoài thời hạn (gia hạn sau) mới được nối, đúng vào bản tính có kỳ được gán của chúng. Ví dụ `periodRecalcKeepsStoredRentRangeAfterExtension`: kỳ 11 thu 01/12–15/12 (hợp đồng kết thúc 15/12) và đã phát hành; gia hạn: tính lại kỳ 11 sẽ nối 16/12–31/12 (tháng 12 thuộc kỳ 11) nên nó bị đánh dấu và nêu trong `affectedReceivables`; chốt kỳ 12 thu 16/12–31/12 và tháng 1 (T vẫn 15/12); quản trị tính lại kỳ 11: T = 31/01, không nối gì, khoảng 01/12–15/12 giữ nguyên, cờ tắt. Bản tính đã hủy nằm giữa (không dòng nào): như mọi bản khác, nối từ T + 1 các tháng có kỳ được gán không sau kỳ của nó, thường là không gì.
  - Quyết toán (`SETTLEMENT`, kế hoạch 2d việc 7): đường tự tính lại bỏ qua nó; đường bằng tay chỉ ADMIN, bắt buộc lý do, dựng lại từ ba con trỏ đã lưu lúc chốt (mục "Chốt quyết toán"). Thay 409 `RECEIVABLE_KIND_NOT_SUPPORTED` của 2c (mã đó đã bỏ).
- **Khác hay không:** so cả bộ dòng theo thứ tự (loại, diễn giải, số lượng, đơn giá, số tiền, khoảng ngày, đồng hồ, chỉ số) và tổng (`Receivable.sameAs`). Giống hệt: không ghi, `calcNo` giữ, không sự kiện (chỉ tắt `needs_recalc` nếu đang bật; cả với bản đã phát hành khi dữ liệu trở lại như cũ). Khác: bỏ mọi dòng cũ và flush (để dòng tiền thuê mới không vướng `receivable_line_rent_no_overlap` với chính dòng cũ), chèn dòng mới, `calcNo` + 1, `last_reason` = lý do, `needs_recalc` = false, phát một `ReceivableCalculated` (`aggregateVersion` = `calcNo` mới).
- **Rỗng** (Q-30, Q-51): bản tính đã có mà tính lại không còn dòng nào thì `voided = true`, không dòng, tổng 0, vẫn `calcNo` + 1 và phát với `voided: true`, `lines: []`. Lần tính sau có dòng trở lại thì hết hủy. Bản đã hủy vẫn giữ khoảng kỳ của nó: `lastPeriodBilled` (chốt kỳ) và `lastPeriodBilledBefore` (tính lại) đều đếm cả bản đã hủy, nên điện nước và khoản phát sinh của các kỳ nó phủ không bị bản tính sau gom lại (tính lại nó là cách đưa chúng lên).
- **Phủ:** điện nước và khoản phát sinh của kỳ P lên bản tính `PERIOD` có kỳ nhỏ nhất không trước P (`ReceivableRepository.findCovering`); chưa có thì chúng chờ lần chốt kỳ sau.

### Khi nào tự tính lại (Q-30), trong cùng giao dịch với thay đổi

| Thao tác | Bản tính được tính lại | Ghi chú |
|---|---|---|
| Gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí, người ở cùng (`ContractService`) | mọi bản tính chưa phát hành của hợp đồng, theo thứ tự thời gian (hóa đơn đầu, rồi bản tính kỳ theo kỳ; `recalculateUnissued`) | bản đã phát hành mà sẽ khác đi: đánh dấu `needs_recalc`, trả trong `affectedReceivables` |
| Sửa chỉ số kỳ đã chốt (`ReadingService.correctClosed`) | bản tính phủ kỳ đó | bản tính phủ kỳ của lần đọc kế tiếp trên cùng đồng hồ: chỉ đánh dấu `needs_recalc` |
| Thêm (kèm `periodId`), sửa, xóa khoản phát sinh của kỳ đã chốt (`OneOffChargeService`) | bản tính phủ kỳ đó | thêm: hợp đồng phải có bản tính ở đúng kỳ đó |
| Xác nhận bất thường của lần đọc kỳ đã chốt (`ReadingService.confirmAnomaly`) | không | chỉ quy tắc quyền và thứ tự khóa (không đổi số tiền) |
| Sửa lần đọc nhận phòng (`MeterService.replaceMoveIn`) | bản tính phủ kỳ của lần đọc kỳ đầu tiên trên mỗi đồng hồ đổi mốc | mốc của đồng hồ đã ngừng không bị đụng |

Ở ba dòng cuối, bản tính được tính lại mà đã phát hành thì không bị đụng, chỉ được đánh dấu `needs_recalc` nếu sẽ khác đi. Tính lại lỗi thì cả thay đổi hủy: không có `ContractUpserted` hay `ReceivableCalculated` nào trong outbox (`contractEventAndReceivableEventAreBothInOutboxOrNeither`). Thao tác không đổi số tiền (ví dụ gia hạn khi mọi tháng đã tính nằm trong thời hạn cũ, đổi lịch) không phát `ReceivableCalculated`.

### Quyền (Q-39)

- Tính lại bằng tay bản chưa phát hành: ADMIN, STAFF. Bản đã phát hành: chỉ ADMIN, bắt buộc lý do.
- Sửa dữ liệu của kỳ đã chốt (chỉ số, xác nhận bất thường, thêm/sửa/xóa khoản phát sinh, lần đọc nhận phòng): bản tính phủ kỳ đó chưa có hoặc chưa phát hành: ADMIN, STAFF; đã phát hành: chỉ ADMIN (STAFF 403 `FORBIDDEN`, không ghi gì). Kiểm trong `RecalculationService.lockForPeriodData` vì "đã phát hành" phải đọc dưới khóa; vai trò đọc từ `SecurityContextHolder` (`ROLE_ADMIN`).
- Các thao tác hợp đồng giữ quyền cũ (mục "Sửa hợp đồng đang chạy"); chúng không bao giờ đụng bản đã phát hành nên không cần thêm quyền.

### Khóa và thứ tự khóa

Dòng hợp đồng (`for update`) → dòng bản sao phòng (chỉ gia hạn, rút ngắn, vốn đã lấy) → khóa cơ sở (`PropertyLock`) → các dòng bản tính của hợp đồng (`ReceivableRepository.lockOfContract`: `select … for update` theo mã, đọc luôn "đã phát hành" bằng câu lệnh gốc dưới khóa, không dựa vào thực thể đã nạp, vì `invoice_status` do bên nghe sự kiện ghi bằng SQL). Bên nghe hóa đơn của Tài chính chờ khóa dòng bản tính nên không ghi xen vào giữa lúc tính lại; sự kiện hóa đơn của lần tính cũ đến sau thì không làm bản mới thành "đã phát hành" (`issued_calc_no` khác `calc_no`).

- Đường tính lại bằng tay không có `version`: tìm mã hợp đồng bằng một câu chỉ đọc mã (`findContractId`), rồi khóa theo đúng thứ tự trên.
- Sáu thao tác hợp đồng có thể đổi số tiền lấy khóa cơ sở ngay sau khóa hợp đồng (và dòng bản sao phòng), kể cả khi không có gì để tính lại, nên không đan xen với chốt kỳ.
- Sửa dữ liệu kỳ đã chốt: kỳ được khóa chia sẻ trước (như đường kỳ mở), rồi dòng hợp đồng, rồi khóa cơ sở. Không khóa chéo được: không ai khóa ghi dòng kỳ đã chốt.
- Chốt kỳ chỉ lấy khóa cơ sở rồi dòng kỳ, không khóa hợp đồng, nên không có vòng chờ với các đường trên.
- `ReadingService` nhận `RecalculationService` qua `@Lazy` (vòng phụ thuộc: `RecalculationService` → `PeriodInputAssembler` → `ReadingService.baseline`).

### Sự kiện

Một `ReceivableCalculated` cho mỗi bản tính thật sự đổi (lớp và khóa định tuyến như chốt kỳ; `ReceivableEvents` vẫn là nơi duy nhất dựng thân): `calcNo` mới, `voided`, `reason` = `last_reason`, dòng của lần tính mới. Đánh dấu `needs_recalc` không phát gì (Q-30: không phát dây chuyền). Thay đổi hợp đồng vẫn phát đúng một `ContractUpserted` như trước, trước các `ReceivableCalculated` của nó.

### Mã lỗi mới

`RECEIVABLE_NOT_FOUND` (404); `RECEIVABLE_KIND_NOT_SUPPORTED` (409) đã bỏ ở 2d việc 7, quyết toán nay tính lại được; dùng lại `READING_DECREASED` (400, chỉ số đã lưu của một lần đọc kỳ mà bản tính gom nhỏ hơn mốc trước hiện tại; `detail` nêu mã phòng; đường tự tính lại thì cả thao tác hủy), `FORBIDDEN`, `VALIDATION_FAILED`, `PERIOD_CLOSED` (còn khi nhập chỉ số mới vào kỳ đã chốt, và khi thêm khoản phát sinh vào kỳ đã chốt mà hợp đồng không có bản tính ở kỳ đó), `PERIOD_NOT_FOUND`, `CONCURRENT_UPDATE`. `MOVE_IN_READING_LOCKED` (việc 4) đã bỏ.

**Test** (cùng Spring context với `PeriodCloseSampleDataTest`, `PeriodCloseRaceTest`: `IntegrationTestBase` và `PeriodCloseSampleDataTest.FixedClock`, hôm nay 25/11/2026). Dữ liệu: `PeriodTestData.p203History` dựng P.203 qua API (bảng giá mẫu, hợp đồng 01/05/2026–30/04/2027 kích hoạt hôm nay, chỉ số nhận phòng 01/05, kỳ 10 mở, nhập 25/10, chốt; kỳ 11 mở, nhập 25/11, chốt: bản tính kỳ 11 đúng hóa đơn mẫu HD2611P203, 6.799.500), rồi đánh dấu hóa đơn đầu và bản tính kỳ 10 đã phát hành bằng SQL trên ba cột hóa đơn (`markIssued`). `RecalculationApiTest` (12; 2d việc 7 thêm `settlementOfEndedContractIsNotRecalculated` ở vòng sửa 1, và thay test "quyết toán 409" bằng ba test ở mục "Chốt quyết toán"): quyết toán bị đường tự tính lại bỏ qua; tính lại không đổi gì (`calcNo` giữ, không sự kiện); STAFF tính lại bản chưa phát hành (khoản phát sinh chèn thẳng vào kỳ đã chốt: `calcNo` 2, dòng `ONE_OFF`, một sự kiện, `reason` null); STAFF tính lại bản đã phát hành 403; ADMIN kèm lý do (`calcNo` 2, `issued` false, `lastReason` và `reason` của sự kiện đã cắt khoảng trắng); ADMIN thiếu lý do 400; 404 và quyền; đổi lịch hợp đồng rồi tính lại (ngày phát hành, hạn, khoảng ngày như cũ, bốn cột lịch đã lưu giữ nguyên); tính lại thành rỗng (`voided`, sự kiện `voided: true`, `lines: []`, lần sau vẫn rỗng không đổi gì, có dòng trở lại thì hết hủy, `GET` theo kỳ). `AutoRecalculationTest` (19; đợt sửa sau rà soát toàn nhánh thêm 3: ví dụ Q-25 với bản tính kỳ 12 chưa phát hành (gia hạn nối tháng 1) và đã phát hành (đánh dấu, kỳ 01 thu tháng 1 và 2, tính lại kỳ 12 giống hệt); ngừng đồng hồ điện, lắp đồng hồ mới, nhân viên đặt mốc cho nó dưới bản tính kỳ 10 đã phát hành: mốc cũ giữ, không bản tính nào đổi, gửi kèm mốc cũ đúng như lưu thì nhận, khác thì 400 `METER_NOT_IN_UNIT`, bỏ mốc nước mà kỳ 10 đã chốt thì 409 `MOVE_IN_READING_IN_USE`; sửa vòng 1 thêm: hợp đồng kết thúc 15/12, kỳ 11 đã phát hành, gia hạn (từ R6: kỳ 11 bị đánh dấu, nêu trong `affectedReceivables`), chốt kỳ 12, quản trị tính lại kỳ 11: khoảng 01/12–15/12 giữ nguyên, kỳ 12 không bị đụng, cờ tắt; giai đoạn giá tính lại giá trên khoảng đã lưu của kỳ 12 (16/31 và trọn tháng); xác nhận bất thường kỳ đã chốt theo quy tắc phát hành; thêm khoản phát sinh vào kỳ đã chốt (tính lại; STAFF 403 và ADMIN chỉ đánh dấu khi đã phát hành; kỳ của cơ sở khác 400, kỳ không có 404, kỳ hợp đồng không có bản tính 409); cờ tắt khi bản đã phát hành giống hệt trở lại): sửa chỉ số kỳ 11 của P.203 (4.327 → 4.317) tính lại kỳ 11 và đánh dấu kỳ 12 (tính lại kỳ 12 thì cờ tắt); STAFF không sửa được chỉ số dưới bản đã phát hành, ADMIN được (bản đó chỉ bị đánh dấu), kỳ đã chốt không nhận chỉ số mới; sửa lần đọc nhận phòng dưới bản tính kỳ 10 đã phát hành (STAFF 403, ADMIN được, kỳ 10 đánh dấu); giai đoạn giá từ 01/11 (kỳ 11 tính lại 6.500.000, kỳ 10 đã phát hành trong `affectedReceivables`); bản đã phát hành không bị đụng (dòng giữ nguyên mã); sửa, xóa khoản phát sinh của kỳ đã chốt (tính lại hai lần; thêm mới vẫn 409 `NO_OPEN_PERIOD`); thêm người ở cùng (phí theo đầu người 20.000 → 40.000); gia hạn không đổi số tiền (không `ReceivableCalculated`); ép lỗi ở bước tính lại (lần đọc có lượng dùng mà không có mốc): 5xx, phiên bản hợp đồng, người ở cùng, outbox đều như cũ. Sửa test cũ: `ContractChangeApiTest` (giai đoạn giá nêu hóa đơn đầu đã phát hành; giai đoạn giá tính lại hóa đơn đầu chưa phát hành), `MeterApiTest`, `OneOffChargeApiTest`, `PeriodReadingApiTest` (sửa kỳ đã chốt nay được theo quy tắc trên).

## Tóm tắt kỳ (kế hoạch 2c, việc 11)

`GET /v1/periods/{id}/summary` (ADMIN, STAFF; giao dịch chỉ đọc; không có kỳ: 404 `PERIOD_NOT_FOUND`) cấp số cho dòng "Đối chiếu" và các cột của màn Chốt kỳ (Q-05). `PeriodSummaryService` (gói `service`), các tổng cộng bằng SQL trong `PeriodSummaryRepository`, không tải từng bản tính.

```
{ period,                                   // cùng dạng PeriodResponse
  readingProgress: { required, entered, anomaliesUnconfirmed },
  receivables: { count, totalVnd, issued, needsRecalc },
  byType: [ { type, totalVnd } ],
  skipped: [] }
```

- `receivables`: chỉ bản tính loại `PERIOD` của kỳ, chưa hủy. `issued` = `invoice_status = 'ISSUED'` và `issued_calc_no = calc_no` (đã phát hành đúng lần tính hiện hành); `needsRecalc` = số bản đang bật `needs_recalc`.
- `byType`: tổng `amount_vnd` các dòng của những bản tính trên theo loại dòng, chỉ loại có mặt, theo thứ tự cố định `RENT`, `ELECTRICITY`, `WATER`, `FIXED_FEE`, `PER_HEAD_FEE`, `ONE_OFF`, `DEPOSIT_TOPUP`, `ADJUSTMENT`. Tổng các `totalVnd` trong `byType` bằng `receivables.totalVnd`.
- `readingProgress`, kỳ đang mở: `required` = số đồng hồ của các phòng phải đọc hiện tại (`ReadingService.requiredUnits`), `entered` = số đã có chỉ số của hợp đồng đang ở (lần đọc của khách trước khi phòng đổi khách trong kỳ không được đếm; kế hoạch 2d, việc 2), `anomaliesUnconfirmed` = số lần đọc bất thường chưa xác nhận. Kỳ đã chốt: tính từ các lần đọc đã lưu của kỳ (`required` = `entered` vì chốt được chỉ khi đã đủ), không tính lại theo người ở hiện tại. Số lần đọc của một hợp đồng bị hủy sau khi chốt vẫn được đếm.
- `skipped` luôn rỗng: danh sách hợp đồng bị bỏ qua lúc chốt (`EXPIRED_UNHANDLED`, `MOVE_OUT_SETTLEMENT`, `NOTHING_TO_CHARGE`) không lưu ở đâu sau lần chốt, chỉ có trong phản hồi của `POST /v1/periods/{id}/close`. Không thêm bảng để lưu (giới hạn đã biết).
- `GET /v1/periods/{id}/receivables` (mục "Tính lại") vẫn là nguồn của danh sách từng bản tính; tóm tắt không lặp lại nó.

**Test:** `PeriodSummaryApiTest` (3): `summaryOfSamplePeriod11` (kỳ 11/2026 mẫu: 10 bản tính, 67.004.500; thuê 59.600.000, điện 2.870.500, nước 1.564.000, phí cố định 2.850.000, phát sinh 120.000; một bản phát hành, một bản phát hành rồi bị tính lại), `summaryOfOpenPeriodShowsReadingProgress`, `unknownPeriodIs404AndOwnerViewerIs403`. Dữ liệu dựng chung với `PeriodCloseSampleDataTest` qua `SamplePeriod11` (test, gói `controller`).

## Báo trả phòng (kế hoạch 2d, việc 1)

Bản thiết kế 8.5 bước 1; Q-24, Q-25, Q-26, Q-27, Q-28, Q-30, Q-34, Q-39, Q-41. Lớp `MoveOutService` (gói `service`), ba đường mới ở `ContractController`.

### Bảng (`V14__contract_notice.sql`)

- `contract.notice_given_on date`: ngày khách báo, lưu để đối chiếu (Q-24: không ràng buộc số ngày báo trước). `move_out_date` (có từ V5) là ngày ra.
- `contract_notice_ck`: `move_out_date` và `notice_given_on` cùng có hoặc cùng trống. `contract_move_out_ck`: `move_out_date` null hoặc không trước `start_date`.

### API (ADMIN, STAFF; Q-39 cho nhân viên báo trả)

Kết quả như gia hạn: hợp đồng đầy đủ (có `moveOutDate`, `noticeGivenOn`) cộng `affectedReceivables` (lớp `ContractChangeResponse`), 200.

| Đường | Trạng thái | Thân, quy tắc |
|---|---|---|
| `POST /v1/contracts/{id}/notice` | `ACTIVE` (kể cả "đã hết hạn, chưa xử lý", Q-25) | `{moveOutDate*, noticeGivenOn, version*}` → `NOTICE_GIVEN`. `noticeGivenOn` bỏ trống: hôm nay; sau hôm nay: 400 `VALIDATION_FAILED`; trước hôm nay được. `moveOutDate` trước `start_date`: 400 `MOVE_OUT_BEFORE_START`; bằng `start_date` được (Q-28: hủy hợp đồng khi khách chưa vào); ở quá khứ được; sau `end_date` được (Q-26). Không so `moveOutDate` với `noticeGivenOn` (người vận hành có thể ghi muộn một lần khách đã đi) |
| `PUT /v1/contracts/{id}/notice` | `NOTICE_GIVEN`, chưa có bản tính `SETTLEMENT` | cùng thân; đổi ngày ra hoặc ngày báo, cùng quy tắc ngày. `noticeGivenOn` bỏ trống: giữ ngày đã lưu (không về hôm nay). Không đổi gì: 200, không ghi, không sự kiện |
| `POST /v1/contracts/{id}/notice/cancel` | `NOTICE_GIVEN`, chưa có bản tính `SETTLEMENT`, biên bản trả phòng chính chưa khóa | `{version*}` → `ACTIVE` (Q-27), xóa `move_out_date`, `notice_given_on`; xóa dòng nhập tay của quyết toán (R7) và mọi lần đọc `MOVE_OUT` của hợp đồng cùng ảnh đồng hồ của chúng (R10); biên bản trả phòng nháp giữ nguyên |

Thứ tự kiểm: không có hợp đồng 404 `CONTRACT_NOT_FOUND`; phiên bản lệch 409 `CONCURRENT_UPDATE`; báo trả trên hợp đồng không `ACTIVE` (nháp, đã báo trả, đã hủy…) 409 `CONTRACT_NOT_ACTIVE`; sửa, hủy báo trả trên hợp đồng không `NOTICE_GIVEN` 409 `CONTRACT_NOT_NOTICE_GIVEN`; đã có bản tính `SETTLEMENT` (quyết toán đã chốt) 409 `SETTLEMENT_CLOSED` (`ReceivableRepository.existsByContractIdAndKind`); hủy khi biên bản trả phòng chính đã khóa 409 `NOTICE_HAS_LOCKED_HANDOVER` (R10); rồi ngày báo, ngày ra; rồi chồng lịch 409 `OCCUPANCY_OVERLAP`.

### Hủy báo trả và biên bản trả phòng (phán quyết R10, đợt sửa sau rà soát toàn nhánh 2d)

Mặc định của nhóm xây, chủ dự án chưa duyệt (bản thiết kế 8.5, `nghiep-vu/06`). Trước đợt sửa, hủy báo trả để lại biên bản trả phòng và các lần đọc `MOVE_OUT`: lần báo trả sau dùng lại chỉ số cũ, hoặc kẹt hẳn khi chỉ số cũ thấp hơn chỉ số kỳ mới (`READING_ORDER_INVALID`) mà biên bản cũ đã khóa (không sửa được chỉ số) và không lập được biên bản trả phòng chính thứ hai (`HANDOVER_EXISTS`).

- `MoveOutService.cancelNotice`, sau các kiểm ở trên và dưới khóa dòng hợp đồng: đọc trạng thái biên bản trả phòng chính bằng truy vấn giá trị **không khóa** (`HandoverRepository.findMainStatus`); `LOCKED` thì 409 `NOTICE_HAS_LOCKED_HANDOVER` (khách đã trả phòng, biên bản là chứng cứ; ở tiếp thì chốt quyết toán rồi làm hợp đồng mới), không ghi gì.
- `HandoverService.lock` khóa dòng biên bản (`findForUpdate`, lần nạp đầu); với biên bản **chính** trả phòng thì khóa tiếp dòng hợp đồng (`ContractRepository.findForUpdate`, lần nạp đầu) và đòi `NOTICE_GIVEN` (409 `CONTRACT_NOT_NOTICE_GIVEN`) trước khi kiểm chỉ số. Thứ tự biên bản → hợp đồng như đường chỉ số của biên bản. Hai đường gặp nhau ở dòng hợp đồng: hoặc hủy thấy biên bản đã khóa, hoặc khóa thấy hợp đồng không còn đã báo trả (`lockingCheckOutWaitsForContractRowAndSeesCancelledNotice`). Nhận phòng và phụ lục khóa như cũ, không xét trạng thái hợp đồng.
- Hủy được thì, sau khi tính lại bản tính chưa phát hành, `MeterService.removeMoveOutReadings` bỏ mọi lần đọc `MOVE_OUT` của hợp đồng: khóa các tệp ảnh của chúng (`FileService.lockForRemoval`), xóa lần đọc, rồi xóa ảnh (bản ghi và tệp trên kho; kho lỗi thì cả giao dịch hủy). Thứ tự khóa của cả thao tác: hợp đồng → `unit_copy` → khóa cơ sở → bản tính → tệp → lần đọc.
- Biên bản trả phòng **nháp** được giữ (hạng mục, ảnh, chữ ký, ngày lập). Trong lúc hợp đồng `ACTIVE`: sửa hạng mục, ảnh được; chỉ số 409 `CONTRACT_NOT_NOTICE_GIVEN`; khóa 409 `CONTRACT_NOT_NOTICE_GIVEN`. Lần báo trả sau dùng lại nó: sửa ngày lập (`PUT /v1/handovers/{id}`), nhập lại chỉ số (ngày đọc là ngày lập), khóa. Không lập được biên bản trả phòng chính thứ hai (`HANDOVER_EXISTS`).

### Dòng lịch

E = `end_date` (null: không thời hạn), X = `move_out_date`. Báo trả không bao giờ đổi E.

- E có và X sau E: dòng lịch thành `[start, X]` (Q-26), chịu `occupancy_no_overlap`; chồng hợp đồng sau: 409 `OCCUPANCY_OVERLAP`, cả giao dịch hủy, không đổi gì, không sự kiện. Quyết toán thu các ngày thêm theo giá giai đoạn cuối (mục "Quyết toán", việc 5).
- X không sau E, hoặc không thời hạn: dòng lịch giữ nguyên (`[start, E]` hay `[start, infinity)`); chỉ thu ngắn về X lúc chốt quyết toán (8.5 bước 4). Phòng vì vậy chưa nhận hợp đồng mới từ sau X cho tới khi quyết toán chốt.
- Sửa báo trả tính lại từ thời hạn gốc: `[start, max(E, X mới)]` (hay không đổi với hợp đồng không thời hạn). Hủy báo trả: `[start, E]` (hay `[start, infinity)`).
- Hợp đồng "đã hết hạn, chưa xử lý" (E trước hôm nay) báo trả với X sau E: dòng lịch kéo tới X, nên phòng tiếp tục bị giữ tới ngày ra thật. `ActivationService` chỉ chặn `UNIT_HAS_EXPIRED_CONTRACT` với hợp đồng `ACTIVE`, nên hợp đồng đã báo trả không còn chặn kiểu đó.

### Khóa, phiên bản, sự kiện, tính lại

- Thứ tự khóa như gia hạn: dòng hợp đồng (`ContractService.lockForChange`, `findForUpdate`) → dòng `unit_copy` → `PropertyLock` (`ContractService.lockUnitAndProperty`) → tính lại (`RecalculationService.recalculateUnissued` khóa bản tính). Cả ba thao tác lấy đủ các khóa này khi có thay đổi, kể cả khi dòng lịch không đổi.
- `MoveOutService` dùng các hàm công khai của `ContractService` (`lockForChange`, `requireActive`, `lockUnitAndProperty`, `occupancyOf`, `flushOccupancy`, `commit`, `recalculate`; trước đợt sửa sau rà soát toàn nhánh 2d là hàm mức gói, gọi qua proxy CGLIB của Spring chỉ chạy được khi cùng gói và cùng bộ nạp lớp); `moveEndDate` của gia hạn, rút ngắn đi qua cùng `occupancyOf`/`flushOccupancy`, hành vi không đổi.
- Mỗi thao tác có đổi: cột của hợp đồng đổi (trạng thái, ngày) nên flush tự tăng phiên bản đúng 1; một `ContractUpserted` (`status`, `moveOutDate`; `noticeGivenOn` không vào sự kiện). Thân sự kiện không đổi (`moveOutDate` có sẵn từ 2b).
- Tự tính lại bản tính chưa phát hành (Q-30) như các thao tác sửa hợp đồng. Từ việc 2 của kế hoạch 2d, tính lại dùng ngày kết thúc hiệu dụng (ngày ra), nên báo trả hay sửa ngày ra có thể đổi bản tính kỳ chưa phát hành: phí tháng chia đến ngày ra (hủy báo trả thì trọn trở lại), tháng tiền thuê mới chỉ nối thêm khi ngày ra sau T. Tiền thuê đã tính giữ nguyên, kể cả các ngày sau ngày ra; quyết toán hiện gợi ý hoàn (Q-24; phán quyết R3, mục "Tính lại"; ví dụ `noticeAfterCloseRecalculatesUnissuedWithMoveOutAsEnd` ở mục "Chốt kỳ"). Bản đã phát hành mà sẽ khác đi: chỉ đánh dấu `needs_recalc`, nêu trong `affectedReceivables`.
- Hợp đồng `NOTICE_GIVEN`: gia hạn, rút ngắn, giai đoạn giá, lịch, ghi đè phí giữ 409 `CONTRACT_NOT_ACTIVE` (muốn sửa thì hủy báo trả trước); người ở cùng, tạm trú vẫn được (mục "Sửa hợp đồng đang chạy").

Mã lỗi mới: `CONTRACT_NOT_NOTICE_GIVEN` (409), `SETTLEMENT_CLOSED` (409), `MOVE_OUT_BEFORE_START` (400), `NOTICE_HAS_LOCKED_HANDOVER` (409, đợt sửa sau rà soát toàn nhánh 2d, R10); dùng lại `CONTRACT_NOT_FOUND`, `CONCURRENT_UPDATE`, `CONTRACT_NOT_ACTIVE`, `OCCUPANCY_OVERLAP`, `VALIDATION_FAILED` (thiếu `moveOutDate`, `version`; ngày báo sau hôm nay).

**Test:** `MoveOutNoticeApiTest` (17, `ActivationApiTest.FixedClock`, hôm nay 04/12/2026): báo trả (trạng thái, hai ngày, E giữ, phiên bản 2, một sự kiện mang `status`, `moveOutDate`); ngày báo mặc định hôm nay, ở tương lai 400; ngày ra trước ngày bắt đầu 400, bằng ngày bắt đầu được (Q-28); ngày ra sau E kéo dòng lịch (cả hợp đồng đã hết hạn chưa xử lý); kéo vào hợp đồng sau 409, không đổi gì; ngày ra trong hạn và hợp đồng không thời hạn giữ dòng lịch; sửa (kéo ra, về trong hạn, chỉ đổi ngày báo, bỏ trống ngày báo giữ ngày cũ, quy tắc ngày, bốn sự kiện 3…6); sửa kéo vào hợp đồng sau 409; sửa không đổi gì; hủy (về `ACTIVE`, xóa hai ngày, dòng lịch về `[start, E]`, sự kiện; sửa và hủy lại 409 `CONTRACT_NOT_NOTICE_GIVEN`; gia hạn lại được); hủy trên hợp đồng không thời hạn; bản tính `SETTLEMENT` chèn bằng SQL chặn sửa và hủy (409 `SETTLEMENT_CLOSED`); nháp và báo trả lần hai 409; năm thao tác sửa hợp đồng 409 `CONTRACT_NOT_ACTIVE` trên hợp đồng đã báo trả, người ở cùng và tạm trú được; phiên bản cũ; quyền (`TENANT`, `OWNER_VIEWER` 403), thiếu trường 400, không có hợp đồng 404.

## Biên bản bàn giao (kế hoạch 2d, việc 3)

Bản thiết kế 7.2, 8.1 bước 4, 8.5 bước 2; Q-13, Q-48, Q-39, Q-41. Lớp `HandoverService`, `HandoverController`, thực thể `Handover`, `HandoverItem` (cùng enum `HandoverKind`, `HandoverStatus`), `HandoverRepository`; dto `Handover…Request`, `HandoverResponse`, `HandoverCompareResponse`. Ảnh theo khu vực, chữ ký và chỉ số đồng hồ (việc 4, `V16__handover_files_readings.sql`) dùng lại `FileService` và `MeterService`; dto `HandoverPhotoRequest`, `HandoverReadingsRequest`, `HandoverReadingResponse`.

Biên bản **không đổi dòng hợp đồng, không phát sự kiện, không khóa cơ sở** (lập lệch với trạng thái hợp đồng đổi cùng lúc là vô hại). Không chặn kích hoạt hay chốt kỳ khi chưa có biên bản nhận phòng (Q-13).

### Bảng (`V15__handover.sql`)

- `handover`: `contract_id`, `kind` (`CHECK_IN` | `CHECK_OUT`), `parent_id` (phụ lục của biên bản chính nào; null là biên bản chính), `status` (`DRAFT` | `LOCKED`), `performed_on`, `notes`, `signature_file_id` (khóa ngoại `stored_file`; `FileService.complete` ghi khi chữ ký báo xong), `locked_at`, `locked_by`, `lock_note`, `items_revision`, `readings_revision` (việc 4), `version`, bốn cột kiểm toán. `handover_main_uq`: duy nhất `(contract_id, kind)` trong các dòng `parent_id is null`. `handover_lock_ck`: `LOCKED` thì có `locked_at` và có chữ ký hoặc `lock_note` không trống. `handover_kind_ck`, `handover_status_ck`.
- `handover_item`: `handover_id` (xóa theo biên bản), `position`, `area` (khu vực, có thể trống), `name`, `quantity`, `condition`, `note`, kiểm toán. `handover_item_quantity_ck` (số lượng không âm), `handover_item_name_ck`.
- `items_revision` tăng mỗi lần thay danh sách hạng mục: danh sách là phía `mappedBy` của thực thể nên đổi riêng nó không làm `@Version` nhảy; cột này đổi theo để mọi lần sửa đều tăng phiên bản đúng một lần.

### API (ADMIN, STAFF)

| Đường | Ghi chú |
|---|---|
| `POST /v1/contracts/{id}/handovers` `{kind*, performedOn, notes}` | 201. Lập biên bản chính, `DRAFT`. `performedOn` bỏ trống là hôm nay, sau hôm nay 400 `VALIDATION_FAILED`. `notes` (tối đa 2000 ký tự, kế hoạch 2e việc 3) lưu làm ghi chú lúc lập; bắt buộc với biên bản bổ sung (mục "Biên bản nhận phòng bổ sung"). Nhận phòng (`CHECK_IN`): hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN`. Trả phòng (`CHECK_OUT`): chỉ `NOTICE_GIVEN` (đang `ACTIVE`: 409 `CONTRACT_NOT_NOTICE_GIVEN`). Hợp đồng `DRAFT`, `CANCELLED`, `DEPOSIT_PENDING`, `ENDED`: 409 `CONTRACT_NOT_ACTIVE`. Đã có biên bản chính cùng loại: 409 `HANDOVER_EXISTS` (kiểm trước, và dịch `handover_main_uq` cho trường hợp đua). Từ kế hoạch 2e việc 4 (vòng sửa 1) hợp đồng được nạp bằng `findForUpdate`, để lập chạy lần lượt với hủy hợp đồng nhập |
| `PUT /v1/handovers/{id}` `{performedOn*, notes, items[{area, name*, quantity*, condition, note}]*, version*}` | 200. Chỉ `DRAFT` (cả phụ lục nháp). Thay cả danh sách hạng mục, giữ thứ tự gửi lên. Không có gì đổi: 200, không ghi, phiên bản giữ nguyên |
| `POST /v1/handovers/{id}/lock` `{lockNote, version*}` | 200. Khóa khi đã có chữ ký (không cần ghi chú) hoặc có `lockNote` không trống (ví dụ "khách không ký"); không có cả hai: 400 `HANDOVER_LOCK_NOTE_REQUIRED`. Biên bản **chính** trả phòng còn đòi hợp đồng `NOTICE_GIVEN` (409 `CONTRACT_NOT_NOTICE_GIVEN`; khóa dòng biên bản rồi dòng hợp đồng; R10, mục "Hủy báo trả và biên bản trả phòng") và lần đọc trả phòng cho mọi đồng hồ đang dùng của phòng: thiếu 409 `HANDOVER_INCOMPLETE` (chi tiết nêu loại và nhãn đồng hồ thiếu); phòng không có đồng hồ thì không đòi; nhận phòng và phụ lục không đòi chỉ số. Mọi biên bản: khóa dòng biên bản rồi dòng hợp đồng; hợp đồng `CANCELLED` (hủy hợp đồng nhập) thì 409 `CONTRACT_NOT_ACTIVE` (kế hoạch 2e việc 4). Ghi `locked_at` (đồng hồ nghiệp vụ), `locked_by` |
| `PUT /v1/handovers/{id}/readings` `{readings[{meterId*, value*, replaced, oldFinalValue, newStartValue}]*, version*}` | 200 biên bản (kèm `readings`). Thay cả bộ chỉ số của biên bản nháp, ngày đọc là `performed_on` (đổi ngày lập thì gửi lại bộ chỉ số để ngày đọc theo). Thứ tự kiểm: 404, phiên bản (409), còn nháp (409 `HANDOVER_LOCKED`), biên bản chính (phụ lục: 400 `VALIDATION_FAILED`). **Nhận phòng**: đúng đường và quy tắc của `PUT /v1/contracts/{id}/move-in-readings` (hợp đồng `ACTIVE` hoặc `NOTICE_GIVEN` theo phán quyết R4, ngày đọc trong cửa sổ, `METER_NOT_IN_UNIT`, cổng "đã phát hành", tính lại), không có thay đồng hồ (có thì 400). **Trả phòng**: lần đọc `MOVE_OUT`, mỗi đồng hồ một lần, chỉ đồng hồ đang dùng của phòng (400 `METER_NOT_IN_UNIT`); chỉ số không nhỏ hơn lần đọc gần nhất của hợp đồng trên đồng hồ đó (lần đọc kỳ mới nhất, không có thì lần đọc nhận phòng), trừ khi `replaced` (khi đó quy tắc của lần đọc kỳ: chỉ số cuối đồng hồ cũ không nhỏ hơn mốc, chỉ số mới không nhỏ hơn chỉ số đầu): 400 `READING_DECREASED`; đồng hồ đang dùng không có trong yêu cầu thì bỏ lần đọc. Có ghi thì phiên bản biên bản tăng đúng một (`readings_revision`); gửi lại đúng như đang lưu: 200, không ghi. Dòng biên bản được khóa (`for update`) ngay đầu giao dịch, rồi mới đến khóa hợp đồng của đường nhận phòng; hai lần gửi cùng lúc chạy lần lượt, lần sau thấy phiên bản đã đổi: 409 `CONCURRENT_UPDATE`; vi phạm `meter_reading_move_out_uq` cũng dịch thành 409 `CONCURRENT_UPDATE` (chỗ dựa cuối) |
| `POST /v1/handovers/{id}/photos` `{area*, contentType*, sizeBytes*}` | 201 vé tải lên như tệp khác. `area` 1 đến 100 ký tự (400 `VALIDATION_FAILED`), lưu ở `label` đã cắt khoảng trắng. Loại `handover-photo`: JPEG, PNG, HEIC, 10 MB; tối đa 60 ảnh mỗi biên bản, đếm ảnh đã gắn cộng ảnh chờ còn hạn tải lên (409 `FILE_LIMIT_REACHED`). Biên bản đã khóa: 409 `HANDOVER_LOCKED`; không có: 404 `HANDOVER_NOT_FOUND`. Thời điểm chụp là `attached_at` do máy chủ ghi lúc báo xong (Q-48) |
| `POST /v1/handovers/{id}/signature` `{contentType*, sizeBytes*}` | 201 vé tải lên. Loại `handover-signature`: PNG, 1 MB. Một chữ ký mỗi biên bản: báo xong thì `signature_file_id` trỏ sang tệp mới và tệp cũ bị xóa (bản ghi và trên kho). Biên bản đã khóa: 409 `HANDOVER_LOCKED` |
| `POST /v1/handovers/{id}/appendices` `{performedOn}` | 201. Chỉ trên biên bản **chính đã khóa**: chưa khóa 409 `HANDOVER_NOT_LOCKED`; trên một phụ lục 400 `VALIDATION_FAILED`. Tạo biên bản `DRAFT` có `parent_id`, cùng loại, **không chép hạng mục**; sửa và khóa như biên bản nháp. Làm được ở mọi trạng thái hợp đồng, lập bao nhiêu phụ lục cũng được |
| `GET /v1/handovers/{id}` | Một biên bản kèm `items`, `signatureFileId`, `photos` (gom theo khu vực: `[{area, photos:[{fileId, attachedAt, sizeBytes, contentType}]}]`, khu vực theo thứ tự xuất hiện, ảnh theo thứ tự tải lên; tải xuống qua `/v1/files/{fileId}/download-url`), `readings` (`[{id, meterId, type, label, value, readingDate, replaced, oldFinalValue, newStartValue, photoFileId}]`: lần đọc nhận phòng của biên bản nhận phòng, lần đọc trả phòng của biên bản trả phòng, theo hợp đồng; `id` để xin ảnh đồng hồ) và `appendices` (mỗi phụ lục có `items`, `photos`, `signatureFileId`, không có `readings`) |
| `GET /v1/contracts/{id}/handovers` | Các biên bản chính của hợp đồng (nhận phòng trước), mỗi biên bản kèm phụ lục. Hợp đồng không có: 404 `CONTRACT_NOT_FOUND`. Mọi trạng thái hợp đồng |
| `GET /v1/contracts/{id}/handovers/compare` | So biên bản **chính** nhận phòng với trả phòng (phụ lục không tính; chúng liệt kê riêng dưới từng biên bản ở GET) |

Thứ tự kiểm khi sửa và khóa: 404 `HANDOVER_NOT_FOUND`; `version` lệch 409 `CONCURRENT_UPDATE` (so rõ ràng, Q-41; `@Version` bắt phần đua còn lại); đã khóa 409 `HANDOVER_LOCKED`; rồi giá trị (ngày lập, ghi chú khóa). Sửa biên bản đã có, khóa biên bản nhận phòng và phụ lục không xét trạng thái hợp đồng (biên bản nháp không bị bỏ dở khi hợp đồng kết thúc); khóa biên bản chính trả phòng đòi `NOTICE_GIVEN` (R10).

Giới hạn độ dài (400 `VALIDATION_FAILED`, kiểm ở thân yêu cầu): ghi chú biên bản (`notes`) 2.000 ký tự; ghi chú khóa (`lockNote`) 500; mỗi hạng mục: khu vực (`area`) 100, tên (`name`) 1 đến 200, tình trạng (`condition`) 500, ghi chú (`note`) 500; tối đa 200 hạng mục; khu vực của ảnh 1 đến 100. Cột trong database là `text`, không có ràng buộc độ dài.

### Hạng mục

- Mỗi hạng mục: `area` (khu vực, trống thì `null`), `name` 1 đến 200 ký tự, `quantity` không âm, `condition`, `note`; tối đa 200 hạng mục. Giá trị được cắt khoảng trắng.
- Nhận phòng chép từ `unit_items_copy` của phòng (`UnitItemsCopyRepository.find`: tên, số lượng, tình trạng; khu vực trống). Phòng chưa có bản sao đồ đạc: danh sách rỗng, người vận hành tự thêm.
- Trả phòng chép (khu vực, tên, số lượng, tình trạng) từ biên bản nhận phòng chính **đã khóa** của hợp đồng nếu có; không có, hoặc còn nháp, thì từ bản sao đồ đạc của phòng. Ghi chú hạng mục không chép. Biên bản giữ bản chụp riêng: đổi đồ đạc của phòng sau đó không đổi biên bản đã lập.

### So sánh

Phản hồi `{contractId, checkInId, checkOutId, items[{area, name, checkIn{quantity, condition}, checkOut{quantity, condition}, presence, changed}]}`. Ghép theo (khu vực, tên) đã cắt khoảng trắng và không phân biệt hoa thường; trùng khóa thì ghép theo thứ tự xuất hiện. `presence`: `BOTH`, `CHECK_IN_ONLY`, `CHECK_OUT_ONLY`; bên không có là `null`. `changed` đúng khi có cả hai bên và số lượng khác hoặc tình trạng khác (cắt khoảng trắng, không phân biệt hoa thường, trống bằng trống). Thứ tự: hạng mục của biên bản nhận phòng trước (theo vị trí), rồi hạng mục chỉ có ở biên bản trả phòng. Không có biên bản chính nào: 404 `HANDOVER_NOT_FOUND`; chỉ có nhận phòng (hoặc chỉ trả phòng): trả so sánh một phía (`checkOutId` hoặc `checkInId` là `null`, mọi dòng `presence` một phía, `changed` sai).

### Ảnh, chữ ký và xóa tệp (việc 4)

- Chủ thể tệp là `FileOwnerType.HANDOVER` (phụ lục cũng nhận ảnh, chữ ký). `FileService.requireOwner`: biên bản không có 404 `HANDOVER_NOT_FOUND`, đã khóa 409 `HANDOVER_LOCKED`.
- **Thứ tự khóa của tệp thuộc biên bản (vòng sửa 1):** luôn khóa dòng **biên bản trước, dòng tệp sau**, ở cả `FileService.complete` và `delete` (`lockHandoverOf`: đọc chủ thể của tệp bằng truy vấn giá trị `StoredFileRepository.findOwnerRef`, khóa biên bản bằng `HandoverRepository.findForUpdate`, rồi mới nạp tệp bằng truy vấn có khóa); xóa chữ ký cũ ở `linkSignature` đi sau khi đã giữ biên bản. Nhờ vậy "báo xong chữ ký mới" và "xóa chữ ký cũ" chạy cùng lúc không chết khóa (`signatureReplaceRacingWithDeleteOfPreviousNeverDeadlocks`). Tệp của lần đọc đồng hồ vẫn là tệp rồi lần đọc.
- **Báo xong** (`FileService.complete`): giữ dòng biên bản như trên. Biên bản đã khóa lúc báo xong (khách ký sau khi người khác khóa): xóa tệp vừa tải trên kho rồi 409 `HANDOVER_LOCKED`, giao dịch hủy, bản ghi ở lại `PENDING` cho `PendingFileCleanup` (không có tệp mồ côi trên kho). Chữ ký: đặt `signature_file_id` (phiên bản biên bản tăng, nên giao diện đọc lại biên bản trước khi khóa), rồi xóa chữ ký cũ.
- **Xóa** (`DELETE /v1/files/{id}`, `FileService.delete`): ảnh và chữ ký của biên bản nháp, ADMIN và STAFF đều xóa được; xóa chữ ký thì `signature_file_id` về null. Biên bản đã khóa: không ai xóa được, kể cả ADMIN (409 `HANDOVER_LOCKED`); bổ sung bằng phụ lục.
- Ảnh đồng hồ của lần đọc nhận hay trả phòng xin qua `POST /v1/meter-readings/{id}/photo` như mọi lần đọc.

### Biên bản nhận phòng bổ sung (kế hoạch 2e, việc 3; Q-33)

`V21__handover_supplementary.sql`: cột `handover.supplementary boolean not null default false`; ràng buộc có tên `handover_supplementary_ck` (chỉ biên bản chính loại nhận phòng) và `handover_supplementary_note_ck` (ghi chú không trống). `HandoverResponse` có thêm `supplementary` (sau `kind`).

- `POST /v1/contracts/{id}/handovers` loại `CHECK_IN` trên hợp đồng `imported` tạo biên bản `supplementary = true` (`Handover.supplementaryCheckIn`): `performedOn` là ngày lập thật (không sau hôm nay, như mọi biên bản), `notes` bắt buộc (trống hay chỉ khoảng trắng: 400 `SUPPLEMENTARY_NOTE_REQUIRED`, kiểm trước `HANDOVER_EXISTS`). Sửa biên bản bổ sung (`PUT /v1/handovers/{id}`) mà bỏ ghi chú: cũng 400 `SUPPLEMENTARY_NOTE_REQUIRED`.
- Không nhận chỉ số: `PUT /v1/handovers/{id}/readings` trả 409 `HANDOVER_SUPPLEMENTARY_NO_READINGS` (sau 404, phiên bản, nháp, phụ lục); chỉ số mở đầu là mốc tính tiền, sửa ở màn Nhập hợp đồng, chỉ quản trị (`PUT /v1/contracts/{id}/move-in-readings`; `detail` nói đúng đường này, rà soát việc 3, m4). Phản hồi của biên bản bổ sung có `readings: []` (lần đọc nhận phòng của hợp đồng nhập là chỉ số mở đầu, không thuộc biên bản).
- Hạng mục (chép từ bản sao đồ đạc), ảnh, chữ ký, khóa, phụ lục (`supplementary = false`), so sánh khi trả phòng như biên bản thường. Hợp đồng thường: nhận phòng không đổi (`supplementary = false`, ghi chú tùy chọn).

Test (`HandoverApiTest`, 24; việc 3 thêm 3): bổ sung được đánh dấu và cần ghi chú (kể cả khi sửa), ngày lập tương lai 400, khóa và phụ lục được; từ chối chỉ số, chỉ số mở đầu giữ nguyên; hợp đồng thường không phải bổ sung.

Mã lỗi mới: `HANDOVER_NOT_FOUND` (404), `HANDOVER_EXISTS` (409), `HANDOVER_LOCKED` (409), `HANDOVER_NOT_LOCKED` (409), `HANDOVER_LOCK_NOTE_REQUIRED` (400), `HANDOVER_INCOMPLETE` (409, việc 4), `SUPPLEMENTARY_NOTE_REQUIRED` (400, kế hoạch 2e việc 3), `HANDOVER_SUPPLEMENTARY_NO_READINGS` (409, kế hoạch 2e việc 3); dùng lại `READING_DECREASED`, `METER_NOT_IN_UNIT`, `FILE_LIMIT_REACHED`, `FILE_TYPE_NOT_ALLOWED`, `FILE_TOO_LARGE`, `CONTRACT_NOT_FOUND`, `CONTRACT_NOT_ACTIVE`, `CONTRACT_NOT_NOTICE_GIVEN`, `CONCURRENT_UPDATE`, `VALIDATION_FAILED`.

**Test:** `HandoverApiTest` (21, `ActivationApiTest.FixedClock`, hôm nay 04/12/2026): hạng mục chép từ bản sao đồ đạc (tên có dấu nguyên vẹn, không phát sự kiện); ngày lập mặc định, phòng không có đồ đạc, ngày lập ở tương lai 400; biên bản chính thứ hai 409; trả phòng đòi `NOTICE_GIVEN`, nhận phòng được cả khi đã báo trả; trả phòng chép từ nhận phòng đã khóa, và từ bản sao phòng khi nhận phòng còn nháp; hợp đồng nháp, hủy, chờ hoàn cọc, đã kết thúc 409; hợp đồng không có 404; sửa thay hạng mục (phiên bản tăng đúng một, không đổi gì không ghi, danh sách rỗng); kiểm giá trị (tên trống, số lượng âm, hơn 200 hạng mục, ngày lập); phiên bản cũ 409; không có biên bản 404; khóa cần ghi chú (và `handover_lock_ck` chặn ghi thẳng); biên bản đã khóa không sửa, không khóa lại; phụ lục chỉ trên biên bản chính đã khóa, sửa và khóa phụ lục, GET kèm phụ lục; phụ lục và đọc trên hợp đồng đã kết thúc; so sánh (đổi, thiếu một bên, không phân biệt hoa thường); so sánh một phía và 404; quyền (`TENANT`, `OWNER_VIEWER` 403).

**Test việc 4** (cùng `FixedClock`; dọn `meter_reading` trước `handover` ở `PeriodTestData.cleanUp`): `HandoverFilesApiTest` (11; MinIO thật; gồm cuộc đua báo xong chữ ký mới với xóa chữ ký cũ, test hồi quy không tái hiện chắc chắn): ảnh theo khu vực "Phòng tắm" nguyên dấu, gom nhóm, `attachedAt`, tải xuống; kiểm thân xin ảnh (khu vực thiếu, trống, quá 100 ký tự, kiểu, kích thước, biên bản không có); giới hạn 60 ảnh; chữ ký thay chữ ký cũ (bản ghi và tệp trên kho); khóa bằng chữ ký không cần ghi chú; xóa khi nháp; biên bản đã khóa không ai xóa được kể cả ADMIN; xin tải lên biên bản khóa 409; báo xong sau khi khóa 409 và tệp trên kho bị xóa; phụ lục nhận ảnh. `HandoverReadingsApiTest` (16 ở việc 4, 17 sau khi việc 7 thêm `moveInAndMoveOutWritesDoNotSkew`; gồm nhận phòng khi hợp đồng đã báo trả, gửi đúp bộ chỉ số trả phòng, và vòng sửa 2: mốc nhận phòng vượt chỉ số trả phòng 400 `READING_DECREASED` trên cả hai đường, bỏ mốc khi đã có chỉ số trả phòng 409 `MOVE_IN_READING_IN_USE`, so với chỉ số cuối đồng hồ cũ khi thay đồng hồ, lần đọc kỳ vẫn giữ quy tắc cũ): P.304 16/11 điện 2.740, nước 198 thành lần đọc nhận phòng (hợp đồng không đổi phiên bản, `handover_id` ghi, gửi lại không ghi, bỏ nước); nhận phòng theo quy tắc của hợp đồng (đồng hồ phòng khác, trùng, có thay đồng hồ, phiên bản lệch); P.201 30/11 điện 5.475, nước 416 thành lần đọc `MOVE_OUT` (`usage` trống, ngày đọc là ngày lập, idempotent, sửa ghi đè); thấp hơn lần đọc kỳ gần nhất 400 `READING_DECREASED`, thay đồng hồ; mốc là lần đọc nhận phòng khi chưa có kỳ; khóa trả phòng thiếu đồng hồ 409 `HANDOVER_INCOMPLETE` (nêu đúng đồng hồ thiếu), phòng không có đồng hồ không đòi; khóa nhận phòng không đòi chỉ số; chỉ số trên biên bản khóa 409, trên phụ lục 400.

## Quyết toán (kế hoạch 2d, việc 5)

Bộ tính quyết toán trả phòng của **một** hợp đồng: Q-16, Q-24, Q-26, Q-28, Q-29. Lớp Java thuần (gói `service`), không Spring, không database; bên gom đầu vào và việc chốt (việc 6, 7) đọc dữ liệu, chọn sẵn đơn giá, rồi lưu kết quả và hai con trỏ. Dùng lại các phần của `PeriodCalculator` (mở ở mức gói, không đổi hành vi: `rentLine`, `utility(usage, label, lines)`, `fees(startDate, endDate, feesChargedThrough, lastMonth, lastMonthPriceDate, heads, monthlyFees, lines)`, `amountLine`), nên chia ngày, làm tròn (Q-11) và diễn giải giống hệt hóa đơn kỳ.

```java
SettlementResult SettlementCalculator.calculate(SettlementInput in)

record SettlementInput(LocalDate settlementDate /* ngày chốt: phát hành và hạn đóng, bên gọi dùng */,
        PaymentSchedule schedule, LocalDate startDate, LocalDate endDate /* null: không thời hạn */,
        LocalDate moveOutDate /* X */, LocalDate rentCalculatedThrough /* T; null: chưa tính */,
        YearMonth feesChargedThrough /* null: chưa tính */, ToLongFunction<LocalDate> rentAt, int heads,
        List<PeriodInput.MeterUsage> utilities /* mọi kỳ chưa lên hóa đơn, rồi đoạn cuối (periodMonth null) */,
        List<PeriodInput.FeeCharge> monthlyFees, List<PeriodInput.OneOff> oneOffs /* chưa lên hóa đơn */,
        List<ManualLine> manualLines /* theo thứ tự nhập */,
        List<PaidRent> paidRent /* dòng RENT đã lưu có ngày cuối sau X; việc 6, phán quyết R5 */)
record ManualLine(String type /* DAMAGE, REFUND, PENALTY, ADJUSTMENT */, String description, long amountVnd)
record PaidRent(LocalDate from, LocalDate to, long monthlyRentVnd /* unit_price_vnd của dòng */)
record SettlementResult(List<ReceivableLine.Value> lines, long totalVnd, LocalDate rentCalculatedThrough,
        YearMonth feesChargedThrough, RefundHint refundHint /* null: không có ngày đã thu mà chưa ở */)
record RefundHint(LocalDate paidThrough /* T */, int unusedDays, long suggestedRefundVnd /* dương */)
```

### Quy tắc (một quy tắc cho trả trước lẫn trả sau, Q-29)

1. **Tiền thuê:** từ T + 1 (chưa có T: `startDate`) đến X, mỗi tháng tiền thuê (`RentCalendar`) một dòng `RENT`, giá `rentAt(ngày đầu dòng)`, chia theo số ngày của tháng tiền thuê khi không trọn. Không dừng ở ngày kết thúc: X sau `endDate` vẫn tính đến X (Q-26). Không xét kỳ được gán (khác hóa đơn kỳ): quyết toán thu hết đến X. T ≥ X: không dòng nào.
2. **Gợi ý hoàn (Q-24, phán quyết R3, R5):** T > X thì `unusedDays` = số ngày X + 1…T. `suggestedRefundVnd` tính theo **từng dòng tiền thuê đã lưu** (`paidRent`) có ngày cuối sau X: lấy giá ghi trên dòng, đếm số ngày của dòng sau X, rồi `prorate(giá trên dòng, số ngày đó, số ngày của tháng tiền thuê)`, làm tròn một lần mỗi dòng. Không dùng `rentAt` ở đầu tháng. Một tháng có hai dòng giá khác nhau thì mỗi dòng theo giá của nó (gia hạn sau khi hết hạn giữa tháng). Các dòng phải phủ đúng X + 1…T; thiếu hay thừa thì ném `IllegalStateException`. **Không** tạo dòng nào; T không lùi.
3. **Điện nước (Q-16):** mỗi `MeterUsage` một nhóm dòng, bậc thang tính riêng với ngưỡng đầy đủ; lượng dùng 0 thì không dòng. Nhãn của kỳ `"Điện kỳ 11/2026 …"`; đoạn cuối (`periodMonth` null) `"Điện đến ngày trả 30/11/2026 …"`. Bên gom đầu vào phải đưa mỗi lần đọc chưa lên hóa đơn đúng một lần: đoạn cuối bắt đầu từ lần đọc gần nhất (kể cả lần đọc kỳ đã đưa vào như một nhóm riêng), không phủ lại lượng dùng của kỳ. **Bộ tính kiểm (phán quyết R5):** với mỗi đồng hồ, các đoạn đi theo thứ tự đưa vào, tức thứ tự kỳ. Đoạn sau phải có `readingFrom` bằng `readingTo` của đoạn trước, và kỳ phải tăng dần. Mỗi đồng hồ có tối đa một đoạn cuối, và đoạn đó đứng sau cùng. Sai thì ném `IllegalStateException`. Ruling R5 nói "sắp theo `readingFrom`"; mã giữ thứ tự kỳ vì sau khi thay đồng hồ chỉ số mới nhỏ hơn chỉ số cũ, sắp theo chỉ số sẽ báo sai. Không thay đồng hồ thì hai cách cho cùng kết quả.
4. **Phí tháng:** từ sau con trỏ phí (chưa có: tháng chứa `startDate`) đến tháng chứa X, số ngày là giao của tháng với [`startDate`, X]. Đơn giá tại X cho tháng chứa X, tại ngày cuối tháng cho tháng thu bù.
5. **Phát sinh** chưa lên hóa đơn, rồi **dòng nhập tay** theo thứ tự nhập: số lượng 1, đơn giá = số tiền, không khoảng ngày. Dấu: `DAMAGE`, `PENALTY` dương; `REFUND` âm; `ADJUSTMENT` khác 0; mô tả không trống. Sai thì `ManualLine` ném `IllegalArgumentException` ngay khi dựng (việc 6 kiểm trước để trả 400).
6. **Tổng và con trỏ:** `totalVnd` = tổng các dòng, **được âm** (Tài chính hoàn thêm cùng cọc). Không dòng nào thì kết quả rỗng, tổng 0; quyết toán vẫn được tạo khi chốt (Q-36). T mới = `periodTo` lớn nhất của dòng `RENT` (không có thì giữ T cũ); con trỏ phí mới = tháng chứa X, không lùi nếu con trỏ vào đã sau đó.

Tham số thiếu (`settlementDate`, lịch, ngày bắt đầu, ngày ra, `rentAt`), ngày kết thúc hay ngày ra trước ngày bắt đầu, T trước ngày bắt đầu − 1 (phán quyết R5; T = ngày bắt đầu − 1 nghĩa là chưa tính ngày nào), số người âm: ném ngoại lệ.

### Ví dụ (lịch mặc định, bảng giá mẫu, giá thuê 6.000.000 trừ khi nêu)

| Ca | T, phí vào; X | Dòng | Tổng | Gợi ý hoàn | T, phí ra |
|---|---|---|---|---|---|
| P.201 (du-lieu-mau mục 7) | 30/11, 10/2026; 30/11 | điện kỳ 11 230 kWh 200.000 + 250.000 + 90.000; nước kỳ 11 12 m³ 204.000; điện đến ngày trả 35 kWh 70.000; nước 2 m³ 34.000; phí T11 300.000; `DAMAGE` rèm 350.000 | 1.498.000 | không | 30/11, 11/2026 |
| Trả sau ra giữa tháng (Q-29) | 30/11, 11/2026; 10/12 | 01/12–10/12 (10/31) 1.935.484; phí T12 (10/31) 96.774 | 2.032.258 | không | 10/12, 12/2026 |
| Ra sớm (Q-24) | 31/12, 11/2026; 10/12 | phí T12 (10/31) 96.774 | 96.774 | 31/12, 21 ngày, 4.064.516 | 31/12, 12/2026 |
| Đã thu qua hai tháng (dòng tháng 12 giá 6.000.000, dòng tháng 1 giá 6.300.000) | 31/01/2027, 11/2026; 20/12 | phí T12 (20/31) 193.548 | 193.548 | 31/01, 42 ngày: 2.129.032 + 6.300.000 = 8.429.032 | 31/01, 12/2026 |
| Hai dòng giá khác nhau trong tháng 5/2027 (01–15/05 6.000.000, 16–31/05 6.300.000) | 31/05/2027, 05/2027; 20/05 | không | 0 | 31/05, 11 ngày, 6.300.000 × 11 ÷ 31 = 2.235.484 | 31/05, 05/2027 |
| Thu bù qua lần đổi giá (6.300.000 từ 01/11) | 30/09, 11/2026; 15/11 | tháng 10 6.000.000; 01/11–15/11 (15/30) 3.150.000 | 9.150.000 | không | 15/11, 11/2026 |
| Ra ngày T + 1 | 30/11, 11/2026; 01/12 | 01/12–01/12 (1/31) 193.548; phí T12 (1/31) 9.677 | 203.225 | không | 01/12, 12/2026 |
| Tháng 2 năm nhuận | 31/01/2028, 01/2028; 29/02/2028 | 01/02–29/02 trọn 6.000.000 (không ghi số ngày); phí T2 300.000 | 6.300.000 | không | 29/02, 02/2028 |
| Như trên, ra 15/02/2028 | 31/01/2028, 01/2028; 15/02 | 01/02–15/02 (15/29) 3.103.448; phí T2 (15/29) 155.172 | 3.258.620 | không | 15/02, 02/2028 |
| Thu bù phí đổi giá (300.000 đến 31/10, 350.000 từ 01/11) | 15/11, 09/2026; 15/11 | phí T10 (giá 31/10) 300.000; T11 (giá tại X, 15/30) 175.000 | 475.000 | không | 15/11, 11/2026 |
| Phí theo đầu người, 3 người, 20.000/người | 10/12, 11/2026; 10/12 | rác T12 3 × 20.000 (10/31) 19.355 | 19.355 | không | 10/12, 12/2026 |
| Ra sau ngày kết thúc 30/11 (Q-26) | 30/11, 11/2026; 05/12 | 01/12–05/12 (5/31) 967.742; phí T12 (5/31) 48.387 | 1.016.129 | không | 05/12, 12/2026 |
| Hủy trước khi vào (Q-28), 7.000.000 từ 10/12 | 31/12, chưa có; 10/12 | phí T12 (1/31) 9.677 | 9.677 | 21 ngày, 4.741.935 | 31/12, 12/2026 |
| Thu bù | 30/09, 09/2026; 15/11 | tháng 10 6.000.000; 01/11–15/11 (15/30) 3.000.000; phí T10 300.000, T11 (15/30) 150.000 | 9.450.000 | không | 15/11, 11/2026 |
| Theo ngày bắt đầu 16 | 15/11, 11/2026; 30/11 | 16/11–30/11 (15/30) 3.000.000 | 3.000.000 | không | 30/11, 11/2026 |
| Như trên, đã thu đến 15/12 (dòng 16/11–15/12) | 15/12, 11/2026; 30/11 | không | 0 | 15 ngày ÷ 30, 3.000.000 | 15/12, 11/2026 |

**Test:** `SettlementCalculatorTest` (30, Java thuần; 15 của việc 5, 9 thêm ở việc 6 theo phán quyết R5, 6 thêm ở kế hoạch 2e việc 3 cho tiền thuê đã trả ngoài hệ thống: chỉ ngày trả ngoài, trộn với dòng đã lưu, giá đổi giữa các tháng và làm tròn mỗi tháng, hở thật vẫn ném lỗi, T = ngày bắt đầu − 1, mốc sau T bị từ chối): các ca trên. Các test gợi ý hoàn cũ giữ số tiền, chỉ đổi đầu vào sang `paidRent`. Thêm: thiếu dòng đã lưu cho (X, T] thì ném `IllegalStateException`; các đoạn điện nước không nối nhau thì ném lỗi (đưa một kỳ hai lần, đoạn cuối phủ lại kỳ, hai đoạn cuối, đoạn cuối đứng trước), còn thay đồng hồ giữa chừng mà vẫn nối thì hợp lệ; T trước ngày bắt đầu − 1 bị từ chối. dấu dòng nhập tay (sai dấu, 0, loại lạ, mô tả trống) và thứ tự (phát sinh rồi dòng nhập tay); tổng âm khi thêm dòng hoàn theo gợi ý (96.774 − 4.064.516 = −3.967.742); đoạn cuối tính bậc riêng (610.000, không phải 645.000); quyết toán rỗng (T = X, phí đã đến tháng X, lượng dùng 0): không dòng, tổng 0; chưa có T thì tính từ ngày bắt đầu; con trỏ phí không lùi; ngày ra trước ngày bắt đầu bị từ chối. `PeriodCalculatorTest` (22) giữ nguyên kết quả sau khi tách các hàm dùng chung.

## Xem trước quyết toán và dòng nhập tay (kế hoạch 2d, việc 6)

Bản thiết kế 8.5 bước 3–4; Q-16, Q-24, Q-29, Q-39, Q-41; phán quyết R5, R6. Lớp `SettlementService`, `SettlementInputAssembler` (gói `service`), `SettlementController`, thực thể `SettlementLine` (enum `SettlementLineType`), `SettlementLineRepository`; dto `SettlementResponse`, `SettlementLineRequest`, `SettlementLineResponse`. Chốt quyết toán: mục sau (việc 7), mục này đã được sửa theo việc 7 ở những chỗ ghi rõ.

### Bảng (`V17__settlement_line.sql`)

`settlement_line`: `contract_id` (khóa ngoại `contract`), `position` (thứ tự nhập; `settlement_line_position_uq` duy nhất theo hợp đồng), `type`, `description`, `amount_vnd`, `reason`, `handover_item_id` (khóa ngoại `handover_item`, `on delete set null`: hạng mục bị thay khi biên bản còn nháp thì dòng chỉ mất liên kết), `version`, bốn cột kiểm toán. Ràng buộc lặp lại quy tắc của dịch vụ:

- `settlement_line_type_ck`: `DAMAGE`, `REFUND`, `PENALTY`, `ADJUSTMENT`.
- `settlement_line_sign_ck`: `DAMAGE`, `PENALTY` > 0; `REFUND` < 0; `ADJUSTMENT` ≠ 0.
- `settlement_line_reason_ck`: lý do không trống, trừ `DAMAGE`.
- `settlement_line_description_ck`: mô tả không trống.

Ba tên đầu có hằng trong `exception.Constraints` (`SETTLEMENT_LINE_TYPE`, `SETTLEMENT_LINE_SIGN`, `SETTLEMENT_LINE_REASON`). Lúc flush, vi phạm một trong ba ràng buộc này cũng trả 400 `SETTLEMENT_LINE_INVALID`.

### API (ADMIN, STAFF)

| Đường | Ghi chú |
|---|---|
| `GET /v1/contracts/{id}/settlement` | 200 `{contractId, moveOutDate, lines[], totalVnd, depositVnd, refundHint{paidThrough, unusedDays, suggestedRefundVnd}, blockers[{code, message}], warnings[{code, message}], manualLines[], closed, receivableId, needsRecalc}`. Đã có bản tính `SETTLEMENT`: trả các dòng và tổng đã lưu, `closed` đúng, `receivableId`, `needsRecalc` của bản tính đó (việc 7, vòng sửa 1), `refundHint` null, `blockers` và `warnings` rỗng (mọi trạng thái hợp đồng). Chưa có: hợp đồng phải `NOTICE_GIVEN` (khác: 409 `CONTRACT_NOT_NOTICE_GIVEN`), tính tại chỗ với ngày chốt là hôm nay, **không ghi gì, không lấy khóa bi quan**. Dữ liệu chỉ số không tính được (việc 7, phán quyết R6): vẫn 200, `lines` rỗng, `totalVnd` 0, `refundHint` null, lý do nằm trong `blockers`; trước việc 7 các ca này trả 400 `READING_DECREASED` hoặc 500. `lines[]` cùng dạng dòng của `ReceivableResponse`; `depositVnd` là cọc ghi trên hợp đồng. Không có hợp đồng: 404 `CONTRACT_NOT_FOUND` |
| `POST /v1/contracts/{id}/settlement/lines` `{type*, description*, amountVnd*, reason, handoverItemId}` | 201 dòng `{id, contractId, position, type, description, amountVnd, reason, handoverItemId, version}`, đứng sau cùng |
| `PUT /v1/settlement-lines/{id}` `{type*, description*, amountVnd*, reason, handoverItemId, version*}` | 200. Không đổi gì: không ghi, phiên bản giữ nguyên |
| `DELETE /v1/settlement-lines/{id}?version=` | 204 |

Thứ tự kiểm khi ghi: dòng không có 404 `SETTLEMENT_LINE_NOT_FOUND` (sửa, xóa); hợp đồng không có 404 `CONTRACT_NOT_FOUND`; **khóa dòng hợp đồng** (`ContractRepository.findForUpdate`, lần nạp đầu của hợp đồng; sửa, xóa đọc mã hợp đồng của dòng bằng truy vấn giá trị rồi mới khóa, rồi mới nạp dòng); chưa có bản tính `SETTLEMENT`: hợp đồng không `NOTICE_GIVEN` 409 `CONTRACT_NOT_NOTICE_GIVEN`; đã có (việc 7): hợp đồng không `DEPOSIT_PENDING` 409 `SETTLEMENT_CLOSED`, người dùng không phải ADMIN 403 `FORBIDDEN`, ADMIN ghi được và bản tính quyết toán bị đánh dấu `needs_recalc` (không tính lại, không sự kiện); `version` lệch 409 `CONCURRENT_UPDATE`. `amountVnd` trong khoảng ±1.000.000.000.000 (việc 7; ngoài khoảng 400 `VALIDATION_FAILED`), nên tổng không tràn; tổng cộng bằng `Math.addExact`. Sau đó kiểm giá trị **trước khi dựng `SettlementInput.ManualLine`** (phán quyết R5). Sai thì trả 400 `SETTLEMENT_LINE_INVALID` trong các trường hợp:

- loại không thuộc bốn loại trên;
- dấu số tiền sai với loại;
- thiếu lý do với `REFUND`, `PENALTY`, `ADJUSTMENT`;
- `handoverItemId` không phải hạng mục của một biên bản thuộc hợp đồng (`HandoverRepository.findContractIdOfItem`).

Thiếu `type`, `amountVnd`, `version` (khi sửa), hoặc mô tả trống hay dài quá 200 ký tự, hoặc lý do dài quá 500 ký tự: 400 `VALIDATION_FAILED`. Mô tả và lý do được cắt khoảng trắng; lý do trống thành `null`. Dòng nhập tay không đổi dòng hợp đồng và không phát sự kiện.

### Gom đầu vào (`SettlementInputAssembler.assemble(contract, settlementDate)`)

Từ việc 7, hàm trả `Assembly(input, problems, pointers, oneOffIds)` thay vì ném lỗi: dữ liệu không tính được thành `problems` (mã ở bảng điều kiện chặn dưới đây) và `input` null. `pointers` là ba con trỏ đã dùng (T, con trỏ phí, kỳ đã lên hóa đơn), chốt lưu chúng lên bản tính; `oneOffIds` là các khoản phát sinh đã đưa vào. `reassemble(contract, settlement)` dựng lại cho tính lại quyết toán (mục sau).

- T là `period_to` lớn nhất của các dòng `RENT`. Con trỏ phí lấy từ `contract_billing_state`. Lịch đóng tiền, giá thuê, số người và phí tháng lấy như hóa đơn kỳ (`PeriodInputAssembler.fees`).
- Điện nước chưa lên hóa đơn: các lần đọc kỳ của hợp đồng ở kỳ **đã chốt**, sau kỳ của bản tính `PERIOD` mới nhất (quy tắc phủ kỳ của 2c; `MeterReadingRepository.findClosedPeriodReadingsAfter`). Mỗi lần đọc tính đúng một lần, qua `PeriodInputAssembler.usagesOf`: mốc của kỳ, lượng dùng tính lại từ chỉ số, đơn giá tại ngày đọc của kỳ đó.
- Đoạn cuối, mỗi lần đọc `MOVE_OUT` một đoạn, điện trước nước:
  - Đoạn bắt đầu từ lần đọc kỳ mới nhất của hợp đồng trên đồng hồ đó trong các kỳ đã chốt (`findLatestClosedPeriodReading`). Chưa có lần đọc kỳ thì bắt đầu từ lần đọc nhận phòng. Không có cả hai thì bỏ qua đoạn này.
  - Đoạn kết thúc ở lần đọc trả phòng. Khoảng ngày tính từ ngày sau mốc đến ngày đọc.
  - Đơn giá lấy theo giá hiệu lực tại ngày ra. Hợp đồng bỏ khoản (`EXCLUDED`) hay cơ sở không tính khoản nào theo loại đồng hồ đó: không lên dòng. Có khoản (kể cả đã ngừng) mà không có khoản hay đơn giá hiệu lực tại ngày ra, và lượng dùng > 0: vấn đề `RATE_MISSING_AT_MOVE_OUT` (việc 7; trước đó đoạn bị bỏ lặng lẽ).
  - Lượng dùng tính theo `ReadingService.usage`, kể cả khi thay đồng hồ. Nhỏ hơn mốc: vấn đề `READING_ORDER_INVALID` (việc 7; trước đó 400 `READING_DECREASED`). Lần đọc kỳ đưa vào có chỉ số nhỏ hơn mốc hiện tại (`ReadingBelowBaselineException` của `usagesOf`): cùng mã.
  - Sau cùng, nếu chưa có vấn đề nào, kiểm chuỗi đoạn bằng `SettlementCalculator.chainProblem` (cùng quy tắc với chốt chặn của bộ tính): đứt thì vấn đề `READING_CHAIN_BROKEN` (phán quyết R6). Ví dụ: kỳ đã chốt có lần đọc không lượng dùng (không lên dòng) mà lại là mốc của đoạn cuối.
  - Nhờ đoạn cuối bắt đầu ở lần đọc kỳ mới nhất, lượng dùng của kỳ chưa lên hóa đơn không bị tính lại, và các đoạn nối nhau như bộ tính đòi.
- Khoản phát sinh chưa lên hóa đơn: của mọi kỳ, mở hay đã chốt, sau kỳ của bản tính `PERIOD` mới nhất. Dòng nhập tay lấy theo `position`; dòng đã lưu mà sai quy tắc của `ManualLine` (không thể có nhờ ràng buộc của bảng, phòng xa) thành vấn đề `SETTLEMENT_LINE_INVALID` thay vì ném lỗi.
- `paidRent`: các dòng `RENT` đã lưu có `period_to` sau X, kèm `unit_price_vnd` (`ReceivableRepository.findRentLinesEndingAfter`).

### Điều kiện chặn (`SettlementService.blockers`, thứ tự cố định; việc 7 kiểm lại dưới khóa)

| `code` | Khi nào |
|---|---|
| `HANDOVER_NOT_LOCKED` | chưa có biên bản trả phòng chính, hoặc biên bản đó còn nháp |
| `MOVE_OUT_READING_MISSING` | phòng có đồng hồ đang dùng mà hợp đồng chưa có lần đọc trả phòng của nó (`MeterService.metersMissingMoveOut`). `message` nêu loại và nhãn đồng hồ |
| `PERIOD_RECEIVABLE_NOT_ISSUED` | còn bản tính `PERIOD` chưa hủy mà lần tính hiện hành chưa phát hành (Q-29, Q-35; `countUnissuedPeriodReceivables`, câu lệnh gốc). Bản đã hủy (rỗng) không chặn |
| `OPEN_PERIOD_HAS_READING` | kỳ đang mở có lần đọc kỳ của hợp đồng, **bất kể ngày đọc** (`MeterReadingRepository.findOpenPeriodMonthsWithReading`). `message` nêu tháng của kỳ: phải chốt kỳ đó trước (chưa có API xóa lần đọc kỳ, nên chốt kỳ là lối ra duy nhất). Đến việc 7 chỉ lần đọc có ngày không sau X mới chặn; đợt sửa sau rà soát toàn nhánh 2d bỏ điều kiện ngày: lần đọc sau X lọt qua thì khi kỳ đó chốt, nó nằm trong các kỳ đã chốt sau `periods_billed_through_before` và tính lại quyết toán đếm nó thêm một lần (hay báo `READING_CHAIN_BROKEN`) |
| `READING_ORDER_INVALID` | (việc 7) chỉ số trả phòng nhỏ hơn mốc của đoạn cuối, hay chỉ số kỳ chưa lên hóa đơn nhỏ hơn mốc hiện tại của nó |
| `RATE_MISSING_AT_MOVE_OUT` | (việc 7) đoạn cuối có lượng dùng mà khoản tính theo đồng hồ đó không có đơn giá tại ngày ra |
| `READING_CHAIN_BROKEN` | (việc 7, phán quyết R6) các đoạn điện nước của một đồng hồ không nối nhau |
| `SETTLEMENT_LINE_INVALID` | (việc 7, phòng xa) dòng nhập tay đã lưu sai quy tắc |

Bốn mã đầu theo thứ tự cố định, rồi các vấn đề của bên gom. `MOVE_OUT_READING_MISSING` và `OPEN_PERIOD_HAS_READING` (việc 6), `READING_ORDER_INVALID`, `RATE_MISSING_AT_MOVE_OUT`, `READING_CHAIN_BROKEN` (việc 7) là **đề xuất của nhóm xây**, chủ dự án chưa duyệt; Q-29 chỉ nêu biên bản và hóa đơn kỳ.

### Cảnh báo không chặn (`SettlementService.warnings`, phán quyết R11)

`warnings[]` cùng dạng `blockers[]` nhưng **không** chặn chốt (chốt không xét nó). Chỉ có ở xem trước chưa chốt.

| `code` | Khi nào |
|---|---|
| `PERIOD_RECEIVABLE_NEEDS_RECALC` | hợp đồng còn bản tính `PERIOD` bị đánh dấu `needs_recalc` (`ReceivableRepository.periodMonthsNeedingRecalc`, câu lệnh gốc). `message` nêu các tháng của kỳ. Ví dụ: hóa đơn kỳ 11 đã phát hành với phí tháng 11 trọn 300.000, rồi báo trả ra 28/11: phí đúng là 280.000, bản tính kỳ 11 bị đánh dấu; quyết toán không tự sửa hóa đơn kỳ đã phát hành, người vận hành tính lại hóa đơn đó (quản trị, kèm lý do) hoặc thêm dòng `ADJUSTMENT` |

Mặc định của nhóm xây; chủ dự án quyết có nâng thành điều kiện chặn không ("Kế hoạch 2d, còn treo" ở `nhat-ky-xay-dung.md`).

Mã lỗi mới: `SETTLEMENT_LINE_INVALID` (400), `SETTLEMENT_LINE_NOT_FOUND` (404). Dùng lại: `SETTLEMENT_CLOSED`, `CONTRACT_NOT_NOTICE_GIVEN`, `CONTRACT_NOT_FOUND`, `CONCURRENT_UPDATE`, `VALIDATION_FAILED`, `FORBIDDEN` (việc 7). Các `code` trong `blockers` không phải mã lỗi HTTP; chốt trả chúng trong `errors[]` của 409 `SETTLEMENT_NOT_READY`.

**Test:** `SettlementPreviewApiTest` (15 test: 9 của việc 6, 6 thêm ở việc 7; `ActivationApiTest.FixedClock`, hôm nay 04/12/2026; `PeriodTestData.cleanUp` xóa `settlement_line` trước). Việc 7 thêm: `anyOpenPeriodReadingOfTheContractBlocks` (tên cũ `openPeriodReadingBlocksOnlyUpToMoveOutDate`; từ đợt sửa sau rà soát toàn nhánh 2d: đọc ngày X + 1 chặn, ngày X chặn, không có lần đọc thì không), `previewIncludesOneOffOfOpenPeriod`, `handoverItemOfAnotherContractIs400`, `amountIsBounded`, `refundHintUsesEachStoredRentLine` (phán quyết R5(a) qua API: hai dòng tiền thuê đã lưu trong tháng 12, giá 6.000.000 và 6.300.000, ra 20/12: 11 ngày, 2.235.484), `readingProblemsAreBlockers` (`READING_CHAIN_BROKEN`, `READING_ORDER_INVALID`, `RATE_MISSING_AT_MOVE_OUT`: 200, dòng rỗng, tổng 0); và `blockersListMissingHandoverReadingAndUnissuedReceivable` nay kiểm nguyên văn câu tiếng Việt của `MOVE_OUT_READING_MISSING`. Các test của việc 6:

- `previewOfP201`: dữ liệu mẫu mục 7, tổng 1.498.000, cọc 6.000.000, không còn điều kiện chặn, kiểm từng dòng.
- `unbilledPeriodReadingAndMoveOutBillEachKwhOnce`: điện 5.210 → 5.440, rồi 5.440 → 5.475, tổng 610.000.
- `unbilledReadingsOfSeveralClosedPeriodsEachCountOnce`: hai kỳ chưa lên hóa đơn cộng đoạn cuối, tổng lượng dùng bằng 5.475 − 5.000. Nước không có lần đọc kỳ nên đoạn cuối tính từ mốc nhận phòng.
- `previewShowsRefundHint`: 21 ngày, 4.064.516; thêm dòng hoàn thì tổng âm.
- `blockersListMissingHandoverReadingAndUnissuedReceivable`: đủ bốn mã theo thứ tự. Sau đó phát hành bản tính thì mã đó hết; bản tính đã hủy không chặn.
- `previewWritesNothing`: phiên bản, bản tính, dòng, con trỏ phí và bảng chờ gửi đều không đổi.
- `previewOnActiveContractIs409`: cả 404.
- `manualLineRules`: các trường hợp 400; thứ tự nhập; cắt khoảng trắng; gắn hạng mục; sửa (phiên bản, không đổi thì không ghi, phiên bản lệch, dòng không có); xóa; không phát sự kiện; `settlement_line_sign_ck` chặn khi ghi thẳng bằng SQL; quyền (`TENANT`, `OWNER_VIEWER` nhận 403).
- `linesCannotChangeAfterClose`: bản tính `SETTLEMENT` chèn bằng SQL trên hợp đồng còn `NOTICE_GIVEN`; thêm, sửa, xóa đều 409 `SETTLEMENT_CLOSED`; GET trả bản đã lưu.

## Chốt quyết toán và tính lại quyết toán (kế hoạch 2d, việc 7)

Bản thiết kế 8.5 bước 4; Q-29, Q-30, Q-36, Q-39, Q-41; phán quyết R3, R6, R7. `SettlementService.close`, `SettlementController`, dto `SettlementCloseRequest`, `SettlementCloseResponse`; `RecalculationService.recalculateSettlement`, `flagSettlement`; `SettlementInputAssembler.reassemble`; `exception.SettlementNotReadyException`, `SettlementNotReadyHandler`.

### Bảng (`V18__settlement_close.sql`)

- `receivable.periods_billed_through_before text`: kỳ của bản tính `PERIOD` mới nhất lúc chốt (dạng `2026-10`; null là chưa có kỳ nào lên hóa đơn). Ràng buộc `receivable_periods_billed_kind_ck` (chỉ `SETTLEMENT` có), `receivable_periods_billed_ck` (dạng tháng).
- Ràng buộc `receivable_pointers_period_ck` (V10) được thay bằng `receivable_pointers_kind_ck`: `rent_through_before`, `fees_through_before` có ở `PERIOD` **và** `SETTLEMENT`.
- `one_off_charge.settlement_receivable_id uuid` (khóa ngoại `one_off_charge_settlement_fk` tới `receivable`, chỉ mục một phần `one_off_charge_settlement_idx`): quyết toán nào đã thu khoản này.

### API

| Đường | Ghi chú |
|---|---|
| `POST /v1/contracts/{id}/settlement/close` `{version*}` (ADMIN, STAFF) | 200: mọi trường của hợp đồng (trải phẳng, `status` `DEPOSIT_PENDING`, `version` + 1) cộng `settlement{receivableId, calcNo, issueDate, dueDate, totalVnd, lines[]}` (dòng cùng dạng `ReceivableResponse`). Thiếu `version`: 400 `VALIDATION_FAILED` |
| `POST /v1/receivables/{id}/recalculate` `{reason}` với bản tính `SETTLEMENT` | chỉ ADMIN (STAFF 403 `FORBIDDEN`), lý do bắt buộc (400 `VALIDATION_FAILED`), dù đã phát hành hay chưa. 200 `ReceivableResponse`. Dữ liệu không tính được: 409 `SETTLEMENT_NOT_READY` |
| Dòng nhập tay (`POST /v1/contracts/{id}/settlement/lines`, `PUT`, `DELETE /v1/settlement-lines/{id}`) sau khi chốt | chỉ ADMIN khi hợp đồng `DEPOSIT_PENDING` (STAFF 403 `FORBIDDEN`); bản tính quyết toán bị đánh dấu `needs_recalc`. Trạng thái khác: 409 `SETTLEMENT_CLOSED` |

### Luồng chốt (`SettlementService.close`, một giao dịch)

1. `contracts.findForUpdate` (lần nạp đầu của hợp đồng; 404 `CONTRACT_NOT_FOUND`); phiên bản (409 `CONCURRENT_UPDATE`); đã có bản tính `SETTLEMENT` (409 `SETTLEMENT_CLOSED`); không `NOTICE_GIVEN` (409 `CONTRACT_NOT_NOTICE_GIVEN`).
2. `unit_copy` `for update` → `PropertyLock.acquire` → các dòng kỳ **đang mở** của cơ sở `for no key update`, theo `period_month` tăng dần (`BillingPeriodRepository.lockOpenOfProperty`, vòng sửa 1) → `ReceivableRepository.lockOfContract` (các bản tính của hợp đồng `for update`).
3. Dưới các khóa đó mới gom (`assemble`, ngày chốt = hôm nay) và đọc lại **mọi** điều kiện chặn của xem trước, kể cả vấn đề của bên gom. Còn điều kiện nào: 409 `SETTLEMENT_NOT_READY`, `errors[{code, message}]` đủ danh sách, `detail` nêu các mã; không ghi gì (trạng thái, phiên bản, dòng lịch, bản tính, sự kiện giữ nguyên).
4. Tính bằng `SettlementCalculator`; lưu `Receivable.settlement(...)`: `kind SETTLEMENT`, `period_id` null, `calcNo` 1, `issue_immediately` true, `issue_date` = `due_date` = hôm nay, lịch của hợp đồng, ba con trỏ trước (`rent_through_before`, `fees_through_before`, `periods_billed_through_before`), **kể cả khi không có dòng nào** (tổng 0; ngoại lệ của Q-51, Q-36). Bản tính quyết toán không bao giờ thành "hủy" (`voided`), kể cả khi tính lại ra rỗng.
5. Ghi `settlement_receivable_id` lên mọi khoản phát sinh đã đưa vào (phiên bản của khoản tăng); `contract_billing_state` sang tháng chứa X (không lùi); dòng lịch `[start, X]` (`Occupancy.cover(start, X)`: phòng trống từ X + 1); hợp đồng `DEPOSIT_PENDING` (`Contract.closeSettlement`). Dòng `RENT` đã lưu không bị thu hẹp (phán quyết R3); gợi ý hoàn chỉ hiện ở xem trước.
6. Flush; `ContractEvents.publish` (`status DEPOSIT_PENDING`, `moveOutDate`) rồi `ReceivableEvents.publish` (`kind SETTLEMENT`, `aggregateVersion` = `calcNo` = 1). Phản hồi dựng trong giao dịch.

### Thứ tự khóa và vì sao

- Thứ tự chung của dịch vụ (sau việc 7): biên bản H → hợp đồng C (`findForUpdate`, lần nạp đầu) → `unit_copy` → `PropertyLock` → các bản tính (`for update`) → tệp → lần đọc. Chốt quyết toán lấy C → `unit_copy` → `PropertyLock` → bản tính; **không khóa biên bản** (đọc không khóa: đường chỉ số nhận phòng của biên bản khóa H rồi C, khóa C rồi H sẽ khóa chéo).
- **Thứ tự đầy đủ, cuối kế hoạch 2d** (gom từ các mục trên; mỗi đường chỉ lấy một đoạn con theo đúng chiều này, thực thể luôn được nạp lần đầu bằng chính truy vấn có khóa):
  1. Dòng kỳ **đã chốt** (khóa chia sẻ; sửa chỉ số, xác nhận bất thường, khoản phát sinh của kỳ đã chốt), hay dòng kỳ **đang mở** (khóa chia sẻ; nhập chỉ số, khoản phát sinh của kỳ mở, các kỳ sau theo tháng tăng dần ở `refreshLater`; các đường kỳ mở không lấy khóa nào trong 2–5).
  2. Biên bản H (đường biên bản; tệp của biên bản khóa H trước tệp).
  3. Hợp đồng C (`ContractRepository.findForUpdate`; cả bên nghe `DepositSettled`, chỉ khóa C).
  4. `unit_copy` (thao tác đổi dòng lịch, chốt quyết toán).
  5. `PropertyLock` (khóa cơ sở; mở kỳ, chốt kỳ, mọi đường có thể đổi số tiền).
  6. Dòng kỳ đang mở của cơ sở `for no key update`, theo tháng tăng dần (chỉ chốt quyết toán; chốt kỳ khóa dòng kỳ của nó ở bước này).
  7. Các bản tính của hợp đồng (`ReceivableRepository.lockOfContract`).
  8. Tệp (`stored_file`), rồi lần đọc (`meter_reading`).

  Bước 1 và bước 6 không khóa chéo: đường giữ khóa chia sẻ dòng kỳ đang mở không chờ C, `unit_copy` hay khóa cơ sở (đã kiểm ở vòng sửa 1 của việc 7), còn dòng kỳ đã chốt không nằm trong tập bước 6 khóa. Việc 8 và 9 không thêm khóa nào.
- Khóa cơ sở là chỗ chốt quyết toán và chốt kỳ (chỉ giữ khóa cơ sở và dòng kỳ, không khóa hợp đồng) chạy lần lượt: thiếu nó, chốt kỳ có ngày ra không trước ngày phát hành (`goesToSettlement` sai) thu tiền thuê T + 1… và khoản phát sinh của kỳ mở trong khi quyết toán thu đúng các khoản đó. Có nó: chốt kỳ thắng trước thì quyết toán thấy bản tính kỳ chưa phát hành (409 `SETTLEMENT_NOT_READY`); quyết toán thắng trước thì chốt kỳ không còn xét hợp đồng (`DEPOSIT_PENDING` ngoài `ACTIVE`, `NOTICE_GIVEN`). Đã kiểm bằng cách bỏ khóa: `SettlementRaceTest` đỏ.
- **Đường chỉ số trả phòng** (`MeterService.replaceMoveOutOfHandover`, gọi từ `PUT /v1/handovers/{id}/readings` với biên bản trả phòng): người gọi đã khóa H; nay khóa thêm C (`findForUpdate`, lần nạp đầu) theo thứ tự H → C, và hợp đồng không còn `NOTICE_GIVEN` (đã hủy báo trả, đã chốt): 409 `CONTRACT_NOT_NOTICE_GIVEN`. Nhờ vậy nó chạy lần lượt với đường chỉ số nhận phòng (khóa C): mốc 1.000, trả phòng 1.500, cùng lúc nhận phòng 1.400 và trả phòng 1.300 không thể cùng được (trước đây cả hai qua vì mỗi bên kiểm với giá trị cũ của bên kia).
- Khoản phát sinh của kỳ mở được sửa, xóa mà không khóa hợp đồng (đường cũ của 2c): chốt quyết toán ghi `settlement_receivable_id` lên dòng khoản, nên lần sửa song song gặp `@Version` (409 `CONCURRENT_UPDATE`); sau khi chốt, sửa hay xóa khoản đã lên quyết toán: 409 `SETTLEMENT_CLOSED`. Câu chọn khoản của bản tính kỳ (`OneOffChargeRepository.findBetween`) bỏ mọi khoản đã có `settlement_receivable_id` (chỗ dựa cuối, vòng sửa 1).
- **Khóa dòng kỳ đang mở (vòng sửa 1).** Nhập chỉ số kỳ mở (`ReadingService.enter`), xác nhận bất thường kỳ mở, thêm, sửa, xóa khoản phát sinh của kỳ mở chỉ giữ khóa chia sẻ trên dòng kỳ và đọc hợp đồng không khóa; trước đây một lần đọc (ngày đọc không sau X) hay một lần sửa khoản xác nhận ngay sau khi chốt đã kiểm thì rơi vào hợp đồng `DEPOSIT_PENDING` mà không bản tính nào thu. Nay chốt khóa ghi các dòng kỳ đang mở sau khóa cơ sở: lần ghi đang chạy xác nhận trước rồi chốt mới đọc (thấy điều kiện chặn, hay lấy đúng số tiền đã sửa); lần ghi đến sau chờ tới khi chốt xong và thấy hợp đồng không còn ở phòng (`READING_NOT_REQUIRED`) hay khoản đã lên quyết toán (409). Đã kiểm trước khi thêm khóa: không đường nào đang giữ khóa chia sẻ của kỳ mở mà chờ dòng hợp đồng, `unit_copy` hay khóa cơ sở. `findForUpdate` của hợp đồng sinh `for no key update` (phương ngữ PostgreSQL của Hibernate), nên khóa `for key share` của khóa ngoại khi chèn lần đọc, khoản phát sinh không chờ nó; `refreshLater` lấy khóa chia sẻ các kỳ sau theo tháng tăng dần, chốt khóa các kỳ mở cũng theo tháng tăng dần; các đường kỳ đã chốt (sửa chỉ số, xác nhận bất thường, khoản phát sinh) giữ khóa chia sẻ trên dòng kỳ **đã chốt**, không nằm trong tập chốt khóa; mở kỳ lấy khóa cơ sở. Chốt kỳ lấy khóa cơ sở rồi dòng kỳ, cùng chiều.

### Sau khi chốt

- Chốt kỳ không còn xét hợp đồng (chỉ `ACTIVE`, `NOTICE_GIVEN`): không bản tính, không nằm trong `skipped`. Mỗi khoản phát sinh nằm trong đúng một bản tính: khoản của kỳ đã lên hóa đơn kỳ thì quyết toán không lấy (sau `periods_billed_through_before`); khoản quyết toán lấy (kể cả của kỳ còn mở) được đánh dấu, kỳ đó chốt sau không thu lại.
- Sửa hợp đồng: sửa, hủy báo trả 409 `SETTLEMENT_CLOSED` (xét trước trạng thái); gia hạn, rút ngắn, giá, lịch, phí, người ở cùng, tạm trú, chỉ số nhận phòng, lập biên bản 409 `CONTRACT_NOT_ACTIVE`; chốt lại 409 `SETTLEMENT_CLOSED`; khoản phát sinh mới 409 `CONTRACT_NOT_ACTIVE` (như 2c).
- Kích hoạt hợp đồng mới trên phòng từ X + 1 được; bắt đầu ngày X thì 409 `OCCUPANCY_OVERLAP`. Hợp đồng đã chốt quyết toán không còn `ACTIVE` nên không gây `UNIT_HAS_EXPIRED_CONTRACT` dù đã qua ngày kết thúc (bổ sung Q-25).

### Tính lại quyết toán (`RecalculationService.recalculateSettlement`)

Khóa như mọi đường tính lại (C → `PropertyLock` → bản tính). Dựng lại bằng `SettlementInputAssembler.reassemble(contract, receivable)`: ba con trỏ đã lưu (sau khi chốt, T của hợp đồng đã gồm dòng tiền thuê của chính quyết toán, con trỏ phí đã sang tháng chứa X: dùng con trỏ hiện tại sẽ làm mất tiền thuê và phí), ngày chốt = `issue_date`, đúng các khoản phát sinh có `settlement_receivable_id` là bản tính này, dòng nhập tay hiện tại theo `position`, điện nước của các kỳ đã chốt sau `periods_billed_through_before` cùng đoạn cuối, giá hiện tại. Tiền thuê ra đúng khoảng ngày T + 1…X như lúc chốt. Không qua `preview` hay kiểm `NOTICE_GIVEN` (hợp đồng đã `DEPOSIT_PENDING`). Hợp đồng đã `ENDED` (việc 8): 409 `SETTLEMENT_CLOSED` (phán quyết R8, mặc định của nhóm xây; xét sau quyền, trước lý do). Có vấn đề: 409 `SETTLEMENT_NOT_READY`, không ghi gì. Giống hệt: không ghi, `calcNo` giữ, không sự kiện (chỉ tắt cờ); khác: `calcNo` + 1, `last_reason`, một `ReceivableCalculated` mang `reason`. Đường tự tính lại (`recalculateUnissued`, `afterPeriodDataChange`) không tự tính lại quyết toán; `afterPeriodDataChange` chỉ đánh dấu nó (mục sau).

### Sửa dữ liệu quyết toán đã dùng (vòng sửa 1)

`RecalculationService.lockForPeriodData` và `afterPeriodDataChange` coi bản tính quyết toán đã chốt là bản tính "phủ" một kỳ M khi M sau `periods_billed_through_before` (null: mọi kỳ), hoặc M là kỳ của lần đọc kỳ mới nhất trong các kỳ đã chốt trên một đồng hồ có lần đọc trả phòng (mốc đầu của đoạn cuối; `MeterReadingRepository.finalSegmentBaselineMonths`). Khi đó: quyết toán đã phát hành thì nhân viên 403 `FORBIDDEN` (Q-39); sau khi ghi, quyết toán bị đánh dấu `needs_recalc` (xét cả `recalcMonths` lẫn `flagMonths`), không tính lại, không sự kiện. Áp vào: sửa chỉ số kỳ đã chốt (`ReadingService.correctClosed`), xác nhận bất thường kỳ đã chốt (chỉ quy tắc quyền), sửa, xóa khoản phát sinh của kỳ đã chốt (khoản đã lên quyết toán vốn bị chặn 409), sửa lần đọc nhận phòng (sau khi chốt vốn bị chặn 409 `CONTRACT_NOT_ACTIVE`). **Không phủ:** đổi giá, ngừng khoản phí của cơ sở (`FeeService`) và ghi đè phí: các đường này vốn không đánh dấu bản tính kỳ nào (cũng chưa có ở 2c), nên quyết toán đã chốt không được đánh dấu khi giá đổi; quản trị tính lại bằng tay nếu cần.

`GET /v1/contracts/{id}/settlement` khi đã chốt trả thêm `needsRecalc` của bản tính quyết toán (chưa chốt: false).

### Hủy báo trả xóa dòng nhập tay (phán quyết R7)

`MoveOutService.cancelNotice` xóa mọi `settlement_line` của hợp đồng dưới khóa dòng hợp đồng (`SettlementLineRepository.deleteByContractId`), để dòng hoàn tính cho ngày ra cũ không lặng lẽ hiện lại ở lần báo trả sau. Mặc định của nhóm xây, chờ chủ dự án duyệt; thay quyết định "dòng nhập tay còn khi hủy báo trả" của việc 6. Từ đợt sửa sau rà soát toàn nhánh 2d, hủy báo trả còn bị chặn khi biên bản trả phòng đã khóa và bỏ các lần đọc trả phòng (R10, mục "Hủy báo trả và biên bản trả phòng").

### Mã lỗi mới

`SETTLEMENT_NOT_READY` (409, kèm `errors[{code, message}]`). Dùng lại: `SETTLEMENT_CLOSED` (chốt lại; sửa, hủy báo trả; dòng nhập tay khi hợp đồng không `DEPOSIT_PENDING`; khoản phát sinh đã lên quyết toán), `CONTRACT_NOT_NOTICE_GIVEN` (chốt; chỉ số trả phòng), `FORBIDDEN`, `CONCURRENT_UPDATE`, `VALIDATION_FAILED`, `CONTRACT_NOT_FOUND`. Bỏ: `RECEIVABLE_KIND_NOT_SUPPORTED`.

**Test (vòng sửa 1, thêm):** `SettlementCloseApiTest` thêm 5: `staffCannotCorrectReadingOfIssuedSettlement` (quyết toán đã phát hành: nhân viên sửa chỉ số kỳ 11 403, quản trị được, quyết toán `needs_recalc`, `calcNo` 1, không sự kiện), `staffCorrectionUnderUnissuedSettlementFlagsIt` (kèm `needsRecalc` của GET), `correctingFinalSegmentBaselineFlagsSettlement` (sửa lần đọc kỳ 10 đã lên hóa đơn kỳ mà là mốc của đoạn cuối), `closeWaitsForOpenPeriodWriterAndSeesItsReading` và `closeWaitsForOpenPeriodOneOffEditAndBillsTheCommittedAmount` (một kết nối riêng giữ khóa chia sẻ dòng kỳ 12 đang mở và ghi trong cùng giao dịch; chốt phải chờ quá 1,5 giây, rồi thấy lần đọc (409 `OPEN_PERIOD_HAS_READING`) hay thu đúng số khoản đã sửa 70.000; trước khi sửa: chốt xong ngay, hay 409 `CONCURRENT_UPDATE`); `oneOffOfOpenPeriodIsBilledOnceBySettlement` kiểm thêm `findBetween` không trả khoản đã lên quyết toán. `RecalculationApiTest.settlementOfEndedContractIsNotRecalculated` (R8). `SettlementRaceTest`: lượt lẻ cho chốt kỳ đi trước 15 ms, lượt chẵn cho quyết toán; đòi cả hai thứ tự đều xảy ra và ghi số lượt vào log (năm lần chạy: 10 và 10).

**Test:** `SettlementCloseApiTest` (18 ở lần đầu, 23 sau vòng sửa 1; `ActivationApiTest.FixedClock`, 04/12/2026): `closeP201` (1.498.000, 8 dòng, ba con trỏ đã lưu, hai sự kiện theo thứ tự, `ContractUpserted` `DEPOSIT_PENDING` phiên bản + 1, `moveOutDate` 30/11, con trỏ phí 11/2026, dòng lịch `[2026-03-01,2026-12-01)`, hợp đồng mới từ 01/12 chồng lịch trước khi chốt và kích hoạt được sau khi chốt, GET trả bản đã lưu); `settledContractPastItsEndDateDoesNotBlockTheRoom` (Q-25); `emptySettlementStillCreatesReceivable`; `negativeTotalIsAllowed`; `closingTwiceIs409` (phiên bản cũ `CONCURRENT_UPDATE`, mới `SETTLEMENT_CLOSED`); `closeChecksExistenceVersionAndStatus`; bảy ca chặn (biên bản chưa khóa; thiếu chỉ số trả phòng; bản tính kỳ chưa phát hành rồi Tài chính gửi `InvoiceUpserted ISSUED` thì chốt được; chỉ số trong kỳ mở; chuỗi đứt; trả phòng thấp hơn mốc; thiếu giá tại ngày ra), mỗi ca: 409, trạng thái, phiên bản, dòng lịch, bản tính, bảng chờ gửi giữ nguyên; `periodCloseAfterSettlementSkipsContract`; `changesAfterSettlementAre409`; `oneOffOfOpenPeriodIsBilledOnceBySettlement` (khoản của kỳ đã lên hóa đơn không lấy lại, khoản của kỳ mở lên quyết toán đúng một lần, kỳ chốt sau không thu, sửa/xóa khoản 409); `cancellingNoticeDeletesManualLines` (R7); `checkOutReadingsAfterNoticeCancelAre409`. `SettlementRaceTest` (3, luồng thật): quyết toán đua chốt kỳ 20 lượt (mỗi ngày tiền thuê tháng 11, phí tháng 11, khoản phát sinh nằm trong đúng một bản tính; không 5xx); hai lần chốt cùng phiên bản 5 lượt (một 200, một 409 `CONCURRENT_UPDATE`, một bản tính, một `ContractUpserted`, một `ReceivableCalculated`); chốt đua hủy báo trả 5 lượt. Đã chạy 5 lần liên tiếp, xanh. `HandoverReadingsApiTest.moveInAndMoveOutWritesDoNotSkew` (10 lượt; đỏ trước khi sửa). `RecalculationApiTest`: `adminRecalculatesSettlementAfterEditingManualLine` (tính lại ngay sau khi chốt: dòng và tổng giống hệt, `calcNo` 1, không sự kiện; ADMIN sửa bồi thường 350.000 → 400.000: `needs_recalc`; tính lại: `calcNo` 2, tổng + 50.000, sự kiện mang `reason`, `kind SETTLEMENT`, `voided` false), `staffCannotEditLinesOrRecalculateClosedSettlement` (thêm, sửa, xóa dòng và tính lại: 403; ADMIN không lý do 400), `automaticRecalculationSkipsSettlement`.

## Kết thúc hợp đồng khi cọc đã xử lý xong (kế hoạch 2d, việc 8)

Bản thiết kế 8.5 bước 6; Q-35. Tài chính xử lý xong cọc (hoàn, trừ, thu thêm theo quyết toán) thì phát `finance.deposit.settled.v1` (`DepositSettled(contractId, settledOn)`, xem `libs-events.md`); Cho thuê chuyển hợp đồng `DEPOSIT_PENDING` → `ENDED`. Tài chính chưa có (kế hoạch 3); test tự gửi sự kiện. `FinanceInvoiceListener` (nhánh thứ hai), `MoveOutService.endAfterDepositSettled`, `Contract.end`.

### Bảng (`V19__contract_ended_on.sql`)

`contract.ended_on date`: ngày `settledOn` của sự kiện. Ràng buộc `contract_ended_on_ck`: `ended_on` có khi và chỉ khi `status = 'ENDED'` (nhập dữ liệu cũ ở 2e phải ghi ngày này cho hợp đồng đã kết thúc). Hợp đồng đầy đủ (`GET /v1/contracts/{id}`) có thêm `endedOn`. `ContractUpserted` không đổi (không thêm trường).

### Hàng đợi

Khóa `finance.deposit.settled.v1` gắn vào hàng đợi có sẵn `leasing.finance-invoice` (`MessagingConfig.financeInvoiceQueues`), không mở hàng đợi mới: một luồng nhận cho mọi tin của Tài chính. `FinanceInvoiceListener` rẽ theo `type` sang nhánh mới; `FinanceInvoiceListenerBindingsTest` kiểm hai khóa đều có nhánh và ngược lại.

### Cách xử lý (trong `IdempotentConsumer.runOnce(eventId, "leasing.finance-invoice", …)`, một giao dịch)

1. Đọc tin: hỏng, thiếu `eventId`, `payload`, `contractId` hay `settledOn`: ném lỗi, thử 3 lần rồi sang `leasing.finance-invoice.dlq` (log chỉ tên lớp ngoại lệ).
2. `ContractRepository.findForUpdate(contractId)`: lần nạp đầu của hợp đồng, khóa dòng hợp đồng; không khóa gì khác (không `unit_copy`, `PropertyLock`, biên bản, tệp, lần đọc). Đúng thứ tự khóa chung (C đứng đầu sau dòng `processed_event` của chính tin).
3. `DEPOSIT_PENDING`: `Contract.end(settledOn)` (`status ENDED`, `ended_on`; ngày ra, ngày báo giữ nguyên), `ContractService.commit` (flush, phiên bản + 1, một `ContractUpserted` `status ENDED` vào bảng chờ gửi cùng giao dịch). Dòng lịch giữ `[start, X]` từ lúc chốt quyết toán; không tính lại, không bản tính.
4. Đã `ENDED`: không làm gì (một dòng `INFO`); `ended_on` giữ ngày của tin đầu. `aggregateVersion` của tin là bộ đếm của Tài chính, không so: `ENDED` là trạng thái cuối nên tin đến sau, phiên bản cũ hay mới, đều không đổi gì.
5. Không có hợp đồng, hay trạng thái khác (`DRAFT`, `ACTIVE`, `NOTICE_GIVEN`, `CANCELLED`): bỏ qua, một dòng `WARN` chỉ có mã hợp đồng, trạng thái và `eventId` ("Bỏ qua cọc đã xử lý xong: hợp đồng <mã> đang ở trạng thái <trạng thái>", "… không có hợp đồng <mã>"); không lỗi, không thử lại, không sang hàng đợi lỗi (brief việc 8; phán quyết R9, mặc định của nhóm xây, chủ dự án chưa duyệt). Tin đến sớm (hợp đồng còn `NOTICE_GIVEN`) vì vậy mất hẳn; kế hoạch 3 phải làm "phát lại toàn bộ" của Tài chính phát lại `DepositSettled` cho mọi cọc đã xử lý.
6. Tin trùng (cùng `eventId`): `runOnce` bỏ, không chạy lại.
7. Cảnh báo khi kết thúc (việc 9; `MoveOutService.warnIfSuspicious`, chỉ ở nhánh `DEPOSIT_PENDING` → `ENDED`, vẫn kết thúc như thường, mỗi dòng chỉ có mã): `settledOn` trước ngày ra ("Cọc của hợp đồng <mã> đã xử lý xong với ngày trước ngày ra; vẫn kết thúc hợp đồng"); `settledOn` sau hôm nay (bean `Clock`; "… với ngày sau hôm nay; …"); bản tính quyết toán còn `needs_recalc` ("Hợp đồng <mã> kết thúc khi quyết toán <mã bản tính> còn đánh dấu cần tính lại; đối chiếu với Tài chính"): sau `ENDED` quyết toán không tính lại được nữa (R8), nên Tài chính đã xử lý cọc theo số có thể đã cũ. Bản tính quyết toán đọc không khóa (`findByContractIdAndKindAndPeriodIdIsNull`), không thêm khóa nào.

Sau `ENDED`: phòng cho thuê lại như sau chốt quyết toán (từ X + 1); hợp đồng không `ACTIVE` nên không gây `UNIT_HAS_EXPIRED_CONTRACT` dù đã qua ngày kết thúc (bổ sung Q-25). Sửa hợp đồng: như `DEPOSIT_PENDING` (409 `CONTRACT_NOT_ACTIVE` hay `SETTLEMENT_CLOSED`); dòng nhập tay quyết toán 409 `SETTLEMENT_CLOSED` (chỉ `DEPOSIT_PENDING` cho ADMIN sửa). Sửa khách không phát lại `ContractUpserted` cho hợp đồng `ENDED` (như 2b).

**Test:** `DepositSettledListenerTest` (8 ở việc 8, 12 sau việc 9; `ActivationApiTest.FixedClock`, cùng Spring context với `SettlementCloseApiTest`; hợp đồng đi qua báo trả, biên bản trả phòng khóa bằng ghi chú và chốt quyết toán thật; tin gửi qua RabbitMQ thật; chờ "đã xử lý xong" bằng tin chốt `InvoiceUpserted` trên cùng hàng đợi): `depositSettledEndsContract` (`ENDED`, `ended_on` 10/12, phiên bản + 1, đúng một `ContractUpserted` `status ENDED` mang tên khách "Bùi Gia Huy" nguyên dấu, dòng `processed_event`, dòng lịch giữ nguyên, GET có `endedOn`, hợp đồng mới từ 01/12 kích hoạt được dù hợp đồng cũ đã hết hạn 30/11); `duplicateEventRunsOnce`; `settledForEndedContractDoesNothing` (tin mới phiên bản cũ hơn và mới hơn: ngày, phiên bản, bảng chờ gửi giữ nguyên); `settledForActiveContractIsIgnoredWithWarn`; `settledForNoticeGivenContractIsIgnoredWithWarn`; `unknownContractIsIgnoredWithWarn`; `brokenMessageGoesToDlq` (việc 9: cuối test gửi thêm một tin chốt và chờ nó được áp, chứng minh hàng đợi vẫn chạy sau tin hỏng); `settledWithoutDateGoesToDlqAndLeavesContract`. Việc 9 thêm 4 (tổng 12): `settledBeforeMoveOutDateEndsWithWarn` (20/11 trước ngày ra 30/11: `ENDED`, `ended_on` 20/11, `WARN`), `settledInTheFutureEndsWithWarn` (05/12 sau hôm nay 04/12), `settledOnMoveOutDateOrTodayHasNoDateWarn` (04/12: không có cảnh báo ngày), `settledWhileSettlementNeedsRecalcEndsWithWarn` (`needs_recalc` đặt bằng SQL: `WARN` có mã hợp đồng và mã bản tính). Các test cũ gửi `settledOn` 10/12 (sau hôm nay) nên cũng ghi cảnh báo ngày; chúng không kiểm log nên không đổi. Ba test cũ đặt `status = 'ENDED'` bằng SQL (`HandoverApiTest` hai chỗ, `PeriodReadingApiTest` một chỗ) nay ghi thêm `ended_on` vì ràng buộc mới.

## Phát lại toàn bộ (kế hoạch 2b, việc 12, Q-38)

`POST /v1/admin/republish` (chỉ `ADMIN`; `STAFF` 403 `FORBIDDEN`) → 202 `{contracts, periods, receivables, openingBalances}` (số bản ghi đã phát; `openingBalances` từ kế hoạch 2e việc 4, gồm cả số dư đã hủy). Cho dịch vụ ra đời sau (Tài chính, Thông báo) nạp bù hoặc nạp lại dữ liệu. Làm theo `RepublishService` của property-service (gói `service`, `RepublishController` ở gói `controller`).

- Một giao dịch `REPEATABLE READ` (không `readOnly` vì ghi bảng chờ gửi): mọi câu đọc, kể cả đọc lười người ở cùng, khách và dòng của bản tính, thấy cùng một ảnh chụp, nên sự kiện mang số phiên bản nào thì mang đúng trạng thái của phiên bản đó.
- Mỗi hợp đồng, mọi trạng thái (kể cả `DRAFT`, `CANCELLED`), một `ContractUpserted` với `aggregateVersion` = `version` đang lưu. Mỗi bản tính một `ReceivableCalculated` với `aggregateVersion` = `calcNo` đang lưu (bản tính chỉ có một dòng cho mỗi bộ (hợp đồng, loại, kỳ), nên "hiện hành" là chính dòng đó). Hợp đồng theo mã rồi bản tính theo mã. Bản tính đã hủy (`voided`) cũng được phát lại, kèm `voided: true`: đó là trạng thái hiện hành.
- Kế hoạch 2c việc 11: thêm mọi kỳ (mở và đã chốt), mỗi kỳ một `BillingPeriodUpserted` với `aggregateVersion` = `version` hiện tại của kỳ, không tăng. Thứ tự trong bảng chờ gửi (`outbox_event.seq`): hợp đồng, rồi kỳ, rồi bản tính (kỳ theo mã).
- Dựng sự kiện qua `ContractEvents.publish`, `BillingPeriodEvents.publish` và `ReceivableEvents.publish` (nơi duy nhất dựng từng thân tin), không dựng lần thứ hai. Không thực thể nào bị sửa: không tăng `version`, `calcNo`, không đổi `updated_at`.
- Bên nhận chịu được nhờ Q-37: phiên bản bằng bản đang giữ thì không làm gì. Số dư mở đầu chưa có sự kiện; thêm vào đây ở kế hoạch 2e.
- Chưa tránh N+1 ngoài mức rẻ: người ở cùng, khách, bản sao phòng và kỳ được đọc từng dòng (khách trùng nhau thì lấy từ bộ nhớ của phiên). Đủ cho vài trăm hợp đồng; nhiều hơn thì thêm `hibernate.default_batch_fetch_size`.

**Test:** `RepublishApiTest` (4: `republishEmitsEveryContractAndCurrentReceivable` kiểm cả `version`, `calcNo`, `updated_at` không đổi; `republishIncludesPeriodsBeforeReceivables` kiểm thứ tự `seq` và phiên bản kỳ; `republishTwiceIsHarmlessForVersionRule`; `staffIs403`), `RepublishConsistencyTest` (1: sửa người ở cùng của mọi hợp đồng và xác nhận giữa lúc phát lại; sự kiện phiên bản 1 chỉ mang một người, phiên bản 2 mang hai, và sự kiện có phiên bản lớn nhất khớp database).

## Đưa vào chạy trên cụm đã có dữ liệu

Leasing-service ra đời sau property-service (hoặc mất hàng đợi `leasing.property-copy`) thì chưa có bản sao nào: `GET /v1/units/{id}` trả 404 `UNIT_NOT_FOUND` cho phòng có từ trước. Nạp bù bằng `POST /api/property/v1/admin/republish` (ADMIN, 202): property-service phát lại chủ nhà, cơ sở, phòng, đồ đạc; bản sao đầy lên trong vài giây, và chạy lại bao nhiêu lần cũng được (tin cũ hơn hay bằng bản đang giữ không làm hỏng gì). Hàng đợi tự khai khi dịch vụ khởi động, nên không cần thao tác nào khác trước khi phát lại.

`infra/smoke.sh` (bước 12, 13) chứng minh đúng kịch bản này trên cụm thật: dừng leasing-service, xóa hai hàng đợi, tạo cơ sở và phòng mới, bật lại (404), phát lại (200 kèm đồ đạc). Bước 14 đến 18 kiểm khách, hợp đồng, kích hoạt; bước 19 đến 23 kiểm vòng tính tiền hằng tháng (khoản phí và đồng hồ, lần đọc nhận phòng, mở kỳ, nhập chỉ số, chốt kỳ với tin và tổng tiền, sửa chỉ số kỳ đã chốt và bản tính `calcNo` 2); bước 24 đến 28 kiểm trả phòng (báo trả, biên bản trả phòng khóa với ghi chú, xem trước quyết toán bị chặn vì bản tính kỳ chưa phát hành rồi hết chặn khi tin `InvoiceUpserted` `ISSUED` tới, chốt quyết toán với tổng và gợi ý hoàn do kịch bản tự tính, phòng trống từ ngày sau ngày ra, tin `DepositSettled` đưa hợp đồng sang `ENDED`). Tin của Tài chính được gửi tay qua API quản trị của RabbitMQ. Xem `docs/dich-vu/ha-tang.md`, mục "Kiểm tra từ đầu đến cuối".
