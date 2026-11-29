package vn.bmy.common.files;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;

/**
 * {@link FileStorage} qua giao thức S3 (AWS SDK cho Java v2), đường dẫn kiểu path-style.
 *
 * <p>Hai máy khách: {@link S3Client} nối {@code endpoint} (dịch vụ đọc thông tin và xóa tệp), {@link S3Presigner}
 * ký theo {@code publicEndpoint} (đường cho trình duyệt). Ký không gọi mạng. Thông tin đăng nhập kho chỉ nằm trong
 * hai máy khách này: đường đã ký mang mã tài khoản ({@code X-Amz-Credential}) và chữ ký, không mang khóa bí mật.
 *
 * <p>Đường tải lên ký kèm {@code Content-Type} và {@code Content-Length}: kho từ chối (403) yêu cầu {@code PUT} có
 * kiểu hay kích thước khác đã ký, và không để lại tệp nào.
 */
public class S3FileStorage implements FileStorage, AutoCloseable {

    private static final Pattern KIND = Pattern.compile("[a-z0-9][a-z0-9-]*");

    private final FilesProperties properties;
    private final S3Client client;
    private final S3Presigner presigner;

    public S3FileStorage(FilesProperties properties) {
        this.properties = properties;
        StaticCredentialsProvider credentials = StaticCredentialsProvider.create(
                AwsBasicCredentials.create(properties.accessKey(), properties.secretKey()));
        Region region = Region.of(properties.region());
        this.client = S3Client.builder()
                .endpointOverride(URI.create(properties.endpoint()))
                .region(region)
                .credentialsProvider(credentials)
                .forcePathStyle(true)
                .build();
        this.presigner = S3Presigner.builder()
                .endpointOverride(URI.create(properties.effectivePublicEndpoint()))
                .region(region)
                .credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(true).build())
                .build();
    }

    @Override
    public String newKey(String kind) {
        if (kind == null || !KIND.matcher(kind).matches()) {
            throw new IllegalArgumentException("Tên loại tệp chỉ gồm chữ thường, số và dấu gạch ngang: " + kind);
        }
        return properties.prefix() + "/" + kind + "/" + UUID.randomUUID();
    }

    @Override
    public PresignedUpload presignUpload(String key, String contentType, long sizeBytes) {
        requireOwnKey(key);
        if (contentType == null || contentType.isBlank()) {
            throw new IllegalArgumentException("Thiếu kiểu nội dung của tệp");
        }
        if (sizeBytes <= 0) {
            throw new IllegalArgumentException("Kích thước tệp phải lớn hơn 0");
        }
        PresignedPutObjectRequest signed = presigner.presignPutObject(p -> p
                .signatureDuration(properties.uploadTtl())
                .putObjectRequest(r -> r.bucket(properties.bucket()).key(key)
                        .contentType(contentType)
                        .contentLength(sizeBytes)));
        Map<String, String> headers = new LinkedHashMap<>();
        signed.signedHeaders().forEach((name, values) -> {
            if (!name.equalsIgnoreCase("host")) {
                headers.put(name.toLowerCase(Locale.ROOT), String.join(",", values));
            }
        });
        requireSigned(headers, "content-type");
        requireSigned(headers, "content-length");
        return new PresignedUpload(key, toUri(signed.url()), headers, signed.expiration());
    }

    @Override
    public URI presignDownload(String key) {
        requireOwnKey(key);
        return toUri(presigner.presignGetObject(p -> p
                .signatureDuration(properties.downloadTtl())
                .getObjectRequest(r -> r.bucket(properties.bucket()).key(key))).url());
    }

    @Override
    public Optional<StoredFile> stat(String key) {
        requireOwnKey(key);
        try {
            HeadObjectResponse head = client.headObject(r -> r.bucket(properties.bucket()).key(key));
            return Optional.of(new StoredFile(key, head.contentLength(), head.contentType()));
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    @Override
    public void delete(String key) {
        requireOwnKey(key);
        // S3 trả thành công cả khi không có tệp.
        client.deleteObject(r -> r.bucket(properties.bucket()).key(key));
    }

    @Override
    public void close() {
        presigner.close();
        client.close();
    }

    /** Dịch vụ chỉ đụng tới tệp trong tiền tố của nó (6.8). */
    private void requireOwnKey(String key) {
        if (key == null || !key.startsWith(properties.prefix() + "/") || key.contains("..")) {
            throw new IllegalArgumentException("Khóa tệp không thuộc tiền tố của dịch vụ: " + key);
        }
    }

    /**
     * Bảo đảm tiêu đề đã nằm trong chữ ký: nếu bản SDK đổi cách ký mà bỏ nó đi, kho sẽ không còn chặn tệp sai kiểu
     * hay sai kích thước, nên thà lỗi ngay ở đây.
     */
    private static void requireSigned(Map<String, String> headers, String name) {
        if (!headers.containsKey(name)) {
            throw new IllegalStateException("Đường tải lên không ký tiêu đề " + name + "; kho sẽ không chặn được tệp sai");
        }
    }

    private static URI toUri(java.net.URL url) {
        try {
            return url.toURI();
        } catch (java.net.URISyntaxException e) {
            throw new IllegalStateException("Đường đã ký không hợp lệ", e);
        }
    }

    /** Không lộ khóa bí mật ({@link FilesProperties#toString()} che nó). */
    @Override
    public String toString() {
        return "S3FileStorage[" + properties + "]";
    }
}
