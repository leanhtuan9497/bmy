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
import java.util.UUID;
import java.util.function.Function;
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

/**
 * Bộ tính hóa đơn kỳ của một hợp đồng (Q-04, Q-11, Q-12, Q-14…Q-17, Q-25). Mặc định: ngày đọc 25,
 * {@link PaymentSchedule#DEFAULT}, kỳ 2026-11 (đọc 25/11), bảng giá mẫu (du-lieu-mau.md mục 3). Mọi số tiền tính
 * tay theo Q-11 (nhân trước chia sau, nửa lên).
 */
class PeriodCalculatorTest {

    static final int READING_DAY = 25;
    static final YearMonth P10 = YearMonth.of(2026, 10);
    static final YearMonth P11 = YearMonth.of(2026, 11);
    static final YearMonth P12 = YearMonth.of(2026, 12);
    static final List<FeeTier> TIERS = List.of(new FeeTier(100L, 2_000), new FeeTier(200L, 2_500),
            new FeeTier(null, 3_000));
    static final UUID ELEC = UUID.fromString("00000000-0000-0000-0000-00000000000e");
    static final UUID WATER = UUID.fromString("00000000-0000-0000-0000-00000000000a");
    static final FeeCharge SERVICE = new FeeCharge("Phí dịch vụ", FeeKind.FIXED, 1, d -> 300_000L);

    static LocalDate d(int year, int month, int day) {
        return LocalDate.of(year, month, day);
    }

    /** Bộ dữ liệu vào, sửa từng trường rồi {@link #build()}. */
    static final class In {
        YearMonth period = P11;
        PaymentSchedule schedule = PaymentSchedule.DEFAULT;
        LocalDate start;
        LocalDate end;
        LocalDate t;
        YearMonth fees;
        ToLongFunction<LocalDate> rentAt;
        int heads = 1;
        List<MeterUsage> utilities = new ArrayList<>();
        List<FeeCharge> monthlyFees = new ArrayList<>(List.of(SERVICE));
        List<OneOff> oneOffs = new ArrayList<>();

        In(LocalDate start, LocalDate end, long rent, LocalDate t, YearMonth fees) {
            this.start = start;
            this.end = end;
            this.rentAt = x -> rent;
            this.t = t;
            this.fees = fees;
        }

        PeriodInput build() {
            return new PeriodInput(period, period.atDay(READING_DAY), READING_DAY, schedule, start, end, t, fees,
                    rentAt, heads, utilities, monthlyFees, oneOffs);
        }

        PeriodResult calc() {
            return PeriodCalculator.calculate(build());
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

    static MeterUsage elec11(long from, long to) {
        return electricity(P11, from, to, d(2026, 10, 26), d(2026, 11, 25));
    }

    static MeterUsage water11(long from, long to) {
        return water(P11, from, to, d(2026, 10, 26), d(2026, 11, 25));
    }

    static ReceivableLine.Value rent(String description, long unit, long amount, LocalDate from, LocalDate to) {
        return new ReceivableLine.Value("RENT", description, 1L, unit, amount, from, to, null, null, null);
    }

    static ReceivableLine.Value fee(String type, String description, long quantity, long unit, long amount,
            LocalDate from, LocalDate to) {
        return new ReceivableLine.Value(type, description, quantity, unit, amount, from, to, null, null, null);
    }

    static List<ReceivableLine.Value> ofType(PeriodResult r, String type) {
        return r.lines().stream().filter(l -> l.type().equals(type)).toList();
    }

    static long sum(List<ReceivableLine.Value> lines) {
        return lines.stream().mapToLong(ReceivableLine.Value::amountVnd).sum();
    }

    @Test void p203Period11() {
        // du-lieu-mau mục 5: 6.000.000 + 312.500 + 187.000 + 300.000 = 6.799.500
        In in = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2026, 11, 30), P10);
        in.heads = 2;
        in.utilities.add(elec11(4_182, 4_327));
        in.utilities.add(water11(318, 329));
        PeriodResult r = in.calc();

        LocalDate from = d(2026, 10, 26);
        LocalDate to = d(2026, 11, 25);
        assertThat(r.lines()).containsExactly(
                rent("Tiền thuê 01/12/2026–31/12/2026", 6_000_000, 6_000_000, d(2026, 12, 1), d(2026, 12, 31)),
                new ReceivableLine.Value("ELECTRICITY", "Điện kỳ 11/2026 bậc 1 (0–100)", 100L, 2_000L, 200_000,
                        from, to, ELEC, 4_182L, 4_327L),
                new ReceivableLine.Value("ELECTRICITY", "Điện kỳ 11/2026 bậc 2 (101–200)", 45L, 2_500L, 112_500,
                        from, to, ELEC, 4_182L, 4_327L),
                new ReceivableLine.Value("WATER", "Nước kỳ 11/2026", 11L, 17_000L, 187_000, from, to, WATER, 318L,
                        329L),
                fee("FIXED_FEE", "Phí dịch vụ tháng 11/2026", 1, 300_000, 300_000, d(2026, 11, 1),
                        d(2026, 11, 30)));
        assertThat(r.totalVnd()).isEqualTo(6_799_500);
        assertThat(r.issueDate()).isEqualTo(d(2026, 11, 26));
        assertThat(r.dueDate()).isEqualTo(d(2026, 12, 5));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 31));
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
        assertThat(r.isEmpty()).isFalse();
    }

    @Test void p102WithOneOff() {
        // 5.500.000 + 96 kWh 192.000 + 8 m³ 136.000 + 300.000 + 120.000 = 6.248.000
        In in = new In(d(2026, 1, 1), d(2026, 12, 31), 5_500_000, d(2026, 11, 30), P10);
        in.utilities.add(elec11(1_000, 1_096));
        in.utilities.add(water11(100, 108));
        in.oneOffs.add(new OneOff("ONE_OFF", "Thay bản lề tủ, lỗi do khách", 120_000));
        PeriodResult r = in.calc();

        assertThat(r.lines()).extracting(ReceivableLine.Value::type).containsExactly(
                "RENT", "ELECTRICITY", "WATER", "FIXED_FEE", "ONE_OFF");
        assertThat(r.lines().getLast()).isEqualTo(new ReceivableLine.Value("ONE_OFF",
                "Thay bản lề tủ, lỗi do khách", 1L, 120_000L, 120_000, null, null, null, null, null));
        assertThat(sum(ofType(r, "ELECTRICITY"))).isEqualTo(192_000);
        assertThat(sum(ofType(r, "WATER"))).isEqualTo(136_000);
        assertThat(r.totalVnd()).isEqualTo(6_248_000);
    }

    @Test void p304FirstPeriod() {
        // Vào 16/11, hóa đơn đầu thu 16/11–30/11 (T = 30/11), chưa tính phí tháng nào. Kỳ 11: tháng 12 6.500.000 +
        // 30 kWh 60.000 + 2 m³ 34.000 + phí tháng 11: 300.000 × 15 ÷ 30 = 150.000 → 6.744.000 (Q-11, Q-14).
        In in = new In(d(2026, 11, 16), d(2027, 11, 15), 6_500_000, d(2026, 11, 30), null);
        in.utilities.add(electricity(P11, 2_740, 2_770, d(2026, 11, 16), d(2026, 11, 25)));
        in.utilities.add(water(P11, 198, 200, d(2026, 11, 16), d(2026, 11, 25)));
        PeriodResult r = in.calc();

        assertThat(ofType(r, "RENT")).containsExactly(
                rent("Tiền thuê 01/12/2026–31/12/2026", 6_500_000, 6_500_000, d(2026, 12, 1), d(2026, 12, 31)));
        assertThat(sum(ofType(r, "ELECTRICITY"))).isEqualTo(60_000);
        assertThat(sum(ofType(r, "WATER"))).isEqualTo(34_000);
        assertThat(ofType(r, "FIXED_FEE")).containsExactly(fee("FIXED_FEE",
                "Phí dịch vụ tháng 11/2026 (15/30 ngày)", 1, 300_000, 150_000, d(2026, 11, 16), d(2026, 11, 30)));
        assertThat(r.totalVnd()).isEqualTo(6_744_000);
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
    }

    @Test void p305Tiered() {
        // 262 kWh = 200.000 + 250.000 + 62 × 3.000 = 636.000; 5.800.000 + 636.000 + 170.000 + 300.000 = 6.906.000
        In in = new In(d(2026, 8, 1), d(2027, 7, 31), 5_800_000, d(2026, 11, 30), P10);
        in.heads = 2;
        in.utilities.add(elec11(6_118, 6_380));
        in.utilities.add(water11(512, 522));
        PeriodResult r = in.calc();

        assertThat(ofType(r, "ELECTRICITY")).extracting(ReceivableLine.Value::description,
                        ReceivableLine.Value::quantity, ReceivableLine.Value::amountVnd)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Điện kỳ 11/2026 bậc 1 (0–100)", 100L, 200_000L),
                        org.assertj.core.groups.Tuple.tuple("Điện kỳ 11/2026 bậc 2 (101–200)", 100L, 250_000L),
                        org.assertj.core.groups.Tuple.tuple("Điện kỳ 11/2026 bậc 3 (trên 200)", 62L, 186_000L));
        assertThat(r.totalVnd()).isEqualTo(6_906_000);
    }

    @Test void villaRentOnly() {
        In in = new In(d(2026, 9, 1), d(2027, 2, 28), 45_000_000, d(2026, 11, 30), P10);
        in.heads = 4;
        in.monthlyFees.clear();
        PeriodResult r = in.calc();

        assertThat(r.lines()).containsExactly(rent("Tiền thuê 01/12/2026–31/12/2026", 45_000_000, 45_000_000,
                d(2026, 12, 1), d(2026, 12, 31)));
        assertThat(r.totalVnd()).isEqualTo(45_000_000);
    }

    @Test void feeMonthMissedByLateStartIsChargedNextPeriod() {
        // Q-13/Q-14: vào 28/11, kích hoạt sau chốt kỳ 11, hóa đơn đầu thu 28/11–31/12 (T = 31/12), không có phí.
        // Kỳ 12 (đọc 25/12): tháng 1 (hạn 05/01 → phát hành 26/12 → kỳ 12) 7.000.000; phí tháng 11 = 300.000 × 3 ÷ 30
        // = 30.000; phí tháng 12 = 300.000; điện từ lần đọc nhận phòng 28/11: 20 kWh = 40.000. Tổng 7.370.000.
        In in = new In(d(2026, 11, 28), d(2027, 11, 27), 7_000_000, d(2026, 12, 31), null);
        in.period = P12;
        in.utilities.add(electricity(P12, 500, 520, d(2026, 11, 28), d(2026, 12, 25)));
        PeriodResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                rent("Tiền thuê 01/01/2027–31/01/2027", 7_000_000, 7_000_000, d(2027, 1, 1), d(2027, 1, 31)),
                new ReceivableLine.Value("ELECTRICITY", "Điện kỳ 12/2026 bậc 1 (0–100)", 20L, 2_000L, 40_000,
                        d(2026, 11, 28), d(2026, 12, 25), ELEC, 500L, 520L),
                fee("FIXED_FEE", "Phí dịch vụ tháng 11/2026 (3/30 ngày)", 1, 300_000, 30_000, d(2026, 11, 28),
                        d(2026, 11, 30)),
                fee("FIXED_FEE", "Phí dịch vụ tháng 12/2026", 1, 300_000, 300_000, d(2026, 12, 1),
                        d(2026, 12, 31)));
        assertThat(r.totalVnd()).isEqualTo(7_370_000);
        assertThat(r.issueDate()).isEqualTo(d(2026, 12, 26));
        assertThat(r.dueDate()).isEqualTo(d(2027, 1, 5));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2027, 1, 31));
        assertThat(r.feesChargedThrough()).isEqualTo(P12);
    }

    @Test void twoUnbilledUtilityPeriodsAreTieredSeparately() {
        // Q-16: 230 kWh kỳ 11 = 200.000 + 250.000 + 30 × 3.000 = 540.000; 35 kWh kỳ 12 = 70.000; gộp sẽ là 645.000.
        In in = new In(d(2026, 3, 1), null, 6_000_000, d(2026, 12, 31), P11);
        in.period = P12;
        in.utilities.add(electricity(P11, 5_210, 5_440, d(2026, 10, 26), d(2026, 11, 25)));
        in.utilities.add(electricity(P12, 5_440, 5_475, d(2026, 11, 26), d(2026, 12, 25)));
        PeriodResult r = in.calc();

        List<ReceivableLine.Value> elec = ofType(r, "ELECTRICITY");
        assertThat(elec).extracting(ReceivableLine.Value::description, ReceivableLine.Value::amountVnd,
                        ReceivableLine.Value::readingFrom, ReceivableLine.Value::periodTo)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("Điện kỳ 11/2026 bậc 1 (0–100)", 200_000L, 5_210L,
                                d(2026, 11, 25)),
                        org.assertj.core.groups.Tuple.tuple("Điện kỳ 11/2026 bậc 2 (101–200)", 250_000L, 5_210L,
                                d(2026, 11, 25)),
                        org.assertj.core.groups.Tuple.tuple("Điện kỳ 11/2026 bậc 3 (trên 200)", 90_000L, 5_210L,
                                d(2026, 11, 25)),
                        org.assertj.core.groups.Tuple.tuple("Điện kỳ 12/2026 bậc 1 (0–100)", 70_000L, 5_440L,
                                d(2026, 12, 25)));
        assertThat(sum(elec)).isEqualTo(610_000);
    }

    @Test void rentCatchUpAfterSkippedPeriodIsOneLinePerMonth() {
        // T = 30/11, kỳ 11 chưa tính; kỳ 12: tháng 12 (kỳ 11) và tháng 1 (kỳ 12), mỗi tháng một dòng (Q-12).
        In in = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2026, 11, 30), P10);
        in.period = P12;
        PeriodResult r = in.calc();

        assertThat(ofType(r, "RENT")).containsExactly(
                rent("Tiền thuê 01/12/2026–31/12/2026", 6_000_000, 6_000_000, d(2026, 12, 1), d(2026, 12, 31)),
                rent("Tiền thuê 01/01/2027–31/01/2027", 6_000_000, 6_000_000, d(2027, 1, 1), d(2027, 1, 31)));
        assertThat(ofType(r, "FIXED_FEE")).extracting(ReceivableLine.Value::description).containsExactly(
                "Phí dịch vụ tháng 11/2026", "Phí dịch vụ tháng 12/2026");
        assertThat(r.totalVnd()).isEqualTo(12_600_000);
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2027, 1, 31));
    }

    @Test void expiredUnhandledContractYieldsEmptyResultAndKeepsPointers() {
        // Q-25: kết thúc 31/10, kỳ 11 đọc 25/11: không tính gì, hai con trỏ giữ nguyên, điện nước và phí tích lại.
        In in = new In(d(2025, 11, 1), d(2026, 10, 31), 6_000_000, d(2026, 10, 31), P10);
        in.utilities.add(elec11(4_182, 4_327));
        in.oneOffs.add(new OneOff("ONE_OFF", "Thay bóng đèn", 50_000));
        PeriodResult r = in.calc();

        assertThat(r.isEmpty()).isTrue();
        assertThat(r.lines()).isEmpty();
        assertThat(r.totalVnd()).isZero();
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 10, 31));
        assertThat(r.feesChargedThrough()).isEqualTo(P10);
        assertThat(r.issueDate()).isEqualTo(d(2026, 11, 26));
        assertThat(r.dueDate()).isEqualTo(d(2026, 12, 5));
    }

    @Test void recalculationDoesNotApplyTheExpiredUnhandledSkip() {
        // Tính lại (skipExpiredUnhandled = false): kết thúc 20/11 trước ngày đọc 25/11 mà vẫn giữ điện nước, khoản phát
        // sinh, và phí tháng 11 chia đến ngày kết thúc: 300.000 × 20 ÷ 30 = 200.000. Không tiền thuê sau ngày kết thúc.
        In in = new In(d(2025, 11, 1), d(2026, 11, 20), 6_000_000, d(2026, 11, 20), P10);
        in.utilities.add(elec11(4_182, 4_327));
        in.oneOffs.add(new OneOff("ONE_OFF", "Thay bóng đèn", 50_000));
        PeriodResult r = PeriodCalculator.calculate(in.build(), false);

        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(ofType(r, "ELECTRICITY")).isNotEmpty();
        assertThat(ofType(r, "ONE_OFF")).hasSize(1);
        assertThat(ofType(r, "FIXED_FEE")).containsExactly(fee("FIXED_FEE", "Phí dịch vụ tháng 11/2026 (20/30 ngày)",
                1, 300_000, 200_000, d(2026, 11, 1), d(2026, 11, 20)));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 11, 20));
        assertThat(PeriodCalculator.calculate(in.build(), true).isEmpty()).isTrue();
    }

    @Test void contractEndingMidMonthProratesLastRentAndFees() {
        // Kết thúc 20/12, kỳ 11: tiền thuê 01/12–20/12 = 6.000.000 × 20 ÷ 31 = 3.870.967,74 → 3.870.968.
        In in = new In(d(2026, 5, 1), d(2026, 12, 20), 6_000_000, d(2026, 11, 30), P10);
        PeriodResult r = in.calc();
        assertThat(ofType(r, "RENT")).containsExactly(rent("Tiền thuê 01/12/2026–20/12/2026 (20/31 ngày)",
                6_000_000, 3_870_968, d(2026, 12, 1), d(2026, 12, 20)));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 20));

        // Kết thúc 28/12 (không trước ngày đọc 25/12), kỳ 12, tiền thuê đã tính đến 28/12: phí tháng 12 =
        // 300.000 × 28 ÷ 31 = 270.967,74 → 270.968; không còn dòng tiền thuê.
        In last = new In(d(2026, 5, 1), d(2026, 12, 28), 6_000_000, d(2026, 12, 28), P11);
        last.period = P12;
        PeriodResult r12 = last.calc();
        assertThat(r12.lines()).containsExactly(fee("FIXED_FEE", "Phí dịch vụ tháng 12/2026 (28/31 ngày)", 1,
                300_000, 270_968, d(2026, 12, 1), d(2026, 12, 28)));
        assertThat(r12.rentCalculatedThrough()).isEqualTo(d(2026, 12, 28));
    }

    @Test void rentNeverGoesPastEndDate() {
        // Q-25 ví dụ P.102: kết thúc 31/12, chưa gia hạn; kỳ 12 không có tiền thuê tháng 1, chỉ điện nước và phí.
        In in = new In(d(2026, 1, 1), d(2026, 12, 31), 5_500_000, d(2026, 12, 31), P11);
        in.period = P12;
        in.utilities.add(electricity(P12, 1_096, 1_196, d(2026, 11, 26), d(2026, 12, 25)));
        PeriodResult r = in.calc();

        assertThat(ofType(r, "RENT")).isEmpty();
        assertThat(r.lines()).extracting(ReceivableLine.Value::type).containsExactly("ELECTRICITY", "FIXED_FEE");
        assertThat(r.totalVnd()).isEqualTo(200_000 + 300_000);
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 31));
    }

    @Test void startDay16ScheduleDatesAndMonth() {
        // Q-04: theo ngày bắt đầu 16, trả trước, phát hành ngày 7. Hóa đơn đầu thu 16/11–15/12 (T = 15/12).
        // Kỳ 11: 16/12–15/01 → hạn 16/12 → phát hành 07/12 → kỳ 11; 16/01–15/02 → phát hành 07/01 → kỳ 12.
        In in = new In(d(2026, 11, 16), d(2027, 11, 15), 6_500_000, d(2026, 12, 15), null);
        in.schedule = new PaymentSchedule(START_DAY, null, PREPAID, 7);
        in.monthlyFees.clear();
        PeriodResult r = in.calc();

        assertThat(r.issueDate()).isEqualTo(d(2026, 12, 7));
        assertThat(r.dueDate()).isEqualTo(d(2026, 12, 16));
        assertThat(r.lines()).containsExactly(rent("Tiền thuê 16/12/2026–15/01/2027", 6_500_000, 6_500_000,
                d(2026, 12, 16), d(2027, 1, 15)));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2027, 1, 15));
    }

    @Test void postpaidChargesTheMonthJustEnded() {
        // Q-04: ngày cố định, trả sau: tháng 11 → hạn 05/12 → phát hành 26/11 → kỳ 11; tháng 12 → kỳ 12.
        In in = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2026, 10, 31), P10);
        in.schedule = new PaymentSchedule(FIXED_DAY, 5, POSTPAID, 26);
        PeriodResult r = in.calc();

        assertThat(ofType(r, "RENT")).containsExactly(
                rent("Tiền thuê 01/11/2026–30/11/2026", 6_000_000, 6_000_000, d(2026, 11, 1), d(2026, 11, 30)));
        assertThat(r.issueDate()).isEqualTo(d(2026, 11, 26));
        assertThat(r.dueDate()).isEqualTo(d(2026, 12, 5));
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 11, 30));
        assertThat(r.totalVnd()).isEqualTo(6_300_000);
    }

    @Test void effectiveEndIsEarlierOfEndDateAndMoveOut() {
        // Hợp đồng đã báo trả (có ngày ra X): ngày kết thúc hiệu dụng là X, kể cả khi X sau ngày kết thúc (Q-26: khách
        // ở và trả đến ngày ra); chưa báo trả: ngày kết thúc.
        assertThat(PeriodCalculator.effectiveEnd(d(2027, 4, 30), d(2026, 12, 10))).isEqualTo(d(2026, 12, 10));
        assertThat(PeriodCalculator.effectiveEnd(d(2026, 11, 30), d(2026, 12, 10))).isEqualTo(d(2026, 12, 10));
        assertThat(PeriodCalculator.effectiveEnd(d(2027, 4, 30), null)).isEqualTo(d(2027, 4, 30));
        assertThat(PeriodCalculator.effectiveEnd(null, null)).isNull();

        // Q-23: P.201 ra 10/12, kỳ 11: thuê 01/12–10/12 = 6.000.000 × 10 ÷ 31 = 1.935.483,87 → 1.935.484; điện nước
        // kỳ 11 (230 kWh = 540.000, 12 m³ = 204.000); phí tháng 11 trọn.
        In in = new In(d(2026, 3, 1), PeriodCalculator.effectiveEnd(d(2026, 11, 30), d(2026, 12, 10)), 6_000_000,
                d(2026, 11, 30), P10);
        in.utilities.add(elec11(5_210, 5_440));
        in.utilities.add(water11(402, 414));
        PeriodResult r = in.calc();

        assertThat(ofType(r, "RENT")).containsExactly(rent("Tiền thuê 01/12/2026–10/12/2026 (10/31 ngày)",
                6_000_000, 1_935_484, d(2026, 12, 1), d(2026, 12, 10)));
        assertThat(sum(ofType(r, "ELECTRICITY"))).isEqualTo(540_000);
        assertThat(sum(ofType(r, "WATER"))).isEqualTo(204_000);
        assertThat(ofType(r, "FIXED_FEE")).containsExactly(fee("FIXED_FEE", "Phí dịch vụ tháng 11/2026", 1, 300_000,
                300_000, d(2026, 11, 1), d(2026, 11, 30)));
        assertThat(r.totalVnd()).isEqualTo(2_979_484);
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 10));
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
    }

    @Test void moveOutGoesToSettlementWhenRentReachesItOrBeforeIssueDate() {
        // Q-23, kỳ 11 đọc 25/11, lịch mặc định phát hành 26/11.
        LocalDate reading = d(2026, 11, 25);
        PaymentSchedule postpaid = new PaymentSchedule(FIXED_DAY, 5, POSTPAID, 26);
        // P.201: T = 30/11 ≥ X = 30/11.
        assertThat(PeriodCalculator.goesToSettlement(PaymentSchedule.DEFAULT, reading, d(2026, 11, 30),
                d(2026, 11, 30))).isTrue();
        // Ra 10/12: T = 30/11 < X, X không trước 26/11: kỳ 11 lập hóa đơn.
        assertThat(PeriodCalculator.goesToSettlement(PaymentSchedule.DEFAULT, reading, d(2026, 11, 30),
                d(2026, 12, 10))).isFalse();
        // Trả sau ra 30/11: T = 31/10 < X, X sau 26/11: kỳ 11 thu tháng 11.
        assertThat(PeriodCalculator.goesToSettlement(postpaid, reading, d(2026, 10, 31), d(2026, 11, 30))).isFalse();
        // X trước ngày phát hành (25/11 < 26/11), X đúng ngày phát hành thì không.
        assertThat(PeriodCalculator.goesToSettlement(postpaid, reading, d(2026, 10, 31), d(2026, 11, 25))).isTrue();
        assertThat(PeriodCalculator.goesToSettlement(postpaid, reading, d(2026, 10, 31), d(2026, 11, 26))).isFalse();
        // Lịch riêng phát hành ngày 7: kỳ 11 phát hành 07/12; ra 05/12 thì bỏ qua dù T = 15/11 < X.
        PaymentSchedule day7 = new PaymentSchedule(START_DAY, null, PREPAID, 7);
        assertThat(PeriodCalculator.goesToSettlement(day7, reading, d(2026, 11, 15), d(2026, 12, 5))).isTrue();
        assertThat(PeriodCalculator.goesToSettlement(day7, reading, d(2026, 11, 15), d(2026, 12, 7))).isFalse();
        // Chưa tính tiền thuê nào (T null): chỉ so với ngày phát hành. Chưa báo trả: không bao giờ.
        assertThat(PeriodCalculator.goesToSettlement(PaymentSchedule.DEFAULT, reading, null, d(2026, 12, 1)))
                .isFalse();
        assertThat(PeriodCalculator.goesToSettlement(PaymentSchedule.DEFAULT, reading, d(2026, 11, 30), null))
                .isFalse();
    }

    @Test void fixedFeeQuantityAndEndedFee() {
        // Q-15: gửi xe 2 × 100.000 = 200.000; khoản đã ngừng (rateAt null) và khoản số lượng 0 không có dòng.
        // Phí đầu người 2 người × 50.000 = 100.000.
        In in = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2026, 12, 31), P10);
        in.heads = 2;
        in.monthlyFees = List.of(
                new FeeCharge("Gửi xe", FeeKind.FIXED, 2, d -> 100_000L),
                new FeeCharge("Phí dịch vụ", FeeKind.FIXED, 1, d -> null),
                new FeeCharge("Gửi ô tô", FeeKind.FIXED, 0, d -> 1_000_000L),
                new FeeCharge("Rác", FeeKind.PER_HEAD, 1, d -> 50_000L));
        PeriodResult r = in.calc();

        assertThat(r.lines()).containsExactly(
                fee("FIXED_FEE", "Gửi xe tháng 11/2026", 2, 100_000, 200_000, d(2026, 11, 1), d(2026, 11, 30)),
                fee("PER_HEAD_FEE", "Rác tháng 11/2026", 2, 50_000, 100_000, d(2026, 11, 1), d(2026, 11, 30)));
        assertThat(r.totalVnd()).isEqualTo(300_000);
    }

    @Test void feeRateEffectiveMidPeriodAppliesWholePeriod() {
        // Q-17: giá mới 350.000 từ 15/11 → kỳ 11 (đọc 25/11) dùng trọn giá mới.
        Function<LocalDate, Long> from15Nov = d -> d.isBefore(d(2026, 11, 15)) ? 300_000L : 350_000L;
        In in = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2026, 12, 31), P10);
        in.monthlyFees = List.of(new FeeCharge("Phí dịch vụ", FeeKind.FIXED, 1, from15Nov));
        assertThat(in.calc().lines()).containsExactly(fee("FIXED_FEE", "Phí dịch vụ tháng 11/2026", 1, 350_000,
                350_000, d(2026, 11, 1), d(2026, 11, 30)));

        // Tháng thu bù dùng giá tại ngày cuối tháng đó; tháng hiện tại dùng giá tại ngày đọc.
        Function<LocalDate, Long> from15Dec = d -> d.isBefore(d(2026, 12, 15)) ? 300_000L : 350_000L;
        In late = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2027, 1, 31), P10);
        late.period = P12;
        late.monthlyFees = List.of(new FeeCharge("Phí dịch vụ", FeeKind.FIXED, 1, from15Dec));
        assertThat(late.calc().lines()).extracting(ReceivableLine.Value::unitPriceVnd)
                .containsExactly(300_000L, 350_000L);
    }

    @Test void emptyWhenNothingToCharge() {
        // Tiền thuê đã tính đến 31/12 (tháng 1 thuộc kỳ 12), phí đã tính tháng 11, không đồng hồ, không phát sinh.
        In in = new In(d(2026, 9, 1), d(2027, 2, 28), 45_000_000, d(2026, 12, 31), P11);
        PeriodResult r = in.calc();

        assertThat(r.isEmpty()).isTrue();
        assertThat(r.totalVnd()).isZero();
        assertThat(r.rentCalculatedThrough()).isEqualTo(d(2026, 12, 31));
        assertThat(r.feesChargedThrough()).isEqualTo(P11);
    }

    @Test void feePointerNeverMovesBackwards() {
        // Phí đã tính đến hết tháng 12 mà tính kỳ 11: không dòng phí nào, con trỏ giữ 12 (lấy tháng sau hơn).
        In in = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2026, 12, 31), P12);
        PeriodResult r = in.calc();

        assertThat(ofType(r, "FIXED_FEE")).isEmpty();
        assertThat(r.feesChargedThrough()).isEqualTo(P12);
    }

    @Test void zeroUsageMakesNoUtilityLine() {
        In in = new In(d(2026, 5, 1), d(2027, 4, 30), 6_000_000, d(2026, 12, 31), P11);
        in.utilities.add(elec11(4_000, 4_000));
        in.utilities.add(water11(300, 300));
        assertThat(in.calc().isEmpty()).isTrue();
    }

    @Test void rentLinesNeverOverlapAcrossConsecutivePeriods() {
        List<PaymentSchedule> schedules = new ArrayList<>();
        int[] startDays = {1, 15, 16, 28, 31};
        int checkedRuns = 0;
        for (int startDay : startDays) {
            LocalDate start = d(2026, 1, startDay);
            int suggested = PaymentSchedule.suggestedIssueDay(start);
            schedules.clear();
            schedules.add(new PaymentSchedule(FIXED_DAY, 5, PREPAID, 26));
            schedules.add(new PaymentSchedule(FIXED_DAY, 5, POSTPAID, 26));
            schedules.add(new PaymentSchedule(START_DAY, null, PREPAID, suggested));
            schedules.add(new PaymentSchedule(START_DAY, null, POSTPAID, suggested));
            for (PaymentSchedule schedule : schedules) {
                for (boolean skipOne : new boolean[] {false, true}) {
                    for (LocalDate end : new LocalDate[] {null, start.plusMonths(12).minusDays(1)}) {
                        runConsecutivePeriods(schedule, start, end, skipOne);
                        checkedRuns++;
                    }
                }
            }
        }
        assertThat(checkedRuns).isEqualTo(5 * 4 * 2 * 2);
    }

    /**
     * 18 kỳ liên tiếp từ kỳ chứa ngày bắt đầu, con trỏ của kỳ trước làm đầu vào kỳ sau; bỏ một kỳ (kỳ thứ 5) nếu
     * {@code skipOne}. Các dòng tiền thuê phải nối liền từ ngày bắt đầu, không chồng, không hở, không vượt ngày kết
     * thúc; hợp đồng có ngày kết thúc thì phải phủ đến đúng ngày kết thúc; giá trọn tháng thu đúng một lần mỗi tháng.
     */
    private static void runConsecutivePeriods(PaymentSchedule schedule, LocalDate start, LocalDate end,
            boolean skipOne) {
        String label = schedule + " bắt đầu " + start + " kết thúc " + end + " bỏ kỳ " + skipOne;
        LocalDate t = null;
        YearMonth fees = null;
        List<ReceivableLine.Value> rentLines = new ArrayList<>();
        YearMonth period = YearMonth.from(start).minusMonths(1);
        for (int i = 0; i < 18; i++, period = period.plusMonths(1)) {
            if (skipOne && i == 4) {
                continue;
            }
            In in = new In(start, end, 6_000_000, t, fees);
            in.period = period;
            in.schedule = schedule;
            PeriodResult r = in.calc();
            List<ReceivableLine.Value> rent = ofType(r, "RENT");
            rentLines.addAll(rent);
            if (!rent.isEmpty()) {
                assertThat(r.rentCalculatedThrough()).as(label).isEqualTo(rent.getLast().periodTo());
            } else {
                assertThat(r.rentCalculatedThrough()).as(label).isEqualTo(t);
            }
            t = r.rentCalculatedThrough();
            fees = r.feesChargedThrough();
        }
        assertThat(rentLines).as(label).isNotEmpty();
        assertThat(rentLines.getFirst().periodFrom()).as(label).isEqualTo(start);
        for (int i = 1; i < rentLines.size(); i++) {
            assertThat(rentLines.get(i).periodFrom()).as(label + " dòng " + i)
                    .isEqualTo(rentLines.get(i - 1).periodTo().plusDays(1));
        }
        for (ReceivableLine.Value line : rentLines) {
            assertThat(line.periodTo()).as(label).isAfterOrEqualTo(line.periodFrom());
            if (end != null) {
                assertThat(line.periodTo()).as(label).isBeforeOrEqualTo(end);
            }
        }
        if (end != null) {
            LocalDate last = rentLines.getLast().periodTo();
            if (!last.equals(end)) {
                // Phần cuối chưa thu chỉ được phép khi kỳ được gán của nó có ngày đọc sau ngày kết thúc: Q-25 bỏ qua
                // hợp đồng ở kỳ đó, phần này để quyết toán (ví dụ trả sau, ngày cố định, kết thúc 14/01: tháng 1 thuộc
                // kỳ 01 đọc 25/01).
                RentCalendar calendar = new RentCalendar(schedule, start);
                RentMonth rest = calendar.monthContaining(last.plusDays(1));
                YearMonth assigned = RentCalendar.periodMonthFor(
                        calendar.issueDateFor(calendar.dueDateFor(rest)), READING_DAY);
                assertThat(assigned.atDay(READING_DAY)).as(label + " phần cuối chưa thu").isAfter(end);
            }
        } else {
            // 18 kỳ thì tiền thuê đã tính qua ít nhất 15 tháng kể từ ngày bắt đầu.
            assertThat(rentLines.getLast().periodTo()).as(label).isAfter(start.plusMonths(15));
        }
    }
}
