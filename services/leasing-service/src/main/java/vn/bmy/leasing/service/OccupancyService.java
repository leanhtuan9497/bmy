package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.AvailabilityResponse;
import vn.bmy.leasing.dto.OccupancyEntryResponse;
import vn.bmy.leasing.dto.UnitOccupancyResponse;
import vn.bmy.leasing.repository.OccupancyQueryRepository;
import vn.bmy.leasing.repository.OccupancyQueryRepository.Span;
import vn.bmy.leasing.repository.OccupancyQueryRepository.UnitRow;
import vn.bmy.leasing.repository.UnitCopyRepository;

/** Lịch phòng chỉ đọc: dòng lịch của một phòng, của cả cơ sở, và phòng có trống không. Nháp không có dòng lịch. */
@Service
@Transactional(readOnly = true)
public class OccupancyService {

    /** Khoảng hỏi lịch tối đa, tính bằng tháng. */
    static final int MAX_RANGE_MONTHS = 24;

    private final OccupancyQueryRepository queries;
    private final UnitCopyRepository units;
    private final PropertyCopyService properties;

    public OccupancyService(OccupancyQueryRepository queries, UnitCopyRepository units,
            PropertyCopyService properties) {
        this.queries = queries;
        this.units = units;
        this.properties = properties;
    }

    /** {@code from}, {@code to} bao gồm cả hai đầu. */
    public List<OccupancyEntryResponse> ofUnit(UUID unitId, LocalDate from, LocalDate to) {
        checkRange(from, to);
        requireUnit(unitId);
        return queries.forUnit(unitId, from, to);
    }

    /** Mọi phòng đang dùng của cơ sở theo mã phòng, kể cả phòng không có dòng nào; phòng ngừng dùng không liệt kê. */
    public List<UnitOccupancyResponse> ofProperty(UUID propertyId, LocalDate from, LocalDate to) {
        checkRange(from, to);
        properties.requireProperty(propertyId);
        List<UnitRow> rows = queries.activeUnitsOfProperty(propertyId);
        Map<UUID, List<OccupancyEntryResponse>> byUnit = new LinkedHashMap<>();
        rows.forEach(u -> byUnit.put(u.id(), new ArrayList<>()));
        queries.forProperty(propertyId, from, to).forEach(e -> byUnit.get(e.unitId()).add(e.entry()));
        return rows.stream()
                .map(u -> new UnitOccupancyResponse(u.id(), u.code(), u.name(), byUnit.get(u.id()))).toList();
    }

    /**
     * Phòng có trống trong {@code [from, to]} không ({@code to} null là không thời hạn). {@code conflicts} là các dòng
     * lịch chồng khoảng hỏi. {@code freeFrom} là ngày đầu tiên không nhỏ hơn {@code from} mà không dòng lịch nào phủ;
     * null khi một dòng không thời hạn phủ tới vô cùng. Không giới hạn 24 tháng (khoảng hỏi có thể không thời hạn).
     */
    public AvailabilityResponse availability(UUID unitId, LocalDate from, LocalDate to) {
        if (to != null && from.isAfter(to)) {
            throw invalidRange();
        }
        requireUnit(unitId);
        // Các dòng không chồng nhau, theo ngày bắt đầu: đi một lượt, đẩy "con trỏ" qua từng dòng liền kề.
        List<AvailabilityResponse.Conflict> conflicts = new ArrayList<>();
        LocalDate cursor = from;
        boolean unbounded = false;
        for (Span span : queries.spansFrom(unitId, from)) {
            if (to == null || !span.from().isAfter(to)) {
                conflicts.add(new AvailabilityResponse.Conflict(span.from(), span.to()));
            }
            if (!unbounded && !span.from().isAfter(cursor)) {
                if (span.to() == null) {
                    unbounded = true;
                } else if (!span.to().isBefore(cursor)) {
                    cursor = span.to().plusDays(1);
                }
            }
        }
        return new AvailabilityResponse(conflicts.isEmpty(), conflicts, unbounded ? null : cursor);
    }

    private void requireUnit(UUID unitId) {
        if (units.findById(unitId).isEmpty()) {
            throw new DomainException(HttpStatus.NOT_FOUND, "UNIT_NOT_FOUND",
                    "Chưa có phòng này trong dữ liệu Cho thuê");
        }
    }

    private static void checkRange(LocalDate from, LocalDate to) {
        if (from.isAfter(to)) {
            throw invalidRange();
        }
        if (to.isAfter(from.plusMonths(MAX_RANGE_MONTHS))) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "RANGE_TOO_LONG",
                    "Chỉ hỏi lịch tối đa " + MAX_RANGE_MONTHS + " tháng một lần");
        }
    }

    private static DomainException invalidRange() {
        return new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
    }
}
