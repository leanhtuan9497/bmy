package vn.bmy.leasing.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import vn.bmy.leasing.dto.OccupancyEntryResponse;

/**
 * Đọc lịch chiếm chỗ bằng toán tử khoảng của PostgreSQL ({@code &&}), không tải cả bảng. Khoảng lưu
 * {@code [start, end + 1)}; ở đây đổi về ngày cuối bao gồm ({@code upper - 1}), không thời hạn thì {@code to} là null.
 */
@Repository
public class OccupancyQueryRepository {

    /** Một dòng lịch dạng ngày bao gồm cả hai đầu. */
    public record Span(LocalDate from, LocalDate to) {
    }

    public record UnitRow(UUID id, String code, String name) {
    }

    public record UnitEntry(UUID unitId, OccupancyEntryResponse entry) {
    }

    private static final String ENTRY_COLUMNS = """
            o.source_type, o.source_id, lower(o.during) as from_date,
            case when upper(o.during) = 'infinity' then null else upper(o.during) - 1 end as to_date,
            t.full_name as tenant_name, c.status as status
            """;

    private static final String ENTRY_FROM = """
            from occupancy o
            left join contract c on o.source_type = 'CONTRACT' and c.id = o.source_id
            left join tenant t on t.id = c.tenant_id
            """;

    private final JdbcTemplate jdbc;

    public OccupancyQueryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Dòng lịch của một phòng chồng {@code [from, to]} (to bao gồm), theo ngày bắt đầu. */
    public List<OccupancyEntryResponse> forUnit(UUID unitId, LocalDate from, LocalDate to) {
        return jdbc.query("select " + ENTRY_COLUMNS + ENTRY_FROM
                + "where o.unit_id = ? and o.during && daterange(?, ?) order by lower(o.during)",
                OccupancyQueryRepository::entry, unitId, from, to.plusDays(1));
    }

    /** Các phòng đang dùng của cơ sở, theo mã phòng. */
    public List<UnitRow> activeUnitsOfProperty(UUID propertyId) {
        return jdbc.query("select id, code, name from unit_copy where property_id = ? and active order by code, id",
                (rs, n) -> new UnitRow(rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("name")),
                propertyId);
    }

    /** Dòng lịch của mọi phòng đang dùng của cơ sở chồng {@code [from, to]}, kèm {@code unit_id}. */
    public List<UnitEntry> forProperty(UUID propertyId, LocalDate from, LocalDate to) {
        return jdbc.query("select o.unit_id, " + ENTRY_COLUMNS + ENTRY_FROM
                + "join unit_copy u on u.id = o.unit_id where u.property_id = ? and u.active "
                + "and o.during && daterange(?, ?) order by lower(o.during)",
                (rs, n) -> new UnitEntry(rs.getObject("unit_id", UUID.class), entry(rs, n)),
                propertyId, from, to.plusDays(1));
    }

    /** Dòng của phòng kết thúc từ {@code from} trở đi (kể cả không thời hạn), theo ngày bắt đầu. */
    public List<Span> spansFrom(UUID unitId, LocalDate from) {
        return jdbc.query("""
                select lower(during) as from_date,
                       case when upper(during) = 'infinity' then null else upper(during) - 1 end as to_date
                from occupancy where unit_id = ? and during && daterange(?, null) order by lower(during)""",
                (rs, n) -> new Span(rs.getObject("from_date", LocalDate.class),
                        rs.getObject("to_date", LocalDate.class)),
                unitId, from);
    }

    private static OccupancyEntryResponse entry(ResultSet rs, int rowNum) throws SQLException {
        return new OccupancyEntryResponse(rs.getString("source_type"), rs.getObject("source_id", UUID.class),
                rs.getObject("from_date", LocalDate.class), rs.getObject("to_date", LocalDate.class),
                rs.getString("tenant_name"), rs.getString("status"));
    }
}
