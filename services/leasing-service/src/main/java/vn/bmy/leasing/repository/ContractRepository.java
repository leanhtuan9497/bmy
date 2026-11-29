package vn.bmy.leasing.repository;

import java.util.Collection;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;

public interface ContractRepository extends JpaRepository<Contract, UUID> {

    /**
     * Hợp đồng có trạng thái trong {@code statuses}, của cơ sở {@code propertyId} (bỏ qua khi {@code anyProperty}),
     * có khách đứng tên khớp {@code pattern} ({@code search_text} của khách: đã bỏ dấu, chữ thường, đã thoát ký tự
     * đại diện bằng dấu gạch chéo ngược; rỗng khớp mọi khách).
     */
    @Query("""
            select c from Contract c
            where c.status in :statuses
              and (:anyProperty = true or c.propertyId = :propertyId)
              and c.tenantId in (select t.id from Tenant t
                                 where t.searchText like concat('%', :pattern, '%') escape '\\')""")
    Page<Contract> search(@Param("statuses") Collection<ContractStatus> statuses,
            @Param("anyProperty") boolean anyProperty, @Param("propertyId") UUID propertyId,
            @Param("pattern") String pattern, Pageable pageable);
}
