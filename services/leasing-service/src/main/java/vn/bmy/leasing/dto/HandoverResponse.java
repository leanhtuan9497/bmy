package vn.bmy.leasing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverItem;
import vn.bmy.leasing.entity.HandoverKind;
import vn.bmy.leasing.entity.HandoverStatus;

/** Biên bản bàn giao kèm hạng mục và phụ lục (phụ lục không có phụ lục nên danh sách đó rỗng). */
public record HandoverResponse(UUID id, UUID contractId, HandoverKind kind, UUID parentId, HandoverStatus status,
        LocalDate performedOn, String notes, Instant lockedAt, String lockedBy, String lockNote, Long version,
        List<Item> items, List<HandoverResponse> appendices) {

    public record Item(UUID id, int position, String area, String name, int quantity, String condition, String note) {
        static Item of(HandoverItem item) {
            return new Item(item.getId(), item.getPosition(), item.getArea(), item.getName(), item.getQuantity(),
                    item.getCondition(), item.getNote());
        }
    }

    public static HandoverResponse of(Handover handover, List<Handover> appendices) {
        return new HandoverResponse(handover.getId(), handover.getContractId(), handover.getKind(),
                handover.getParentId(), handover.getStatus(), handover.getPerformedOn(), handover.getNotes(),
                handover.getLockedAt(), handover.getLockedBy(), handover.getLockNote(), handover.getVersion(),
                handover.getItems().stream().map(Item::of).toList(),
                appendices.stream().map(a -> of(a, List.of())).toList());
    }
}
