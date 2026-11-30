package vn.bmy.leasing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;

import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.ReadingKind;

public interface MeterReadingRepository extends JpaRepository<MeterReading, UUID> {

    /** Lần đọc gần nhất của đồng hồ: ngày đọc mới nhất, cùng ngày thì ghi sau cùng. */
    Optional<MeterReading> findFirstByMeterIdOrderByReadingDateDescCreatedAtDescIdDesc(UUID meterId);

    Optional<MeterReading> findByMeterIdAndContractIdAndKind(UUID meterId, UUID contractId, ReadingKind kind);

    List<MeterReading> findByContractIdAndKind(UUID contractId, ReadingKind kind);

    /** Tải và khóa dòng lần đọc ({@code select ... for update}) tới hết giao dịch. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from MeterReading r where r.id = :id")
    Optional<MeterReading> findForUpdate(@Param("id") UUID id);
}
