package vn.bmy.leasing.service;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vn.bmy.common.error.DomainException;
import vn.bmy.common.error.Problems;
import vn.bmy.leasing.dto.TenantRequest;
import vn.bmy.leasing.entity.Tenant;
import vn.bmy.leasing.repository.TenantRepository;

@Service
public class TenantService {

    private final TenantRepository repository;

    public TenantService(TenantRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Tenant create(TenantRequest request) {
        return repository.saveAndFlush(new Tenant(request));
    }

    /**
     * Sửa khách thuê. {@code version} của yêu cầu lệch bản đang lưu: 409 {@code CONCURRENT_UPDATE} (so sánh rõ ràng,
     * vì bản vừa tải luôn mang phiên bản hiện tại nên chỉ {@code @Version} không bắt được khách giữ bản cũ). Không có
     * gì đổi thì không ghi, phiên bản giữ nguyên.
     */
    @Transactional
    public Tenant update(UUID id, TenantRequest request) {
        Tenant tenant = repository.findById(id).orElseThrow(TenantService::notFound);
        if (!tenant.getVersion().equals(request.version())) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (!tenant.apply(request)) {
            return tenant;
        }
        repository.flush();
        return tenant;
    }

    @Transactional(readOnly = true)
    public Tenant get(UUID id) {
        return repository.findById(id).orElseThrow(TenantService::notFound);
    }

    /** Tìm theo tên hoặc số điện thoại, không dấu, không phân biệt hoa thường. {@code q} rỗng: tất cả. */
    @Transactional(readOnly = true)
    public Page<Tenant> search(String q, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("fullName").and(Sort.by("id")));
        String folded = q == null ? "" : Tenant.fold(q);
        String pattern = folded.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return repository.search(pattern, pageable);
    }

    private static DomainException notFound() {
        return new DomainException(HttpStatus.NOT_FOUND, "TENANT_NOT_FOUND", "Không tìm thấy khách thuê");
    }
}
