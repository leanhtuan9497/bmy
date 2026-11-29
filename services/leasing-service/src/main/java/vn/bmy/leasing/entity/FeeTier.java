package vn.bmy.leasing.entity;

/**
 * Một bậc của bảng giá bậc thang.
 *
 * @param upTo     mức dùng tối đa của bậc (kWh, m³); {@code null} cho bậc cuối, không giới hạn
 * @param priceVnd đơn giá mỗi đơn vị trong bậc, lớn hơn 0
 */
public record FeeTier(Long upTo, long priceVnd) {
}
