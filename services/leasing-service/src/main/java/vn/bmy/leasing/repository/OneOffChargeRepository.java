package vn.bmy.leasing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import vn.bmy.leasing.entity.OneOffCharge;

public interface OneOffChargeRepository extends JpaRepository<OneOffCharge, UUID> {

    /**
     * Hợp đồng có khoản phát sinh nào chưa (mọi kỳ). Hủy hợp đồng nhập gọi sau khi khóa ghi các dòng kỳ đang mở, nên
     * không lọt lần thêm đang chạy (phán quyết R10 của 2e).
     */
    boolean existsByContractId(UUID contractId);

    /** Khoản phát sinh của một kỳ, theo thứ tự nhập. */
    List<OneOffCharge> findByPeriodIdOrderByCreatedAtAscIdAsc(UUID periodId);

    /**
     * Khoản phát sinh của hợp đồng ở các kỳ sau kỳ {@code after} đến hết kỳ {@code through} (mã kỳ dạng
     * {@code 2026-11}), theo kỳ rồi theo thứ tự nhập: khoản chưa lên hóa đơn của chốt kỳ. Không bao giờ trả khoản đã
     * lên quyết toán ({@code settlement_receivable_id} có): chỗ dựa cuối cho "mỗi khoản lên đúng một bản tính" (kế
     * hoạch 2d, việc 7, vòng sửa 1).
     */
    @Query("""
            select o from OneOffCharge o, BillingPeriod p
            where p.id = o.periodId and o.contractId = :contractId
              and p.periodMonth > :after and p.periodMonth <= :through
              and o.settlementReceivableId is null
            order by p.periodMonth, o.createdAt, o.id""")
    List<OneOffCharge> findBetween(@Param("contractId") UUID contractId, @Param("after") String after,
            @Param("through") String through);

    /** Khoản phát sinh mà quyết toán {@code receivableId} đã thu, cùng thứ tự với {@link #findBetween}. */
    @Query("""
            select o from OneOffCharge o, BillingPeriod p
            where p.id = o.periodId and o.settlementReceivableId = :receivableId
            order by p.periodMonth, o.createdAt, o.id""")
    List<OneOffCharge> findSettledBy(@Param("receivableId") UUID receivableId);
}
