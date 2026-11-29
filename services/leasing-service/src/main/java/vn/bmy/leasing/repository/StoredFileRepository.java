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

    /** Cả PENDING lẫn ATTACHED. */
    long countByOwnerTypeAndOwnerIdAndKind(FileOwnerType ownerType, UUID ownerId, String kind);

    List<StoredFile> findByOwnerTypeAndOwnerIdAndStatusOrderByAttachedAtAscIdAsc(FileOwnerType ownerType, UUID ownerId,
            FileStatus status);

    List<StoredFile> findByStatusAndCreatedAtBefore(FileStatus status, Instant cutoff);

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
