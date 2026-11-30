package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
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

    /** Một dòng của bảng mục 5 (và mục 4: khách, ngày, giá); chỉ số kỳ 10 và kỳ 11 của điện, nước. */
    record Room(String code, String tenant, String start, String end, long rent, long elecFrom, long elecTo,
                Long elecUsage10, long waterFrom, long waterTo, Long waterUsage10, long total) {
    }

    /** Mục 5. Chỉ số không có trong dữ liệu mẫu (trừ P.203, P.304, P.305) chọn từ 3.000 kWh và 200 m³. */
    static final List<Room> ROOMS = List.of(
            new Room("P.101", "Nguyễn Hoài An", "2025-07-01", "2027-06-30", 5_500_000, 3000, 3112, null, 200, 209, null,
                    6_183_000),
            new Room("P.102", "Vũ Đức Long", "2026-01-01", "2026-12-31", 5_500_000, 3000, 3096, null, 200, 208, null,
                    6_248_000),
            new Room("P.103", "Đỗ Thanh Tâm", "2026-04-01", "2027-03-31", 5_800_000, 3000, 3141, null, 200, 211, null,
                    6_589_500),
            new Room("P.104", "Lê Thu Hà", "2026-09-01", "2027-08-31", 5_800_000, 3000, 3128, null, 200, 210, null,
                    6_540_000),
            new Room("P.202", "Phạm Quốc Bảo", "2026-06-01", "2027-05-31", 6_000_000, 3000, 3133, null, 200, 210, null,
                    6_752_500),
            new Room("P.203", "Hoàng Mai Chi", "2026-05-01", "2027-04-30", 6_000_000, 4182, 4327, 135L, 318, 329, 10L,
                    6_799_500),
            new Room("P.204", "Đặng Anh Tú", "2026-02-01", "2027-01-31", 6_200_000, 3000, 3118, null, 200, 209, null,
                    6_898_000),
            new Room("P.301", "Trần Minh Khôi", "2026-10-01", "2027-09-30", 6_500_000, 3000, 3156, null, 200, 212, null,
                    7_344_000),
            new Room("P.304", "Ngô Bảo Trân", "2026-11-16", "2027-11-15", 6_500_000, 2740, 2770, null, 198, 200, null,
                    6_744_000),
            new Room("P.305", "Lý Nhật Nam", "2026-08-01", "2027-07-31", 5_800_000, 6118, 6380, 138L, 512, 522, 10L,
                    6_906_000));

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
        UUID propertyId = data.property("Apartment", true);
        data.sampleTariff(propertyId);

        // Kích hoạt khi chưa có kỳ nào chốt: hóa đơn đầu chỉ có tháng chứa ngày bắt đầu (không chồng tháng 11 của
        // bản tính kỳ 10 chèn sau).
        Map<String, UUID> contracts = new LinkedHashMap<>();
        Map<String, UUID[]> meters = new HashMap<>();
        int phone = 0;
        for (Room room : ROOMS) {
            UUID unit = data.unit(propertyId, room.code());
            UUID elec = data.meter(unit, "ELECTRICITY");
            UUID water = data.meter(unit, "WATER");
            UUID tenant = data.tenant(room.tenant(), "09030002" + String.format("%02d", phone++));
            UUID contract = data.draft(unit, tenant, room.start(), room.end(), room.rent());
            data.activate(contract);
            contracts.put(room.code(), contract);
            meters.put(room.code(), new UUID[] {elec, water});
            if (room.code().equals("P.304")) {
                // Nhận phòng 16/11: hóa đơn đầu (qua kích hoạt) đã thu 16/11–30/11; mốc điện nước là lần đọc nhận phòng.
                long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
                mvc.perform(put("/v1/contracts/" + contract + "/move-in-readings")
                                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                                .content("{\"readings\":[{\"meterId\":\"" + elec + "\",\"value\":" + room.elecFrom()
                                        + ",\"readingDate\":\"2026-11-16\"},{\"meterId\":\"" + water + "\",\"value\":"
                                        + room.waterFrom() + ",\"readingDate\":\"2026-11-16\"}],\"version\":" + version
                                        + "}"))
                   .andExpect(status().isOk());
            }
        }
        UUID p10 = data.closedPeriod(propertyId, "2026-10", "2026-10-25");
        for (Room room : ROOMS) {
            if (!room.code().equals("P.304")) {
                // Lịch sử (SQL): chỉ số 25/10 của kỳ 10, bản tính kỳ 10 thu tháng 11 (T = 30/11), phí đã tính hết tháng 10.
                UUID contract = contracts.get(room.code());
                UUID elec = meters.get(room.code())[0];
                UUID water = meters.get(room.code())[1];
                data.periodReading(p10, elec, contract, room.elecFrom(), room.elecUsage10(), "2026-10-25");
                data.periodReading(p10, water, contract, room.waterFrom(), room.waterUsage10(), "2026-10-25");
                data.periodReceivable(contract, p10, "2026-11-01", "2026-11-30", room.rent(), "2026-10-26",
                        "2026-11-05");
                data.feesChargedThrough(contract, "2026-10");
            }
        }

        UUID p11 = data.openPeriod(propertyId, "2026-11");
        for (Room room : ROOMS) {
            UUID[] m = meters.get(room.code());
            String elec = data.enter(p11, m[0], room.elecTo(), "2026-11-25");
            data.enter(p11, m[1], room.waterTo(), "2026-11-25");
            if (room.code().equals("P.305")) {
                // 262 kWh so với 138 kWh của kỳ trước: bị đánh dấu; đã kiểm tra, chỉ số đúng (máy lạnh hỏng).
                assertThat((Boolean) JsonPath.read(elec, "$.reading.anomaly")).isTrue();
                data.confirmAnomaly(elec);
            }
        }
        mvc.perform(post("/v1/contracts/" + contracts.get("P.102") + "/one-off-charges")
                        .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                        .content("{\"kind\":\"ONE_OFF\",\"description\":\"Thay bản lề tủ, lỗi do khách\","
                                + "\"amountVnd\":120000}"))
           .andExpect(status().isCreated());
        jdbc.update("delete from outbox_event");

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
        for (Room room : ROOMS) {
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
        for (Room room : ROOMS) {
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
