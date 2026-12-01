package vn.bmy.leasing.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.OpeningBalance;
import vn.bmy.leasing.entity.ResidenceStatus;
import vn.bmy.leasing.entity.Tenant;

/**
 * Hợp đồng đầy đủ. Khách chỉ có tên và điện thoại (số giấy tờ, ngày sinh xem ở màn Khách thuê). {@code unit}: mã và
 * tên lấy từ bản sao phòng, null nếu bản sao không còn. {@code fees}: các khoản đang áp dụng của cơ sở đã trộn ghi đè.
 * {@code endedOn}: ngày cọc đã xử lý xong, chỉ có khi {@code ENDED}. {@code imported}: hợp đồng nhập từ bên ngoài
 * (Q-32). {@code openingBalance}: số dư mở đầu, chỉ có ở hợp đồng nhập (null ở hợp đồng thường).
 */
public record ContractResponse(UUID id, ContractStatus status, Unit unit, UUID propertyId, UUID ownerId,
        TenantRef tenant, LocalDate startDate, LocalDate endDate, LocalDate moveOutDate, LocalDate noticeGivenOn,
        LocalDate endedOn, long depositVnd,
        List<RentPeriod> rentPeriods, List<Occupant> occupants, PaymentScheduleResponse schedule,
        boolean scheduleCustomized, boolean feesCustomized, boolean imported, OpeningBalanceResponse openingBalance,
        List<ContractFeeResponse> fees, Residence residence,
        Instant activatedAt, Long version) {

    public record Unit(UUID id, String code, String name) {
    }

    public record TenantRef(UUID id, String fullName, String phone) {
    }

    public record RentPeriod(LocalDate effectiveFrom, long rentVnd) {
    }

    public record Occupant(String fullName, String idNumber, String relation) {
    }

    public record Residence(ResidenceStatus status, LocalDate registeredOn) {
    }

    /**
     * @param unit bản sao phòng, có thể null
     * @param openingBalance số dư mở đầu (hợp đồng nhập), có thể null
     */
    public static ContractResponse of(Contract c, Tenant tenant, UnitCopyResponse unit,
            List<ContractFeeResponse> fees, OpeningBalance openingBalance) {
        return new ContractResponse(c.getId(), c.getStatus(),
                new Unit(c.getUnitId(), unit == null ? null : unit.code(), unit == null ? null : unit.name()),
                c.getPropertyId(), c.getOwnerId(), new TenantRef(tenant.getId(), tenant.getFullName(), tenant.getPhone()),
                c.getStartDate(), c.getEndDate(), c.getMoveOutDate(), c.getNoticeGivenOn(), c.getEndedOn(),
                c.getDepositVnd(),
                c.getRentPeriods().stream().map(p -> new RentPeriod(p.getEffectiveFrom(), p.getRentVnd())).toList(),
                c.getOccupants().stream().map(o -> new Occupant(o.getFullName(), o.getIdNumber(), o.getRelation()))
                        .toList(),
                PaymentScheduleResponse.of(c.getSchedule()), c.isScheduleCustomized(), c.isFeesCustomized(),
                c.isImported(), openingBalance == null ? null : OpeningBalanceResponse.of(openingBalance), fees,
                new Residence(c.getResidenceStatus(), c.getResidenceRegisteredOn()), c.getActivatedAt(),
                c.getVersion());
    }
}
