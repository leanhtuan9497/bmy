package vn.bmy.leasing.repository;

import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import vn.bmy.leasing.entity.OpeningBalance;

/** Số dư mở đầu theo mã hợp đồng (khóa chính chính là mã hợp đồng). */
public interface OpeningBalanceRepository extends JpaRepository<OpeningBalance, UUID> {
}
