package vn.bmy.leasing.dto;

import com.fasterxml.jackson.annotation.JsonUnwrapped;

/** Kết quả kích hoạt: mọi trường của hợp đồng đầy đủ ({@link ContractResponse}, trải phẳng) cộng {@code firstReceivable}. */
public record ContractActivationResponse(@JsonUnwrapped ContractResponse contract,
                                         FirstReceivableResponse firstReceivable) {
}
