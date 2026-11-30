package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.Occupancy;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.SettlementLineRepository;
import vn.bmy.leasing.service.ContractService.Change;

/**
 * Báo trả phòng (8.5 bước 1), sửa và hủy báo trả (Q-27). Dùng chung khóa, phiên bản và phát sự kiện với các thao tác
 * sửa hợp đồng đang chạy của {@link ContractService}: dòng hợp đồng → dòng bản sao phòng → khóa cơ sở → tính lại.
 *
 * <p>Dòng lịch: ngày kết thúc E, ngày ra X. Hợp đồng có thời hạn và X sau E: dòng lịch phủ {@code [start, X]} (Q-26,
 * chịu chống chồng); còn lại (X không sau E, hay không thời hạn) dòng lịch phủ đúng thời hạn hợp đồng, nghĩa là giữ
 * nguyên: chỉ thu ngắn lúc chốt quyết toán. Báo trả không bao giờ đổi E. Hủy báo trả đưa dòng lịch về thời hạn hợp
 * đồng.
 *
 * <p>Mỗi thao tác có đổi tăng phiên bản đúng 1, phát một {@code ContractUpserted} ({@code status}, {@code moveOutDate})
 * và tự tính lại bản tính chưa phát hành (Q-30).
 */
@Service
public class MoveOutService {

    static final String CONTRACT_NOT_NOTICE_GIVEN = "CONTRACT_NOT_NOTICE_GIVEN";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ContractService contracts;
    private final ReceivableRepository receivables;
    private final SettlementLineRepository settlementLines;
    private final Clock clock;

    public MoveOutService(ContractService contracts, ReceivableRepository receivables,
            SettlementLineRepository settlementLines, Clock clock) {
        this.contracts = contracts;
        this.receivables = receivables;
        this.settlementLines = settlementLines;
        this.clock = clock;
    }

    /**
     * Ghi nhận báo trả phòng: {@code ACTIVE} → {@code NOTICE_GIVEN} (kể cả hợp đồng đã hết hạn chưa xử lý, Q-25).
     * {@code noticeGivenOn} null là hôm nay; sau hôm nay: 400 {@code VALIDATION_FAILED}. Ngày ra trước ngày bắt đầu:
     * 400 {@code MOVE_OUT_BEFORE_START}; bằng ngày bắt đầu được (Q-28); ở quá khứ hay sau ngày kết thúc được (Q-26).
     */
    @Transactional
    public Change giveNotice(UUID id, LocalDate moveOutDate, LocalDate noticeGivenOn, long version) {
        Contract contract = contracts.lockForChange(id, version);
        ContractService.requireActive(contract);
        LocalDate givenOn = noticeGivenOn == null ? LocalDate.now(clock) : noticeGivenOn;
        validate(contract, moveOutDate, givenOn);
        contracts.lockUnitAndProperty(contract);
        Occupancy occupancy = contracts.occupancyOf(contract);
        contract.giveNotice(moveOutDate, givenOn);
        return save(contract, occupancy);
    }

    /**
     * Đổi ngày ra hoặc ngày báo của hợp đồng {@code NOTICE_GIVEN} khi quyết toán chưa chốt. {@code noticeGivenOn} null
     * là giữ ngày đã lưu. Quy tắc ngày như {@link #giveNotice}; dòng lịch tính lại từ thời hạn hợp đồng. Không đổi gì
     * thì không ghi, không phát.
     */
    @Transactional
    public Change changeNotice(UUID id, LocalDate moveOutDate, LocalDate noticeGivenOn, long version) {
        Contract contract = contracts.lockForChange(id, version);
        requireOpenNotice(contract);
        LocalDate givenOn = noticeGivenOn == null ? contract.getNoticeGivenOn() : noticeGivenOn;
        validate(contract, moveOutDate, givenOn);
        if (moveOutDate.equals(contract.getMoveOutDate()) && givenOn.equals(contract.getNoticeGivenOn())) {
            return Change.none(contract);
        }
        contracts.lockUnitAndProperty(contract);
        Occupancy occupancy = contracts.occupancyOf(contract);
        contract.changeNotice(moveOutDate, givenOn);
        return save(contract, occupancy);
    }

    /**
     * Hủy báo trả (Q-27): {@code NOTICE_GIVEN} → {@code ACTIVE}, xóa ngày ra và ngày báo, dòng lịch về thời hạn. Phán
     * quyết R7 (mặc định của nhóm xây, chờ chủ dự án duyệt): xóa luôn mọi dòng nhập tay của quyết toán, dưới khóa dòng
     * hợp đồng; dòng hoàn tính cho ngày ra cũ không được lặng lẽ hiện lại ở lần báo trả sau.
     */
    @Transactional
    public Change cancelNotice(UUID id, long version) {
        Contract contract = contracts.lockForChange(id, version);
        requireOpenNotice(contract);
        settlementLines.deleteByContractId(contract.getId());
        contracts.lockUnitAndProperty(contract);
        Occupancy occupancy = contracts.occupancyOf(contract);
        contract.cancelNotice();
        return save(contract, occupancy);
    }

    /** Đặt dòng lịch theo hợp đồng đã đổi, flush (chồng ngày: 409), phát sự kiện, tự tính lại. */
    private Change save(Contract contract, Occupancy occupancy) {
        occupancy.cover(contract.getStartDate(), occupiedThrough(contract));
        contracts.flushOccupancy();
        contracts.commit(contract, true);
        return contracts.recalculate(contract);
    }

    /** Ngày cuối của dòng lịch trước khi quyết toán: max(E, X) với hợp đồng có thời hạn; null (không hết) nếu không. */
    static LocalDate occupiedThrough(Contract contract) {
        LocalDate end = contract.getEndDate();
        LocalDate moveOut = contract.getMoveOutDate();
        if (end != null && moveOut != null && moveOut.isAfter(end)) {
            return moveOut;
        }
        return end;
    }

    private void validate(Contract contract, LocalDate moveOutDate, LocalDate givenOn) {
        LocalDate today = LocalDate.now(clock);
        if (givenOn.isAfter(today)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Ngày khách báo không được sau hôm nay (" + DATE.format(today) + ")");
        }
        if (moveOutDate.isBefore(contract.getStartDate())) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "MOVE_OUT_BEFORE_START",
                    "Ngày ra không được trước ngày bắt đầu hợp đồng (" + DATE.format(contract.getStartDate()) + ")");
        }
    }

    /** Hợp đồng đã báo trả và quyết toán chưa chốt (chưa có bản tính {@code SETTLEMENT}). */
    private void requireOpenNotice(Contract contract) {
        // Quyết toán đã chốt xét trước: sau khi chốt hợp đồng đã sang DEPOSIT_PENDING, mã đúng là SETTLEMENT_CLOSED.
        if (receivables.existsByContractIdAndKind(contract.getId(), ReceivableKind.SETTLEMENT)) {
            throw new DomainException(HttpStatus.CONFLICT, "SETTLEMENT_CLOSED",
                    "Quyết toán đã chốt: không sửa hay hủy báo trả được nữa, phải làm hợp đồng mới");
        }
        if (contract.getStatus() != ContractStatus.NOTICE_GIVEN) {
            throw new DomainException(HttpStatus.CONFLICT, CONTRACT_NOT_NOTICE_GIVEN,
                    "Chỉ làm được trên hợp đồng đã báo trả phòng");
        }
    }
}
