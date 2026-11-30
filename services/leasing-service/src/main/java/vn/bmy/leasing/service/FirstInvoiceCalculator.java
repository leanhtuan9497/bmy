package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.ToLongFunction;

import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.RentTiming;

/**
 * Hóa đơn đầu của một hợp đồng (Q-13), lớp thuần: không đọc cơ sở dữ liệu, "kỳ nào đã chốt" đi qua
 * {@link ClosedPeriods}.
 *
 * <ul>
 *   <li>Dòng {@code DEPOSIT} bằng tiền cọc; cọc bằng 0 thì không có dòng.</li>
 *   <li>Trả trước: tháng tiền thuê chứa ngày bắt đầu (ngày cố định: chia theo ngày của tháng dương lịch; theo ngày
 *       bắt đầu: trọn tháng), cộng mỗi tháng sau đó mà kỳ được gán (Q-04) đã chốt, dừng ở tháng đầu tiên có kỳ chưa
 *       chốt hoặc bắt đầu sau ngày kết thúc.</li>
 *   <li>Trả sau: các tháng đã kết thúc trước ngày kích hoạt mà kỳ được gán đã chốt, từ tháng chứa ngày bắt đầu,
 *       dừng ở tháng đầu tiên không thỏa.</li>
 *   <li>Ngày phát hành là ngày kích hoạt; hạn đóng = max(ngày bắt đầu, ngày kích hoạt).</li>
 * </ul>
 *
 * <p>Mỗi dòng tiền thuê nằm trong một tháng tiền thuê, không vượt ngày kết thúc; giá lấy tại ngày đầu của dòng; chia
 * ngày theo Q-11 khi dòng không phủ trọn tháng.
 */
public final class FirstInvoiceCalculator {

    public static final String DEPOSIT = "DEPOSIT";
    public static final String RENT = "RENT";

    /** Chặn vòng lặp vô tận khi {@link ClosedPeriods} trả "đã chốt" cho mọi kỳ và hợp đồng không thời hạn. */
    private static final int MAX_RENT_LINES = 1200;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private FirstInvoiceCalculator() {
    }

    /**
     * @param schedule       lịch đóng tiền của hợp đồng
     * @param readingDay     ngày đọc đồng hồ của cơ sở, 1–28
     * @param startDate      ngày bắt đầu hợp đồng
     * @param endDate        ngày kết thúc, {@code null} nếu không thời hạn
     * @param depositVnd     tiền cọc, không âm
     * @param rentAt         giá thuê có hiệu lực tại một ngày
     * @param activationDate ngày kích hoạt theo giờ Việt Nam
     * @param closedPeriods  kỳ nào của cơ sở đã chốt lúc kích hoạt
     */
    public static FirstInvoice calculate(PaymentSchedule schedule, int readingDay, LocalDate startDate,
            LocalDate endDate, long depositVnd, ToLongFunction<LocalDate> rentAt, LocalDate activationDate,
            ClosedPeriods closedPeriods) {
        Objects.requireNonNull(schedule, "schedule");
        Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(rentAt, "rentAt");
        Objects.requireNonNull(activationDate, "activationDate");
        Objects.requireNonNull(closedPeriods, "closedPeriods");
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Ngày kết thúc trước ngày bắt đầu: " + startDate + " – " + endDate);
        }
        if (readingDay < 1 || readingDay > 28) {
            throw new IllegalArgumentException("Ngày đọc phải từ 1 đến 28: " + readingDay);
        }
        if (depositVnd < 0) {
            throw new IllegalArgumentException("Tiền cọc âm: " + depositVnd);
        }

        Context ctx = new Context(new RentCalendar(schedule, startDate), readingDay, startDate, endDate, rentAt,
                closedPeriods);
        List<FirstInvoice.Line> lines = new ArrayList<>();
        FirstInvoice.Line deposit = depositLine(depositVnd);
        if (deposit != null) {
            lines.add(deposit);
        }
        if (schedule.timing() == RentTiming.PREPAID) {
            prepaidRent(ctx, lines);
        } else {
            postpaidRent(ctx, activationDate, lines);
        }
        long total = lines.stream().mapToLong(FirstInvoice.Line::amountVnd).sum();
        LocalDate dueDate = activationDate.isAfter(startDate) ? activationDate : startDate;
        return new FirstInvoice(activationDate, dueDate, lines, total);
    }

    /** Tháng chứa ngày bắt đầu luôn thu; các tháng sau thu khi kỳ được gán đã chốt. */
    private static void prepaidRent(Context ctx, List<FirstInvoice.Line> lines) {
        RentMonth month = ctx.calendar.monthContaining(ctx.startDate);
        lines.add(ctx.rentLine(month, ctx.startDate));
        for (int count = 1; ; count++) {
            month = ctx.calendar.next(month);
            if (ctx.afterEnd(month) || !ctx.periodClosed(month)) {
                return;
            }
            if (count >= MAX_RENT_LINES) {
                throw new IllegalStateException("Quá " + MAX_RENT_LINES + " tháng tiền thuê trong hóa đơn đầu");
            }
            lines.add(ctx.rentLine(month, month.from()));
        }
    }

    /** Chỉ các tháng đã kết thúc trước ngày kích hoạt mà kỳ được gán đã chốt. */
    private static void postpaidRent(Context ctx, LocalDate activationDate, List<FirstInvoice.Line> lines) {
        RentMonth month = ctx.calendar.monthContaining(ctx.startDate);
        while (!ctx.afterEnd(month) && month.to().isBefore(activationDate) && ctx.periodClosed(month)) {
            LocalDate from = month.from().isBefore(ctx.startDate) ? ctx.startDate : month.from();
            lines.add(ctx.rentLine(month, from));
            month = ctx.calendar.next(month);
        }
    }

    private record Context(RentCalendar calendar, int readingDay, LocalDate startDate, LocalDate endDate,
                           ToLongFunction<LocalDate> rentAt, ClosedPeriods closedPeriods) {

        boolean afterEnd(RentMonth month) {
            return endDate != null && month.from().isAfter(endDate);
        }

        /** Q-04: tháng tiền thuê → hạn đóng → ngày phát hành → kỳ; kỳ đó đã chốt chưa. */
        boolean periodClosed(RentMonth month) {
            LocalDate issueDate = calendar.issueDateFor(calendar.dueDateFor(month));
            return closedPeriods.isClosed(RentCalendar.periodMonthFor(issueDate, readingDay));
        }

        /** Dòng tiền thuê [from, min(cuối tháng, ngày kết thúc)], giá tại {@code from}, chia theo số ngày của tháng. */
        FirstInvoice.Line rentLine(RentMonth month, LocalDate from) {
            LocalDate to = endDate != null && endDate.isBefore(month.to()) ? endDate : month.to();
            return FirstInvoiceCalculator.rentLine(month, from, to, rentAt);
        }
    }

    /**
     * Dòng tiền thuê [{@code from}, {@code to}] nằm trong tháng tiền thuê {@code month}: giá tại {@code from}, chia
     * theo số ngày của tháng khi không trọn (Q-11). Dùng chung cho hóa đơn đầu và cho tính lại nó (giữ khoảng ngày đã
     * lưu, Q-12, Q-30).
     */
    public static FirstInvoice.Line rentLine(RentMonth month, LocalDate from, LocalDate to,
            ToLongFunction<LocalDate> rentAt) {
        long monthly = rentAt.applyAsLong(from);
        int days = Proration.daysInclusive(from, to);
        int daysInMonth = month.days();
        long amount = Proration.prorate(monthly, days, daysInMonth);
        String description = "Tiền thuê " + DATE.format(from) + "–" + DATE.format(to)
                + (days < daysInMonth ? " (" + days + "/" + daysInMonth + " ngày)" : "");
        return new FirstInvoice.Line(RENT, description, 1, monthly, amount, from, to);
    }

    /** Dòng tiền cọc; cọc bằng 0 thì không có dòng (null). */
    public static FirstInvoice.Line depositLine(long depositVnd) {
        return depositVnd > 0 ? new FirstInvoice.Line(DEPOSIT, "Tiền cọc", 1, depositVnd, depositVnd, null, null)
                : null;
    }
}
