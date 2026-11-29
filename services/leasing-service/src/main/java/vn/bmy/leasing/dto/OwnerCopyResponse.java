package vn.bmy.leasing.dto;

import java.util.UUID;

/** Bản sao chủ nhà trong dữ liệu Cho thuê. */
public record OwnerCopyResponse(UUID id, String name, String kind, boolean active) {
}
