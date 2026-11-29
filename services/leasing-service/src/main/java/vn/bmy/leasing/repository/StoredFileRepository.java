package vn.bmy.leasing.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.FileStatus;
import vn.bmy.leasing.entity.StoredFile;

public interface StoredFileRepository extends JpaRepository<StoredFile, UUID> {

    /** Cả PENDING lẫn ATTACHED. */
    long countByOwnerTypeAndOwnerIdAndKind(FileOwnerType ownerType, UUID ownerId, String kind);

    List<StoredFile> findByOwnerTypeAndOwnerIdAndStatusOrderByAttachedAtAscIdAsc(FileOwnerType ownerType, UUID ownerId,
            FileStatus status);

    List<StoredFile> findByStatusAndCreatedAtBefore(FileStatus status, Instant cutoff);

    /** Mỗi dòng: {@code [ownerId, số tệp ATTACHED]}; chủ thể không có tệp thì không có dòng. */
    @Query("select f.ownerId, count(f) from StoredFile f where f.ownerType = :ownerType "
            + "and f.status = vn.bmy.leasing.entity.FileStatus.ATTACHED and f.ownerId in :ownerIds group by f.ownerId")
    List<Object[]> countAttachedByOwner(@Param("ownerType") FileOwnerType ownerType,
            @Param("ownerIds") Collection<UUID> ownerIds);
}
