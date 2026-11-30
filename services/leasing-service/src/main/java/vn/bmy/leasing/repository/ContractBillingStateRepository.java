package vn.bmy.leasing.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.ContractBillingState;

public interface ContractBillingStateRepository extends JpaRepository<ContractBillingState, UUID> {
}
