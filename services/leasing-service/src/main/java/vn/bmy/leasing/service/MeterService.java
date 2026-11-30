package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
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

    /** Lần đọc làm mốc cho kỳ đầu của hợp đồng trên đồng hồ này; rỗng nếu chưa nhập. */
    @Transactional(readOnly = true)
    public Optional<MeterReading> moveInReading(UUID contractId, UUID meterId) {
        return readings.findByMeterIdAndContractIdAndKind(meterId, contractId, ReadingKind.MOVE_IN);
    }

    /**
     * Thay cả bộ lần đọc nhận phòng của hợp đồng: đồng hồ có trong yêu cầu thì thêm hoặc sửa, đồng hồ không có thì
     * bỏ lần đọc (cùng ảnh của nó). Nội dung đúng như đang lưu thì không ghi gì. Khóa dòng hợp đồng như mọi thao tác
     * sửa hợp đồng, rồi so phiên bản (409 {@code CONCURRENT_UPDATE}); hợp đồng không {@code ACTIVE}: 409
     * {@code CONTRACT_NOT_ACTIVE}. Rồi khóa cơ sở và các bản tính (việc 10): lần đọc nhận phòng là mốc của lần đọc kỳ
     * đầu tiên trên mỗi đồng hồ, nên nếu bản tính phủ kỳ đó đã phát hành thì chỉ quản trị sửa được (nhân viên: 403
     * {@code FORBIDDEN}). Đồng hồ phải đang dùng và thuộc phòng của hợp đồng (400 {@code METER_NOT_IN_UNIT}); ngày đọc
     * từ 7 ngày trước ngày bắt đầu đến hôm nay (400 {@code VALIDATION_FAILED}). Ghi xong: lượng dùng của các lần đọc kỳ
     * được tính lại (kể cả kỳ đã chốt) và bản tính phủ kỳ đầu được tự tính lại (Q-30).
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
        List<YearMonth> firstMonths = readings.firstPeriodMonths(contractId).stream().map(YearMonth::parse).toList();
        recalculation.lockForPeriodData(contract, firstMonths);

        Map<UUID, MoveInReadingsRequest.Item> wanted = validate(contract, request);

        Map<UUID, MeterReading> existing = new HashMap<>();
        readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_IN)
                .forEach(r -> existing.put(r.getMeterId(), r));
        List<UUID> orphanPhotos = new ArrayList<>();
        for (MeterReading reading : existing.values()) {
            if (!wanted.containsKey(reading.getMeterId())) {
                readings.delete(reading);
                if (reading.getPhotoFileId() != null) {
                    orphanPhotos.add(reading.getPhotoFileId());
                }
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
        // chỉ số kỳ nhỏ hơn mốc mới thì 400 READING_DECREASED và cả giao dịch hủy. Rồi tính lại bản tính phủ kỳ đầu.
        periodReadings.refreshAfterMoveIn(contractId);
        recalculation.afterPeriodDataChange(contract, firstMonths, List.of());
        // Bản ghi lần đọc đã xóa (khóa ngoại ảnh không còn vướng), giờ mới xóa ảnh của nó.
        orphanPhotos.forEach(files::deleteQuietly);

        List<MeterReadingResponse> result = readings.findByContractIdAndKind(contractId, ReadingKind.MOVE_IN).stream()
                .map(MeterReadingResponse::of).toList();
        return new MoveInReadingsResponse(contract.getVersion(), result);
    }

    /** Kiểm yêu cầu so với hợp đồng; trả các lần đọc muốn có, theo mã đồng hồ. */
    private Map<UUID, MoveInReadingsRequest.Item> validate(Contract contract, MoveInReadingsRequest request) {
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
        for (UUID meterId : wanted.keySet()) {
            Meter meter = found.get(meterId);
            if (meter == null) {
                throw new DomainException(HttpStatus.NOT_FOUND, "METER_NOT_FOUND", "Không tìm thấy đồng hồ");
            }
            if (!meter.getUnitId().equals(contract.getUnitId()) || !meter.isActive()) {
                throw new DomainException(HttpStatus.BAD_REQUEST, "METER_NOT_IN_UNIT",
                        "Đồng hồ không thuộc phòng của hợp đồng hoặc đã ngừng dùng");
            }
        }
        return wanted;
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
