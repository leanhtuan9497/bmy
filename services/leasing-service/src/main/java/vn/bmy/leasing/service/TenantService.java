package vn.bmy.leasing.service;

import java.util.Objects;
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
    private final ContractService contracts;

    public TenantService(TenantRepository repository, ContractService contracts) {
        this.repository = repository;
        this.contracts = contracts;
    }

    @Transactional
    public Tenant create(TenantRequest request) {
        return repository.saveAndFlush(new Tenant(request));
    }

    /**
     * Sửa khách thuê. {@code version} của yêu cầu lệch bản đang lưu: 409 {@code CONCURRENT_UPDATE} (so sánh rõ ràng,
     * vì bản vừa tải luôn mang phiên bản hiện tại nên chỉ {@code @Version} không bắt được khách giữ bản cũ). Không có
     * gì đổi thì không ghi, phiên bản giữ nguyên.
     *
     * <p>Họ tên, điện thoại hoặc email đổi (ba trường {@code ContractUpserted} mang): cùng giao dịch, phát lại
     * {@code ContractUpserted} cho mọi hợp đồng của khách ngoài {@code CANCELLED}, {@code ENDED}, mỗi hợp đồng tăng đúng
     * 1 phiên bản (Q-34). Chỉ đổi số giấy tờ, ngày sinh, quốc tịch thì không phát gì.
     *
     * <p>Khách đứng tên hợp đồng {@code ACTIVE} hoặc {@code NOTICE_GIVEN} mà yêu cầu bỏ cả điện thoại lẫn email: 409
     * {@code TENANT_CONTACT_REQUIRED} (Q-52), cùng điều kiện với lúc kích hoạt.
     */
    @Transactional
    public Tenant update(UUID id, TenantRequest request) {
        Tenant tenant = repository.findById(id).orElseThrow(TenantService::notFound);
        if (!tenant.getVersion().equals(request.version())) {
            throw new DomainException(HttpStatus.CONFLICT, Problems.CONCURRENT_UPDATE,
                    Problems.concurrentUpdate().getDetail());
        }
        if (Tenant.normalizePhone(request.phone()) == null && (request.email() == null || request.email().isBlank())
                && contracts.hasRunningContract(id)) {
            throw new DomainException(HttpStatus.CONFLICT, "TENANT_CONTACT_REQUIRED",
                    "Khách đang đứng tên hợp đồng còn hiệu lực nên phải có số điện thoại hoặc email.");
        }
        String fullName = tenant.getFullName();
        String phone = tenant.getPhone();
        String email = tenant.getEmail();
        if (!tenant.apply(request)) {
            return tenant;
        }
        repository.flush();
        if (!Objects.equals(fullName, tenant.getFullName()) || !Objects.equals(phone, tenant.getPhone())
                || !Objects.equals(email, tenant.getEmail())) {
            contracts.republishForTenant(id);
        }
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
