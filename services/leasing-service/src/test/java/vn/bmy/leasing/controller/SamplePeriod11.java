package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.TestJwt;

/**
 * Dữ liệu mẫu kỳ 11/2026 của Apartment ({@code du-lieu-mau.md} mục 3–5), dựng đến ngay trước lúc chốt: dùng chung cho
 * {@code PeriodCloseSampleDataTest} (chốt rồi kiểm từng số) và {@code PeriodSummaryApiTest} (tóm tắt kỳ đã chốt). Cần
 * đồng hồ cố định 25/11/2026 ({@code PeriodCloseSampleDataTest.FixedClock}).
 */
public final class SamplePeriod11 {

    /** Một dòng của bảng mục 5 (và mục 4: khách, ngày, giá); chỉ số kỳ 10 và kỳ 11 của điện, nước. */
    public record Room(String code, String tenant, String start, String end, long rent, long elecFrom, long elecTo,
                Long elecUsage10, long waterFrom, long waterTo, Long waterUsage10, long total) {
    }

    /** Mục 5. Chỉ số không có trong dữ liệu mẫu (trừ P.203, P.304, P.305) chọn từ 3.000 kWh và 200 m³. */
    public static final List<Room> ROOMS = List.of(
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

    public final UUID propertyId;
    public final UUID periodId;
    public final Map<String, UUID> contracts;

    private SamplePeriod11(UUID propertyId, UUID periodId, Map<String, UUID> contracts) {
        this.propertyId = propertyId;
        this.periodId = periodId;
        this.contracts = contracts;
    }

    /** Dựng mọi thứ đến sau khi xóa bảng chờ gửi; kỳ 11 còn mở, chưa chốt. */
    public static SamplePeriod11 prepare(PeriodTestData data, MockMvc mvc, JdbcTemplate jdbc) throws Exception {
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
        return new SamplePeriod11(propertyId, p11, contracts);
    }
}
