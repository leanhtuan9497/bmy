package vn.bmy.leasing.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import vn.bmy.leasing.entity.Tenant;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    /**
     * Tải và khóa dòng khách ở mức chia sẻ ({@code select ... for share}) tới hết giao dịch: nháp đọc khách để phát
     * sự kiện thì không chạy song song với lượt sửa khách (lượt sửa ghi dòng khách nên phải chờ).
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select t from Tenant t where t.id = :id")
    Optional<Tenant> findForShare(@Param("id") UUID id);

    /** {@code pattern} đã bỏ dấu, chữ thường và đã thoát ký tự đại diện của {@code like} (dấu gạch chéo ngược). */
    @Query("select t from Tenant t where t.searchText like concat('%', :pattern, '%') escape '\\'")
    Page<Tenant> search(@Param("pattern") String pattern, Pageable pageable);
}
