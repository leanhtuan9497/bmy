package vn.bmy.leasing.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.Occupancy;

public interface OccupancyRepository extends JpaRepository<Occupancy, UUID> {

    /** Dòng lịch của một nguồn (hợp đồng); tối đa một ({@code occupancy_source_uq}). */
    Optional<Occupancy> findBySourceId(UUID sourceId);
}
