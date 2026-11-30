package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import software.amazon.awssdk.core.sync.RequestBody;

import vn.bmy.common.files.FileStorage;
import vn.bmy.common.test.TestJwt;
import vn.bmy.leasing.repository.StoredFileRepository;
import vn.bmy.leasing.service.PendingFileCleanup;

@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class FileApiTest extends LeasingFilesTestBase {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired FileStorage storage;
    @Autowired PendingFileCleanup cleanup;
    @MockitoSpyBean StoredFileRepository fileRecords;

    static final HttpClient HTTP = HttpClient.newHttpClient();
    UUID tenantId;
    /** Khóa tệp theo mã bản ghi, nhớ lại để kiểm kho sau khi bản ghi đã bị xóa. */
    final Map<String, String> keys = new HashMap<>();

    @BeforeEach void setUp() throws Exception {
        jdbc.update("delete from stored_file");
        jdbc.update("delete from tenant");
        String json = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"phone\":\"0903123456\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        tenantId = UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private static String body(String contentType, long size) {
        return "{\"contentType\":\"" + contentType + "\",\"sizeBytes\":" + size + "}";
    }

    private String requestUpload(String contentType, long size) throws Exception {
        return mvc.perform(post("/v1/tenants/" + tenantId + "/id-photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body(contentType, size)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
    }

    private static byte[] randomBytes(int size) {
        byte[] data = new byte[size];
        ThreadLocalRandom.current().nextBytes(data);
        return data;
    }

    /** PUT như trình duyệt: các tiêu đề đã ký trừ {@code content-length} (máy khách tự đặt). */
    private static int upload(String ticketJson, byte[] data) throws Exception {
        Map<String, String> headers = JsonPath.read(ticketJson, "$.headers");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(JsonPath.read(ticketJson, "$.url")))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach((name, value) -> {
            if (!name.equalsIgnoreCase("content-length")) {
                request.header(name, value);
            }
        });
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    private String keyOf(String fileId) {
        return keys.computeIfAbsent(fileId, id ->
                jdbc.queryForObject("select object_key from stored_file where id = ?", String.class, UUID.fromString(id)));
    }

    private String statusOf(String fileId) {
        return jdbc.queryForObject("select status from stored_file where id = ?", String.class, UUID.fromString(fileId));
    }

    private void complete(String fileId) throws Exception {
        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk());
    }

    private Instant attachedAt(String fileId) {
        return jdbc.queryForObject("select attached_at from stored_file where id = ?", Timestamp.class,
                UUID.fromString(fileId)).toInstant();
    }

    /** Xin đường, tải một tệp thật lên, trả mã bản ghi (vẫn PENDING). */
    private String pendingWithObject() throws Exception {
        byte[] data = randomBytes(128);
        String ticket = requestUpload("image/jpeg", data.length);
        upload(ticket, data);
        return JsonPath.read(ticket, "$.fileId");
    }

    private void backdate(String fileId, int hoursAgo) {
        jdbc.update("update stored_file set created_at = ? where id = ?",
                Timestamp.from(Instant.now().minus(hoursAgo, ChronoUnit.HOURS).minus(5, ChronoUnit.MINUTES)),
                UUID.fromString(fileId));
    }

    @Test void uploadCompleteAndDownloadRoundTrip() throws Exception {
        byte[] data = randomBytes(2048);
        String ticket = requestUpload("image/png", data.length);
        String fileId = JsonPath.read(ticket, "$.fileId");
        assertThat(upload(ticket, data)).isEqualTo(200);

        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.fileId").value(fileId))
           .andExpect(jsonPath("$.sizeBytes").value(2048))
           .andExpect(jsonPath("$.contentType").value("image/png"));
        assertThat(statusOf(fileId)).isEqualTo("ATTACHED");

        String download = mvc.perform(get("/v1/files/" + fileId + "/download-url").with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        HttpResponse<byte[]> got = HTTP.send(HttpRequest.newBuilder(URI.create(JsonPath.read(download, "$.url"))).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(got.statusCode()).isEqualTo(200);
        assertThat(got.body()).isEqualTo(data);

        mvc.perform(get("/v1/tenants/" + tenantId).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.idPhotos.length()").value(1))
           .andExpect(jsonPath("$.idPhotos[0].fileId").value(fileId))
           .andExpect(jsonPath("$.idPhotos[0].sizeBytes").value(2048))
           .andExpect(jsonPath("$.idPhotos[0].contentType").value("image/png"));
        mvc.perform(get("/v1/tenants").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.content[0].idPhotoCount").value(1));
    }

    @Test void pendingPhotoIsNotCountedOnTenant() throws Exception {
        requestUpload("image/png", 100);
        mvc.perform(get("/v1/tenants/" + tenantId).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.idPhotos").isEmpty());
        mvc.perform(get("/v1/tenants").with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.content[0].idPhotoCount").value(0));
    }

    @Test void completeWithoutUploadIsRejected() throws Exception {
        String fileId = JsonPath.read(requestUpload("image/jpeg", 500), "$.fileId");
        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("FILE_NOT_UPLOADED"));
        assertThat(statusOf(fileId)).isEqualTo("PENDING");
    }

    @Test void completeWithMismatchedSizeDeletesObjectAndKeepsPending() throws Exception {
        String fileId = JsonPath.read(requestUpload("image/jpeg", 500), "$.fileId");
        try (var admin = admin()) {
            admin.putObject(b -> b.bucket(BUCKET).key(keyOf(fileId)).contentType("image/jpeg"),
                    RequestBody.fromBytes(randomBytes(400)));
        }
        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("FILE_MISMATCH"));
        assertThat(statusOf(fileId)).isEqualTo("PENDING");
        assertThat(storage.stat(keyOf(fileId))).isEmpty();
    }

    @Test void completeTwiceChangesNothing() throws Exception {
        byte[] data = randomBytes(300);
        String ticket = requestUpload("image/jpeg", data.length);
        String fileId = JsonPath.read(ticket, "$.fileId");
        upload(ticket, data);
        complete(fileId);
        Instant first = attachedAt(fileId);
        complete(fileId);
        assertThat(attachedAt(fileId)).isEqualTo(first);
        assertThat(statusOf(fileId)).isEqualTo("ATTACHED");
    }

    @Test void htmlContentTypeIsRejectedBeforeAnyRecord() throws Exception {
        mvc.perform(post("/v1/tenants/" + tenantId + "/id-photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body("text/html", 100)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
        assertThat(jdbc.queryForObject("select count(*) from stored_file", Integer.class)).isZero();
    }

    @Test void elevenMegabytePhotoIs400FileTooLarge() throws Exception {
        mvc.perform(post("/v1/tenants/" + tenantId + "/id-photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body("image/jpeg", 11L * 1024 * 1024)))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
        assertThat(jdbc.queryForObject("select count(*) from stored_file", Integer.class)).isZero();
    }

    @Test void seventhPhotoIs409() throws Exception {
        for (int i = 0; i < 6; i++) {
            requestUpload("image/jpeg", 100);
        }
        mvc.perform(post("/v1/tenants/" + tenantId + "/id-photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body("image/jpeg", 100)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("FILE_LIMIT_REACHED"));
        assertThat(jdbc.queryForObject("select count(*) from stored_file", Integer.class)).isEqualTo(6);
    }

    @Test void expiredPendingUploadsDoNotCountTowardLimit() throws Exception {
        for (int i = 0; i < 6; i++) {
            requestUpload("image/jpeg", 100);
        }
        jdbc.update("update stored_file set created_at = ?",
                Timestamp.from(Instant.now().minus(16, ChronoUnit.MINUTES)));
        // Sáu ảnh chờ đã quá hạn đường tải lên (15 phút): không còn khóa việc xin đường mới.
        requestUpload("image/jpeg", 100);
        // Sáu ảnh còn hạn thì vẫn chặn.
        jdbc.update("delete from stored_file");
        for (int i = 0; i < 6; i++) {
            requestUpload("image/jpeg", 100);
        }
        mvc.perform(post("/v1/tenants/" + tenantId + "/id-photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body("image/jpeg", 100)))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("FILE_LIMIT_REACHED"));
    }

    @Test void downloadOfPendingFileIs409() throws Exception {
        String fileId = JsonPath.read(requestUpload("image/jpeg", 100), "$.fileId");
        mvc.perform(get("/v1/files/" + fileId + "/download-url").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("FILE_NOT_READY"));
    }

    @Test void deleteRemovesRecordAndObject() throws Exception {
        byte[] data = randomBytes(256);
        String ticket = requestUpload("image/jpeg", data.length);
        String fileId = JsonPath.read(ticket, "$.fileId");
        upload(ticket, data);
        complete(fileId);
        String key = keyOf(fileId);
        assertThat(storage.stat(key)).isPresent();

        mvc.perform(delete("/v1/files/" + fileId).with(TestJwt.withRoles("STAFF"))).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from stored_file", Integer.class)).isZero();
        assertThat(storage.stat(key)).isEmpty();
    }

    @Test void unknownFileIs404() throws Exception {
        String id = UUID.randomUUID().toString();
        mvc.perform(post("/v1/files/" + id + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
        mvc.perform(get("/v1/files/" + id + "/download-url").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
        mvc.perform(delete("/v1/files/" + id).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("FILE_NOT_FOUND"));
    }

    @Test void stalePendingFilesAreRemoved() throws Exception {
        String stale = pendingWithObject();
        String fresh = pendingWithObject();
        String attached = pendingWithObject();
        complete(attached);
        keyOf(stale);
        backdate(stale, 25);
        backdate(fresh, 23);
        backdate(attached, 48);

        assertThat(cleanup.runOnce(Instant.now())).isEqualTo(1);

        assertThat(jdbc.queryForObject("select count(*) from stored_file where id = ?", Integer.class,
                UUID.fromString(stale))).isZero();
        assertThat(storage.stat(keyOf(stale))).isEmpty();
        assertThat(statusOf(fresh)).isEqualTo("PENDING");
        assertThat(storage.stat(keyOf(fresh))).isPresent();
        assertThat(statusOf(attached)).isEqualTo("ATTACHED");
        assertThat(storage.stat(keyOf(attached))).isPresent();
    }

    /**
     * Lượt dọn đã đọc danh sách tệp chờ quá hạn, rồi tệp đó được báo xong trước khi lượt dọn tới nó: tệp đã gắn
     * phải còn nguyên cả bản ghi lẫn tệp trên kho.
     */
    @Test void cleanupSkipsFileAttachedAfterItsListWasRead() throws Exception {
        String fileId = pendingWithObject();
        String key = keyOf(fileId);
        backdate(fileId, 25);
        // Bản ghi là proxy JDK nên không gọi được "phương thức thật": danh sách cũ đọc bằng findAllById.
        doAnswer(invocation -> {
            var stale = fileRecords.findAllById(List.of(UUID.fromString(fileId)));
            complete(fileId);
            return stale;
        }).when(fileRecords).findByStatusAndCreatedAtBefore(any(), any());

        assertThat(cleanup.runOnce(Instant.now())).isZero();

        assertThat(statusOf(fileId)).isEqualTo("ATTACHED");
        assertThat(storage.stat(key)).isPresent();
    }

    @Test void objectKeyHasNoPersonalData() throws Exception {
        String fileId = JsonPath.read(requestUpload("image/heic", 100), "$.fileId");
        assertThat(keyOf(fileId)).matches("^leasing/id-photo/[0-9a-f-]{36}$");
    }

    @Test void downloadUrlNeverLogged(CapturedOutput output) throws Exception {
        byte[] data = randomBytes(64);
        String ticket = requestUpload("image/jpeg", data.length);
        String fileId = JsonPath.read(ticket, "$.fileId");
        upload(ticket, data);
        complete(fileId);
        String download = mvc.perform(get("/v1/files/" + fileId + "/download-url").with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(download, "$.url");
        assertThat(output.getAll()).doesNotContain("X-Amz-Signature").doesNotContain(url)
                .doesNotContain(keyOf(fileId)).doesNotContain(SECRET_KEY);
    }

    @Test void unknownTenantIs404() throws Exception {
        mvc.perform(post("/v1/tenants/" + UUID.randomUUID() + "/id-photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body("image/jpeg", 100)))
           .andExpect(status().isNotFound())
           .andExpect(jsonPath("$.code").value("TENANT_NOT_FOUND"));
    }

    @Test void onlyAdminAndStaffMayUseFileEndpoints() throws Exception {
        mvc.perform(post("/v1/tenants/" + tenantId + "/id-photos").with(TestJwt.withRoles("TENANT"))
                .contentType(APPLICATION_JSON).content(body("image/jpeg", 100)))
           .andExpect(status().isForbidden());
        mvc.perform(get("/v1/files/" + UUID.randomUUID() + "/download-url").with(TestJwt.withRoles("OWNER_VIEWER")))
           .andExpect(status().isForbidden());
    }
}
