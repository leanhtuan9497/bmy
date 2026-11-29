package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.MeterType;

/**
 * Khoản phí kèm mọi đơn giá ({@code rates}, cũ đến mới) và đơn giá đang hiệu lực hôm nay ({@code currentRate},
 * null nếu chưa có giá nào hiệu lực).
 */
public record FeeResponse(UUID id, UUID propertyId, String name, FeeKind kind, MeterType meterType,
        int defaultQuantity, LocalDate endedOn, Long version, FeeRateResponse currentRate,
        List<FeeRateResponse> rates) {

    /** @param rates đơn giá của khoản phí, sắp theo ngày hiệu lực tăng dần */
    public static FeeResponse of(FeeItem item, List<FeeRate> rates, LocalDate today) {
        FeeRate current = rates.stream().filter(r -> !r.getEffectiveFrom().isAfter(today))
                .reduce((first, second) -> second).orElse(null);
        return new FeeResponse(item.getId(), item.getPropertyId(), item.getName(), item.getKind(),
                item.getMeterType(), item.getDefaultQuantity(), item.getEndedOn(), item.getVersion(),
                current == null ? null : FeeRateResponse.of(current), rates.stream().map(FeeRateResponse::of).toList());
    }
}
