package vn.bmy.property.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.property.entity.Unit;
import vn.bmy.property.entity.UnitKind;

public interface UnitRepository extends JpaRepository<Unit, UUID> {

    List<Unit> findTop200ByPropertyIdOrderByCodeAsc(UUID propertyId);

    /** Mọi phòng của cơ sở, kể cả đã ngừng dùng (phát lại khi đổi chủ). */
    List<Unit> findByPropertyIdOrderByCodeAsc(UUID propertyId);

    boolean existsByPropertyIdAndActiveTrue(UUID propertyId);

    /** Phòng có ở đây và đã ngừng dùng (phòng chưa có thì {@code false}). */
    boolean existsByIdAndActiveFalse(UUID id);

    boolean existsByPropertyIdAndKindNot(UUID propertyId, UnitKind kind);
}
