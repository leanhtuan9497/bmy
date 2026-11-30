package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.function.ToLongFunction;

import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.entity.ScheduleKind;
import vn.bmy.leasing.service.PeriodInput.FeeCharge;
import vn.bmy.leasing.service.PeriodInput.MeterUsage;
import vn.bmy.leasing.service.PeriodInput.OneOff;

/**
 * Bản tính kỳ N của một hợp đồng (Q-04, Q-11, Q-12, Q-14…Q-17, Q-25), lớp thuần: không Spring, không cơ sở dữ liệu.
 *
 * <ol>
 *   <li>Ngày phát hành: ngày đầu tiên không trước ngày đọc mang số {@code issueDay}; hạn đóng: hạn đóng đầu tiên của
 *       lịch không trước ngày phát hành.</li>
 *   <li>Hợp đồng đã qua ngày kết thúc trước ngày đọc (Q-25): không dòng nào, hai con trỏ giữ nguyên. Chỉ lúc chốt
 *       kỳ; tính lại không áp bước này ({@link #calculate(PeriodInput, boolean)}).</li>
 *   <li>Tiền thuê: từ T + 1 (chưa có T: từ ngày bắt đầu), mỗi tháng tiền thuê có kỳ được gán (Q-04) không sau kỳ N
 *       một dòng, không vượt ngày kết thúc; giá tại ngày đầu dòng, chia ngày theo tháng tiền thuê khi không trọn.</li>
 *   <li>Điện nước: mỗi kỳ chưa lên hóa đơn một nhóm dòng, bậc thang tính riêng (Q-16); lượng dùng 0 thì không dòng.</li>
 *   <li>Phí tháng: mỗi tháng dương lịch từ sau con trỏ phí đến tháng N, chia ngày theo phần tháng hợp đồng phủ
 *       (Q-14); đơn giá tại ngày đọc cho tháng N, tại ngày cuối tháng cho tháng thu bù.</li>
 *   <li>Phát sinh: mỗi khoản một dòng.</li>
 * </ol>
 */
public final class PeriodCalculator {

    public static final String RENT = "RENT";
    public static final String ELECTRICITY = "ELECTRICITY";
    public static final String WATER = "WATER";
    public static final String FIXED_FEE = "FIXED_FEE";
    public static final String PER_HEAD_FEE = "PER_HEAD_FEE";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private PeriodCalculator() {
    }

    /** Bản tính lúc chốt kỳ: như {@link #calculate(PeriodInput, boolean)} với {@code skipExpiredUnhandled} đúng. */
    public static PeriodResult calculate(PeriodInput in) {
        return calculate(in, true);
    }

    /**
     * {@code skipExpiredUnhandled}: áp bước 2 (Q-25, hợp đồng đã qua ngày kết thúc trước ngày đọc thì rỗng). Đó là quyết
     * định lúc chốt kỳ; tính lại một bản tính đã có (việc 10) truyền {@code false}: điện nước và khoản phát sinh giữ
     * nguyên, phí tháng chia ngày đến ngày kết thúc, tiền thuê dừng ở ngày kết thúc như mọi lần.
     */
    public static PeriodResult calculate(PeriodInput in, boolean skipExpiredUnhandled) {
        RentCalendar calendar = new RentCalendar(in.schedule(), in.startDate());
        LocalDate issueDate = issueDate(in.readingDate(), in.schedule().issueDay());
        LocalDate dueDate = dueDateNotBefore(issueDate, in.schedule(), calendar);

        if (skipExpiredUnhandled && in.endDate() != null && in.endDate().isBefore(in.readingDate())) {
            return new PeriodResult(issueDate, dueDate, List.of(), 0, in.rentCalculatedThrough(),
                    in.feesChargedThrough());
        }

        List<ReceivableLine.Value> lines = new ArrayList<>();
        LocalDate rentThrough = rent(in, calendar, lines);
        for (MeterUsage usage : in.utilities()) {
            utility(usage, usage.feeName() + " kỳ " + MONTH.format(usage.periodMonth()), lines);
        }
        fees(in.startDate(), in.endDate(), in.feesChargedThrough(), in.periodMonth(), in.readingDate(), in.heads(),
                in.monthlyFees(), lines);
        for (OneOff oneOff : in.oneOffs()) {
            lines.add(amountLine(oneOff.type(), oneOff.description(), oneOff.amountVnd()));
        }
        long total = lines.stream().mapToLong(ReceivableLine.Value::amountVnd).sum();
        // Con trỏ phí không bao giờ lùi: tháng sau hơn giữa con trỏ vào và tháng của kỳ.
        YearMonth feesThrough = in.feesChargedThrough() != null && in.feesChargedThrough().isAfter(in.periodMonth())
                ? in.feesChargedThrough() : in.periodMonth();
        return new PeriodResult(issueDate, dueDate, lines, total, rentThrough, feesThrough);
    }

    /**
     * Ngày kết thúc hiệu dụng của hợp đồng (kế hoạch 2d, Q-23, Q-26): đã báo trả (có ngày ra) thì ngày ra, kể cả khi
     * ngày ra sau ngày kết thúc (khách ở và trả đến ngày ra); chưa báo trả thì ngày kết thúc ({@code null}: không thời
     * hạn). Tiền thuê và phí tháng không vượt ngày này. Bên gom đầu vào ({@link PeriodInputAssembler}) là nơi duy nhất
     * đặt {@link PeriodInput#endDate()} bằng hàm này, cho cả chốt kỳ lẫn tính lại.
     */
    public static LocalDate effectiveEnd(LocalDate endDate, LocalDate moveOutDate) {
        return moveOutDate != null ? moveOutDate : endDate;
    }

    /**
     * Q-23, quyết định lúc chốt kỳ: hợp đồng đã báo trả với ngày ra {@code moveOutDate} bị kỳ (ngày đọc
     * {@code readingDate}) bỏ qua, mọi khoản dồn vào quyết toán, khi tiền thuê đã tính đến ngày ra (T ≥ X) hoặc ngày ra
     * trước ngày phát hành của bản tính kỳ đó theo lịch {@code schedule} (cùng phép tính ngày phát hành với
     * {@link #calculate}). Chưa báo trả ({@code moveOutDate} null): không bao giờ.
     */
    public static boolean goesToSettlement(PaymentSchedule schedule, LocalDate readingDate, LocalDate rentThrough,
            LocalDate moveOutDate) {
        if (moveOutDate == null) {
            return false;
        }
        boolean rentReachesMoveOut = rentThrough != null && !rentThrough.isBefore(moveOutDate);
        return rentReachesMoveOut || moveOutDate.isBefore(issueDate(readingDate, schedule.issueDay()));
    }

    /** Ngày đầu tiên không trước {@code readingDate} mang số {@code issueDay} (1–28). */
    static LocalDate issueDate(LocalDate readingDate, int issueDay) {
        LocalDate sameMonth = readingDate.withDayOfMonth(issueDay);
        return sameMonth.isBefore(readingDate) ? sameMonth.plusMonths(1) : sameMonth;
    }

    /**
     * Hạn đóng đầu tiên của lịch không trước {@code date}. Ngày cố định: ngày {@code dueDay} (0 = cuối tháng) của
     * tháng đó hoặc tháng sau. Theo ngày bắt đầu: hạn đóng là ngày đầu một tháng tiền thuê ({@link RentCalendar},
     * Q-03), cho cả trả trước lẫn trả sau.
     */
    static LocalDate dueDateNotBefore(LocalDate date, PaymentSchedule schedule, RentCalendar calendar) {
        if (schedule.kind() == ScheduleKind.START_DAY) {
            RentMonth month = calendar.monthContaining(date);
            return month.from().equals(date) ? date : calendar.next(month).from();
        }
        YearMonth month = YearMonth.from(date);
        LocalDate due = fixedDueIn(month, schedule.dueDay());
        return due.isBefore(date) ? fixedDueIn(month.plusMonths(1), schedule.dueDay()) : due;
    }

    private static LocalDate fixedDueIn(YearMonth month, int dueDay) {
        return dueDay == PaymentSchedule.END_OF_MONTH ? month.atEndOfMonth() : month.atDay(dueDay);
    }

    /** Các dòng tiền thuê (Q-04, Q-12); trả T mới. */
    private static LocalDate rent(PeriodInput in, RentCalendar calendar, List<ReceivableLine.Value> lines) {
        LocalDate endDate = in.endDate();
        LocalDate through = in.rentCalculatedThrough();
        LocalDate from = through == null ? in.startDate() : through.plusDays(1);
        RentMonth month = calendar.monthContaining(from);
        while (endDate == null || !from.isAfter(endDate)) {
            LocalDate issue = calendar.issueDateFor(calendar.dueDateFor(month));
            if (RentCalendar.periodMonthFor(issue, in.readingDay()).isAfter(in.periodMonth())) {
                break;
            }
            LocalDate to = endDate != null && endDate.isBefore(month.to()) ? endDate : month.to();
            lines.add(rentLine(month, from, to, in.rentAt()));
            through = to;
            month = calendar.next(month);
            from = month.from();
        }
        return through;
    }

    /**
     * Dòng tiền thuê [{@code from}, {@code to}] nằm trong tháng tiền thuê {@code month}: giá {@code rentAt(from)},
     * chia theo số ngày của tháng tiền thuê khi không trọn (Q-11). Dùng chung với {@link SettlementCalculator}.
     */
    static ReceivableLine.Value rentLine(RentMonth month, LocalDate from, LocalDate to,
            ToLongFunction<LocalDate> rentAt) {
        long monthly = rentAt.applyAsLong(from);
        int days = Proration.daysInclusive(from, to);
        int daysInMonth = month.days();
        String description = "Tiền thuê " + DATE.format(from) + "–" + DATE.format(to)
                + (days < daysInMonth ? " (" + days + "/" + daysInMonth + " ngày)" : "");
        return new ReceivableLine.Value(RENT, description, 1L, monthly,
                Proration.prorate(monthly, days, daysInMonth), from, to, null, null, null);
    }

    /** Dòng một số tiền (khoản phát sinh, dòng nhập tay): số lượng 1, đơn giá = số tiền, không khoảng ngày. */
    static ReceivableLine.Value amountLine(String type, String description, long amountVnd) {
        return new ReceivableLine.Value(type, description, 1L, amountVnd, amountVnd, null, null, null, null, null);
    }

    /**
     * Một nhóm dòng điện hoặc nước (Q-16) với nhãn {@code label} (kỳ: {@code "Điện kỳ 11/2026"}; đoạn cuối của quyết
     * toán: {@code "Điện đến ngày trả 30/11/2026"}). Dùng chung với {@link SettlementCalculator}.
     */
    static void utility(MeterUsage usage, String label, List<ReceivableLine.Value> lines) {
        if (usage.usage() == 0) {
            return;
        }
        String type = usage.type() == MeterType.ELECTRICITY ? ELECTRICITY : WATER;
        List<TariffLine> tariffLines = switch (usage.kind()) {
            case METERED_TIERED -> TariffCalculator.tiered(label, usage.usage(), usage.tiers());
            case METERED_FLAT -> {
                if (usage.unitPriceVnd() == null) {
                    throw new IllegalArgumentException("Thiếu đơn giá của " + label);
                }
                yield List.of(TariffCalculator.flat(label, usage.usage(), usage.unitPriceVnd()));
            }
            case FIXED, PER_HEAD -> throw new IllegalArgumentException("Khoản không theo đồng hồ: " + usage.kind());
        };
        for (TariffLine t : tariffLines) {
            lines.add(new ReceivableLine.Value(type, t.description(), t.quantity(), t.unitPriceVnd(), t.amountVnd(),
                    usage.from(), usage.to(), usage.meterId(), usage.readingFrom(), usage.readingTo()));
        }
    }

    /**
     * Phí cố định và phí theo đầu người, theo tháng dương lịch (Q-14, Q-15, Q-17): mỗi tháng từ sau
     * {@code feesChargedThrough} (null: tháng chứa {@code startDate}) đến {@code lastMonth}, số ngày là giao của tháng
     * với [{@code startDate}, {@code endDate}]. Đơn giá tại {@code lastMonthPriceDate} cho {@code lastMonth}, tại ngày
     * cuối tháng cho tháng thu bù. Dùng chung với {@link SettlementCalculator}.
     */
    static void fees(LocalDate startDate, LocalDate endDate, YearMonth feesChargedThrough, YearMonth lastMonth,
            LocalDate lastMonthPriceDate, int heads, List<FeeCharge> monthlyFees, List<ReceivableLine.Value> lines) {
        YearMonth month = feesChargedThrough == null
                ? YearMonth.from(startDate)
                : feesChargedThrough.plusMonths(1);
        for (; !month.isAfter(lastMonth); month = month.plusMonths(1)) {
            LocalDate from = startDate.isAfter(month.atDay(1)) ? startDate : month.atDay(1);
            LocalDate to = endDate != null && endDate.isBefore(month.atEndOfMonth())
                    ? endDate : month.atEndOfMonth();
            if (to.isBefore(from)) {
                continue;
            }
            int days = Proration.daysInclusive(from, to);
            LocalDate priceDate = month.equals(lastMonth) ? lastMonthPriceDate : month.atEndOfMonth();
            for (FeeCharge charge : monthlyFees) {
                Long rate = charge.rateAt().apply(priceDate);
                if (rate == null) {
                    continue;
                }
                String label = charge.feeName() + " tháng " + MONTH.format(month);
                TariffLine line;
                String type;
                switch (charge.kind()) {
                    case FIXED -> {
                        line = TariffCalculator.fixed(label, rate, charge.quantity(), days, month.lengthOfMonth());
                        type = FIXED_FEE;
                    }
                    case PER_HEAD -> {
                        line = TariffCalculator.perHead(label, rate, heads, days, month.lengthOfMonth());
                        type = PER_HEAD_FEE;
                    }
                    default -> throw new IllegalArgumentException("Khoản theo đồng hồ không phải phí tháng: "
                            + charge.kind());
                }
                if (line != null) {
                    lines.add(new ReceivableLine.Value(type, line.description(), line.quantity(), line.unitPriceVnd(),
                            line.amountVnd(), from, to, null, null, null));
                }
            }
        }
    }
}
