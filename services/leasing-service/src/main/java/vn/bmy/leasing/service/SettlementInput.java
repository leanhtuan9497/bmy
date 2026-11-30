package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.ToLongFunction;

import vn.bmy.leasing.entity.PaymentSchedule;

/**
 * Dữ liệu vào của {@link SettlementCalculator}: quyết toán trả phòng của một hợp đồng (Q-16, Q-24, Q-29). Bên gọi
 * đọc cơ sở dữ liệu và chọn sẵn đơn giá; bộ tính không đọc gì thêm.
 *
 * @param settlementDate        ngày chốt, làm ngày phát hành và hạn đóng của hóa đơn cuối (bên gọi dùng)
 * @param schedule              lịch đóng tiền của hợp đồng (chỉ ranh giới tháng tiền thuê có ý nghĩa ở đây)
 * @param startDate             ngày bắt đầu hợp đồng
 * @param endDate               ngày kết thúc; {@code null} = không thời hạn. Không giới hạn tiền thuê: ngày ra sau
 *                              ngày kết thúc vẫn tính đến ngày ra (Q-26)
 * @param moveOutDate           ngày ra X
 * @param rentCalculatedThrough T (Q-12); {@code null} = chưa tính tiền thuê nào
 * @param feesChargedThrough    con trỏ phí tháng (Q-12); {@code null} = chưa tính phí tháng nào
 * @param rentAt                giá thuê trọn tháng có hiệu lực tại một ngày
 * @param heads                 khách đứng tên + người ở cùng (Q-14)
 * @param utilities             lượng dùng của mọi kỳ đã chốt chưa lên hóa đơn (cũ trước), rồi đoạn cuối từ lần đọc
 *                              gần nhất đến chỉ số trả phòng ({@code periodMonth} null); mỗi lần đọc đúng một lần
 * @param monthlyFees           khoản {@code FIXED}, {@code PER_HEAD} đang áp dụng
 * @param oneOffs               khoản phát sinh chưa lên hóa đơn
 * @param manualLines           dòng nhập tay theo thứ tự nhập
 */
public record SettlementInput(
        LocalDate settlementDate,
        PaymentSchedule schedule, LocalDate startDate, LocalDate endDate, LocalDate moveOutDate,
        LocalDate rentCalculatedThrough, YearMonth feesChargedThrough,
        ToLongFunction<LocalDate> rentAt, int heads,
        List<PeriodInput.MeterUsage> utilities,
        List<PeriodInput.FeeCharge> monthlyFees,
        List<PeriodInput.OneOff> oneOffs,
        List<ManualLine> manualLines) {

    public SettlementInput {
        Objects.requireNonNull(settlementDate, "settlementDate");
        Objects.requireNonNull(schedule, "schedule");
        Objects.requireNonNull(startDate, "startDate");
        Objects.requireNonNull(moveOutDate, "moveOutDate");
        Objects.requireNonNull(rentAt, "rentAt");
        if (endDate != null && endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Ngày kết thúc trước ngày bắt đầu: " + startDate + " – " + endDate);
        }
        if (moveOutDate.isBefore(startDate)) {
            throw new IllegalArgumentException("Ngày ra trước ngày bắt đầu: " + startDate + " – " + moveOutDate);
        }
        if (heads < 0) {
            throw new IllegalArgumentException("Số người âm: " + heads);
        }
        utilities = utilities == null ? List.of() : List.copyOf(utilities);
        monthlyFees = monthlyFees == null ? List.of() : List.copyOf(monthlyFees);
        oneOffs = oneOffs == null ? List.of() : List.copyOf(oneOffs);
        manualLines = manualLines == null ? List.of() : List.copyOf(manualLines);
    }

    /**
     * Dòng nhập tay của quyết toán. Dấu theo loại: {@code DAMAGE}, {@code PENALTY} dương; {@code REFUND} âm;
     * {@code ADJUSTMENT} khác 0. Loại khác hoặc sai dấu: {@link IllegalArgumentException}.
     */
    public record ManualLine(String type, String description, long amountVnd) {

        public static final String DAMAGE = "DAMAGE";
        public static final String REFUND = "REFUND";
        public static final String PENALTY = "PENALTY";
        public static final String ADJUSTMENT = "ADJUSTMENT";
        public static final Set<String> TYPES = Set.of(DAMAGE, REFUND, PENALTY, ADJUSTMENT);

        public ManualLine {
            if (type == null || !TYPES.contains(type)) {
                throw new IllegalArgumentException("Loại dòng nhập tay không hợp lệ: " + type);
            }
            if (description == null || description.isBlank()) {
                throw new IllegalArgumentException("Thiếu mô tả dòng nhập tay");
            }
            boolean signOk = switch (type) {
                case DAMAGE, PENALTY -> amountVnd > 0;
                case REFUND -> amountVnd < 0;
                default -> amountVnd != 0;
            };
            if (!signOk) {
                throw new IllegalArgumentException("Số tiền sai dấu với loại " + type + ": " + amountVnd);
            }
        }
    }
}
