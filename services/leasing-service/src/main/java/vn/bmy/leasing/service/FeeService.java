package vn.bmy.leasing.service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.FeeCreateRequest;
import vn.bmy.leasing.dto.FeeEndRequest;
import vn.bmy.leasing.dto.FeeRateRequest;
import vn.bmy.leasing.dto.FeeUpdateRequest;
import vn.bmy.leasing.entity.FeeItem;
import vn.bmy.leasing.entity.FeeKind;
import vn.bmy.leasing.entity.FeeRate;
import vn.bmy.leasing.entity.FeeTier;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.repository.FeeItemRepository;
import vn.bmy.leasing.repository.FeeRateRepository;

/** Khoản phí của cơ sở và đơn giá có ngày hiệu lực (Q-15, Q-17). */
@Service
public class FeeService {

    private final FeeItemRepository items;
    private final FeeRateRepository rates;
    private final PropertyCopyService properties;
    private final Clock clock;

    public FeeService(FeeItemRepository items, FeeRateRepository rates, PropertyCopyService properties,
            Clock clock) {
        this.items = items;
        this.rates = rates;
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Các khoản phí của cơ sở theo tên. Khoản đã ngừng ({@code ended_on} không sau hôm nay, giờ Việt Nam) chỉ hiện khi
     * {@code includeEnded}; khoản sẽ ngừng vào ngày sau vẫn hiện như đang áp dụng (R7, Q-17).
     */
    @Transactional(readOnly = true)
    public List<FeeItem> list(UUID propertyId, boolean includeEnded) {
        properties.requireProperty(propertyId);
        return includeEnded ? items.findByPropertyIdOrderByNameAscIdAsc(propertyId)
                : items.findActiveOn(propertyId, LocalDate.now(clock));
    }

    /** Mọi đơn giá của các khoản phí, nhóm theo khoản, mỗi nhóm theo ngày hiệu lực tăng dần. */
    @Transactional(readOnly = true)
    public Map<UUID, List<FeeRate>> ratesOf(List<FeeItem> feeItems) {
        Map<UUID, List<FeeRate>> byFee = new HashMap<>();
        if (feeItems.isEmpty()) {
            return byFee;
        }
        rates.findByFeeItemIdInOrderByEffectiveFromAsc(feeItems.stream().map(FeeItem::getId).toList())
                .forEach(r -> byFee.computeIfAbsent(r.getFeeItemId(), k -> new java.util.ArrayList<>()).add(r));
        return byFee;
    }

    /** Đơn giá hiệu lực tại ngày {@code d}: ngày hiệu lực lớn nhất không sau {@code d}; rỗng nếu chưa có. */
    @Transactional(readOnly = true)
    public Optional<FeeRate> rateAt(UUID feeItemId, LocalDate d) {
        return rates.findFirstByFeeItemIdAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(feeItemId, d);
    }

    @Transactional
    public FeeItem create(UUID propertyId, FeeCreateRequest request) {
        properties.requireProperty(propertyId);
        FeeKind kind = request.kind();
        if (kind.isMetered() != (request.meterType() != null)) {
            throw new DomainException(HttpStatus.BAD_REQUEST, "FEE_KIND_INVALID", kind.isMetered()
                    ? "Khoản phí tính theo đồng hồ phải có loại đồng hồ (ELECTRICITY hoặc WATER)"
                    : "Chỉ khoản phí tính theo đồng hồ mới có loại đồng hồ");
        }
        validateRate(kind, request.rate());
        String name = request.name().strip();
        if (items.activeNameTaken(propertyId, name, new UUID(0, 0))) {
            throw nameDuplicate();
        }
        int quantity = kind == FeeKind.FIXED && request.defaultQuantity() != null ? request.defaultQuantity() : 1;
        FeeItem item = new FeeItem(propertyId, name, kind, request.meterType(), quantity);
        saveItem(item);
        rates.saveAndFlush(newRate(item.getId(), request.rate()));
        return item;
    }

    /**
     * Sửa tên và số lượng mặc định. {@code version} lệch: 409 {@code CONCURRENT_UPDATE}; khoản đã ngừng: 409
     * {@code FEE_ENDED}. Số lượng chỉ đổi với kiểu {@code FIXED}. Không có gì đổi thì không ghi.
     */
    @Transactional
    public FeeItem update(UUID id, FeeUpdateRequest request) {
        FeeItem item = load(id, request.version());
        String name = request.name().strip();
        int quantity = item.getKind() == FeeKind.FIXED ? request.defaultQuantity() : item.getDefaultQuantity();
        if (items.activeNameTaken(item.getPropertyId(), name, id)) {
            throw nameDuplicate();
        }
        if (item.apply(name, quantity)) {
            flushItem();
        }
        return item;
    }

    /** Thêm một đơn giá mới (không sửa giá cũ). Trùng ngày hiệu lực: 409 {@code FEE_RATE_DATE_DUPLICATE}. */
    @Transactional
    public FeeRate addRate(UUID id, FeeRateRequest request) {
        FeeItem item = items.findById(id).orElseThrow(FeeService::notFound);
        if (item.isEnded()) {
            throw ended();
        }
        validateRate(item.getKind(), request);
        if (rates.existsByFeeItemIdAndEffectiveFrom(id, request.effectiveFrom())) {
            throw dateDuplicate();
        }
        try {
            return rates.saveAndFlush(newRate(id, request));
        } catch (DataIntegrityViolationException e) {
            throw Constraints.is(e, "fee_rate_date_uq") ? dateDuplicate() : e;
        }
    }

    /** Ngừng áp dụng từ ngày {@code endedOn} (Q-17); khoản đã ngừng: 409 {@code FEE_ENDED}. */
    @Transactional
    public FeeItem end(UUID id, FeeEndRequest request) {
        FeeItem item = load(id, request.version());
        item.end(request.endedOn());
        flushItem();
        return item;
    }

    /** Tải khoản phí, kiểm phiên bản (Q-41, so sánh rõ ràng) và chưa ngừng. */
    private FeeItem load(UUID id, long version) {
        FeeItem item = items.findById(id).orElseThrow(FeeService::notFound);
        if (!item.getVersion().equals(version)) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (item.isEnded()) {
            throw ended();
        }
        return item;
    }

    private void saveItem(FeeItem item) {
        try {
            items.saveAndFlush(item);
        } catch (DataIntegrityViolationException e) {
            throw Constraints.is(e, "fee_item_name_uq") ? nameDuplicate() : e;
        }
    }

    private void flushItem() {
        try {
            items.flush();
        } catch (DataIntegrityViolationException e) {
            throw Constraints.is(e, "fee_item_name_uq") ? nameDuplicate() : e;
        }
    }

    private static FeeRate newRate(UUID feeItemId, FeeRateRequest request) {
        return new FeeRate(feeItemId, request.effectiveFrom(), request.unitPriceVnd(), request.tiers());
    }

    /**
     * Kiểu bậc thang đòi {@code tiers} (ít nhất một bậc, {@code upTo} dương và tăng dần, chỉ bậc cuối có
     * {@code upTo} null, giá mỗi bậc lớn hơn 0) và không có {@code unitPriceVnd}; kiểu khác đòi
     * {@code unitPriceVnd} và không có {@code tiers}. Dùng chung cho đơn giá ghi đè của hợp đồng
     * ({@code ContractService}).
     */
    static void validateRate(FeeKind kind, FeeRateRequest rate) {
        if (kind != FeeKind.METERED_TIERED) {
            if (rate.unitPriceVnd() == null || rate.tiers() != null) {
                throw invalidRate("Khoản phí kiểu " + kind + " cần đơn giá (unitPriceVnd) và không có bậc thang");
            }
            return;
        }
        List<FeeTier> tiers = rate.tiers();
        if (rate.unitPriceVnd() != null || tiers == null || tiers.isEmpty()) {
            throw invalidRate("Khoản phí bậc thang cần ít nhất một bậc (tiers) và không có đơn giá một giá");
        }
        Long previous = 0L;
        for (int i = 0; i < tiers.size(); i++) {
            FeeTier tier = tiers.get(i);
            boolean last = i == tiers.size() - 1;
            if (tier.priceVnd() <= 0) {
                throw invalidRate("Đơn giá mỗi bậc phải lớn hơn 0");
            }
            if (last != (tier.upTo() == null)) {
                throw invalidRate("Chỉ bậc cuối được để trống upTo (không giới hạn), và bậc cuối phải để trống");
            }
            if (!last) {
                if (tier.upTo() <= previous) {
                    throw invalidRate("Mức upTo của các bậc phải dương và tăng dần");
                }
                previous = tier.upTo();
            }
        }
    }

    private static DomainException invalidRate(String message) {
        return new DomainException(HttpStatus.BAD_REQUEST, "FEE_RATE_INVALID", message);
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "FEE_NOT_FOUND", "Không tìm thấy khoản phí");
    }

    private static DomainException ended() {
        return new DomainException(HttpStatus.CONFLICT, "FEE_ENDED", "Khoản phí đã ngừng áp dụng, không sửa được");
    }

    private static DomainException nameDuplicate() {
        return new DomainException(HttpStatus.CONFLICT, "FEE_NAME_DUPLICATE",
                "Cơ sở đã có khoản phí cùng tên đang áp dụng");
    }

    private static DomainException dateDuplicate() {
        return new DomainException(HttpStatus.CONFLICT, "FEE_RATE_DATE_DUPLICATE",
                "Khoản phí đã có đơn giá hiệu lực từ ngày này");
    }
}
