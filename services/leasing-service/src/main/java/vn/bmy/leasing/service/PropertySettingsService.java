package vn.bmy.leasing.service;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.PropertySettingsRequest;
import vn.bmy.leasing.exception.Constraints;
import vn.bmy.leasing.entity.PaymentSchedule;
import vn.bmy.leasing.entity.PropertySettings;
import vn.bmy.leasing.repository.PropertySettingsRepository;

@Service
public class PropertySettingsService {

    private final PropertySettingsRepository repository;
    private final PropertyCopyService properties;

    public PropertySettingsService(PropertySettingsRepository repository, PropertyCopyService properties) {
        this.repository = repository;
        this.properties = properties;
    }

    /** Cơ sở chưa có dòng thì trả mặc định (ngày đọc 25, {@link PaymentSchedule#DEFAULT}), không ghi. */
    @Transactional(readOnly = true)
    public PropertySettings get(UUID propertyId) {
        properties.requireProperty(propertyId);
        return repository.findById(propertyId).orElseGet(() -> PropertySettings.defaults(propertyId));
    }

    /**
     * Ghi cài đặt. Chưa có dòng: tạo (bỏ qua {@code version}). Đã có dòng: {@code version} phải khớp bản đang lưu
     * (409 {@code CONCURRENT_UPDATE}, so sánh rõ ràng như {@code TenantService}); không có gì đổi thì không ghi.
     */
    @Transactional
    public PropertySettings put(UUID propertyId, PropertySettingsRequest request) {
        PaymentSchedule schedule = request.schedule().toSchedule();
        properties.requireProperty(propertyId);
        PropertySettings existing = repository.findById(propertyId).orElse(null);
        if (existing == null) {
            return create(new PropertySettings(propertyId, request.readingDay(), schedule));
        }
        if (request.version() == null) {
            throw new DomainException(HttpStatus.BAD_REQUEST, Problems.VALIDATION_FAILED,
                    "Cơ sở đã có cài đặt: cần gửi số phiên bản (version) đang xem");
        }
        if (!existing.getVersion().equals(request.version())) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (existing.apply(request.readingDay(), schedule)) {
            repository.flush();
        }
        return existing;
    }

    private PropertySettings create(PropertySettings settings) {
        try {
            return repository.saveAndFlush(settings);
        } catch (DataIntegrityViolationException e) {
            if (!Constraints.is(e, "property_settings_pkey")) {
                throw e;
            }
            // hai người tạo cùng lúc: người đến sau phải tải lại
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
    }
}
