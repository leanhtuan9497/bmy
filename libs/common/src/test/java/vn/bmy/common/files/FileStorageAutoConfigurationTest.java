package vn.bmy.common.files;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** Điều kiện bật của {@link FileStorageAutoConfiguration}, không cần container (không gọi tới kho lúc khởi động). */
class FileStorageAutoConfigurationTest {

    private static final String SECRET = "bi-mat-khong-duoc-lo-123";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(FileStorageAutoConfiguration.class));

    @Test
    void noEndpointMeansNoBean() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(FileStorage.class);
            assertThat(context).doesNotHaveBean(UploadPolicy.class);
        });
    }

    @Test
    void fullConfigCreatesStorageAndPolicy() {
        runner.withPropertyValues(
                        "bmy.files.endpoint=http://files.invalid:9000",
                        "bmy.files.access-key=bmy-test",
                        "bmy.files.secret-key=" + SECRET,
                        "bmy.files.prefix=leasing",
                        "bmy.files.kinds.id-photo.content-types=image/jpeg,image/png,image/heic",
                        "bmy.files.kinds.id-photo.max-size=10MB")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(FileStorage.class);
                    assertThat(context).hasSingleBean(UploadPolicy.class);
                });
    }

    @Test
    void missingAccessKeyFailsWithPropertyName() {
        runner.withPropertyValues(
                        "bmy.files.endpoint=http://files.invalid:9000",
                        "bmy.files.secret-key=" + SECRET,
                        "bmy.files.prefix=leasing")
                .run(context -> assertThat(context).getFailure()
                        .rootCause().hasMessageContaining("bmy.files.access-key"));
    }

    private ApplicationContextRunner base() {
        return runner.withPropertyValues(
                "bmy.files.endpoint=http://files.invalid:9000",
                "bmy.files.access-key=bmy-test",
                "bmy.files.secret-key=" + SECRET,
                "bmy.files.prefix=leasing");
    }

    @Test
    void kindWithoutMaxSizeFailsFast() {
        base().withPropertyValues("bmy.files.kinds.id-photo.content-types=image/jpeg")
                .run(context -> assertThat(context).getFailure()
                        .rootCause().hasMessageContaining("bmy.files.kinds.id-photo.max-size"));
    }

    @Test
    void kindWithoutContentTypesFailsFast() {
        base().withPropertyValues("bmy.files.kinds.id-photo.max-size=10MB")
                .run(context -> assertThat(context).getFailure()
                        .rootCause().hasMessageContaining("bmy.files.kinds.id-photo.content-types"));
    }

    @Test
    void unsafePrefixFailsFast() {
        for (String prefix : new String[] {"leasing/x", "..", "Leasing", "a b"}) {
            base().withPropertyValues("bmy.files.prefix=" + prefix)
                    .run(context -> assertThat(context).getFailure()
                            .rootCause().hasMessageContaining("bmy.files.prefix"));
        }
    }

    /** Thêm ngoài brief: cấu hình có thể bị in ra log (ví dụ khi gỡ lỗi); khóa bí mật không được lộ theo. */
    @Test
    void secretKeyIsNotInToString() {
        runner.withPropertyValues(
                        "bmy.files.endpoint=http://files.invalid:9000",
                        "bmy.files.access-key=bmy-test",
                        "bmy.files.secret-key=" + SECRET,
                        "bmy.files.prefix=leasing")
                .run(context -> {
                    String text = context.getBean(FilesProperties.class).toString();
                    assertThat(text).doesNotContain(SECRET).contains("leasing");
                });
    }
}
