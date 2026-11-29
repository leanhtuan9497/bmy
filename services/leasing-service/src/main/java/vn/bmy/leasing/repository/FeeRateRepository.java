package vn.bmy.leasing.repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.FeeRate;

public interface FeeRateRepository extends JpaRepository<FeeRate, UUID> {

    List<FeeRate> findByFeeItemIdInOrderByEffectiveFromAsc(Collection<UUID> feeItemIds);

    Optional<FeeRate> findFirstByFeeItemIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(UUID feeItemId,
            LocalDate date);

    boolean existsByFeeItemIdAndEffectiveFrom(UUID feeItemId, LocalDate effectiveFrom);
}
