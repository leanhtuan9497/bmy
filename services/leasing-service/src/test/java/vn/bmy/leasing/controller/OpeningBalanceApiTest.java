package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static vn.bmy.leasing.controller.PeriodTestData.openingReading;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.leasing.config.MutableTestClock;
import vn.bmy.leasing.repository.ReceivableRepository;

/**
 * Sửa số dư mở đầu, hủy hợp đồng nhập, phát lại số dư mở đầu (kế hoạch 2e, việc 4; Q-32, Q-38, Q-39, Q-41). Hôm nay
 * dời được ({@link MutableTestClock}, cùng Spring context với {@link ImportedContractBillingApiTest}): nhập P.202 ngày
 * 20/09/2026 (dữ liệu mẫu mục 4), nhập chỉ số và chốt kỳ 9 ngày 26/09.
 */
@AutoConfigureMockMvc
@Import(MutableTestClock.Config.class)
class OpeningBalanceApiTest extends IntegrationTestBase {

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired MutableTestClock clock;
    @Autowired ReceivableRepository receivables;

    PeriodTestData data;
    UUID property;
    UUID unit;
    UUID electricity;
    UUID water;
    UUID tenant;

    @BeforeEach void setUp() throws Exception {
        clock.set("2026-09-20");
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
        jdbc.update("delete from outbox_event");
        property = data.property("Apartment", true);
        data.sampleTariff(property);
        unit = data.unit(property, "P.202");
        electricity = data.meter(unit, "ELECTRICITY");
        water = data.meter(unit, "WATER");
        tenant = data.tenant("Phạm Quốc Bảo", "0903000202");
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
        jdbc.update("delete from outbox_event");
        clock.set("2026-09-20");
    }

    // ---- Dựng dữ liệu ----

    /** P.202 (du-lieu-mau mục 4): 01/06/2026–31/05/2027, 6.000.000, cọc 6.000.000, đã trả đến 30/09, chỉ số 25/08. */
    private UUID importP202() throws Exception {
        return data.importContract(unit, tenant, "2026-06-01", "2027-05-31", 6_000_000, "2026-09-30", null,
                "[" + openingReading(electricity, 3906, "2026-08-25") + "," + openingReading(water, 287, "2026-08-25")
                        + "]", null);
    }

    private static String balance(long deposit, long debt, String description, String paidThrough, String fees,
            long version) {
        return "{\"depositHeldVnd\":" + deposit + ",\"openingDebtVnd\":" + debt
                + (description == null ? "" : ",\"debtDescription\":\"" + description + "\"")
                + ",\"rentPaidThrough\":\"" + paidThrough + "\""
                + (fees == null ? "" : ",\"feesChargedThrough\":\"" + fees + "\"")
                + ",\"version\":" + version + "}";
    }

    private ResultActions edit(String role, UUID contract, String body) throws Exception {
        return mvc.perform(put("/v1/contracts/" + contract + "/opening-balance").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content(body));
    }

    private ResultActions cancel(String role, UUID contract, long version) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/import/cancel").with(TestJwt.withRoles(role))
                .contentType(APPLICATION_JSON).content("{\"version\":" + version + "}"));
    }

    private long events(String routingKey) {
        return data.count("select count(*) from outbox_event where routing_key = ?", routingKey);
    }

    /** Thân tin mới nhất (theo phiên bản) của {@code routingKey} cho hợp đồng. */
    private Map<String, Object> latestEvent(String routingKey, UUID contract) {
        return jdbc.queryForMap("""
                select (payload ->> 'aggregateVersion')::bigint as version, payload -> 'payload' ->> 'status' as status,
                       payload -> 'payload' ->> 'depositHeldVnd' as deposit,
                       payload -> 'payload' ->> 'debtDescription' as description,
                       payload -> 'payload' ->> 'rentPaidThrough' as paid
                  from outbox_event where routing_key = ? and payload ->> 'aggregateId' = ?
                 order by (payload ->> 'aggregateVersion')::bigint desc limit 1""", routingKey, contract.toString());
    }

    private long contractVersion(UUID id) {
        return jdbc.queryForObject("select version from contract where id = ?", Long.class, id);
    }

    private long balanceVersion(UUID id) {
        return jdbc.queryForObject("select version from opening_balance where contract_id = ?", Long.class, id);
    }

    private String feesThrough(UUID id) {
        return jdbc.queryForObject("select fees_charged_through from contract_billing_state where contract_id = ?",
                String.class, id);
    }

    private List<Map<String, Object>> rentLines(UUID contract) {
        return jdbc.queryForList("""
                select period_from::text as "from", period_to::text as "to", amount_vnd as amount
                  from receivable_line where contract_id = ? and type = 'RENT' order by period_from""", contract);
    }

    /** Mở kỳ 9, sang 26/09, nhập điện nước của P.202 (sẵn sàng chốt); trả mã kỳ. */
    private UUID readyPeriod9() throws Exception {
        UUID period = data.openPeriod(property, "2026-09");
        clock.set("2026-09-26");
        data.enter(period, electricity, 4039, "2026-09-25");
        data.enter(period, water, 297, "2026-09-25");
        return period;
    }

    private static String outcome(MockHttpServletResponse response) throws Exception {
        int status = response.getStatus();
        return status < 300 ? String.valueOf(status)
                : status + " " + JsonPath.read(response.getContentAsString(), "$.code");
    }

    /**
     * Không ngày nào ≤ mốc đã trả có dòng tiền thuê; các dòng nối liền từ mốc + 1, không hở (Review Focus 1). Mốc là
     * giá trị cuối trong database.
     */
    private void assertRentCoverageFollows(UUID contract) {
        LocalDate paid = LocalDate.parse(jdbc.queryForObject(
                "select rent_paid_through::text from opening_balance where contract_id = ?", String.class, contract));
        LocalDate expected = paid.plusDays(1);
        for (Map<String, Object> line : rentLines(contract)) {
            assertThat(LocalDate.parse((String) line.get("from"))).as("dòng tiền thuê nối sau mốc %s", paid)
                    .isEqualTo(expected);
            expected = LocalDate.parse((String) line.get("to")).plusDays(1);
        }
    }

    // ---- Sửa số dư mở đầu ----

    @Test void editBeforeFirstPeriodBumpsBalanceVersionAndPublishes() throws Exception {
        UUID contract = importP202();

        edit("ADMIN", contract, balance(5_500_000, 1_200_000, "Tiền điện tháng 8 chưa trả", "2026-09-30", null, 0))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.depositVnd").value(5_500_000))
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.openingBalance.version").value(1))
           .andExpect(jsonPath("$.openingBalance.status").value("ACTIVE"))
           .andExpect(jsonPath("$.openingBalance.depositHeldVnd").value(5_500_000))
           .andExpect(jsonPath("$.openingBalance.openingDebtVnd").value(1_200_000))
           .andExpect(jsonPath("$.openingBalance.debtDescription").value("Tiền điện tháng 8 chưa trả"))
           .andExpect(jsonPath("$.feesChargedThrough").value("2026-08"));

        // Đúng một tin mỗi loại cho lần sửa: số dư phiên bản 1 mang số mới; hợp đồng phiên bản 1 (cọc của hợp đồng đổi).
        assertThat(events(RoutingKeys.OPENING_BALANCE_UPSERTED)).isEqualTo(2);
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(2);
        assertThat(latestEvent(RoutingKeys.OPENING_BALANCE_UPSERTED, contract))
                .containsEntry("version", 1L).containsEntry("deposit", "5500000")
                .containsEntry("description", "Tiền điện tháng 8 chưa trả").containsEntry("status", "ACTIVE");
        assertThat(latestEvent(RoutingKeys.CONTRACT_UPSERTED, contract)).containsEntry("version", 1L);
        assertThat(jdbc.queryForObject("select deposit_vnd from contract where id = ?", Long.class, contract))
                .isEqualTo(5_500_000);

        mvc.perform(get("/v1/contracts/" + contract).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.openingBalance.version").value(1))
           .andExpect(jsonPath("$.openingBalance.openingDebtVnd").value(1_200_000));
    }

    @Test void editWithoutDepositChangeLeavesContractUntouched() throws Exception {
        UUID contract = importP202();

        edit("ADMIN", contract, balance(6_000_000, 500_000, "Nợ tiền nước", "2026-09-30", null, 0))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(0))
           .andExpect(jsonPath("$.openingBalance.version").value(1));

        assertThat(contractVersion(contract)).isZero();
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(1);
        assertThat(events(RoutingKeys.OPENING_BALANCE_UPSERTED)).isEqualTo(2);
    }

    @Test void editRentPaidThroughMovesFirstRentLine() throws Exception {
        UUID contract = importP202();
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-10-31", null, 0))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.openingBalance.rentPaidThrough").value("2026-10-31"));
        assertThat(receivables.rentCalculatedThrough(contract)).isEqualTo(LocalDate.parse("2026-10-31"));

        UUID p9 = readyPeriod9();
        data.close(p9, 0).andExpect(status().isOk());

        // Đã trả đến 31/10 (trả trước): kỳ 9 không thu tiền thuê tháng 10; còn phí tháng 9 và điện nước.
        assertThat(rentLines(contract)).isEmpty();
        assertThat(data.count("select count(*) from receivable where contract_id = ?", contract)).isEqualTo(1);
    }

    @Test void unchangedEditPublishesNothing() throws Exception {
        UUID contract = importP202();
        long outbox = data.count("select count(*) from outbox_event");
        Object updatedAt = jdbc.queryForObject("select updated_at from opening_balance where contract_id = ?",
                Object.class, contract);

        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-09-30", "2026-08", 0))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.version").value(0))
           .andExpect(jsonPath("$.openingBalance.version").value(0));
        // Diễn giải chỉ có khoảng trắng là "không có", như lúc nhập.
        edit("ADMIN", contract, balance(6_000_000, 0, "   ", "2026-09-30", null, 0)).andExpect(status().isOk());

        assertThat(data.count("select count(*) from outbox_event")).isEqualTo(outbox);
        assertThat(balanceVersion(contract)).isZero();
        assertThat(contractVersion(contract)).isZero();
        assertThat(jdbc.queryForObject("select updated_at from opening_balance where contract_id = ?", Object.class,
                contract)).isEqualTo(updatedAt);
    }

    @Test void staleVersionIs409() throws Exception {
        UUID contract = importP202();
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-10-31", null, 0)).andExpect(status().isOk());
        long outbox = data.count("select count(*) from outbox_event");

        edit("ADMIN", contract, balance(5_000_000, 0, null, "2026-10-31", null, 0))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));

        assertThat(balanceVersion(contract)).isEqualTo(1);
        assertThat(data.count("select count(*) from outbox_event")).isEqualTo(outbox);
    }

    @Test void editAfterFirstPeriodReceivableIs409() throws Exception {
        UUID contract = importP202();
        data.close(readyPeriod9(), 0).andExpect(status().isOk());
        long outbox = data.count("select count(*) from outbox_event");

        edit("ADMIN", contract, balance(5_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("OPENING_BALANCE_LOCKED"));

        assertThat(balanceVersion(contract)).isZero();
        assertThat(jdbc.queryForObject("select deposit_vnd from contract where id = ?", Long.class, contract))
                .isEqualTo(6_000_000);
        assertThat(data.count("select count(*) from outbox_event")).isEqualTo(outbox);
    }

    @Test void voidedReceivableStillLocksBalance() throws Exception {
        // "Chưa có bản tính nào" tính cả bản đã hủy: bản tính đã phát sang Tài chính, kỳ của nó đã được phủ.
        UUID contract = importP202();
        data.close(readyPeriod9(), 0).andExpect(status().isOk());
        jdbc.update("update receivable set voided = true where contract_id = ?", contract);

        edit("ADMIN", contract, balance(5_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OPENING_BALANCE_LOCKED"));
        cancel("ADMIN", contract, contractVersion(contract))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("OPENING_BALANCE_LOCKED"));
    }

    @Test void editValidatesLikeImportAgainstCurrentSchedule() throws Exception {
        UUID contract = importP202();
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-09-15", null, 0))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("RENT_PAID_THROUGH_NOT_MONTH_END"));
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2027-06-30", null, 0))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("RENT_PAID_THROUGH_AFTER_END"));
        edit("ADMIN", contract, balance(6_000_000, 100_000, null, "2026-09-30", null, 0))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("OPENING_DEBT_DESCRIPTION_REQUIRED"));
        edit("ADMIN", contract, balance(-1, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        // Kiểm theo lịch hiện tại của hợp đồng, và chỉ khi mốc đổi: hợp đồng bắt đầu 16/06 nhập với lịch cố định (30/09
        // là cuối tháng tiền thuê), rồi đổi sang lịch theo ngày bắt đầu (tháng 16–15). Mốc cũ 30/09 không còn là cuối
        // tháng tiền thuê nhưng vẫn được giữ khi chỉ sửa cọc; đổi mốc sang ngày khác thì phải hợp lệ theo lịch mới.
        data.cleanUp();
        setUp();
        UUID mid = data.importContract(unit, tenant, "2026-06-16", null, 6_000_000, "2026-09-30", null,
                "[" + openingReading(electricity, 3906, "2026-08-25") + "," + openingReading(water, 287, "2026-08-25")
                        + "]", null);
        mvc.perform(put("/v1/contracts/" + mid + "/payment-schedule").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"schedule\":{\"kind\":\"START_DAY\",\"timing\":\"PREPAID\"},\"version\":0}"))
           .andExpect(status().isOk());
        edit("ADMIN", mid, balance(5_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.openingBalance.version").value(1));
        edit("ADMIN", mid, balance(5_000_000, 0, null, "2026-10-10", null, 1))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("RENT_PAID_THROUGH_NOT_MONTH_END"))
           .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("15/10/2026")));
        edit("ADMIN", mid, balance(5_000_000, 0, null, "2026-10-15", null, 1)).andExpect(status().isOk());
    }

    @Test void editFeesChargedThroughUpdatesBillingStateWithinBounds() throws Exception {
        UUID contract = importP202();   // cơ sở chưa có kỳ, hôm nay 20/09: mặc định 2026-08
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-09-30", "2026-07", 0))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FEES_CHARGED_THROUGH_TOO_EARLY"));
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-09-30", "2026-10", 0))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-09-30", "2026-09", 0))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.feesChargedThrough").value("2026-09"))
           .andExpect(jsonPath("$.openingBalance.version").value(1));
        assertThat(feesThrough(contract)).isEqualTo("2026-09");
        // Chỉ con trỏ phí đổi: số dư vẫn tăng phiên bản (Q-41) và phát đúng một tin; hợp đồng không đổi.
        assertThat(events(RoutingKeys.OPENING_BALANCE_UPSERTED)).isEqualTo(2);
        assertThat(contractVersion(contract)).isZero();

        // Kỳ 9 thu phí từ tháng sau con trỏ mới: tháng 9 đã coi là đã thu, không có dòng phí.
        data.close(readyPeriod9(), 0).andExpect(status().isOk());
        assertThat(data.count("select count(*) from receivable_line where contract_id = ? and type = 'FIXED_FEE'",
                contract)).isZero();
    }

    @Test void unchangedFeesPointerIsNotRecheckedAgainstMovedDefault() throws Exception {
        // Nhập 20/09 (mặc định 2026-08). Sang 05/10, cơ sở vẫn chưa có kỳ: mặc định thành 2026-09. Gửi lại 2026-08 (không
        // đổi) cùng lúc sửa nợ: được, không kiểm cận dưới; đổi thật sang 2026-07 thì 400.
        UUID contract = importP202();
        clock.set("2026-10-05");
        edit("ADMIN", contract, balance(6_000_000, 200_000, "Nợ phí giữ xe", "2026-09-30", "2026-08", 0))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.feesChargedThrough").value("2026-08"));
        edit("ADMIN", contract, balance(6_000_000, 200_000, "Nợ phí giữ xe", "2026-09-30", "2026-07", 1))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FEES_CHARGED_THROUGH_TOO_EARLY"));
        assertThat(feesThrough(contract)).isEqualTo("2026-08");
    }

    @Test void editOnNonImportedContractIs409() throws Exception {
        UUID normal = data.activeContract(unit, tenant, "2026-09-20");
        edit("ADMIN", normal, balance(6_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_IMPORTED"));
        cancel("ADMIN", normal, contractVersion(normal))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_IMPORTED"));
        edit("ADMIN", UUID.randomUUID(), balance(6_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
    }

    @Test void editOrCancelOfNoticeGivenImportIs409() throws Exception {
        UUID contract = importP202();
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"moveOutDate\":\"2026-10-31\",\"version\":0}"))
           .andExpect(status().isOk());

        edit("ADMIN", contract, balance(5_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
        cancel("ADMIN", contract, contractVersion(contract))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
    }

    @Test void staffIs403() throws Exception {
        UUID contract = importP202();
        edit("STAFF", contract, balance(5_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        cancel("STAFF", contract, 0)
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(balanceVersion(contract)).isZero();
        assertThat(contractVersion(contract)).isZero();
    }

    @Test void editRacingPeriodCloseIsSerialized() throws Exception {
        // Sửa mốc 30/09 → 31/10 cùng lúc chốt kỳ 9. Hoặc sửa xong trước (kỳ tính từ mốc mới: không dòng tiền thuê
        // tháng 10), hoặc kỳ chốt trước (sửa 409, mốc giữ 30/09, kỳ thu tháng 10). Không bao giờ kỳ thu tháng 10 mà sửa
        // vẫn 200.
        UUID contract = importP202();
        UUID p9 = readyPeriod9();
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        String edited;
        String closed;
        try {
            Future<String> editing = pool.submit(() -> {
                go.await();
                return outcome(edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-10-31", null, 0))
                        .andReturn().getResponse());
            });
            Future<String> closing = pool.submit(() -> {
                go.await();
                return outcome(data.close(p9, 0).andReturn().getResponse());
            });
            go.countDown();
            edited = editing.get();
            closed = closing.get();
        } finally {
            pool.shutdownNow();
        }

        assertThat(closed).isEqualTo("200");
        assertThat(edited).isIn("200", "409 OPENING_BALANCE_LOCKED");
        if (edited.equals("200")) {
            assertThat(balanceVersion(contract)).isEqualTo(1);
            assertThat(rentLines(contract)).isEmpty();
        } else {
            assertThat(balanceVersion(contract)).isZero();
            assertThat(rentLines(contract)).containsExactly(Map.of("from", "2026-10-01", "to", "2026-10-31",
                    "amount", 6_000_000L));
        }
        assertRentCoverageFollows(contract);
    }

    // ---- Hủy hợp đồng nhập ----

    @Test void cancelRemovesOccupancyAndPublishesCancelled() throws Exception {
        UUID contract = importP202();
        mvc.perform(post("/v1/contracts/" + contract + "/handovers").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"CHECK_IN\",\"performedOn\":\"2026-09-20\",\"notes\":\"Lập bổ sung khi nhập\"}"))
           .andExpect(status().isCreated());
        assertThat(receivables.rentCalculatedThrough(contract)).isEqualTo(LocalDate.parse("2026-09-30"));

        cancel("ADMIN", contract, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CANCELLED"))
           .andExpect(jsonPath("$.version").value(1))
           .andExpect(jsonPath("$.openingBalance.status").value("CANCELLED"))
           .andExpect(jsonPath("$.openingBalance.version").value(1));

        assertThat(data.count("select count(*) from occupancy where source_id = ?", contract)).isZero();
        assertThat(data.count("select count(*) from meter_reading where contract_id = ?", contract)).isZero();
        assertThat(data.count("select count(*) from handover where contract_id = ?", contract)).isZero();
        assertThat(data.count("select count(*) from contract_billing_state where contract_id = ?", contract)).isZero();
        assertThat(latestEvent(RoutingKeys.CONTRACT_UPSERTED, contract))
                .containsEntry("version", 1L).containsEntry("status", "CANCELLED");
        assertThat(latestEvent(RoutingKeys.OPENING_BALANCE_UPSERTED, contract))
                .containsEntry("version", 1L).containsEntry("status", "CANCELLED").containsEntry("deposit", "6000000");
        assertThat(events(RoutingKeys.CONTRACT_UPSERTED)).isEqualTo(2);
        assertThat(events(RoutingKeys.OPENING_BALANCE_UPSERTED)).isEqualTo(2);
        // T không còn chịu ảnh hưởng của số dư đã hủy.
        assertThat(receivables.rentCalculatedThrough(contract)).isNull();
        assertThat(receivables.openingRentPaidThrough(contract)).isEmpty();

        mvc.perform(get("/v1/contracts/" + contract).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.status").value("CANCELLED"))
           .andExpect(jsonPath("$.openingBalance.status").value("CANCELLED"))
           .andExpect(jsonPath("$.openingBalance.version").value(1));

        // Đã hủy: sửa, hủy lại đều 409.
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-09-30", null, 1))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
        cancel("ADMIN", contract, 1)
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
    }

    @Test void cancelWithStaleVersionIs409() throws Exception {
        UUID contract = importP202();
        cancel("ADMIN", contract, 1)
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        assertThat(jdbc.queryForObject("select status from contract where id = ?", String.class, contract))
                .isEqualTo("ACTIVE");
    }

    @Test void cancelAfterFirstPeriodReceivableIs409() throws Exception {
        UUID contract = importP202();
        data.close(readyPeriod9(), 0).andExpect(status().isOk());
        long outbox = data.count("select count(*) from outbox_event");

        cancel("ADMIN", contract, contractVersion(contract))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("OPENING_BALANCE_LOCKED"));

        assertThat(jdbc.queryForObject("select status from contract where id = ?", String.class, contract))
                .isEqualTo("ACTIVE");
        assertThat(data.count("select count(*) from occupancy where source_id = ?", contract)).isEqualTo(1);
        assertThat(data.count("select count(*) from outbox_event")).isEqualTo(outbox);
    }

    @Test void cancelWithLockedHandoverIs409() throws Exception {
        UUID contract = importP202();
        String handover = JsonPath.read(mvc.perform(post("/v1/contracts/" + contract + "/handovers")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"kind\":\"CHECK_IN\",\"performedOn\":\"2026-09-20\",\"notes\":\"Lập bổ sung\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(post("/v1/handovers/" + handover + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"lockNote\":\"Khách không ký\",\"version\":0}"))
           .andExpect(status().isOk());

        cancel("ADMIN", contract, 0)
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("IMPORT_HAS_LOCKED_HANDOVER"));
        assertThat(jdbc.queryForObject("select status from contract where id = ?", String.class, contract))
                .isEqualTo("ACTIVE");
        assertThat(data.count("select count(*) from handover where contract_id = ?", contract)).isEqualTo(1);
    }

    @Test void handoverOfCancelledContractCannotBeLocked() throws Exception {
        // Biên bản nháp lập xen lúc hủy (lập chỉ đọc trạng thái hợp đồng, không khóa) có thể còn lại trên hợp đồng đã
        // hủy: khóa nó thì 409, nên không bao giờ có biên bản đã khóa trên hợp đồng nhập đã hủy.
        UUID contract = importP202();
        cancel("ADMIN", contract, 0).andExpect(status().isOk());
        UUID handover = UUID.randomUUID();
        jdbc.update("""
                insert into handover (id, contract_id, kind, status, performed_on, notes, supplementary, version,
                                      created_at, created_by, updated_at, updated_by)
                values (?, ?, 'CHECK_IN', 'DRAFT', date '2026-09-20', 'Lập xen', true, 0, now(), 't', now(), 't')""",
                handover, contract);

        mvc.perform(post("/v1/handovers/" + handover + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"lockNote\":\"Khách không ký\",\"version\":0}"))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("CONTRACT_NOT_ACTIVE"));
        assertThat(jdbc.queryForObject("select status from handover where id = ?", String.class, handover))
                .isEqualTo("DRAFT");
    }

    @Test void unitCanBeImportedAgainAfterCancel() throws Exception {
        UUID first = importP202();
        cancel("ADMIN", first, 0).andExpect(status().isOk());

        // Cùng phòng, cùng ngày, cùng đồng hồ: nhập lại ngay được (dòng lịch và lần đọc mở đầu cũ đã bỏ).
        UUID second = importP202();
        assertThat(second).isNotEqualTo(first);
        assertThat(data.count("select count(*) from occupancy")).isEqualTo(1);
        assertThat(data.count("select count(*) from meter_reading where contract_id = ? and kind = 'MOVE_IN'",
                second)).isEqualTo(2);
        assertThat(receivables.rentCalculatedThrough(second)).isEqualTo(LocalDate.parse("2026-09-30"));

        // Kỳ 9 tính hợp đồng mới, không đụng hợp đồng đã hủy.
        data.close(readyPeriod9(), 0).andExpect(status().isOk());
        assertThat(data.count("select count(*) from receivable where contract_id = ?", first)).isZero();
        assertThat(data.count("select count(*) from receivable where contract_id = ?", second)).isEqualTo(1);
    }

    @Test void cancelRacingPeriodCloseIsSerialized() throws Exception {
        // Hủy cùng lúc chốt kỳ 9: hoặc hủy xong trước (kỳ không có bản tính cho hợp đồng), hoặc kỳ chốt trước (hủy 409).
        UUID contract = importP202();
        UUID p9 = readyPeriod9();
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        String cancelled;
        String closed;
        try {
            Future<String> cancelling = pool.submit(() -> {
                go.await();
                return outcome(cancel("ADMIN", contract, 0).andReturn().getResponse());
            });
            Future<String> closing = pool.submit(() -> {
                go.await();
                return outcome(data.close(p9, 0).andReturn().getResponse());
            });
            go.countDown();
            cancelled = cancelling.get();
            closed = closing.get();
        } finally {
            pool.shutdownNow();
        }

        assertThat(closed).isEqualTo("200");
        assertThat(cancelled).isIn("200", "409 OPENING_BALANCE_LOCKED");
        long receivableCount = data.count("select count(*) from receivable where contract_id = ?", contract);
        String status = jdbc.queryForObject("select status from contract where id = ?", String.class, contract);
        if (cancelled.equals("200")) {
            assertThat(status).isEqualTo("CANCELLED");
            assertThat(receivableCount).isZero();
        } else {
            assertThat(status).isEqualTo("ACTIVE");
            assertThat(receivableCount).isEqualTo(1);
        }
    }

    // ---- Vòng sửa 1 (phán quyết R10, minor 1, minor 2) ----

    private ResultActions addCharge(UUID contract) throws Exception {
        return mvc.perform(post("/v1/contracts/" + contract + "/one-off-charges").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"kind\":\"ONE_OFF\",\"description\":\"Thay bóng đèn\",\"amountVnd\":50000}"));
    }

    @Test void cancelWithOneOffChargeIs409() throws Exception {
        // R10: khoản phát sinh của hợp đồng bị hủy không lên bản tính nào; người vận hành xóa khoản trước.
        UUID contract = importP202();
        data.openPeriod(property, "2026-09");
        String charge = JsonPath.read(addCharge(contract).andExpect(status().isCreated()).andReturn().getResponse()
                .getContentAsString(), "$.id");

        cancel("ADMIN", contract, 0)
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("IMPORT_HAS_CHARGES"));
        assertThat(jdbc.queryForObject("select status from contract where id = ?", String.class, contract))
                .isEqualTo("ACTIVE");

        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(
                "/v1/one-off-charges/" + charge).param("version", "0").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNoContent());
        cancel("ADMIN", contract, 0).andExpect(status().isOk());
    }

    @Test void cancelWaitsForOpenPeriodChargeWriterAndSeesItsCharge() throws Exception {
        // Một kết nối riêng giữ khóa chia sẻ dòng kỳ đang mở (như thêm khoản phát sinh) và chèn một khoản cho hợp đồng
        // trong cùng giao dịch. Hủy phải chờ; nhả ra thì hủy thấy khoản đó và 409.
        UUID contract = importP202();
        UUID p9 = data.openPeriod(property, "2026-09");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (java.sql.Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var st = holder.createStatement()) {
                st.execute("select id from billing_period where id = '" + p9 + "' for share");
                st.execute("""
                        insert into one_off_charge (id, contract_id, period_id, kind, description, amount_vnd, version,
                                                    created_at, created_by, updated_at, updated_by)
                        values ('%s', '%s', '%s', 'ONE_OFF', 'Thay bóng đèn', 50000, 0, now(), 't', now(), 't')"""
                        .formatted(UUID.randomUUID(), contract, p9));
            }
            Future<MockHttpServletResponse> running = pool.submit(() -> cancel("ADMIN", contract, 0).andReturn()
                    .getResponse());
            try {
                running.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
                throw new AssertionError("Hủy phải chờ khóa của kỳ đang mở, nhưng đã xong");
            } catch (java.util.concurrent.TimeoutException waiting) {
                // đúng: đang chờ
            }
            holder.commit();
            assertThat(outcome(running.get(30, java.util.concurrent.TimeUnit.SECONDS)))
                    .isEqualTo("409 IMPORT_HAS_CHARGES");
        } finally {
            pool.shutdownNow();
        }
        assertThat(jdbc.queryForObject("select status from contract where id = ?", String.class, contract))
                .isEqualTo("ACTIVE");
    }

    @Test void chargeAddedAfterWaitingOnCancelledContractIs409() throws Exception {
        // Mặt kia của R10: một kết nối riêng làm như hủy (khóa ghi dòng kỳ đang mở, đổi hợp đồng sang CANCELLED). Thêm
        // khoản đã đọc hợp đồng còn ACTIVE rồi chờ dòng kỳ; nhả ra thì phải 409 CONTRACT_NOT_ACTIVE, không chèn.
        UUID contract = importP202();
        UUID p9 = data.openPeriod(property, "2026-09");
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (java.sql.Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var st = holder.createStatement()) {
                st.execute("select id from billing_period where id = '" + p9 + "' for no key update");
            }
            Future<MockHttpServletResponse> running = pool.submit(() -> addCharge(contract).andReturn().getResponse());
            try {
                running.get(1500, java.util.concurrent.TimeUnit.MILLISECONDS);
                throw new AssertionError("Thêm khoản phải chờ khóa của kỳ đang mở, nhưng đã xong");
            } catch (java.util.concurrent.TimeoutException waiting) {
                // đúng: đang chờ
            }
            try (var st = holder.createStatement()) {
                st.execute("update contract set status = 'CANCELLED', version = version + 1 where id = '" + contract
                        + "'");
            }
            holder.commit();
            assertThat(outcome(running.get(30, java.util.concurrent.TimeUnit.SECONDS)))
                    .isEqualTo("409 CONTRACT_NOT_ACTIVE");
        } finally {
            pool.shutdownNow();
        }
        assertThat(data.count("select count(*) from one_off_charge where contract_id = ?", contract)).isZero();
    }

    @Test void chargeRacingCancelNeverLeavesChargeOnCancelledContract() throws Exception {
        UUID contract = importP202();
        data.openPeriod(property, "2026-09");
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        String added;
        String cancelled;
        try {
            Future<String> adding = pool.submit(() -> {
                go.await();
                return outcome(addCharge(contract).andReturn().getResponse());
            });
            Future<String> cancelling = pool.submit(() -> {
                go.await();
                return outcome(cancel("ADMIN", contract, 0).andReturn().getResponse());
            });
            go.countDown();
            added = adding.get();
            cancelled = cancelling.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(added + " / " + cancelled).isIn("201 / 409 IMPORT_HAS_CHARGES",
                "409 CONTRACT_NOT_ACTIVE / 200");
        String status = jdbc.queryForObject("select status from contract where id = ?", String.class, contract);
        long charges = data.count("select count(*) from one_off_charge where contract_id = ?", contract);
        assertThat(status.equals("CANCELLED") && charges > 0).as("hợp đồng đã hủy còn khoản phát sinh").isFalse();
    }

    @Test void handoverCreateRacingCancelNeverLeavesHandoverOnCancelledContract() throws Exception {
        UUID contract = importP202();
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        String created;
        String cancelled;
        try {
            Future<String> creating = pool.submit(() -> {
                go.await();
                return outcome(mvc.perform(post("/v1/contracts/" + contract + "/handovers")
                        .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                        .content("{\"kind\":\"CHECK_IN\",\"performedOn\":\"2026-09-20\",\"notes\":\"Lập bổ sung\"}"))
                        .andReturn().getResponse());
            });
            Future<String> cancelling = pool.submit(() -> {
                go.await();
                return outcome(cancel("ADMIN", contract, 0).andReturn().getResponse());
            });
            go.countDown();
            created = creating.get();
            cancelled = cancelling.get();
        } finally {
            pool.shutdownNow();
        }
        assertThat(created).isIn("201", "409 CONTRACT_NOT_ACTIVE");
        assertThat(cancelled).isIn("200", "409 CONCURRENT_UPDATE");
        String status = jdbc.queryForObject("select status from contract where id = ?", String.class, contract);
        long handovers = data.count("select count(*) from handover where contract_id = ?", contract);
        assertThat(status.equals("CANCELLED") && handovers > 0).as("hợp đồng đã hủy còn biên bản").isFalse();
    }

    @Test void editWithOldBalanceVersionAfterFeesOnlyEditIs409() throws Exception {
        UUID contract = importP202();
        edit("ADMIN", contract, balance(6_000_000, 0, null, "2026-09-30", "2026-09", 0))
           .andExpect(status().isOk()).andExpect(jsonPath("$.openingBalance.version").value(1));

        edit("ADMIN", contract, balance(5_000_000, 0, null, "2026-09-30", null, 0))
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
        assertThat(jdbc.queryForObject("select deposit_vnd from contract where id = ?", Long.class, contract))
                .isEqualTo(6_000_000);
    }

    // ---- Phát lại (Q-38) ----

    @Test void republishIncludesOpeningBalances() throws Exception {
        UUID cancelled = importP202();
        cancel("ADMIN", cancelled, 0).andExpect(status().isOk());
        UUID active = importP202();
        edit("ADMIN", active, balance(6_000_000, 300_000, "Nợ phí dịch vụ", "2026-09-30", null, 0))
           .andExpect(status().isOk());
        jdbc.update("delete from outbox_event");

        mvc.perform(post("/v1/admin/republish").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isAccepted())
           .andExpect(jsonPath("$.contracts").value(2))
           .andExpect(jsonPath("$.openingBalances").value(2));

        // Mỗi số dư một tin với phiên bản đang lưu, không tăng; cả số dư đã hủy.
        assertThat(events(RoutingKeys.OPENING_BALANCE_UPSERTED)).isEqualTo(2);
        assertThat(latestEvent(RoutingKeys.OPENING_BALANCE_UPSERTED, cancelled))
                .containsEntry("version", 1L).containsEntry("status", "CANCELLED");
        assertThat(latestEvent(RoutingKeys.OPENING_BALANCE_UPSERTED, active))
                .containsEntry("version", 1L).containsEntry("status", "ACTIVE")
                .containsEntry("description", "Nợ phí dịch vụ");
        assertThat(balanceVersion(cancelled)).isEqualTo(1);
        assertThat(balanceVersion(active)).isEqualTo(1);
    }

    /**
     * Đợt sửa cuối kế hoạch 2e: kỳ đã chốt mà bỏ qua hợp đồng nhập vì không có gì để thu ({@code NOTHING_TO_CHARGE},
     * không có bản tính) không khóa số dư mở đầu ("chưa có bản tính" không phải "chưa có kỳ nào tính"): vẫn sửa được,
     * hủy được; và kỳ sau thu tiền thuê từ ngày sau mốc đã sửa, mỗi ngày đúng một lần.
     */
    @Test void editAndCancelStayAllowedAfterAPeriodSkippedTheContractAsNothingToCharge() throws Exception {
        // Villa không đồng hồ, không khoản phí; hai căn nhập, đã trả đến 31/12: kỳ 10 không có gì để thu.
        UUID villa = data.property("Villa", true);
        UUID kept = data.importContract(data.unit(villa, "VILLA-A"), tenant, "2026-06-01", null, 30_000_000,
                "2026-12-31", null, null, null);
        UUID cancelled = data.importContract(data.unit(villa, "VILLA-B"), data.tenant("Đặng Minh Khoa", "0903000999"),
                "2026-06-01", null, 20_000_000, "2026-12-31", null, null, null);
        UUID p10 = data.openPeriod(villa, "2026-10");
        String closed = data.close(p10, 0).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> reasons = JsonPath.read(closed, "$.skipped[*].reason");
        assertThat(reasons).containsExactly("NOTHING_TO_CHARGE", "NOTHING_TO_CHARGE");
        assertThat(data.count("select count(*) from receivable where contract_id in (?, ?)", kept, cancelled)).isZero();

        // Sửa mốc của căn A lùi về 31/10 (khách thật ra chỉ trả đến hết tháng 10): được, phiên bản số dư 0 → 1.
        edit("ADMIN", kept, balance(30_000_000, 0, null, "2026-10-31", null, balanceVersion(kept)))
           .andExpect(status().isOk());
        assertThat(balanceVersion(kept)).isEqualTo(1);
        // Hủy căn B: được.
        cancel("ADMIN", cancelled, contractVersion(cancelled)).andExpect(status().isOk());
        assertThat(jdbc.queryForObject("select status from contract where id = ?", String.class, cancelled))
                .isEqualTo("CANCELLED");

        // Kỳ 11 (trả trước, lịch mặc định): tiền thuê căn A từ 01/11, nối liền, không ngày nào thu hai lần; căn B không có gì.
        clock.set("2026-10-26");
        UUID p11 = data.openPeriod(villa, "2026-11");
        data.close(p11, 0).andExpect(status().isOk());
        List<Map<String, Object>> rent = rentLines(kept);
        assertThat(rent).isNotEmpty();
        assertThat(rent.get(0)).containsEntry("from", "2026-11-01");
        assertRentCoverageFollows(kept);
        assertThat(rent.get(rent.size() - 1)).containsEntry("to", "2026-12-31");
        assertThat(rent).allSatisfy(l -> assertThat(l.get("amount")).isEqualTo(30_000_000L));
        assertThat(data.count("select count(*) from receivable where contract_id = ?", cancelled)).isZero();
    }
}
