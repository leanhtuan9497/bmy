package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vn.bmy.leasing.entity.RentTiming.POSTPAID;
import static vn.bmy.leasing.entity.RentTiming.PREPAID;
import static vn.bmy.leasing.entity.ScheduleKind.FIXED_DAY;
import static vn.bmy.leasing.entity.ScheduleKind.START_DAY;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.ToLongFunction;

import org.junit.jupiter.api.Test;

import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeTier;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.service.PeriodInput.FeeCharge;
import vn.bmy.leasing.service.PeriodInput.MeterUsage;
import vn.bmy.leasing.service.PeriodInput.OneOff;
import vn.bmy.leasing.service.SettlementInput.ManualLine;
import vn.bmy.leasing.service.SettlementInput.PaidRent;
import vn.bmy.leasing.service.SettlementResult.RefundHint;

/**
 * Bộ tính quyết toán (Q-16, Q-24, Q-28, Q-29). Mặc định: {@link PaymentSchedule#DEFAULT}, bảng giá mẫu
 * (du-lieu-mau.md mục 3), giá thuê 6.000.000. Mọi số tiền tính tay theo Q-11 (nhân trước chia sau, nửa lên).
 */
class SettlementCalculatorTest {

    static final List<FeeTier> TIERS = List.of(new FeeTier(100L, 2_000), new FeeTier(200L, 2_500),
            new FeeTier(null, 3_000));
    static final UUID ELEC = UUID.fromString("00000000-0000-0000-0000-00000000000e");
    static final UUID WATER = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final FeeCharge SERVICE = new FeeCharge("Phí dịch vụ", FeeKind.FIXED, 1, d -> 300_000L);
    static final YearMonth P10 = YearMonth.of(2026, 10);
    static final YearMonth P11 = YearMonth.of(2026, 11);
    static final YearMonth P12 = YearMonth.of(2026, 12);

    static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }

    /** Bộ dữ liệu vào, sửa từng trường rồi {@link #calc()}. */
    static final class In {
        LocalDate settlementDate;
        PaymentSchedule schedule = PaymentSchedule.DEFAULT;
        LocalDate start;
        LocalDate end;
        LocalDate moveOut;
        LocalDate t;
        YearMonth fees;
        ToLongFunction<LocalDate> rentAt;
        int heads = 1;
        List<MeterUsage> utilities = new ArrayList<>();
        List<FeeCharge> monthlyFees = new ArrayList<>(List.of(SERVICE));
        List<OneOff> oneOffs = new ArrayList<>();
        List<ManualLine> manualLines = new ArrayList<>();
        List<PaidRent> paidRent = new ArrayList<>();
        /** Tiền thuê đã trả ngoài hệ thống đến hết ngày này (số dư mở đầu của hợp đồng nhập); null: không có. */
        LocalDate paidOutside;

        In(LocalDate start, LocalDate end, LocalDate moveOut, long rent, LocalDate t, YearMonth fees) {
            this.start = start;
            this.end = end;
            this.moveOut = moveOut;
            this.settlementDate = moveOut;
            this.rentAt = x -> rent;
            this.t = t;
            this.fees = fees;
        }

        SettlementInput build() {
            return new SettlementInput(settlementDate, schedule, start, end, moveOut, t, fees, rentAt, heads,
                    utilities, monthlyFees, oneOffs, manualLines, paidRent, paidOutside);
        }

        /** Thêm một dòng tiền thuê đã lưu (giá trọn tháng như lưu trên dòng). */
        In paid(LocalDate from, LocalDate to, long monthlyRent) {
            paidRent.add(new PaidRent(from, to, monthlyRent));
            return this;
        }

        SettlementResult calc() {
            return SettlementCalculator.calculate(build());
        }
    }

    static MeterUsage electricity(YearMonth period, long from, long to, LocalDate fromDate, LocalDate toDate) {
        return new MeterUsage(period, ELEC, MeterType.ELECTRICITY, "Điện", FeeKind.METERED_TIERED, from, to,
                to - from, null, TIERS, fromDate, toDate);
    }

    static MeterUsage water(YearMonth period, long from, long to, LocalDate fromDate, LocalDate toDate) {
        return new MeterUsage(period, WATER, MeterType.WATER, "Nước", FeeKind.METERED_FLAT, from, to, to - from,
                17_000L, null, fromDate, toDate);
    }

    static ReceivableLine.Value rent(String description, long unit, long amount, LocalDate from, LocalDate to) {
        return new ReceivableLine.Value("RENT", description, 1L, unit, amount, from, to, null, null, null);
    }

    static ReceivableLine.Value fee(String description, long unit, long amount, LocalDate from, LocalDate to) {
        return new ReceivableLine.Value("FIXED_FEE", description, 1L, unit, amount, from, to, null, null, null);
    }

    static ReceivableLine.Value manual(String type, String description, long amount) {
        return new ReceivableLine.Value(type, description, 1L, amount, amount, null, null, null, null, null);
    }

    static List<ReceivableLine.Value> ofType(SettlementResult r, String type) {
        return r.lines().stream().filter(l -> l.type().equals(type)).toList();
    }

    static long sum(List<ReceivableLine.Value> lines) {
        return lines.stream().mapToLong(ReceivableLine.Value::amountVnd).sum();
    }

    /** P.201 theo du-lieu-mau mục 7, chưa có dòng nhập tay. */
    static In p201Input() {
        In in = new In(d(2026, 3, 1), d(2026, 11, 30), d(2026, 11, 30), 6_000_000, d(2026, 11, 30), P10);
        in.utilities.add(electricity(P11, 5_210, 5_440, d(2026, 10, 26), d(2026, 11, 25)));
        in.utilities.add(water(P11, 402, 414, d(2026, 10, 26), d(2026, 11, 25)));
        in.utilities.add(electricity(null, 5_440, 5_475, d(2026, 11, 26), d(2026, 11, 30)));
        in.utilities.add(water(null, 414, 416, d(2026, 11, 26), d(2026, 11, 30)));
        return in;
    }

    @Test void p201() {
        // du-lieu-mau mục 7: điện kỳ 11 230 kWh 540.000 + đoạn cuối 35 kWh 70.000; nước 204.000 + 34.000;
        // phí dịch vụ T11 300.000; bồi thường rèm 350.000 → 1.498.000. T = 30/11 = X: không dòng thuê, không gợi ý.
        In in = p201Input();
        in.manualLines.add(new ManualLine("DAMAGE", "Rèm cửa rách, theo biên bản trả phòng", 350_000));
        SettlementResult r = in.calc();

        LocalDate p11From = d(2026, 10, 26);
        LocalDate p11To = d(2026, 11, 25);
        LocalDate lastFrom = d(2026, 11, 26);
        LocalDate lastTo = d(2026, 11, 30);
        assertThat(r.lines()).containsExactly(
                new ReceivableLine.Value("ELECTRICITY", "Điện kỳ 11/2026 bậc 1 (0–100)", 100L, 2_000L, 200_000,
                        p11From, p11To, ELEC, 5_210L, 5_440L),
                new ReceivableLine.Value("ELECTRICITY", "Điện kỳ 11/2026 bậc 2 (101–200)", 100L, 2_500L, 250_000,
                        p11From, p11To, ELEC, 5_210L, 5_440L),
                new ReceivableLine.Value("ELECTRICITY", "Điện kỳ 11/2026 bậc 3 (trên 200)", 30L, 3_000L, 90_000,
                        p11From, p11To, ELEC, 5_210L, 5_440L),
                new ReceivableLine.Value("WATER", "Nước kỳ 11/2026", 12L, 17_000L, 204_000, p11From, p11To, WATER,
                        402L, 414L),
                new ReceivableLine.Value("ELECTRICITY", "Điện đến ngày trả 30/11/2026 bậc 1 (0–100)", 35L, 2_000L,
                        70_000, lastFrom, lastTo, ELEC, 5_440L, 5_475L),
                new ReceivableLine.Value("WATER", "Nước đến ngày trả 30/11/2026", 2L, 17_000L, 34_000, lastFrom,
                        lastTo, WATER, 414L, 416L),
                fee("Phí dịch vụ tháng 11/2026", 300_000, 300_000, d(2026, 11, 1), d(2026, 11, 30)),
                manual("DAMAGE", "Rèm cửa rách, theo biên bản trả phòng", 350_000));
        assertThat(sum(ofType(r, "ELECTRICITY"))).isEqualTo(610_000);
        assertThat(sum(ofType(r, "WATER"))).isEqualTo(238_000);
        assertThat(r.totalVnd()).isEqualTo(1_498_000);
        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(r.refundHint()).isNull();
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 11, 30));
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
    }

    @Test void postpaidMoveOutMidMonth() {
        // Q-29: trả sau, tháng 11 đã thu ở kỳ 11 (T = 30/11, phí đến 11/2026), ra 10/12:
        // thuê 01–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.484; phí T12 = 300.000 × 10 ÷ 31 = 96.774.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 12, 10), 6_000_000, d(2026, 11, 30), P11);
        in.schedule = new PaymentSchedule(FIXED_DAY, 5, POSTPAID, 26);
        SettlementResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                rent("Tiền thuê 01/12/2026–10/12/2026 (10/31 ngày)", 6_000_000, 1_935_484, d(2026, 12, 1),
                        d(2026, 12, 10)),
                fee("Phí dịch vụ tháng 12/2026 (10/31 ngày)", 300_000, 96_774, d(2026, 12, 1), d(2026, 12, 10)));
        assertThat(r.totalVnd()).isEqualTo(2_032_258);
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 10));
        assertThat(r.feesChargedThrough()).isEqualTo(P12);
        assertThat(r.refundHint()).isNull();
    }

    @Test void earlyMoveOutSuggestsRefundButChargesNothing() {
        // Q-24: đã thu đến 31/12, ra 10/12: không dòng thuê; gợi ý 21 ngày = 6.000.000 × 21 ÷ 31 = 4.064.516.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 12, 10), 6_000_000, d(2026, 12, 31), P11)
                .paid(d(2026, 12, 1), d(2026, 12, 31), 6_000_000);
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(r.refundHint()).isEqualTo(new RefundHint(d(2026, 12, 31), 21, 4_064_516));
        assertThat(r.lines()).containsExactly(
                fee("Phí dịch vụ tháng 12/2026 (10/31 ngày)", 300_000, 96_774, d(2026, 12, 1), d(2026, 12, 10)));
        assertThat(r.totalVnd()).isEqualTo(96_774);
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 31));
    }

    @Test void refundHintAcrossTwoRentMonths() {
        // Đã thu đến 31/01/2027, ra 20/12: tháng 12 11 ngày 6.000.000 × 11 ÷ 31 = 2.129.032; tháng 1 trọn 31 ngày,
        // giá tháng 1 6.300.000 → 2.129.032 + 6.300.000 = 8.429.032 (mỗi dòng đã lưu làm tròn riêng, giá của dòng đó).
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 12, 20), 6_000_000, d(2027, 1, 31), P11)
                .paid(d(2026, 12, 1), d(2026, 12, 31), 6_000_000)
                .paid(d(2027, 1, 1), d(2027, 1, 31), 6_300_000);
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(r.refundHint()).isEqualTo(new RefundHint(d(2027, 1, 31), 42, 8_429_032));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2027, 1, 31));
    }

    @Test void moveOutAfterEndDateChargesExtraDays() {
        // Q-26: kết thúc 30/11, T = 30/11, ra 05/12: thuê 01–05/12 = 6.000.000 × 5 ÷ 31 = 967.742;
        // phí T12 300.000 × 5 ÷ 31 = 48.387.
        In in = new In(d(2026, 3, 1), d(2026, 11, 30), d(2026, 12, 5), 6_000_000, d(2026, 11, 30), P11);
        SettlementResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                rent("Tiền thuê 01/12/2026–05/12/2026 (5/31 ngày)", 6_000_000, 967_742, d(2026, 12, 1),
                        d(2026, 12, 5)),
                fee("Phí dịch vụ tháng 12/2026 (5/31 ngày)", 300_000, 48_387, d(2026, 12, 1), d(2026, 12, 5)));
        assertThat(r.totalVnd()).isEqualTo(1_016_129);
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 5));
    }

    @Test void cancelBeforeMoveInHasNoRent() {
        // Q-28: bắt đầu 10/12, hóa đơn đầu thu 10/12–31/12 (T = 31/12), chưa tính phí tháng nào; ra = ngày bắt đầu.
        // Không dòng thuê; gợi ý 11/12–31/12 = 21 ngày, 7.000.000 × 21 ÷ 31 = 4.741.935. Phí T12 một ngày:
        // 300.000 × 1 ÷ 31 = 9.677.
        In in = new In(d(2026, 12, 10), d(2027, 12, 9), d(2026, 12, 10), 7_000_000, d(2026, 12, 31), null)
                .paid(d(2026, 12, 10), d(2026, 12, 31), 7_000_000);
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(r.refundHint()).isEqualTo(new RefundHint(d(2026, 12, 31), 21, 4_741_935));
        assertThat(r.lines()).containsExactly(
                fee("Phí dịch vụ tháng 12/2026 (1/31 ngày)", 300_000, 9_677, d(2026, 12, 10), d(2026, 12, 10)));
        assertThat(r.feesChargedThrough()).isEqualTo(P12);
    }

    @Test void rentCatchUpAfterSkippedPeriods() {
        // T = 30/09, ra 15/11: tháng 10 trọn, tháng 11 15/30 = 3.000.000; phí T10 trọn, T11 15/30 = 150.000.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 11, 15), 6_000_000, d(2026, 9, 30), YearMonth.of(2026, 9));
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).containsExactly(
                rent("Tiền thuê 01/10/2026–31/10/2026", 6_000_000, 6_000_000, d(2026, 10, 1), d(2026, 10, 31)),
                rent("Tiền thuê 01/11/2026–15/11/2026 (15/30 ngày)", 6_000_000, 3_000_000, d(2026, 11, 1),
                        d(2026, 11, 15)));
        assertThat(ofType(r, "FIXED_FEE")).containsExactly(
                fee("Phí dịch vụ tháng 10/2026", 300_000, 300_000, d(2026, 10, 1), d(2026, 10, 31)),
                fee("Phí dịch vụ tháng 11/2026 (15/30 ngày)", 300_000, 150_000, d(2026, 11, 1), d(2026, 11, 15)));
        assertThat(r.totalVnd()).isEqualTo(9_450_000);
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 11, 15));
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
    }

    @Test void manualLinesSignRules() {
        assertThatThrownBy(() -> new ManualLine("REFUND", "Hoàn tiền thuê", 100_000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ManualLine("REFUND", "Hoàn tiền thuê", 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ManualLine("DAMAGE", "Rèm cửa", -350_000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ManualLine("DAMAGE", "Rèm cửa", 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ManualLine("PENALTY", "Phạt trả sớm", -1))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ManualLine("ADJUSTMENT", "Giảm trừ", 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ManualLine("ONE_OFF", "Loại lạ", 1_000))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ManualLine("DAMAGE", " ", 1_000))
                .isInstanceOf(IllegalArgumentException.class);

        // Đúng dấu: dòng giữ thứ tự nhập, sau khoản phát sinh.
        In in = p201Input();
        in.utilities.clear();
        in.monthlyFees.clear();
        in.oneOffs.add(new OneOff("ONE_OFF", "Thay bóng đèn", 50_000));
        in.manualLines.add(new ManualLine("PENALTY", "Phạt báo trả muộn", 500_000));
        in.manualLines.add(new ManualLine("ADJUSTMENT", "Giảm trừ thiện chí", -20_000));
        in.manualLines.add(new ManualLine("REFUND", "Hoàn tiền thuê", -100_000));
        in.manualLines.add(new ManualLine("ADJUSTMENT", "Điều chỉnh tăng", 10_000));
        SettlementResult r = in.calc();
        assertThat(r.lines()).containsExactly(
                manual("ONE_OFF", "Thay bóng đèn", 50_000),
                manual("PENALTY", "Phạt báo trả muộn", 500_000),
                manual("ADJUSTMENT", "Giảm trừ thiện chí", -20_000),
                manual("REFUND", "Hoàn tiền thuê", -100_000),
                manual("ADJUSTMENT", "Điều chỉnh tăng", 10_000));
        assertThat(r.totalVnd()).isEqualTo(440_000);
    }

    @Test void totalCanBeNegativeWithRefund() {
        // Ra sớm 10/12 (đã thu đến 31/12), người vận hành nhận gợi ý và thêm dòng hoàn: 96.774 − 4.064.516.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 12, 10), 6_000_000, d(2026, 12, 31), P11)
                .paid(d(2026, 12, 1), d(2026, 12, 31), 6_000_000);
        in.manualLines.add(new ManualLine("REFUND", "Hoàn 21 ngày chưa ở", -4_064_516));
        SettlementResult r = in.calc();

        assertThat(r.totalVnd()).isEqualTo(-3_967_742);
        assertThat(r.lines().getLast()).isEqualTo(manual("REFUND", "Hoàn 21 ngày chưa ở", -4_064_516));
    }

    @Test void finalSegmentIsTieredSeparately() {
        // Q-16: 230 kWh kỳ 11 và 35 kWh đoạn cuối, mỗi nhóm đủ ngưỡng bậc: 540.000 + 70.000 = 610.000 (gộp 265 kWh
        // sẽ là 645.000).
        In in = p201Input();
        in.monthlyFees.clear();
        in.utilities.removeIf(u -> u.type() == MeterType.WATER);
        SettlementResult r = in.calc();

        assertThat(r.lines()).extracting(ReceivableLine.Value::description).containsExactly(
                "Điện kỳ 11/2026 bậc 1 (0–100)", "Điện kỳ 11/2026 bậc 2 (101–200)",
                "Điện kỳ 11/2026 bậc 3 (trên 200)", "Điện đến ngày trả 30/11/2026 bậc 1 (0–100)");
        assertThat(r.totalVnd()).isEqualTo(610_000).isNotEqualTo(645_000);
    }

    @Test void emptySettlementHasNoLinesAndZeroTotal() {
        // T = X, phí đã tính đến tháng chứa X, không điện nước, không dòng nhập tay: vẫn có kết quả, tổng 0 (Q-36).
        In in = new In(d(2026, 3, 1), d(2026, 11, 30), d(2026, 11, 30), 6_000_000, d(2026, 11, 30), P11);
        in.utilities.add(electricity(null, 5_475, 5_475, d(2026, 11, 26), d(2026, 11, 30)));
        SettlementResult r = in.calc();

        assertThat(r.lines()).isEmpty();
        assertThat(r.totalVnd()).isZero();
        assertThat(r.refundHint()).isNull();
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 11, 30));
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
    }

    @Test void startDay16ScheduleProratesByRentMonth() {
        // Theo ngày bắt đầu 16: tháng tiền thuê 16/11–15/12 (30 ngày), T = 15/11, ra 30/11:
        // thuê 16/11–30/11 = 6.000.000 × 15 ÷ 30 = 3.000.000. Phí theo tháng dương lịch, đã tính đến 11/2026.
        In in = new In(d(2026, 5, 16), d(2027, 5, 15), d(2026, 11, 30), 6_000_000, d(2026, 11, 15), P11);
        in.schedule = new PaymentSchedule(START_DAY, null, PREPAID, 7);
        SettlementResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                rent("Tiền thuê 16/11/2026–30/11/2026 (15/30 ngày)", 6_000_000, 3_000_000, d(2026, 11, 16),
                        d(2026, 11, 30)));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 11, 30));

        // Đã thu trọn tháng 16/11–15/12 mà ra 30/11: gợi ý 15 ngày ÷ 30 = 3.000.000.
        in.t = d(2026, 12, 15);
        in.paid(d(2026, 11, 16), d(2026, 12, 15), 6_000_000);
        SettlementResult early = in.calc();
        assertThat(ofType(early, "RENT")).isEmpty();
        assertThat(early.refundHint()).isEqualTo(new RefundHint(d(2026, 12, 15), 15, 3_000_000));
    }

    @Test void noRentYetStartsFromStartDate() {
        // Chưa có T (trả sau, ra trước kỳ đầu): thuê từ ngày bắt đầu 16/11 đến ra 30/11 = 6.000.000 × 15 ÷ 30.
        In in = new In(d(2026, 11, 16), d(2027, 11, 15), d(2026, 11, 30), 6_000_000, null, null);
        in.schedule = new PaymentSchedule(FIXED_DAY, 5, POSTPAID, 26);
        in.monthlyFees.clear();
        SettlementResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                rent("Tiền thuê 16/11/2026–30/11/2026 (15/30 ngày)", 6_000_000, 3_000_000, d(2026, 11, 16),
                        d(2026, 11, 30)));
    }

    @Test void feePointerNeverMovesBack() {
        // Con trỏ phí đã ở tháng 12 mà ra 30/11: không dòng phí, con trỏ giữ 12/2026.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 11, 30), 6_000_000, d(2026, 11, 30), P12);
        SettlementResult r = in.calc();

        assertThat(r.lines()).isEmpty();
        assertThat(r.feesChargedThrough()).isEqualTo(P12);
    }

    @Test void rejectsMoveOutBeforeStart() {
        assertThatThrownBy(() -> new In(d(2026, 3, 1), null, d(2026, 2, 28), 6_000_000, null, null).build())
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- Phán quyết R5 (kế hoạch 2d, việc 6) ----

    @Test void refundHintUsesThePriceOfEachStoredLine() {
        // R5(a): gia hạn sau khi hết hạn giữa tháng nên tháng 5/2027 có hai dòng đã lưu: 01–15/05 giá 6.000.000 và
        // 16–31/05 giá 6.300.000. Ra 20/05: 11 ngày chưa ở đều thuộc dòng thứ hai → 6.300.000 × 11 ÷ 31 = 2.235.484
        // (không phải giá đầu tháng 6.000.000 × 11 ÷ 31 = 2.129.032).
        In in = new In(d(2026, 6, 1), d(2027, 11, 30), d(2027, 5, 20), 6_000_000, d(2027, 5, 31), YearMonth.of(2027, 5))
                .paid(d(2027, 5, 1), d(2027, 5, 15), 6_000_000)
                .paid(d(2027, 5, 16), d(2027, 5, 31), 6_300_000);
        in.schedule = new PaymentSchedule(FIXED_DAY, 5, PREPAID, 26);
        in.rentAt = x -> x.isBefore(d(2027, 5, 16)) ? 6_000_000L : 6_300_000L;
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(r.refundHint()).isEqualTo(new RefundHint(d(2027, 5, 31), 11, 2_235_484));
    }

    @Test void refundHintRejectsStoredLinesThatDoNotCoverTheUnusedDays() {
        // Bên gom phải đưa đủ các dòng tiền thuê đã lưu phủ (X, T]; thiếu thì bộ tính không đoán giá.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 12, 20), 6_000_000, d(2027, 1, 31), P11)
                .paid(d(2026, 12, 1), d(2026, 12, 31), 6_000_000);
        assertThatThrownBy(in::calc).isInstanceOf(IllegalStateException.class);
    }

    // ---- Hợp đồng nhập: tiền thuê đã trả ngoài hệ thống (kế hoạch 2e, việc 3; Q-31) ----

    @Test void refundHintPricesDaysPaidOutsideTheSystemAtContractRent() {
        // P.202 nhập với tiền thuê đã trả đến 31/10, ra 20/10, không có dòng tiền thuê nào đã lưu: 11 ngày theo giá
        // hợp đồng tại đầu tháng tiền thuê 10: 6.000.000 × 11 ÷ 31 = 2.129.032. Không có dòng tiền thuê.
        In in = new In(d(2026, 6, 1), d(2027, 5, 31), d(2026, 10, 20), 6_000_000, d(2026, 10, 31),
                YearMonth.of(2026, 9));
        in.paidOutside = d(2026, 10, 31);
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(r.refundHint()).isEqualTo(new RefundHint(d(2026, 10, 31), 11, 2_129_032));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 10, 31));
    }

    @Test void refundHintMixesDaysPaidOutsideAndStoredLines() {
        // Đã trả ngoài hệ thống đến 30/09; kỳ 9 thu tháng 10 bằng dòng đã lưu giá 6.300.000 (giá lưu trên dòng, R5).
        // Ra 20/09: 10 ngày tháng 9 theo giá hợp đồng đầu tháng 9 (6.000.000 × 10 ÷ 30 = 2.000.000), 31 ngày tháng 10
        // theo dòng (6.300.000 × 31 ÷ 31). Mỗi tháng tiền thuê làm tròn một lần.
        In in = new In(d(2026, 6, 1), d(2027, 5, 31), d(2026, 9, 20), 6_000_000, d(2026, 10, 31),
                YearMonth.of(2026, 9)).paid(d(2026, 10, 1), d(2026, 10, 31), 6_300_000);
        in.paidOutside = d(2026, 9, 30);
        SettlementResult r = in.calc();

        assertThat(r.refundHint()).isEqualTo(new RefundHint(d(2026, 10, 31), 41, 8_300_000));
    }

    @Test void refundHintForDaysPaidOutsideUsesRentAtStartOfEachRentMonthAndRoundsPerMonth() {
        // Đã trả ngoài hệ thống đến 30/11, giá đổi từ 01/11 (6.000.000 → 6.600.000). Ra 10/10: tháng 10 có 21 ngày
        // theo 6.000.000 (6.000.000 × 21 ÷ 31 = 4.064.516,1 → 4.064.516), tháng 11 trọn 6.600.000.
        In in = new In(d(2026, 6, 1), null, d(2026, 10, 10), 6_000_000, d(2026, 11, 30), YearMonth.of(2026, 9));
        in.rentAt = x -> x.isBefore(d(2026, 11, 1)) ? 6_000_000L : 6_600_000L;
        in.paidOutside = d(2026, 11, 30);
        SettlementResult r = in.calc();

        assertThat(r.refundHint()).isEqualTo(new RefundHint(d(2026, 11, 30), 51, 10_664_516));
    }

    @Test void refundHintStillRejectsAHoleAfterTheDaysPaidOutside() {
        // Trả ngoài hệ thống đến 30/09, T 30/11 nhưng chỉ có dòng tháng 11: tháng 10 hở thật (không phải tiền đã trả
        // ngoài hệ thống), bên gom thiếu dòng.
        In in = new In(d(2026, 6, 1), null, d(2026, 9, 20), 6_000_000, d(2026, 11, 30), YearMonth.of(2026, 9))
                .paid(d(2026, 11, 1), d(2026, 11, 30), 6_000_000);
        in.paidOutside = d(2026, 9, 30);
        assertThatThrownBy(in::calc).isInstanceOf(IllegalStateException.class);
    }

    @Test void importedWithNothingPaidHasTAtDayBeforeStart() {
        // Nhập với "đã trả đến" = ngày liền trước ngày bắt đầu: T = start − 1 hợp lệ, tiền thuê thu từ ngày bắt đầu.
        In in = new In(d(2026, 6, 1), null, d(2026, 6, 10), 6_000_000, d(2026, 5, 31), YearMonth.of(2026, 5));
        in.paidOutside = d(2026, 5, 31);
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).extracting(ReceivableLine.Value::periodFrom).containsExactly(d(2026, 6, 1));
        assertThat(r.refundHint()).isNull();
    }

    @Test void paidOutsideAfterTIsRejected() {
        In in = new In(d(2026, 6, 1), null, d(2026, 9, 20), 6_000_000, d(2026, 9, 30), YearMonth.of(2026, 9));
        in.paidOutside = d(2026, 10, 31);
        assertThatThrownBy(in::build).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void utilitiesMustChainPerMeter() {
        // R5(b): mỗi đồng hồ, các đoạn nối nhau (chỉ số đầu = chỉ số cuối của đoạn trước), tối đa một đoạn cuối
        // (periodMonth null) và nó đứng sau cùng. Lần đọc kỳ 11 đưa hai lần → lỗi; đoạn cuối phủ lại kỳ 11 → lỗi.
        In twice = p201Input();
        twice.utilities.add(1, electricity(P11, 5_210, 5_440, d(2026, 10, 26), d(2026, 11, 25)));
        assertThatThrownBy(twice::calc).isInstanceOf(IllegalStateException.class);

        In overlapping = p201Input();
        overlapping.utilities.set(2, electricity(null, 5_210, 5_475, d(2026, 10, 26), d(2026, 11, 30)));
        assertThatThrownBy(overlapping::calc).isInstanceOf(IllegalStateException.class);

        In twoFinals = p201Input();
        twoFinals.utilities.add(electricity(null, 5_475, 5_480, d(2026, 11, 30), d(2026, 11, 30)));
        assertThatThrownBy(twoFinals::calc).isInstanceOf(IllegalStateException.class);

        In finalFirst = p201Input();
        finalFirst.utilities.clear();
        finalFirst.utilities.add(electricity(null, 5_440, 5_475, d(2026, 11, 26), d(2026, 11, 30)));
        finalFirst.utilities.add(electricity(P11, 5_475, 5_500, d(2026, 10, 26), d(2026, 11, 25)));
        assertThatThrownBy(finalFirst::calc).isInstanceOf(IllegalStateException.class);

        // Thay đồng hồ giữa chừng: chỉ số mới nhỏ hơn mà vẫn nối nhau theo thứ tự kỳ → hợp lệ. Kỳ 10 140 kWh
        // 300.000; kỳ 11 180 kWh 400.000; đoạn cuối 10 kWh 20.000.
        In replaced = p201Input();
        replaced.utilities.clear();
        replaced.monthlyFees.clear();
        replaced.utilities.add(new MeterUsage(P10, ELEC, MeterType.ELECTRICITY, "Điện", FeeKind.METERED_TIERED, 5_000,
                120, 140, null, TIERS, d(2026, 9, 26), d(2026, 10, 25)));
        replaced.utilities.add(electricity(P11, 120, 300, d(2026, 10, 26), d(2026, 11, 25)));
        replaced.utilities.add(electricity(null, 300, 310, d(2026, 11, 26), d(2026, 11, 30)));
        assertThat(replaced.calc().totalVnd()).isEqualTo(300_000 + 400_000 + 20_000);
    }

    @Test void rejectsRentPointerBeforeTheDayBeforeStart() {
        // R5(e): T không được trước ngày bắt đầu − 1 (T = ngày bắt đầu − 1 vẫn được: chưa có ngày nào).
        assertThatThrownBy(() -> new In(d(2026, 3, 1), null, d(2026, 11, 30), 6_000_000, d(2026, 2, 27), null).build())
                .isInstanceOf(IllegalArgumentException.class);
        SettlementResult r = new In(d(2026, 3, 1), null, d(2026, 3, 10), 6_000_000, d(2026, 2, 28), null).calc();
        assertThat(ofType(r, "RENT")).containsExactly(
                rent("Tiền thuê 01/03/2026–10/03/2026 (10/31 ngày)", 6_000_000, 1_935_484, d(2026, 3, 1),
                        d(2026, 3, 10)));
    }

    @Test void rentCatchUpAcrossRentChangeUsesEachMonthsPrice() {
        // R5(d): T = 30/09 < X = 15/11, giá lên 6.300.000 từ 01/11: tháng 10 giá cũ 6.000.000; 01–15/11 giá mới
        // 6.300.000 × 15 ÷ 30 = 3.150.000.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 11, 15), 0, d(2026, 9, 30), P11);
        in.rentAt = x -> x.isBefore(d(2026, 11, 1)) ? 6_000_000L : 6_300_000L;
        SettlementResult r = in.calc();

        assertThat(ofType(r, "RENT")).containsExactly(
                rent("Tiền thuê 01/10/2026–31/10/2026", 6_000_000, 6_000_000, d(2026, 10, 1), d(2026, 10, 31)),
                rent("Tiền thuê 01/11/2026–15/11/2026 (15/30 ngày)", 6_300_000, 3_150_000, d(2026, 11, 1),
                        d(2026, 11, 15)));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 11, 15));
    }

    @Test void moveOutTheDayAfterRentPointerIsOneDayLine() {
        // R5(d): X = T + 1: một dòng một ngày 6.000.000 × 1 ÷ 31 = 193.548; phí T12 300.000 × 1 ÷ 31 = 9.677.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 12, 1), 6_000_000, d(2026, 11, 30), P11);
        SettlementResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                rent("Tiền thuê 01/12/2026–01/12/2026 (1/31 ngày)", 6_000_000, 193_548, d(2026, 12, 1),
                        d(2026, 12, 1)),
                fee("Phí dịch vụ tháng 12/2026 (1/31 ngày)", 300_000, 9_677, d(2026, 12, 1), d(2026, 12, 1)));
        assertThat(r.refundHint()).isNull();
    }

    @Test void leapYearFebruary() {
        // R5(d): tháng 2/2028 có 29 ngày. Ra 29/02: trọn tháng, không ghi "(…/… ngày)"; ra 15/02: 15/29.
        In full = new In(d(2027, 6, 1), d(2028, 5, 31), d(2028, 2, 29), 6_000_000, d(2028, 1, 31),
                YearMonth.of(2028, 1));
        assertThat(full.calc().lines()).containsExactly(
                rent("Tiền thuê 01/02/2028–29/02/2028", 6_000_000, 6_000_000, d(2028, 2, 1), d(2028, 2, 29)),
                fee("Phí dịch vụ tháng 02/2028", 300_000, 300_000, d(2028, 2, 1), d(2028, 2, 29)));

        // 6.000.000 × 15 ÷ 29 = 3.103.448,3 → 3.103.448; 300.000 × 15 ÷ 29 = 155.172,4 → 155.172.
        In half = new In(d(2027, 6, 1), d(2028, 5, 31), d(2028, 2, 15), 6_000_000, d(2028, 1, 31),
                YearMonth.of(2028, 1));
        assertThat(half.calc().lines()).containsExactly(
                rent("Tiền thuê 01/02/2028–15/02/2028 (15/29 ngày)", 6_000_000, 3_103_448, d(2028, 2, 1),
                        d(2028, 2, 15)),
                fee("Phí dịch vụ tháng 02/2028 (15/29 ngày)", 300_000, 155_172, d(2028, 2, 1), d(2028, 2, 15)));

        // Đã thu trọn tháng 2/2028, ra 15/02: gợi ý 14 ngày ÷ 29 = 2.896.552.
        In early = new In(d(2027, 6, 1), d(2028, 5, 31), d(2028, 2, 15), 6_000_000, d(2028, 2, 29),
                YearMonth.of(2028, 1)).paid(d(2028, 2, 1), d(2028, 2, 29), 6_000_000);
        assertThat(early.calc().refundHint()).isEqualTo(new RefundHint(d(2028, 2, 29), 14, 2_896_552));
    }

    @Test void catchUpFeeUsesEachMonthsRate() {
        // R5(d): phí đã tính đến 09/2026, đơn giá 300.000 đến 31/10 rồi 350.000 từ 01/11; ra 15/11 (T = X).
        // Tháng 10 thu bù, giá tại 31/10 = 300.000; tháng 11 giá tại X = 350.000 × 15 ÷ 30 = 175.000.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 11, 15), 6_000_000, d(2026, 11, 15),
                YearMonth.of(2026, 9));
        in.monthlyFees = new ArrayList<>(List.of(new FeeCharge("Phí dịch vụ", FeeKind.FIXED, 1,
                x -> x.isBefore(d(2026, 11, 1)) ? 300_000L : 350_000L)));
        SettlementResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                fee("Phí dịch vụ tháng 10/2026", 300_000, 300_000, d(2026, 10, 1), d(2026, 10, 31)),
                fee("Phí dịch vụ tháng 11/2026 (15/30 ngày)", 350_000, 175_000, d(2026, 11, 1), d(2026, 11, 15)));
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
    }

    @Test void perHeadFeeWithSeveralHeads() {
        // R5(d): 3 người, phí rác 20.000/người, ra 10/12: 20.000 × 3 × 10 ÷ 31 = 19.354,8 → 19.355.
        In in = new In(d(2026, 3, 1), d(2027, 2, 28), d(2026, 12, 10), 6_000_000, d(2026, 12, 10), P11);
        in.heads = 3;
        in.monthlyFees = new ArrayList<>(List.of(new FeeCharge("Rác", FeeKind.PER_HEAD, 1, x -> 20_000L)));
        SettlementResult r = in.calc();

        assertThat(r.lines()).containsExactly(new ReceivableLine.Value("PER_HEAD_FEE",
                "Rác tháng 12/2026 (10/31 ngày)", 3L, 20_000L, 19_355, d(2026, 12, 1), d(2026, 12, 10), null, null,
                null));
    }
}
