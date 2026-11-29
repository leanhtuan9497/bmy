package vn.bmy.property.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

import vn.bmy.property.entity.Owner;

public interface OwnerRepository extends JpaRepository<Owner, UUID> {

    List<Owner> findTop200ByOrderByNameAsc();

    List<Owner> findTop200ByActiveOrderByNameAsc(boolean active);

    /** {@code select ... for update}: giữ dòng đến hết giao dịch (ngừng dùng chủ nhà). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Owner> findLockedById(UUID id);

    /** {@code select ... for share}: chặn việc ngừng dùng chủ nhà song song cho đến hết giao dịch. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    Optional<Owner> findSharedById(UUID id);

}
