package vn.bmy.leasing.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.ServerErrorMessage;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import vn.bmy.common.error.DomainException;
import vn.bmy.leasing.exception.Constraints;

/**
 * Lưới an toàn "một mẫu mỗi cơ sở" (kế hoạch 2e, việc 6, vòng sửa 1, m6): vi phạm chỉ mục
 * {@code stored_file_contract_template_uq} thành 409 {@code CONCURRENT_UPDATE}; ràng buộc khác thì không đổi. Java thuần.
 */
class FileServiceTemplateConflictTest {

    private static DataIntegrityViolationException violation(String constraint) {
        ServerErrorMessage message = new ServerErrorMessage("SERROR\0C23505\0Mduplicate\0n" + constraint + "\0");
        return new DataIntegrityViolationException("x", new PSQLException(message));
    }

    @Test void currentTemplateIndexViolationIsConcurrentUpdate() {
        assertThat(Constraints.CONTRACT_TEMPLATE_CURRENT).isEqualTo("stored_file_contract_template_uq");
        DomainException e = FileService.templateConflict(violation(Constraints.CONTRACT_TEMPLATE_CURRENT));
        assertThat(e).isNotNull();
        assertThat(e.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(e.getCode()).isEqualTo("CONCURRENT_UPDATE");
    }

    @Test void otherViolationIsNotTranslated() {
        assertThat(FileService.templateConflict(violation("stored_file_kind_check"))).isNull();
    }
}
