package vn.bmy.leasing.service;

import java.util.ArrayList;
import java.util.List;
import vn.bmy.leasing.entity.FeeTier;

/**
 * Tính tiền một khoản phí theo đơn giá (bản thiết kế 7.3; Q-11, Q-15, Q-16). Java thuần, không trạng thái.
 * Khoản theo đồng hồ là số nguyên × đơn giá nên không làm tròn; khoản cố định và đầu người nhân hết rồi
 * chia ngày một lần ({@link Proration}).
 */
public final class TariffCalculator {

    private TariffCalculator() {
    }

    /**
     * Bậc thang: mỗi bậc có lượng dùng lớn hơn 0 thành một dòng "{label} bậc n (từ–đến)", bậc cuối mở ghi
     * "(trên từ)". Ngưỡng bậc không chia theo ngày (8.2). {@code usage >= 0}; {@code tiers} đúng dạng
     * {@code FeeService.validateRate} đòi (tăng dần, chỉ bậc cuối không giới hạn, giá lớn hơn 0).
     */
    public static List<TariffLine> tiered(String label, long usage, List<FeeTier> tiers) {
        requireNotNegative("Lượng dùng", usage);
        requireWellFormed(tiers);
        List<TariffLine> lines = new ArrayList<>();
        long floor = 0;   // mức đã tính hết của các bậc trước
        for (int i = 0; i < tiers.size() && usage > floor; i++) {
            FeeTier tier = tiers.get(i);
            long ceiling = tier.upTo() == null ? Long.MAX_VALUE : tier.upTo();
            long used = Math.min(usage, ceiling) - floor;
            lines.add(new TariffLine(label + " bậc " + (i + 1) + " " + range(i, floor, tier.upTo()), used,
                    tier.priceVnd(), Math.multiplyExact(used, tier.priceVnd())));
            floor = ceiling;
        }
        return lines;
    }

    /** Một giá: {@code usage × đơn giá}, luôn một dòng (kể cả khi {@code usage == 0}). */
    public static TariffLine flat(String label, long usage, long unitPriceVnd) {
        requireNotNegative("Lượng dùng", usage);
        requireNotNegative("Đơn giá", unitPriceVnd);
        return new TariffLine(label, usage, unitPriceVnd, Math.multiplyExact(usage, unitPriceVnd));
    }

    /** Phí cố định: đơn giá × số lượng × days ÷ daysInMonth, làm tròn một lần (Q-11). Số lượng 0 thì không có dòng. */
    public static TariffLine fixed(String label, long unitPriceVnd, int quantity, int days, int daysInMonth) {
        return monthly(label, unitPriceVnd, quantity, days, daysInMonth);
    }

    /** Phí theo đầu người: như {@link #fixed} với số người. 0 người thì không có dòng. */
    public static TariffLine perHead(String label, long unitPriceVnd, int heads, int days, int daysInMonth) {
        return monthly(label, unitPriceVnd, heads, days, daysInMonth);
    }

    private static TariffLine monthly(String label, long unitPriceVnd, int quantity, int days, int daysInMonth) {
        requireNotNegative("Đơn giá", unitPriceVnd);
        requireNotNegative("Số lượng", quantity);
        if (quantity == 0) {
            return null;
        }
        long amount = Proration.prorate(Math.multiplyExact(unitPriceVnd, (long) quantity), days, daysInMonth);
        String suffix = days < daysInMonth ? " (" + days + "/" + daysInMonth + " ngày)" : "";
        return new TariffLine(label + suffix, quantity, unitPriceVnd, amount);
    }

    private static String range(int index, long floor, Long upTo) {
        // Bậc 1 bắt đầu từ 0; các bậc sau bắt đầu từ mức trước + 1 (101–200), riêng bậc cuối mở ghi "trên <mức trước>".
        if (upTo == null) {
            return "(trên " + floor + ")";
        }
        return "(" + (index == 0 ? 0 : floor + 1) + "–" + upTo + ")";
    }

    private static void requireNotNegative(String what, long value) {
        if (value < 0) {
            throw new IllegalArgumentException(what + " âm: " + value);
        }
    }

    private static void requireWellFormed(List<FeeTier> tiers) {
        if (tiers == null || tiers.isEmpty()) {
            throw new IllegalArgumentException("Bảng bậc thang trống");
        }
        long previous = 0;
        for (int i = 0; i < tiers.size(); i++) {
            FeeTier tier = tiers.get(i);
            boolean last = i == tiers.size() - 1;
            if (tier.priceVnd() <= 0) {
                throw new IllegalArgumentException("Đơn giá bậc " + (i + 1) + " phải lớn hơn 0");
            }
            if (last != (tier.upTo() == null)) {
                throw new IllegalArgumentException("Chỉ bậc cuối được để trống mức tối đa, và bậc cuối phải để trống");
            }
            if (tier.upTo() != null) {
                if (tier.upTo() <= previous) {
                    throw new IllegalArgumentException("Mức tối đa của các bậc phải dương và tăng dần");
                }
                previous = tier.upTo();
            }
        }
    }
}
