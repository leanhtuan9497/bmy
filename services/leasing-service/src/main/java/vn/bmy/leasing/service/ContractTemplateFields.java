package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.RentTiming;
import vn.bmy.leasing.entity.ScheduleKind;

/**
 * Các trường điền sẵn của mẫu hợp đồng (kế hoạch 2e, việc 6; Q-49): một danh sách duy nhất, vừa là nội dung của
 * {@code GET /v1/contract-template/fields}, vừa là nơi dựng bản đồ giá trị khi sinh tệp, nên hai bên không lệch nhau.
 * Danh sách và cách đọc là đề xuất của nhóm xây, chờ mẫu thật và duyệt của chủ dự án.
 *
 * <p>Mọi trường luôn có trong bản đồ giá trị và không bao giờ {@code null} (thiếu dữ liệu: chuỗi rỗng). Mọi giá trị bỏ
 * ký tự XML 1.0 không cho phép và ký tự điều khiển C0 trừ tab và xuống dòng ({@link #sanitize}). Tiền có dấu chấm ngăn
 * nghìn ({@code 6.000.000}); ngày {@code dd/MM/yyyy}. Java thuần.
 */
public final class ContractTemplateFields {

    /** Một trường: tên dùng trong mẫu ({@code {{ten}}}), mô tả, ví dụ (theo dữ liệu mẫu P.202). */
    public record Field(String name, String description, String example) {
    }

    /** Một người ở cùng; phần nào thiếu thì bỏ khỏi dòng. */
    public record OccupantLine(String fullName, String idNumber, String relation) {
    }

    /**
     * Dữ liệu một hợp đồng, đã đọc xong (không còn đụng database). Trường dạng chữ có thể {@code null}.
     *
     * @param rentAtStart giá thuê của giai đoạn giá có hiệu lực tại ngày bắt đầu hợp đồng
     * @param feeLines    mỗi khoản phí áp cho hợp đồng một dòng, đã dựng sẵn
     * @param today       hôm nay theo giờ Việt Nam (bean {@code Clock})
     */
    public record Data(String ownerName, String propertyName, String propertyAddress, String unitCode, String unitName,
            String tenantName, String idNumber, LocalDate dateOfBirth, String nationality, String phone, String email,
            List<OccupantLine> occupants, LocalDate startDate, LocalDate endDate, long rentAtStart, long depositVnd,
            PaymentSchedule schedule, List<String> feeLines, LocalDate today) {
    }

    private record Definition(Field field, Function<Data, String> value) {
    }

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private static final List<Definition> DEFINITIONS = List.of(
            def("ten_chu_nha", "Tên chủ nhà của cơ sở (bản sao từ Tài sản)", "[TÊN CỦA BẠN]", Data::ownerName),
            def("ten_co_so", "Tên cơ sở", "Apartment", Data::propertyName),
            def("dia_chi_co_so", "Địa chỉ cơ sở; chưa có thì để trống", "[ĐỊA CHỈ CƠ SỞ]", Data::propertyAddress),
            def("ma_phong", "Mã phòng", "P.202", Data::unitCode),
            def("ten_phong", "Tên phòng", "Phòng 202", Data::unitName),
            def("ten_khach", "Họ tên khách đứng tên hợp đồng", "Phạm Quốc Bảo", Data::tenantName),
            def("so_giay_to", "Số giấy tờ (CCCD, hộ chiếu) của khách; thiếu thì để trống", "[SỐ GIẤY TỜ]",
                    Data::idNumber),
            def("ngay_sinh", "Ngày sinh của khách, dd/MM/yyyy; thiếu thì để trống", "[NGÀY SINH]",
                    d -> date(d.dateOfBirth())),
            def("quoc_tich", "Quốc tịch của khách; thiếu thì để trống", "Việt Nam", Data::nationality),
            def("dien_thoai", "Số điện thoại của khách; thiếu thì để trống", "[SỐ ĐIỆN THOẠI]", Data::phone),
            def("email", "Email của khách; thiếu thì để trống", "[EMAIL]", Data::email),
            def("so_nguoi_o", "Số người ở, kể cả khách đứng tên", "2", d -> String.valueOf(1 + d.occupants().size())),
            def("nguoi_o_cung", "Người ở cùng, mỗi người một dòng \"Họ tên, số giấy tờ, quan hệ\" (phần thiếu bị bỏ); "
                    + "không có thì để trống", "[HỌ TÊN], [SỐ GIẤY TỜ], Vợ", ContractTemplateFields::occupants),
            def("ngay_bat_dau", "Ngày bắt đầu hợp đồng, dd/MM/yyyy", "01/06/2026", d -> date(d.startDate())),
            def("ngay_ket_thuc", "Ngày kết thúc hợp đồng, dd/MM/yyyy; không thời hạn thì ghi \"không thời hạn\"",
                    "31/05/2027", d -> d.endDate() == null ? "không thời hạn" : date(d.endDate())),
            def("tien_thue", "Giá thuê một tháng tại ngày bắt đầu hợp đồng (giai đoạn giá có hiệu lực ngày đó; giá "
                    + "tăng sau này ghi ở phụ lục), dấu chấm ngăn nghìn", "6.000.000", d -> money(d.rentAtStart())),
            def("tien_thue_bang_chu", "Giá thuê tại ngày bắt đầu, bằng chữ", "Sáu triệu đồng",
                    d -> VietnameseAmountWords.of(d.rentAtStart())),
            def("tien_coc", "Tiền cọc của hợp đồng, dấu chấm ngăn nghìn", "6.000.000", d -> money(d.depositVnd())),
            def("tien_coc_bang_chu", "Tiền cọc bằng chữ", "Sáu triệu đồng",
                    d -> VietnameseAmountWords.of(d.depositVnd())),
            def("lich_dong_tien", "Một câu theo lịch đóng tiền của hợp đồng", "Trả trước, hạn đóng ngày 5 hằng tháng",
                    d -> scheduleSentence(d.schedule(), d.startDate())),
            def("cac_khoan_phi", "Mỗi khoản phí áp cho hợp đồng một dòng: tên và đơn giá hiện hành (đã tính ghi đè "
                    + "của hợp đồng, tại hôm nay hoặc ngày bắt đầu nếu sau hôm nay); điện nước bậc thang ghi \"theo "
                    + "bảng giá bậc thang của cơ sở\"; không có khoản nào thì để trống",
                    "Điện: theo bảng giá bậc thang của cơ sở\nNước: 17.000 đồng/m³\nPhí dịch vụ: 300.000 đồng/tháng",
                    d -> String.join("\n", d.feeLines())),
            def("ngay_lap", "Ngày sinh tệp (hôm nay), dd/MM/yyyy", "04/12/2026", d -> date(d.today())),
            def("ngay_lap_chu", "Ngày sinh tệp viết theo lối văn bản", "ngày 04 tháng 12 năm 2026",
                    d -> String.format("ngày %02d tháng %02d năm %d", d.today().getDayOfMonth(),
                            d.today().getMonthValue(), d.today().getYear())));

    private ContractTemplateFields() {
    }

    private static Definition def(String name, String description, String example, Function<Data, String> value) {
        return new Definition(new Field(name, description, example), value);
    }

    /** Mọi trường, theo thứ tự cố định. */
    public static List<Field> fields() {
        return DEFINITIONS.stream().map(Definition::field).toList();
    }

    /** Tên mọi trường. */
    public static List<String> names() {
        return DEFINITIONS.stream().map(d -> d.field().name()).toList();
    }

    /** Bản đồ giá trị đủ mọi trường, theo thứ tự của {@link #fields()}; không giá trị nào {@code null}. */
    public static Map<String, String> values(Data data) {
        Map<String, String> values = new LinkedHashMap<>();
        for (Definition d : DEFINITIONS) {
            String value = d.value().apply(data);
            values.put(d.field().name(), sanitize(value == null ? "" : value));
        }
        return values;
    }

    /** {@code 6000000} → {@code 6.000.000}. */
    static String money(long vnd) {
        String digits = Long.toString(Math.abs(vnd));
        StringBuilder sb = new StringBuilder();
        int lead = digits.length() % 3 == 0 ? 3 : digits.length() % 3;
        sb.append(digits, 0, lead);
        for (int i = lead; i < digits.length(); i += 3) {
            sb.append('.').append(digits, i, i + 3);
        }
        return (vnd < 0 ? "-" : "") + sb;
    }

    private static String date(LocalDate d) {
        return d == null ? "" : d.format(DATE);
    }

    private static String occupants(Data d) {
        return d.occupants().stream().map(o -> joinPresent(o.fullName(), o.idNumber(), o.relation()))
                .filter(s -> !s.isEmpty()).collect(Collectors.joining("\n"));
    }

    private static String joinPresent(String... parts) {
        List<String> present = new ArrayList<>();
        for (String p : parts) {
            if (p != null && !p.isBlank()) {
                present.add(p.strip());
            }
        }
        return String.join(", ", present);
    }

    /**
     * Một câu theo lịch đóng tiền (bản thiết kế 7.2b, Q-01). Ngày cố định: "Trả trước, hạn đóng ngày 5 hằng tháng",
     * "Trả sau, hạn đóng ngày 5 tháng kế tiếp"; ngày 0: "hạn đóng vào ngày cuối mỗi tháng", "... vào ngày cuối của
     * tháng kế tiếp". Theo ngày bắt đầu: hạn là ngày bắt đầu hằng
     * tháng, tháng thiếu ngày đó thì ngày cuối tháng (Q-03).
     */
    static String scheduleSentence(PaymentSchedule schedule, LocalDate startDate) {
        String timing = schedule.timing() == RentTiming.PREPAID ? "Trả trước" : "Trả sau";
        if (schedule.kind() == ScheduleKind.FIXED_DAY) {
            boolean prepaid = schedule.timing() == RentTiming.PREPAID;
            if (schedule.dueDay() == PaymentSchedule.END_OF_MONTH) {
                return timing + ", hạn đóng vào ngày cuối " + (prepaid ? "mỗi tháng" : "của tháng kế tiếp");
            }
            return timing + ", hạn đóng ngày " + schedule.dueDay() + (prepaid ? " hằng tháng" : " tháng kế tiếp");
        }
        int day = startDate.getDayOfMonth();
        String note = "tháng thuê tính từ ngày bắt đầu hợp đồng"
                + (day > 28 ? "; tháng không có ngày " + day + " thì đóng ngày cuối tháng" : "");
        return timing + ", hạn đóng ngày " + day + " hằng tháng"
                + (schedule.timing() == RentTiming.POSTPAID ? ", khi hết mỗi tháng thuê" : "") + " (" + note + ")";
    }

    /**
     * Bỏ ký tự XML 1.0 không cho phép và ký tự điều khiển C0 trừ tab, xuống dòng ({@code \r} cũng bị bỏ): mã dưới
     * 0x20 khác 0x09, 0x0A; nửa cặp thay thế lẻ; U+FFFE, U+FFFF.
     */
    static String sanitize(String value) {
        StringBuilder sb = null;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean keep;
            int width = 1;
            if (Character.isHighSurrogate(c)) {
                keep = i + 1 < value.length() && Character.isLowSurrogate(value.charAt(i + 1));
                width = keep ? 2 : 1;
            } else if (Character.isLowSurrogate(c)) {
                keep = false;
            } else {
                keep = c == '\t' || c == '\n' || (c >= 0x20 && c != 0xFFFE && c != 0xFFFF);
            }
            if (keep) {
                if (sb != null) {
                    sb.append(value, i, i + width);
                }
            } else if (sb == null) {
                sb = new StringBuilder(value.length()).append(value, 0, i);
            }
            i += width - 1;
        }
        return sb == null ? value : sb.toString();
    }
}
