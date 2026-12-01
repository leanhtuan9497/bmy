package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.HandoverReadingResponse;
import vn.bmy.leasing.dto.HandoverReadingsRequest;
import vn.bmy.leasing.dto.MeterCreateRequest;
import vn.bmy.leasing.dto.MeterReadingResponse;
import vn.bmy.leasing.dto.MeterResponse;
import vn.bmy.leasing.dto.MoveInReadingResponse;
import vn.bmy.leasing.dto.MoveInReadingsRequest;
import vn.bmy.leasing.dto.MoveInReadingsResponse;
import vn.bmy.leasing.dto.UploadTicketResponse;
import vn.bmy.leasing.entity.Contract;
import vn.bmy.leasing.entity.ContractStatus;
import vn.bmy.leasing.entity.FileOwnerType;
import vn.bmy.leasing.entity.HandoverKind;
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.ReadingKind;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.repository.BillingPeriodRepository;
import vn.bmy.leasing.repository.ContractRepository;
import vn.bmy.leasing.repository.MeterReadingRepository;
import vn.bmy.leasing.repository.MeterRepository;
import vn.bmy.leasing.repository.UnitCopyRepository;

/**
 * Đồng hồ điện, nước của phòng và lần đọc nhận phòng của hợp đồng (7.2, Q-18, Q-55). Lần đọc nhận phòng là mốc tính của
 * kỳ đầu; nhập trên hợp đồng đã kích hoạt; sửa được theo quy tắc tính lại (việc 10: bản tính phủ kỳ đầu đã phát hành
 * thì chỉ quản trị); sửa thì lượng dùng của các lần đọc kỳ được tính lại ({@link ReadingService#refreshAfterMoveIn}) và
 * bản tính phủ kỳ đầu được tự tính lại. Không đổi dòng hợp đồng: không tăng phiên bản, không phát
 * {@code ContractUpserted}.
 */
@Service
public class MeterService {

    /** Lần đọc nhận phòng được ghi sớm nhất từ ngần này ngày trước ngày bắt đầu hợp đồng. */
    static final int MOVE_IN_DAYS_BEFORE_START = 7;

    private final MeterRepository meters;
    private final MeterReadingRepository readings;
    private final ContractRepository contracts;
    private final UnitCopyRepository units;
    private final FileService files;
    private final ReadingService periodReadings;
    private final RecalculationService recalculation;
    private final BillingPeriodRepository periods;
    private final Clock clock;

    private static final java.time.format.DateTimeFormatter DATE =
            java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy");

    public MeterService(MeterRepository meters, MeterReadingRepository readings, ContractRepository contracts,
            UnitCopyRepository units, FileService files, ReadingService periodReadings,
            RecalculationService recalculation, BillingPeriodRepository periods, Clock clock) {
        this.periods = periods;
        this.meters = meters;
        this.readings = readings;
        this.contracts = contracts;
        this.units = units;
        this.files = files;
        this.periodReadings = periodReadings;
        this.recalculation = recalculation;
        this.clock = clock;
    }

    /** Thêm đồng hồ cho phòng có trong bản sao. Đã có đồng hồ đang dùng cùng loại: 409 {@code METER_DUPLICATE}. */
    @Transactional
    public MeterResponse create(UUID unitId, MeterCreateRequest request) {
        requireUnit(unitId);
        try {
            return MeterResponse.of(meters.saveAndFlush(new Meter(unitId, request.type(), request.label().strip())),
                    null);
        } catch (DataIntegrityViolationException e) {
            if (Constraints.is(e, "meter_unit_type_uq")) {
                throw new DomainException(HttpStatus.CONFLICT, "METER_DUPLICATE",
                        "Phòng đã có đồng hồ đang dùng loại này. Hãy ngừng dùng đồng hồ cũ trước.");
            }
            throw e;
        }
    }

    /** Ngừng dùng một đồng hồ (so phiên bản như Q-41). Đã ngừng rồi thì trả nguyên, không đổi gì. */
    @Transactional
    public MeterResponse deactivate(UUID id, long version) {
        Meter meter = meters.findById(id).orElseThrow(() -> new DomainException(HttpStatus.NOT_FOUND,
                "METER_NOT_FOUND", "Không tìm thấy đồng hồ"));
        if (meter.getVersion() != version) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (meter.deactivate()) {
            meters.flush();
        }
        return MeterResponse.of(meter, latest(meter.getId()));
    }

    /** Đồng hồ đang dùng của phòng kèm lần đọc gần nhất; phòng không có trong bản sao: 404 {@code UNIT_NOT_FOUND}. */
    @Transactional(readOnly = true)
    public List<MeterResponse> metersOfUnit(UUID unitId) {
        requireUnit(unitId);
        return activeMetersOf(unitId).stream().map(m -> MeterResponse.of(m, latest(m.getId()))).toList();
    }

    @Transactional(readOnly = true)
    public List<Meter> activeMetersOf(UUID unitId) {
        return meters.findByUnitIdAndActiveTrueOrderByTypeAscIdAsc(unitId);
    }

    /**
     * Lần đọc nhận phòng của hợp đồng (cả của đồng hồ đã ngừng dùng), theo loại đồng hồ rồi mã đồng hồ; chưa có thì
     * rỗng. Không có hợp đồng: 404 {@code CONTRACT_NOT_FOUND}; nháp hoặc đã hủy (chưa từng kích hoạt): 409
     * {@code CONTRACT_NOT_ACTIVE}. Hợp đồng đã báo trả, chờ xử lý cọc, đã kết thúc đều đọc được.
     */
    @Transactional(readOnly = true)
    public List<MoveInReadingResponse> moveInReadingsOf(UUID contractId) {
        Contract contract = contracts.findById(contractId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        if (contract.getStatus() == ContractStatus.DRAFT || contract.getStatus() == ContractStatus.CANCELLED) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Hợp đồng nháp hoặc đã hủy không có lần đọc nhận phòng");
        }
        List<MeterReading> list = readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_IN);
        Map<UUID, Meter> meterOf = new HashMap<>();
        meters.findAllById(list.stream().map(MeterReading::getMeterId).toList())
                .forEach(m -> meterOf.put(m.getId(), m));
        return list.stream().map(r -> MoveInReadingResponse.of(meterOf.get(r.getMeterId()), r))
                .sorted(Comparator.comparing(MoveInReadingResponse::type).thenComparing(MoveInReadingResponse::meterId))
                .toList();
    }

    /** Lần đọc làm mốc cho kỳ đầu của hợp đồng trên đồng hồ này; rỗng nếu chưa nhập. */
    @Transactional(readOnly = true)
    public Optional<MeterReading> moveInReading(UUID contractId, UUID meterId) {
        return readings.findByMeterIdAndContractIdAndKind(meterId, contractId, ReadingKind.MOVE_IN);
    }

    /**
     * Thay cả bộ lần đọc nhận phòng của các đồng hồ <b>đang dùng</b> của hợp đồng: đồng hồ có trong yêu cầu thì thêm
     * hoặc sửa, đồng hồ đang dùng không có thì bỏ lần đọc (cùng ảnh của nó). Lần đọc nhận phòng của đồng hồ đã ngừng
     * không bị bỏ và không cần gửi; gửi thì phải đúng như đang lưu (không đổi gì), khác đi: 400
     * {@code METER_NOT_IN_UNIT}. Nội dung đúng như đang lưu thì không ghi gì. Khóa dòng hợp đồng như mọi thao tác sửa
     * hợp đồng, rồi so phiên bản (409 {@code CONCURRENT_UPDATE}); hợp đồng không {@code ACTIVE} hay {@code NOTICE_GIVEN} (R4): 409
     * {@code CONTRACT_NOT_ACTIVE}. Rồi khóa cơ sở và các bản tính (việc 10). Đồng hồ phải có (404), thuộc phòng của
     * hợp đồng (400 {@code METER_NOT_IN_UNIT}); ngày đọc từ 7 ngày trước ngày bắt đầu đến hôm nay (400
     * {@code VALIDATION_FAILED}). Lần đọc nhận phòng là mốc của lần đọc kỳ đầu tiên trên đồng hồ đó, nên nếu bản tính
     * phủ kỳ đó của một đồng hồ <b>đổi mốc</b> (thêm, sửa, bỏ) đã phát hành thì chỉ quản trị (nhân viên: 403
     * {@code FORBIDDEN}). Ghi xong: lượng dùng của các lần đọc kỳ được tính lại (kể cả kỳ đã chốt; bỏ mốc làm lượng
     * dùng của một lần đọc ở kỳ đã chốt thành null: 409 {@code MOVE_IN_READING_IN_USE}, không đổi gì) và bản tính phủ
     * kỳ đầu của các đồng hồ đổi mốc được tự tính lại (Q-30). Hợp đồng nhập (phán quyết R6 của kế hoạch 2e): chỉ
     * quản trị (nhân viên: 403 {@code FORBIDDEN}), bộ mới phải đủ mọi đồng hồ đang dùng (400
     * {@code OPENING_READING_REQUIRED}) và ngày đọc theo {@link #requireOpeningReadingDates} (400
     * {@code OPENING_READING_AFTER_PERIOD}).
     */
    @Transactional
    public MoveInReadingsResponse replaceMoveIn(UUID contractId, MoveInReadingsRequest request) {
        MoveInOutcome outcome = replaceMoveIn(contractId, request, null);
        return response(outcome.contract());
    }

    /** Kết quả {@link #replaceMoveIn(UUID, MoveInReadingsRequest, UUID)}: hợp đồng đã khóa và "có ghi gì không". */
    private record MoveInOutcome(Contract contract, boolean changed) {
    }

    /**
     * Bộ lần đọc nhận phòng do biên bản nhận phòng {@code handoverId} ghi (ngày đọc là ngày lập biên bản): đúng đường
     * và quy tắc của {@link #replaceMoveIn(UUID, MoveInReadingsRequest)} (cùng kiểm hợp đồng {@code ACTIVE} hay {@code NOTICE_GIVEN}, ngày đọc,
     * đồng hồ, cổng "đã phát hành", tính lại), chỉ khác là không so phiên bản hợp đồng (phiên bản biên bản đã được
     * kiểm) và ghi {@code handover_id} lên các lần đọc. Trả {@code true} nếu có ghi gì.
     */
    @Transactional
    public boolean replaceMoveInOfHandover(UUID contractId, UUID handoverId, LocalDate readingDate,
            List<HandoverReadingsRequest.Item> items) {
        List<MoveInReadingsRequest.Item> converted = items.stream()
                .map(i -> new MoveInReadingsRequest.Item(i.meterId(), i.value(), readingDate)).toList();
        return replaceMoveIn(contractId, new MoveInReadingsRequest(converted, null), handoverId).changed();
    }

    private MoveInOutcome replaceMoveIn(UUID contractId, MoveInReadingsRequest request, UUID handoverId) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        if (request.version() != null && contract.getVersion() != request.version()) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        // Phán quyết R4: hợp đồng đã báo trả vẫn nhập được (biên bản nhận phòng, hay chỉ số lúc nhận, có thể làm muộn).
        if (contract.getStatus() != ContractStatus.ACTIVE && contract.getStatus() != ContractStatus.NOTICE_GIVEN) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Chỉ nhập chỉ số nhận phòng cho hợp đồng đang có hiệu lực hoặc đã báo trả phòng");
        }
        // Phán quyết R6 của 2e: lần đọc nhận phòng của hợp đồng nhập là chỉ số mở đầu (trạng thái mở đầu, Q-39).
        if (contract.isImported() && !RecalculationService.currentUserIsAdmin()) {
            throw new DomainException(HttpStatus.FORBIDDEN, Problems.FORBIDDEN,
                    "Chỉ số mở đầu của hợp đồng nhập: chỉ quản trị sửa được");
        }
        // Khóa cơ sở và các bản tính trước khi đọc thêm gì (thứ tự khóa của mọi đường tính lại). Quy tắc phát hành xét
        // ở dưới, khi đã biết đồng hồ nào đổi mốc (lần gọi thứ hai không lấy khóa mới: cùng khóa, cùng thứ tự).
        recalculation.lockForPeriodData(contract, List.of());

        Map<UUID, MeterReading> existing = new HashMap<>();
        readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_IN)
                .forEach(r -> existing.put(r.getMeterId(), r));
        Map<UUID, MoveInReadingsRequest.Item> wanted = validate(contract, request, existing);
        Map<UUID, Meter> meterOf = new HashMap<>();
        meters.findAllById(existing.keySet()).forEach(m -> meterOf.put(m.getId(), m));

        // Bộ này chỉ quản lý đồng hồ đang dùng: lần đọc nhận phòng của đồng hồ đã ngừng không bao giờ bị xóa ở đây.
        List<MeterReading> removed = existing.values().stream()
                .filter(r -> !wanted.containsKey(r.getMeterId()))
                .filter(r -> meterOf.containsKey(r.getMeterId()) && meterOf.get(r.getMeterId()).isActive())
                .toList();
        Set<UUID> touched = new HashSet<>();
        removed.forEach(r -> touched.add(r.getMeterId()));
        for (MoveInReadingsRequest.Item item : wanted.values()) {
            MeterReading reading = existing.get(item.meterId());
            if (reading == null || reading.getValue() != item.value().longValueExact()
                    || !reading.getReadingDate().equals(item.readingDate())) {
                touched.add(item.meterId());
            }
        }
        if (touched.isEmpty()) {
            // Không đổi mốc nào; chỉ ghi nhận biên bản đã nhập các lần đọc này (không ảnh hưởng tiền).
            boolean linked = false;
            for (MoveInReadingsRequest.Item item : wanted.values()) {
                linked |= existing.get(item.meterId()).linkHandover(handoverId);
            }
            if (linked) {
                readings.flush();
            }
            return new MoveInOutcome(contract, linked);
        }
        // Mốc đổi chỉ ở các đồng hồ này: bản tính phủ kỳ đầu của chúng đã phát hành thì chỉ quản trị (nhân viên: 403).
        List<YearMonth> firstMonths = readings.firstPeriodMonthsOfMeters(contractId, touched).stream()
                .map(YearMonth::parse).toList();
        recalculation.lockForPeriodData(contract, firstMonths);

        // Lần đọc nhận phòng không được vượt lần đọc sau nó (lần đọc trả phòng khi chưa có kỳ nào), cũng không được bỏ
        // khi lần đọc trả phòng còn dựa vào nó. Đã có lần đọc kỳ thì refreshAfterMoveIn (dưới) giữ quy tắc đó.
        for (MoveInReadingsRequest.Item item : wanted.values()) {
            if (touched.contains(item.meterId())) {
                requireMoveInFitsMoveOut(contractId, item.meterId(), item.value().longValueExact());
            }
        }
        removed.forEach(r -> requireMoveInFitsMoveOut(contractId, r.getMeterId(), null));

        List<UUID> orphanPhotos = removedPhotos(removed);
        // Thứ tự khóa là tệp rồi lần đọc: khóa ảnh của các lần đọc sắp bỏ trước khi xóa chúng.
        files.lockForRemoval(orphanPhotos);
        removed.forEach(readings::delete);
        for (MoveInReadingsRequest.Item item : wanted.values()) {
            MeterReading reading = existing.get(item.meterId());
            long value = item.value().longValueExact();
            if (reading == null) {
                readings.save(MeterReading.moveIn(item.meterId(), contractId, value, item.readingDate(), handoverId));
            } else {
                reading.change(value, item.readingDate());
                reading.linkHandover(handoverId);
            }
        }
        readings.flush();
        // Mốc của kỳ đầu có thể đã đổi: tính lại lượng dùng, cờ của các lần đọc kỳ (R3; kỳ đã chốt cũng vậy, việc 10);
        // chỉ số kỳ nhỏ hơn mốc mới thì 400 READING_DECREASED; bỏ mốc làm lượng dùng của lần đọc ở kỳ đã chốt thành
        // null thì 409 MOVE_IN_READING_IN_USE; cả giao dịch hủy. Rồi tính lại bản tính phủ kỳ đầu.
        periodReadings.refreshAfterMoveIn(contractId);
        recalculation.afterPeriodDataChange(contract, firstMonths, List.of());
        // Bản ghi lần đọc đã xóa (khóa ngoại ảnh không còn vướng), giờ mới xóa ảnh của nó.
        orphanPhotos.forEach(files::deleteQuietly);
        return new MoveInOutcome(contract, true);
    }

    /**
     * Kiểm chỉ số mở đầu của hợp đồng nhập (8.1b, Q-33, Q-55), chưa ghi gì: mỗi đồng hồ một lần (400
     * {@code VALIDATION_FAILED}); đồng hồ phải có (404 {@code METER_NOT_FOUND}), thuộc phòng {@code unitId} và đang dùng
     * (400 {@code METER_NOT_IN_UNIT}); ngày đọc từ 7 ngày trước {@code startDate} đến hôm nay (400
     * {@code VALIDATION_FAILED}); mọi đồng hồ đang dùng của phòng phải có lần đọc (400 {@code OPENING_READING_REQUIRED},
     * nêu tên đồng hồ thiếu); ngày đọc không sau ngày đọc của kỳ đang mở sớm nhất mà hợp đồng phải đọc (400
     * {@code OPENING_READING_AFTER_PERIOD}, {@link #requireOpeningReadingDates}). Phòng không có đồng hồ: danh sách rỗng
     * là đủ. Ghi bằng {@link #recordOpeningReadings}. Gọi dưới khóa cơ sở.
     */
    public void validateOpeningReadings(UUID unitId, UUID propertyId, LocalDate startDate,
            List<MoveInReadingsRequest.Item> items) {
        LocalDate earliest = startDate.minusDays(MOVE_IN_DAYS_BEFORE_START);
        LocalDate today = LocalDate.now(clock);
        Set<UUID> seen = new HashSet<>();
        for (MoveInReadingsRequest.Item item : items) {
            if (!seen.add(item.meterId())) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                        "Mỗi đồng hồ chỉ được có một chỉ số mở đầu");
            }
            if (item.readingDate().isBefore(earliest) || item.readingDate().isAfter(today)) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED, "Ngày đọc phải từ "
                        + MOVE_IN_DAYS_BEFORE_START + " ngày trước ngày bắt đầu hợp đồng đến hôm nay");
            }
        }
        requireOpeningReadingDates(propertyId, startDate, items);
        Map<UUID, Meter> found = new HashMap<>();
        meters.findAllById(seen).forEach(m -> found.put(m.getId(), m));
        for (UUID meterId : seen) {
            Meter meter = found.get(meterId);
            if (meter == null) {
                throw new DomainException(HttpStatus.NOT_FOUND, "METER_NOT_FOUND", "Không tìm thấy đồng hồ");
            }
            if (!meter.getUnitId().equals(unitId) || !meter.isActive()) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "METER_NOT_IN_UNIT",
                        "Đồng hồ không thuộc phòng của hợp đồng, hoặc đã ngừng dùng");
            }
        }
        requireAllActiveMeters(unitId, seen);
    }

    /** Mọi đồng hồ đang dùng của phòng có trong {@code meterIds}; thiếu: 400 {@code OPENING_READING_REQUIRED}. */
    private void requireAllActiveMeters(UUID unitId, Set<UUID> meterIds) {
        for (Meter meter : activeMetersOf(unitId)) {
            if (!meterIds.contains(meter.getId())) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "OPENING_READING_REQUIRED",
                        "Thiếu chỉ số mở đầu của đồng hồ " + meter.getLabel() + " (" + meter.getType()
                                + "). Phòng có đồng hồ thì phải nhập chỉ số của lần đọc gần nhất kèm ngày đọc.");
            }
        }
    }

    /**
     * Phán quyết R4 của 2e (mặc định của nhóm xây, chờ chủ dự án duyệt): ngày đọc của chỉ số mở đầu không sau ngày đọc
     * của kỳ {@code OPEN} sớm nhất của cơ sở mà hợp đồng bắt đầu từ {@code startDate} phải đọc (ngày bắt đầu không sau
     * ngày đọc của kỳ). Đọc sau đó thì chỉ số thật của kỳ sẽ nhỏ hơn mốc và kỳ không chốt đúng được: 400
     * {@code OPENING_READING_AFTER_PERIOD}, nêu ngày đọc của kỳ. Sau ngày đọc của kỳ đã chốt thì được.
     */
    private void requireOpeningReadingDates(UUID propertyId, LocalDate startDate,
            List<MoveInReadingsRequest.Item> items) {
        requireOpeningReadingDates(propertyId, startDate, null, items);
    }

    /**
     * Như trên; với hợp đồng đã có ({@code contractId} khác null, sửa chỉ số mở đầu) hạn là ngày sớm hơn giữa ngày đọc
     * của kỳ mở đó và ngày đọc sớm nhất trong các lần đọc kỳ của chính hợp đồng (kỳ đã chốt cũng tính: lần đọc kỳ đó
     * lấy chỉ số mở đầu làm mốc; rà soát việc 3 của 2e, m1).
     */
    private void requireOpeningReadingDates(UUID propertyId, LocalDate startDate, UUID contractId,
            List<MoveInReadingsRequest.Item> items) {
        if (items.isEmpty()) {
            return;
        }
        Optional<LocalDate> open = periods.earliestOpenReadingDateFrom(propertyId, startDate);
        Optional<LocalDate> used = contractId == null ? Optional.empty()
                : readings.earliestPeriodReadingDate(contractId);
        Optional<LocalDate> deadline = open.isEmpty() ? used
                : used.isEmpty() ? open : Optional.of(used.get().isBefore(open.get()) ? used.get() : open.get());
        deadline.ifPresent(d -> {
            for (MoveInReadingsRequest.Item item : items) {
                if (item.readingDate().isAfter(d)) {
                    throw new DomainException(HttpStatus.BAD_REQUEST, "OPENING_READING_AFTER_PERIOD",
                            "Chỉ số mở đầu phải đọc không sau ngày đọc của kỳ đầu tiên mà hợp đồng phải đọc ("
                                    + DATE.format(d) + "): nhập chỉ số của lần đọc gần nhất trước ngày đó, chỉ"
                                    + " số ngày đọc của kỳ nhập ở màn kỳ.");
                }
            }
        });
    }

    /**
     * Ghi chỉ số mở đầu đã kiểm ({@link #validateOpeningReadings}) thành lần đọc nhận phòng ({@code MOVE_IN}, Q-55) của
     * hợp đồng nhập vừa tạo. Hợp đồng mới nên chưa có lần đọc kỳ hay bản tính nào: không cần tính lại.
     */
    public void recordOpeningReadings(UUID contractId, List<MoveInReadingsRequest.Item> items) {
        for (MoveInReadingsRequest.Item item : items) {
            readings.save(MeterReading.moveIn(item.meterId(), contractId, item.value().longValueExact(),
                    item.readingDate(), null));
        }
        readings.flush();
    }

    private static List<UUID> removedPhotos(List<MeterReading> removed) {
        return removed.stream().map(MeterReading::getPhotoFileId).filter(java.util.Objects::nonNull).toList();
    }

    /**
     * Mốc nhận phòng mới ({@code newValue}; null là bỏ lần đọc) so với lần đọc trả phòng của hợp đồng trên đồng hồ đó,
     * khi chưa có lần đọc kỳ nào ở giữa (có thì {@code ReadingService.refreshAfterMoveIn} giữ quy tắc). Chỉ số cao hơn
     * chỉ số lúc trả (với lần đọc trả phòng có thay đồng hồ: chỉ số cuối của đồng hồ cũ): 400 {@code READING_DECREASED};
     * bỏ mốc mà lần đọc trả phòng còn: 409 {@code MOVE_IN_READING_IN_USE}.
     */
    private void requireMoveInFitsMoveOut(UUID contractId, UUID meterId, Long newValue) {
        Optional<MeterReading> moveOut = moveOutReading(contractId, meterId);
        if (moveOut.isEmpty() || !readings.findLatestPeriodReading(contractId, meterId, Limit.of(1)).isEmpty()) {
            return;
        }
        if (newValue == null) {
            throw new DomainException(HttpStatus.CONFLICT, "MOVE_IN_READING_IN_USE",
                    "Đồng hồ này đã có chỉ số trả phòng, lần đọc nhận phòng là mốc của nó; không bỏ được.");
        }
        long ceiling = moveOut.get().isReplaced() ? moveOut.get().getOldFinalValue() : moveOut.get().getValue();
        if (newValue > ceiling) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "READING_DECREASED", "Chỉ số nhận phòng (" + newValue
                    + ") lớn hơn chỉ số trả phòng của đồng hồ này (" + ceiling + "). Sửa chỉ số trả phòng trước.");
        }
    }

    private MoveInReadingsResponse response(Contract contract) {
        List<MeterReadingResponse> result = readings.findByContractIdAndKind(contract.getId(), ReadingKind.MOVE_IN)
                .stream().map(MeterReadingResponse::of).toList();
        return new MoveInReadingsResponse(contract.getVersion(), result);
    }

    /**
     * Kiểm yêu cầu so với hợp đồng; trả các lần đọc muốn có của đồng hồ đang dùng, theo mã đồng hồ. Đồng hồ đã ngừng
     * của đúng phòng đó: nhận khi đúng như lần đọc nhận phòng đang lưu (không đổi gì, không có trong kết quả), khác đi
     * (hay chưa có) thì 400 {@code METER_NOT_IN_UNIT}.
     */
    private Map<UUID, MoveInReadingsRequest.Item> validate(Contract contract, MoveInReadingsRequest request,
            Map<UUID, MeterReading> existing) {
        LocalDate earliest = contract.getStartDate().minusDays(MOVE_IN_DAYS_BEFORE_START);
        LocalDate today = LocalDate.now(clock);
        Set<UUID> seen = new HashSet<>();
        Map<UUID, MoveInReadingsRequest.Item> wanted = new HashMap<>();
        for (MoveInReadingsRequest.Item item : request.readings()) {
            if (!seen.add(item.meterId())) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                        "Mỗi đồng hồ chỉ được có một lần đọc nhận phòng");
            }
            if (item.readingDate().isBefore(earliest) || item.readingDate().isAfter(today)) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED, "Ngày đọc phải từ "
                        + MOVE_IN_DAYS_BEFORE_START + " ngày trước ngày bắt đầu hợp đồng đến hôm nay");
            }
            wanted.put(item.meterId(), item);
        }
        Map<UUID, Meter> found = new HashMap<>();
        meters.findAllById(wanted.keySet()).forEach(m -> found.put(m.getId(), m));
        Map<UUID, MoveInReadingsRequest.Item> active = new HashMap<>();
        for (MoveInReadingsRequest.Item item : wanted.values()) {
            Meter meter = found.get(item.meterId());
            if (meter == null) {
                throw new DomainException(HttpStatus.NOT_FOUND, "METER_NOT_FOUND", "Không tìm thấy đồng hồ");
            }
            if (!meter.getUnitId().equals(contract.getUnitId())) {
                throw notInUnit();
            }
            if (meter.isActive()) {
                active.put(item.meterId(), item);
                continue;
            }
            MeterReading stored = existing.get(item.meterId());
            if (stored == null || stored.getValue() != item.value().longValueExact()
                    || !stored.getReadingDate().equals(item.readingDate())) {
                throw notInUnit();
            }
        }
        if (contract.isImported()) {
            // Phán quyết R6 của 2e: chỉ số mở đầu vẫn phải đủ mọi đồng hồ đang dùng, ngày đọc theo R4 (dưới khóa cơ sở).
            requireAllActiveMeters(contract.getUnitId(), active.keySet());
            requireOpeningReadingDates(contract.getPropertyId(), contract.getStartDate(), contract.getId(),
                    new ArrayList<>(active.values()));
        }
        return active;
    }

    private static DomainException notInUnit() {
        return new DomainException(HttpStatus.BAD_REQUEST, "METER_NOT_IN_UNIT",
                "Đồng hồ không thuộc phòng của hợp đồng, hoặc đã ngừng dùng (mốc của đồng hồ đã ngừng chỉ gửi lại đúng như"
                        + " đang lưu, không sửa được)");
    }

    /** Lần đọc lúc trả phòng của hợp đồng trên đồng hồ này (do biên bản trả phòng ghi); rỗng nếu chưa nhập. */
    @Transactional(readOnly = true)
    public Optional<MeterReading> moveOutReading(UUID contractId, UUID meterId) {
        return readings.findByMeterIdAndContractIdAndKind(meterId, contractId, ReadingKind.MOVE_OUT);
    }

    /**
     * Chỉ số của biên bản: lần đọc nhận phòng (biên bản nhận phòng) hoặc trả phòng (biên bản trả phòng) của hợp đồng,
     * theo loại đồng hồ rồi mã đồng hồ (cả của đồng hồ đã ngừng dùng).
     */
    @Transactional(readOnly = true)
    public List<HandoverReadingResponse> readingsOfHandover(UUID contractId, HandoverKind kind) {
        List<MeterReading> list = readings.findByContractIdAndKind(contractId,
                kind == HandoverKind.CHECK_IN ? ReadingKind.MOVE_IN : ReadingKind.MOVE_OUT);
        Map<UUID, Meter> meterOf = new HashMap<>();
        meters.findAllById(list.stream().map(MeterReading::getMeterId).toList()).forEach(m -> meterOf.put(m.getId(), m));
        return list.stream().map(r -> HandoverReadingResponse.of(meterOf.get(r.getMeterId()), r))
                .sorted(Comparator.comparing(HandoverReadingResponse::type)
                        .thenComparing(HandoverReadingResponse::meterId)).toList();
    }

    /** Đồng hồ đang dùng của phòng mà hợp đồng chưa có lần đọc trả phòng; rỗng khi đủ (hoặc phòng không có đồng hồ). */
    @Transactional(readOnly = true)
    public List<Meter> metersMissingMoveOut(UUID contractId, UUID unitId) {
        Set<UUID> done = new HashSet<>();
        readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_OUT).forEach(r -> done.add(r.getMeterId()));
        return activeMetersOf(unitId).stream().filter(m -> !done.contains(m.getId())).toList();
    }

    /**
     * Thay cả bộ lần đọc trả phòng của hợp đồng bằng bộ do biên bản trả phòng {@code handoverId} gửi (ngày đọc là
     * ngày lập biên bản). Chỉ đồng hồ <b>đang dùng</b> của phòng (đồng hồ khác hay đã ngừng: 400
     * {@code METER_NOT_IN_UNIT}); mỗi đồng hồ một lần (400 {@code VALIDATION_FAILED}); đồng hồ đang dùng không có trong
     * yêu cầu thì bỏ lần đọc (cùng ảnh của nó). Chỉ số không nhỏ hơn lần đọc gần nhất của hợp đồng trên đồng hồ đó (lần
     * đọc kỳ mới nhất, không có thì lần đọc nhận phòng) trừ khi thay đồng hồ giữa chừng, khi đó áp quy tắc của lần đọc
     * kỳ (chỉ số cuối đồng hồ cũ không nhỏ hơn mốc, chỉ số mới không nhỏ hơn chỉ số đầu): 400 {@code READING_DECREASED}.
     * Lượng dùng để trống (quyết toán tính đoạn cuối). Đúng như đang lưu thì không ghi gì. Trả {@code true} nếu có ghi.
     *
     * <p>Khóa (kế hoạch 2d, việc 7): người gọi đã khóa dòng biên bản; ở đây khóa dòng hợp đồng ({@code for update}, lần
     * nạp đầu của hợp đồng trong giao dịch), đúng thứ tự chung biên bản → hợp đồng. Nhờ vậy đường này chạy lần lượt với
     * đường chỉ số nhận phòng (khóa hợp đồng) và với chốt quyết toán: mốc nhận phòng đọc dưới khóa là mốc mới nhất, nên
     * không thể cùng lúc nâng mốc và hạ chỉ số trả phòng qua nhau. Hợp đồng không còn {@code NOTICE_GIVEN} (đã hủy báo
     * trả, đã chốt quyết toán): 409 {@code CONTRACT_NOT_NOTICE_GIVEN}.
     */
    @Transactional
    public boolean replaceMoveOutOfHandover(UUID contractId, UUID handoverId, LocalDate readingDate,
            List<HandoverReadingsRequest.Item> items) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        if (contract.getStatus() != ContractStatus.NOTICE_GIVEN) {
            throw new DomainException(HttpStatus.CONFLICT, MoveOutService.CONTRACT_NOT_NOTICE_GIVEN,
                    "Chỉ ghi chỉ số trả phòng cho hợp đồng đã báo trả phòng mà quyết toán chưa chốt");
        }
        Map<UUID, HandoverReadingsRequest.Item> wanted = new HashMap<>();
        for (HandoverReadingsRequest.Item item : items) {
            if (wanted.put(item.meterId(), item) != null) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                        "Mỗi đồng hồ chỉ được có một lần đọc trả phòng");
            }
        }
        Map<UUID, Meter> found = new HashMap<>();
        meters.findAllById(wanted.keySet()).forEach(m -> found.put(m.getId(), m));
        Map<UUID, Long[]> replacement = new HashMap<>();
        for (HandoverReadingsRequest.Item item : wanted.values()) {
            Meter meter = found.get(item.meterId());
            if (meter == null) {
                throw new DomainException(HttpStatus.NOT_FOUND, "METER_NOT_FOUND", "Không tìm thấy đồng hồ");
            }
            if (!meter.getUnitId().equals(contract.getUnitId()) || !meter.isActive()) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "METER_NOT_IN_UNIT",
                        "Chỉ nhập chỉ số trả phòng cho đồng hồ đang dùng của phòng trong hợp đồng");
            }
            boolean replaced = Boolean.TRUE.equals(item.replaced());
            if (replaced != (item.oldFinalValue() != null) || replaced != (item.newStartValue() != null)) {
                throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                        "Thay đồng hồ phải ghi cả chỉ số cuối của đồng hồ cũ và chỉ số đầu của đồng hồ mới; "
                                + "không thay thì không gửi hai chỉ số đó");
            }
            Long oldFinal = replaced ? item.oldFinalValue().longValueExact() : null;
            Long newStart = replaced ? item.newStartValue().longValueExact() : null;
            // Cùng quy tắc "không giảm" của lần đọc kỳ: chỉ kiểm, lượng dùng do quyết toán tính.
            ReadingService.usage(earlierBaseline(contractId, item.meterId()), item.value().longValueExact(), oldFinal,
                    newStart);
            replacement.put(item.meterId(), new Long[] {oldFinal, newStart});
        }

        Map<UUID, MeterReading> existing = new HashMap<>();
        readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_OUT).forEach(r -> existing.put(r.getMeterId(), r));
        Map<UUID, Meter> existingMeters = new HashMap<>();
        meters.findAllById(existing.keySet()).forEach(m -> existingMeters.put(m.getId(), m));
        // Bộ này chỉ quản lý đồng hồ đang dùng: lần đọc của đồng hồ đã ngừng không bị xóa ở đây.
        List<MeterReading> removed = existing.values().stream().filter(r -> !wanted.containsKey(r.getMeterId()))
                .filter(r -> existingMeters.get(r.getMeterId()).isActive()).toList();
        boolean changed = !removed.isEmpty();
        List<UUID> orphanPhotos = removedPhotos(removed);
        files.lockForRemoval(orphanPhotos);   // tệp rồi lần đọc, như ở replaceMoveIn
        removed.forEach(readings::delete);
        for (HandoverReadingsRequest.Item item : wanted.values()) {
            Long[] parts = replacement.get(item.meterId());
            MeterReading reading = existing.get(item.meterId());
            if (reading == null) {
                reading = MeterReading.moveOut(item.meterId(), contractId, handoverId);
                reading.record(item.value().longValueExact(), readingDate, parts[0], parts[1]);
                readings.save(reading);
                changed = true;
            } else {
                changed |= reading.record(item.value().longValueExact(), readingDate, parts[0], parts[1]);
                changed |= reading.linkHandover(handoverId);
            }
        }
        readings.flush();
        orphanPhotos.forEach(files::deleteQuietly);
        return changed;
    }

    /**
     * Bỏ mọi lần đọc trả phòng của hợp đồng cùng ảnh đồng hồ của chúng (hủy báo trả, phán quyết R10): lần báo trả sau
     * bắt đầu từ biên bản không có chỉ số cũ, nên không có chỉ số cũ nào thấp hơn mốc mới hay bị dùng nhầm. Người gọi
     * giữ khóa dòng hợp đồng; thứ tự khóa tệp rồi lần đọc như {@link #replaceMoveOutOfHandover}. Ảnh xóa sau khi xóa
     * lần đọc (khóa ngoại không vướng); kho lỗi thì cả giao dịch quay lại.
     */
    @Transactional
    public void removeMoveOutReadings(UUID contractId) {
        List<MeterReading> moveOuts = readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_OUT);
        if (moveOuts.isEmpty()) {
            return;
        }
        List<UUID> photos = removedPhotos(moveOuts);
        files.lockForRemoval(photos);
        moveOuts.forEach(readings::delete);
        readings.flush();
        photos.forEach(files::deleteQuietly);
    }

    /**
     * Ảnh đồng hồ của các lần đọc nhận phòng của hợp đồng (mã tệp), để người gọi khóa chung với các tệp khác trước khi
     * xóa ({@link #removeMoveInReadings}).
     */
    @Transactional(readOnly = true)
    public List<UUID> moveInPhotos(UUID contractId) {
        return removedPhotos(readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_IN));
    }

    /**
     * Bỏ mọi lần đọc nhận phòng của hợp đồng cùng ảnh đồng hồ của chúng (hủy hợp đồng nhập, kế hoạch 2e việc 4): như
     * {@link #removeMoveOutReadings}, khóa tệp rồi mới xóa lần đọc, ảnh xóa sau khi xóa lần đọc. Người gọi giữ khóa dòng
     * hợp đồng và đã kiểm hợp đồng chưa có bản tính nào. Lần đọc kỳ (nếu đã nhập ở kỳ đang mở) giữ nguyên: chúng thành
     * "của khách trước" với hợp đồng sau trên phòng.
     */
    @Transactional
    public void removeMoveInReadings(UUID contractId) {
        List<MeterReading> moveIns = readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_IN);
        if (moveIns.isEmpty()) {
            return;
        }
        List<UUID> photos = removedPhotos(moveIns);
        files.lockForRemoval(photos);
        moveIns.forEach(readings::delete);
        readings.flush();
        photos.forEach(files::deleteQuietly);
    }

    /** Lần đọc gần nhất của hợp đồng trên đồng hồ (kỳ mới nhất, không có thì nhận phòng): mốc thấp nhất của trả phòng. */
    private Optional<ReadingService.Baseline> earlierBaseline(UUID contractId, UUID meterId) {
        Optional<MeterReading> latest = readings.findLatestPeriodReading(contractId, meterId, Limit.of(1)).stream()
                .findFirst();
        if (latest.isEmpty()) {
            latest = moveInReading(contractId, meterId);
        }
        return latest.map(r -> new ReadingService.Baseline(r.getValue(), r.getReadingDate()));
    }

    /** Xin đường tải ảnh đồng hồ cho một lần đọc; ảnh báo xong sẽ thay ảnh cũ ({@link FileService}). */
    @Transactional
    public UploadTicketResponse requestPhoto(UUID readingId, String contentType, long sizeBytes) {
        return files.requestUpload(FileOwnerType.METER_READING, readingId, FileService.KIND_METER_PHOTO, null,
                contentType, sizeBytes);
    }

    private MeterReadingResponse latest(UUID meterId) {
        return readings.findFirstByMeterIdOrderByReadingDateDescCreatedAtDescIdDesc(meterId)
                .map(MeterReadingResponse::of).orElse(null);
    }

    private void requireUnit(UUID unitId) {
        if (units.findById(unitId).isEmpty()) {
            throw new DomainException(HttpStatus.NOT_FOUND, "UNIT_NOT_FOUND",
                    "Chưa có phòng này trong dữ liệu Cho thuê");
        }
    }
}
