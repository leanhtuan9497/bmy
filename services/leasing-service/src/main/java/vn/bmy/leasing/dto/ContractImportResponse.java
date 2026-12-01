package vn.bmy.leasing.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/**
 * Kết quả nhập hợp đồng đang chạy: mọi trường của hợp đồng đầy đủ ({@link ContractResponse}, trải phẳng, kể cả
 * {@code openingBalance}) cộng {@code feesChargedThrough} (dạng {@code yyyy-MM}): con trỏ phí đã gieo.
 */
public record ContractImportResponse(@JsonUnwrapped ContractResponse contract, String feesChargedThrough) {
}
