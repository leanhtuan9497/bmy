package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static vn.bmy.leasing.service.TariffCalculator.fixed;
import static vn.bmy.leasing.service.TariffCalculator.flat;
import static vn.bmy.leasing.service.TariffCalculator.perHead;
import static vn.bmy.leasing.service.TariffCalculator.tiered;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.bmy.leasing.entity.FeeTier;

/** Bảng giá mẫu của Apartment (du-lieu-mau.md mục 3): điện 100 × 2.000, 100 × 2.500, còn lại × 3.000; nước 17.000. */
class TariffCalculatorTest {

    private static final List<FeeTier> TIERS =
            List.of(new FeeTier(100L, 2_000), new FeeTier(200L, 2_500), new FeeTier(null, 3_000));

    private static long total(List<TariffLine> lines) {
        return lines.stream().mapToLong(TariffLine::amountVnd).sum();
    }

    @Test
    void tieredMatchesSampleData() {
        assertThat(total(tiered("Điện", 112, TIERS))).isEqualTo(230_000);
        assertThat(total(tiered("Điện", 96, TIERS))).isEqualTo(192_000);
        assertThat(total(tiered("Điện", 141, TIERS))).isEqualTo(302_500);
        assertThat(total(tiered("Điện", 262, TIERS))).isEqualTo(636_000);   // P.305: 200.000 + 250.000 + 62 × 3.000
        assertThat(total(tiered("Điện", 30, TIERS))).isEqualTo(60_000);     // P.304
        assertThat(total(tiered("Điện", 230, TIERS))).isEqualTo(540_000);   // P.201 kỳ 11 (Q-16)
        assertThat(total(tiered("Điện", 35, TIERS))).isEqualTo(70_000);     // P.201 đoạn cuối
        assertThat(total(tiered("Điện", 145, TIERS))).isEqualTo(312_500);
    }

    @Test
    void tieredSplitsIntoOneLinePerUsedTier() {
        assertThat(tiered("Điện", 262, TIERS)).containsExactly(
                new TariffLine("Điện bậc 1 (0–100)", 100, 2_000, 200_000),
                new TariffLine("Điện bậc 2 (101–200)", 100, 2_500, 250_000),
                new TariffLine("Điện bậc 3 (trên 200)", 62, 3_000, 186_000));
        assertThat(tiered("Điện", 96, TIERS)).containsExactly(
                new TariffLine("Điện bậc 1 (0–100)", 96, 2_000, 192_000));
    }

    @Test
    void usageExactlyOnTierBoundary() {
        assertThat(tiered("Điện", 100, TIERS)).containsExactly(
                new TariffLine("Điện bậc 1 (0–100)", 100, 2_000, 200_000));
        assertThat(tiered("Điện", 200, TIERS)).containsExactly(
                new TariffLine("Điện bậc 1 (0–100)", 100, 2_000, 200_000),
                new TariffLine("Điện bậc 2 (101–200)", 100, 2_500, 250_000));
        assertThat(total(tiered("Điện", 200, TIERS))).isEqualTo(450_000);
        assertThat(tiered("Điện", 201, TIERS)).hasSize(3);
    }

    @Test
    void zeroUsageHasNoLines() {
        assertThat(tiered("Điện", 0, TIERS)).isEmpty();
    }

    @Test
    void singleTierWithoutLimit() {
        assertThat(tiered("Điện", 50, List.of(new FeeTier(null, 3_000)))).containsExactly(
                new TariffLine("Điện bậc 1 (trên 0)", 50, 3_000, 150_000));
    }

    @Test
    void flatWater() {
        assertThat(flat("Nước", 9, 17_000)).isEqualTo(new TariffLine("Nước", 9, 17_000, 153_000));
        assertThat(flat("Nước", 12, 17_000).amountVnd()).isEqualTo(204_000);
        assertThat(flat("Nước", 0, 17_000).amountVnd()).isZero();
    }

    @Test
    void fixedFeeProration() {
        assertThat(fixed("Phí dịch vụ", 300_000, 1, 15, 30))
                .isEqualTo(new TariffLine("Phí dịch vụ (15/30 ngày)", 1, 300_000, 150_000));
        assertThat(fixed("Phí dịch vụ", 300_000, 1, 3, 30).amountVnd()).isEqualTo(30_000);
        assertThat(fixed("Phí dịch vụ", 300_000, 1, 30, 30))
                .isEqualTo(new TariffLine("Phí dịch vụ", 1, 300_000, 300_000));
        assertThat(fixed("Phí dịch vụ", 300_000, 1, 10, 31).amountVnd()).isEqualTo(96_774);   // Q-29
    }

    @Test
    void fixedFeeQuantity() {
        assertThat(fixed("Gửi xe", 100_000, 2, 30, 30))
                .isEqualTo(new TariffLine("Gửi xe", 2, 100_000, 200_000));
        assertThat(fixed("Gửi xe", 100_000, 2, 15, 30).amountVnd()).isEqualTo(100_000);
        assertThat(fixed("Gửi xe", 100_000, 0, 30, 30)).isNull();
    }

    @Test
    void perHeadRoundsOncePerLine() {
        // 50.000 × 3 người × 10 ÷ 31 = 1.500.000 ÷ 31 = 48.387,09… → 48.387 (nhân trước, làm tròn một lần)
        TariffLine line = perHead("Nước đầu người", 50_000, 3, 10, 31);
        assertThat(line).isEqualTo(new TariffLine("Nước đầu người (10/31 ngày)", 3, 50_000, 48_387));
        assertThat(perHead("Nước đầu người", 50_000, 3, 31, 31).amountVnd()).isEqualTo(150_000);
        assertThat(perHead("Nước đầu người", 50_000, 0, 31, 31)).isNull();
    }

    @Test
    void rejectsNegativeUsageAndMalformedTiers() {
        assertThatThrownBy(() -> tiered("Điện", -1, TIERS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> flat("Nước", -1, 17_000)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> fixed("Gửi xe", 100_000, -1, 30, 30)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> perHead("Nước", 50_000, -1, 30, 30)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tiered("Điện", 10, List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tiered("Điện", 10, List.of(new FeeTier(100L, 2_000))))   // bậc cuối có giới hạn
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tiered("Điện", 10, List.of(new FeeTier(null, 2_000), new FeeTier(null, 3_000))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tiered("Điện", 10,
                List.of(new FeeTier(200L, 2_000), new FeeTier(100L, 2_500), new FeeTier(null, 3_000))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tiered("Điện", 10, List.of(new FeeTier(0L, 2_000), new FeeTier(null, 3_000))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tiered("Điện", 10, List.of(new FeeTier(100L, 0), new FeeTier(null, 3_000))))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
