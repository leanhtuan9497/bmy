package vn.bmy.leasing.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Thân thay danh sách người ở cùng của hợp đồng đang chạy; danh sách rỗng là không còn ai ở cùng. */
public record OccupantsRequest(
        @NotNull(message = "Thiếu danh sách người ở cùng") @Size(max = 20, message = "Tối đa 20 người ở cùng")
        List<@Valid @NotNull(message = "Người ở cùng không được rỗng") OccupantRequest> occupants,
        @NotNull(message = "Thiếu số phiên bản") Long version) {
}
