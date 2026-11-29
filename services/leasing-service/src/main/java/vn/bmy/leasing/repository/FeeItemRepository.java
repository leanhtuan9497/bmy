package vn.bmy.leasing.repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.FeeItem;

public interface FeeItemRepository extends JpaRepository<FeeItem, UUID> {

    List<FeeItem> findByPropertyIdOrderByNameAscIdAsc(UUID propertyId);

    /** Khoản chưa ngừng hoặc ngừng từ ngày sau {@code today}. */
    @Query("""
            select f from FeeItem f
            where f.propertyId = :propertyId and (f.endedOn is null or f.endedOn > :today)
            order by f.name, f.id""")
    List<FeeItem> findActiveOn(@Param("propertyId") UUID propertyId, @Param("today") LocalDate today);

    /** Có khoản chưa ngừng cùng tên (không phân biệt hoa thường) trong cơ sở, trừ khoản {@code excludeId}. */
    @Query("""
            select count(f) > 0 from FeeItem f
            where f.propertyId = :propertyId and lower(f.name) = lower(:name) and f.endedOn is null
              and f.id <> :excludeId""")
    boolean activeNameTaken(@Param("propertyId") UUID propertyId, @Param("name") String name,
            @Param("excludeId") UUID excludeId);
}
