package vn.bmy.leasing.controller;

import java.net.URI;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;

import vn.bmy.common.test.IntegrationTestBase;

/**
 * Lớp cha của test cần kho tệp thật: một container {@code pgsty/minio} (cùng digest với Compose) cho cả JVM, bucket
 * tạo một lần, và các thuộc tính {@code bmy.files.*} trỏ tới nó. Đổi thuộc tính nên lớp con có Spring context riêng.
 */
abstract class LeasingFilesTestBase extends IntegrationTestBase {

    static final String ACCESS_KEY = "bmy-test-access";
    static final String SECRET_KEY = "bmy-test-secret-9f3a7c";
    static final String BUCKET = "bmy-files";

    @SuppressWarnings("resource")
    private static final GenericContainer<?> MINIO = new GenericContainer<>(
            "pgsty/minio@sha256:b6bfe7239bfc83fb90d31612d9704d86039dd714f7904b3f1ad68f211e602372")
            .withCommand("server /data")
            .withEnv("MINIO_ROOT_USER", ACCESS_KEY)
            .withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
            .withExposedPorts(9000)
            .waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));

    static {
        MINIO.start();
        try (S3Client admin = admin()) {
            admin.createBucket(b -> b.bucket(BUCKET));
        }
    }

    static String endpoint() {
        return "http://localhost:" + MINIO.getMappedPort(9000);
    }

    /** Máy khách S3 với tài khoản gốc, để test ghi thẳng một tệp (không qua đường ký). */
    static S3Client admin() {
        return S3Client.builder()
                .endpointOverride(URI.create(endpoint()))
                .region(Region.US_EAST_1)
                .credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create(ACCESS_KEY, SECRET_KEY)))
                .forcePathStyle(true)
                .build();
    }

    @DynamicPropertySource
    static void files(DynamicPropertyRegistry registry) {
        registry.add("bmy.files.endpoint", LeasingFilesTestBase::endpoint);
        registry.add("bmy.files.public-endpoint", LeasingFilesTestBase::endpoint);
        registry.add("bmy.files.access-key", () -> ACCESS_KEY);
        registry.add("bmy.files.secret-key", () -> SECRET_KEY);
        // Chờ chỗ điền mẫu ngắn hơn 5 giây của bản chạy thật: phép thử 503 DOCUMENT_BUSY không phải chờ 5 giây mỗi lần.
        // Phép thử cần một lượt đang chờ chỗ (ContractDocumentApiTest.propertyLockAndFileRowAreNotHeldDuringValidation)
        // làm phần kiểm của nó trong 1 giây này và tự kiểm là lượt đó vẫn còn chờ khi kiểm xong.
        registry.add("bmy.leasing.contract-document.permit-wait", () -> "1s");
    }
}
