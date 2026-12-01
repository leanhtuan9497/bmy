package vn.bmy.common.files;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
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
 * <p>Thư viện tự áp, không phụ thuộc bên gọi:
 * <ul>
 *   <li>Khóa phải đúng dạng {@code <prefix>/<loại>/<uuid>} của chính dịch vụ, ở mọi phương thức.</li>
 *   <li>{@code presignUpload} áp {@link UploadPolicy} cho loại đọc từ khóa trước khi ký, và ký kiểu nội dung đã chuẩn
 *       hóa (giá trị chính sách đã nhận).</li>
 *   <li>Đường tải lên ký kèm {@code Content-Type}, {@code Content-Length} và {@code If-None-Match: *}: kho từ chối
 *       yêu cầu {@code PUT} khác kiểu hay kích thước (403, không để lại tệp), và không cho ghi đè tệp đã có (412),
 *       nên mỗi đường chỉ ghi được một lần.</li>
 * </ul>
 */
public class S3FileStorage implements FileStorage, AutoCloseable {

    /** Tiền tố hợp lệ: một đoạn đường dẫn, không có {@code /} hay {@code ..}. */
    private static final Pattern PREFIX = Pattern.compile("[a-z0-9-]+");

    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    /** Các tiêu đề phải nằm trong chữ ký của đường tải lên; thiếu cái nào thì kho không chặn được điều tương ứng. */
    private static final String[] REQUIRED_SIGNED_HEADERS = {"content-type", "content-length", "if-none-match"};

    private final FilesProperties properties;
    private final UploadPolicy policy;
    private final Pattern keyShape;
    private final S3Client client;
    private final S3Presigner presigner;

    /**
     * @throws IllegalStateException khi {@code prefix} không hợp lệ hay {@code kinds} cấu hình sai
     */
    public S3FileStorage(FilesProperties properties) {
        if (properties.prefix() == null || !PREFIX.matcher(properties.prefix()).matches()) {
            throw new IllegalStateException(
                    "Cấu hình bmy.files.prefix chỉ gồm chữ thường, số và dấu gạch ngang: " + properties.prefix());
        }
        this.properties = properties;
        this.policy = new UploadPolicy(properties.kinds());
        this.keyShape = Pattern.compile(
                Pattern.quote(properties.prefix()) + "/(" + UploadPolicy.KIND.pattern() + ")/" + UUID_PATTERN);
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
        if (kind == null || !UploadPolicy.KIND.matcher(kind).matches()) {
            throw new IllegalArgumentException("Tên loại tệp chỉ gồm chữ thường, số và dấu gạch ngang: " + kind);
        }
        return properties.prefix() + "/" + kind + "/" + UUID.randomUUID();
    }

    /**
     * Áp {@link UploadPolicy} cho loại tệp đọc từ khóa (ném {@code DomainException} 400 như {@link UploadPolicy#check}),
     * rồi ký. Kiểu nội dung được ký ở dạng chuẩn (bỏ khoảng trắng, chữ thường).
     */
    @Override
    public PresignedUpload presignUpload(String key, String contentType, long sizeBytes) {
        String kind = kindOf(key);
        policy.check(kind, contentType, sizeBytes);
        String signedType = UploadPolicy.normalize(contentType);
        PresignedPutObjectRequest signed = presigner.presignPutObject(p -> p
                .signatureDuration(properties.uploadTtl())
                .putObjectRequest(r -> r.bucket(properties.bucket()).key(key)
                        .contentType(signedType)
                        .contentLength(sizeBytes)
                        .ifNoneMatch("*")));
        Map<String, String> headers = new LinkedHashMap<>();
        signed.signedHeaders().forEach((name, values) -> {
            if (!name.equalsIgnoreCase("host")) {
                headers.put(name.toLowerCase(Locale.ROOT), String.join(",", values));
            }
        });
        for (String name : REQUIRED_SIGNED_HEADERS) {
            if (!headers.containsKey(name)) {
                throw new IllegalStateException("Đường tải lên không ký tiêu đề " + name + "; kho sẽ không chặn được tệp sai");
            }
        }
        return new PresignedUpload(key, toUri(signed.url()), headers, signed.expiration());
    }

    @Override
    public URI presignDownload(String key) {
        kindOf(key);
        return toUri(presigner.presignGetObject(p -> p
                .signatureDuration(properties.downloadTtl())
                .getObjectRequest(r -> r.bucket(properties.bucket()).key(key))).url());
    }

    @Override
    public Optional<StoredFile> stat(String key) {
        kindOf(key);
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
        kindOf(key);
        // S3 trả thành công cả khi không có tệp.
        client.deleteObject(r -> r.bucket(properties.bucket()).key(key));
    }

    /**
     * Đọc tối đa {@code maxBytes} byte: tệp khai lớn hơn thì dừng ngay (không tải), không khai mà đọc vượt thì dừng ở
     * byte thứ {@code maxBytes + 1}; cả hai ném {@link IllegalStateException}. Không có tệp: rỗng.
     */
    @Override
    public Optional<byte[]> read(String key, long maxBytes) {
        kindOf(key);
        if (maxBytes < 0 || maxBytes > Integer.MAX_VALUE - 16) {
            throw new IllegalArgumentException("Giới hạn đọc không hợp lệ: " + maxBytes);
        }
        try (ResponseInputStream<GetObjectResponse> in = client.getObject(
                r -> r.bucket(properties.bucket()).key(key))) {
            Long declared = in.response().contentLength();
            if (declared != null && declared > maxBytes) {
                in.abort();
                throw new IllegalStateException("Tệp lớn hơn giới hạn đọc " + maxBytes + " byte");
            }
            byte[] data = in.readNBytes((int) maxBytes + 1);
            if (data.length > maxBytes) {
                in.abort();
                throw new IllegalStateException("Tệp lớn hơn giới hạn đọc " + maxBytes + " byte");
            }
            return Optional.of(data);
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        } catch (IOException e) {
            throw new UncheckedIOException("Không đọc được tệp trên kho", e);
        }
    }

    @Override
    public void close() {
        presigner.close();
        client.close();
    }

    /**
     * Loại tệp của một khóa đúng dạng {@code <prefix>/<loại>/<uuid>} của dịch vụ này (6.8: dịch vụ không đụng tệp của
     * dịch vụ khác). Khóa khác dạng (tiền tố khác, {@code ..}, thiếu đoạn, không phải UUID) là lỗi lập trình:
     * {@link IllegalArgumentException}.
     */
    private String kindOf(String key) {
        Matcher matcher = key == null ? null : keyShape.matcher(key);
        if (matcher == null || !matcher.matches()) {
            throw new IllegalArgumentException("Khóa tệp không đúng dạng " + properties.prefix() + "/<loại>/<uuid>: " + key);
        }
        return matcher.group(1);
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
