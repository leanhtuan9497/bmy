package vn.bmy.property.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.property.entity.Unit;
import vn.bmy.property.entity.UnitKind;

public interface UnitRepository extends JpaRepository<Unit, UUID> {

    List<Unit> findTop200ByPropertyIdOrderByCodeAsc(UUID propertyId);

    /** Mọi phòng của cơ sở, kể cả đã ngừng dùng (phát lại khi đổi chủ). */
    List<Unit> findByPropertyIdOrderByCodeAsc(UUID propertyId);

    boolean existsByPropertyIdAndActiveTrue(UUID propertyId);

    /**
     * {@code active} của phòng, đọc dưới khóa chia sẻ dòng ({@code for share}) giữ tới hết giao dịch; phòng chưa có thì
     * {@code null}. Bên nhận hợp đồng dùng để chờ một lần ngừng dùng phòng đang chạy ({@code UnitService.deactivate}
     * giữ {@code for update}) xác nhận rồi mới đọc.
     */
    @Query(value = "select active from unit where id = :id for share", nativeQuery = true)
    Boolean findActiveForShare(@Param("id") UUID id);

    boolean existsByPropertyIdAndKindNot(UUID propertyId, UnitKind kind);
}
