package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.HandoverKind;
import vn.bmy.leasing.entity.HandoverStatus;
import vn.bmy.leasing.entity.Occupancy;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.entity.ReceivableKind;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.HandoverRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.SettlementLineRepository;
import vn.bmy.leasing.service.ContractService.Change;

/**
 * Báo trả phòng (8.5 bước 1), sửa và hủy báo trả (Q-27). Dùng chung khóa, phiên bản và phát sự kiện với các thao tác
 * sửa hợp đồng đang chạy của {@link ContractService}: dòng hợp đồng → dòng bản sao phòng → khóa cơ sở → tính lại.
 * Thêm: kết thúc hợp đồng khi Tài chính báo cọc đã xử lý xong (8.5 bước 6, {@link #endAfterDepositSettled}).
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

    private static final Logger log = LoggerFactory.getLogger(MoveOutService.class);
    static final String CONTRACT_NOT_NOTICE_GIVEN = "CONTRACT_NOT_NOTICE_GIVEN";
    static final String NOTICE_HAS_LOCKED_HANDOVER = "NOTICE_HAS_LOCKED_HANDOVER";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final ContractService contracts;
    private final ContractRepository contractRows;
    private final ReceivableRepository receivables;
    private final SettlementLineRepository settlementLines;
    private final HandoverRepository handovers;
    private final MeterService meters;
    private final Clock clock;

    public MoveOutService(ContractService contracts, ContractRepository contractRows, ReceivableRepository receivables,
            SettlementLineRepository settlementLines, HandoverRepository handovers, MeterService meters,
            Clock clock) {
        this.contracts = contracts;
        this.contractRows = contractRows;
        this.receivables = receivables;
        this.settlementLines = settlementLines;
        this.handovers = handovers;
        this.meters = meters;
        this.clock = clock;
    }

    /**
     * Tài chính báo cọc đã xử lý xong (8.5 bước 6, Q-35; kế hoạch 2d, việc 8), gọi từ bên nghe trong giao dịch của
     * {@code IdempotentConsumer.runOnce}. Khóa dòng hợp đồng ({@code findForUpdate}, lần nạp đầu; không khóa gì khác).
     * {@code DEPOSIT_PENDING} → {@code ENDED}, {@code ended_on} = {@code settledOn}, phiên bản + 1, một
     * {@code ContractUpserted}. Dòng lịch giữ nguyên ({@code [start, X]} từ lúc chốt quyết toán). Trạng thái khác (kể
     * cả {@code ENDED}): không ghi gì. Ngày lạ hay quyết toán còn cần tính lại: vẫn kết thúc, kèm {@code WARN}
     * ({@link #warnIfSuspicious}).
     *
     * @return trạng thái của hợp đồng trước tin (để bên nghe ghi log); rỗng nếu không có hợp đồng
     */
    @Transactional
    public Optional<ContractStatus> endAfterDepositSettled(UUID contractId, LocalDate settledOn) {
        Optional<Contract> found = contractRows.findForUpdate(contractId);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        Contract contract = found.get();
        ContractStatus before = contract.getStatus();
        if (before == ContractStatus.DEPOSIT_PENDING) {
            warnIfSuspicious(contract, settledOn);
            contract.end(settledOn);
            contracts.commit(contract, true);
        }
        return Optional.of(before);
    }

    /**
     * Vẫn kết thúc (Tài chính giữ sự thật về cọc), nhưng ghi {@code WARN} chỉ có mã (Q-44) cho người vận hành đối chiếu
     * (kế hoạch 2d, việc 9): ngày xử lý cọc trước ngày ra hay sau hôm nay; quyết toán còn đánh dấu cần tính lại (sau
     * {@code ENDED} không tính lại được nữa, phán quyết R8, nên Tài chính đã xử lý cọc theo số có thể đã cũ).
     */
    private void warnIfSuspicious(Contract contract, LocalDate settledOn) {
        if (contract.getMoveOutDate() != null && settledOn.isBefore(contract.getMoveOutDate())) {
            log.warn("Cọc của hợp đồng {} đã xử lý xong với ngày trước ngày ra; vẫn kết thúc hợp đồng",
                    contract.getId());
        }
        if (settledOn.isAfter(LocalDate.now(clock))) {
            log.warn("Cọc của hợp đồng {} đã xử lý xong với ngày sau hôm nay; vẫn kết thúc hợp đồng",
                    contract.getId());
        }
        receivables.findByContractIdAndKindAndPeriodIdIsNull(contract.getId(), ReceivableKind.SETTLEMENT)
                .filter(Receivable::isNeedsRecalc)
                .ifPresent(settlement -> log.warn(
                        "Hợp đồng {} kết thúc khi quyết toán {} còn đánh dấu cần tính lại; đối chiếu với Tài chính",
                        contract.getId(), settlement.getId()));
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
     *
     * <p>Phán quyết R10 (mặc định của nhóm xây, chờ chủ dự án duyệt): biên bản trả phòng chính đã khóa thì không hủy
     * được (409 {@code NOTICE_HAS_LOCKED_HANDOVER}): khách đã trả phòng, biên bản là chứng cứ. Đọc trạng thái biên bản
     * không khóa (đang giữ dòng hợp đồng; khóa biên bản giữ biên bản rồi chờ hợp đồng, nên hai bên luôn thấy nhau, xem
     * {@link HandoverService#lock}). Hủy được thì bỏ mọi lần đọc trả phòng của hợp đồng cùng ảnh của chúng
     * ({@link MeterService#removeMoveOutReadings}, sau khi tính lại: thứ tự khóa hợp đồng → … → bản tính → tệp → lần
     * đọc); biên bản trả phòng nháp giữ nguyên (hạng mục, ảnh, chữ ký), lần báo trả sau dùng lại nó, sửa ngày lập và
     * nhập lại chỉ số.
     */
    @Transactional
    public Change cancelNotice(UUID id, long version) {
        Contract contract = contracts.lockForChange(id, version);
        requireOpenNotice(contract);
        if (handovers.findMainStatus(contract.getId(), HandoverKind.CHECK_OUT)
                .filter(status -> status == HandoverStatus.LOCKED).isPresent()) {
            throw new DomainException(HttpStatus.CONFLICT, NOTICE_HAS_LOCKED_HANDOVER,
                    "Biên bản trả phòng đã khóa (khách đã trả phòng): không hủy báo trả được. Khách ở tiếp thì chốt"
                            + " quyết toán rồi làm hợp đồng mới");
        }
        settlementLines.deleteByContractId(contract.getId());
        contracts.lockUnitAndProperty(contract);
        Occupancy occupancy = contracts.occupancyOf(contract);
        contract.cancelNotice();
        Change change = save(contract, occupancy);
        meters.removeMoveOutReadings(contract.getId());
        return change;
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
