package vn.bmy.leasing.repository;

import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import vn.bmy.leasing.dto.PeriodSummaryResponse.ReadingProgress;
import vn.bmy.leasing.dto.PeriodSummaryResponse.ReceivableTotals;
import vn.bmy.leasing.dto.PeriodSummaryResponse.TypeTotal;

/** Các tổng của màn Chốt kỳ, cộng ngay trong SQL, không tải từng bản tính. */
@Repository
public class PeriodSummaryRepository {

    private final JdbcTemplate jdbc;

    public PeriodSummaryRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Bản tính kỳ ({@code kind = PERIOD}) chưa hủy: số lượng, tổng, số đã phát hành đúng lần tính, số chờ tính lại. */
    public ReceivableTotals receivableTotals(UUID periodId) {
        return jdbc.queryForObject("""
                select count(*) as cnt, coalesce(sum(total_vnd), 0) as total,
                       count(*) filter (where invoice_status = 'ISSUED' and issued_calc_no = calc_no) as issued,
                       count(*) filter (where needs_recalc) as recalc
                from receivable where period_id = ? and kind = 'PERIOD' and not voided""",
                (rs, n) -> new ReceivableTotals(rs.getInt("cnt"), rs.getLong("total"), rs.getInt("issued"),
                        rs.getInt("recalc")), periodId);
    }

    /** Tổng các dòng của những bản tính trên theo loại dòng (chỉ loại có mặt, chưa sắp thứ tự). */
    public List<TypeTotal> totalsByType(UUID periodId) {
        return jdbc.query("""
                select l.type, sum(l.amount_vnd) as total
                from receivable_line l join receivable r on r.id = l.receivable_id
                where r.period_id = ? and r.kind = 'PERIOD' and not r.voided
                group by l.type""",
                (rs, n) -> new TypeTotal(rs.getString("type"), rs.getLong("total")), periodId);
    }

    /** Tiến độ của kỳ đã chốt, theo các lần đọc đã lưu: kỳ chốt được khi đã đủ chỉ số nên số phải đọc bằng số đã đọc. */
    public ReadingProgress storedReadingProgress(UUID periodId) {
        return jdbc.queryForObject("""
                select count(*) as entered,
                       count(*) filter (where anomaly and anomaly_confirmed_by is null) as unconfirmed
                from meter_reading where period_id = ? and kind = 'PERIOD'""",
                (rs, n) -> new ReadingProgress(rs.getInt("entered"), rs.getInt("entered"),
                        rs.getInt("unconfirmed")), periodId);
    }
}
