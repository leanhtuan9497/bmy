package vn.bmy.leasing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.PeriodStatus;

public interface BillingPeriodRepository extends JpaRepository<BillingPeriod, UUID> {

    /** Mã kỳ (dạng {@code 2026-11}) của các kỳ có trạng thái {@code status} của một cơ sở. */
    @Query("select b.periodMonth from BillingPeriod b where b.propertyId = :propertyId and b.status = :status")
    List<String> findPeriodMonths(@Param("propertyId") UUID propertyId, @Param("status") PeriodStatus status);
}
