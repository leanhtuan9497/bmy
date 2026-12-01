package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.hamcrest.Matchers;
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
import vn.bmy.events.RoutingKeys;

/**
 * Nhập một hợp đồng đang chạy (kế hoạch 2e, việc 2; 8.1b, Q-09, Q-31, Q-33, Q-39). Hôm nay 04/12/2026 (đồng hồ của
 * {@link ActivationApiTest}, cùng Spring context).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class ContractImportApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID propertyId;
    UUID unitId;
    UUID tenantId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        cleanUp();
        propertyId = data.property("Tòa Bình Minh", true);
        unitId = data.unit(propertyId, "P.202");
        tenantId = data.tenant("Phạm Quốc Bảo", "0903000202");
    }

    @AfterEach void cleanUp() {
        new PeriodTestData(mvc, jdbc).cleanUp();
    }

    /** Thân nhập tối thiểu; các phần {@code extra} (JSON, đã có dấu phẩy đầu) chèn thêm vào cuối. */
    private String body(UUID unit, String start, String end, long rent, String openingBalance, String readings,
            String extra) {
        return "{\"unitId\":\"" + unit + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"" + start + "\""
                + (end == null ? "" : ",\"endDate\":\"" + end + "\"")
                + ",\"rentPeriods\":[{\"effectiveFrom\":\"" + start + "\",\"rentVnd\":" + rent + "}]"
                + ",\"openingBalance\":" + openingBalance
                + (readings == null ? "" : ",\"openingReadings\":" + readings)
                + (extra == null ? "" : extra) + "}";
    }

    private static String balance(long deposit, long debt, String description, String paidThrough) {
        return "{\"depositHeldVnd\":" + deposit + ",\"openingDebtVnd\":" + debt
                + (description == null ? "" : ",\"debtDescription\":\"" + description + "\"")
                + ",\"rentPaidThrough\":\"" + paidThrough + "\"}";
    }

    private static String reading(UUID meter, long value, String date) {
        return "{\"meterId\":\"" + meter + "\",\"value\":" + value + ",\"readingDate\":\"" + date + "\"}";
    }

    private ResultActions importAs(String role, String json) throws Exception {
        return mvc.perform(post("/v1/contracts/import").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content(json));
    }

    private ResultActions importContract(String json) throws Exception {
        return importAs("ADMIN", json);
    }

    private UUID idOf(ResultActions result) throws Exception {
        return UUID.fromString(JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id"));
    }

    private long count(String sql, Object... args) {
        return data.count(sql, args);
    }

    private long eventsOf(UUID contractId) {
        return count("select count(*) from outbox_event where payload ->> 'aggregateId' = ?", contractId.toString());
    }

    private void insertOpenPeriod(String month, String readingDate) {
        jdbc.update("""
                insert into billing_period (id, property_id, period_month, reading_date, status,
                                            receivable_count, version, created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, cast(? as date), 'OPEN', 0, 0, now(), 't', now(), 't')""",
                UUID.randomUUID(), propertyId, month, readingDate);
    }

    private static void expectBadRequest(ResultActions result, String code) throws Exception {
        result.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(code));
    }

    @Test void importP202CreatesActiveContractWithOpeningState() throws Exception {
        UUID electricity = data.meter(unitId, "ELECTRICITY");
        UUID water = data.meter(unitId, "WATER");
        insertOpenPeriod("2026-09", "2026-09-25");

        ResultActions result = importContract(body(unitId, "2026-06-01", "2027-05-31", 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"),
                "[" + reading(electricity, 3906, "2026-08-25") + "," + reading(water, 287, "2026-08-25") + "]",
                ",\"occupants\":[{\"fullName\":\"Lê Văn Bình\",\"relation\":\"Chồng\"}]"));
        result.andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.imported").value(true))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.depositVnd").value(6_000_000))
                .andExpect(jsonPath("$.startDate").value("2026-06-01"))
                .andExpect(jsonPath("$.activatedAt").value("2026-12-04T03:30:00Z"))
                .andExpect(jsonPath("$.propertyId").value(propertyId.toString()))
                .andExpect(jsonPath("$.rentPeriods[0].rentVnd").value(6_000_000))
                .andExpect(jsonPath("$.occupants[0].fullName").value("Lê Văn Bình"))
                .andExpect(jsonPath("$.openingBalance.depositHeldVnd").value(6_000_000))
                .andExpect(jsonPath("$.openingBalance.openingDebtVnd").value(0))
                .andExpect(jsonPath("$.openingBalance.rentPaidThrough").value("2026-09-30"))
                .andExpect(jsonPath("$.openingBalance.status").value("ACTIVE"))
                .andExpect(jsonPath("$.openingBalance.version").value(0))
                .andExpect(jsonPath("$.feesChargedThrough").value("2026-08"));
        UUID id = idOf(result);

        assertThat(jdbc.queryForObject("select status from contract where id = ?", String.class, id))
                .isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select imported from contract where id = ?", Boolean.class, id)).isTrue();
        assertThat(count("select count(*) from occupancy where source_id = ? and unit_id = ?"
                + " and lower(during) = date '2026-06-01'", id, unitId)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select rent_paid_through from opening_balance where contract_id = ?",
                String.class, id)).isEqualTo("2026-09-30");
        assertThat(count("select deposit_held_vnd from opening_balance where contract_id = ?", id))
                .isEqualTo(6_000_000);
        assertThat(count("select version from opening_balance where contract_id = ?", id)).isZero();
        assertThat(count("select count(*) from meter_reading where contract_id = ? and kind = 'MOVE_IN'", id))
                .isEqualTo(2);
        assertThat(count("select value from meter_reading where contract_id = ? and meter_id = ?"
                + " and kind = 'MOVE_IN' and reading_date = date '2026-08-25'", id, electricity)).isEqualTo(3906);
        assertThat(count("select value from meter_reading where contract_id = ? and meter_id = ?"
                + " and kind = 'MOVE_IN'", id, water)).isEqualTo(287);
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, id)).isEqualTo("2026-08");
        assertThat(count("select count(*) from receivable where contract_id = ?", id)).isZero();

        assertThat(eventsOf(id)).isEqualTo(2);
        String where = " from outbox_event where payload ->> 'aggregateId' = '" + id + "' and routing_key = ";
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + where + "'"
                + RoutingKeys.CONTRACT_UPSERTED + "'", String.class)).isEqualTo("0");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'status'" + where + "'"
                + RoutingKeys.CONTRACT_UPSERTED + "'", String.class)).isEqualTo("ACTIVE");
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + where + "'"
                + RoutingKeys.OPENING_BALANCE_UPSERTED + "'", String.class)).isEqualTo("0");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'depositHeldVnd'" + where + "'"
                + RoutingKeys.OPENING_BALANCE_UPSERTED + "'", String.class)).isEqualTo("6000000");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'rentPaidThrough'" + where + "'"
                + RoutingKeys.OPENING_BALANCE_UPSERTED + "'", String.class)).isEqualTo("2026-09-30");
        assertThat(count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.RECEIVABLE_CALCULATED)).isZero();
    }

    @Test void getImportedContractShowsOpeningBalanceToStaff() throws Exception {
        UUID id = idOf(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 1_500_000, "Nợ tiền điện tháng 8", "2026-09-30"), null, null))
                .andExpect(status().isCreated()));
        mvc.perform(get("/v1/contracts/" + id).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(true))
                .andExpect(jsonPath("$.openingBalance.openingDebtVnd").value(1_500_000))
                .andExpect(jsonPath("$.openingBalance.debtDescription").value("Nợ tiền điện tháng 8"))
                .andExpect(jsonPath("$.openingBalance.version").value(0));
    }

    @Test void normalContractHasNoOpeningBalance() throws Exception {
        UUID draft = data.draft(unitId, tenantId, "2026-12-10");
        mvc.perform(get("/v1/contracts/" + draft).with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.imported").value(false))
                .andExpect(jsonPath("$.openingBalance").doesNotExist());
    }

    @Test void staffIs403() throws Exception {
        importAs("STAFF", body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"),
                null, null)).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(count("select count(*) from contract")).isZero();
    }

    @Test void rentPaidThroughMidMonthIs400() throws Exception {
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-15"),
                null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RENT_PAID_THROUGH_NOT_MONTH_END"))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("31/08/2026")))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("30/09/2026")))
                // Phán quyết R8: tháng mới trả một phần thì chọn ngày sau và chỉ để phần chưa trả vào nợ mở đầu.
                .andExpect(jsonPath("$.detail").value(Matchers.containsString(
                        "chọn 30/09/2026 và chỉ ghi phần chưa trả của tháng tiền thuê đó vào số còn nợ mở đầu")));
        assertThat(count("select count(*) from contract")).isZero();
    }

    @Test void rentPaidThroughAfterEndDateIs400() throws Exception {
        // Phán quyết R2 (kế hoạch 2e): mốc không sau ngày kết thúc khi hợp đồng có ngày kết thúc.
        importContract(body(unitId, "2026-06-01", "2027-05-31", 6_000_000, balance(6_000_000, 0, null, "2027-06-30"),
                null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RENT_PAID_THROUGH_AFTER_END"))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("31/05/2027")));
        assertThat(count("select count(*) from contract")).isZero();
        assertThat(count("select count(*) from outbox_event")).isZero();
    }

    @Test void rentPaidThroughMayEqualAMidMonthEndDateAndIsUnboundedWithoutEnd() throws Exception {
        // Hợp đồng kết thúc 15/05/2027: tháng tiền thuê cuối dừng ở ngày kết thúc, nên trả đến đúng ngày đó là hợp lệ.
        importContract(body(unitId, "2026-06-01", "2027-05-15", 6_000_000, balance(6_000_000, 0, null, "2027-05-15"),
                null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.openingBalance.rentPaidThrough").value("2027-05-15"));
        // Không thời hạn: không có cận trên.
        UUID other = data.unit(propertyId, "P.203");
        importContract(body(other, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2027-12-31"),
                null, null))
                .andExpect(status().isCreated());
    }

    @Test void rentPaidThroughAcceptsMonthEndAndDayBeforeStart() throws Exception {
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                null, null)).andExpect(status().isCreated());
        UUID other = data.unit(propertyId, "P.203");
        importContract(body(other, "2026-06-01", null, 6_000_000,
                // Chưa trả tháng nào: mốc là ngày liền trước ngày bắt đầu, hệ thống thu tiền thuê từ ngày bắt đầu, nên
                // nợ mở đầu không chứa tiền thuê (phán quyết R8); ở đây nợ là khoản khác (tiền sửa cửa khách làm hỏng).
                balance(6_000_000, 1_500_000, "Tiền sửa cửa khách làm hỏng", "2026-05-31"), null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.openingBalance.rentPaidThrough").value("2026-05-31"));
        UUID third = data.unit(propertyId, "P.204");
        // Trước ngày bắt đầu mà không phải đúng ngày liền trước: sai, hai ngày gần nhất là 31/05 và 30/06.
        importContract(body(third, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-05-15"),
                null, null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RENT_PAID_THROUGH_NOT_MONTH_END"))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("31/05/2026")));
    }

    @Test void rentPaidThroughFollowsStartDaySchedule() throws Exception {
        String schedule = ",\"schedule\":{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"}";
        importContract(body(unitId, "2026-06-16", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"),
                null, schedule))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RENT_PAID_THROUGH_NOT_MONTH_END"))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("15/09/2026")))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("15/10/2026")));
        importContract(body(unitId, "2026-06-16", null, 6_000_000, balance(6_000_000, 0, null, "2026-10-15"),
                null, schedule))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.schedule.kind").value("START_DAY"))
                .andExpect(jsonPath("$.openingBalance.rentPaidThrough").value("2026-10-15"));
    }

    @Test void debtWithoutDescriptionIs400() throws Exception {
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 3_000_000, null, "2026-08-31"), null, null)), "OPENING_DEBT_DESCRIPTION_REQUIRED");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 3_000_000, "   ", "2026-08-31"), null, null)), "OPENING_DEBT_DESCRIPTION_REQUIRED");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 3_000_000, "x".repeat(501), "2026-08-31"), null, null)), "VALIDATION_FAILED");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(-1, 0, null, "2026-08-31"), null, null)), "VALIDATION_FAILED");
        assertThat(count("select count(*) from contract")).isZero();
    }

    @Test void missingOpeningReadingIs400NamingMeter() throws Exception {
        UUID electricity = data.meter(unitId, "ELECTRICITY");
        data.meter(unitId, "WATER");
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"),
                "[" + reading(electricity, 3906, "2026-08-25") + "]", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OPENING_READING_REQUIRED"))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("WATER")));
        assertThat(count("select count(*) from contract")).isZero();
        assertThat(count("select count(*) from meter_reading")).isZero();
    }

    @Test void openingReadingDateOutOfRangeIs400() throws Exception {
        UUID electricity = data.meter(unitId, "ELECTRICITY");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), "[" + reading(electricity, 3906, "2026-05-24") + "]",
                null)), "VALIDATION_FAILED");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), "[" + reading(electricity, 3906, "2026-12-05") + "]",
                null)), "VALIDATION_FAILED");
        UUID otherUnit = data.unit(propertyId, "P.203");
        UUID foreign = data.meter(otherUnit, "ELECTRICITY");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"),
                "[" + reading(electricity, 3906, "2026-08-25") + "," + reading(foreign, 1, "2026-08-25") + "]",
                null)), "METER_NOT_IN_UNIT");
        assertThat(count("select count(*) from contract")).isZero();
    }

    @Test void unitWithoutMetersNeedsNoReadings() throws Exception {
        UUID id = idOf(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, null)).andExpect(status().isCreated()));
        assertThat(count("select count(*) from meter_reading where contract_id = ?", id)).isZero();
        // Không có kỳ nào: con trỏ phí là tháng liền trước tháng hiện tại.
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, id)).isEqualTo("2026-11");
    }

    @Test void explicitFeesChargedThroughIsStored() throws Exception {
        // Kỳ 12 đang mở: mặc định 11/2026; gửi 12/2026 (không trước mặc định, R5) thì lưu đúng số gửi.
        insertOpenPeriod("2026-12", "2026-12-25");
        UUID id = idOf(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, ",\"feesChargedThrough\":\"2026-12\""))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.feesChargedThrough").value("2026-12")));
        assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, id)).isEqualTo("2026-12");
        UUID other = data.unit(propertyId, "P.203");
        expectBadRequest(importContract(body(other, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, ",\"feesChargedThrough\":\"2027-01\"")),
                "VALIDATION_FAILED");
    }

    @Test void overlappingImportIs409AndWritesNothing() throws Exception {
        UUID first = idOf(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, null)).andExpect(status().isCreated()));
        long outbox = count("select count(*) from outbox_event");

        importContract(body(unitId, "2026-07-01", null, 5_000_000, balance(5_000_000, 0, null, "2026-09-30"),
                null, null))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OCCUPANCY_OVERLAP"));

        assertThat(count("select count(*) from contract")).isEqualTo(1);
        assertThat(count("select count(*) from opening_balance")).isEqualTo(1);
        assertThat(count("select count(*) from occupancy")).isEqualTo(1);
        assertThat(count("select count(*) from contract_billing_state")).isEqualTo(1);
        assertThat(count("select count(*) from outbox_event")).isEqualTo(outbox);
        assertThat(count("select count(*) from contract where id <> ?", first)).isZero();
    }

    @Test void unitWithExpiredContractIs409() throws Exception {
        UUID first = idOf(importContract(body(unitId, "2026-01-01", "2026-12-31", 6_000_000,
                balance(6_000_000, 0, null, "2026-11-30"), null, null)).andExpect(status().isCreated()));
        // Hợp đồng đầu đã qua ngày kết thúc mà chưa xử lý (Q-25).
        jdbc.update("update contract set end_date = date '2026-11-30' where id = ?", first);
        jdbc.update("update occupancy set during = daterange(date '2026-01-01', date '2026-12-01') where source_id = ?",
                first);
        importContract(body(unitId, "2026-12-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                null, null))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("UNIT_HAS_EXPIRED_CONTRACT"));
    }

    @Test void inactiveUnitIs409() throws Exception {
        jdbc.update("update unit_copy set active = false where id = ?", unitId);
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"),
                null, null))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("UNIT_INACTIVE"));
    }

    @Test void secondImportOnSameUnitRacesToOneWinner() throws Exception {
        String a = body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"), null, null);
        String b = body(unitId, "2026-07-01", null, 6_500_000, balance(6_500_000, 0, null, "2026-09-30"), null, null);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<String>> results = new ArrayList<>();
            for (String json : List.of(a, b)) {
                results.add(pool.submit(() -> {
                    go.await();
                    var response = importContract(json).andReturn().getResponse();
                    return response.getStatus() + " " + (response.getStatus() == 201 ? ""
                            : JsonPath.read(response.getContentAsString(), "$.code"));
                }));
            }
            go.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> f : results) {
                outcomes.add(f.get().strip());
            }
            assertThat(outcomes).containsExactlyInAnyOrder("201", "409 OCCUPANCY_OVERLAP");
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("select count(*) from contract")).isEqualTo(1);
        assertThat(count("select count(*) from opening_balance")).isEqualTo(1);
        assertThat(count("select count(*) from occupancy")).isEqualTo(1);
        assertThat(count("select count(*) from contract_billing_state")).isEqualTo(1);
        assertThat(count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.OPENING_BALANCE_UPSERTED)).isEqualTo(1);
        assertThat(count("select count(*) from outbox_event where routing_key = ?",
                RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(1);
    }

    @Test void importAndActivationOnSameUnitWithoutOverlapBothSucceed() throws Exception {
        // Ngày không chồng: nhập 01/06–31/12/2026 và kích hoạt nháp từ 01/01/2027 trên cùng phòng, cùng lúc. Khóa dòng
        // bản sao phòng xếp hai giao dịch lần lượt (thứ tự khóa khác nhau: nhập lấy phòng rồi cơ sở; kích hoạt lấy hợp
        // đồng, phòng rồi cơ sở) nên không khóa chéo, mỗi bên thấy bên kia đã xác nhận khi kiểm Q-25 (hợp đồng còn
        // hiệu lực đã qua ngày kết thúc): không bên nào đã hết hạn nên cả hai được.
        UUID draft = data.draft(unitId, data.tenant("Đỗ Thanh Hương", "0903000777"), "2027-01-01", "2027-12-31",
                6_000_000);
        String a = body(unitId, "2026-06-01", "2026-12-31", 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                null, null);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> imported = pool.submit(() -> {
                go.await();
                return importContract(a).andReturn().getResponse().getStatus();
            });
            Future<Integer> activated = pool.submit(() -> {
                go.await();
                return mvc.perform(post("/v1/contracts/" + draft + "/activate").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON).content("{\"version\":0}")).andReturn().getResponse()
                        .getStatus();
            });
            go.countDown();
            assertThat(imported.get()).isEqualTo(201);
            assertThat(activated.get()).isEqualTo(200);
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("select count(*) from contract where status = 'ACTIVE'")).isEqualTo(2);
        assertThat(count("select count(*) from occupancy")).isEqualTo(2);
    }

    @Test void extendOfExpiredContractRacingImportOnSameUnitNeverLetsImportThrough() throws Exception {
        // Hợp đồng A trên phòng đã qua ngày kết thúc (30/11) mà chưa xử lý (Q-25). Cùng lúc: gia hạn A tới 31/05/2027 và
        // nhập B từ 01/12/2026 trên cùng phòng. Khóa dòng bản sao phòng xếp hai bên lần lượt: gia hạn trước thì B chồng
        // lịch (OCCUPANCY_OVERLAP); nhập trước thì B gặp hợp đồng hết hạn chưa xử lý (UNIT_HAS_EXPIRED_CONTRACT). Gia
        // hạn luôn được; nhập không bao giờ được.
        importContract(body(unitId, "2026-06-01", "2026-12-31", 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                null, null)).andExpect(status().isCreated());
        UUID a = jdbc.queryForObject("select id from contract", UUID.class);
        jdbc.update("update contract set end_date = date '2026-11-30' where id = ?", a);
        jdbc.update("update occupancy set during = daterange(date '2026-06-01', date '2026-12-01') where source_id = ?",
                a);
        String b = body(unitId, "2026-12-01", null, 6_500_000, balance(6_500_000, 0, null, "2026-11-30"), null, null);
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Integer> extended = pool.submit(() -> {
                go.await();
                return mvc.perform(post("/v1/contracts/" + a + "/extend").with(TestJwt.withRoles("STAFF"))
                        .contentType(APPLICATION_JSON).content("{\"newEndDate\":\"2027-05-31\",\"version\":0}"))
                        .andReturn().getResponse().getStatus();
            });
            Future<String> imported = pool.submit(() -> {
                go.await();
                var response = importContract(b).andReturn().getResponse();
                return response.getStatus() + " " + (response.getStatus() == 201 ? ""
                        : JsonPath.read(response.getContentAsString(), "$.code"));
            });
            go.countDown();
            assertThat(extended.get()).isEqualTo(200);
            assertThat(imported.get().strip()).isIn("409 OCCUPANCY_OVERLAP", "409 UNIT_HAS_EXPIRED_CONTRACT");
        } finally {
            pool.shutdownNow();
        }
        assertThat(count("select count(*) from contract")).isEqualTo(1);
        assertThat(count("select count(*) from occupancy")).isEqualTo(1);
    }

    // ---- Phán quyết R3…R6 của kế hoạch 2e (mặc định của nhóm xây) ----

    @Test void tenantWithoutPhoneOrEmailIs409() throws Exception {
        // R3 (Q-52): như kích hoạt.
        jdbc.update("update tenant set phone = null, email = null where id = ?", tenantId);
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"), null,
                null))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_INCOMPLETE"));
        assertThat(count("select count(*) from contract")).isZero();
        assertThat(count("select count(*) from outbox_event")).isZero();
    }

    @Test void openingReadingAfterOpenPeriodReadingDateIs400() throws Exception {
        // R4: kỳ 11 đang mở, ngày đọc 25/11; hợp đồng bắt đầu trước đó phải đọc ở kỳ 11, nên chỉ số mở đầu không được
        // đọc sau 25/11 (chỉ số thật ngày 25/11 sẽ nhỏ hơn mốc).
        UUID electricity = data.meter(unitId, "ELECTRICITY");
        insertOpenPeriod("2026-11", "2026-11-25");
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                "[" + reading(electricity, 3906, "2026-11-27") + "]", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OPENING_READING_AFTER_PERIOD"))
                .andExpect(jsonPath("$.detail").value(Matchers.containsString("25/11/2026")));
        assertThat(count("select count(*) from contract")).isZero();
        // Đúng ngày đọc của kỳ thì được.
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                "[" + reading(electricity, 3906, "2026-11-25") + "]", null)).andExpect(status().isCreated());
    }

    @Test void openingReadingAfterClosedPeriodOrBeforeContractStartIsAllowed() throws Exception {
        UUID electricity = data.meter(unitId, "ELECTRICITY");
        data.closedPeriod(propertyId, "2026-11", "2026-11-25");
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                "[" + reading(electricity, 3906, "2026-11-30") + "]", null)).andExpect(status().isCreated());

        // Kỳ 12 mở (ngày đọc 25/12): chỉ số đọc ngày 03/12, trước ngày đọc của kỳ mở, được.
        UUID other = data.unit(propertyId, "P.203");
        UUID meter = data.meter(other, "ELECTRICITY");
        insertOpenPeriod("2026-12", "2026-12-25");
        importContract(body(other, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                "[" + PeriodTestData.openingReading(meter, 100, "2026-12-03") + "]", null))
                .andExpect(status().isCreated());
    }

    @Test void feesChargedThroughCannotBeBeforeDefault() throws Exception {
        // R5: không có kỳ nào, mặc định 11/2026 (tháng liền trước tháng hiện tại): 10/2026 bị từ chối, 12/2026 (tháng
        // hiện tại) được, 01/2027 bị từ chối.
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, ",\"feesChargedThrough\":\"2026-10\"")),
                "FEES_CHARGED_THROUGH_TOO_EARLY");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, ",\"feesChargedThrough\":\"2027-01\"")),
                "VALIDATION_FAILED");
        assertThat(count("select count(*) from contract")).isZero();
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"), null,
                ",\"feesChargedThrough\":\"2026-11\"")).andExpect(status().isCreated())
                .andExpect(jsonPath("$.feesChargedThrough").value("2026-11"));
    }

    @Test void feesChargedThroughDefaultWithOnlyClosedPeriods() throws Exception {
        // Chỉ có kỳ đã chốt (10/2026): mặc định là tháng của kỳ mới nhất; thấp hơn bị từ chối.
        data.closedPeriod(propertyId, "2026-09", "2026-09-25");
        data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, ",\"feesChargedThrough\":\"2026-09\"")),
                "FEES_CHARGED_THROUGH_TOO_EARLY");
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"), null,
                null)).andExpect(status().isCreated()).andExpect(jsonPath("$.feesChargedThrough").value("2026-10"));
    }

    @Test void feesChargedThroughDefaultWithOpenAndClosedPeriods() throws Exception {
        // Kỳ 10 đã chốt, kỳ 11 đang mở: mặc định là tháng liền trước kỳ mở sớm nhất (10/2026).
        data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        insertOpenPeriod("2026-11", "2026-11-25");
        expectBadRequest(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-09-30"), null, ",\"feesChargedThrough\":\"2026-09\"")),
                "FEES_CHARGED_THROUGH_TOO_EARLY");
        importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(6_000_000, 0, null, "2026-09-30"), null,
                null)).andExpect(status().isCreated()).andExpect(jsonPath("$.feesChargedThrough").value("2026-10"));
    }

    private ResultActions moveIn(String role, UUID contract, String readings) throws Exception {
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        return mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content("{\"readings\":" + readings + ",\"version\":" + version + "}"));
    }

    @Test void openingReadingsOfImportedContractAreAdminOnlyCompleteAndDated() throws Exception {
        // R6: đường chỉ số nhận phòng trên hợp đồng nhập là sửa trạng thái mở đầu: chỉ quản trị, đủ mọi đồng hồ đang
        // dùng, ngày đọc theo R4.
        UUID electricity = data.meter(unitId, "ELECTRICITY");
        UUID water = data.meter(unitId, "WATER");
        insertOpenPeriod("2026-11", "2026-11-25");
        UUID id = idOf(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-11-30"),
                "[" + reading(electricity, 3906, "2026-10-25") + "," + reading(water, 287, "2026-10-25") + "]", null))
                .andExpect(status().isCreated()));

        String both = "[" + reading(electricity, 3910, "2026-10-25") + "," + reading(water, 288, "2026-10-25") + "]";
        moveIn("STAFF", id, both).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        expectBadRequest(moveIn("ADMIN", id, "[" + reading(electricity, 3910, "2026-10-25") + "]"),
                "OPENING_READING_REQUIRED");
        expectBadRequest(moveIn("ADMIN", id, "[" + reading(electricity, 3910, "2026-11-26") + ","
                + reading(water, 288, "2026-10-25") + "]"), "OPENING_READING_AFTER_PERIOD");
        assertThat(count("select count(*) from meter_reading where contract_id = ? and value = 3906", id)).isEqualTo(1);

        moveIn("ADMIN", id, both).andExpect(status().isOk());
        assertThat(count("select count(*) from meter_reading where contract_id = ? and value = 3910", id)).isEqualTo(1);
    }

    @Test void futureStartIs400() throws Exception {
        expectBadRequest(importContract(body(unitId, "2026-12-05", null, 6_000_000,
                balance(6_000_000, 0, null, "2026-12-04"), null, null)), "VALIDATION_FAILED");
        assertThat(count("select count(*) from contract")).isZero();
    }

    @Test void endedContractIs400() throws Exception {
        expectBadRequest(importContract(body(unitId, "2025-12-01", "2026-12-03", 6_000_000,
                balance(6_000_000, 0, null, "2026-11-30"), null, null)), "IMPORT_ALREADY_ENDED");
        // Kết thúc đúng hôm nay vẫn nhập được.
        importContract(body(unitId, "2025-12-01", "2026-12-04", 6_000_000, balance(6_000_000, 0, null, "2026-11-30"),
                null, null)).andExpect(status().isCreated());
    }

    @Test void rentPeriodsMustStartAtStartDate() throws Exception {
        String json = "{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId + "\",\"startDate\":\"2026-06-01\""
                + ",\"rentPeriods\":[{\"effectiveFrom\":\"2026-07-01\",\"rentVnd\":6000000}]"
                + ",\"openingBalance\":" + balance(6_000_000, 0, null, "2026-09-30") + "}";
        expectBadRequest(importContract(json), "VALIDATION_FAILED");
        String twoPeriods = "{\"unitId\":\"" + unitId + "\",\"tenantId\":\"" + tenantId
                + "\",\"startDate\":\"2026-06-01\",\"rentPeriods\":[{\"effectiveFrom\":\"2026-06-01\",\"rentVnd\":"
                + "5500000},{\"effectiveFrom\":\"2026-10-15\",\"rentVnd\":6000000}],\"openingBalance\":"
                + balance(5_500_000, 0, null, "2026-09-30") + "}";
        expectBadRequest(importContract(twoPeriods), "RENT_PERIOD_NOT_MONTH_START");
        String ok = twoPeriods.replace("2026-10-15", "2026-10-01");
        importContract(ok).andExpect(status().isCreated())
                .andExpect(jsonPath("$.rentPeriods.length()").value(2))
                .andExpect(jsonPath("$.rentPeriods[1].rentVnd").value(6_000_000));
    }

    @Test void zeroDepositAndDebtStillPublishes() throws Exception {
        UUID id = idOf(importContract(body(unitId, "2026-06-01", null, 6_000_000, balance(0, 0, null, "2026-09-30"),
                null, null)).andExpect(status().isCreated()).andExpect(jsonPath("$.depositVnd").value(0)));
        assertThat(count("select count(*) from outbox_event where routing_key = ? and payload ->> 'aggregateId' = ?",
                RoutingKeys.OPENING_BALANCE_UPSERTED, id.toString())).isEqualTo(1);
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'depositHeldVnd' from outbox_event"
                + " where routing_key = ? and payload ->> 'aggregateId' = ?", String.class,
                RoutingKeys.OPENING_BALANCE_UPSERTED, id.toString())).isEqualTo("0");
    }

    @Test void vietnameseTenantNameSurvives() throws Exception {
        UUID id = idOf(importContract(body(unitId, "2026-06-01", null, 6_000_000,
                balance(6_000_000, 2_000_000, "Nợ tiền nước, phí dịch vụ tháng 8", "2026-09-30"), null,
                ",\"residence\":{\"status\":\"REGISTERED\",\"registeredOn\":\"2026-06-10\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tenant.fullName").value("Phạm Quốc Bảo"))
                .andExpect(jsonPath("$.residence.status").value("REGISTERED")));
        String where = " from outbox_event where routing_key = ? and payload ->> 'aggregateId' = ?";
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'tenantName'" + where, String.class,
                RoutingKeys.OPENING_BALANCE_UPSERTED, id.toString())).isEqualTo("Phạm Quốc Bảo");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'debtDescription'" + where, String.class,
                RoutingKeys.OPENING_BALANCE_UPSERTED, id.toString())).isEqualTo("Nợ tiền nước, phí dịch vụ tháng 8");
        assertThat(jdbc.queryForObject("select payload -> 'payload' -> 'tenant' ->> 'fullName'" + where,
                String.class, RoutingKeys.CONTRACT_UPSERTED, id.toString())).isEqualTo("Phạm Quốc Bảo");
        assertThat(jdbc.queryForObject("select payload -> 'payload' -> 'residence' ->> 'status'" + where,
                String.class, RoutingKeys.CONTRACT_UPSERTED, id.toString())).isEqualTo("REGISTERED");
    }
}
