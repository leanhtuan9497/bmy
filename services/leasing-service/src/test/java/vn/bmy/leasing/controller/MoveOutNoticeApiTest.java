package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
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

/**
 * Báo trả phòng, sửa và hủy báo trả (kế hoạch 2d, việc 1; 8.5 bước 1, Q-24, Q-26, Q-27, Q-28, Q-30, Q-34, Q-39,
 * Q-41). Hôm nay là 04/12/2026 ({@link ActivationApiTest.FixedClock}).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class MoveOutNoticeApiTest extends IntegrationTestBase {

    static final String TUYET = """
        {"fullName":"Nguyễn Thị Ánh Tuyết","phone":"0903123456","email":"tuyet@example.com",
         "idNumber":"012345678901","dateOfBirth":"1990-05-17","nationality":"Việt Nam"}""";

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
        unitId = insertUnit("P.201", "Phòng 201");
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
                values (?, ?, ?, ?, ?, 'ROOM', 6000000, true, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, code, name);
        return id;
    }

    private UUID createTenant(String body) throws Exception {
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /** Nháp trên phòng {@code unit}; {@code end} null là không thời hạn. */
    private UUID createDraft(UUID unit, String start, String end) throws Exception {
        String body = "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start + "\""
                + (end == null ? "" : ",\"endDate\":\"" + end + "\"") + ",\"rentVnd\":6000000}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /** Hợp đồng đã kích hoạt (phiên bản 1). */
    private UUID createActive(UUID unit, String start, String end) throws Exception {
        UUID id = createDraft(unit, start, end);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        return id;
    }

    private UUID createActive(String start, String end) throws Exception {
        return createActive(unitId, start, end);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String role, String body) throws Exception {
        return mvc.perform(request.with(TestJwt.withRoles(role)).contentType(APPLICATION_JSON).content(body));
    }

    private static String noticeBody(String moveOut, String givenOn, long version) {
        return "{\"moveOutDate\":\"" + moveOut + "\""
                + (givenOn == null ? "" : ",\"noticeGivenOn\":\"" + givenOn + "\"") + ",\"version\":" + version + "}";
    }

    private ResultActions notice(UUID id, String moveOut, String givenOn) throws Exception {
        return send(post("/v1/contracts/" + id + "/notice"), "STAFF", noticeBody(moveOut, givenOn, contractVersion(id)));
    }

    private ResultActions editNotice(UUID id, String moveOut, String givenOn) throws Exception {
        return send(put("/v1/contracts/" + id + "/notice"), "STAFF", noticeBody(moveOut, givenOn, contractVersion(id)));
    }

    private ResultActions cancelNotice(UUID id) throws Exception {
        return send(post("/v1/contracts/" + id + "/notice/cancel"), "STAFF",
                "{\"version\":" + contractVersion(id) + "}");
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private String column(UUID id, String column) {
        return jdbc.queryForObject("select " + column + "::text from contract where id = ?", String.class, id);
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

    // ---- Báo trả phòng ----

    @Test void noticeMovesContractToNoticeGivenAndPublishes() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        drain();

        notice(id, "2027-03-31", "2026-12-01")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("NOTICE_GIVEN"))
           .andExpect(jsonPath("$.moveOutDate").value("2027-03-31"))
           .andExpect(jsonPath("$.noticeGivenOn").value("2026-12-01"))
           .andExpect(jsonPath("$.endDate").value("2027-06-30"))
           .andExpect(jsonPath("$.version").value(2))
           .andExpect(jsonPath("$.affectedReceivables.length()").value(0));

        assertThat(column(id, "status")).isEqualTo("NOTICE_GIVEN");
        assertThat(column(id, "move_out_date")).isEqualTo("2027-03-31");
        assertThat(column(id, "notice_given_on")).isEqualTo("2026-12-01");
        assertThat(column(id, "end_date")).isEqualTo("2027-06-30");
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("type").asString()).isEqualTo(RoutingKeys.CONTRACT_UPSERTED);
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(2);
        assertThat(events.get(0).at("/payload/status").asString()).isEqualTo("NOTICE_GIVEN");
        assertThat(events.get(0).at("/payload/moveOutDate").asString()).isEqualTo("2027-03-31");
    }

    @Test void noticeGivenOnDefaultsToTodayAndIsNotInFuture() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-03-31", "2026-12-05")
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(contractVersion(id)).isEqualTo(1);

        notice(id, "2027-03-31", null)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.noticeGivenOn").value("2026-12-04"));
    }

    @Test void moveOutBeforeStartIs400() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        drain();
        notice(id, "2026-12-09", null)
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("MOVE_OUT_BEFORE_START"));
        assertThat(column(id, "status")).isEqualTo("ACTIVE");
        assertThat(contractVersion(id)).isEqualTo(1);
        assertThat(drain()).isEmpty();
    }

    /** Q-28: hủy hợp đồng đã kích hoạt khi khách chưa vào đi qua báo trả với ngày ra = ngày bắt đầu. */
    @Test void moveOutOnStartDateIsAllowed() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2026-12-10", null)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("NOTICE_GIVEN"))
           .andExpect(jsonPath("$.moveOutDate").value("2026-12-10"));
        assertThat(during(id)).isEqualTo("[2026-12-10,2027-07-01)");
    }

    /** Q-26: ngày ra sau ngày kết thúc kéo dòng lịch tới ngày ra; ngày kết thúc giữ nguyên. Ngày ra ở quá khứ được. */
    @Test void moveOutAfterEndDateExtendsOccupancy() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-07-15", null)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.endDate").value("2027-06-30"))
           .andExpect(jsonPath("$.moveOutDate").value("2027-07-15"));
        assertThat(column(id, "end_date")).isEqualTo("2027-06-30");
        assertThat(during(id)).isEqualTo("[2026-12-10,2027-07-16)");

        // Hợp đồng "đã hết hạn, chưa xử lý" (Q-25): báo trả với ngày ra thật là một cách xử lý nó.
        UUID expired = createActive(insertUnit("P.202", "Phòng 202"), "2026-11-01", "2026-12-31");
        jdbc.update("update contract set end_date = '2026-11-30' where id = ?", expired);
        jdbc.update("update occupancy set during = daterange('2026-11-01', '2026-12-01') where source_id = ?",
                expired);
        notice(expired, "2026-12-02", null).andExpect(status().isOk());
        assertThat(during(expired)).isEqualTo("[2026-11-01,2026-12-03)");
        assertThat(column(expired, "end_date")).isEqualTo("2026-11-30");
    }

    @Test void moveOutAfterEndDateIntoNextContractIs409AndChangesNothing() throws Exception {
        UUID first = createActive("2026-12-10", "2027-06-30");
        createActive("2027-07-01", null);
        drain();

        notice(first, "2027-07-15", null)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("OCCUPANCY_OVERLAP"));

        assertThat(column(first, "status")).isEqualTo("ACTIVE");
        assertThat(column(first, "move_out_date")).isNull();
        assertThat(column(first, "notice_given_on")).isNull();
        assertThat(contractVersion(first)).isEqualTo(1);
        assertThat(during(first)).isEqualTo("[2026-12-10,2027-07-01)");
        assertThat(drain()).isEmpty();
    }

    /** Ngày ra không sau ngày kết thúc (hay hợp đồng không thời hạn): dòng lịch giữ nguyên, chỉ thu ngắn lúc quyết toán. */
    @Test void moveOutBeforeEndDateKeepsOccupancy() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-03-31", null).andExpect(status().isOk());
        assertThat(during(id)).isEqualTo("[2026-12-10,2027-07-01)");

        UUID open = createActive(insertUnit("P.202", "Phòng 202"), "2026-12-10", null);
        notice(open, "2027-03-31", null).andExpect(status().isOk()).andExpect(jsonPath("$.endDate").isEmpty());
        assertThat(during(open)).isEqualTo("[2026-12-10,infinity)");
    }

    // ---- Sửa báo trả ----

    @Test void editNoticeChangesDateAndOccupancy() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-03-31", "2026-12-01").andExpect(status().isOk());
        drain();

        editNotice(id, "2027-07-15", "2026-12-01")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("NOTICE_GIVEN"))
           .andExpect(jsonPath("$.moveOutDate").value("2027-07-15"))
           .andExpect(jsonPath("$.version").value(3));
        assertThat(during(id)).isEqualTo("[2026-12-10,2027-07-16)");

        // Về lại trong hạn: dòng lịch về [start, end].
        editNotice(id, "2027-05-31", "2026-12-01")
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(4));
        assertThat(during(id)).isEqualTo("[2026-12-10,2027-07-01)");

        // Chỉ đổi ngày báo; bỏ trống ngày báo thì giữ ngày đã lưu.
        editNotice(id, "2027-05-31", "2026-11-28")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.noticeGivenOn").value("2026-11-28"))
           .andExpect(jsonPath("$.version").value(5));
        editNotice(id, "2027-04-30", null)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.noticeGivenOn").value("2026-11-28"))
           .andExpect(jsonPath("$.version").value(6));

        editNotice(id, "2026-12-09", null)
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MOVE_OUT_BEFORE_START"));
        editNotice(id, "2027-04-30", "2026-12-05")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        List<JsonNode> events = drain();
        assertThat(events).extracting(e -> e.get("aggregateVersion").asLong()).containsExactly(3L, 4L, 5L, 6L);
        assertThat(events).extracting(e -> e.at("/payload/moveOutDate").asString())
                .containsExactly("2027-07-15", "2027-05-31", "2027-05-31", "2027-04-30");
    }

    @Test void editIntoNextContractIs409AndChangesNothing() throws Exception {
        UUID first = createActive("2026-12-10", "2027-06-30");
        createActive("2027-07-01", null);
        notice(first, "2027-03-31", null).andExpect(status().isOk());
        drain();

        expectConflict(editNotice(first, "2027-07-15", null), "OCCUPANCY_OVERLAP");
        assertThat(column(first, "move_out_date")).isEqualTo("2027-03-31");
        assertThat(contractVersion(first)).isEqualTo(2);
        assertThat(during(first)).isEqualTo("[2026-12-10,2027-07-01)");
        assertThat(drain()).isEmpty();
    }

    @Test void unchangedEditPublishesNothing() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-03-31", "2026-12-01").andExpect(status().isOk());
        drain();

        editNotice(id, "2027-03-31", "2026-12-01").andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        editNotice(id, "2027-03-31", null).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertThat(contractVersion(id)).isEqualTo(2);
        assertThat(drain()).isEmpty();
    }

    // ---- Hủy báo trả ----

    /** Q-27: quay về "có hiệu lực" khi quyết toán chưa chốt; xóa ngày ra, ngày báo; dòng lịch về [start, end]. */
    @Test void cancelNoticeRestoresActiveAndOccupancy() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-07-15", "2026-12-01").andExpect(status().isOk());
        assertThat(during(id)).isEqualTo("[2026-12-10,2027-07-16)");
        drain();

        cancelNotice(id)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("ACTIVE"))
           .andExpect(jsonPath("$.moveOutDate").isEmpty())
           .andExpect(jsonPath("$.noticeGivenOn").isEmpty())
           .andExpect(jsonPath("$.version").value(3))
           .andExpect(jsonPath("$.affectedReceivables.length()").value(0));
        assertThat(column(id, "status")).isEqualTo("ACTIVE");
        assertThat(column(id, "move_out_date")).isNull();
        assertThat(column(id, "notice_given_on")).isNull();
        assertThat(during(id)).isEqualTo("[2026-12-10,2027-07-01)");
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(3);
        assertThat(events.get(0).at("/payload/status").asString()).isEqualTo("ACTIVE");
        assertThat(events.get(0).at("/payload/moveOutDate").isNull()).isTrue();

        // Hợp đồng đã về ACTIVE: sửa hay hủy báo trả không còn gì để làm.
        expectConflict(editNotice(id, "2027-03-31", null), "CONTRACT_NOT_NOTICE_GIVEN");
        expectConflict(cancelNotice(id), "CONTRACT_NOT_NOTICE_GIVEN");
        // Gia hạn được lại sau khi hủy báo trả.
        send(post("/v1/contracts/" + id + "/extend"), "STAFF",
                "{\"newEndDate\":\"2027-12-31\",\"version\":" + contractVersion(id) + "}").andExpect(status().isOk());
    }

    @Test void cancelOfOpenEndedNoticeKeepsOpenOccupancy() throws Exception {
        UUID id = createActive("2026-12-10", null);
        notice(id, "2027-03-31", null).andExpect(status().isOk());
        cancelNotice(id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));
        assertThat(during(id)).isEqualTo("[2026-12-10,infinity)");
    }

    /** Quyết toán đã chốt (có bản tính {@code SETTLEMENT}): không sửa, không hủy báo trả được nữa (Q-27). */
    @Test void settlementClosedBlocksEditAndCancel() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-03-31", null).andExpect(status().isOk());
        jdbc.update("""
                insert into receivable (id, contract_id, kind, period_id, calc_no, issue_date, due_date,
                                        issue_immediately, schedule_kind, due_day, rent_timing, issue_day, total_vnd,
                                        created_at, created_by, updated_at, updated_by)
                values (?, ?, 'SETTLEMENT', null, 1, '2027-03-31', '2027-03-31', true, 'FIXED_DAY', 5, 'PREPAID', 26,
                        0, now(), 't', now(), 't')""", UUID.randomUUID(), id);
        drain();

        expectConflict(editNotice(id, "2027-04-30", null), "SETTLEMENT_CLOSED");
        expectConflict(cancelNotice(id), "SETTLEMENT_CLOSED");
        assertThat(column(id, "status")).isEqualTo("NOTICE_GIVEN");
        assertThat(column(id, "move_out_date")).isEqualTo("2027-03-31");
        assertThat(contractVersion(id)).isEqualTo(2);
        assertThat(drain()).isEmpty();
    }

    // ---- Trạng thái, phiên bản, quyền ----

    @Test void noticeOnDraftIs409() throws Exception {
        UUID draft = createDraft(unitId, "2026-12-10", "2027-06-30");
        expectConflict(notice(draft, "2027-03-31", null), "CONTRACT_NOT_ACTIVE");
        expectConflict(editNotice(draft, "2027-03-31", null), "CONTRACT_NOT_NOTICE_GIVEN");
        expectConflict(cancelNotice(draft), "CONTRACT_NOT_NOTICE_GIVEN");
        assertThat(contractVersion(draft)).isZero();

        // Báo trả lần hai trên hợp đồng đã báo trả.
        UUID id = createActive(insertUnit("P.202", "Phòng 202"), "2026-12-10", "2027-06-30");
        notice(id, "2027-03-31", null).andExpect(status().isOk());
        expectConflict(notice(id, "2027-04-30", null), "CONTRACT_NOT_ACTIVE");
        assertThat(column(id, "move_out_date")).isEqualTo("2027-03-31");
    }

    /** Gia hạn, rút ngắn, giá, lịch, phí trên hợp đồng đã báo trả: 409 (hủy báo trả trước). Người ở cùng, tạm trú được. */
    @Test void changesOnNoticeGivenContractAre409() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        notice(id, "2027-03-31", null).andExpect(status().isOk());

        expectConflict(send(post("/v1/contracts/" + id + "/extend"), "STAFF",
                "{\"newEndDate\":\"2027-12-31\",\"version\":2}"), "CONTRACT_NOT_ACTIVE");
        expectConflict(send(post("/v1/contracts/" + id + "/shorten"), "STAFF",
                "{\"newEndDate\":\"2027-03-31\",\"version\":2}"), "CONTRACT_NOT_ACTIVE");
        expectConflict(send(post("/v1/contracts/" + id + "/rent-periods"), "ADMIN",
                "{\"effectiveFrom\":\"2027-01-01\",\"rentVnd\":6500000,\"version\":2}"), "CONTRACT_NOT_ACTIVE");
        expectConflict(send(put("/v1/contracts/" + id + "/payment-schedule"), "ADMIN",
                "{\"schedule\":{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"},\"version\":2}"), "CONTRACT_NOT_ACTIVE");
        expectConflict(send(put("/v1/contracts/" + id + "/fee-overrides"), "ADMIN",
                "{\"feeOverrides\":[],\"version\":2}"), "CONTRACT_NOT_ACTIVE");
        assertThat(contractVersion(id)).isEqualTo(2);

        send(put("/v1/contracts/" + id + "/occupants"), "STAFF",
                "{\"occupants\":[{\"fullName\":\"Trần Văn Bình\"}],\"version\":2}").andExpect(status().isOk());
        send(put("/v1/contracts/" + id + "/residence"), "STAFF",
                "{\"status\":\"REGISTERED\",\"registeredOn\":\"2026-12-04\",\"version\":3}")
           .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NOTICE_GIVEN"));
    }

    @Test void staleVersionIs409() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        expectConflict(send(post("/v1/contracts/" + id + "/notice"), "STAFF", noticeBody("2027-03-31", null, 0)),
                "CONCURRENT_UPDATE");
        assertThat(column(id, "status")).isEqualTo("ACTIVE");

        notice(id, "2027-03-31", null).andExpect(status().isOk());
        expectConflict(send(put("/v1/contracts/" + id + "/notice"), "STAFF", noticeBody("2027-04-30", null, 1)),
                "CONCURRENT_UPDATE");
        expectConflict(send(post("/v1/contracts/" + id + "/notice/cancel"), "STAFF", "{\"version\":1}"),
                "CONCURRENT_UPDATE");
        assertThat(contractVersion(id)).isEqualTo(2);
        assertThat(column(id, "move_out_date")).isEqualTo("2027-03-31");
    }

    @Test void rolesAndMissingFields() throws Exception {
        UUID id = createActive("2026-12-10", "2027-06-30");
        send(post("/v1/contracts/" + id + "/notice"), "TENANT", noticeBody("2027-03-31", null, 1))
           .andExpect(status().isForbidden());
        send(post("/v1/contracts/" + id + "/notice"), "OWNER_VIEWER", noticeBody("2027-03-31", null, 1))
           .andExpect(status().isForbidden());
        send(post("/v1/contracts/" + id + "/notice"), "STAFF", "{\"version\":1}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        send(post("/v1/contracts/" + id + "/notice"), "STAFF", "{\"moveOutDate\":\"2027-03-31\"}")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        send(post("/v1/contracts/" + UUID.randomUUID() + "/notice"), "STAFF", noticeBody("2027-03-31", null, 0))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
        assertThat(contractVersion(id)).isEqualTo(1);

        send(post("/v1/contracts/" + id + "/notice"), "ADMIN", noticeBody("2027-03-31", null, 1))
           .andExpect(status().isOk());
    }
}
