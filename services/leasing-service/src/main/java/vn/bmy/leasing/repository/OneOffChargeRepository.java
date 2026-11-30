package vn.bmy.leasing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.OneOffCharge;

public interface OneOffChargeRepository extends JpaRepository<OneOffCharge, UUID> {

    /** Khoản phát sinh của một kỳ, theo thứ tự nhập. */
    List<OneOffCharge> findByPeriodIdOrderByCreatedAtAscIdAsc(UUID periodId);
}
