package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static vn.bmy.leasing.entity.RentTiming.POSTPAID;
import static vn.bmy.leasing.entity.RentTiming.PREPAID;
import static vn.bmy.leasing.entity.ScheduleKind.FIXED_DAY;
import static vn.bmy.leasing.entity.ScheduleKind.START_DAY;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.ToLongFunction;

import org.junit.jupiter.api.Test;

import vn.bmy.leasing.entity.PaymentSchedule;

/**
 * Bộ tính hóa đơn đầu (Q-13). Mặc định: ngày đọc 25, {@link PaymentSchedule#DEFAULT} (ngày cố định 5, trả trước,
 * phát hành 26), không kỳ nào chốt trừ khi nêu. Mọi số tiền tính tay theo Q-11 (nhân trước chia sau, nửa lên).
 */
class FirstInvoiceCalculatorTest {

    static final int READING_DAY = 25;
    static final PaymentSchedule DEFAULT = PaymentSchedule.DEFAULT;
    static final PaymentSchedule FIXED_POSTPAID = new PaymentSchedule(FIXED_DAY, 5, POSTPAID, 26);
    static final ClosedPeriods NONE_CLOSED = p -> false;

    static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }

    static ToLongFunction<LocalDate> flat(long rent) {
        return x -> rent;
    }

    static ClosedPeriods closed(YearMonth... months) {
        Set<YearMonth> set = Set.of(months);
        return set::contains;
    }

    static FirstInvoice.Line deposit(long amount) {
        return new FirstInvoice.Line("DEPOSIT", "Tiền cọc", 1, amount, amount, null, null);
    }

    static FirstInvoice.Line rent(String description, long unitPrice, long amount, LocalDate from, LocalDate to) {
        return new FirstInvoice.Line("RENT", description, 1, unitPrice, amount, from, to);
    }

    static List<FirstInvoice.Line> rentLines(FirstInvoice invoice) {
        return invoice.lines().stream().filter(l -> l.type().equals("RENT")).toList();
    }

    @Test void p401() {
        // 7.000.000 × 22 ÷ 31 = 4.967.741,94 → 4.967.742. Tháng 1: hạn 05/01 → phát hành 26/12 → kỳ 12, chưa chốt.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 12, 10), null,
                7_000_000, flat(7_000_000), d(2026, 12, 4), closed(YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 10/12/2026–31/12/2026 (22/31 ngày)", 7_000_000, 4_967_742,
                        d(2026, 12, 10), d(2026, 12, 31)));
        assertThat(invoice.totalVnd()).isEqualTo(11_967_742);
        assertThat(invoice.issueDate()).isEqualTo(d(2026, 12, 4));
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 12, 10));
    }

    @Test void p304() {
        // 6.500.000 × 15 ÷ 30 = 3.250.000. Tháng 12: hạn 05/12 → phát hành 26/11 → kỳ 11, chưa chốt.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 11, 16), null,
                6_500_000, flat(6_500_000), d(2026, 11, 16), NONE_CLOSED);
        assertThat(invoice.lines()).containsExactly(
                deposit(6_500_000),
                rent("Tiền thuê 16/11/2026–30/11/2026 (15/30 ngày)", 6_500_000, 3_250_000,
                        d(2026, 11, 16), d(2026, 11, 30)));
        assertThat(invoice.totalVnd()).isEqualTo(9_750_000);
        assertThat(invoice.issueDate()).isEqualTo(d(2026, 11, 16));
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 11, 16));
    }

    @Test void activationAfterPeriodClosedAddsNextMonth() {
        // 28–30/11: 7.000.000 × 3 ÷ 30 = 700.000. Tháng 12 → kỳ 11 đã chốt: thu trọn. Tháng 1 → kỳ 12: dừng.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 11, 28), null,
                7_000_000, flat(7_000_000), d(2026, 11, 28), closed(YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 28/11/2026–30/11/2026 (3/30 ngày)", 7_000_000, 700_000,
                        d(2026, 11, 28), d(2026, 11, 30)),
                rent("Tiền thuê 01/12/2026–31/12/2026", 7_000_000, 7_000_000, d(2026, 12, 1), d(2026, 12, 31)));
        assertThat(invoice.totalVnd()).isEqualTo(14_700_000);
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 11, 28));
    }

    @Test void activationBeforePeriodClosedDoesNotAddNextMonth() {
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 11, 28), null,
                7_000_000, flat(7_000_000), d(2026, 11, 20), NONE_CLOSED);
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 28/11/2026–30/11/2026 (3/30 ngày)", 7_000_000, 700_000,
                        d(2026, 11, 28), d(2026, 11, 30)));
        assertThat(invoice.totalVnd()).isEqualTo(7_700_000);
        assertThat(invoice.issueDate()).isEqualTo(d(2026, 11, 20));
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 11, 28));
    }

    @Test void startOnFirstDayChargesFullMonthWithoutProrationNote() {
        // Vào 01/12, kỳ 11 đã chốt: tháng 12 là tháng chứa ngày bắt đầu, thu trọn một lần; tháng 1 → kỳ 12: dừng.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 12, 1), null,
                7_000_000, flat(7_000_000), d(2026, 12, 1), closed(YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 01/12/2026–31/12/2026", 7_000_000, 7_000_000, d(2026, 12, 1), d(2026, 12, 31)));
        assertThat(invoice.totalVnd()).isEqualTo(14_000_000);
    }

    @Test void postpaidHasDepositOnly() {
        // Trả sau, kích hoạt đúng ngày bắt đầu: chưa tháng nào kết thúc, kể cả khi kỳ 11 đã chốt.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(FIXED_POSTPAID, READING_DAY, d(2026, 12, 10), null,
                6_000_000, flat(6_000_000), d(2026, 12, 10), closed(YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(deposit(6_000_000));
        assertThat(invoice.totalVnd()).isEqualTo(6_000_000);
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 12, 10));
    }

    @Test void postpaidLateActivationCollectsEndedMonthsWhosePeriodIsClosed() {
        // Tháng 10 (hạn 05/11, phát hành 26/10, kỳ 10 đã chốt): 6.000.000 × 22 ÷ 31 = 4.258.064,52 → 4.258.065.
        // Tháng 11 kết thúc 30/11, chưa qua ngày kích hoạt 28/11: không thu.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(FIXED_POSTPAID, READING_DAY, d(2026, 10, 10), null,
                6_000_000, flat(6_000_000), d(2026, 11, 28),
                closed(YearMonth.of(2026, 10), YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(
                deposit(6_000_000),
                rent("Tiền thuê 10/10/2026–31/10/2026 (22/31 ngày)", 6_000_000, 4_258_065,
                        d(2026, 10, 10), d(2026, 10, 31)));
        assertThat(invoice.totalVnd()).isEqualTo(10_258_065);
        assertThat(invoice.issueDate()).isEqualTo(d(2026, 11, 28));
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 11, 28));
    }

    @Test void postpaidLateActivationStopsAtFirstEndedMonthWhosePeriodIsOpen() {
        // Như trên nhưng chỉ kỳ 9 chốt: tháng 10 thuộc kỳ 10 chưa chốt nên dừng ngay, chỉ còn cọc.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(FIXED_POSTPAID, READING_DAY, d(2026, 10, 10), null,
                6_000_000, flat(6_000_000), d(2026, 11, 28), closed(YearMonth.of(2026, 9)));
        assertThat(invoice.lines()).containsExactly(deposit(6_000_000));
    }

    @Test void startDayPrepaidChargesFullFirstMonth() {
        // Theo ngày bắt đầu 16, phát hành ngày 7: 16/12–15/01 thu trọn. Tháng 16/01–15/02: hạn 16/01 → phát hành
        // 07/01 → kỳ 12, chưa chốt.
        PaymentSchedule startDay = new PaymentSchedule(START_DAY, null, PREPAID, 7);
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(startDay, READING_DAY, d(2026, 12, 16), null,
                6_000_000, flat(6_000_000), d(2026, 12, 16), closed(YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(
                deposit(6_000_000),
                rent("Tiền thuê 16/12/2026–15/01/2027", 6_000_000, 6_000_000, d(2026, 12, 16), d(2027, 1, 15)));
        assertThat(invoice.totalVnd()).isEqualTo(12_000_000);
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 12, 16));
    }

    @Test void startDayPrepaidEndingInsideFirstMonthProratesByRentMonth() {
        // 16/12–15/01 dài 31 ngày; kết thúc 25/12: 10 ngày, 6.000.000 × 10 ÷ 31 = 1.935.483,87 → 1.935.484.
        PaymentSchedule startDay = new PaymentSchedule(START_DAY, null, PREPAID, 7);
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(startDay, READING_DAY, d(2026, 12, 16),
                d(2026, 12, 25), 0, flat(6_000_000), d(2026, 12, 16), NONE_CLOSED);
        assertThat(invoice.lines()).containsExactly(
                rent("Tiền thuê 16/12/2026–25/12/2026 (10/31 ngày)", 6_000_000, 1_935_484,
                        d(2026, 12, 16), d(2026, 12, 25)));
    }

    @Test void endDateInsideFirstMonthStopsThere() {
        // 10/12–20/12 = 11 ngày: 7.000.000 × 11 ÷ 31 = 2.483.870,97 → 2.483.871. Kỳ 11, 12 đã chốt nhưng
        // tháng 1 bắt đầu sau ngày kết thúc.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 12, 10),
                d(2026, 12, 20), 7_000_000, flat(7_000_000), d(2026, 12, 4),
                closed(YearMonth.of(2026, 11), YearMonth.of(2026, 12)));
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 10/12/2026–20/12/2026 (11/31 ngày)", 7_000_000, 2_483_871,
                        d(2026, 12, 10), d(2026, 12, 20)));
        assertThat(invoice.totalVnd()).isEqualTo(9_483_871);
    }

    @Test void endDateInsideSecondMonthProratesIt() {
        // 28–30/11 = 700.000; tháng 12 (kỳ 11 đã chốt) đến 15/12: 7.000.000 × 15 ÷ 31 = 3.387.096,77 → 3.387.097.
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 11, 28),
                d(2026, 12, 15), 7_000_000, flat(7_000_000), d(2026, 11, 28), closed(YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 28/11/2026–30/11/2026 (3/30 ngày)", 7_000_000, 700_000,
                        d(2026, 11, 28), d(2026, 11, 30)),
                rent("Tiền thuê 01/12/2026–15/12/2026 (15/31 ngày)", 7_000_000, 3_387_097,
                        d(2026, 12, 1), d(2026, 12, 15)));
        assertThat(invoice.totalVnd()).isEqualTo(11_087_097);
    }

    @Test void zeroDepositHasNoDepositLine() {
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 11, 16), null,
                0, flat(6_500_000), d(2026, 11, 16), NONE_CLOSED);
        assertThat(invoice.lines()).containsExactly(
                rent("Tiền thuê 16/11/2026–30/11/2026 (15/30 ngày)", 6_500_000, 3_250_000,
                        d(2026, 11, 16), d(2026, 11, 30)));
        assertThat(invoice.totalVnd()).isEqualTo(3_250_000);
    }

    @Test void rentChangeAtMonthStartUsesNewPriceForThatMonth() {
        // Giá 7.000.000 đến 30/11, 7.500.000 từ 01/12. 28–30/11: 700.000 (giá cũ); tháng 12: 7.500.000 (giá mới).
        ToLongFunction<LocalDate> rentAt = x -> x.isBefore(d(2026, 12, 1)) ? 7_000_000 : 7_500_000;
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 11, 28), null,
                7_000_000, rentAt, d(2026, 11, 28), closed(YearMonth.of(2026, 11)));
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 28/11/2026–30/11/2026 (3/30 ngày)", 7_000_000, 700_000,
                        d(2026, 11, 28), d(2026, 11, 30)),
                rent("Tiền thuê 01/12/2026–31/12/2026", 7_500_000, 7_500_000, d(2026, 12, 1), d(2026, 12, 31)));
        assertThat(invoice.totalVnd()).isEqualTo(15_200_000);
    }

    @Test void lateActivationDueDateIsActivationDate() {
        FirstInvoice invoice = FirstInvoiceCalculator.calculate(DEFAULT, READING_DAY, d(2026, 12, 1), null,
                7_000_000, flat(7_000_000), d(2026, 12, 3), NONE_CLOSED);
        assertThat(invoice.issueDate()).isEqualTo(d(2026, 12, 3));
        assertThat(invoice.dueDate()).isEqualTo(d(2026, 12, 3));
        assertThat(invoice.lines()).containsExactly(
                deposit(7_000_000),
                rent("Tiền thuê 01/12/2026–31/12/2026", 7_000_000, 7_000_000, d(2026, 12, 1), d(2026, 12, 31)));
        assertThat(invoice.totalVnd()).isEqualTo(14_000_000);
    }

    /**
     * Tính chất: với mọi tổ hợp (kiểu lịch × ngày bắt đầu 1..31 của tháng 1/2027 × số kỳ đã chốt kể từ kỳ trước
     * ngày bắt đầu 0..3 × có/không ngày kết thúc), các dòng tiền thuê của lịch trả trước nối liền từ ngày bắt đầu,
     * không chồng, không hở, không vượt ngày kết thúc; của lịch trả sau thì tăng dần và không chồng.
     */
    @Test void rentLinesAreContiguousAndNeverOverlap() {
        List<PaymentSchedule> prepaid = List.of(DEFAULT, new PaymentSchedule(FIXED_DAY, PaymentSchedule.END_OF_MONTH,
                PREPAID, 20), new PaymentSchedule(FIXED_DAY, 1, PREPAID, 1));
        List<PaymentSchedule> postpaid = List.of(FIXED_POSTPAID, new PaymentSchedule(FIXED_DAY,
                PaymentSchedule.END_OF_MONTH, POSTPAID, 20));
        int combinations = 0;
        int prepaidMultiMonth = 0;
        int postpaidWithRent = 0;
        for (int day = 1; day <= 31; day++) {
            LocalDate start = d(2027, 1, day);
            List<PaymentSchedule> prepaidHere = new ArrayList<>(prepaid);
            prepaidHere.add(new PaymentSchedule(START_DAY, null, PREPAID, PaymentSchedule.suggestedIssueDay(start)));
            List<PaymentSchedule> postpaidHere = new ArrayList<>(postpaid);
            postpaidHere.add(new PaymentSchedule(START_DAY, null, POSTPAID, PaymentSchedule.suggestedIssueDay(start)));
            for (int closedCount = 0; closedCount <= 3; closedCount++) {
                YearMonth lastClosed = YearMonth.from(start).minusMonths(1).plusMonths(closedCount);
                ClosedPeriods closedPeriods = p -> !p.isAfter(lastClosed);
                for (LocalDate end : new LocalDate[] {null, start.plusDays(40)}) {
                    for (PaymentSchedule schedule : prepaidHere) {
                        FirstInvoice invoice = FirstInvoiceCalculator.calculate(schedule, READING_DAY, start, end,
                                5_000_000, flat(5_000_000), start, closedPeriods);
                        List<FirstInvoice.Line> rents = rentLines(invoice);
                        String where = schedule + " start " + start + " end " + end + " closed≤" + lastClosed;
                        assertThat(rents).as(where).isNotEmpty();
                        assertThat(rents.get(0).periodFrom()).as(where).isEqualTo(start);
                        for (int i = 1; i < rents.size(); i++) {
                            assertThat(rents.get(i).periodFrom()).as(where)
                                    .isEqualTo(rents.get(i - 1).periodTo().plusDays(1));
                        }
                        assertLinesSane(rents, end, where);
                        combinations++;
                        prepaidMultiMonth += rents.size() > 1 ? 1 : 0;
                    }
                    for (PaymentSchedule schedule : postpaidHere) {
                        FirstInvoice invoice = FirstInvoiceCalculator.calculate(schedule, READING_DAY, start, end,
                                5_000_000, flat(5_000_000), start.plusDays(100), closedPeriods);
                        List<FirstInvoice.Line> rents = rentLines(invoice);
                        String where = schedule + " start " + start + " end " + end + " closed≤" + lastClosed;
                        if (!rents.isEmpty()) {
                            assertThat(rents.get(0).periodFrom()).as(where).isEqualTo(start);
                        }
                        for (int i = 1; i < rents.size(); i++) {
                            assertThat(rents.get(i).periodFrom()).as(where)
                                    .isAfter(rents.get(i - 1).periodTo());
                        }
                        assertLinesSane(rents, end, where);
                        combinations++;
                        postpaidWithRent += rents.isEmpty() ? 0 : 1;
                    }
                }
            }
        }
        assertThat(combinations).isGreaterThanOrEqualTo(200);
        // Tổ hợp phải chạm cả nhánh "thêm tháng" của trả trước lẫn nhánh "thu tháng đã kết thúc" của trả sau.
        assertThat(prepaidMultiMonth).isPositive();
        assertThat(postpaidWithRent).isPositive();
    }

    private static void assertLinesSane(List<FirstInvoice.Line> rents, LocalDate end, String where) {
        for (FirstInvoice.Line line : rents) {
            assertThat(line.periodTo()).as(where).isAfterOrEqualTo(line.periodFrom());
            if (end != null) {
                assertThat(line.periodTo()).as(where).isBeforeOrEqualTo(end);
            }
            assertThat(line.amountVnd()).as(where).isPositive().isLessThanOrEqualTo(line.unitPriceVnd());
            assertThat(line.quantity()).as(where).isEqualTo(1);
        }
    }
}
