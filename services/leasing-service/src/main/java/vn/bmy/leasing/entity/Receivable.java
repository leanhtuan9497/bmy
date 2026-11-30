package vn.bmy.leasing.entity;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import vn.bmy.common.audit.Auditable;

/**
 * Bản tính khoản phải thu (Q-06): mã cố định cho mỗi bộ (hợp đồng, loại, kỳ), sinh một lần; mỗi lần tính lại tăng
 * {@code calcNo}, số này là {@code aggregateVersion} của {@code ReceivableCalculated}. Giữ lịch đã dùng lúc tính
 * (Q-08, Q-30) và các dòng của lần tính hiện hành.
 */
@Entity
@Table(name = "receivable")
public class Receivable extends Auditable {

    @Id
    private UUID id;

    @Column(name = "contract_id", nullable = false, updatable = false)
    private UUID contractId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ReceivableKind kind;

    @Column(name = "period_id", updatable = false)
    private UUID periodId;

    @Column(name = "calc_no", nullable = false)
    private int calcNo;

    @Column(name = "issue_date", nullable = false)
    private LocalDate issueDate;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "issue_immediately", nullable = false)
    private boolean issueImmediately;

    @Column(nullable = false)
    private boolean voided;

    @Embedded
    private PaymentScheduleColumns schedule;

    @Column(name = "total_vnd", nullable = false)
    private long totalVnd;

    /** Bản tính kỳ: T đưa vào bộ tính (phán quyết R1); null nếu lúc đó chưa tính tiền thuê nào. */
    @Column(name = "rent_through_before", updatable = false)
    private LocalDate rentThroughBefore;

    /** Bản tính kỳ: con trỏ phí đưa vào bộ tính (dạng {@code 2026-10}, phán quyết R1); null nếu chưa tính phí nào. */
    @Column(name = "fees_through_before", updatable = false)
    private String feesThroughBefore;

    /**
     * Quyết toán: kỳ của bản tính {@code PERIOD} mới nhất lúc chốt (dạng {@code 2026-10}; kế hoạch 2d, việc 7); null nếu
     * lúc đó chưa có kỳ nào lên hóa đơn. Điện nước của các kỳ đã chốt sau kỳ này lên quyết toán.
     */
    @Column(name = "periods_billed_through_before", updatable = false)
    private String periodsBilledThroughBefore;

    /** Trạng thái hóa đơn Tài chính báo (DRAFT, ISSUED, VOIDED); chỉ bên nghe sự kiện ghi, JPA không ghi. */
    @Column(name = "invoice_status", insertable = false, updatable = false)
    private String invoiceStatus;

    /** {@code calc_no} của lần tính mà hóa đơn nói tới; chỉ bên nghe sự kiện ghi, JPA không ghi. */
    @Column(name = "issued_calc_no", insertable = false, updatable = false)
    private Integer issuedCalcNo;

    /** {@code aggregateVersion} của sự kiện hóa đơn đã ghi gần nhất (xếp các sự kiện cùng calcNo); JPA không ghi. */
    @Column(name = "invoice_version", insertable = false, updatable = false)
    private Long invoiceVersion;

    /** Dữ liệu phụ thuộc đã đổi mà bản tính chưa được tính lại (Q-30); tính lại thì tắt. */
    @Column(name = "needs_recalc", nullable = false)
    private boolean needsRecalc;

    /** Lý do của lần tính lại gần nhất; null ở lần tính đầu và khi tính lại không kèm lý do. */
    @Column(name = "last_reason")
    private String lastReason;

    @OneToMany(mappedBy = "receivable", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<ReceivableLine> lines = new ArrayList<>();

    protected Receivable() {
    }

    /**
     * Lần tính đầu ({@code calcNo} 1) của bản tính mới. {@code totalVnd} là tổng {@code amountVnd} của các dòng.
     *
     * @param periodId chỉ có với {@link ReceivableKind#PERIOD}
     */
    public Receivable(UUID contractId, ReceivableKind kind, UUID periodId, LocalDate issueDate, LocalDate dueDate,
            boolean issueImmediately, PaymentSchedule schedule, List<ReceivableLine.Value> lines) {
        this.id = UUID.randomUUID();
        this.contractId = contractId;
        this.kind = kind;
        this.periodId = periodId;
        this.calcNo = 1;
        this.issueDate = issueDate;
        this.dueDate = dueDate;
        this.issueImmediately = issueImmediately;
        this.schedule = new PaymentScheduleColumns(schedule);
        for (int i = 0; i < lines.size(); i++) {
            this.lines.add(new ReceivableLine(this, i, lines.get(i)));
        }
        this.totalVnd = total(lines);
    }

    private static long total(List<ReceivableLine.Value> lines) {
        long sum = 0;
        for (ReceivableLine.Value line : lines) {
            sum = Math.addExact(sum, line.amountVnd());
        }
        return sum;
    }

    /** Lần tính rỗng làm bản tính thành "hủy" (Q-30, Q-51), trừ quyết toán: nó luôn còn, tổng 0 (Q-36). */
    private boolean voidsWhenEmpty() {
        return kind != ReceivableKind.SETTLEMENT;
    }

    /**
     * Lần tính đầu của bản tính kỳ ({@link ReceivableKind#PERIOD}, chưa phát hành ngay, Q-05), kèm hai con trỏ mà
     * phép tính bắt đầu từ đó (phán quyết R1), để tính lại chạy lại đúng phép tính.
     */
    public static Receivable period(UUID contractId, UUID periodId, LocalDate issueDate, LocalDate dueDate,
            PaymentSchedule schedule, List<ReceivableLine.Value> lines, LocalDate rentThroughBefore,
            YearMonth feesThroughBefore) {
        Receivable r = new Receivable(contractId, ReceivableKind.PERIOD, periodId, issueDate, dueDate, false, schedule,
                lines);
        r.rentThroughBefore = rentThroughBefore;
        r.feesThroughBefore = feesThroughBefore == null ? null : feesThroughBefore.toString();
        return r;
    }

    /**
     * Lần tính đầu của quyết toán ({@link ReceivableKind#SETTLEMENT}; kế hoạch 2d, việc 7; Q-36): không kỳ, phát hành
     * ngay, ngày phát hành = hạn đóng = {@code date}; có cả khi không dòng nào (ngoại lệ của Q-51), không bao giờ "hủy".
     * Giữ ba con trỏ mà phép tính bắt đầu từ đó, để tính lại chạy lại đúng phép tính.
     */
    public static Receivable settlement(UUID contractId, LocalDate date, PaymentSchedule schedule,
            List<ReceivableLine.Value> lines, LocalDate rentThroughBefore, YearMonth feesThroughBefore,
            String periodsBilledThroughBefore) {
        Receivable r = new Receivable(contractId, ReceivableKind.SETTLEMENT, null, date, date, true, schedule, lines);
        r.rentThroughBefore = rentThroughBefore;
        r.feesThroughBefore = feesThroughBefore == null ? null : feesThroughBefore.toString();
        r.periodsBilledThroughBefore = periodsBilledThroughBefore;
        return r;
    }

    public UUID getId() { return id; }
    public UUID getContractId() { return contractId; }
    public ReceivableKind getKind() { return kind; }
    public UUID getPeriodId() { return periodId; }
    public int getCalcNo() { return calcNo; }
    public LocalDate getIssueDate() { return issueDate; }
    public LocalDate getDueDate() { return dueDate; }
    public boolean isIssueImmediately() { return issueImmediately; }
    public boolean isVoided() { return voided; }
    public PaymentSchedule getSchedule() { return schedule.toSchedule(); }
    public long getTotalVnd() { return totalVnd; }
    public List<ReceivableLine> getLines() { return List.copyOf(lines); }
    public String getInvoiceStatus() { return invoiceStatus; }
    public Integer getIssuedCalcNo() { return issuedCalcNo; }

    /** Lần tính hiện hành đã có hóa đơn phát hành (Q-35): hóa đơn {@code ISSUED} của đúng {@code calcNo} này. */
    public boolean isIssued() {
        return "ISSUED".equals(invoiceStatus) && issuedCalcNo != null && issuedCalcNo == calcNo;
    }

    /**
     * Kết quả tính lại giống hệt lần tính hiện hành (cùng các dòng theo thứ tự, cùng tổng, cùng trạng thái hủy): không
     * có gì để ghi.
     */
    public boolean sameAs(List<ReceivableLine.Value> recalculated) {
        List<ReceivableLine.Value> current = lines.stream().map(ReceivableLine::toValue).toList();
        return current.equals(recalculated) && totalVnd == total(recalculated)
                && voided == (recalculated.isEmpty() && voidsWhenEmpty());
    }

    /**
     * Bước 1 của thay dòng: bỏ mọi dòng hiện hành. Người gọi phải flush trước khi gọi {@link #recalculated}: Hibernate
     * chèn trước rồi mới xóa trong một lần flush, dòng tiền thuê mới sẽ vướng ràng buộc
     * {@code receivable_line_rent_no_overlap} với chính dòng cũ của nó.
     */
    public void clearLines() {
        lines.clear();
    }

    /**
     * Bước 2 của thay dòng (sau {@link #clearLines} và flush): lần tính mới ({@code calcNo} + 1) với {@code values}
     * làm dòng; rỗng thì bản tính thành "hủy" (Q-30, Q-51), có dòng trở lại thì hết hủy. Tắt cờ cần tính lại, ghi lý
     * do. Lịch, ngày phát hành, hạn đóng và hai con trỏ đã lưu giữ nguyên (Q-08).
     */
    public void recalculated(List<ReceivableLine.Value> values, String reason) {
        if (!lines.isEmpty()) {
            throw new IllegalStateException("Phải bỏ dòng cũ và flush trước khi ghi lần tính mới: " + id);
        }
        for (int i = 0; i < values.size(); i++) {
            lines.add(new ReceivableLine(this, i, values.get(i)));
        }
        this.totalVnd = total(values);
        this.voided = values.isEmpty() && voidsWhenEmpty();
        this.calcNo++;
        this.needsRecalc = false;
        this.lastReason = reason;
    }

    /** Đánh dấu cần tính lại; trả {@code true} nếu cờ vừa đổi. */
    public boolean markNeedsRecalc() {
        if (needsRecalc) {
            return false;
        }
        needsRecalc = true;
        return true;
    }

    /** Tắt cờ cần tính lại (tính lại mà kết quả không đổi); trả {@code true} nếu cờ vừa đổi. */
    public boolean clearNeedsRecalc() {
        if (!needsRecalc) {
            return false;
        }
        needsRecalc = false;
        return true;
    }

    public boolean isNeedsRecalc() { return needsRecalc; }
    public String getLastReason() { return lastReason; }

    public LocalDate getRentThroughBefore() { return rentThroughBefore; }
    public YearMonth getFeesThroughBefore() { return feesThroughBefore == null ? null : YearMonth.parse(feesThroughBefore); }
    public String getPeriodsBilledThroughBefore() { return periodsBilledThroughBefore; }
}
