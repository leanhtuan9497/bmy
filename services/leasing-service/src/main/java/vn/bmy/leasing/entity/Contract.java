package vn.bmy.leasing.entity;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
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
import jakarta.persistence.Version;

import vn.bmy.common.audit.Auditable;

/**
 * Hợp đồng thuê (7.2): một phòng, một khách đứng tên, người ở cùng, giá thuê theo giai đoạn, lịch đóng tiền
 * (7.2b), ghi đè phí (7.3), tạm trú.
 *
 * <p>Khóa lạc quan theo cột {@code version}; số này là {@code aggregateVersion} của {@code ContractUpserted}. Ba bộ
 * sưu tập là phía {@code mappedBy}: đổi chúng không làm hợp đồng bẩn, nên dịch vụ ép tăng phiên bản
 * ({@code PESSIMISTIC_FORCE_INCREMENT}) khi chỉ bảng con đổi, để mỗi lần sửa tăng đúng 1.
 *
 * <p>{@code unitId}, {@code propertyId}, {@code ownerId} chép từ bản sao phòng lúc tạo và sửa nháp; kích hoạt chép
 * lại {@code propertyId}, {@code ownerId} ({@link #activate}).
 */
@Entity
@Table(name = "contract")
public class Contract extends Auditable {

    /** Các cột của chính hợp đồng mà người dùng đặt khi tạo hay sửa nháp. */
    public record Terms(UUID unitId, UUID propertyId, UUID ownerId, UUID tenantId, LocalDate startDate,
                        LocalDate endDate, long depositVnd, PaymentSchedule schedule, boolean scheduleCustomized) {
    }

    @Id
    private UUID id;

    @Column(name = "unit_id", nullable = false)
    private UUID unitId;

    @Column(name = "property_id", nullable = false)
    private UUID propertyId;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ContractStatus status;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    /** {@code null}: không thời hạn. */
    @Column(name = "end_date")
    private LocalDate endDate;

    /** Ngày ra (8.5): có từ khi báo trả phòng; hủy báo trả thì xóa (Q-27). */
    @Column(name = "move_out_date")
    private LocalDate moveOutDate;

    /** Ngày khách báo trả phòng, lưu để đối chiếu (Q-24); có cùng lúc với {@link #moveOutDate}. */
    @Column(name = "notice_given_on")
    private LocalDate noticeGivenOn;

    /** Ngày Tài chính báo cọc đã xử lý xong (8.5 bước 6, Q-35); có đúng khi {@code ENDED}. */
    @Column(name = "ended_on")
    private LocalDate endedOn;

    @Column(name = "deposit_vnd", nullable = false)
    private long depositVnd;

    @Embedded
    private PaymentScheduleColumns schedule;

    @Column(name = "schedule_customized", nullable = false)
    private boolean scheduleCustomized;

    @Column(name = "fees_customized", nullable = false)
    private boolean feesCustomized;

    @Enumerated(EnumType.STRING)
    @Column(name = "residence_status", nullable = false)
    private ResidenceStatus residenceStatus;

    /** Hợp đồng nhập từ bên ngoài (Q-32, kế hoạch 2e): đang chạy trước khi dùng hệ thống; có số dư mở đầu. */
    @Column(nullable = false)
    private boolean imported;

    @Column(name = "residence_registered_on")
    private LocalDate residenceRegisteredOn;

    @Column(name = "activated_at")
    private Instant activatedAt;

    @Version
    private Long version;

    @OneToMany(mappedBy = "contract", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("position")
    private List<Occupant> occupants = new ArrayList<>();

    @OneToMany(mappedBy = "contract", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("effectiveFrom")
    private List<RentPeriod> rentPeriods = new ArrayList<>();

    @OneToMany(mappedBy = "contract", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<ContractFeeOverride> feeOverrides = new ArrayList<>();

    protected Contract() {
    }

    /** Hợp đồng nháp mới, chưa có người ở cùng, giá thuê hay ghi đè phí; tạm trú "chưa đăng ký". */
    public Contract(Terms terms) {
        this.id = UUID.randomUUID();
        this.status = ContractStatus.DRAFT;
        this.residenceStatus = ResidenceStatus.NOT_REGISTERED;
        apply(terms);
    }

    /** Ghi đè các cột của hợp đồng. Trả {@code true} nếu có gì thay đổi. */
    public boolean apply(Terms terms) {
        boolean changed = !Objects.equals(unitId, terms.unitId()) || !Objects.equals(propertyId, terms.propertyId())
                || !Objects.equals(ownerId, terms.ownerId()) || !Objects.equals(tenantId, terms.tenantId())
                || !Objects.equals(startDate, terms.startDate()) || !Objects.equals(endDate, terms.endDate())
                || depositVnd != terms.depositVnd() || scheduleCustomized != terms.scheduleCustomized();
        this.unitId = terms.unitId();
        this.propertyId = terms.propertyId();
        this.ownerId = terms.ownerId();
        this.tenantId = terms.tenantId();
        this.startDate = terms.startDate();
        this.endDate = terms.endDate();
        this.depositVnd = terms.depositVnd();
        this.scheduleCustomized = terms.scheduleCustomized();
        if (schedule == null) {
            schedule = new PaymentScheduleColumns(terms.schedule());
            return true;
        }
        return schedule.set(terms.schedule()) || changed;
    }

    /** Thay danh sách người ở cùng, giữ thứ tự gửi lên. Giống hệt danh sách đang có thì trả {@code false}. */
    public boolean replaceOccupants(List<Occupant.Value> values) {
        if (values.equals(occupantValues())) {
            return false;
        }
        occupants.clear();
        for (int i = 0; i < values.size(); i++) {
            occupants.add(new Occupant(this, i, values.get(i)));
        }
        return true;
    }

    /**
     * Đặt giá thuê của hợp đồng nháp: một giai đoạn duy nhất từ ngày bắt đầu (gọi sau {@link #apply}, để giai đoạn
     * dời theo ngày bắt đầu mới). Trả {@code true} nếu có gì thay đổi.
     */
    public boolean setInitialRent(long rentVnd) {
        if (rentPeriods.isEmpty()) {
            rentPeriods.add(new RentPeriod(this, startDate, rentVnd));
            return true;
        }
        if (rentPeriods.size() != 1) {
            throw new IllegalStateException("Chỉ hợp đồng có một giai đoạn giá mới đặt lại giá đầu được");
        }
        return rentPeriods.get(0).set(startDate, rentVnd);
    }

    /** {@code true} nếu tập ghi đè đang giữ khác {@code values} (không kể thứ tự). */
    public boolean feeOverridesDiffer(List<ContractFeeOverride.Value> values) {
        return !new HashSet<>(values).equals(new HashSet<>(feeOverrides.stream().map(ContractFeeOverride::toValue)
                .toList()));
    }

    /**
     * Bỏ mọi ghi đè. Bảng có ràng buộc duy nhất {@code (contract_id, fee_item_id)} mà Hibernate xóa sau khi chèn, nên
     * người gọi phải flush trước khi {@link #addFeeOverrides} thêm bản mới.
     */
    public void clearFeeOverrides() {
        feeOverrides.clear();
    }

    /** Thêm ghi đè (không đổi cờ {@code feesCustomized}: xem {@link #setFeesCustomized}). */
    public void addFeeOverrides(List<ContractFeeOverride.Value> values) {
        values.forEach(v -> feeOverrides.add(new ContractFeeOverride(this, v)));
    }

    /**
     * Cờ "đã sửa riêng phí" (tài liệu quyết định, điểm 11#12), đặt theo danh sách ghi đè sắp lưu. Tách khỏi {@link #addFeeOverrides}
     * để người gọi đặt cờ trước lần flush giữa chừng (một lần ghi dòng hợp đồng, phiên bản tăng 1). Trả {@code true}
     * nếu cờ đổi.
     */
    public boolean setFeesCustomized(boolean customized) {
        boolean changed = feesCustomized != customized;
        this.feesCustomized = customized;
        return changed;
    }

    /**
     * Bỏ ghi đè của các khoản phí {@code feeItemIds}. Như {@link #clearFeeOverrides}: người gọi flush trước khi thêm lại
     * ghi đè của cùng khoản.
     */
    public void removeFeeOverrides(Collection<UUID> feeItemIds) {
        feeOverrides.removeIf(o -> feeItemIds.contains(o.getFeeItemId()));
    }

    /** Đổi ngày kết thúc ({@code null}: không thời hạn) của hợp đồng đang chạy; người gọi đã kiểm quy tắc. */
    public void changeEndDate(LocalDate newEndDate) {
        this.endDate = newEndDate;
    }

    /** {@code true} nếu đã có giai đoạn giá áp dụng từ đúng ngày {@code d}. */
    public boolean hasRentPeriodFrom(LocalDate d) {
        return rentPeriods.stream().anyMatch(p -> p.getEffectiveFrom().equals(d));
    }

    /** Thêm một giai đoạn giá (8.4, Q-20); người gọi đã kiểm ngày. */
    public void addRentPeriod(LocalDate effectiveFrom, long rentVnd) {
        rentPeriods.add(new RentPeriod(this, effectiveFrom, rentVnd));
    }

    /** Đổi lịch đóng tiền và cờ "lịch riêng". Trả {@code true} nếu có gì thay đổi. */
    public boolean changeSchedule(PaymentSchedule newSchedule, boolean customized) {
        boolean changed = schedule.set(newSchedule) | scheduleCustomized != customized;
        this.scheduleCustomized = customized;
        return changed;
    }

    /** Đặt tình trạng tạm trú (Q-50); người gọi đã kiểm ngày. Trả {@code true} nếu có gì thay đổi. */
    public boolean changeResidence(ResidenceStatus status, LocalDate registeredOn) {
        boolean changed = residenceStatus != status || !Objects.equals(residenceRegisteredOn, registeredOn);
        this.residenceStatus = status;
        this.residenceRegisteredOn = registeredOn;
        return changed;
    }

    /** Có hiệu lực sang đã báo trả phòng (8.5 bước 1); người gọi đã kiểm trạng thái và ngày. */
    public void giveNotice(LocalDate moveOutDate, LocalDate noticeGivenOn) {
        this.status = ContractStatus.NOTICE_GIVEN;
        this.moveOutDate = moveOutDate;
        this.noticeGivenOn = noticeGivenOn;
    }

    /** Đổi ngày ra, ngày báo của hợp đồng đã báo trả; người gọi đã kiểm. Trả {@code true} nếu có gì thay đổi. */
    public boolean changeNotice(LocalDate moveOutDate, LocalDate noticeGivenOn) {
        boolean changed = !moveOutDate.equals(this.moveOutDate) || !noticeGivenOn.equals(this.noticeGivenOn);
        this.moveOutDate = moveOutDate;
        this.noticeGivenOn = noticeGivenOn;
        return changed;
    }

    /** Hủy báo trả (Q-27): về có hiệu lực, xóa ngày ra và ngày báo; người gọi đã kiểm trạng thái. */
    public void cancelNotice() {
        this.status = ContractStatus.ACTIVE;
        this.moveOutDate = null;
        this.noticeGivenOn = null;
    }

    /**
     * Đã báo trả sang chờ xử lý cọc (8.5 bước 4): quyết toán đã chốt (kế hoạch 2d, việc 7); người gọi đã kiểm trạng
     * thái. Ngày ra, ngày báo giữ nguyên.
     */
    public void closeSettlement() {
        this.status = ContractStatus.DEPOSIT_PENDING;
    }

    /**
     * Chờ xử lý cọc sang đã kết thúc (8.5 bước 6): Tài chính báo cọc đã xử lý xong ngày {@code settledOn} (kế hoạch
     * 2d, việc 8); người gọi đã kiểm trạng thái. Ngày ra, ngày báo giữ nguyên.
     */
    public void end(LocalDate settledOn) {
        this.status = ContractStatus.ENDED;
        this.endedOn = settledOn;
    }

    /**
     * Cọc của hợp đồng nhập theo cọc đang giữ của số dư mở đầu (sửa số dư, kế hoạch 2e việc 4). Trả {@code true} nếu
     * đổi.
     */
    public boolean changeDeposit(long depositVnd) {
        boolean changed = this.depositVnd != depositVnd;
        this.depositVnd = depositVnd;
        return changed;
    }

    /** Nháp, hoặc hợp đồng nhập chưa có bản tính nào (kế hoạch 2e, việc 4), sang đã hủy; người gọi đã kiểm. */
    public void cancel() {
        this.status = ContractStatus.CANCELLED;
    }

    /**
     * Nháp sang có hiệu lực (8.1 bước 2); người gọi đã kiểm trạng thái. {@code propertyId}, {@code ownerId} đọc lại từ
     * bản sao phòng lúc kích hoạt.
     */
    public void activate(UUID propertyId, UUID ownerId, Instant activatedAt) {
        this.propertyId = propertyId;
        this.ownerId = ownerId;
        this.status = ContractStatus.ACTIVE;
        this.activatedAt = activatedAt;
    }

    /** Giá thuê của giai đoạn có ngày áp dụng lớn nhất không sau {@code d}. */
    public long rentAt(LocalDate d) {
        return rentPeriods.stream().filter(p -> !p.getEffectiveFrom().isAfter(d))
                .max(Comparator.comparing(RentPeriod::getEffectiveFrom)).map(RentPeriod::getRentVnd)
                .orElseThrow(() -> new IllegalArgumentException("Hợp đồng chưa có giá thuê hiệu lực tại " + d));
    }

    public List<Occupant.Value> occupantValues() {
        return occupants.stream().map(Occupant::toValue).toList();
    }

    public UUID getId() { return id; }
    public UUID getUnitId() { return unitId; }
    public UUID getPropertyId() { return propertyId; }
    public UUID getOwnerId() { return ownerId; }
    public UUID getTenantId() { return tenantId; }
    public ContractStatus getStatus() { return status; }
    public LocalDate getStartDate() { return startDate; }
    public LocalDate getEndDate() { return endDate; }
    public LocalDate getMoveOutDate() { return moveOutDate; }
    public LocalDate getNoticeGivenOn() { return noticeGivenOn; }
    public LocalDate getEndedOn() { return endedOn; }
    public long getDepositVnd() { return depositVnd; }
    public PaymentSchedule getSchedule() { return schedule.toSchedule(); }
    public boolean isScheduleCustomized() { return scheduleCustomized; }
    public boolean isFeesCustomized() { return feesCustomized; }
    public boolean isImported() { return imported; }

    /** Đánh dấu hợp đồng nhập từ bên ngoài; chỉ đường nhập hợp đồng đang chạy gọi (việc 2). */
    public void markImported() { this.imported = true; }
    public ResidenceStatus getResidenceStatus() { return residenceStatus; }
    public LocalDate getResidenceRegisteredOn() { return residenceRegisteredOn; }
    public Instant getActivatedAt() { return activatedAt; }
    public Long getVersion() { return version; }
    public List<Occupant> getOccupants() { return List.copyOf(occupants); }
    public List<RentPeriod> getRentPeriods() { return List.copyOf(rentPeriods); }
    public List<ContractFeeOverride> getFeeOverrides() { return List.copyOf(feeOverrides); }
}
