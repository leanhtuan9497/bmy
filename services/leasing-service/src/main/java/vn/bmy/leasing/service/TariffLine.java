package vn.bmy.leasing.service;

/**
 * Một dòng tiền do {@link TariffCalculator} tính.
 *
 * @param description  mô tả hiển thị trên hóa đơn
 * @param quantity     lượng dùng (kWh, m³), số lượng hoặc số người
 * @param unitPriceVnd đơn giá một đơn vị (với khoản cố định: giá trọn tháng của một đơn vị)
 * @param amountVnd    thành tiền đã làm tròn
 */
public record TariffLine(String description, long quantity, long unitPriceVnd, long amountVnd) {
}
