package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.service.PeriodInput.MeterUsage;
import vn.bmy.leasing.service.PeriodInput.OneOff;
import vn.bmy.leasing.service.SettlementInput.ManualLine;
import vn.bmy.leasing.service.SettlementResult.RefundHint;

/**
 * Quyết toán trả phòng của một hợp đồng (Q-16, Q-24, Q-28, Q-29), lớp thuần: không Spring, không cơ sở dữ liệu. Một
 * quy tắc cho cả trả trước lẫn trả sau. Dùng lại các phần của {@link PeriodCalculator} (dòng tiền thuê, nhóm điện
 * nước, phí tháng) nên cách chia ngày, làm tròn và diễn giải giống hệt hóa đơn kỳ.
 *
 * <ol>
 *   <li>Tiền thuê: từ T + 1 (chưa có T: ngày bắt đầu) đến ngày ra X, mỗi tháng tiền thuê một dòng, giá tại ngày đầu
 *       dòng, chia theo số ngày của tháng tiền thuê khi không trọn. X sau ngày kết thúc vẫn tính đến X (Q-26). T ≥ X:
 *       không dòng nào.</li>
 *   <li>Gợi ý hoàn (Q-24): T > X thì số ngày X + 1…T và tổng theo từng tháng tiền thuê của giá tháng × số ngày chưa
 *       ở ÷ số ngày của tháng, làm tròn từng tháng; không thành dòng.</li>
 *   <li>Điện nước (Q-16): mỗi {@link MeterUsage} một nhóm dòng, bậc thang riêng; đoạn cuối ({@code periodMonth} null)
 *       ghi nhãn "… đến ngày trả dd/MM/yyyy".</li>
 *   <li>Phí tháng: từ sau con trỏ phí đến tháng chứa X, chia ngày theo phần tháng trong [ngày bắt đầu, X]; đơn giá
 *       tại X cho tháng chứa X, tại ngày cuối tháng cho tháng thu bù.</li>
 *   <li>Khoản phát sinh chưa lên hóa đơn, rồi dòng nhập tay theo thứ tự nhập.</li>
 * </ol>
 */
public final class SettlementCalculator {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MM/yyyy");

    private SettlementCalculator() {
    }

    public static SettlementResult calculate(SettlementInput in) {
        RentCalendar calendar = new RentCalendar(in.schedule(), in.startDate());
        LocalDate moveOut = in.moveOutDate();
        List<ReceivableLine.Value> lines = new ArrayList<>();

        LocalDate rentThrough = rent(in, calendar, lines);
        for (MeterUsage usage : in.utilities()) {
            String label = usage.periodMonth() == null
                    ? usage.feeName() + " đến ngày trả " + DATE.format(moveOut)
                    : usage.feeName() + " kỳ " + MONTH.format(usage.periodMonth());
            PeriodCalculator.utility(usage, label, lines);
        }
        YearMonth moveOutMonth = YearMonth.from(moveOut);
        PeriodCalculator.fees(in.startDate(), moveOut, in.feesChargedThrough(), moveOutMonth, moveOut, in.heads(),
                in.monthlyFees(), lines);
        for (OneOff oneOff : in.oneOffs()) {
            lines.add(PeriodCalculator.amountLine(oneOff.type(), oneOff.description(), oneOff.amountVnd()));
        }
        for (ManualLine manual : in.manualLines()) {
            lines.add(PeriodCalculator.amountLine(manual.type(), manual.description(), manual.amountVnd()));
        }

        long total = lines.stream().mapToLong(ReceivableLine.Value::amountVnd).sum();
        // Con trỏ phí không bao giờ lùi, như hóa đơn kỳ.
        YearMonth feesThrough = in.feesChargedThrough() != null && in.feesChargedThrough().isAfter(moveOutMonth)
                ? in.feesChargedThrough() : moveOutMonth;
        return new SettlementResult(lines, total, rentThrough, feesThrough, refundHint(in, calendar));
    }

    /** Các dòng tiền thuê T + 1…X; trả T mới (không có dòng: T cũ). */
    private static LocalDate rent(SettlementInput in, RentCalendar calendar, List<ReceivableLine.Value> lines) {
        LocalDate through = in.rentCalculatedThrough();
        LocalDate from = through == null ? in.startDate() : through.plusDays(1);
        while (!from.isAfter(in.moveOutDate())) {
            RentMonth month = calendar.monthContaining(from);
            LocalDate to = in.moveOutDate().isBefore(month.to()) ? in.moveOutDate() : month.to();
            lines.add(PeriodCalculator.rentLine(month, from, to, in.rentAt()));
            through = to;
            from = to.plusDays(1);
        }
        return through;
    }

    /**
     * Q-24: ngày X + 1…T đã tính tiền mà không ở. Giá của mỗi tháng tiền thuê là giá tại ngày đầu dòng tiền thuê của
     * tháng đó (ngày đầu tháng, hoặc ngày bắt đầu hợp đồng ở tháng đầu), đúng giá đã thu.
     */
    private static RefundHint refundHint(SettlementInput in, RentCalendar calendar) {
        LocalDate paidThrough = in.rentCalculatedThrough();
        if (paidThrough == null || !paidThrough.isAfter(in.moveOutDate())) {
            return null;
        }
        int unusedDays = 0;
        long suggested = 0;
        LocalDate from = in.moveOutDate().plusDays(1);
        while (!from.isAfter(paidThrough)) {
            RentMonth month = calendar.monthContaining(from);
            LocalDate to = paidThrough.isBefore(month.to()) ? paidThrough : month.to();
            LocalDate billedFrom = in.startDate().isAfter(month.from()) ? in.startDate() : month.from();
            int days = Proration.daysInclusive(from, to);
            suggested = Math.addExact(suggested,
                    Proration.prorate(in.rentAt().applyAsLong(billedFrom), days, month.days()));
            unusedDays += days;
            from = to.plusDays(1);
        }
        return new RefundHint(paidThrough, unusedDays, suggested);
    }
}
