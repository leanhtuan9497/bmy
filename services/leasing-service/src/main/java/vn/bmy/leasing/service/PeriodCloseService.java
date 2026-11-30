package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.ProblemHandler.FieldViolation;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.PeriodCloseResponse;
import vn.bmy.leasing.dto.PeriodResponse;
import vn.bmy.leasing.dto.UnitCopyResponse;
import vn.bmy.leasing.entity.BillingPeriod;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractBillingState;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.MeterType;
import vn.bmy.leasing.entity.PeriodStatus;
import vn.bmy.leasing.entity.Receivable;
import vn.bmy.leasing.exception.PeriodNotReadyException;
import vn.bmy.leasing.exception.ReadingBelowBaselineException;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractBillingStateRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.ReceivableRepository;
import vn.bmy.leasing.repository.TenantRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Chốt kỳ (8.2 bước 2–4; Q-05, Q-06, Q-10, Q-22, Q-23, Q-25, Q-51, Q-55), một giao dịch: lấy khóa cơ sở, khóa dòng
 * kỳ, kiểm, tính bản tính kỳ của mọi hợp đồng {@code ACTIVE} và {@code NOTICE_GIVEN} của cơ sở bằng
 * {@link PeriodCalculator} (hợp đồng đã báo trả mà tiền thuê đã tính đến ngày ra, hoặc ngày ra trước ngày phát hành của
 * bản tính kỳ này, bị bỏ qua: {@code MOVE_OUT_SETTLEMENT}, Q-23), lưu bản tính và con trỏ phí, đánh dấu kỳ
 * {@code CLOSED}, phát {@code BillingPeriodUpserted} rồi từng {@code ReceivableCalculated}.
 *
 * <p>Thứ tự khóa: khóa cơ sở ({@link PropertyLock}) rồi dòng kỳ ({@code for update}). Kích hoạt lấy dòng hợp đồng, dòng
 * bản sao phòng rồi khóa cơ sở; nhập chỉ số và thêm khoản phát sinh chỉ giữ khóa chia sẻ trên dòng kỳ. Kỳ được nạp lần
 * đầu dưới khóa (không nạp trước rồi khóa, vì Hibernate trả lại bản đã nạp với trạng thái cũ).
 */
@Service
public class PeriodCloseService {

    static final String EXPIRED_UNHANDLED = "EXPIRED_UNHANDLED";
    static final String NOTHING_TO_CHARGE = "NOTHING_TO_CHARGE";
    static final String MOVE_OUT_SETTLEMENT = "MOVE_OUT_SETTLEMENT";

    /** Trạng thái hợp đồng được chốt kỳ xét (Q-22). */
    private static final Set<ContractStatus> BILLED = EnumSet.of(ContractStatus.ACTIVE, ContractStatus.NOTICE_GIVEN);

    /**
     * Kết quả của một hợp đồng trong lượt chốt, trước khi ghi: lý do bỏ qua ({@code skipReason}, khi đó không có bản
     * tính), hoặc đầu vào và kết quả của bộ tính. Bỏ qua theo Q-23 thì không gom đầu vào.
     */
    private record Plan(Contract contract, PeriodInput input, PeriodResult result, String skipReason) {
    }

    /** Số mã phòng tối đa nêu trong {@code detail} của {@code PERIOD_NOT_READY}. */
    static final int UNITS_IN_DETAIL = 10;

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private final BillingPeriodRepository periods;
    private final ContractRepository contracts;
    private final MeterReadingRepository readings;
    private final ReceivableRepository receivables;
    private final ContractBillingStateRepository states;
    private final TenantRepository tenants;
    private final UnitCopyRepository units;
    private final ReadingService readingService;
    private final PeriodInputAssembler assembler;
    private final PropertyLock propertyLock;
    private final BillingPeriodEvents periodEvents;
    private final ReceivableEvents receivableEvents;
    private final Clock clock;

    public PeriodCloseService(BillingPeriodRepository periods, ContractRepository contracts,
            MeterReadingRepository readings, ReceivableRepository receivables, ContractBillingStateRepository states,
            TenantRepository tenants, UnitCopyRepository units, ReadingService readingService,
            PeriodInputAssembler assembler, PropertyLock propertyLock, BillingPeriodEvents periodEvents,
            ReceivableEvents receivableEvents, Clock clock) {
        this.periods = periods;
        this.contracts = contracts;
        this.readings = readings;
        this.receivables = receivables;
        this.states = states;
        this.tenants = tenants;
        this.units = units;
        this.readingService = readingService;
        this.assembler = assembler;
        this.propertyLock = propertyLock;
        this.periodEvents = periodEvents;
        this.receivableEvents = receivableEvents;
        this.clock = clock;
    }

    /**
     * Chốt kỳ {@code periodId}. Thứ tự kiểm: kỳ có (404 {@code PERIOD_NOT_FOUND}); phiên bản (409
     * {@code CONCURRENT_UPDATE}); kỳ còn mở (409 {@code PERIOD_CLOSED}); kỳ liền trước của cơ sở đã chốt hoặc không có
     * (409 {@code PREVIOUS_PERIOD_OPEN}); đủ chỉ số và không lần đọc nào sẽ lên hóa đơn có chỉ số nhỏ hơn mốc trước
     * (409 {@code PERIOD_NOT_READY}, một danh sách cho cả hai). Lỗi ở bất kỳ bước nào: không ghi gì.
     * Phản hồi dựng trong giao dịch này.
     */
    @Transactional
    public PeriodCloseResponse close(UUID periodId, long version) {
        UUID propertyId = periods.findPropertyId(periodId).orElseThrow(PeriodCloseService::notFound);
        propertyLock.acquire(propertyId);
        BillingPeriod period = periods.findForUpdate(periodId).orElseThrow(PeriodCloseService::notFound);
        if (period.getVersion() != version) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (period.getStatus() != PeriodStatus.OPEN) {
            throw new DomainException(HttpStatus.CONFLICT, "PERIOD_CLOSED", "Kỳ đã chốt");
        }
        String previousMonth = period.getPeriodMonth().minusMonths(1).toString();
        Optional<BillingPeriod> previous = periods.findByPropertyIdAndPeriodMonth(propertyId, previousMonth);
        if (previous.isPresent() && previous.get().getStatus() != PeriodStatus.CLOSED) {
            throw new DomainException(HttpStatus.CONFLICT, "PREVIOUS_PERIOD_OPEN", "Phải chốt kỳ "
                    + previous.get().getPeriodMonth().format(MONTH) + " trước");
        }
        List<FieldViolation> errors = readinessErrors(period);

        List<Contract> considered = contracts.findByPropertyIdAndStatusInOrderById(propertyId, BILLED);
        // Tính hết trước khi ghi gì: chỉ số nhỏ hơn mốc (lượng dùng đã lưu lệch) cũng là "chưa chốt được", nêu cùng
        // danh sách với các lỗi trên. Đầu vào của mỗi hợp đồng chỉ đọc dữ liệu của chính nó, nên tính trước hay xen
        // giữa các lần ghi cho cùng kết quả. Hợp đồng đã báo trả mà kỳ này bỏ qua (Q-23) không được tính.
        List<Plan> plans = new ArrayList<>();
        for (Contract contract : considered) {
            if (PeriodCalculator.goesToSettlement(contract.getSchedule(), period.getReadingDate(),
                    receivables.rentCalculatedThrough(contract.getId()), contract.getMoveOutDate())) {
                plans.add(new Plan(contract, null, null, MOVE_OUT_SETTLEMENT));
                continue;
            }
            try {
                PeriodInput input = assembler.assemble(contract, period);
                PeriodResult result = PeriodCalculator.calculate(input);
                plans.add(new Plan(contract, input, result, result.isEmpty() ? emptyReason(contract, period) : null));
            } catch (ReadingBelowBaselineException e) {
                errors.add(new FieldViolation(e.getUnitCode(), e.getReason()));
            }
        }
        if (!errors.isEmpty()) {
            throw notReady(period, errors);
        }

        Map<UUID, UnitCopyResponse> unitById = units.findAllById(considered.stream().map(Contract::getUnitId)
                .distinct().toList());
        Map<UUID, String> tenantNames = new HashMap<>();
        tenants.findAllById(considered.stream().map(Contract::getTenantId).distinct().toList())
                .forEach(t -> tenantNames.put(t.getId(), t.getFullName()));

        List<Receivable> created = new ArrayList<>();
        List<Contract> createdFor = new ArrayList<>();
        List<PeriodCloseResponse.Skipped> skipped = new ArrayList<>();
        for (Plan plan : plans) {
            Contract contract = plan.contract();
            if (plan.skipReason() != null) {
                // Q-23, Q-25, Q-51: không tạo, không phát, không đếm. Hai con trỏ giữ nguyên.
                skipped.add(new PeriodCloseResponse.Skipped(contract.getId(), unitCode(unitById, contract),
                        plan.skipReason()));
                continue;
            }
            PeriodInput input = plan.input();
            PeriodResult result = plan.result();
            Receivable receivable = Receivable.period(contract.getId(), period.getId(), result.issueDate(),
                    result.dueDate(), contract.getSchedule(), result.lines(), input.rentCalculatedThrough(),
                    input.feesChargedThrough());
            receivables.save(receivable);
            states.findById(contract.getId()).ifPresentOrElse(
                    s -> s.chargeFeesThrough(result.feesChargedThrough()),
                    () -> states.save(new ContractBillingState(contract.getId(), result.feesChargedThrough())));
            created.add(receivable);
            createdFor.add(contract);
        }

        period.close(Instant.now(clock), created.size());
        periods.flush();
        periodEvents.publish(period);
        for (int i = 0; i < created.size(); i++) {
            receivableEvents.publish(created.get(i), createdFor.get(i));
        }

        List<PeriodCloseResponse.Receivable> items = new ArrayList<>();
        for (int i = 0; i < created.size(); i++) {
            Receivable r = created.get(i);
            Contract c = createdFor.get(i);
            items.add(new PeriodCloseResponse.Receivable(r.getId(), c.getId(), unitCode(unitById, c),
                    tenantNames.get(c.getTenantId()), r.getIssueDate(), r.getDueDate(), r.getTotalVnd()));
        }
        return new PeriodCloseResponse(PeriodResponse.of(period), items, skipped);
    }

    /**
     * Bản tính rỗng (Q-51): hợp đồng {@code ACTIVE} đã qua ngày kết thúc trước ngày đọc là "đã hết hạn, chưa xử lý"
     * (Q-25); hợp đồng đã báo trả không bao giờ là trường hợp đó (ngày ra là ngày kết thúc hiệu dụng).
     */
    private static String emptyReason(Contract contract, BillingPeriod period) {
        boolean expired = contract.getStatus() == ContractStatus.ACTIVE && contract.getEndDate() != null
                && contract.getEndDate().isBefore(period.getReadingDate());
        return expired ? EXPIRED_UNHANDLED : NOTHING_TO_CHARGE;
    }

    /**
     * Lý do chặn chốt (Q-22, Q-55, Q-19) theo đúng "phòng phải đọc" của {@link ReadingService#requiredUnits}: đồng hồ
     * phải đọc chưa có lần đọc của kỳ, hoặc chỉ có lần đọc của khách trước (phòng đổi khách trong kỳ); lần đọc chưa có
     * lượng dùng (chưa có mốc: thiếu lần đọc nhận phòng); lần đọc bất thường chưa xác nhận. Danh sách có thể thay đổi
     * được (người gọi thêm lỗi "chỉ số nhỏ hơn mốc trước").
     */
    private List<FieldViolation> readinessErrors(BillingPeriod period) {
        Map<UUID, MeterReading> byMeter = new HashMap<>();
        readings.findByPeriodId(period.getId()).forEach(r -> byMeter.put(r.getMeterId(), r));
        List<FieldViolation> errors = new ArrayList<>();
        for (ReadingService.RequiredUnit unit : readingService.requiredUnits(period)) {
            for (Meter meter : unit.meters()) {
                MeterReading reading = byMeter.get(meter.getId());
                String what = meter.getType() == MeterType.ELECTRICITY ? "điện" : "nước";
                String problem = null;
                if (reading == null) {
                    problem = "Thiếu chỉ số " + what + " của kỳ";
                } else if (ReadingService.isStale(unit, reading)) {
                    problem = "Chỉ số " + what + " của kỳ là của khách trước: nhập lại cho hợp đồng đang ở";
                } else if (reading.getUsage() == null) {
                    problem = "Chỉ số " + what + " chưa có mốc trước: thiếu lần đọc nhận phòng của hợp đồng";
                } else if (reading.isAnomaly() && !reading.isAnomalyConfirmed()) {
                    problem = "Chỉ số " + what + " bất thường chưa được xác nhận";
                }
                if (problem != null) {
                    errors.add(new FieldViolation(unit.unit().code(), problem));
                }
            }
        }
        return errors;
    }

    /** 409 {@code PERIOD_NOT_READY}: {@code detail} nêu tối đa {@link #UNITS_IN_DETAIL} mã phòng, theo thứ tự lỗi. */
    private static PeriodNotReadyException notReady(BillingPeriod period, List<FieldViolation> errors) {
        Set<String> unitCodes = new LinkedHashSet<>();
        errors.forEach(e -> unitCodes.add(e.field()));
        List<String> named = unitCodes.stream().limit(UNITS_IN_DETAIL).toList();
        String more = unitCodes.size() > UNITS_IN_DETAIL ? " và " + (unitCodes.size() - UNITS_IN_DETAIL)
                + " phòng khác" : "";
        return new PeriodNotReadyException("Chưa chốt được kỳ " + period.getPeriodMonth().format(MONTH)
                + ": còn thiếu chỉ số, thiếu lần đọc nhận phòng, chỉ số nhỏ hơn mốc trước hoặc chỉ số bất thường chưa"
                + " xác nhận ở " + String.join(", ", named) + more, errors);
    }

    private static String unitCode(Map<UUID, UnitCopyResponse> units, Contract contract) {
        UnitCopyResponse unit = units.get(contract.getUnitId());
        return unit == null ? null : unit.code();
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "PERIOD_NOT_FOUND", "Không tìm thấy kỳ");
    }
}
