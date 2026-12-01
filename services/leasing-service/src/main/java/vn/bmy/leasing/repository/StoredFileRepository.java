package vn.bmy.leasing.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.FileStatus;
import vn.bmy.leasing.entity.StoredFile;

public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    /** Số tệp ATTACHED, cộng số tệp PENDING tạo sau {@code pendingSince} (đường tải lên còn hạn), cùng loại. */
    @Query("select count(f) from StoredFile f where f.ownerType = :ownerType and f.ownerId = :ownerId "
            + "and f.kind = :kind and (f.status = vn.bmy.leasing.entity.FileStatus.ATTACHED "
            + "or (f.status = vn.bmy.leasing.entity.FileStatus.PENDING and f.createdAt > :pendingSince))")
    long countAttachedOrRecentPending(@Param("ownerType") FileOwnerType ownerType, @Param("ownerId") UUID ownerId,
            @Param("kind") String kind, @Param("pendingSince") Instant pendingSince);

    List<StoredFile> findByOwnerTypeAndOwnerIdAndStatusOrderByAttachedAtAscIdAsc(FileOwnerType ownerType, UUID ownerId,
            FileStatus status);

    /** Tệp ATTACHED loại {@code kind} của các chủ thể, theo lúc gắn rồi mã (ảnh theo khu vực của biên bản). */
    List<StoredFile> findByOwnerTypeAndOwnerIdInAndKindAndStatusOrderByAttachedAtAscIdAsc(FileOwnerType ownerType,
            Collection<UUID> ownerIds, String kind, FileStatus status);

    List<StoredFile> findByStatusAndCreatedAtBefore(FileStatus status, Instant cutoff);

    /**
     * Mã mọi tệp (mọi trạng thái) của các chủ thể, đọc giá trị (không nạp thực thể, để lần nạp đầu của tệp là lần nạp
     * dưới khóa): hủy hợp đồng nhập xóa tệp của biên bản nháp.
     */
    @Query("select f.id from StoredFile f where f.ownerType = :ownerType and f.ownerId in :ownerIds")
    List<UUID> findIdsByOwners(@Param("ownerType") FileOwnerType ownerType,
            @Param("ownerIds") Collection<UUID> ownerIds);

    /** Chủ thể và loại của tệp, đọc giá trị (không nạp thực thể, để lần nạp đầu của tệp là lần nạp dưới khóa). */
    interface OwnerRef {
        FileOwnerType getOwnerType();
        UUID getOwnerId();
        String getKind();
    }

    @Query("select f.ownerType as ownerType, f.ownerId as ownerId, f.kind as kind from StoredFile f where f.id = :id")
    Optional<OwnerRef> findOwnerRef(@Param("id") UUID id);

    /** Mã các tệp ATTACHED loại {@code kind} của chủ thể, đọc giá trị (mẫu hợp đồng cũ của cơ sở, để khóa rồi xóa). */
    @Query("select f.id from StoredFile f where f.ownerType = :ownerType and f.ownerId = :ownerId and f.kind = :kind "
            + "and f.status = vn.bmy.leasing.entity.FileStatus.ATTACHED order by f.id")
    List<UUID> findAttachedIds(@Param("ownerType") FileOwnerType ownerType, @Param("ownerId") UUID ownerId,
            @Param("kind") String kind);

    /** Tệp ATTACHED loại {@code kind} của chủ thể (không khóa). */
    Optional<StoredFile> findFirstByOwnerTypeAndOwnerIdAndKindAndStatus(FileOwnerType ownerType, UUID ownerId,
            String kind, FileStatus status);

    /** Tải và khóa dòng tệp ({@code select ... for update}) tới hết giao dịch. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from StoredFile f where f.id = :id")
    Optional<StoredFile> findForUpdate(@Param("id") UUID id);

    /**
     * Như {@link #findForUpdate}, nhưng chỉ khi dòng còn {@code PENDING} và tạo trước {@code cutoff}: lượt dọn đọc lại
     * dưới khóa, nên tệp vừa được gắn hay vừa bị xóa thì không có kết quả.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from StoredFile f where f.id = :id "
            + "and f.status = vn.bmy.leasing.entity.FileStatus.PENDING and f.createdAt < :cutoff")
    Optional<StoredFile> findStalePendingForUpdate(@Param("id") UUID id, @Param("cutoff") Instant cutoff);

    /** Mỗi dòng: {@code [ownerId, số tệp ATTACHED]}; chủ thể không có tệp thì không có dòng. */
    @Query("select f.ownerId, count(f) from StoredFile f where f.ownerType = :ownerType "
            + "and f.status = vn.bmy.leasing.entity.FileStatus.ATTACHED and f.ownerId in :ownerIds group by f.ownerId")
    List<Object[]> countAttachedByOwner(@Param("ownerType") FileOwnerType ownerType,
            @Param("ownerIds") Collection<UUID> ownerIds);
}
