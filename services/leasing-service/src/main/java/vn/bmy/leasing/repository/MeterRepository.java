package vn.bmy.leasing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.Meter;

public interface MeterRepository extends JpaRepository<Meter, UUID> {

    /** Đồng hồ đang dùng của phòng, theo loại rồi theo mã (thứ tự cố định). */
    List<Meter> findByUnitIdAndActiveTrueOrderByTypeAscIdAsc(UUID unitId);
}
