package vn.bmy.leasing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverItem;
import vn.bmy.leasing.entity.HandoverKind;
import vn.bmy.leasing.entity.HandoverStatus;
import vn.bmy.leasing.entity.StoredFile;

/**
 * Biên bản bàn giao kèm hạng mục, ảnh theo khu vực, chữ ký, chỉ số đồng hồ và phụ lục (phụ lục không có phụ lục nên
 * danh sách đó rỗng, và không có chỉ số: chỉ số thuộc biên bản chính). Ảnh gom theo khu vực, theo thứ tự tải lên.
 * {@code supplementary}: biên bản nhận phòng bổ sung của hợp đồng nhập (Q-33), không có chỉ số.
 */
public record HandoverResponse(UUID id, UUID contractId, HandoverKind kind, boolean supplementary, UUID parentId,
        HandoverStatus status,
        LocalDate performedOn, String notes, Instant lockedAt, String lockedBy, String lockNote, Long version,
        UUID signatureFileId, List<Item> items, List<AreaPhotos> photos, List<HandoverReadingResponse> readings,
        List<HandoverResponse> appendices) {

    public record Item(UUID id, int position, String area, String name, int quantity, String condition, String note) {
        static Item of(HandoverItem item) {
            return new Item(item.getId(), item.getPosition(), item.getArea(), item.getName(), item.getQuantity(),
                    item.getCondition(), item.getNote());
        }
    }

    /** Các ảnh của một khu vực. */
    public record AreaPhotos(String area, List<Photo> photos) {
    }

    /** {@code attachedAt} là lúc báo tải xong do máy chủ ghi, dùng làm thời điểm chụp (Q-48). */
    public record Photo(UUID fileId, Instant attachedAt, long sizeBytes, String contentType) {
    }

    /** Biên bản mới lập: chưa có ảnh, chữ ký, chỉ số, phụ lục. */
    public static HandoverResponse of(Handover handover, List<Handover> appendices) {
        return of(handover, appendices, Map.of(), List.of());
    }

    /**
     * {@code photosByHandover}: các tệp ảnh đã tải xong theo mã biên bản (mỗi danh sách theo thứ tự tải lên).
     * {@code readings}: chỉ số của chính biên bản này (phụ lục không có).
     */
    public static HandoverResponse of(Handover handover, List<Handover> appendices,
            Map<UUID, List<StoredFile>> photosByHandover, List<HandoverReadingResponse> readings) {
        return new HandoverResponse(handover.getId(), handover.getContractId(), handover.getKind(),
                handover.isSupplementary(),
                handover.getParentId(), handover.getStatus(), handover.getPerformedOn(), handover.getNotes(),
                handover.getLockedAt(), handover.getLockedBy(), handover.getLockNote(), handover.getVersion(),
                handover.getSignatureFileId(), handover.getItems().stream().map(Item::of).toList(),
                group(photosByHandover.getOrDefault(handover.getId(), List.of())), readings,
                appendices.stream().map(a -> of(a, List.of(), photosByHandover, List.of())).toList());
    }

    private static List<AreaPhotos> group(List<StoredFile> files) {
        Map<String, List<Photo>> byArea = new LinkedHashMap<>();
        for (StoredFile file : files) {
            byArea.computeIfAbsent(file.getLabel(), area -> new ArrayList<>()).add(new Photo(file.getId(),
                    file.getAttachedAt(), file.getSizeBytes(), file.getContentType()));
        }
        return byArea.entrySet().stream().map(e -> new AreaPhotos(e.getKey(), e.getValue())).toList();
    }
}
