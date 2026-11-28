package vn.bmy.common.audit;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface AuditedThingRepository extends JpaRepository<AuditedThing, UUID> {
}
