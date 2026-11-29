package vn.bmy.leasing.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.Tenant;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    /** {@code pattern} đã bỏ dấu, chữ thường và đã thoát ký tự đại diện của {@code like} (dấu gạch chéo ngược). */
    @Query("select t from Tenant t where t.searchText like concat('%', :pattern, '%') escape '\\'")
    Page<Tenant> search(@Param("pattern") String pattern, Pageable pageable);
}
