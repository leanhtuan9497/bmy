package vn.bmy.common.files;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Cấu hình {@code bmy.files.*} của kho tệp (Q-42, Q-43).
 *
 * @param endpoint       địa chỉ kho mà dịch vụ gọi tới (ví dụ {@code http://minio:9000}); có thuộc tính này thì
 *                       {@link FileStorageAutoConfiguration} bật
 * @param publicEndpoint địa chỉ kho mà trình duyệt thấy (ví dụ {@code http://localhost:9000}); đường đã ký theo địa
 *                       chỉ này, vì chữ ký S3 gồm cả tên máy. Mặc định bằng {@code endpoint}
 * @param region         vùng dùng để ký (mặc định {@code us-east-1}; MinIO nhận mọi giá trị)
 * @param bucket         bucket chung (mặc định {@code bmy-files})
 * @param accessKey      mã tài khoản kho của dịch vụ (bắt buộc)
 * @param secretKey      khóa bí mật của tài khoản đó (bắt buộc); không bao giờ rời dịch vụ, không vào log
 * @param prefix         tiền tố khóa của dịch vụ, ví dụ {@code leasing} (bắt buộc)
 * @param uploadTtl      hạn của đường tải lên (mặc định 15 phút)
 * @param downloadTtl    hạn của đường tải xuống (mặc định 10 phút)
 * @param kinds          giới hạn theo loại tệp, khóa là tên loại (ví dụ {@code id-photo})
 */
@ConfigurationProperties("bmy.files")
public record FilesProperties(String endpoint, String publicEndpoint, @DefaultValue("us-east-1") String region,
        @DefaultValue("bmy-files") String bucket, String accessKey, String secretKey, String prefix,
        @DefaultValue("15m") Duration uploadTtl, @DefaultValue("10m") Duration downloadTtl,
        Map<String, KindLimit> kinds) {

    public FilesProperties {
        kinds = kinds == null ? Map.of() : Map.copyOf(kinds);
    }

    /**
     * Giới hạn của một loại tệp.
     *
     * @param contentTypes kiểu nội dung được nhận (so không phân biệt hoa thường)
     * @param maxSize      kích thước tối đa
     */
    public record KindLimit(List<String> contentTypes, DataSize maxSize) {

        public KindLimit {
            contentTypes = contentTypes == null ? List.of() : List.copyOf(contentTypes);
        }
    }

    /** Địa chỉ dùng để ký đường cho trình duyệt. */
    public String effectivePublicEndpoint() {
        return publicEndpoint == null || publicEndpoint.isBlank() ? endpoint : publicEndpoint;
    }

    /** Không in khóa bí mật (cấu hình có thể bị ghi ra log khi gỡ lỗi). */
    @Override
    public String toString() {
        return "FilesProperties[endpoint=" + endpoint + ", publicEndpoint=" + publicEndpoint + ", region=" + region
                + ", bucket=" + bucket + ", accessKey=" + accessKey + ", secretKey=" + (secretKey == null ? null : "******")
                + ", prefix=" + prefix + ", uploadTtl=" + uploadTtl + ", downloadTtl=" + downloadTtl
                + ", kinds=" + kinds + "]";
    }
}
