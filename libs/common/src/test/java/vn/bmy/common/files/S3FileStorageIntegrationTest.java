package vn.bmy.common.files;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.util.unit.DataSize;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

/**
 * {@link S3FileStorage} trên kho S3 thật: {@code pgsty/minio} (cùng digest với Compose) trong container.
 *
 * <p>Tải lên và tải xuống đi bằng {@link HttpClient} của JDK như trình duyệt: chỉ gửi đường đã ký và các tiêu đề
 * {@link PresignedUpload#headers()}, không có thông tin đăng nhập kho. {@code HttpClient} (như trình duyệt) tự đặt
 * {@code Content-Length} theo thân thật và {@code Host} theo địa chỉ, nên hai tiêu đề này không chép từ
 * {@code headers()}.
 */
@ExtendWith(OutputCaptureExtension.class)
class S3FileStorageIntegrationTest {

    private static final String ACCESS_KEY = "bmy-test-access";
    private static final String SECRET_KEY = "bmy-test-secret-9f3a7c";
    private static final String BUCKET = "bmy-files";

    /** Hạn của đường ký dùng để kiểm "hết hạn thì bị từ chối". */
    private static final int SHORT_TTL_SECONDS = 3;

    /** Chờ thêm sau hạn: phủ việc cắt {@code X-Amz-Date} về giây nguyên và lệch đồng hồ giữa máy và máy ảo Docker. */
    private static final int EXPIRY_MARGIN_SECONDS = 3;

    @SuppressWarnings("resource")
    private static final GenericContainer<?> MINIO = new GenericContainer<>(
            "pgsty/minio@sha256:b6bfe7239bfc83fb90d31612d9704d86039dd714f7904b3f1ad68f211e602372")
            .withCommand("server /data")
            .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
            .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    /** Tiêu đề do máy khách HTTP tự đặt (JDK và trình duyệt đều không cho đặt tay). */
    private static final Set<String> SET_BY_CLIENT = Set.of("content-length", "host");

    private static S3FileStorage storage;

    @BeforeAll
    static void startStore() {
        MINIO.start();
        try (S3Client admin = S3Client.builder()
                .endpointOverride(URI.create(endpoint()))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(ACCESS_KEY, SECRET_KEY)))
                .forcePathStyle(true)
                .build()) {
            admin.createBucket(b -> b.bucket(BUCKET));
        }
        storage = new S3FileStorage(props(endpoint(), null, Duration.ofMinutes(15), Duration.ofMinutes(10)));
    }

    private static String endpoint() {
        return "http://localhost:" + MINIO.getMappedPort(9000);
    }

    private static FilesProperties props(String endpoint, String publicEndpoint, Duration uploadTtl, Duration downloadTtl) {
        return new FilesProperties(endpoint, publicEndpoint, "us-east-1", BUCKET, ACCESS_KEY, SECRET_KEY, "test",
                uploadTtl, downloadTtl, Map.of("id-photo", new FilesProperties.KindLimit(
                        List.of("image/jpeg", "image/png", "image/heic"), DataSize.ofMegabytes(10))));
    }

    private static byte[] randomBytes(int size) {
        byte[] data = new byte[size];
        ThreadLocalRandom.current().nextBytes(data);
        return data;
    }

    /** PUT như trình duyệt: các tiêu đề đã ký (trừ hai tiêu đề máy khách tự đặt), {@code Content-Type} cho trước. */
    private static HttpResponse<String> put(PresignedUpload up, String contentType, byte[] body) throws Exception {
        return put(up.url(), up, contentType, body);
    }

    private static HttpResponse<String> put(URI url, PresignedUpload up, String contentType, byte[] body)
            throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(url).PUT(HttpRequest.BodyPublishers.ofByteArray(body));
        up.headers().forEach((name, value) -> {
            if (!SET_BY_CLIENT.contains(name.toLowerCase()) && !name.equalsIgnoreCase("content-type")) {
                request.header(name, value);
            }
        });
        request.header("Content-Type", contentType);
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<byte[]> get(URI url) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(url).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void uploadThroughPresignedUrlThenStatAndDownload(CapturedOutput output) throws Exception {
        String key = storage.newKey("id-photo");
        assertThat(key).matches("test/id-photo/[0-9a-f-]{36}");
        byte[] data = randomBytes(1024);
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", data.length);
        // Hợp đồng với giao diện: đúng ba tiêu đề đã ký phải gửi kèm.
        assertThat(up.headers()).containsOnly(Map.entry("content-type", "image/jpeg"),
                Map.entry("content-length", "1024"), Map.entry("if-none-match", "*"));
        assertThat(put(up, "image/jpeg", data).statusCode()).isEqualTo(200);
        assertThat(storage.stat(key)).contains(new StoredFile(key, 1024, "image/jpeg"));
        URI download = storage.presignDownload(key);
        assertThat(get(download).body()).isEqualTo(data);

        // Đường đã ký (SigV4) mang mã tài khoản kho, không bí mật, đây là cách S3 nhận ra người ký.
        assertThat(up.url().getQuery()).contains("X-Amz-Credential=" + ACCESS_KEY + "/");
        // Khóa bí mật của kho không đi tới máy khách (đường, tiêu đề) và không vào log.
        assertThat(up.url().toString()).doesNotContain(SECRET_KEY);
        assertThat(up.headers().toString()).doesNotContain(SECRET_KEY);
        assertThat(download.toString()).doesNotContain(SECRET_KEY);
        assertThat(output.getAll()).doesNotContain(SECRET_KEY);
    }

    @Test
    void uploadWithOtherSizeIsRejectedByStore() throws Exception {
        String key = storage.newKey("id-photo");
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", 1024);
        assertThat(put(up, "image/jpeg", randomBytes(1000)).statusCode()).isEqualTo(403);
        assertThat(storage.stat(key)).isEmpty();
    }

    @Test
    void uploadWithOtherContentTypeIsRejectedByStore() throws Exception {
        String key = storage.newKey("id-photo");
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", 1024);
        assertThat(put(up, "image/png", randomBytes(1024)).statusCode()).isEqualTo(403);
        assertThat(storage.stat(key)).isEmpty();
    }

    /**
     * Hạn {@value #SHORT_TTL_SECONDS} giây, chờ thêm {@value #EXPIRY_MARGIN_SECONDS} giây: đủ rộng để đồng hồ của máy
     * ảo Docker chậm hơn máy chạy test vẫn thấy đường đã hết hạn.
     */
    @Test
    void expiredUploadUrlIsRejected() throws Exception {
        S3FileStorage shortLived = new S3FileStorage(
                props(endpoint(), null, Duration.ofSeconds(SHORT_TTL_SECONDS), Duration.ofMinutes(10)));
        String key = shortLived.newKey("id-photo");
        PresignedUpload up = shortLived.presignUpload(key, "image/jpeg", 1024);
        Thread.sleep((SHORT_TTL_SECONDS + EXPIRY_MARGIN_SECONDS) * 1000L);
        assertThat(put(up, "image/jpeg", randomBytes(1024)).statusCode()).isEqualTo(403);
        assertThat(storage.stat(key)).isEmpty();
    }

    @Test
    void expiresAtMatchesTtl() {
        Instant expected = Instant.now().plus(Duration.ofMinutes(15));
        PresignedUpload up = storage.presignUpload(storage.newKey("id-photo"), "image/jpeg", 1024);
        assertThat(up.expiresAt()).isBetween(expected.minusSeconds(5), expected.plusSeconds(5));
    }

    @Test
    void deleteRemovesFileAndMissingDeleteIsQuiet() throws Exception {
        String key = storage.newKey("id-photo");
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", 16);
        assertThat(put(up, "image/jpeg", randomBytes(16)).statusCode()).isEqualTo(200);
        assertThat(storage.stat(key)).isPresent();
        storage.delete(key);
        assertThat(storage.stat(key)).isEmpty();
        assertThatCode(() -> storage.delete(key)).doesNotThrowAnyException();
    }

    @Test
    void readReturnsBytesUpToLimit() throws Exception {
        String key = storage.newKey("id-photo");
        byte[] data = randomBytes(2048);
        assertThat(put(storage.presignUpload(key, "image/jpeg", data.length), "image/jpeg", data).statusCode())
                .isEqualTo(200);
        assertThat(storage.read(key, 2048)).hasValueSatisfying(bytes -> assertThat(bytes).isEqualTo(data));
        assertThatThrownBy(() -> storage.read(key, 2047)).isInstanceOf(IllegalStateException.class);
        assertThat(storage.read(storage.newKey("id-photo"), 2048)).isEmpty();
        assertThatThrownBy(() -> storage.read("finance/id-photo/" + java.util.UUID.randomUUID(), 10))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void presignedUrlUsesPublicEndpoint() throws Exception {
        String publicEndpoint = "http://127.0.0.1:" + MINIO.getMappedPort(9000);
        S3FileStorage behindProxy = new S3FileStorage(
                props(endpoint(), publicEndpoint, Duration.ofMinutes(15), Duration.ofMinutes(10)));
        String key = behindProxy.newKey("id-photo");
        byte[] data = randomBytes(256);
        PresignedUpload up = behindProxy.presignUpload(key, "image/jpeg", data.length);
        assertThat(up.url().toString()).startsWith(publicEndpoint + "/");
        assertThat(put(up, "image/jpeg", data).statusCode()).isEqualTo(200);
        assertThat(behindProxy.stat(key)).contains(new StoredFile(key, 256, "image/jpeg"));
        assertThat(behindProxy.presignDownload(key).toString()).startsWith(publicEndpoint + "/");
    }

    /** Thêm ngoài brief: chữ ký phủ đường dẫn, nên đường đã ký cho một khóa không ghi được khóa khác. */
    @Test
    void uploadUrlCannotWriteOtherKey() throws Exception {
        String key = storage.newKey("id-photo");
        String otherKey = storage.newKey("id-photo");
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", 64);
        URI other = URI.create(up.url().toString().replace(key, otherKey));
        assertThat(other).isNotEqualTo(up.url());
        assertThat(put(other, up, "image/jpeg", randomBytes(64)).statusCode()).isEqualTo(403);
        assertThat(storage.stat(otherKey)).isEmpty();
        assertThat(storage.stat(key)).isEmpty();
    }

    /**
     * Đường tải lên ghi một lần ({@code If-None-Match: *} nằm trong chữ ký): lần {@code PUT} thứ hai trong hạn bị kho
     * từ chối (412), tệp giữ nguyên bản đầu.
     */
    @Test
    void uploadUrlIsWriteOnce() throws Exception {
        String key = storage.newKey("id-photo");
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", 64);
        byte[] first = randomBytes(64);
        byte[] second = randomBytes(64);
        assertThat(put(up, "image/jpeg", first).statusCode()).isEqualTo(200);
        assertThat(put(up, "image/jpeg", second).statusCode()).isEqualTo(412);
        assertThat(get(storage.presignDownload(key)).body()).isEqualTo(first);
    }

    /** Ký mới cho một khóa đã có tệp cũng không ghi đè được tệp đó. */
    @Test
    void existingFileCannotBeOverwrittenByNewSignature() throws Exception {
        String key = storage.newKey("id-photo");
        byte[] first = randomBytes(64);
        assertThat(put(storage.presignUpload(key, "image/jpeg", 64), "image/jpeg", first).statusCode()).isEqualTo(200);
        PresignedUpload again = storage.presignUpload(key, "image/jpeg", 64);
        assertThat(put(again, "image/jpeg", randomBytes(64)).statusCode()).isEqualTo(412);
        assertThat(get(storage.presignDownload(key)).body()).isEqualTo(first);
    }

    /** Bỏ tiêu đề {@code If-None-Match} đã ký thì kho từ chối: người tải lên không gỡ được điều kiện ghi một lần. */
    @Test
    void droppingIfNoneMatchHeaderIsRejected() throws Exception {
        String key = storage.newKey("id-photo");
        PresignedUpload up = storage.presignUpload(key, "image/jpeg", 64);
        Map<String, String> withoutCondition = new java.util.HashMap<>(up.headers());
        withoutCondition.remove("if-none-match");
        PresignedUpload stripped = new PresignedUpload(up.key(), up.url(), withoutCondition, up.expiresAt());
        // pgsty/minio trả 400 (không phải 403) với mã AccessDenied: "There were headers present in the request which
        // were not signed".
        HttpResponse<String> response = put(stripped, "image/jpeg", randomBytes(64));
        assertThat(response.statusCode()).isEqualTo(400);
        assertThat(response.body()).contains("<Code>AccessDenied</Code>");
        assertThat(storage.stat(key)).isEmpty();
    }

    /**
     * Thêm ngoài brief: đường tải xuống dùng được trong hạn, mang đúng {@code download-ttl}, rồi bị kho từ chối khi hết
     * hạn. "Dùng được" kiểm trên đường hạn dài: SigV4 cắt {@code X-Amz-Date} về giây nguyên, nên một đường hạn ngắn ký
     * ở cuối một giây có thể đã hết hạn ngay lần gọi đầu (thêm lệch đồng hồ giữa máy và máy ảo Docker). Phía hết hạn
     * dùng hạn {@value #SHORT_TTL_SECONDS} giây và chờ thêm {@value #EXPIRY_MARGIN_SECONDS} giây.
     */
    @Test
    void downloadUrlLivesForDownloadTtl() throws Exception {
        String key = storage.newKey("id-photo");
        byte[] data = randomBytes(32);
        assertThat(put(storage.presignUpload(key, "image/jpeg", 32), "image/jpeg", data).statusCode()).isEqualTo(200);
        URI longLived = storage.presignDownload(key);
        assertThat(longLived.getQuery()).contains("X-Amz-Expires=600");
        HttpResponse<byte[]> inTime = get(longLived);
        assertThat(inTime.statusCode()).isEqualTo(200);
        assertThat(inTime.body()).isEqualTo(data);

        S3FileStorage shortLived = new S3FileStorage(
                props(endpoint(), null, Duration.ofMinutes(15), Duration.ofSeconds(SHORT_TTL_SECONDS)));
        URI download = shortLived.presignDownload(key);
        assertThat(download.getQuery()).contains("X-Amz-Expires=" + SHORT_TTL_SECONDS);
        Thread.sleep((SHORT_TTL_SECONDS + EXPIRY_MARGIN_SECONDS) * 1000L);
        assertThat(get(download).statusCode()).isEqualTo(403);
    }
}
