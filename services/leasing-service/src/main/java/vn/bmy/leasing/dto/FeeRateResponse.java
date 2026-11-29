package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.FeeTier;

public record FeeRateResponse(UUID id, LocalDate effectiveFrom, Long unitPriceVnd, List<FeeTier> tiers) {

    public static FeeRateResponse of(FeeRate rate) {
        return new FeeRateResponse(rate.getId(), rate.getEffectiveFrom(), rate.getUnitPriceVnd(), rate.getTiers());
    }
}
