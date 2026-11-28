package vn.bmy.property.owner;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import jakarta.persistence.LockModeType;

public interface OwnerRepository extends JpaRepository<Owner, UUID> {

    List<Owner> findTop200ByOrderByNameAsc();

    List<Owner> findTop200ByActiveOrderByNameAsc(boolean active);

    /** Nạp và buộc tăng {@code version} khi ghi, kể cả khi nội dung không đổi: mỗi lần sửa một số phiên bản mới. */
    @Lock(LockModeType.OPTIMISTIC_FORCE_INCREMENT)
    Optional<Owner> findWithVersionBumpById(UUID id);
}
