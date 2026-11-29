package vn.bmy.leasing.controller;

import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class OccupancyApiTest extends IntegrationTestBase {

    // Dùng chung đồng hồ cố định 04/12/2026 của ActivationApiTest (cùng Spring context, đỡ tốn kết nối database):
    // mọi hợp đồng của test bắt đầu từ 05/12/2026 nên kích hoạt được.
    static final String TUYET = """
        {"fullName":"Nguyễn Thị Ánh Tuyết","phone":"0903123456","email":"tuyet@example.com",
         "idNumber":"012345678901"}""";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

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
        unitId = insertUnit("P.401", "Phòng 401", true);
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(TUYET)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(json, "$.id"));
    }

    @AfterEach void cleanUp() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
        jdbc.update("delete from billing_period");
        jdbc.update("delete from property_settings");
    }

    private UUID insertUnit(String code, String name, boolean active) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?, ?, 'ROOM', 7000000, ?, 0, now(), 't', now(), 't')""",
                id, propertyId, ownerId, code, name, active);
        return id;
    }

    private UUID createDraft(String start, String end) throws Exception {
        String body = "{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start
                + "\"" + (end == null ? "" : ",\"endDate\":\"" + end + "\"") + ",\"rentVnd\":7000000}";
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private UUID activeContract(String start, String end) throws Exception {
        UUID id = createDraft(start, end);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        return id;
    }

    private ResultActions query(String path, String from, String to) throws Exception {
        return mvc.perform(get(path).param("from", from).param("to", to).with(TestJwt.withRoles("STAFF")));
    }

    @Test void unitOccupancyReturnsOnlyOverlappingRows() throws Exception {
        UUID first = activeContract("2026-12-05", "2026-12-31");
        UUID second = activeContract("2027-01-01", "2027-03-31");
        activeContract("2027-04-01", "2027-06-30");

        query("/v1/units/" + unitId + "/occupancy", "2026-12-20", "2027-01-15")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[0].sourceType").value("CONTRACT"))
           .andExpect(jsonPath("$[0].contractId").value(first.toString()))
           .andExpect(jsonPath("$[0].from").value("2026-12-05"))
           .andExpect(jsonPath("$[0].to").value("2026-12-31"))
           .andExpect(jsonPath("$[0].tenantName").value("Nguyễn Thị Ánh Tuyết"))
           .andExpect(jsonPath("$[0].status").value("ACTIVE"))
           .andExpect(jsonPath("$[1].contractId").value(second.toString()))
           .andExpect(jsonPath("$[1].to").value("2027-03-31"));
        // Chạm đúng ngày cuối vẫn là chồng; ngày sau ngày cuối thì không.
        query("/v1/units/" + unitId + "/occupancy", "2026-12-31", "2026-12-31")
           .andExpect(jsonPath("$.length()").value(1));
        query("/v1/units/" + unitId + "/occupancy", "2027-07-01", "2027-07-31")
           .andExpect(jsonPath("$.length()").value(0));
    }

    @Test void openEndedContractHasNullTo() throws Exception {
        activeContract("2026-12-05", null);
        query("/v1/units/" + unitId + "/occupancy", "2027-04-01", "2027-04-30")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].from").value("2026-12-05"))
           .andExpect(jsonPath("$[0].to").doesNotExist());
    }

    @Test void propertyOccupancyListsEmptyUnitsToo() throws Exception {
        UUID empty = insertUnit("P.402", "Phòng 402", true);
        insertUnit("P.403", "Phòng 403", false);
        UUID contract = activeContract("2026-12-05", "2027-03-31");

        query("/v1/properties/" + propertyId + "/occupancy", "2027-01-01", "2027-01-31")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[0].unitId").value(unitId.toString()))
           .andExpect(jsonPath("$[0].code").value("P.401"))
           .andExpect(jsonPath("$[0].occupancy.length()").value(1))
           .andExpect(jsonPath("$[0].occupancy[0].contractId").value(contract.toString()))
           .andExpect(jsonPath("$[1].unitId").value(empty.toString()))
           .andExpect(jsonPath("$[1].occupancy.length()").value(0));
        query("/v1/properties/" + UUID.randomUUID() + "/occupancy", "2027-01-01", "2027-01-31")
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
    }

    @Test void availabilityReportsConflictAndFreeFrom() throws Exception {
        activeContract("2026-12-05", "2027-02-28");
        query("/v1/units/" + unitId + "/availability", "2027-02-20", "2027-03-20")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.available").value(false))
           .andExpect(jsonPath("$.conflicts.length()").value(1))
           .andExpect(jsonPath("$.conflicts[0].from").value("2026-12-05"))
           .andExpect(jsonPath("$.conflicts[0].to").value("2027-02-28"))
           .andExpect(jsonPath("$.freeFrom").value("2027-03-01"));
        // Không có "to": hỏi không thời hạn.
        mvc.perform(get("/v1/units/" + unitId + "/availability").param("from", "2027-02-20")
                .with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.available").value(false))
           .andExpect(jsonPath("$.freeFrom").value("2027-03-01"));
        // Hợp đồng không thời hạn nối tiếp: không có ngày trống.
        activeContract("2027-03-01", null);
        query("/v1/units/" + unitId + "/availability", "2027-02-20", "2027-03-20")
           .andExpect(jsonPath("$.conflicts.length()").value(2))
           .andExpect(jsonPath("$.freeFrom").doesNotExist());
    }

    @Test void availabilityIsTrueForBackToBack() throws Exception {
        activeContract("2026-12-05", "2027-02-28");
        query("/v1/units/" + unitId + "/availability", "2027-03-01", "2027-03-31")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.available").value(true))
           .andExpect(jsonPath("$.conflicts.length()").value(0))
           .andExpect(jsonPath("$.freeFrom").value("2027-03-01"));
        query("/v1/units/" + UUID.randomUUID() + "/availability", "2027-03-01", "2027-03-31")
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"));
    }

    @Test void draftContractsDoNotOccupy() throws Exception {
        createDraft("2026-12-05", "2027-02-28");
        query("/v1/units/" + unitId + "/occupancy", "2026-12-05", "2027-02-28")
           .andExpect(jsonPath("$.length()").value(0));
        query("/v1/units/" + unitId + "/availability", "2026-12-05", "2027-02-28")
           .andExpect(jsonPath("$.available").value(true));
    }

    @Test void rangeOver24MonthsIs400() throws Exception {
        query("/v1/units/" + unitId + "/occupancy", "2026-01-01", "2028-06-01")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RANGE_TOO_LONG"));
        query("/v1/properties/" + propertyId + "/occupancy", "2026-01-01", "2028-06-01")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RANGE_TOO_LONG"));
        query("/v1/units/" + unitId + "/occupancy", "2026-01-01", "2027-12-31").andExpect(status().isOk());
        query("/v1/units/" + unitId + "/occupancy", "2027-03-31", "2027-03-01")
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
}
