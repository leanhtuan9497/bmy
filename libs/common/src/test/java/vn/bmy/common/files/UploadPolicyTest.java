package vn.bmy.common.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;

import vn.bmy.common.error.DomainException;

/** Giới hạn kiểu và kích thước tệp theo loại (Q-43), kiểm trước khi ký đường tải lên. */
class UploadPolicyTest {

    private static final long MIB = 1024 * 1024;

    private final UploadPolicy policy = new UploadPolicy(Map.of(
            "id-photo", new FilesProperties.KindLimit(
                    List.of("image/jpeg", "image/png", "image/heic"), DataSize.ofMegabytes(10)),
            "contract-file", new FilesProperties.KindLimit(
                    List.of("application/pdf",
                            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
                    DataSize.ofMegabytes(20))));

    @Test
    void jpegAtExactLimitIsAccepted() {
        assertThatCode(() -> policy.check("id-photo", "image/jpeg", 10 * MIB)).doesNotThrowAnyException();
    }

    @Test
    void oneByteOverLimitIsTooLarge() {
        assertThatThrownBy(() -> policy.check("id-photo", "image/jpeg", 10 * MIB + 1))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("FILE_TOO_LARGE");
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(e.getMessage()).contains("10 MB");
                });
    }

    @Test
    void gifIsNotAllowed() {
        assertThatThrownBy(() -> policy.check("id-photo", "image/gif", 1024))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("FILE_TYPE_NOT_ALLOWED");
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }

    @Test
    void contentTypeIsCaseInsensitive() {
        assertThatCode(() -> policy.check("id-photo", "IMAGE/JPEG", 1024)).doesNotThrowAnyException();
    }

    @Test
    void unknownKindIsRejected() {
        assertThatThrownBy(() -> policy.check("selfie", "image/jpeg", 1024))
                .isInstanceOfSatisfying(DomainException.class, e -> {
                    assertThat(e.getCode()).isEqualTo("FILE_KIND_UNKNOWN");
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                });
    }

    @Test
    void zeroOrNegativeSizeIsInvalid() {
        for (long size : new long[] {0, -1}) {
            assertThatThrownBy(() -> policy.check("id-photo", "image/jpeg", size))
                    .isInstanceOfSatisfying(DomainException.class, e -> {
                        assertThat(e.getCode()).isEqualTo("FILE_SIZE_INVALID");
                        assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    });
        }
    }

    @Test
    void pdfOf20MbIsAcceptedAsContractFile() {
        assertThatCode(() -> policy.check("contract-file", "application/pdf", 20 * MIB)).doesNotThrowAnyException();
    }
}
