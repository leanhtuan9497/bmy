package vn.bmy.common.files;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Tự cấu hình kho tệp. Chỉ bật khi dịch vụ có AWS SDK S3 trên classpath (phụ thuộc {@code optional} của thư viện,
 * dịch vụ tự khai) <b>và</b> đặt {@code bmy.files.endpoint}. Dịch vụ không lưu tệp không bị ảnh hưởng.
 *
 * <p>Thiếu {@code bmy.files.access-key}, {@code secret-key} hay {@code prefix} thì ứng dụng không khởi động, lỗi nêu
 * tên thuộc tính. Lúc khởi động không gọi tới kho.
 */
@AutoConfiguration
@ConditionalOnClass(name = "software.amazon.awssdk.services.s3.S3Client")
@ConditionalOnProperty(prefix = "bmy.files", name = "endpoint")
@EnableConfigurationProperties(FilesProperties.class)
public class FileStorageAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(FileStorage.class)
    S3FileStorage bmyFileStorage(FilesProperties properties) {
        require(properties.accessKey(), "bmy.files.access-key");
        require(properties.secretKey(), "bmy.files.secret-key");
        require(properties.prefix(), "bmy.files.prefix");
        return new S3FileStorage(properties);
    }

    /** Cùng giới hạn mà {@link S3FileStorage} tự áp khi ký; dịch vụ dùng nó để trả 400 sớm. */
    @Bean
    @ConditionalOnMissingBean
    UploadPolicy bmyUploadPolicy(FilesProperties properties) {
        return new UploadPolicy(properties.kinds());
    }

    private static void require(String value, String property) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("Thiếu cấu hình kho tệp " + property
                    + " (đặt qua biến môi trường của dịch vụ)");
        }
    }
}
