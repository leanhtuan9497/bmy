package vn.bmy.leasing.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.Occupancy;

public interface OccupancyRepository extends JpaRepository<Occupancy, UUID> {
}
