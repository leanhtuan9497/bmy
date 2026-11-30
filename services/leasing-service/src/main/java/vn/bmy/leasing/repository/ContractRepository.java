package vn.bmy.leasing.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;

public interface ContractRepository extends JpaRepository<Contract, UUID> {

    /** Tải và khóa dòng hợp đồng ({@code select ... for update}) tới hết giao dịch. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Contract c where c.id = :id")
    Optional<Contract> findForUpdate(@Param("id") UUID id);

    /** Hợp đồng của khách đứng tên {@code tenantId} có trạng thái ngoài {@code statuses}, theo mã (thứ tự khóa cố định). */
    List<Contract> findByTenantIdAndStatusNotInOrderById(UUID tenantId, Collection<ContractStatus> statuses);

    /** Khách đứng tên có hợp đồng trong một trong các trạng thái {@code statuses}. */
    boolean existsByTenantIdAndStatusIn(UUID tenantId, Collection<ContractStatus> statuses);

    /** Hợp đồng của cơ sở ở trạng thái {@code status}, bắt đầu không sau {@code date} (phòng phải đọc của kỳ, Q-22). */
    List<Contract> findByPropertyIdAndStatusAndStartDateLessThanEqual(UUID propertyId, ContractStatus status,
            LocalDate date);

    /** Hợp đồng của cơ sở ở trạng thái {@code status}, theo mã (chốt kỳ tính lần lượt theo thứ tự này). */
    List<Contract> findByPropertyIdAndStatusOrderById(UUID propertyId, ContractStatus status);

    /** Có hợp đồng khác {@code exceptId} của phòng ở trạng thái {@code status}, ngày kết thúc trước {@code date}. */
    boolean existsByUnitIdAndStatusAndEndDateBeforeAndIdNot(UUID unitId, ContractStatus status, LocalDate date,
            UUID exceptId);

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
