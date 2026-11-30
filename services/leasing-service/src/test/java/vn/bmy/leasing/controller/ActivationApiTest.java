package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;
import vn.bmy.events.property.UnitUpserted;
import vn.bmy.leasing.EventSender;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.service.ContractService;

@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
public class ActivationApiTest extends IntegrationTestBase {

    /**
     * Hôm nay là 04/12/2026 10:30 giờ Việt Nam (ngày kích hoạt P.401 trong dữ liệu mẫu). Công khai để test ở gói khác
     * dùng chung (cùng đồng hồ thì cùng Spring context).
     */
    @TestConfiguration
    public static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-04T03:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    static final String TUYET = """
        {"fullName":"Nguyễn Thị Ánh Tuyết","phone":"0903123456","email":"tuyet@example.com",
         "idNumber":"012345678901","dateOfBirth":"1990-05-17","nationality":"Việt Nam"}""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;
    @Autowired EventSender sender;
    @MockitoSpyBean ContractService contractService;

    /** Tên giao dịch đang mở mỗi lần {@code ContractService.view} chạy. */
    final List<String> viewTransactions = new CopyOnWriteArrayList<>();

    UUID ownerId;
    UUID propertyId;
    UUID unitId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        cleanUp();
        doAnswer(call -> {
            viewTransactions.add(String.valueOf(TransactionSynchronizationManager.getCurrentTransactionName()));
            return call.callRealMethod();
        }).when(contractService).view(any());
        ownerId = UUID.randomUUID();
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                propertyId, ownerId);
        unitId = insertUnit("P.401", "Phòng 401");
        tenantId = createTenant(TUYET);
    }

    /** Các lớp test khác xóa {@code tenant}: không để lại hợp đồng (và bản tính trỏ tới hợp đồng). */
    @AfterEach void cleanUp() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
        jdbc.update("delete from billing_period");
        jdbc.update("delete from property_settings");
    }

    private UUID insertUnit(String code, String name) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 7000000, true, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, code, name);
        return id;
    }

    private UUID createTenant(String body) throws Exception {
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private void insertClosedPeriod(String month, String readingDate) {
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, closed_at,
                                            receivable_count, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?::date, 'CLOSED', now(), 0, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), propertyId, month, readingDate);
    }

    /** Nháp trên phòng {@code unit}; {@code end} null là không thời hạn. */
    private UUID createDraft(UUID unit, UUID tenant, String start, String end, long rent) throws Exception {
        String body = "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenant + "\",\"startDate\":\"" + start + "\""
                + (end == null ? "" : ",\"endDate\":\"" + end + "\"") + ",\"rentVnd\":" + rent + "}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private UUID createDraft(String start, String end, long rent) throws Exception {
        return createDraft(unitId, tenantId, start, end, rent);
    }

    private ResultActions activate(UUID id, long version) throws Exception {
        return mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + version + "}"));
    }

    private ResultActions activate(UUID id) throws Exception {
        return activate(id, contractVersion(id));
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private String contractStatus(UUID id) {
        return jdbc.queryForObject("select status from contract where id = ?", String.class, id);
    }

    private long count(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    /** Đẩy bảng chờ gửi rồi đọc hết các tin đang có (phong bì đã phân tích). */
    private List<JsonNode> drain() {
        relay.relayOnce();
        List<JsonNode> events = new ArrayList<>();
        TestQueue.ReceivedMessage msg;
        while ((msg = queue.receive(Duration.ofMillis(500))) != null) {
            events.add(EventJson.mapper().readTree(msg.body()));
        }
        return events;
    }

    private static void expectConflict(ResultActions result, String code) throws Exception {
        result.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
    }

    @Test void activateP401ProducesOccupancyReceivableAndTwoEvents() throws Exception {
        insertClosedPeriod("2026-11", "2026-11-25");
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        drain();

        activate(id, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.id").value(id.toString()))
           .andExpect(jsonPath("$.status").value("ACTIVE"))
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.activatedAt").value("2026-12-04T03:30:00Z"))
           .andExpect(jsonPath("$.propertyId").value(propertyId.toString()))
           .andExpect(jsonPath("$.firstReceivable.dueDate").value("2026-12-10"))
           .andExpect(jsonPath("$.firstReceivable.totalVnd").value(11_967_742))
           .andExpect(jsonPath("$.firstReceivable.lines.length()").value(2))
           .andExpect(jsonPath("$.firstReceivable.lines[0].type").value("DEPOSIT"))
           .andExpect(jsonPath("$.firstReceivable.lines[1].description")
                   .value("Tiền thuê 10/12/2026–31/12/2026 (22/31 ngày)"));

        List<JsonNode> events = drain();
        assertThat(events).extracting(e -> e.get("type").asString())
                .containsExactly(RoutingKeys.CONTRACT_UPSERTED, RoutingKeys.RECEIVABLE_CALCULATED);
        JsonNode contract = events.get(0);
        assertThat(contract.get("aggregateVersion").asLong()).isEqualTo(1);
        assertThat(contract.at("/payload/status").asString()).isEqualTo("ACTIVE");
        assertThat(contract.at("/payload/ownerId").asString()).isEqualTo(ownerId.toString());
        assertThat(contract.at("/payload/propertyId").asString()).isEqualTo(propertyId.toString());

        JsonNode receivable = events.get(1);
        UUID receivableId = jdbc.queryForObject("select id from receivable where contract_id = ?", UUID.class, id);
        assertThat(receivable.get("aggregateId").asString()).isEqualTo(receivableId.toString());
        assertThat(receivable.get("aggregateVersion").asLong()).isEqualTo(1);
        JsonNode p = receivable.get("payload");
        assertThat(p.get("receivableId").asString()).isEqualTo(receivableId.toString());
        assertThat(p.get("contractId").asString()).isEqualTo(id.toString());
        assertThat(p.get("unitId").asString()).isEqualTo(unitId.toString());
        assertThat(p.get("propertyId").asString()).isEqualTo(propertyId.toString());
        assertThat(p.get("ownerId").asString()).isEqualTo(ownerId.toString());
        assertThat(p.get("kind").asString()).isEqualTo("FIRST");
        assertThat(p.get("periodId").isNull()).isTrue();
        assertThat(p.get("periodMonth").isNull()).isTrue();
        assertThat(p.get("calcNo").asInt()).isEqualTo(1);
        assertThat(p.get("issueDate").asString()).isEqualTo("2026-12-04");
        assertThat(p.get("dueDate").asString()).isEqualTo("2026-12-10");
        assertThat(p.get("issueImmediately").asBoolean()).isTrue();
        assertThat(p.get("voided").asBoolean()).isFalse();
        assertThat(p.get("tenantName").asString()).isEqualTo("Nguyễn Thị Ánh Tuyết");
        assertThat(p.get("unitName").asString()).isEqualTo("Phòng 401");
        assertThat(p.get("reason").isNull()).isTrue();
        JsonNode lines = p.get("lines");
        assertThat(lines).hasSize(2);
        assertThat(lines.get(0).get("type").asString()).isEqualTo("DEPOSIT");
        assertThat(lines.get(0).get("description").asString()).isEqualTo("Tiền cọc");
        assertThat(lines.get(0).get("amountVnd").asLong()).isEqualTo(7_000_000);
        assertThat(lines.get(0).get("periodFrom").isNull()).isTrue();
        assertThat(lines.get(1).get("type").asString()).isEqualTo("RENT");
        assertThat(lines.get(1).get("description").asString())
                .isEqualTo("Tiền thuê 10/12/2026–31/12/2026 (22/31 ngày)");
        assertThat(lines.get(1).get("quantity").asLong()).isEqualTo(1);
        assertThat(lines.get(1).get("unitPriceVnd").asLong()).isEqualTo(7_000_000);
        assertThat(lines.get(1).get("amountVnd").asLong()).isEqualTo(4_967_742);
        assertThat(lines.get(1).get("periodFrom").asString()).isEqualTo("2026-12-10");
        assertThat(lines.get(1).get("periodTo").asString()).isEqualTo("2026-12-31");
        assertThat(lines.get(0).get("amountVnd").asLong() + lines.get(1).get("amountVnd").asLong())
                .isEqualTo(11_967_742);

        assertThat(jdbc.queryForObject("select during::text from occupancy where source_id = ?", String.class, id))
                .isEqualTo("[2026-12-10,infinity)");
        assertThat(jdbc.queryForMap("""
                select kind, calc_no, total_vnd, issue_immediately, voided, schedule_kind, due_day, rent_timing,
                       issue_day from receivable where contract_id = ?""", id))
                .containsEntry("kind", "FIRST").containsEntry("calc_no", 1).containsEntry("total_vnd", 11_967_742L)
                .containsEntry("issue_immediately", true).containsEntry("voided", false)
                .containsEntry("schedule_kind", "FIXED_DAY").containsEntry("due_day", 5)
                .containsEntry("rent_timing", "PREPAID").containsEntry("issue_day", 26);
        assertThat(count("select count(*) from receivable_line where contract_id = ?", id)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select activated_at from contract where id = ?", java.sql.Timestamp.class, id)
                .toInstant()).isEqualTo(Instant.parse("2026-12-04T03:30:00Z"));
    }

    @Test void activateP304Totals9750000() throws Exception {
        UUID unit = insertUnit("P.304", "Phòng 304");
        UUID id = createDraft(unit, tenantId, "2026-11-16", null, 6_500_000);
        activate(id, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.firstReceivable.totalVnd").value(9_750_000))
           .andExpect(jsonPath("$.firstReceivable.dueDate").value("2026-12-04"))
           .andExpect(jsonPath("$.firstReceivable.lines[1].amountVnd").value(3_250_000))
           .andExpect(jsonPath("$.firstReceivable.lines[1].periodFrom").value("2026-11-16"))
           .andExpect(jsonPath("$.firstReceivable.lines[1].periodTo").value("2026-11-30"));
    }

    @Test void overlappingActivationIs409AndLeavesNoTrace() throws Exception {
        UUID first = createDraft("2026-12-10", "2027-06-30", 7_000_000);
        UUID second = createDraft("2027-06-30", null, 7_000_000);
        activate(first).andExpect(status().isOk());
        drain();

        activate(second)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("OCCUPANCY_OVERLAP"))
           .andExpect(jsonPath("$.detail").value("Phòng đã có hợp đồng khác trong khoảng ngày này"));

        assertThat(contractStatus(second)).isEqualTo("DRAFT");
        assertThat(contractVersion(second)).isZero();
        assertThat(count("select count(*) from receivable where contract_id = ?", second)).isZero();
        assertThat(count("select count(*) from occupancy where source_id = ?", second)).isZero();
        assertThat(count("select count(*) from occupancy")).isEqualTo(1);
        assertThat(drain()).isEmpty();
    }

    @Test void backToBackContractsAreAllowed() throws Exception {
        UUID first = createDraft("2027-06-01", "2027-11-30", 7_000_000);
        UUID second = createDraft("2027-12-01", null, 7_000_000);
        activate(first).andExpect(status().isOk());
        activate(second).andExpect(status().isOk());
        assertThat(jdbc.queryForList("select during::text from occupancy order by lower(during)", String.class))
                .containsExactly("[2027-06-01,2027-12-01)", "[2027-12-01,infinity)");
    }

    @Test void openEndedContractBlocksAnyLaterStart() throws Exception {
        UUID first = createDraft("2026-12-10", null, 7_000_000);
        UUID later = createDraft("2030-01-01", "2030-12-31", 7_000_000);
        activate(first).andExpect(status().isOk());
        expectConflict(activate(later), "OCCUPANCY_OVERLAP");
    }

    @Test void activateOnDeactivatedUnitIs409() throws Exception {
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        sender.send(sender.envelope(RoutingKeys.UNIT_UPSERTED, unitId, 1,
                new UnitUpserted(unitId, propertyId, ownerId, "P.401", "Phòng 401", "ROOM", 7_000_000L, false)));
        await().atMost(Duration.ofSeconds(10)).until(() -> !jdbc.queryForObject(
                "select active from unit_copy where id = ?", Boolean.class, unitId));
        expectConflict(activate(id), "UNIT_INACTIVE");
        assertThat(contractStatus(id)).isEqualTo("DRAFT");
    }

    @Test void activationCopiesPropertyAndOwnerFromUnitCopy() throws Exception {
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        UUID newOwner = UUID.randomUUID();
        jdbc.update("update unit_copy set owner_id = ? where id = ?", newOwner, unitId);
        drain();
        activate(id).andExpect(status().isOk()).andExpect(jsonPath("$.ownerId").value(newOwner.toString()));
        assertThat(jdbc.queryForObject("select owner_id from contract where id = ?", UUID.class, id))
                .isEqualTo(newOwner);
        JsonNode upserted = drain().get(0);
        assertThat(upserted.get("type").asString()).isEqualTo(RoutingKeys.CONTRACT_UPSERTED);
        assertThat(upserted.at("/payload/ownerId").asString()).isEqualTo(newOwner.toString());
        assertThat(upserted.at("/payload/propertyId").asString()).isEqualTo(propertyId.toString());
    }

    @Test void activateTwiceIs409NotDraft() throws Exception {
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        activate(id, 0).andExpect(status().isOk());
        expectConflict(activate(id, 1), "CONTRACT_NOT_DRAFT");
        assertThat(count("select count(*) from receivable where contract_id = ?", id)).isEqualTo(1);
    }

    @Test void staleVersionIs409() throws Exception {
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        expectConflict(activate(id, 5), "CONCURRENT_UPDATE");
        assertThat(contractStatus(id)).isEqualTo("DRAFT");
    }

    @Test void unknownContractIs404() throws Exception {
        activate(UUID.randomUUID(), 0).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }

    @Test void missingVersionIs400() throws Exception {
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{}")).andExpect(status().isBadRequest());
    }

    @Test void activationNeedsAdminOrStaff() throws Exception {
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("TENANT"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isForbidden());
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
    }

    @Test void tenantWithoutPhoneOrEmailIs409Incomplete() throws Exception {
        UUID bare = createTenant("{\"fullName\":\"Trần Văn Bình\"}");
        UUID id = createDraft(unitId, bare, "2026-12-10", null, 7_000_000);
        activate(id)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_INCOMPLETE"))
           .andExpect(jsonPath("$.detail").value("Khách đứng tên chưa có số điện thoại hoặc email"));
        assertThat(contractStatus(id)).isEqualTo("DRAFT");

        UUID emailOnly = createTenant("{\"fullName\":\"Lê Thị Cúc\",\"email\":\"cuc@example.com\"}");
        UUID other = createDraft(insertUnit("P.402", "Phòng 402"), emailOnly, "2026-12-10", null, 7_000_000);
        activate(other).andExpect(status().isOk());
    }

    @Test void activatingDraftThatAlreadyEndedIs409() throws Exception {
        insertClosedPeriod("2026-11", "2026-11-25");
        UUID ended = createDraft("2026-11-01", "2026-12-03", 7_000_000);
        drain();
        activate(ended)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_ALREADY_EXPIRED"))
           .andExpect(jsonPath("$.detail").value(
                   "Hợp đồng đã qua ngày kết thúc. Sửa ngày kết thúc trước khi kích hoạt."));
        assertThat(contractStatus(ended)).isEqualTo("DRAFT");
        assertThat(contractVersion(ended)).isZero();
        assertThat(count("select count(*) from occupancy")).isZero();
        assertThat(count("select count(*) from receivable")).isZero();
        assertThat(drain()).isEmpty();

        // Kết thúc đúng hôm nay (04/12) thì vẫn kích hoạt được.
        UUID endsToday = createDraft(insertUnit("P.402", "Phòng 402"), tenantId, "2026-11-01", "2026-12-04",
                7_000_000);
        activate(endsToday).andExpect(status().isOk());
    }

    /**
     * Hợp đồng 1 đã ACTIVE rồi qua ngày kết thúc (03/12, hôm qua) mà chưa xử lý (Q-25). Kích hoạt không nhận nháp đã
     * qua ngày kết thúc, nên "thời gian trôi" được mô phỏng bằng cách ghi thẳng ngày kết thúc và dòng lịch.
     */
    private UUID activeContractThatEndedYesterday(UUID unit) throws Exception {
        UUID id = createDraft(unit, tenantId, "2026-11-01", "2026-12-31", 7_000_000);
        activate(id).andExpect(status().isOk());
        jdbc.update("update contract set end_date = '2026-12-03' where id = ?", id);
        jdbc.update("update occupancy set during = daterange('2026-11-01', '2026-12-04') where source_id = ?", id);
        return id;
    }

    @Test void activationOnUnitWithExpiredUnhandledContractIs409() throws Exception {
        // Hợp đồng 1 kết thúc hôm qua (03/12) mà vẫn ACTIVE: "đã hết hạn, chưa xử lý" (Q-25).
        UUID first = activeContractThatEndedYesterday(unitId);
        UUID second = createDraft("2026-12-04", null, 7_000_000);
        activate(second)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_HAS_EXPIRED_CONTRACT"))
           .andExpect(jsonPath("$.detail").value(
                   "Phòng còn hợp đồng đã hết hạn chưa xử lý. Gia hạn hoặc báo trả hợp đồng đó trước."));
        assertThat(contractStatus(second)).isEqualTo("DRAFT");

        // Gia hạn hợp đồng 1 (thao tác của việc 10; ở đây ghi thẳng hợp đồng và dòng lịch): giờ lịch chặn.
        jdbc.update("update contract set end_date = '2026-12-31' where id = ?", first);
        jdbc.update("update occupancy set during = daterange('2026-11-01', '2027-01-01') where source_id = ?", first);
        expectConflict(activate(second), "OCCUPANCY_OVERLAP");

        // Hợp đồng 1 kết thúc đúng hôm nay: chưa hết hạn; hợp đồng bắt đầu ngày mai kích hoạt được.
        jdbc.update("update contract set end_date = '2026-12-04' where id = ?", first);
        jdbc.update("update occupancy set during = daterange('2026-11-01', '2026-12-05') where source_id = ?", first);
        UUID third = createDraft("2026-12-05", null, 7_000_000);
        activate(third).andExpect(status().isOk());
    }

    @Test void expiredContractOnAnotherUnitDoesNotBlock() throws Exception {
        activeContractThatEndedYesterday(unitId);
        UUID other = createDraft(insertUnit("P.402", "Phòng 402"), tenantId, "2026-12-04", null, 7_000_000);
        activate(other).andExpect(status().isOk());
    }

    @Test void rentLineOverlapIsRejectedByDatabase() throws Exception {
        UUID contract = createDraft("2026-12-10", null, 7_000_000);
        UUID receivable = insertReceivable(contract, "FIRST");
        insertLine(receivable, contract, "RENT", "2026-12-10", "2026-12-31");
        var e = catchThrowableOfType(DataIntegrityViolationException.class,
                () -> insertLine(receivable, contract, "RENT", "2026-12-31", "2027-01-31"));
        assertThat(Constraints.nameOf(e)).isEqualTo("receivable_line_rent_no_overlap");
        // Nối liền (không chồng ngày) thì được; hai dòng cọc (không có khoảng ngày) cũng được.
        insertLine(receivable, contract, "RENT", "2027-01-01", "2027-01-31");
        insertLine(receivable, contract, "DEPOSIT", null, null);
        insertLine(receivable, contract, "DEPOSIT", null, null);
        // Hợp đồng khác được trùng ngày.
        UUID other = createDraft(insertUnit("P.402", "Phòng 402"), tenantId, "2026-12-10", null, 7_000_000);
        insertLine(insertReceivable(other, "FIRST"), other, "RENT", "2026-12-10", "2026-12-31");
    }

    @Test void postpaidZeroDepositActivationCreatesNoReceivable() throws Exception {
        String body = "{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"2026-12-10\","
                + "\"rentVnd\":7000000,\"depositVnd\":0,\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":5,"
                + "\"timing\":\"POSTPAID\",\"issueDay\":26}}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(json, "$.id"));
        drain();

        activate(id, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ACTIVE"))
           .andExpect(jsonPath("$.firstReceivable").value(org.hamcrest.Matchers.nullValue()));

        assertThat(count("select count(*) from receivable where contract_id = ?", id)).isZero();
        assertThat(drain()).extracting(e -> e.get("type").asString())
                .containsExactly(RoutingKeys.CONTRACT_UPSERTED);
    }

    @Test void activationResponseIsBuiltInsideTheTransaction() throws Exception {
        UUID id = createDraft("2026-12-10", null, 7_000_000);
        viewTransactions.clear();
        activate(id, 0).andExpect(status().isOk());
        assertThat(viewTransactions).isNotEmpty()
                .allMatch(name -> name.equals("vn.bmy.leasing.service.ActivationService.activate"));
    }

    @Test void secondFirstReceivableForSameContractIsRejectedByDatabase() throws Exception {
        UUID contract = createDraft("2026-12-10", null, 7_000_000);
        insertReceivable(contract, "FIRST");
        var e = catchThrowableOfType(DataIntegrityViolationException.class,
                () -> insertReceivable(contract, "FIRST"));
        assertThat(Constraints.nameOf(e)).isEqualTo("receivable_contract_kind_period_uq");
        insertReceivable(contract, "SETTLEMENT");
    }

    private UUID insertReceivable(UUID contract, String kind) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, voided, schedule_kind, due_day, rent_timing, issue_day,
                                        total_vnd, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, null, 1, '2026-12-04', '2026-12-10', true, false, 'FIXED_DAY', 5, 'PREPAID', 26,
                        0, now(), 't', now(), 't')""", id, contract, kind);
        return id;
    }

    private void insertLine(UUID receivable, UUID contract, String type, String from, String to) {
        jdbc.update("""
                insert into receivable_line (id, receivable_id, contract_id, position, type, description, quantity,
                                             unit_price_vnd, amount_vnd, period_from, period_to,
                                             created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 0, ?, 'x', 1, 1, 1, ?::date, ?::date, now(), 't', now(), 't')""",
                UUID.randomUUID(), receivable, contract, type, from, to);
    }
}
