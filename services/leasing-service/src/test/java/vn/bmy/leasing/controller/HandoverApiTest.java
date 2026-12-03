package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

/**
 * Biên bản bàn giao (kế hoạch 2d, việc 3; 8.1 bước 4, 8.5 bước 2, Q-13, Q-48): hạng mục chép từ bản sao đồ đạc của
 * phòng, sửa khi nháp, khóa bằng ghi chú, phụ lục, so sánh nhận và trả. Hôm nay là 04/12/2026
 * ({@link ActivationApiTest.FixedClock}).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class HandoverApiTest extends IntegrationTestBase {

    static final String ITEMS_OF_UNIT = """
        [{"name":"Giường đôi","quantity":1,"condition":"Mới"},
         {"name":"Tủ lạnh","quantity":1,"condition":"Tốt"},
         {"name":"Điều hòa","quantity":2,"condition":null}]""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID unitId;
    UUID contractId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        UUID property = data.property("Tòa Bình Minh", true);
        unitId = data.unit(property, "P.201");
        UUID tenant = data.tenant("Nguyễn Thị Ánh Tuyết", "0903123456");
        contractId = data.activeContract(unitId, tenant, "2026-05-01");
        putUnitItems(unitId, ITEMS_OF_UNIT);
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
        jdbc.update("delete from unit_items_copy");
    }

    private void putUnitItems(UUID unit, String itemsJson) {
        jdbc.update("""
                insert into unit_items_copy (unit_id, items, version, created_at, created_by, updated_at, updated_by)
                values (?, ?::jsonb, 1, now(), 't', now(), 't')""", unit, itemsJson);
    }

    private ResultActions create(UUID contract, String kind, String performedOn) throws Exception {
        String body = "{\"kind\":\"" + kind + "\"" + (performedOn == null ? "" : ",\"performedOn\":\"" + performedOn + "\"")
                + "}";
        return mvc.perform(post("/v1/contracts/" + contract + "/handovers").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private String createOk(String kind) throws Exception {
        String json = create(contractId, kind, "2026-12-01").andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private ResultActions edit(String id, String itemsJson, long version) throws Exception {
        return mvc.perform(put("/v1/handovers/" + id).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"performedOn\":\"2026-12-01\",\"notes\":\"Ghi chú\",\"items\":" + itemsJson + ",\"version\":"
                        + version + "}"));
    }

    private ResultActions lock(String id, String note, long version) throws Exception {
        String body = "{" + (note == null ? "" : "\"lockNote\":\"" + note + "\",") + "\"version\":" + version + "}";
        return mvc.perform(post("/v1/handovers/" + id + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions appendix(String id) throws Exception {
        return mvc.perform(post("/v1/handovers/" + id + "/appendices").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"performedOn\":\"2026-12-03\"}"));
    }

    private void giveNotice() throws Exception {
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contractId);
        mvc.perform(post("/v1/contracts/" + contractId + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"moveOutDate\":\"2026-12-31\",\"version\":" + version + "}")).andExpect(status().isOk());
    }

    private static void expectConflict(ResultActions result, String code) throws Exception {
        result.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(code));
    }

    private static void expectBadRequest(ResultActions result, String code) throws Exception {
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(code));
    }

    private static String item(String area, String name, int quantity, String condition) {
        return "{\"area\":" + (area == null ? "null" : "\"" + area + "\"") + ",\"name\":\"" + name + "\",\"quantity\":"
                + quantity + ",\"condition\":" + (condition == null ? "null" : "\"" + condition + "\"") + "}";
    }

    private long handoverVersion(String id) {
        return jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class, id);
    }

    // ---- Tạo ----

    @Test void checkInCopiesItemsFromUnitCopy() throws Exception {
        long events = data.count("select count(*) from outbox_event");
        create(contractId, "CHECK_IN", "2026-12-01")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.contractId").value(contractId.toString()))
           .andExpect(jsonPath("$.kind").value("CHECK_IN"))
           .andExpect(jsonPath("$.status").value("DRAFT"))
           .andExpect(jsonPath("$.parentId").doesNotExist())
           .andExpect(jsonPath("$.performedOn").value("2026-12-01"))
           .andExpect(jsonPath("$.version").value(0))
           .andExpect(jsonPath("$.items.length()").value(3))
           .andExpect(jsonPath("$.items[0].name").value("Giường đôi"))
           .andExpect(jsonPath("$.items[0].quantity").value(1))
           .andExpect(jsonPath("$.items[0].condition").value("Mới"))
           .andExpect(jsonPath("$.items[1].name").value("Tủ lạnh"))
           .andExpect(jsonPath("$.items[2].name").value("Điều hòa"))
           .andExpect(jsonPath("$.items[2].quantity").value(2))
           .andExpect(jsonPath("$.items[2].condition").doesNotExist())
           .andExpect(jsonPath("$.appendices.length()").value(0));

        assertThat(jdbc.queryForObject("select name from handover_item where position = 0", String.class))
                .isEqualTo("Giường đôi");
        assertThat(data.count("select count(*) from outbox_event")).isEqualTo(events);
    }

    @Test void performedOnDefaultsToTodayAndEmptyWhenUnitHasNoItems() throws Exception {
        jdbc.update("delete from unit_items_copy");

        create(contractId, "CHECK_IN", null)
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.performedOn").value("2026-12-04"))
           .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test void performedOnInFutureIs400() throws Exception {
        expectBadRequest(create(contractId, "CHECK_IN", "2026-12-05"), "VALIDATION_FAILED");
        assertThat(data.count("select count(*) from handover")).isZero();
    }

    @Test void secondMainCheckInIs409() throws Exception {
        createOk("CHECK_IN");

        expectConflict(create(contractId, "CHECK_IN", "2026-12-02"), "HANDOVER_EXISTS");
        assertThat(data.count("select count(*) from handover")).isEqualTo(1);
    }

    @Test void checkOutRequiresNoticeGiven() throws Exception {
        expectConflict(create(contractId, "CHECK_OUT", "2026-12-04"), "CONTRACT_NOT_NOTICE_GIVEN");

        giveNotice();
        create(contractId, "CHECK_OUT", "2026-12-04").andExpect(status().isCreated())
           .andExpect(jsonPath("$.kind").value("CHECK_OUT"));
        expectConflict(create(contractId, "CHECK_OUT", "2026-12-04"), "HANDOVER_EXISTS");
    }

    @Test void checkInIsPossibleAfterNotice() throws Exception {
        giveNotice();

        create(contractId, "CHECK_IN", "2026-12-01").andExpect(status().isCreated());
    }

    @Test void checkOutCopiesItemsFromLockedCheckIn() throws Exception {
        String checkIn = createOk("CHECK_IN");
        edit(checkIn, "[" + item("Phòng ngủ", "Giường đôi", 1, "Trầy nhẹ") + "," + item(null, "Quạt", 3, "Tốt") + "]", 0)
           .andExpect(status().isOk());
        lock(checkIn, "Khách không ký", 1).andExpect(status().isOk());
        giveNotice();

        create(contractId, "CHECK_OUT", "2026-12-04")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.items.length()").value(2))
           .andExpect(jsonPath("$.items[0].area").value("Phòng ngủ"))
           .andExpect(jsonPath("$.items[0].name").value("Giường đôi"))
           .andExpect(jsonPath("$.items[0].condition").value("Trầy nhẹ"))
           .andExpect(jsonPath("$.items[1].name").value("Quạt"))
           .andExpect(jsonPath("$.items[1].quantity").value(3));
    }

    @Test void checkOutCopiesFromUnitCopyWhenCheckInIsNotLocked() throws Exception {
        String checkIn = createOk("CHECK_IN");
        edit(checkIn, "[" + item(null, "Quạt", 3, "Tốt") + "]", 0).andExpect(status().isOk());
        giveNotice();

        create(contractId, "CHECK_OUT", "2026-12-04")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.items.length()").value(3))
           .andExpect(jsonPath("$.items[0].name").value("Giường đôi"));
    }

    @Test void handoverOnDraftContractIs409() throws Exception {
        UUID unit2 = data.unit(jdbc.queryForObject("select property_id from unit_copy where id = ?", UUID.class,
                unitId), "P.202");
        UUID tenant2 = data.tenant("Lê Văn Hùng", "0903000102");
        UUID draft = data.draft(unit2, tenant2, "2026-12-10");

        expectConflict(create(draft, "CHECK_IN", "2026-12-01"), "CONTRACT_NOT_ACTIVE");
        expectConflict(create(draft, "CHECK_OUT", "2026-12-01"), "CONTRACT_NOT_ACTIVE");
        for (String state : new String[] {"CANCELLED", "DEPOSIT_PENDING", "ENDED"}) {
            // contract_ended_on_ck (V19): ended_on có đúng khi ENDED.
            jdbc.update("update contract set status = ?, ended_on = case when ? = 'ENDED' then date '2026-12-01' end "
                    + "where id = ?", state, state, draft);
            expectConflict(create(draft, "CHECK_IN", "2026-12-01"), "CONTRACT_NOT_ACTIVE");
        }
        assertThat(data.count("select count(*) from handover")).isZero();
    }

    @Test void handoverOfUnknownContractIs404() throws Exception {
        create(UUID.randomUUID(), "CHECK_IN", null).andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }

    // ---- Sửa ----

    @Test void editReplacesItemsWhileDraft() throws Exception {
        String id = createOk("CHECK_IN");

        edit(id, "[" + item("Bếp", "Bếp từ", 1, "Mới") + "," + item("Bếp", "Nồi cơm điện", 2, null) + "]", 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.notes").value("Ghi chú"))
           .andExpect(jsonPath("$.items.length()").value(2))
           .andExpect(jsonPath("$.items[0].area").value("Bếp"))
           .andExpect(jsonPath("$.items[0].name").value("Bếp từ"))
           .andExpect(jsonPath("$.items[1].name").value("Nồi cơm điện"))
           .andExpect(jsonPath("$.items[1].quantity").value(2));
        assertThat(data.count("select count(*) from handover_item")).isEqualTo(2);

        // Không đổi gì: 200, không ghi, phiên bản giữ nguyên.
        edit(id, "[" + item("Bếp", "Bếp từ", 1, "Mới") + "," + item("Bếp", "Nồi cơm điện", 2, null) + "]", 1)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(1));
        assertThat(handoverVersion(id)).isEqualTo(1);

        // Danh sách rỗng được.
        edit(id, "[]", 1).andExpect(status().isOk()).andExpect(jsonPath("$.version").value(2))
           .andExpect(jsonPath("$.items.length()").value(0));
        assertThat(data.count("select count(*) from handover_item")).isZero();
    }

    @Test void editValidatesItemsAndDate() throws Exception {
        String id = createOk("CHECK_IN");

        expectBadRequest(edit(id, "[" + item(null, "  ", 1, null) + "]", 0), "VALIDATION_FAILED");
        expectBadRequest(edit(id, "[" + item(null, "Quạt", -1, null) + "]", 0), "VALIDATION_FAILED");
        String many = IntStream.range(0, 201).mapToObj(i -> item(null, "Món " + i, 1, null))
                .collect(Collectors.joining(",", "[", "]"));
        expectBadRequest(edit(id, many, 0), "VALIDATION_FAILED");
        mvc.perform(put("/v1/handovers/" + id).with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"performedOn\":\"2026-12-05\",\"items\":[],\"version\":0}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        assertThat(handoverVersion(id)).isZero();
        assertThat(data.count("select count(*) from handover_item")).isEqualTo(3);
    }

    @Test void staleVersionIs409() throws Exception {
        String id = createOk("CHECK_IN");

        expectConflict(edit(id, "[]", 5), "CONCURRENT_UPDATE");
        expectConflict(lock(id, "Khách không ký", 5), "CONCURRENT_UPDATE");
        assertThat(data.count("select count(*) from handover_item")).isEqualTo(3);
    }

    @Test void unknownHandoverIs404() throws Exception {
        edit(UUID.randomUUID().toString(), "[]", 0).andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("HANDOVER_NOT_FOUND"));
        mvc.perform(get("/v1/handovers/" + UUID.randomUUID()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("HANDOVER_NOT_FOUND"));
    }

    // ---- Khóa ----

    @Test void lockNeedsSignatureOrNote() throws Exception {
        String id = createOk("CHECK_IN");

        expectBadRequest(lock(id, null, 0), "HANDOVER_LOCK_NOTE_REQUIRED");
        expectBadRequest(lock(id, "   ", 0), "HANDOVER_LOCK_NOTE_REQUIRED");
        assertThat(jdbc.queryForObject("select status from handover where id = ?::uuid", String.class, id))
                .isEqualTo("DRAFT");

        lock(id, "Khách không ký", 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("LOCKED"))
           .andExpect(jsonPath("$.lockNote").value("Khách không ký"))
           .andExpect(jsonPath("$.lockedAt").isNotEmpty())
           .andExpect(jsonPath("$.lockedBy").isNotEmpty())
           .andExpect(jsonPath("$.version").value(1));

        // Ràng buộc của bảng: khóa mà không có chữ ký hay ghi chú bị chặn dù ghi thẳng.
        String other = jdbc.queryForObject("select id::text from handover limit 1", String.class);
        assertThat(other).isEqualTo(id);
        UUID second = UUID.randomUUID();
        assertThatThrownBy(() -> jdbc.update("""
                insert into handover (id, contract_id, kind, status, performed_on, locked_at, version,
                                      created_at, created_by, updated_at, updated_by)
                values (?, ?, 'CHECK_OUT', 'LOCKED', current_date, now(), 0, now(), 't', now(), 't')""",
                second, contractId)).hasMessageContaining("handover_lock_ck");
    }

    @Test void lockedHandoverCannotBeEdited() throws Exception {
        String id = createOk("CHECK_IN");
        lock(id, "Khách không ký", 0).andExpect(status().isOk());

        expectConflict(edit(id, "[]", 1), "HANDOVER_LOCKED");
        expectConflict(lock(id, "Lần hai", 1), "HANDOVER_LOCKED");
        assertThat(data.count("select count(*) from handover_item")).isEqualTo(3);
    }

    // ---- Phụ lục ----

    @Test void appendixOnlyOnLockedMain() throws Exception {
        String main = createOk("CHECK_IN");

        expectConflict(appendix(main), "HANDOVER_NOT_LOCKED");
        lock(main, "Khách không ký", 0).andExpect(status().isOk());

        String json = appendix(main).andExpect(status().isCreated())
           .andExpect(jsonPath("$.parentId").value(main))
           .andExpect(jsonPath("$.kind").value("CHECK_IN"))
           .andExpect(jsonPath("$.status").value("DRAFT"))
           .andExpect(jsonPath("$.performedOn").value("2026-12-03"))
           .andExpect(jsonPath("$.items.length()").value(0))
           .andReturn().getResponse().getContentAsString();
        String appendixId = JsonPath.read(json, "$.id");

        // Phụ lục của phụ lục không có; phụ lục sửa và khóa được như biên bản nháp; có thể lập thêm phụ lục.
        expectBadRequest(appendix(appendixId), "VALIDATION_FAILED");
        edit(appendixId, "[" + item("Phòng khách", "Rèm cửa", 1, "Mới") + "]", 0).andExpect(status().isOk());
        lock(appendixId, "Khách không ký", 1).andExpect(status().isOk());
        appendix(main).andExpect(status().isCreated());

        // Biên bản chính đã khóa vẫn nguyên; GET trả kèm phụ lục.
        mvc.perform(get("/v1/handovers/" + main).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("LOCKED"))
           .andExpect(jsonPath("$.items.length()").value(3))
           .andExpect(jsonPath("$.appendices.length()").value(2))
           .andExpect(jsonPath("$.appendices[0].items[0].name").value("Rèm cửa"));
        mvc.perform(get("/v1/contracts/" + contractId + "/handovers").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].id").value(main))
           .andExpect(jsonPath("$[0].appendices.length()").value(2));
    }

    @Test void appendixAndReadsWorkOnEndedContract() throws Exception {
        String main = createOk("CHECK_IN");
        lock(main, "Khách không ký", 0).andExpect(status().isOk());
        jdbc.update("update contract set status = 'ENDED', ended_on = '2026-12-01' where id = ?", contractId);

        appendix(main).andExpect(status().isCreated());
        mvc.perform(get("/v1/contracts/" + contractId + "/handovers").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
    }

    // ---- So sánh ----

    @Test void compareShowsChangedAndMissingItems() throws Exception {
        String checkIn = createOk("CHECK_IN");
        lock(checkIn, "Khách không ký", 0).andExpect(status().isOk());
        giveNotice();
        String checkOut = JsonPath.read(create(contractId, "CHECK_OUT", "2026-12-04").andReturn().getResponse()
                .getContentAsString(), "$.id");
        edit(checkOut, "[" + item(null, "giường đôi ", 1, "Trầy xước") + "," + item(null, "Điều hòa", 2, null) + ","
                + item(null, "Bàn học", 1, "Tốt") + "]", 0).andExpect(status().isOk());

        mvc.perform(get("/v1/contracts/" + contractId + "/handovers/compare").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.checkInId").value(checkIn))
           .andExpect(jsonPath("$.checkOutId").value(checkOut))
           .andExpect(jsonPath("$.items.length()").value(4))
           .andExpect(jsonPath("$.items[0].name").value("Giường đôi"))
           .andExpect(jsonPath("$.items[0].presence").value("BOTH"))
           .andExpect(jsonPath("$.items[0].changed").value(true))
           .andExpect(jsonPath("$.items[0].checkIn.condition").value("Mới"))
           .andExpect(jsonPath("$.items[0].checkOut.condition").value("Trầy xước"))
           .andExpect(jsonPath("$.items[1].name").value("Tủ lạnh"))
           .andExpect(jsonPath("$.items[1].presence").value("CHECK_IN_ONLY"))
           .andExpect(jsonPath("$.items[1].checkOut").doesNotExist())
           .andExpect(jsonPath("$.items[2].name").value("Điều hòa"))
           .andExpect(jsonPath("$.items[2].presence").value("BOTH"))
           .andExpect(jsonPath("$.items[2].changed").value(false))
           .andExpect(jsonPath("$.items[3].name").value("Bàn học"))
           .andExpect(jsonPath("$.items[3].presence").value("CHECK_OUT_ONLY"))
           .andExpect(jsonPath("$.items[3].checkIn").doesNotExist())
           .andExpect(jsonPath("$.items[3].checkOut.quantity").value(1));
    }

    @Test void compareWithOnlyCheckInIsOneSidedAndWithNoneIs404() throws Exception {
        mvc.perform(get("/v1/contracts/" + contractId + "/handovers/compare").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("HANDOVER_NOT_FOUND"));

        String checkIn = createOk("CHECK_IN");
        mvc.perform(get("/v1/contracts/" + contractId + "/handovers/compare").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.checkInId").value(checkIn))
           .andExpect(jsonPath("$.checkOutId").doesNotExist())
           .andExpect(jsonPath("$.items.length()").value(3))
           .andExpect(jsonPath("$.items[0].presence").value("CHECK_IN_ONLY"))
           .andExpect(jsonPath("$.items[0].changed").value(false));
    }

    // ---- Quyền ----

    @Test void onlyAdminAndStaffMayUseHandovers() throws Exception {
        for (String role : new String[] {"TENANT", "OWNER_VIEWER"}) {
            mvc.perform(post("/v1/contracts/" + contractId + "/handovers").with(TestJwt.withRoles(role))
                    .contentType(APPLICATION_JSON).content("{\"kind\":\"CHECK_IN\"}"))
               .andExpect(status().isForbidden());
            mvc.perform(get("/v1/contracts/" + contractId + "/handovers").with(TestJwt.withRoles(role)))
               .andExpect(status().isForbidden());
        }
        mvc.perform(post("/v1/contracts/" + contractId + "/handovers").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"kind\":\"CHECK_IN\"}")).andExpect(status().isCreated());
    }

    // ---- Biên bản nhận phòng bổ sung của hợp đồng nhập (kế hoạch 2e, việc 3; Q-33) ----

    /** Hợp đồng nhập trên phòng P.202 (bắt đầu 01/06/2026, trả đến 30/11), đồng hồ điện chỉ số mở đầu 3.906. */
    private record Imported(UUID contractId, UUID meterId) {
    }

    private Imported imported() throws Exception {
        UUID property = data.property("Tòa nhập", true);
        UUID unit = data.unit(property, "P.202");
        putUnitItems(unit, ITEMS_OF_UNIT);
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID tenant = data.tenant("Phạm Quốc Bảo", "0903000202");
        UUID contract = data.importContract(unit, tenant, "2026-06-01", "2027-05-31", 6_000_000, "2026-11-30", null,
                "[" + PeriodTestData.openingReading(meter, 3906, "2026-11-25") + "]", null);
        return new Imported(contract, meter);
    }

    private ResultActions createWithNotes(UUID contract, String performedOn, String notes) throws Exception {
        String body = "{\"kind\":\"CHECK_IN\",\"performedOn\":\"" + performedOn + "\""
                + (notes == null ? "" : ",\"notes\":\"" + notes + "\"") + "}";
        return mvc.perform(post("/v1/contracts/" + contract + "/handovers").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    @Test void supplementaryCheckInIsMarkedAndNeedsNote() throws Exception {
        Imported imported = imported();
        expectBadRequest(createWithNotes(imported.contractId(), "2026-12-02", null), "SUPPLEMENTARY_NOTE_REQUIRED");
        expectBadRequest(createWithNotes(imported.contractId(), "2026-12-02", "  "), "SUPPLEMENTARY_NOTE_REQUIRED");
        expectBadRequest(createWithNotes(imported.contractId(), "2026-12-05", "Lập bổ sung"), "VALIDATION_FAILED");
        assertThat(data.count("select count(*) from handover")).isZero();

        String json = createWithNotes(imported.contractId(), "2026-12-02", "Lập bổ sung sau khi nhập hợp đồng")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("CHECK_IN"))
                .andExpect(jsonPath("$.supplementary").value(true))
                .andExpect(jsonPath("$.performedOn").value("2026-12-02"))
                .andExpect(jsonPath("$.notes").value("Lập bổ sung sau khi nhập hợp đồng"))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.readings").isEmpty())
                .andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(json, "$.id");

        // Sửa bỏ ghi chú: 400, không ghi; giữ ghi chú thì sửa, khóa như biên bản thường.
        expectBadRequest(mvc.perform(put("/v1/handovers/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"performedOn\":\"2026-12-02\",\"notes\":\" \",\"items\":[],"
                        + "\"version\":0}")), "SUPPLEMENTARY_NOTE_REQUIRED");
        assertThat(handoverVersion(id)).isZero();
        edit(id, "[" + item("Phòng ngủ", "Giường đôi", 1, "Cũ") + "]", 0).andExpect(status().isOk())
           .andExpect(jsonPath("$.supplementary").value(true));
        lock(id, "Khách không ký", handoverVersion(id)).andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("LOCKED"));
        appendix(id).andExpect(status().isCreated()).andExpect(jsonPath("$.supplementary").value(false));
    }

    @Test void supplementaryCheckInRejectsReadings() throws Exception {
        Imported imported = imported();
        String id = JsonPath.read(createWithNotes(imported.contractId(), "2026-12-02", "Lập bổ sung")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");

        expectConflict(mvc.perform(put("/v1/handovers/" + id + "/readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + imported.meterId() + "\",\"value\":4000}],\"version\":0}"))
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString(
                        "sửa ở màn Nhập hợp đồng, chỉ quản trị"))),
                "HANDOVER_SUPPLEMENTARY_NO_READINGS");
        assertThat(handoverVersion(id)).isZero();
        // Chỉ số mở đầu (lần đọc nhận phòng) giữ nguyên, vẫn không gắn biên bản nào.
        assertThat(jdbc.queryForMap("select value, handover_id from meter_reading where contract_id = ? and kind ="
                + " 'MOVE_IN'", imported.contractId())).containsEntry("value", 3906L).containsEntry("handover_id", null);
    }

    @Test void regularContractCheckInIsNotSupplementary() throws Exception {
        create(contractId, "CHECK_IN", "2026-12-01")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.supplementary").value(false))
           .andExpect(jsonPath("$.notes").doesNotExist());
        // Ghi chú lúc lập của hợp đồng thường được giữ, không bắt buộc.
        jdbc.update("delete from handover");
        createWithNotes(contractId, "2026-12-01", "Khách nhận phòng buổi tối")
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.supplementary").value(false))
           .andExpect(jsonPath("$.notes").value("Khách nhận phòng buổi tối"));
    }

    /**
     * Đợt sửa cuối kế hoạch 2e: sửa biên bản nạp dòng biên bản lần đầu bằng truy vấn có khóa ({@code for update}), đúng
     * thứ tự chung biên bản → hợp đồng, nên không còn chết khóa với hủy hợp đồng nhập (khóa biên bản rồi hợp đồng). Giữ
     * khóa dòng biên bản ở kết nối khác, gửi một lần sửa <b>không đổi gì</b> (bản cũ nạp không khóa và không ghi nên
     * trả ngay): yêu cầu phải chờ khóa đó, và dòng hợp đồng vẫn khóa được ngay ({@code nowait}) trong lúc nó chờ.
     */
    @Test void updateLoadsTheHandoverWithItsRowLockFirst() throws Exception {
        String id = createOk("CHECK_IN");
        String items = "[" + item(null, "Giường đôi", 1, "Mới") + "]";
        edit(id, items, 0).andExpect(status().isOk());
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newSingleThreadExecutor();
        try (java.sql.Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var st = holder.createStatement()) {
                st.execute("select id from handover where id = '" + id + "' for update");
            }
            java.util.concurrent.Future<Integer> running = pool.submit(() -> edit(id, items, 1).andReturn().getResponse()
                    .getStatus());
            assertThatThrownBy(() -> running.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS))
                    .as("sửa biên bản phải chờ khóa dòng biên bản")
                    .isInstanceOf(java.util.concurrent.TimeoutException.class);
            try (var st = holder.createStatement()) {
                st.execute("select id from contract where id = '" + contractId + "' for update nowait");
            }
            holder.commit();
            assertThat(running.get(30, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(200);
        } finally {
            pool.shutdownNow();
        }
        assertThat(handoverVersion(id)).isEqualTo(1);
    }
}
