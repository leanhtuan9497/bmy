package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.ToLongFunction;

import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeTier;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.PaymentSchedule;

/**
 * Dữ liệu vào của {@link PeriodCalculator}: một hợp đồng trong một kỳ. Bên gọi đọc cơ sở dữ liệu và chọn sẵn đơn
 * giá; bộ tính không đọc gì thêm.
 *
 * @param periodMonth           tháng của kỳ đang tính
 * @param readingDate           ngày đọc của kỳ đang tính
 * @param readingDay            ngày đọc trong tháng theo cài đặt của cơ sở, 1–28
 * @param schedule              lịch đóng tiền của hợp đồng
 * @param startDate             ngày bắt đầu hợp đồng
 * @param endDate               ngày kết thúc; {@code null} = không thời hạn
 * @param rentCalculatedThrough T (Q-12); {@code null} = chưa tính tiền thuê nào
 * @param feesChargedThrough    con trỏ phí tháng (Q-12); {@code null} = chưa tính phí tháng nào
 * @param rentAt                giá thuê trọn tháng có hiệu lực tại một ngày
 * @param heads                 khách đứng tên + người ở cùng tại ngày đọc (Q-14)
 * @param utilities             lượng dùng của mọi kỳ chưa lên hóa đơn, cũ trước; trong một kỳ, điện trước nước
 * @param monthlyFees           khoản {@code FIXED}, {@code PER_HEAD} đang áp dụng
 * @param oneOffs               khoản phát sinh của kỳ
 */
public record PeriodInput(
        YearMonth periodMonth, LocalDate readingDate, int readingDay,
        PaymentSchedule schedule, LocalDate startDate, LocalDate endDate,
        LocalDate rentCalculatedThrough,
        YearMonth feesChargedThrough,
        ToLongFunction<LocalDate> rentAt,
        int heads,
        List<MeterUsage> utilities,
        List<FeeCharge> monthlyFees,
        List<OneOff> oneOffs) {

    public PeriodInput {
        Objects.requireNonNull(periodMonth, "periodMonth");
        Objects.requireNonNull(readingDate, "readingDate");
        Objects.requireNonNull(schedule, "schedule");
        Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(rentAt, "rentAt");
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Ngày kết thúc trước ngày bắt đầu: " + startDate + " – " + endDate);
        }
        if (heads < 0) {
            throw new IllegalArgumentException("Số người âm: " + heads);
        }
        utilities = utilities == null ? List.of() : List.copyOf(utilities);
        monthlyFees = monthlyFees == null ? List.of() : List.copyOf(monthlyFees);
        oneOffs = oneOffs == null ? List.of() : List.copyOf(oneOffs);
    }

    /**
     * Lượng dùng của một đồng hồ trong một kỳ đã chốt chưa lên hóa đơn (Q-16), với đơn giá hiệu lực tại ngày đọc
     * của kỳ đó (Q-17). {@code unitPriceVnd} dùng với {@code METERED_FLAT}, {@code tiers} với {@code METERED_TIERED}.
     */
    public record MeterUsage(YearMonth periodMonth, UUID meterId, MeterType type, String feeName, FeeKind kind,
            long readingFrom, long readingTo, long usage, Long unitPriceVnd, List<FeeTier> tiers,
            LocalDate from, LocalDate to) {
    }

    /** rateAt: đơn giá hiệu lực tại một ngày (đã trộn ghi đè của hợp đồng); null = chưa có giá hoặc khoản đã ngừng. */
    public record FeeCharge(String feeName, FeeKind kind, int quantity, Function<LocalDate, Long> rateAt) {
    }

    /** Khoản phát sinh: {@code type} là loại dòng (Q-34: {@code ONE_OFF}, {@code DEPOSIT_TOPUP}, {@code ADJUSTMENT}). */
    public record OneOff(String type, String description, long amountVnd) {
    }
}
