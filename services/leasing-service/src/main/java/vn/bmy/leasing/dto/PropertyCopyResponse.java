package vn.bmy.leasing.dto;

import java.util.UUID;

/** Bản sao cơ sở; {@code ownerName} là null khi chưa nhận được bản sao chủ nhà. */
public record PropertyCopyResponse(UUID id, UUID ownerId, String ownerName, String name, String kind, String address,
                                   boolean active) {
}
