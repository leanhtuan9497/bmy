package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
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

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;
import vn.bmy.leasing.controller.PeriodTestData;
import vn.bmy.leasing.controller.SamplePeriod11;
import vn.bmy.leasing.controller.SamplePeriod11.Room;

/**
 * Dựng lại kỳ 11/2026 của Apartment theo {@code du-lieu-mau.md} mục 3–5 rồi chốt qua API: 10 bản tính, tổng
 * 67.004.500 ₫, từng phòng đúng cột "Tổng". P.201 không dựng (báo trả thuộc 2d).
 *
 * <p>Qua API: bảng giá, phòng có đồng hồ, khách, hợp đồng và kích hoạt, lần đọc nhận phòng của P.304, mở kỳ 11, chỉ
 * số 25/11, khoản phát sinh của P.102, xác nhận bất thường P.305, chốt kỳ. Bằng SQL (quá khứ không tới được với đồng
 * hồ cố định): cơ sở và bản sao phòng, kỳ 10 đã chốt, chỉ số 25/10 (kỳ 10), bản tính kỳ 10 với dòng tiền thuê tháng
 * 11 (T = 30/11) và con trỏ phí 2026-10 của chín hợp đồng cũ.
 */
@AutoConfigureMockMvc
@Import(PeriodCloseSampleDataTest.FixedClock.class)
public class PeriodCloseSampleDataTest extends IntegrationTestBase {

    /**
     * Hôm nay là 25/11/2026 17:40 giờ Việt Nam, lúc chốt kỳ 11 trong dữ liệu mẫu. Công khai để các test cần cùng thời
     * điểm dùng chung (cùng đồng hồ thì cùng Spring context).
     */
    @TestConfiguration
    public static class FixedClock {
        @Bean @Primary Clock testClock() {
            return Clock.fixed(Instant.parse("2026-11-25T10:40:00Z"), ZoneId.of("Asia/Ho_Chi_Minh"));
        }
    }


    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;

    @BeforeEach void setUp() {
        data = new PeriodTestData(mvc, jdbc);
        data.cleanUp();
    }

    @AfterEach void cleanUp() {
        data.cleanUp();
    }

    private String where(String routingKey) {
        return " from outbox_event where routing_key = '" + routingKey + "'";
    }

    @Test void apartmentPeriod11MatchesSampleData() throws Exception {
        SamplePeriod11 sample = SamplePeriod11.prepare(data, mvc, jdbc);
        UUID p11 = sample.periodId;
        Map<String, UUID> contracts = sample.contracts;


        String json = data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.period.id").value(p11.toString()))
           .andExpect(jsonPath("$.period.status").value("CLOSED"))
           .andExpect(jsonPath("$.period.closedAt").value("2026-11-25T10:40:00Z"))
           .andExpect(jsonPath("$.period.receivableCount").value(10))
           .andExpect(jsonPath("$.period.version").value(1))
           .andExpect(jsonPath("$.receivables.length()").value(10))
           .andExpect(jsonPath("$.skipped.length()").value(0))
           .andReturn().getResponse().getContentAsString();

        // Từng phòng đúng cột "Tổng"; tổng cộng 67.004.500; mọi bản tính phát hành 26/11, hạn 05/12.
        Map<String, Long> totals = new HashMap<>();
        long sum = 0;
        List<Map<String, Object>> receivables = JsonPath.read(json, "$.receivables");
        for (Map<String, Object> r : receivables) {
            long total = ((Number) r.get("totalVnd")).longValue();
            totals.put((String) r.get("unitCode"), total);
            sum += total;
            assertThat(r.get("issueDate")).isEqualTo("2026-11-26");
            assertThat(r.get("dueDate")).isEqualTo("2026-12-05");
        }
        assertThat(sum).isEqualTo(67_004_500L);
        for (Room room : SamplePeriod11.ROOMS) {
            assertThat(totals.get(room.code())).as(room.code()).isEqualTo(room.total());
        }
        List<String> p203Tenant = JsonPath.read(json, "$.receivables[?(@.unitCode == 'P.203')].tenantName");
        assertThat(p203Tenant).containsExactly("Hoàng Mai Chi");

        assertThat(data.count("select count(*) from receivable where period_id = ? and kind = 'PERIOD'", p11))
                .isEqualTo(10);
        assertThat(data.count("select sum(total_vnd) from receivable where period_id = ?", p11))
                .isEqualTo(67_004_500L);
        assertThat(jdbc.queryForObject("select status from billing_period where id = ?", String.class, p11))
                .isEqualTo("CLOSED");
        assertThat(data.count("select receivable_count from billing_period where id = ?", p11)).isEqualTo(10);

        // P.203: đủ dòng như hóa đơn mẫu HD2611P203.
        List<Map<String, Object>> p203 = jdbc.queryForList("""
                select l.type, l.description, l.quantity, l.unit_price_vnd, l.amount_vnd, l.period_from, l.period_to,
                       l.reading_from, l.reading_to
                from receivable_line l join receivable r on r.id = l.receivable_id
                where r.period_id = ? and r.contract_id = ? order by l.position""", p11, contracts.get("P.203"));
        assertThat(p203).extracting(l -> l.get("description")).containsExactly(
                "Tiền thuê 01/12/2026–31/12/2026", "Điện kỳ 11/2026 bậc 1 (0–100)", "Điện kỳ 11/2026 bậc 2 (101–200)",
                "Nước kỳ 11/2026", "Phí dịch vụ tháng 11/2026");
        assertThat(p203).extracting(l -> ((Number) l.get("amount_vnd")).longValue())
                .containsExactly(6_000_000L, 200_000L, 112_500L, 187_000L, 300_000L);
        assertThat(p203.get(1).get("period_from").toString()).isEqualTo("2026-10-26");
        assertThat(p203.get(1).get("period_to").toString()).isEqualTo("2026-11-25");
        assertThat(((Number) p203.get(1).get("reading_from")).longValue()).isEqualTo(4182);
        assertThat(((Number) p203.get(1).get("reading_to")).longValue()).isEqualTo(4327);

        // P.304: điện nước từ lần đọc nhận phòng (17/11–25/11), phí tháng 11 chia 15/30.
        List<Map<String, Object>> p304 = jdbc.queryForList("""
                select l.description, l.amount_vnd, l.period_from from receivable_line l
                join receivable r on r.id = l.receivable_id
                where r.period_id = ? and r.contract_id = ? order by l.position""", p11, contracts.get("P.304"));
        assertThat(p304).extracting(l -> ((Number) l.get("amount_vnd")).longValue())
                .containsExactly(6_500_000L, 60_000L, 34_000L, 150_000L);
        assertThat(p304.get(1).get("period_from").toString()).isEqualTo("2026-11-17");

        // Hai con trỏ: T = 31/12 với mọi hợp đồng; phí đã tính hết tháng 11. Bản tính giữ con trỏ nó bắt đầu từ (R1).
        for (Room room : SamplePeriod11.ROOMS) {
            UUID contract = contracts.get(room.code());
            assertThat(jdbc.queryForObject("select max(period_to) from receivable_line where contract_id = ? "
                    + "and type = 'RENT'", LocalDate.class, contract)).as(room.code()).isEqualTo("2026-12-31");
            assertThat(jdbc.queryForObject("select fees_charged_through from contract_billing_state "
                    + "where contract_id = ?", String.class, contract)).as(room.code()).isEqualTo("2026-11");
            assertThat(jdbc.queryForObject("select rent_through_before from receivable where period_id = ? "
                    + "and contract_id = ?", LocalDate.class, p11, contract)).as(room.code()).isEqualTo("2026-11-30");
            assertThat(jdbc.queryForObject("select fees_through_before from receivable where period_id = ? "
                    + "and contract_id = ?", String.class, p11, contract)).as(room.code())
                    .isEqualTo(room.code().equals("P.304") ? null : "2026-10");
        }

        // Sự kiện: kỳ CLOSED mang 10, trước mười ReceivableCalculated loại PERIOD.
        String period = where(RoutingKeys.BILLING_PERIOD_UPSERTED);
        assertThat(data.count("select count(*)" + period)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'status'" + period, String.class))
                .isEqualTo("CLOSED");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'receivableCount'" + period, String.class))
                .isEqualTo("10");
        assertThat(jdbc.queryForObject("select payload ->> 'aggregateVersion'" + period, String.class))
                .isEqualTo("1");
        assertThat(jdbc.queryForObject("select payload -> 'payload' ->> 'closedAt'" + period, String.class))
                .isNotNull();
        String receivable = where(RoutingKeys.RECEIVABLE_CALCULATED);
        assertThat(data.count("select count(*)" + receivable)).isEqualTo(10);
        assertThat(data.count("select count(*)" + receivable + " and payload -> 'payload' ->> 'kind' = 'PERIOD'"
                + " and payload -> 'payload' ->> 'issueDate' = '2026-11-26'"
                + " and payload -> 'payload' ->> 'dueDate' = '2026-12-05'"
                + " and payload -> 'payload' ->> 'periodMonth' = '2026-11'"
                + " and payload -> 'payload' ->> 'periodId' = '" + p11 + "'"
                + " and payload -> 'payload' ->> 'issueImmediately' = 'false'"
                + " and payload ->> 'aggregateVersion' = '1'")).isEqualTo(10);
        assertThat(data.count("select min(seq)" + receivable))
                .isGreaterThan(data.count("select max(seq)" + period));
        assertThat(data.count("select coalesce(sum((payload -> 'payload' -> 'lines' -> 0 ->> 'amountVnd')::bigint), 0)"
                + receivable)).isEqualTo(59_600_000L);
    }

    @Test void villaPeriodClosesWithOneRentOnlyReceivable() throws Exception {
        UUID propertyId = data.property("Villa", true);
        UUID unit = data.unit(propertyId, "VILLA");
        UUID tenant = data.tenant("Gia đình ông Park", "0903000999");
        UUID contract = data.draft(unit, tenant, "2026-09-01", "2027-02-28", 45_000_000);
        data.activate(contract);
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", 45_000_000, "2026-10-26", "2026-11-05");
        data.feesChargedThrough(contract, "2026-10");
        UUID p11 = data.openPeriod(propertyId, "2026-11");

        String json = data.close(p11, 0)
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.period.receivableCount").value(1))
           .andExpect(jsonPath("$.receivables.length()").value(1))
           .andExpect(jsonPath("$.receivables[0].unitCode").value("VILLA"))
           .andExpect(jsonPath("$.receivables[0].totalVnd").value(45_000_000))
           .andExpect(jsonPath("$.receivables[0].dueDate").value("2026-12-05"))
           .andReturn().getResponse().getContentAsString();
        UUID receivableId = UUID.fromString(JsonPath.read(json, "$.receivables[0].receivableId"));
        assertThat(jdbc.queryForList("select type from receivable_line where receivable_id = ?", String.class,
                receivableId)).containsExactly("RENT");
        assertThat(jdbc.queryForObject("select period_from from receivable_line where receivable_id = ?",
                LocalDate.class, receivableId)).isEqualTo("2026-12-01");
    }
}
