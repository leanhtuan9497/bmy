package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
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

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;

@AutoConfigureMockMvc
@Import(ContractDraftApiTest.FixedClock.class)
class ContractDraftApiTest extends IntegrationTestBase {

    /** Hôm nay là 04/12/2026 10:30 giờ Việt Nam (thời điểm của dữ liệu mẫu). */
    @TestConfiguration
    static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-04T03:30:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;

    static final String TUYET = """
        {"fullName":"Nguyễn Thị Ánh Tuyết","phone":"0903123456","email":"tuyet@example.com",
         "idNumber":"012345678901","dateOfBirth":"1990-05-17","nationality":"Việt Nam"}""";

    UUID ownerId;
    UUID propertyId;
    UUID unitId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        cleanContracts();
        jdbc.update("delete from fee_rate");
        jdbc.update("delete from fee_item");
        jdbc.update("delete from tenant");
        ownerId = UUID.randomUUID();
        propertyId = insertProperty(ownerId);
        unitId = insertUnit(propertyId, "P.401", "Phòng 401", true);
        tenantId = createTenant(TUYET);
    }

    /** Các lớp test khác xóa {@code tenant}, {@code fee_item}: không để lại hợp đồng trỏ tới chúng. */
    @AfterEach void cleanContracts() {
        jdbc.update("delete from contract");
        jdbc.update("delete from property_settings");
    }

    private UUID insertProperty(UUID owner) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                id, owner);
        return id;
    }

    private UUID insertUnit(UUID property, String code, String name, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 7000000, ?, 0, now(), 't', now(), 't')""",
                id, property, ownerId, code, name, active);
        return id;
    }

    private UUID createTenant(String body) throws Exception {
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private UUID createFee(UUID property, String body) throws Exception {
        String json = mvc.perform(post("/v1/properties/" + property + "/fees").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private static String fixedFee(String name, long price, int quantity) {
        return "{\"name\":\"" + name + "\",\"kind\":\"FIXED\",\"defaultQuantity\":" + quantity
                + ",\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":" + price + "}}";
    }

    /** Thân hợp đồng nháp; {@code extra} bắt đầu bằng dấu phẩy, ví dụ {@code ,"depositVnd":0}. */
    private String draft(String start, long rent, String extra) {
        return draft(unitId, tenantId, start, rent, extra);
    }

    private static String draft(UUID unit, UUID tenant, String start, long rent, String extra) {
        return "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenant + "\",\"startDate\":\"" + start
                + "\",\"rentVnd\":" + rent + extra + "}";
    }

    private ResultActions postDraft(String body) throws Exception {
        return mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private String createDraft(String body) throws Exception {
        return postDraft(body).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private UUID createDraftId(String body) throws Exception {
        return UUID.fromString(JsonPath.read(createDraft(body), "$.id"));
    }

    private ResultActions putDraft(UUID id, String body) throws Exception {
        return mvc.perform(put("/v1/contracts/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions cancel(UUID id, long version) throws Exception {
        return mvc.perform(post("/v1/contracts/" + id + "/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + version + "}"));
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private long contractCount() {
        return jdbc.queryForObject("select count(*) from contract", Long.class);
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

    /** Thân thô (chuỗi JSON) của mọi tin đang có. */
    private List<String> drainRaw() {
        relay.relayOnce();
        List<String> bodies = new ArrayList<>();
        TestQueue.ReceivedMessage msg;
        while ((msg = queue.receive(Duration.ofMillis(500))) != null) {
            bodies.add(msg.body());
        }
        return bodies;
    }

    @Test void createDraftCopiesDefaultScheduleAndDeposit() throws Exception {
        // Cơ sở đặt lịch mặc định riêng: hợp đồng phải chép bộ của cơ sở, không phải hằng số trong mã.
        jdbc.update("""
                insert into property_settings (property_id, reading_day, schedule_kind, due_day, rent_timing, issue_day,
                                               version, created_at, created_by, updated_at, updated_by)
                values (?, 25, 'FIXED_DAY', 10, 'PREPAID', 1, 0, now(), 't', now(), 't')""", propertyId);
        postDraft(draft("2026-12-10", 7_000_000, ""))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.status").value("DRAFT"))
           .andExpect(jsonPath("$.depositVnd").value(7_000_000))
           .andExpect(jsonPath("$.startDate").value("2026-12-10"))
           .andExpect(jsonPath("$.endDate").doesNotExist())
           .andExpect(jsonPath("$.schedule.kind").value("FIXED_DAY"))
           .andExpect(jsonPath("$.schedule.dueDay").value(10))
           .andExpect(jsonPath("$.schedule.timing").value("PREPAID"))
           .andExpect(jsonPath("$.schedule.issueDay").value(1))
           .andExpect(jsonPath("$.scheduleCustomized").value(false))
           .andExpect(jsonPath("$.feesCustomized").value(false))
           .andExpect(jsonPath("$.imported").value(false))
           .andExpect(jsonPath("$.rentPeriods.length()").value(1))
           .andExpect(jsonPath("$.rentPeriods[0].effectiveFrom").value("2026-12-10"))
           .andExpect(jsonPath("$.rentPeriods[0].rentVnd").value(7_000_000))
           .andExpect(jsonPath("$.tenant.id").value(tenantId.toString()))
           .andExpect(jsonPath("$.tenant.fullName").value("Nguyễn Thị Ánh Tuyết"))
           .andExpect(jsonPath("$.tenant.phone").value("0903123456"))
           .andExpect(jsonPath("$.tenant.idNumber").doesNotExist())
           .andExpect(jsonPath("$.unit.id").value(unitId.toString()))
           .andExpect(jsonPath("$.unit.code").value("P.401"))
           .andExpect(jsonPath("$.unit.name").value("Phòng 401"))
           .andExpect(jsonPath("$.propertyId").value(propertyId.toString()))
           .andExpect(jsonPath("$.ownerId").value(ownerId.toString()))
           .andExpect(jsonPath("$.residence.status").value("NOT_REGISTERED"))
           .andExpect(jsonPath("$.occupants.length()").value(0))
           .andExpect(jsonPath("$.version").value(0));
    }

    @Test void createDraftWithoutPropertySettingsUsesBuiltInDefault() throws Exception {
        postDraft(draft("2026-12-10", 7_000_000, ",\"depositVnd\":5000000"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.depositVnd").value(5_000_000))
           .andExpect(jsonPath("$.schedule.kind").value("FIXED_DAY"))
           .andExpect(jsonPath("$.schedule.dueDay").value(5))
           .andExpect(jsonPath("$.schedule.timing").value("PREPAID"))
           .andExpect(jsonPath("$.schedule.issueDay").value(26))
           .andExpect(jsonPath("$.scheduleCustomized").value(false));
    }

    @Test void createDraftPublishesContractUpsertedV0() throws Exception {
        drain();
        String json = createDraft(draft("2026-12-10", 7_000_000, ",\"endDate\":\"2027-12-09\",\"occupants\":["
                + "{\"fullName\":\"Trần Văn Hùng\",\"idNumber\":\"079123456789\",\"relation\":\"Chồng\"},"
                + "{\"fullName\":\"Trần Gia Bảo\",\"relation\":\"Con\"}]"));
        UUID id = UUID.fromString(JsonPath.read(json, "$.id"));
        int version = JsonPath.read(json, "$.version");
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        JsonNode envelope = events.get(0);
        assertThat(envelope.get("type").asString()).isEqualTo("leasing.contract.upserted.v1");
        assertThat(envelope.get("aggregateId").asString()).isEqualTo(id.toString());
        assertThat(envelope.get("aggregateVersion").asLong()).isEqualTo(version).isZero();
        JsonNode payload = envelope.get("payload");
        assertThat(payload.get("contractId").asString()).isEqualTo(id.toString());
        assertThat(payload.get("unitId").asString()).isEqualTo(unitId.toString());
        assertThat(payload.get("propertyId").asString()).isEqualTo(propertyId.toString());
        assertThat(payload.get("ownerId").asString()).isEqualTo(ownerId.toString());
        assertThat(payload.get("status").asString()).isEqualTo("DRAFT");
        assertThat(payload.get("startDate").asString()).isEqualTo("2026-12-10");
        assertThat(payload.get("endDate").asString()).isEqualTo("2027-12-09");
        assertThat(payload.get("moveOutDate").isNull()).isTrue();
        assertThat(payload.get("tenant").get("tenantId").asString()).isEqualTo(tenantId.toString());
        assertThat(payload.get("tenant").get("fullName").asString()).isEqualTo("Nguyễn Thị Ánh Tuyết");
        assertThat(payload.get("tenant").get("phone").asString()).isEqualTo("0903123456");
        assertThat(payload.get("tenant").get("email").asString()).isEqualTo("tuyet@example.com");
        assertThat(payload.get("occupantCount").asInt()).isEqualTo(3);
        assertThat(payload.get("residence").get("status").asString()).isEqualTo("NOT_REGISTERED");
        assertThat(payload.get("residence").get("registeredOn").isNull()).isTrue();
    }

    @Test void customScheduleStartDaySuggestsIssueDay() throws Exception {
        postDraft(draft("2026-12-16", 6_000_000, ",\"schedule\":{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.schedule.kind").value("START_DAY"))
           .andExpect(jsonPath("$.schedule.dueDay").doesNotExist())
           .andExpect(jsonPath("$.schedule.timing").value("PREPAID"))
           .andExpect(jsonPath("$.schedule.issueDay").value(7))
           .andExpect(jsonPath("$.scheduleCustomized").value(true));
        // Gửi đúng bộ mặc định của cơ sở thì không coi là sửa riêng.
        postDraft(draft("2026-12-16", 6_000_000,
                ",\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":5,\"timing\":\"PREPAID\",\"issueDay\":26}"))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.scheduleCustomized").value(false));
    }

    @Test void invalidScheduleIs400() throws Exception {
        postDraft(draft("2026-12-10", 7_000_000,
                ",\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":31,\"timing\":\"PREPAID\",\"issueDay\":26}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("SCHEDULE_INVALID"));
        postDraft(draft("2026-12-10", 7_000_000,
                ",\"schedule\":{\"kind\":\"START_DAY\",\"dueDay\":5,\"timing\":\"POSTPAID\",\"issueDay\":1}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("SCHEDULE_INVALID"));
        postDraft(draft("2026-12-10", 7_000_000, ",\"schedule\":{\"kind\":\"FIXED_DAY\",\"dueDay\":5,"
                + "\"timing\":\"PREPAID\",\"issueDay\":29}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("SCHEDULE_INVALID"));
        postDraft(draft("2026-12-10", 7_000_000, ",\"endDate\":\"2026-12-09\""))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        postDraft(draft("2026-12-10", 0, ""))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(contractCount()).isZero();
    }

    @Test void draftOnInactiveUnitIs409() throws Exception {
        UUID inactive = insertUnit(propertyId, "P.402", "Phòng 402", false);
        postDraft(draft(inactive, tenantId, "2026-12-10", 7_000_000, ""))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_INACTIVE"));
        assertThat(contractCount()).isZero();
    }

    @Test void draftForUnknownUnitIs404() throws Exception {
        postDraft(draft(UUID.randomUUID(), tenantId, "2026-12-10", 7_000_000, ""))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"));
        postDraft(draft(unitId, UUID.randomUUID(), "2026-12-10", 7_000_000, ""))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));
        mvc.perform(get("/v1/contracts/" + UUID.randomUUID()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
        assertThat(contractCount()).isZero();
    }

    @Test void overlappingDraftsAreAllowed() throws Exception {
        createDraft(draft("2026-12-10", 7_000_000, ""));
        createDraft(draft("2026-12-10", 7_000_000, ""));
        assertThat(contractCount()).isEqualTo(2);
    }

    @Test void updateDraftChangesRentPeriodStart() throws Exception {
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, ""));
        drain();
        putDraft(id, draft("2026-12-15", 7_500_000, ",\"version\":0"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.startDate").value("2026-12-15"))
           .andExpect(jsonPath("$.depositVnd").value(7_500_000))
           .andExpect(jsonPath("$.rentPeriods.length()").value(1))
           .andExpect(jsonPath("$.rentPeriods[0].effectiveFrom").value("2026-12-15"))
           .andExpect(jsonPath("$.rentPeriods[0].rentVnd").value(7_500_000))
           .andExpect(jsonPath("$.version").value(1));
        assertThat(jdbc.queryForObject("select count(*) from rent_period where contract_id = ?", Long.class, id))
                .isEqualTo(1);
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(1);
        assertThat(events.get(0).get("payload").get("startDate").asString()).isEqualTo("2026-12-15");
        mvc.perform(get("/v1/contracts/" + id).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.rentPeriods[0].effectiveFrom").value("2026-12-15"))
           .andExpect(jsonPath("$.version").value(1));
    }

    @Test void updateWithStaleVersionIs409() throws Exception {
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, ""));
        putDraft(id, draft("2026-12-15", 7_000_000, ",\"version\":0")).andExpect(status().isOk());
        putDraft(id, draft("2026-12-20", 7_000_000, ",\"version\":0"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        putDraft(id, draft("2026-12-20", 7_000_000, ""))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(contractVersion(id)).isEqualTo(1);
    }

    @Test void updateWithoutChangesPublishesNothing() throws Exception {
        String occupants = ",\"occupants\":[{\"fullName\":\"Trần Văn Hùng\",\"relation\":\"Chồng\"}]";
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, occupants));
        drain();
        putDraft(id, draft("2026-12-10", 7_000_000, occupants + ",\"version\":0"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(0));
        assertThat(drain()).isEmpty();
        assertThat(contractVersion(id)).isZero();
    }

    @Test void occupantChangeAloneBumpsVersionByExactlyOne() throws Exception {
        UUID internet = createFee(propertyId, fixedFee("Internet", 100_000, 1));
        String base = ",\"depositVnd\":7000000";
        String one = ",\"occupants\":[{\"fullName\":\"Trần Văn Hùng\"}]";
        String two = ",\"occupants\":[{\"fullName\":\"Trần Văn Hùng\"},{\"fullName\":\"Trần Gia Bảo\"}]";
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, base + one));
        drain();

        // Chỉ người ở cùng đổi (bảng con): phiên bản tăng đúng 1, một sự kiện.
        putDraft(id, draft("2026-12-10", 7_000_000, base + two + ",\"version\":0"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        assertThat(contractVersion(id)).isEqualTo(1);
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(1);
        assertThat(events.get(0).get("payload").get("occupantCount").asInt()).isEqualTo(3);

        // Chỉ giá thuê đổi (giai đoạn giá là bảng con; cọc gửi rõ nên dòng hợp đồng không đổi).
        putDraft(id, draft("2026-12-10", 7_500_000, base + two + ",\"version\":1"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2));
        assertThat(drain()).singleElement()
                .satisfies(e -> assertThat(e.get("aggregateVersion").asLong()).isEqualTo(2));

        // Thêm ghi đè phí: cờ feesCustomized của hợp đồng đổi cùng lúc, vẫn chỉ tăng 1.
        String excluded = ",\"feeOverrides\":[{\"feeItemId\":\"" + internet + "\",\"mode\":\"EXCLUDED\"}]";
        putDraft(id, draft("2026-12-10", 7_500_000, base + two + excluded + ",\"version\":2"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(3))
           .andExpect(jsonPath("$.feesCustomized").value(true));
        assertThat(drain()).singleElement()
                .satisfies(e -> assertThat(e.get("aggregateVersion").asLong()).isEqualTo(3));

        // Chỉ nội dung ghi đè đổi (bảng con, cùng khoản phí): tăng 1.
        String overridden = ",\"feeOverrides\":[{\"feeItemId\":\"" + internet + "\",\"mode\":\"OVERRIDE\","
                + "\"rates\":[{\"effectiveFrom\":\"2026-12-10\",\"unitPriceVnd\":80000}]}]";
        putDraft(id, draft("2026-12-10", 7_500_000, base + two + overridden + ",\"version\":3"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(4));
        assertThat(drain()).singleElement()
                .satisfies(e -> assertThat(e.get("aggregateVersion").asLong()).isEqualTo(4));
        assertThat(contractVersion(id)).isEqualTo(4);
    }

    @Test void ownAndChildChangesTogetherBumpVersionByExactlyOne() throws Exception {
        UUID internet = createFee(propertyId, fixedFee("Internet", 100_000, 1));
        UUID parking = createFee(propertyId, fixedFee("Gửi xe", 100_000, 0));
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, ""));
        drain();
        // Ngày bắt đầu (cột hợp đồng) và cờ feesCustomized đổi cùng lúc với ghi đè mới (có flush giữa chừng).
        String first = ",\"feeOverrides\":[{\"feeItemId\":\"" + internet + "\",\"mode\":\"EXCLUDED\"}]";
        putDraft(id, draft("2026-12-11", 7_000_000, first + ",\"version\":0"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.feesCustomized").value(true));
        assertThat(contractVersion(id)).isEqualTo(1);
        assertThat(drain()).singleElement()
                .satisfies(e -> assertThat(e.get("aggregateVersion").asLong()).isEqualTo(1));
        // Ngày bắt đầu, người ở cùng, giá, và thay ghi đè cùng khoản phí (xóa rồi chèn lại) một lượt.
        String second = ",\"occupants\":[{\"fullName\":\"Trần Văn Hùng\"}],\"feeOverrides\":["
                + "{\"feeItemId\":\"" + internet + "\",\"mode\":\"OVERRIDE\",\"rates\":"
                + "[{\"effectiveFrom\":\"2026-12-12\",\"unitPriceVnd\":90000}]},"
                + "{\"feeItemId\":\"" + parking + "\",\"mode\":\"OVERRIDE\",\"quantity\":2}]";
        putDraft(id, draft("2026-12-12", 7_200_000, second + ",\"version\":1"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(2))
           .andExpect(jsonPath("$.fees[?(@.name=='Internet')].rate.unitPriceVnd").value(90_000))
           .andExpect(jsonPath("$.fees[?(@.name=='Gửi xe')].quantity").value(2));
        assertThat(contractVersion(id)).isEqualTo(2);
        assertThat(drain()).singleElement()
                .satisfies(e -> assertThat(e.get("aggregateVersion").asLong()).isEqualTo(2));
        // Bỏ hết ghi đè: cờ feesCustomized về false, các dòng ghi đè và đơn giá ghi đè bị xóa.
        putDraft(id, draft("2026-12-12", 7_200_000, ",\"occupants\":[{\"fullName\":\"Trần Văn Hùng\"}]"
                + ",\"feeOverrides\":[],\"version\":2"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(3))
           .andExpect(jsonPath("$.feesCustomized").value(false));
        assertThat(jdbc.queryForObject("select count(*) from contract_fee_override", Long.class)).isZero();
        assertThat(jdbc.queryForObject("select count(*) from fee_rate where contract_fee_override_id is not null",
                Long.class)).isZero();
        assertThat(drain()).singleElement()
                .satisfies(e -> assertThat(e.get("aggregateVersion").asLong()).isEqualTo(3));
    }

    @Test void cancelDraftThenUpdateIs409() throws Exception {
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, ""));
        drain();
        cancel(id, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        cancel(id, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CANCELLED"))
           .andExpect(jsonPath("$.version").value(1));
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(1);
        assertThat(events.get(0).get("payload").get("status").asString()).isEqualTo("CANCELLED");
        putDraft(id, draft("2026-12-15", 7_000_000, ",\"version\":1"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_DRAFT"));
        cancel(id, 1).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_DRAFT"));
        cancel(UUID.randomUUID(), 0).andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
        assertThat(drain()).isEmpty();
        assertThat(contractVersion(id)).isEqualTo(1);
    }

    @Test void feeOverrideOfOtherPropertyIs400() throws Exception {
        UUID otherProperty = insertProperty(ownerId);
        UUID foreign = createFee(otherProperty, fixedFee("Internet", 100_000, 1));
        postDraft(draft("2026-12-10", 7_000_000,
                ",\"feeOverrides\":[{\"feeItemId\":\"" + foreign + "\",\"mode\":\"EXCLUDED\"}]"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FEE_NOT_IN_PROPERTY"));
        postDraft(draft("2026-12-10", 7_000_000,
                ",\"feeOverrides\":[{\"feeItemId\":\"" + UUID.randomUUID() + "\",\"mode\":\"EXCLUDED\"}]"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FEE_NOT_IN_PROPERTY"));

        // Khoản đã ngừng (ngừng từ hôm nay) bị từ chối; khoản ngừng từ ngày mai vẫn ghi đè được (R7).
        UUID endedToday = createFee(propertyId, fixedFee("Gửi xe", 100_000, 0));
        mvc.perform(post("/v1/fees/" + endedToday + "/end").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"endedOn\":\"2026-12-04\",\"version\":0}"))
           .andExpect(status().isOk());
        postDraft(draft("2026-12-10", 7_000_000,
                ",\"feeOverrides\":[{\"feeItemId\":\"" + endedToday + "\",\"mode\":\"EXCLUDED\"}]"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FEE_NOT_IN_PROPERTY"));
        UUID endsTomorrow = createFee(propertyId, fixedFee("Phí dịch vụ", 150_000, 1));
        mvc.perform(post("/v1/fees/" + endsTomorrow + "/end").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"endedOn\":\"2026-12-05\",\"version\":0}"))
           .andExpect(status().isOk());
        postDraft(draft("2026-12-10", 7_000_000,
                ",\"feeOverrides\":[{\"feeItemId\":\"" + endsTomorrow + "\",\"mode\":\"EXCLUDED\"}]"))
           .andExpect(status().isCreated());
        assertThat(contractCount()).isEqualTo(1);
    }

    @Test void invalidFeeOverrideIs400() throws Exception {
        UUID internet = createFee(propertyId, fixedFee("Internet", 100_000, 1));
        UUID water = createFee(propertyId, "{\"name\":\"Nước\",\"kind\":\"METERED_FLAT\",\"meterType\":\"WATER\","
                + "\"rate\":{\"effectiveFrom\":\"2026-01-01\",\"unitPriceVnd\":17000}}");
        String[] invalid = {
            // trùng khoản phí
            "[{\"feeItemId\":\"" + internet + "\",\"mode\":\"EXCLUDED\"},"
                + "{\"feeItemId\":\"" + internet + "\",\"mode\":\"EXCLUDED\"}]",
            // bỏ khoản phí mà còn gửi số lượng
            "[{\"feeItemId\":\"" + internet + "\",\"mode\":\"EXCLUDED\",\"quantity\":2}]",
            // ghi đè không có gì
            "[{\"feeItemId\":\"" + internet + "\",\"mode\":\"OVERRIDE\"}]",
            // số lượng chỉ cho kiểu FIXED
            "[{\"feeItemId\":\"" + water + "\",\"mode\":\"OVERRIDE\",\"quantity\":2}]",
            // hai đơn giá cùng ngày hiệu lực
            "[{\"feeItemId\":\"" + internet + "\",\"mode\":\"OVERRIDE\",\"rates\":["
                + "{\"effectiveFrom\":\"2026-12-10\",\"unitPriceVnd\":1},"
                + "{\"effectiveFrom\":\"2026-12-10\",\"unitPriceVnd\":2}]}]",
        };
        for (String overrides : invalid) {
            postDraft(draft("2026-12-10", 7_000_000, ",\"feeOverrides\":" + overrides))
               .andExpect(status().isBadRequest())
               .andExpect(jsonPath("$.code").value("FEE_OVERRIDE_INVALID"));
        }
        // đơn giá sai kiểu: khoản một giá mà gửi bậc thang
        postDraft(draft("2026-12-10", 7_000_000, ",\"feeOverrides\":[{\"feeItemId\":\"" + water
                + "\",\"mode\":\"OVERRIDE\",\"rates\":[{\"effectiveFrom\":\"2026-12-10\","
                + "\"tiers\":[{\"upTo\":null,\"priceVnd\":1}]}]}]"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FEE_RATE_INVALID"));
        assertThat(contractCount()).isZero();
    }

    @Test void excludedFeeShowsAsExcludedInDetail() throws Exception {
        UUID service = createFee(propertyId, fixedFee("Phí dịch vụ", 150_000, 1));
        UUID parking = createFee(propertyId, fixedFee("Gửi xe", 100_000, 0));
        UUID internet = createFee(propertyId, fixedFee("Internet", 100_000, 1));
        String overrides = ",\"feeOverrides\":["
                + "{\"feeItemId\":\"" + internet + "\",\"mode\":\"EXCLUDED\"},"
                + "{\"feeItemId\":\"" + parking + "\",\"mode\":\"OVERRIDE\",\"quantity\":1,"
                + "\"rates\":[{\"effectiveFrom\":\"2026-12-10\",\"unitPriceVnd\":120000}]}]";
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, overrides));
        mvc.perform(get("/v1/contracts/" + id).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.feesCustomized").value(true))
           .andExpect(jsonPath("$.fees.length()").value(3))
           .andExpect(jsonPath("$.fees[?(@.name=='Internet')].feeItemId").value(internet.toString()))
           .andExpect(jsonPath("$.fees[?(@.name=='Internet')].excluded").value(true))
           .andExpect(jsonPath("$.fees[?(@.name=='Internet')].overridden").value(false))
           .andExpect(jsonPath("$.fees[?(@.name=='Gửi xe')].feeItemId").value(parking.toString()))
           .andExpect(jsonPath("$.fees[?(@.name=='Gửi xe')].excluded").value(false))
           .andExpect(jsonPath("$.fees[?(@.name=='Gửi xe')].overridden").value(true))
           .andExpect(jsonPath("$.fees[?(@.name=='Gửi xe')].quantity").value(1))
           .andExpect(jsonPath("$.fees[?(@.name=='Gửi xe')].rate.unitPriceVnd").value(120_000))
           .andExpect(jsonPath("$.fees[?(@.name=='Gửi xe')].overrideRates.length()").value(1))
           .andExpect(jsonPath("$.fees[?(@.name=='Phí dịch vụ')].feeItemId").value(service.toString()))
           .andExpect(jsonPath("$.fees[?(@.name=='Phí dịch vụ')].excluded").value(false))
           .andExpect(jsonPath("$.fees[?(@.name=='Phí dịch vụ')].overridden").value(false))
           .andExpect(jsonPath("$.fees[?(@.name=='Phí dịch vụ')].quantity").value(1))
           .andExpect(jsonPath("$.fees[?(@.name=='Phí dịch vụ')].rate.unitPriceVnd").value(150_000));
        assertThat(jdbc.queryForObject("select count(*) from fee_rate where contract_fee_override_id is not null",
                Long.class)).isEqualTo(1);
    }

    @Test void listFiltersByStatusAndSearchesTenantName() throws Exception {
        UUID binh = createTenant("{\"fullName\":\"Đặng Văn Bình\",\"phone\":\"0988000111\"}");
        UUID p402 = insertUnit(propertyId, "P.402", "Phòng 402", true);
        createDraft(draft(unitId, tenantId, "2026-12-10", 7_000_000, ""));
        UUID cancelled = createDraftId(draft(p402, tenantId, "2026-12-01", 6_500_000, ""));
        createDraft(draft(p402, binh, "2027-01-01", 6_500_000, ""));
        cancel(cancelled, 0).andExpect(status().isOk());

        mvc.perform(get("/v1/contracts").param("status", "DRAFT").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(2))
           .andExpect(jsonPath("$.page.totalElements").value(2));
        mvc.perform(get("/v1/contracts").param("q", "anh tuyet").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(2))
           .andExpect(jsonPath("$.content[0].tenantName").value("Nguyễn Thị Ánh Tuyết"));
        mvc.perform(get("/v1/contracts").param("q", "BÌNH").param("status", "DRAFT")
                .param("propertyId", propertyId.toString()).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(1))
           .andExpect(jsonPath("$.content[0].tenantName").value("Đặng Văn Bình"))
           .andExpect(jsonPath("$.content[0].unitCode").value("P.402"))
           .andExpect(jsonPath("$.content[0].unitName").value("Phòng 402"))
           .andExpect(jsonPath("$.content[0].status").value("DRAFT"))
           .andExpect(jsonPath("$.content[0].startDate").value("2027-01-01"))
           .andExpect(jsonPath("$.content[0].rentVnd").value(6_500_000))
           .andExpect(jsonPath("$.content[0].depositVnd").value(6_500_000));
        mvc.perform(get("/v1/contracts").param("status", "CANCELLED").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.content.length()").value(1))
           .andExpect(jsonPath("$.content[0].id").value(cancelled.toString()));
        mvc.perform(get("/v1/contracts").param("propertyId", UUID.randomUUID().toString())
                .with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.content.length()").value(0));
        // Mặc định: mọi trạng thái, mới bắt đầu sau lên trước.
        mvc.perform(get("/v1/contracts").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.content.length()").value(3))
           .andExpect(jsonPath("$.content[0].startDate").value("2027-01-01"));
    }

    @Test void otherRolesAre403() throws Exception {
        mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("OWNER_VIEWER"))
                .contentType(APPLICATION_JSON).content(draft("2026-12-10", 7_000_000, "")))
           .andExpect(status().isForbidden());
        mvc.perform(get("/v1/contracts").with(TestJwt.withRoles("TENANT")))
           .andExpect(status().isForbidden());
    }

    @Test void eventsCarryNoIdNumberOrBirthDate() throws Exception {
        drain();
        UUID id = createDraftId(draft("2026-12-10", 7_000_000, ",\"occupants\":["
                + "{\"fullName\":\"Trần Văn Hùng\",\"idNumber\":\"079123456789\",\"relation\":\"Chồng\"}]"));
        putDraft(id, draft("2026-12-11", 7_000_000, ",\"occupants\":["
                + "{\"fullName\":\"Trần Văn Hùng\",\"idNumber\":\"079123456789\",\"relation\":\"Chồng\"}]"
                + ",\"version\":0")).andExpect(status().isOk());
        cancel(id, 1).andExpect(status().isOk());
        List<String> bodies = drainRaw();
        assertThat(bodies).hasSize(3);
        for (String body : bodies) {
            assertThat(body).doesNotContain("012345678901", "079123456789", "1990-05-17", "idNumber",
                    "dateOfBirth", "nationality");
        }
        // Còn trong outbox (dạng jsonb) cũng không có.
        assertThat(jdbc.queryForObject("select count(*) from outbox_event where payload::text like '%012345678901%' "
                + "or payload::text like '%079123456789%' or payload::text like '%1990-05-17%'", Long.class)).isZero();
    }
}
