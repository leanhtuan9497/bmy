package vn.bmy.leasing.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.PropertySettings;

public interface PropertySettingsRepository extends JpaRepository<PropertySettings, UUID> {
}
