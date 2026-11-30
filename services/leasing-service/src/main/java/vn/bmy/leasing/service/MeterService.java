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
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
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
import vn.bmy.leasing.entity.Meter;
import vn.bmy.leasing.entity.MeterReading;
import vn.bmy.leasing.entity.ReadingKind;
import vn.bmy.leasing.exception.Constraints;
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
    private final Clock clock;

    public MeterService(MeterRepository meters, MeterReadingRepository readings, ContractRepository contracts,
            UnitCopyRepository units, FileService files, ReadingService periodReadings,
            RecalculationService recalculation, Clock clock) {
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
     * hợp đồng, rồi so phiên bản (409 {@code CONCURRENT_UPDATE}); hợp đồng không {@code ACTIVE}: 409
     * {@code CONTRACT_NOT_ACTIVE}. Rồi khóa cơ sở và các bản tính (việc 10). Đồng hồ phải có (404), thuộc phòng của
     * hợp đồng (400 {@code METER_NOT_IN_UNIT}); ngày đọc từ 7 ngày trước ngày bắt đầu đến hôm nay (400
     * {@code VALIDATION_FAILED}). Lần đọc nhận phòng là mốc của lần đọc kỳ đầu tiên trên đồng hồ đó, nên nếu bản tính
     * phủ kỳ đó của một đồng hồ <b>đổi mốc</b> (thêm, sửa, bỏ) đã phát hành thì chỉ quản trị (nhân viên: 403
     * {@code FORBIDDEN}). Ghi xong: lượng dùng của các lần đọc kỳ được tính lại (kể cả kỳ đã chốt; bỏ mốc làm lượng
     * dùng của một lần đọc ở kỳ đã chốt thành null: 409 {@code MOVE_IN_READING_IN_USE}, không đổi gì) và bản tính phủ
     * kỳ đầu của các đồng hồ đổi mốc được tự tính lại (Q-30).
     */
    @Transactional
    public MoveInReadingsResponse replaceMoveIn(UUID contractId, MoveInReadingsRequest request) {
        Contract contract = contracts.findForUpdate(contractId).orElseThrow(() -> new DomainException(
                HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng"));
        if (contract.getVersion() != request.version()) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (contract.getStatus() != ContractStatus.ACTIVE) {
            throw new DomainException(HttpStatus.CONFLICT, "CONTRACT_NOT_ACTIVE",
                    "Chỉ nhập chỉ số nhận phòng cho hợp đồng đang có hiệu lực");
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
            return response(contract);
        }
        // Mốc đổi chỉ ở các đồng hồ này: bản tính phủ kỳ đầu của chúng đã phát hành thì chỉ quản trị (nhân viên: 403).
        List<YearMonth> firstMonths = readings.firstPeriodMonthsOfMeters(contractId, touched).stream()
                .map(YearMonth::parse).toList();
        recalculation.lockForPeriodData(contract, firstMonths);

        List<UUID> orphanPhotos = new ArrayList<>();
        for (MeterReading reading : removed) {
            readings.delete(reading);
            if (reading.getPhotoFileId() != null) {
                orphanPhotos.add(reading.getPhotoFileId());
            }
        }
        for (MoveInReadingsRequest.Item item : wanted.values()) {
            MeterReading reading = existing.get(item.meterId());
            long value = item.value().longValueExact();
            if (reading == null) {
                readings.save(MeterReading.moveIn(item.meterId(), contractId, value, item.readingDate()));
            } else {
                reading.change(value, item.readingDate());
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
        return response(contract);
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
        return active;
    }

    private static DomainException notInUnit() {
        return new DomainException(HttpStatus.BAD_REQUEST, "METER_NOT_IN_UNIT",
                "Đồng hồ không thuộc phòng của hợp đồng, hoặc đã ngừng dùng (mốc của đồng hồ đã ngừng chỉ gửi lại đúng như"
                        + " đang lưu, không sửa được)");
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
