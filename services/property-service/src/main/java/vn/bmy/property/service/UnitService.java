package vn.bmy.property.service;

import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

import org.postgresql.util.PSQLException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.events.RoutingKeys;
import vn.bmy.property.dto.UnitItemRequest;
import vn.bmy.property.dto.UnitRequest;
import vn.bmy.property.dto.UnitResponse;
import vn.bmy.property.entity.Property;
import vn.bmy.property.entity.Unit;
import vn.bmy.property.entity.UnitKind;
import vn.bmy.property.repository.ContractCopyRepository;
import vn.bmy.property.repository.UnitRepository;

@Service
public class UnitService {

    /** Tên chỉ mục duy nhất trong {@code V2__property_unit.sql}. */
    static final String CODE_UNIQUE_INDEX = "unit_property_code_uq";
    static final String VILLA_UNIQUE_INDEX = "unit_villa_single_active_uq";

    private final UnitRepository repository;
    private final PropertyService properties;
    private final OutboxPublisher publisher;
    private final EntityManager entityManager;
    private final ContractCopyRepository contracts;

    public UnitService(UnitRepository repository, PropertyService properties, OutboxPublisher publisher,
            EntityManager entityManager, ContractCopyRepository contracts) {
        this.repository = repository;
        this.properties = properties;
        this.publisher = publisher;
        this.entityManager = entityManager;
        this.contracts = contracts;
    }

    /**
     * Tạo phòng trong một cơ sở đang dùng. Trùng mã và villa đã có đơn vị đang dùng do chỉ mục duy nhất của
     * database chặn (đúng cả khi nhiều yêu cầu đến cùng lúc), lỗi được đổi thành 409.
     */
    @Transactional
    public UnitResponse create(UUID propertyId, UnitRequest request) {
        Property property = properties.requireActive(propertyId);
        requireKindFits(property, request.kind());
        Unit unit = new Unit(propertyId, request);
        try {
            repository.saveAndFlush(unit);
        } catch (DataIntegrityViolationException e) {
            throw translate(e);
        }
        publish(unit, property);
        return UnitResponse.of(unit, property.getOwnerId());
    }

    @Transactional
    public UnitResponse update(UUID id, UnitRequest request) {
        Unit unit = find(id);
        Property property = properties.get(unit.getPropertyId());
        requireKindFits(property, request.kind());
        if (unit.apply(request)) {
            try {
                repository.flush();
            } catch (DataIntegrityViolationException e) {
                throw translate(e);
            }
            publish(unit, property);
        }
        return UnitResponse.of(unit, property.getOwnerId());
    }

    /**
     * Ngừng dùng phòng. Đã ngừng rồi thì không làm gì (không sự kiện, không đổi phiên bản). Phòng đang có hợp đồng
     * (bản sao từ Cho thuê, Q-47): 409 {@code HAS_ACTIVE_CONTRACT}.
     *
     * <p>Khóa dòng phòng ({@code refresh(unit, PESSIMISTIC_WRITE)}) rồi mới kiểm bản sao hợp đồng. Bên nhận
     * {@link ContractCopyService} ghi bản sao rồi khóa chia sẻ dòng phòng: bên nào lấy khóa trước thì bên kia chờ. Bên
     * nhận trước: phép kiểm ở đây thấy hợp đồng đã xác nhận, 409. Ngừng dùng trước: bên nhận thấy phòng đã ngừng, cảnh
     * báo và đếm. Chỉ khóa dòng phòng (không khóa cơ sở), nên không tạo vòng chờ với dùng lại phòng (cơ sở rồi phòng)
     * hay đổi chủ cơ sở (cơ sở rồi các phòng).
     *
     * <p>Hibernate làm {@code refresh} có khóa thành hai câu: đọc phòng (nối {@code unit_item}, không khóa) rồi
     * {@code select ... for no key update}. Phòng đổi giữa hai câu (đang bị đổi chủ hay ngừng dùng song song giữ khóa)
     * thì thực thể đã cũ, lệnh ghi không khớp {@code version}: 409 {@code CONCURRENT_UPDATE}, không ghi, không phát.
     *
     * <p>Cơ sở đọc <b>sau</b> khi giữ khóa dòng phòng, bằng một câu mới (thực thể {@code Property} chưa nằm trong ngữ
     * cảnh: {@code Unit} chỉ giữ {@code propertyId}). Đổi chủ ép tăng phiên bản phòng trước khi xác nhận, nên khi đã giữ
     * khóa phòng thì lần đổi chủ hoặc đã xác nhận (đọc thấy chủ mới) hoặc phải chờ ta xác nhận rồi phát chủ mới ở phiên
     * bản cao hơn. Đọc cơ sở trước khi khóa thì có thể phát chủ cũ ở phiên bản mới nhất
     * ({@code UnitDeactivateOwnerChangeRaceTest}).
     */
    @Transactional
    public UnitResponse deactivate(UUID id) {
        Unit unit = find(id);
        entityManager.refresh(unit, LockModeType.PESSIMISTIC_WRITE);
        Property property = properties.get(unit.getPropertyId());
        if (unit.isActive()) {
            if (contracts.existsRunningOnUnit(id)) {
                throw new DomainException(HttpStatus.CONFLICT, "HAS_ACTIVE_CONTRACT",
                        "Phòng đang có hợp đồng, chưa ngừng dùng được");
            }
            unit.deactivate();
            repository.flush();
            publish(unit, property);
        }
        return UnitResponse.of(unit, property.getOwnerId());
    }

    /**
     * Dùng lại phòng (Q-46). Đang dùng rồi thì không làm gì. Cơ sở phải còn dùng ({@link PropertyService#requireParentActive},
     * khóa chia sẻ dòng cơ sở như tạo phòng). Villa đã có đơn vị khác đang dùng: chỉ mục duy nhất chặn, đổi thành 409.
     *
     * <p>Sau khóa cơ sở, đọc lại phòng rồi khóa dòng ({@code refresh(unit, PESSIMISTIC_WRITE)}). Như ở
     * {@link #deactivate}, Hibernate đọc trước rồi mới khóa: hai lần dùng lại cùng một phòng song song cho 200 với đúng
     * một sự kiện (lần sau đọc lại sau khi lần trước đã xác nhận, thấy phòng đã dùng, trả 200 không ghi, không sự
     * kiện), hoặc 409 {@code CONCURRENT_UPDATE} cho bên thua (lần trước xác nhận giữa câu đọc và câu khóa); không bao
     * giờ hai sự kiện. Thứ tự khóa cơ sở rồi phòng trùng với đổi chủ cơ sở ({@code PropertyService.update}: cơ sở, chủ
     * nhà, rồi các phòng), nên không tạo vòng chờ. Phòng không đổi cơ sở, nên đọc {@code propertyId} trước khi khóa là
     * đúng.
     */
    @Transactional
    public UnitResponse reactivate(UUID id) {
        Unit unit = find(id);
        Property property = properties.requireParentActive(unit.getPropertyId());
        entityManager.refresh(unit, LockModeType.PESSIMISTIC_WRITE);
        if (!unit.isActive()) {
            unit.reactivate();
            try {
                repository.flush();
            } catch (DataIntegrityViolationException e) {
                throw translate(e);
            }
            publish(unit, property);
        }
        return UnitResponse.of(unit, property.getOwnerId());
    }

    @Transactional(readOnly = true)
    public UnitResponse get(UUID id) {
        Unit unit = find(id);
        return UnitResponse.of(unit, properties.get(unit.getPropertyId()).getOwnerId());
    }

    @Transactional(readOnly = true)
    public List<UnitResponse> list(UUID propertyId) {
        UUID ownerId = properties.get(propertyId).getOwnerId();
        return repository.findTop200ByPropertyIdOrderByCodeAsc(propertyId).stream()
                .map(u -> UnitResponse.of(u, ownerId)).toList();
    }

    /**
     * Thay toàn bộ danh mục đồ đạc. Có thay đổi thì phiên bản phòng tăng đúng 1 và phát {@code UnitItemsReplaced}
     * mang số đó. Danh sách giống hệt thì không ghi, không sự kiện.
     */
    @Transactional
    public List<UnitResponse.Item> replaceItems(UUID id, List<UnitItemRequest> items) {
        Unit unit = find(id);
        if (unit.replaceItems(items)) {
            // Các cột của phòng không đổi (bộ sưu tập mappedBy không làm phòng bẩn), nên ép tăng phiên bản: đúng 1.
            entityManager.lock(unit, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
            repository.flush();
            publisher.publish(RoutingKeys.UNIT_ITEMS_REPLACED, 1, unit.getId(), unit.getVersion(),
                    unit.itemsEvent());
        }
        return UnitResponse.items(unit);
    }

    @Transactional(readOnly = true)
    public List<UnitResponse.Item> items(UUID id) {
        return UnitResponse.items(find(id));
    }

    private Unit find(UUID id) {
        return repository.findById(id).orElseThrow(
                () -> new DomainException(HttpStatus.NOT_FOUND, "UNIT_NOT_FOUND", "Không tìm thấy phòng"));
    }

    private static void requireKindFits(Property property, UnitKind kind) {
        if (UnitKind.forProperty(property.getKind()) != kind) {
            throw new DomainException(HttpStatus.CONFLICT, "UNIT_KIND_MISMATCH",
                    "Loại phòng không hợp với loại cơ sở: tòa apartment chỉ có ROOM, villa chỉ có WHOLE_VILLA");
        }
    }

    private void publish(Unit unit, Property property) {
        publisher.publish(RoutingKeys.UNIT_UPSERTED, 1, unit.getId(), unit.getVersion(),
                unit.toEvent(property.getOwnerId()));
    }

    /** Đổi vi phạm chỉ mục duy nhất thành lỗi nghiệp vụ, nhận biết bằng tên ràng buộc PostgreSQL báo về. */
    private static RuntimeException translate(DataIntegrityViolationException e) {
        String constraint = violatedConstraint(e);
        if (CODE_UNIQUE_INDEX.equals(constraint)) {
            return new DomainException(HttpStatus.CONFLICT, "UNIT_CODE_DUPLICATE", "Mã phòng đã có trong cơ sở này");
        }
        if (VILLA_UNIQUE_INDEX.equals(constraint)) {
            return new DomainException(HttpStatus.CONFLICT, "VILLA_ALREADY_HAS_UNIT",
                    "Villa đã có một đơn vị cho thuê đang dùng");
        }
        return e;
    }

    private static String violatedConstraint(Throwable e) {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof PSQLException psql && psql.getServerErrorMessage() != null) {
                return psql.getServerErrorMessage().getConstraint();
            }
            if (t instanceof SQLException sql && sql.getNextException() instanceof PSQLException next
                    && next.getServerErrorMessage() != null) {
                return next.getServerErrorMessage().getConstraint();
            }
        }
        return null;
    }
}
