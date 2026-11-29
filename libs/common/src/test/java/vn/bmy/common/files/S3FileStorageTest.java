package vn.bmy.common.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.util.unit.DataSize;

import vn.bmy.common.error.DomainException;

/**
 * Phần của {@link S3FileStorage} không cần kho (ký không gọi mạng): cô lập khóa theo tiền tố, hình dạng khóa, và
 * giới hạn tệp do chính {@code presignUpload} áp, không cần gọi {@link UploadPolicy#check} trước.
 */
class S3FileStorageTest {

    private static final long MIB = 1024 * 1024;

    private final S3FileStorage storage = new S3FileStorage(new FilesProperties("http://files.invalid:9000", null,
            "us-east-1", "bmy-files", "bmy-test", "bi-mat-khong-lo", "leasing", Duration.ofMinutes(15),
            Duration.ofMinutes(10), Map.of("id-photo", new FilesProperties.KindLimit(
                    List.of("image/jpeg", "image/png", "image/heic"), DataSize.ofMegabytes(10)))));

    @AfterEach
    void close() {
        storage.close();
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }

    /** Khóa bị mọi phương thức nhận khóa từ chối. */
    private void assertRejectedEverywhere(String key) {
        List<Consumer<String>> calls = List.of(
                k -> storage.presignUpload(k, "image/jpeg", 1024),
                storage::presignDownload,
                storage::stat,
                storage::delete);
        for (Consumer<String> call : calls) {
            assertThatThrownBy(() -> call.accept(key)).as(key).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void newKeyHasPrefixKindAndUuid() {
        assertThat(storage.newKey("id-photo")).matches("leasing/id-photo/[0-9a-f-]{36}");
    }

    @Test
    void newKeyRejectsUnsafeKind() {
        for (String kind : new String[] {"../x", "A", "", "a/b", "id photo"}) {
            assertThatThrownBy(() -> storage.newKey(kind)).as(kind).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> storage.newKey(null)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void keyOfOtherPrefixIsRejected() {
        assertRejectedEverywhere("finance/id-photo/" + uuid());
    }

    @Test
    void keyWithLongerPrefixSharingTheStartIsRejected() {
        assertRejectedEverywhere("leasing-x/id-photo/" + uuid());
    }

    @Test
    void keyWithDotDotIsRejected() {
        assertRejectedEverywhere("leasing/../finance/" + uuid());
        assertRejectedEverywhere("leasing/id-photo/../../finance/id-photo/" + uuid());
    }

    @Test
    void malformedKeyIsRejected() {
        assertRejectedEverywhere("leasing/id-photo/not-a-uuid");
        assertRejectedEverywhere("leasing/id-photo");
        assertRejectedEverywhere("leasing/ID-PHOTO/" + uuid());
        assertRejectedEverywhere("leasing/id-photo/" + uuid() + "/x");
        assertRejectedEverywhere("/leasing/id-photo/" + uuid());
        assertRejectedEverywhere(null);
    }

    @Test
    void presignUploadRefusesUnknownKindByItself() {
        assertPolicyRefusal(() -> storage.presignUpload("leasing/selfie/" + uuid(), "image/jpeg", 1024),
                "FILE_KIND_UNKNOWN");
    }

    @Test
    void presignUploadRefusesTypeNotAllowedByItself() {
        assertPolicyRefusal(() -> storage.presignUpload(storage.newKey("id-photo"), "text/html", 1024),
                "FILE_TYPE_NOT_ALLOWED");
    }

    @Test
    void presignUploadRefusesOversizeByItself() {
        assertPolicyRefusal(() -> storage.presignUpload(storage.newKey("id-photo"), "image/jpeg", 10 * MIB + 1),
                "FILE_TOO_LARGE");
    }

    @Test
    void presignUploadRefusesZeroSizeByItself() {
        assertPolicyRefusal(() -> storage.presignUpload(storage.newKey("id-photo"), "image/jpeg", 0),
                "FILE_SIZE_INVALID");
    }

    @Test
    void presignUploadSignsTheNormalizedContentType() {
        PresignedUpload up = storage.presignUpload(storage.newKey("id-photo"), " IMAGE/JPEG ", 1024);
        assertThat(up.headers()).containsEntry("content-type", "image/jpeg");
    }

    private static void assertPolicyRefusal(org.assertj.core.api.ThrowableAssert.ThrowingCallable call, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(DomainException.class, e -> {
            assertThat(e.getCode()).isEqualTo(code);
            assertThat(e.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        });
    }
}
