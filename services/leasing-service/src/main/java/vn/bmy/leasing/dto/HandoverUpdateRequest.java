package vn.bmy.leasing.dto;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Thân sửa biên bản nháp: ngày lập, ghi chú và cả danh sách hạng mục (thay toàn bộ, tối đa 200). */
public record HandoverUpdateRequest(
        @NotNull(message = "Thiếu ngày lập biên bản") LocalDate performedOn,
        @Size(max = 2000, message = "Ghi chú tối đa 2000 ký tự") String notes,
        @NotNull(message = "Thiếu danh sách hạng mục") @Size(max = 200, message = "Tối đa 200 hạng mục")
        List<@Valid @NotNull(message = "Hạng mục không được rỗng") HandoverItemRequest> items,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
