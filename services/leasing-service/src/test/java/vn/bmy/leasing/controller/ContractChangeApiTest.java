package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;
import vn.bmy.events.RoutingKeys;

/** Sửa hợp đồng đang chạy (8.4; Q-08, Q-17, Q-20, Q-25, Q-26, Q-39, Q-41, Q-50). Hôm nay là 04/12/2026. */
@AutoConfigureMockMvc
@Import(ContractChangeApiTest.FixedClock.class)
class ContractChangeApiTest extends IntegrationTestBase {

    @TestConfiguration
    static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-04T03:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    static final String TUYET = """
        {"fullName":"Nguyễn Thị Ánh Tuyết","phone":"0903123456","email":"tuyet@example.com",
         "idNumber":"012345678901","dateOfBirth":"1990-05-17","nationality":"Việt Nam"}""";
    static final String POSTPAID = ",\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"POSTPAID\",\"issueDay\":26}";
    static final String START_DAY = ",\"schedule\":{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"}";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;

    UUID ownerId;
    UUID propertyId;
    UUID unitId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        cleanUp();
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

    /** Các lớp test khác xóa {@code tenant}, {@code fee_item}: không để lại hợp đồng trỏ tới chúng. */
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

    private UUID createFee(String body) throws Exception {
        String json = mvc.perform(post("/v1/properties/" + propertyId + "/fees").with(TestJwt.withRoles("ADMIN"))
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

    /** Nháp trên phòng {@code unit}; {@code end} null là không thời hạn; {@code extra} bắt đầu bằng dấu phẩy. */
    private UUID createDraft(UUID unit, String start, String end, long rent, String extra) throws Exception {
        String body = "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start + "\""
                + (end == null ? "" : ",\"endDate\":\"" + end + "\"") + ",\"rentVnd\":" + rent + extra + "}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /** Hợp đồng đã kích hoạt (phiên bản 1). */
    private UUID createActive(UUID unit, String start, String end, long rent, String extra) throws Exception {
        UUID id = createDraft(unit, start, end, rent, extra);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        return id;
    }

    private UUID createActive(String start, String end) throws Exception {
        return createActive(unitId, start, end, 7_000_000, "");
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String role, String body) throws Exception {
        return mvc.perform(request.with(TestJwt.withRoles(role)).contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions extend(UUID id, String newEnd) throws Exception {
        return send(post("/v1/contracts/" + id + "/extend"), "STAFF", "{\"newEndDate\":"
                + (newEnd == null ? "null" : "\"" + newEnd + "\"") + ",\"version\":" + contractVersion(id) + "}");
    }

    private ResultActions shorten(UUID id, String newEnd) throws Exception {
        return send(post("/v1/contracts/" + id + "/shorten"), "STAFF",
                "{\"newEndDate\":\"" + newEnd + "\",\"version\":" + contractVersion(id) + "}");
    }

    private ResultActions addRentPeriod(UUID id, String role, String from, long rent) throws Exception {
        return send(post("/v1/contracts/" + id + "/rent-periods"), role,
                "{\"effectiveFrom\":\"" + from + "\",\"rentVnd\":" + rent + ",\"version\":" + contractVersion(id) + "}");
    }

    private ResultActions changeSchedule(UUID id, String role, String schedule) throws Exception {
        return send(put("/v1/contracts/" + id + "/payment-schedule"), role,
                "{\"schedule\":" + schedule + ",\"version\":" + contractVersion(id) + "}");
    }

    private ResultActions changeFees(UUID id, String role, String overrides) throws Exception {
        return send(put("/v1/contracts/" + id + "/fee-overrides"), role,
                "{\"feeOverrides\":" + overrides + ",\"version\":" + contractVersion(id) + "}");
    }

    private ResultActions changeOccupants(UUID id, String occupants) throws Exception {
        return send(put("/v1/contracts/" + id + "/occupants"), "STAFF",
                "{\"occupants\":" + occupants + ",\"version\":" + contractVersion(id) + "}");
    }

    private ResultActions changeResidence(UUID id, String status, String registeredOn) throws Exception {
        return send(put("/v1/contracts/" + id + "/residence"), "STAFF", "{\"status\":\"" + status + "\""
                + (registeredOn == null ? "" : ",\"registeredOn\":\"" + registeredOn + "\"")
                + ",\"version\":" + contractVersion(id) + "}");
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private String endDate(UUID id) {
        return jdbc.queryForObject("select end_date::text from contract where id = ?", String.class, id);
    }

    private String during(UUID id) {
        return jdbc.queryForObject("select during::text from occupancy where source_id = ?", String.class, id);
    }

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

    // ---- Gia hạn ----

    @Test void extendMovesEndDateAndOccupancy() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        drain();

        extend(id, "2027-12-31")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.endDate").value("2027-12-31"))
           .andExpect(jsonPath("$.version").value(2));

        assertThat(endDate(id)).isEqualTo("2027-12-31");
        assertThat(during(id)).isEqualTo("[2026-12-10,2028-01-01)");
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(2);
        assertThat(events.get(0).at("/payload/endDate").asString()).isEqualTo("2027-12-31");

        // Gia hạn thành không thời hạn.
        extend(id, null).andExpect(status().isOk()).andExpect(jsonPath("$.endDate").isEmpty());
        assertThat(during(id)).isEqualTo("[2026-12-10,infinity)");
    }

    @Test void extendIntoNextContractIs409AndChangesNothing() throws Exception {
        UUID first = createActive("2026-12-10", "2027-06-30");
        createActive("2027-07-01", null);
        drain();

        extend(first, "2027-07-15")
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("OCCUPANCY_OVERLAP"))
           .andExpect(jsonPath("$.detail").value("Phòng đã có hợp đồng khác trong khoảng ngày này"));

        assertThat(endDate(first)).isEqualTo("2027-06-30");
        assertThat(contractVersion(first)).isEqualTo(1);
        assertThat(during(first)).isEqualTo("[2026-12-10,2027-07-01)");
        assertThat(drain()).isEmpty();
    }

    @Test void extendRules() throws Exception {
        UUID open = createActive("2026-12-10", null);
        expectConflict(extend(open, "2027-12-31"), "CONTRACT_OPEN_ENDED");

        UUID fixed = createActive(insertUnit("P.402", "Phòng 402"), "2026-12-10", "2027-06-30", 7_000_000, "");
        extend(fixed, "2027-06-01").andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(contractVersion(fixed)).isEqualTo(1);
        mvc.perform(post("/v1/contracts/" + fixed + "/extend").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"newEndDate\":\"2027-12-31\",\"version\":0}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        mvc.perform(post("/v1/contracts/" + fixed + "/extend").with(TestJwt.withRoles("TENANT"))
                .contentType(APPLICATION_JSON).content("{\"newEndDate\":\"2027-12-31\",\"version\":1}"))
           .andExpect(status().isForbidden());
    }

    /** R9: hợp đồng "đã hết hạn, chưa xử lý" (Q-25) được xử lý bằng chính thao tác gia hạn. */
    @Test void extendHandlesExpiredUnhandledContract() throws Exception {
        UUID id = createActive("2026-11-01", "2026-12-31");
        jdbc.update("update contract set end_date = '2026-12-03' where id = ?", id);
        jdbc.update("update occupancy set during = daterange('2026-11-01', '2026-12-04') where source_id = ?", id);

        extend(id, "2027-03-31").andExpect(status().isOk()).andExpect(jsonPath("$.endDate").value("2027-03-31"));
        assertThat(during(id)).isEqualTo("[2026-11-01,2027-04-01)");

        // Phòng không còn hợp đồng hết hạn chưa xử lý: hợp đồng nối tiếp kích hoạt được.
        createActive("2027-04-01", null);
    }

    /** Hợp đồng hết hạn 30/11 gia hạn tới một ngày vẫn trước hôm nay (04/12) thì phòng vẫn bị chặn: từ chối. */
    @Test void extendOfExpiredContractMustReachToday() throws Exception {
        UUID id = createActive("2026-11-01", "2026-12-31");
        jdbc.update("update contract set end_date = '2026-11-30' where id = ?", id);
        jdbc.update("update occupancy set during = daterange('2026-11-01', '2026-12-01') where source_id = ?", id);
        drain();

        extend(id, "2026-12-02")
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("END_DATE_TOO_EARLY"))
           .andExpect(jsonPath("$.detail").value(containsString("04/12/2026")));
        assertThat(endDate(id)).isEqualTo("2026-11-30");
        assertThat(contractVersion(id)).isEqualTo(1);
        assertThat(during(id)).isEqualTo("[2026-11-01,2026-12-01)");
        assertThat(drain()).isEmpty();

        // Gia hạn tới đúng hôm nay được.
        extend(id, "2026-12-04").andExpect(status().isOk()).andExpect(jsonPath("$.endDate").value("2026-12-04"));
        assertThat(during(id)).isEqualTo("[2026-11-01,2026-12-05)");
        assertThat(drain()).hasSize(1);
    }

    // ---- Rút ngắn ----

    /** Hợp đồng đã qua ngày kết thúc không rút ngắn được: một thông báo rõ, không chỉ qua lại sang gia hạn. */
    @Test void shortenOfExpiredContractIs409WithOneMessage() throws Exception {
        UUID id = createActive("2026-11-01", "2026-12-31");
        jdbc.update("update contract set end_date = '2026-12-03' where id = ?", id);
        jdbc.update("update occupancy set during = daterange('2026-11-01', '2026-12-04') where source_id = ?", id);
        drain();

        for (String newEnd : List.of("2026-12-01", "2026-12-10")) {
            shorten(id, newEnd)
               .andExpect(status().isConflict())
               .andExpect(jsonPath("$.code").value("END_DATE_TOO_EARLY"))
               .andExpect(jsonPath("$.detail").value("Hợp đồng đã qua ngày kết thúc: gia hạn hoặc báo trả phòng."));
        }
        assertThat(endDate(id)).isEqualTo("2026-12-03");
        assertThat(contractVersion(id)).isEqualTo(1);
        assertThat(drain()).isEmpty();
    }

    @Test void shortenBeforeTodayIs409() throws Exception {
        // Trả sau, chưa kỳ nào chốt: hóa đơn đầu chỉ có cọc, chưa tính tiền thuê ngày nào; giới hạn là hôm nay.
        UUID id = createActive(unitId, "2026-11-16", "2027-06-30", 6_000_000, POSTPAID);
        drain();
        shorten(id, "2026-12-03")
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("END_DATE_TOO_EARLY"))
           .andExpect(jsonPath("$.detail").value(containsString("04/12/2026")));
        assertThat(endDate(id)).isEqualTo("2027-06-30");
        assertThat(contractVersion(id)).isEqualTo(1);
        assertThat(drain()).isEmpty();

        shorten(id, "2026-12-04").andExpect(status().isOk()).andExpect(jsonPath("$.endDate").value("2026-12-04"));
        assertThat(during(id)).isEqualTo("[2026-11-16,2026-12-05)");
    }

    @Test void shortenBeforeRentPaidThroughIs409() throws Exception {
        // Kỳ 11 đã chốt: hóa đơn đầu thu 16/11–30/11 và trọn tháng 12, T = 31/12/2026.
        insertClosedPeriod("2026-11", "2026-11-25");
        UUID id = createActive(unitId, "2026-11-16", "2027-06-30", 6_000_000, "");
        shorten(id, "2026-12-20")
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("END_DATE_TOO_EARLY"))
           .andExpect(jsonPath("$.detail").value(containsString("31/12/2026")));
        assertThat(endDate(id)).isEqualTo("2027-06-30");

        shorten(id, "2026-12-31").andExpect(status().isOk());
        assertThat(during(id)).isEqualTo("[2026-11-16,2027-01-01)");
    }

    @Test void shortenFreesTheCalendarForAnotherContract() throws Exception {
        UUID first = createActive("2026-12-10", null);
        UUID second = createDraft(unitId, "2027-03-01", null, 7_000_000, "");
        mvc.perform(post("/v1/contracts/" + second + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}"))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OCCUPANCY_OVERLAP"));

        // Không thời hạn rút về có thời hạn cũng đi đường rút ngắn.
        shorten(first, "2027-02-28").andExpect(status().isOk()).andExpect(jsonPath("$.endDate").value("2027-02-28"));
        assertThat(during(first)).isEqualTo("[2026-12-10,2027-03-01)");

        mvc.perform(post("/v1/contracts/" + second + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
    }

    // ---- Giai đoạn giá ----

    @Test void rentPeriodMustStartOnRentMonthStart() throws Exception {
        UUID id = createActive("2026-12-10", null);
        addRentPeriod(id, "ADMIN", "2027-01-15", 7_500_000)
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("RENT_PERIOD_NOT_MONTH_START"))
           .andExpect(jsonPath("$.detail").value(containsString("01/01/2027")))
           .andExpect(jsonPath("$.detail").value(containsString("01/02/2027")));
        addRentPeriod(id, "ADMIN", "2027-01-01", 7_500_000)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.rentPeriods.length()").value(2))
           .andExpect(jsonPath("$.rentPeriods[1].effectiveFrom").value("2027-01-01"))
           .andExpect(jsonPath("$.rentPeriods[1].rentVnd").value(7_500_000))
           .andExpect(jsonPath("$.affectedReceivables.length()").value(0))
           .andExpect(jsonPath("$.version").value(2));

        UUID startDay = createActive(insertUnit("P.402", "Phòng 402"), "2026-12-16", null, 6_000_000, START_DAY);
        addRentPeriod(startDay, "ADMIN", "2027-01-01", 6_500_000)
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("RENT_PERIOD_NOT_MONTH_START"))
           .andExpect(jsonPath("$.detail").value(containsString("16/12/2026")))
           .andExpect(jsonPath("$.detail").value(containsString("16/01/2027")));
        addRentPeriod(startDay, "ADMIN", "2027-01-16", 6_500_000).andExpect(status().isCreated());
    }

    @Test void rentPeriodDateRules() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        expectConflict(addRentPeriod(id, "ADMIN", "2026-12-10", 7_500_000), "RENT_PERIOD_DATE_DUPLICATE");
        addRentPeriod(id, "ADMIN", "2026-12-01", 7_500_000).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("RENT_PERIOD_OUT_OF_RANGE"));
        addRentPeriod(id, "ADMIN", "2027-07-01", 7_500_000).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("RENT_PERIOD_OUT_OF_RANGE"));
        addRentPeriod(id, "ADMIN", "2027-03-01", 7_500_000).andExpect(status().isCreated());
        expectConflict(addRentPeriod(id, "ADMIN", "2027-03-01", 8_000_000), "RENT_PERIOD_DATE_DUPLICATE");
        assertThat(contractVersion(id)).isEqualTo(2);
    }

    @Test void staffCannotAddRentPeriod() throws Exception {
        UUID id = createActive("2026-12-10", null);
        addRentPeriod(id, "STAFF", "2027-01-01", 7_500_000).andExpect(status().isForbidden());
        assertThat(contractVersion(id)).isEqualTo(1);
    }

    @Test void rentPeriodInsideIssuedRangeListsAffectedReceivable() throws Exception {
        // Kỳ 11 đã chốt: hóa đơn đầu có tiền thuê 16/11–30/11 và 01/12–31/12; Tài chính đã phát hành nó.
        insertClosedPeriod("2026-11", "2026-11-25");
        UUID id = createActive(unitId, "2026-11-16", null, 6_000_000, "");
        UUID receivable = jdbc.queryForObject("select id from receivable where contract_id = ?", UUID.class, id);
        long total = jdbc.queryForObject("select total_vnd from receivable where id = ?", Long.class, receivable);
        jdbc.update("update receivable set invoice_status = 'ISSUED', issued_calc_no = 1, invoice_version = 1 "
                + "where id = ?", receivable);

        addRentPeriod(id, "ADMIN", "2026-12-01", 6_500_000)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.affectedReceivables.length()").value(1))
           .andExpect(jsonPath("$.affectedReceivables[0].receivableId").value(receivable.toString()))
           .andExpect(jsonPath("$.affectedReceivables[0].kind").value("FIRST"));
        // Bản tính đã phát hành không tự tính lại (Q-30), chỉ bị đánh dấu cần tính lại.
        assertThat(jdbc.queryForObject("select total_vnd from receivable where id = ?", Long.class, receivable))
                .isEqualTo(total);
        assertThat(jdbc.queryForObject("select calc_no from receivable where id = ?", Integer.class, receivable))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("select needs_recalc from receivable where id = ?", Boolean.class, receivable))
                .isTrue();

        // Giá từ tháng chưa tính: hóa đơn đầu vẫn lệch giá tháng 12 nên vẫn được nêu.
        addRentPeriod(id, "ADMIN", "2027-01-01", 7_000_000)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.affectedReceivables.length()").value(1));
    }

    @Test void rentPeriodRecalculatesUnissuedFirstReceivable() throws Exception {
        insertClosedPeriod("2026-11", "2026-11-25");
        UUID id = createActive(unitId, "2026-11-16", null, 6_000_000, "");
        UUID receivable = jdbc.queryForObject("select id from receivable where contract_id = ?", UUID.class, id);
        long total = jdbc.queryForObject("select total_vnd from receivable where id = ?", Long.class, receivable);

        // Hóa đơn đầu chưa phát hành: tính lại (Q-30), giữ khoảng ngày của dòng tiền thuê, giá theo giai đoạn mới.
        addRentPeriod(id, "ADMIN", "2026-12-01", 6_500_000)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.affectedReceivables.length()").value(0));
        assertThat(jdbc.queryForObject("select calc_no from receivable where id = ?", Integer.class, receivable))
                .isEqualTo(2);
        assertThat(jdbc.queryForObject("select total_vnd from receivable where id = ?", Long.class, receivable))
                .isEqualTo(total + 500_000);
        assertThat(jdbc.queryForList("select concat(type, ' ', period_from, ' ', period_to, ' ', amount_vnd) "
                + "from receivable_line where receivable_id = ? order by position", String.class, receivable))
                .containsExactly("DEPOSIT   6000000", "RENT 2026-11-16 2026-11-30 3000000",
                        "RENT 2026-12-01 2026-12-31 6500000");
    }

    // ---- Lịch và phí của hợp đồng đang chạy ----

    @Test void staffCannotChangeScheduleOrFeesOfActiveContract() throws Exception {
        UUID id = createActive("2026-12-10", null);
        changeSchedule(id, "STAFF", "{\"kind\":\"START_DAY\",\"timing\":\"POSTPAID\"}")
           .andExpect(status().isForbidden());
        changeFees(id, "STAFF", "[]").andExpect(status().isForbidden());
        assertThat(contractVersion(id)).isEqualTo(1);
    }

    @Test void adminChangesScheduleAndFirstReceivableKeepsOldSchedule() throws Exception {
        UUID id = createActive("2026-12-10", null);
        drain();
        changeSchedule(id, "ADMIN", "{\"kind\":\"START_DAY\",\"timing\":\"POSTPAID\"}")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.schedule.kind").value("START_DAY"))
           .andExpect(jsonPath("$.schedule.timing").value("POSTPAID"))
           .andExpect(jsonPath("$.schedule.issueDay").value(1))
           .andExpect(jsonPath("$.scheduleCustomized").value(true))
           .andExpect(jsonPath("$.version").value(2));
        assertThat(jdbc.queryForMap("select schedule_kind, due_day, rent_timing, issue_day from receivable"
                + " where contract_id = ?", id))
                .containsEntry("schedule_kind", "FIXED_DAY").containsEntry("due_day", 5)
                .containsEntry("rent_timing", "PREPAID").containsEntry("issue_day", 26);
        assertThat(drain()).hasSize(1);

        // Về đúng bộ mặc định của cơ sở: không còn "lịch riêng".
        changeSchedule(id, "ADMIN", "{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"PREPAID\",\"issueDay\":26}")
           .andExpect(status().isOk()).andExpect(jsonPath("$.scheduleCustomized").value(false));

        changeSchedule(id, "ADMIN", "{\"kind\":\"FIXED_DAY\",\"timing\":\"PREPAID\",\"issueDay\":26}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("SCHEDULE_INVALID"));
    }

    /** Q-17: ghi đè còn trong danh sách giữ các đơn giá cũ; đơn giá có ngày mới được thêm. */
    @Test void activeFeeOverridesKeepPastRates() throws Exception {
        UUID fee = createFee("{\"name\":\"Internet\",\"kind\":\"FIXED\",\"defaultQuantity\":1,"
                + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":100000}}");
        String first = "[{\"feeItemId\":\"" + fee + "\",\"mode\":\"OVERRIDE\",\"rates\":"
                + "[{\"effectiveFrom\":\"2026-12-01\",\"unitPriceVnd\":80000}]}]";
        UUID id = createActive(unitId, "2026-12-10", null, 7_000_000, ",\"feeOverrides\":" + first);
        UUID overrideId = jdbc.queryForObject("select id from contract_fee_override where contract_id = ?",
                UUID.class, id);
        drain();

        String next = "[{\"feeItemId\":\"" + fee + "\",\"mode\":\"OVERRIDE\",\"quantity\":2,\"rates\":"
                + "[{\"effectiveFrom\":\"2027-01-01\",\"unitPriceVnd\":90000}]}]";
        changeFees(id, "ADMIN", next)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(2))
           .andExpect(jsonPath("$.feesCustomized").value(true))
           .andExpect(jsonPath("$.fees[0].quantity").value(2))
           .andExpect(jsonPath("$.fees[0].overrideRates.length()").value(2));
        assertThat(jdbc.queryForObject("select id from contract_fee_override where contract_id = ?", UUID.class, id))
                .isEqualTo(overrideId);
        assertThat(jdbc.queryForList("select effective_from::text || ':' || unit_price_vnd from fee_rate"
                + " where contract_fee_override_id = ? order by effective_from", String.class, overrideId))
                .containsExactly("2026-12-01:80000", "2027-01-01:90000");
        assertThat(drain()).hasSize(1);

        // Gửi lại đúng nội dung: không đổi gì.
        changeFees(id, "ADMIN", next).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertThat(drain()).isEmpty();

        // Đơn giá khác cho ngày đã có: không sửa đơn giá cũ.
        expectConflict(changeFees(id, "ADMIN", next.replace("90000", "95000")), "FEE_RATE_DATE_DUPLICATE");

        // Bỏ khỏi danh sách: ghi đè bị xóa.
        changeFees(id, "ADMIN", "[]").andExpect(status().isOk())
           .andExpect(jsonPath("$.feesCustomized").value(false)).andExpect(jsonPath("$.version").value(3));
        assertThat(jdbc.queryForObject("select count(*) from contract_fee_override where contract_id = ?",
                Long.class, id)).isZero();
    }

    // ---- Người ở cùng, tạm trú ----

    @Test void residenceRegisteredNeedsDate() throws Exception {
        UUID id = createActive("2026-12-10", null);
        changeResidence(id, "REGISTERED", null).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        changeResidence(id, "REGISTERED", "2026-12-05").andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        changeResidence(id, "NOT_REGISTERED", "2026-12-01").andExpect(status().isBadRequest());
        assertThat(contractVersion(id)).isEqualTo(1);
        changeResidence(id, "REGISTERED", "2026-12-04").andExpect(status().isOk())
           .andExpect(jsonPath("$.residence.status").value("REGISTERED"))
           .andExpect(jsonPath("$.residence.registeredOn").value("2026-12-04"));
    }

    @Test void residenceChangeIsInEvent() throws Exception {
        UUID id = createActive("2026-12-10", null);
        drain();
        changeResidence(id, "REGISTERED", "2026-12-01").andExpect(status().isOk());
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).at("/payload/residence/status").asString()).isEqualTo("REGISTERED");
        assertThat(events.get(0).at("/payload/residence/registeredOn").asString()).isEqualTo("2026-12-01");
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(2);
    }

    @Test void everyChangeBumpsVersionByOneAndPublishesOnce() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        drain();

        extend(id, "2027-12-31").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        shorten(id, "2027-09-30").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(3));
        addRentPeriod(id, "ADMIN", "2027-03-01", 7_500_000).andExpect(status().isCreated())
           .andExpect(jsonPath("$.version").value(4));
        changeSchedule(id, "ADMIN", "{\"kind\":\"FIXED_DAY\",\"dueDay\":10,\"timing\":\"PREPAID\",\"issueDay\":26}")
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(5));
        changeOccupants(id, "[{\"fullName\":\"Trần Văn Bình\",\"idNumber\":\"098765432109\",\"relation\":\"Chồng\"}]")
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(6))
           .andExpect(jsonPath("$.occupants[0].fullName").value("Trần Văn Bình"));
        changeResidence(id, "REGISTERED", "2026-12-04").andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(7));

        List<JsonNode> events = drain();
        assertThat(events).extracting(e -> e.get("type").asString()).containsOnly(RoutingKeys.CONTRACT_UPSERTED);
        assertThat(events).extracting(e -> e.get("aggregateVersion").asLong()).containsExactly(2L, 3L, 4L, 5L, 6L, 7L);
        assertThat(events.get(4).at("/payload/occupantCount").asInt()).isEqualTo(2);
        assertThat(contractVersion(id)).isEqualTo(7);
    }

    @Test void unchangedRequestsWriteAndPublishNothing() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        drain();
        extend(id, "2027-06-30").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        shorten(id, "2027-06-30").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        changeSchedule(id, "ADMIN", "{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"PREPAID\",\"issueDay\":26}")
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        changeFees(id, "ADMIN", "[]").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        changeOccupants(id, "[]").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        changeResidence(id, "NOT_REGISTERED", null).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        assertThat(drain()).isEmpty();
    }

    @Test void changesOnDraftOrCancelledAre409() throws Exception {
        UUID draft = createDraft(unitId, "2026-12-10", "2027-06-30", 7_000_000, "");
        expectAllRejected(draft);

        mvc.perform(post("/v1/contracts/" + draft + "/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        expectAllRejected(draft);
        assertThat(contractVersion(draft)).isEqualTo(1);
    }

    private void expectAllRejected(UUID id) throws Exception {
        long version = contractVersion(id);
        expectConflict(extend(id, "2027-12-31"), "CONTRACT_NOT_ACTIVE");
        expectConflict(shorten(id, "2027-03-31"), "CONTRACT_NOT_ACTIVE");
        expectConflict(addRentPeriod(id, "ADMIN", "2027-01-01", 7_500_000), "CONTRACT_NOT_ACTIVE");
        expectConflict(changeSchedule(id, "ADMIN", "{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"}"),
                "CONTRACT_NOT_ACTIVE");
        expectConflict(changeFees(id, "ADMIN", "[]"), "CONTRACT_NOT_ACTIVE");
        expectConflict(changeOccupants(id, "[{\"fullName\":\"Trần Văn Bình\"}]"), "CONTRACT_NOT_ACTIVE");
        expectConflict(changeResidence(id, "REGISTERED", "2026-12-01"), "CONTRACT_NOT_ACTIVE");
        assertThat(contractVersion(id)).isEqualTo(version);
        mvc.perform(get("/v1/contracts/" + id).with(TestJwt.withRoles("STAFF"))).andExpect(status().isOk());
    }

    @Test void unknownContractIs404() throws Exception {
        send(post("/v1/contracts/" + UUID.randomUUID() + "/extend"), "STAFF",
                "{\"newEndDate\":\"2027-12-31\",\"version\":0}")
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }
}
