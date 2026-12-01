package vn.bmy.leasing.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import vn.bmy.leasing.entity.ReceivableLine;
import vn.bmy.leasing.service.PeriodInput.MeterUsage;
import vn.bmy.leasing.service.PeriodInput.OneOff;
import vn.bmy.leasing.service.SettlementInput.ManualLine;
import vn.bmy.leasing.service.SettlementInput.PaidRent;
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
 *   <li>Gợi ý hoàn (Q-24, phán quyết R5): T > X thì số ngày X + 1…T và tổng theo từng dòng tiền thuê đã lưu của giá
 *       trên dòng × số ngày chưa ở của dòng ÷ số ngày của tháng tiền thuê, làm tròn từng dòng; ngày đã trả ngoài hệ
 *       thống của hợp đồng nhập theo giá hợp đồng, làm tròn mỗi tháng tiền thuê; không thành dòng.</li>
 *   <li>Điện nước (Q-16): mỗi {@link MeterUsage} một nhóm dòng, bậc thang riêng; đoạn cuối ({@code periodMonth} null)
 *       ghi nhãn "… đến ngày trả dd/MM/yyyy". Mỗi đồng hồ các đoạn phải nối nhau (phán quyết R5).</li>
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

        requireChained(in.utilities());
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

        long total = 0;
        for (ReceivableLine.Value line : lines) {
            total = Math.addExact(total, line.amountVnd());
        }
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
     * Q-24, phán quyết R5: ngày X + 1…T đã tính tiền mà không ở, định giá theo chính các dòng tiền thuê đã lưu: mỗi
     * dòng phần sau X là {@code prorate(giá trên dòng, số ngày sau X, số ngày của tháng tiền thuê)}, làm tròn một lần
     * mỗi dòng. Hợp đồng nhập (kế hoạch 2e, việc 3; Q-31): các ngày sau X đến mốc tiền thuê đã trả ngoài hệ thống
     * ({@link SettlementInput#rentPaidOutsideThrough()}) mà không dòng đã lưu nào phủ được định giá theo giá hợp đồng
     * tại đầu tháng tiền thuê chứa chúng (không trước ngày bắt đầu), chia theo số ngày của tháng tiền thuê, làm tròn
     * một lần mỗi tháng tiền thuê. Dòng đã lưu và phần trả ngoài hệ thống cộng lại phải phủ đúng X + 1…T, không thì
     * {@link IllegalStateException} (bên gom thiếu dòng: một chỗ hở thật).
     */
    private static RefundHint refundHint(SettlementInput in, RentCalendar calendar) {
        LocalDate paidThrough = in.rentCalculatedThrough();
        LocalDate moveOut = in.moveOutDate();
        if (paidThrough == null || !paidThrough.isAfter(moveOut)) {
            return null;
        }
        int unusedDays = 0;
        long suggested = 0;
        List<PaidRent> stored = new ArrayList<>();
        for (PaidRent line : in.paidRent()) {
            if (!line.to().isAfter(moveOut)) {
                continue;
            }
            stored.add(line);
            LocalDate from = line.from().isAfter(moveOut) ? line.from() : moveOut.plusDays(1);
            RentMonth month = calendar.monthContaining(from);
            int days = Proration.daysInclusive(from, line.to());
            suggested = Math.addExact(suggested, Proration.prorate(line.monthlyRentVnd(), days, month.days()));
            unusedDays += days;
        }
        LocalDate outside = in.rentPaidOutsideThrough();
        if (outside != null && outside.isAfter(moveOut)) {
            for (RentMonth month = calendar.monthContaining(moveOut.plusDays(1)); !month.from().isAfter(outside);
                    month = calendar.next(month)) {
                LocalDate from = month.from().isAfter(moveOut) ? month.from() : moveOut.plusDays(1);
                LocalDate to = month.to().isBefore(outside) ? month.to() : outside;
                int days = Proration.daysInclusive(from, to) - coveredDays(stored, from, to);
                if (days <= 0) {
                    continue;
                }
                LocalDate priceDate = month.from().isBefore(in.startDate()) ? in.startDate() : month.from();
                suggested = Math.addExact(suggested,
                        Proration.prorate(in.rentAt().applyAsLong(priceDate), days, month.days()));
                unusedDays += days;
            }
        }
        if (unusedDays != Proration.daysInclusive(moveOut.plusDays(1), paidThrough)) {
            throw new IllegalStateException("Các dòng tiền thuê đã lưu không phủ đúng " + moveOut.plusDays(1) + " – "
                    + paidThrough + " (" + unusedDays + " ngày)");
        }
        return new RefundHint(paidThrough, unusedDays, suggested);
    }

    /** Số ngày trong [{@code from}, {@code to}] mà các dòng đã lưu {@code lines} phủ. */
    private static int coveredDays(List<PaidRent> lines, LocalDate from, LocalDate to) {
        int days = 0;
        for (PaidRent line : lines) {
            LocalDate a = line.from().isAfter(from) ? line.from() : from;
            LocalDate b = line.to().isBefore(to) ? line.to() : to;
            if (!b.isBefore(a)) {
                days += Proration.daysInclusive(a, b);
            }
        }
        return days;
    }

    /**
     * Phán quyết R5: mỗi đồng hồ, các đoạn theo thứ tự đưa vào phải nối nhau (chỉ số đầu bằng chỉ số cuối của đoạn
     * trước, kể cả khi thay đồng hồ vì cả hai đều là chỉ số của đồng hồ đang lắp), kỳ tăng dần, tối đa một đoạn cuối
     * ({@code periodMonth} null) và nó đứng sau cùng. Sai: {@link IllegalStateException} (một lượng dùng bị tính hai
     * lần hay bỏ sót). Chỗ dựa cuối: bên gom ({@link SettlementInputAssembler}) đã kiểm bằng {@link #chainProblem} và
     * đưa lỗi thành điều kiện chặn {@code READING_CHAIN_BROKEN} (phán quyết R6).
     */
    private static void requireChained(List<MeterUsage> utilities) {
        chainProblem(utilities).ifPresent(p -> {
            throw new IllegalStateException(p.detail());
        });
    }

    /** Chỗ đứt đầu tiên của chuỗi đoạn điện nước: đồng hồ, loại đồng hồ, chỉ số cuối đoạn trước, chỉ số đầu đoạn sau. */
    public record ChainProblem(UUID meterId, vn.bmy.leasing.entity.MeterType meterType, long previousTo,
                               long nextFrom, String detail) {
    }

    /** Kiểm như {@link #requireChained} mà không ném: rỗng là chuỗi liền (phán quyết R5, R6). */
    public static java.util.Optional<ChainProblem> chainProblem(List<MeterUsage> utilities) {
        Map<UUID, MeterUsage> previous = new HashMap<>();
        for (MeterUsage usage : utilities) {
            MeterUsage before = previous.put(usage.meterId(), usage);
            if (before == null) {
                continue;
            }
            String detail = null;
            if (before.periodMonth() == null) {
                detail = "Đồng hồ " + usage.meterId() + " có đoạn sau đoạn cuối";
            } else if (usage.periodMonth() != null && !usage.periodMonth().isAfter(before.periodMonth())) {
                detail = "Đồng hồ " + usage.meterId() + " có kỳ không tăng dần: " + before.periodMonth() + ", "
                        + usage.periodMonth();
            } else if (usage.readingFrom() != before.readingTo()) {
                detail = "Đồng hồ " + usage.meterId() + " có đoạn không nối nhau: " + before.readingTo() + " → "
                        + usage.readingFrom();
            }
            if (detail != null) {
                return java.util.Optional.of(new ChainProblem(usage.meterId(), usage.type(), before.readingTo(),
                        usage.readingFrom(), detail));
            }
        }
        return java.util.Optional.empty();
    }
}
