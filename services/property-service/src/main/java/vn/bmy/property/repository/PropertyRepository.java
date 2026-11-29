package vn.bmy.property.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import vn.bmy.property.entity.Property;

public interface PropertyRepository extends JpaRepository<Property, UUID> {

    List<Property> findTop200ByOrderByNameAsc();

    List<Property> findTop200ByOwnerIdOrderByNameAsc(UUID ownerId);

    List<Property> findTop200ByActiveOrderByNameAsc(boolean active);

    List<Property> findTop200ByOwnerIdAndActiveOrderByNameAsc(UUID ownerId, boolean active);

    boolean existsByOwnerIdAndActiveTrue(UUID ownerId);

    /** {@code select ... for update}: giữ dòng đến hết giao dịch (ngừng dùng cơ sở). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Property> findLockedById(UUID id);

    /** {@code select ... for share}: chặn việc ngừng dùng cơ sở song song cho đến hết giao dịch (tạo phòng). */
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Property> findSharedById(UUID id);
}
