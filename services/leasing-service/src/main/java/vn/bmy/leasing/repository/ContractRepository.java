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

    /**
     * Trạng thái hợp đồng đọc thẳng từ database (truy vấn giá trị, không lấy bản đã nạp trong phiên): kiểm lại sau khi
     * chờ một khóa (thêm khoản phát sinh chờ dòng kỳ mà hủy hợp đồng nhập đang giữ; phán quyết R10 của 2e).
     */
    @Query("select c.status from Contract c where c.id = :id")
    Optional<ContractStatus> findStatus(@Param("id") UUID id);

    /** Hợp đồng của khách đứng tên {@code tenantId} có trạng thái ngoài {@code statuses}, theo mã (thứ tự khóa cố định). */
    List<Contract> findByTenantIdAndStatusNotInOrderById(UUID tenantId, Collection<ContractStatus> statuses);

    /** Khách đứng tên có hợp đồng trong một trong các trạng thái {@code statuses}. */
    boolean existsByTenantIdAndStatusIn(UUID tenantId, Collection<ContractStatus> statuses);

    /**
     * Hợp đồng của cơ sở đang ở phòng tại ngày {@code date} (Q-22; phòng phải đọc của kỳ và hợp đồng mà lần đọc kỳ
     * thuộc về): trạng thái trong {@code statuses} ({@code ACTIVE}, {@code NOTICE_GIVEN}), bắt đầu không sau
     * {@code date}, chưa có ngày ra hoặc ngày ra không trước {@code date}.
     */
    @Query("""
            select c from Contract c
            where c.propertyId = :propertyId and c.status in :statuses and c.startDate <= :date
              and (c.moveOutDate is null or c.moveOutDate >= :date)""")
    List<Contract> findOccupying(@Param("propertyId") UUID propertyId,
            @Param("statuses") Collection<ContractStatus> statuses, @Param("date") LocalDate date);

    /** Hợp đồng của cơ sở có trạng thái trong {@code statuses}, theo mã (chốt kỳ tính lần lượt theo thứ tự này). */
    List<Contract> findByPropertyIdAndStatusInOrderById(UUID propertyId, Collection<ContractStatus> statuses);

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
