package vn.bmy.leasing.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.Handover;
import vn.bmy.leasing.entity.HandoverKind;

public interface HandoverRepository extends JpaRepository<Handover, UUID> {

    /** Mọi biên bản và phụ lục của hợp đồng, theo thứ tự lập. */
    List<Handover> findByContractIdOrderByCreatedAtAscIdAsc(UUID contractId);

    Optional<Handover> findByContractIdAndKindAndParentIdIsNull(UUID contractId, HandoverKind kind);

    boolean existsByContractIdAndKindAndParentIdIsNull(UUID contractId, HandoverKind kind);
}
