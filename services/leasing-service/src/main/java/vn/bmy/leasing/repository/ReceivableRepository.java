package vn.bmy.leasing.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;

public interface ReceivableRepository extends JpaRepository<Receivable, UUID> {

    /** Bản tính loại {@code kind} không có kỳ (hóa đơn đầu, quyết toán) của hợp đồng; tối đa một (Q-06). */
    Optional<Receivable> findByContractIdAndKindAndPeriodIdIsNull(UUID contractId, ReceivableKind kind);
}
