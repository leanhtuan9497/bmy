package vn.bmy.leasing.dto;

import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.MeterType;

/**
 * Một khoản phí của cơ sở như áp cho một hợp đồng: cấu hình của cơ sở đã trộn ghi đè của hợp đồng.
 *
 * @param quantity      số lượng (chỉ kiểu {@code FIXED}, null với kiểu khác): của ghi đè nếu có, không thì mặc định
 *                      của khoản phí
 * @param rate          đơn giá áp dụng tại ngày xem (ngày bắt đầu hợp đồng hoặc hôm nay, ngày nào sau hơn): đơn giá
 *                      ghi đè nếu đã có hiệu lực, không thì đơn giá của cơ sở; null nếu chưa có giá nào hiệu lực
 * @param overridden    hợp đồng ghi đè khoản này ({@code OVERRIDE})
 * @param excluded      hợp đồng bỏ khoản này ({@code EXCLUDED})
 * @param overrideRates mọi đơn giá ghi đè, cũ đến mới (rỗng nếu không ghi đè giá)
 */
public record ContractFeeResponse(UUID feeItemId, String name, FeeKind kind, MeterType meterType, Integer quantity,
        FeeRateResponse rate, boolean overridden, boolean excluded, List<FeeRateResponse> overrideRates) {
}
