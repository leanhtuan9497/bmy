package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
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

import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;

@AutoConfigureMockMvc
@Import(FirstInvoicePreviewApiTest.FixedClock.class)
class FirstInvoicePreviewApiTest extends IntegrationTestBase {

    /** Hôm nay là 04/12/2026 10:30 giờ Việt Nam (ngày kích hoạt P.401 trong dữ liệu mẫu). */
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

    UUID propertyId;
    UUID unitId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        cleanUp();
        UUID ownerId = UUID.randomUUID();
        propertyId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                propertyId, ownerId);
        unitId = UUID.randomUUID();
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'P.401', 'Phòng 401', 'ROOM', 7000000, true, 0, now(), 't', now(), 't')""",
                unitId, propertyId, ownerId);
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("""
                    {"fullName":"Nguyễn Thị Ánh Tuyết","phone":"0903123456","idNumber":"012345678901",
                     "dateOfBirth":"1990-05-17","nationality":"Việt Nam"}"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(json, "$.id"));
    }

    /** Các lớp test khác xóa {@code tenant}: không để lại hợp đồng trỏ tới khách. */
    @AfterEach void cleanUp() {
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
        jdbc.update("delete from billing_period");
        jdbc.update("delete from property_settings");
    }

    private UUID createDraft(String start, long rent) throws Exception {
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start
                        + "\",\"rentVnd\":" + rent + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private void insertPeriod(String month, String readingDate, String status) {
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, closed_at,
                                            receivable_count, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, ?::date, ?, case when ? = 'CLOSED' then now() end, null, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), propertyId, month, readingDate, status, status);
    }

    private ResultActions preview(UUID id, String query) throws Exception {
        return mvc.perform(get("/v1/contracts/" + id + "/first-invoice-preview" + query)
                .with(TestJwt.withRoles("STAFF")));
    }

    private int drainCount() {
        relay.relayOnce();
        int count = 0;
        while (queue.receive(Duration.ofMillis(500)) != null) {
            count++;
        }
        return count;
    }

    @Test void previewMatchesP401() throws Exception {
        insertPeriod("2026-11", "2026-11-25", "CLOSED");
        // Kỳ 12 mở nhưng chưa chốt: không kéo tháng 1 vào.
        insertPeriod("2026-12", "2026-12-25", "OPEN");
        UUID id = createDraft("2026-12-10", 7_000_000);
        preview(id, "")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.issueDate").value("2026-12-04"))
           .andExpect(jsonPath("$.dueDate").value("2026-12-10"))
           .andExpect(jsonPath("$.totalVnd").value(11_967_742))
           .andExpect(jsonPath("$.lines.length()").value(2))
           .andExpect(jsonPath("$.lines[0].type").value("DEPOSIT"))
           .andExpect(jsonPath("$.lines[0].description").value("Tiền cọc"))
           .andExpect(jsonPath("$.lines[0].quantity").value(1))
           .andExpect(jsonPath("$.lines[0].unitPriceVnd").value(7_000_000))
           .andExpect(jsonPath("$.lines[0].amountVnd").value(7_000_000))
           .andExpect(jsonPath("$.lines[0].periodFrom").doesNotExist())
           .andExpect(jsonPath("$.lines[1].type").value("RENT"))
           .andExpect(jsonPath("$.lines[1].description").value("Tiền thuê 10/12/2026–31/12/2026 (22/31 ngày)"))
           .andExpect(jsonPath("$.lines[1].quantity").value(1))
           .andExpect(jsonPath("$.lines[1].unitPriceVnd").value(7_000_000))
           .andExpect(jsonPath("$.lines[1].amountVnd").value(4_967_742))
           .andExpect(jsonPath("$.lines[1].periodFrom").value("2026-12-10"))
           .andExpect(jsonPath("$.lines[1].periodTo").value("2026-12-31"));
    }

    @Test void activationDateParamAndClosedPeriodOfThisPropertyOnly() throws Exception {
        // Kỳ 11 chốt ở cơ sở khác: không tính.
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status, closed_at,
                                            receivable_count, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, '2026-11', '2026-11-25', 'CLOSED', now(), 3, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), UUID.randomUUID());
        UUID id = createDraft("2026-11-28", 7_000_000);
        preview(id, "?activationDate=2026-11-28")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.issueDate").value("2026-11-28"))
           .andExpect(jsonPath("$.totalVnd").value(7_700_000));
        // Kỳ 11 của chính cơ sở đã chốt: thêm tháng 12.
        insertPeriod("2026-11", "2026-11-25", "CLOSED");
        preview(id, "?activationDate=2026-11-28")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.totalVnd").value(14_700_000))
           .andExpect(jsonPath("$.lines[2].description").value("Tiền thuê 01/12/2026–31/12/2026"));
    }

    @Test void readingDayComesFromPropertySettings() throws Exception {
        // Ngày đọc 27: tháng 1/2027 (hạn 05/01, phát hành 26/12) thuộc kỳ 11 (27/11 ≤ 26/12 < 27/12); kỳ 11 đã chốt
        // nên thu luôn tháng 1. Với ngày đọc mặc định 25 nó thuộc kỳ 12 và không được thu.
        jdbc.update("""
                insert into property_settings (property_id, reading_day, schedule_kind, due_day, rent_timing, issue_day,
                                               version, created_at, created_by, updated_at, updated_by)
                values (?, 27, 'FIXED_DAY', 5, 'PREPAID', 26, 0, now(), 't', now(), 't')""", propertyId);
        insertPeriod("2026-11", "2026-11-27", "CLOSED");
        UUID id = createDraft("2026-12-10", 7_000_000);
        preview(id, "")
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.lines.length()").value(3))
           .andExpect(jsonPath("$.lines[2].description").value("Tiền thuê 01/01/2027–31/01/2027"))
           .andExpect(jsonPath("$.totalVnd").value(18_967_742));
    }

    @Test void previewOfCancelledContractIs409() throws Exception {
        UUID id = createDraft("2026-12-10", 7_000_000);
        mvc.perform(post("/v1/contracts/" + id + "/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        preview(id, "")
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_DRAFT"));
    }

    @Test void previewOfActiveContractIs409() throws Exception {
        UUID id = createDraft("2026-12-10", 7_000_000);
        mvc.perform(post("/v1/contracts/" + id + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        preview(id, "")
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_DRAFT"));
    }

    @Test void previewOfUnknownContractIs404() throws Exception {
        preview(UUID.randomUUID(), "")
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }

    @Test void invalidActivationDateIs400() throws Exception {
        UUID id = createDraft("2026-12-10", 7_000_000);
        preview(id, "?activationDate=04-12-2026").andExpect(status().isBadRequest());
    }

    @Test void previewNeedsAdminOrStaff() throws Exception {
        UUID id = createDraft("2026-12-10", 7_000_000);
        mvc.perform(get("/v1/contracts/" + id + "/first-invoice-preview").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk());
        mvc.perform(get("/v1/contracts/" + id + "/first-invoice-preview").with(TestJwt.withRoles("TENANT")))
           .andExpect(status().isForbidden());
    }

    @Test void previewDoesNotWriteOrPublish() throws Exception {
        insertPeriod("2026-11", "2026-11-25", "CLOSED");
        UUID id = createDraft("2026-12-10", 7_000_000);
        drainCount();
        Map<String, Object> contractBefore = jdbc.queryForMap(
                "select version, updated_at from contract where id = ?", id);
        List<Map<String, Object>> periodsBefore = jdbc.queryForList("select * from billing_period order by id");
        long outboxBefore = jdbc.queryForObject("select count(*) from outbox_event", Long.class);

        preview(id, "").andExpect(status().isOk());
        preview(id, "?activationDate=2026-12-20").andExpect(status().isOk());

        assertThat(jdbc.queryForMap("select version, updated_at from contract where id = ?", id))
                .isEqualTo(contractBefore);
        assertThat(jdbc.queryForList("select * from billing_period order by id")).isEqualTo(periodsBefore);
        assertThat(jdbc.queryForObject("select count(*) from outbox_event", Long.class)).isEqualTo(outboxBefore);
        assertThat(jdbc.queryForObject("select count(*) from billing_period", Long.class)).isEqualTo(1);
        assertThat(drainCount()).isZero();
    }
}
