package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import vn.bmy.common.test.TestJwt;

/**
 * Ảnh theo khu vực và chữ ký của biên bản bàn giao (kế hoạch 2d, việc 4; Q-48, Q-53, Q-54): đường tải lên cho ảnh và
 * chữ ký, gom ảnh theo khu vực, chữ ký thay chữ ký cũ và là cách khóa, biên bản đã khóa không ai xóa hay thêm tệp.
 * Hôm nay là 04/12/2026 ({@link ActivationApiTest.FixedClock}).
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class HandoverFilesApiTest extends LeasingFilesTestBase {

    static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    String handoverId;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        clean();
        UUID property = data.property("Tòa Bình Minh", true);
        UUID unit = data.unit(property, "P.304");
        UUID tenant = data.tenant("Ngô Bảo Trân", "0903123457");
        UUID contract = data.activeContract(unit, tenant, "2026-11-16");
        String json = mvc.perform(post("/v1/contracts/" + contract + "/handovers").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"kind\":\"CHECK_IN\",\"performedOn\":\"2026-11-16\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        handoverId = JsonPath.read(json, "$.id");
    }

    @AfterEach void clean() {
        data.cleanUp();
        jdbc.update("delete from stored_file");
    }

    private static byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        ThreadLocalRandom.current().nextBytes(bytes);
        return bytes;
    }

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

    private ResultActions requestPhoto(String area, String contentType, long size) throws Exception {
        String areaJson = area == null ? "" : "\"area\":\"" + area + "\",";
        return mvc.perform(post("/v1/handovers/" + handoverId + "/photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{" + areaJson + "\"contentType\":\"" + contentType + "\",\"sizeBytes\":" + size + "}"));
    }

    private ResultActions requestSignature(String contentType, long size) throws Exception {
        return mvc.perform(post("/v1/handovers/" + handoverId + "/signature").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"contentType\":\"" + contentType + "\",\"sizeBytes\":" + size + "}"));
    }

    private ResultActions complete(String fileId) throws Exception {
        return mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")));
    }

    /** Xin đường, tải tệp thật lên, báo xong; trả mã tệp. */
    private String photo(String area) throws Exception {
        byte[] bytes = randomBytes(256);
        String ticket = requestPhoto(area, "image/jpeg", bytes.length).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        assertThat(upload(ticket, bytes)).isEqualTo(200);
        String fileId = JsonPath.read(ticket, "$.fileId");
        complete(fileId).andExpect(status().isOk());
        return fileId;
    }

    private String signature() throws Exception {
        byte[] bytes = randomBytes(300);
        String ticket = requestSignature("image/png", bytes.length).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        assertThat(upload(ticket, bytes)).isEqualTo(200);
        String fileId = JsonPath.read(ticket, "$.fileId");
        complete(fileId).andExpect(status().isOk());
        return fileId;
    }

    private long version() {
        return jdbc.queryForObject("select version from handover where id = ?::uuid", Long.class, handoverId);
    }

    private ResultActions lock(String note) throws Exception {
        String noteJson = note == null ? "" : "\"lockNote\":\"" + note + "\",";
        return mvc.perform(post("/v1/handovers/" + handoverId + "/lock").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{" + noteJson + "\"version\":" + version() + "}"));
    }

    private String signatureOfHandover() {
        return jdbc.queryForObject("select signature_file_id::text from handover where id = ?::uuid", String.class,
                handoverId);
    }

    private String keyOf(String fileId) {
        return jdbc.queryForObject("select object_key from stored_file where id = ?::uuid", String.class, fileId);
    }

    private static boolean existsOnStorage(String key) {
        try (var s3 = admin()) {
            s3.headObject(b -> b.bucket(BUCKET).key(key));
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }

    private long fileCount(String fileId) {
        return data.count("select count(*) from stored_file where id = ?::uuid", fileId);
    }

    @Test void photoByAreaRoundTrip() throws Exception {
        String bathroom1 = photo("Phòng tắm");
        String kitchen = photo("Bếp");
        String bathroom2 = photo("Phòng tắm");

        assertThat(jdbc.queryForObject("select label from stored_file where id = ?::uuid", String.class, bathroom1))
                .isEqualTo("Phòng tắm");
        mvc.perform(get("/v1/handovers/" + handoverId).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.photos.length()").value(2))
           .andExpect(jsonPath("$.photos[?(@.area=='Phòng tắm')].photos.length()").value(2))
           .andExpect(jsonPath("$.photos[?(@.area=='Phòng tắm')].photos[0].fileId").value(bathroom1))
           .andExpect(jsonPath("$.photos[?(@.area=='Phòng tắm')].photos[1].fileId").value(bathroom2))
           .andExpect(jsonPath("$.photos[?(@.area=='Phòng tắm')].photos[0].attachedAt").isNotEmpty())
           .andExpect(jsonPath("$.photos[?(@.area=='Phòng tắm')].photos[0].sizeBytes").value(256))
           .andExpect(jsonPath("$.photos[?(@.area=='Phòng tắm')].photos[0].contentType").value("image/jpeg"))
           .andExpect(jsonPath("$.photos[?(@.area=='Bếp')].photos[0].fileId").value(kitchen));

        // Tải xuống qua đường chung của tệp.
        mvc.perform(get("/v1/files/" + kitchen + "/download-url").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.url").isNotEmpty());
    }

    @Test void photoRequestIsValidated() throws Exception {
        requestPhoto(null, "image/jpeg", 100).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        requestPhoto("   ", "image/jpeg", 100).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        requestPhoto("x".repeat(101), "image/jpeg", 100).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        requestPhoto("Bếp", "application/pdf", 100).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
        requestPhoto("Bếp", "image/jpeg", 10 * 1024 * 1024 + 1).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
        requestSignature("image/jpeg", 100).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
        requestSignature("image/png", 1024 * 1024 + 1).andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
        mvc.perform(post("/v1/handovers/" + UUID.randomUUID() + "/photos").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"area\":\"Bếp\",\"contentType\":\"image/jpeg\",\"sizeBytes\":100}"))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("HANDOVER_NOT_FOUND"));
    }

    /** Giới hạn 60 ảnh; ảnh chờ còn hạn cũng tính là quy tắc chung của FileService (FileApiTest kiểm với ảnh giấy tờ). */
    @Test void photoLimitIs60() throws Exception {
        for (int i = 0; i < 60; i++) {
            jdbc.update("""
                    insert into stored_file (id, object_key, kind, owner_type, owner_id, label, content_type,
                                             size_bytes, status, attached_at, created_at, created_by, updated_at,
                                             updated_by)
                    values (gen_random_uuid(), ?, 'handover-photo', 'HANDOVER', ?::uuid, 'Bếp', 'image/jpeg', 10,
                            'ATTACHED', now(), now(), 't', now(), 't')""", "test/" + UUID.randomUUID(), handoverId);
        }
        requestPhoto("Bếp", "image/jpeg", 100).andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("FILE_LIMIT_REACHED"));
        jdbc.update("delete from stored_file where id = (select id from stored_file limit 1)");
        requestPhoto("Bếp", "image/jpeg", 100).andExpect(status().isCreated());
    }

    @Test void signatureReplacesPreviousOne() throws Exception {
        String first = signature();
        assertThat(signatureOfHandover()).isEqualTo(first);
        String firstKey = keyOf(first);
        assertThat(existsOnStorage(firstKey)).isTrue();

        String second = signature();
        assertThat(signatureOfHandover()).isEqualTo(second);
        assertThat(fileCount(first)).isZero();
        assertThat(existsOnStorage(firstKey)).isFalse();
        assertThat(fileCount(second)).isEqualTo(1);
        mvc.perform(get("/v1/handovers/" + handoverId).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.signatureFileId").value(second));
    }

    @Test void lockWithSignatureSucceedsWithoutNote() throws Exception {
        lock(null).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("HANDOVER_LOCK_NOTE_REQUIRED"));
        String signature = signature();
        lock(null).andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("LOCKED"))
           .andExpect(jsonPath("$.lockNote").doesNotExist())
           .andExpect(jsonPath("$.signatureFileId").value(signature));
        assertThat(data.count("select count(*) from handover where id = ?::uuid and status = 'LOCKED'"
                + " and signature_file_id is not null", handoverId)).isEqualTo(1);
    }

    @Test void filesCanBeDeletedWhileDraft() throws Exception {
        String photo = photo("Bếp");
        String signature = signature();
        mvc.perform(delete("/v1/files/" + photo).with(TestJwt.withRoles("STAFF"))).andExpect(status().isNoContent());
        assertThat(fileCount(photo)).isZero();
        mvc.perform(delete("/v1/files/" + signature).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNoContent());
        assertThat(fileCount(signature)).isZero();
        assertThat(signatureOfHandover()).isNull();
    }

    @Test void filesOfLockedHandoverCannotBeDeletedEvenByAdmin() throws Exception {
        String photo = photo("Bếp");
        String signature = signature();
        lock(null).andExpect(status().isOk());

        for (String role : new String[] {"STAFF", "ADMIN"}) {
            mvc.perform(delete("/v1/files/" + photo).with(TestJwt.withRoles(role))).andExpect(status().isConflict())
               .andExpect(jsonPath("$.code").value("HANDOVER_LOCKED"));
            mvc.perform(delete("/v1/files/" + signature).with(TestJwt.withRoles(role)))
               .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HANDOVER_LOCKED"));
        }
        assertThat(fileCount(photo)).isEqualTo(1);
        assertThat(fileCount(signature)).isEqualTo(1);
        assertThat(existsOnStorage(keyOf(photo))).isTrue();
        assertThat(signatureOfHandover()).isEqualTo(signature);
    }

    /**
     * Báo xong chữ ký mới (thay chữ ký cũ) đua với xóa chính chữ ký cũ: cùng một thứ tự khóa (biên bản trước, tệp
     * sau) nên không bao giờ chết khóa (5xx); mỗi vòng chữ ký mới còn, chữ ký cũ không còn.
     */
    @Test void signatureReplaceRacingWithDeleteOfPreviousNeverDeadlocks() throws Exception {
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            String previous = signature();
            for (int round = 0; round < 15; round++) {
                byte[] bytes = randomBytes(200);
                String ticket = requestSignature("image/png", bytes.length).andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString();
                assertThat(upload(ticket, bytes)).isEqualTo(200);
                String next = JsonPath.read(ticket, "$.fileId");
                String old = previous;
                java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1);
                var completing = pool.submit(() -> {
                    go.await();
                    return complete(next).andReturn().getResponse().getStatus();
                });
                var deleting = pool.submit(() -> {
                    go.await();
                    return mvc.perform(delete("/v1/files/" + old).with(TestJwt.withRoles("STAFF"))).andReturn()
                            .getResponse().getStatus();
                });
                go.countDown();
                assertThat(completing.get()).as("complete, vòng " + round).isEqualTo(200);
                assertThat(deleting.get()).as("delete, vòng " + round).isIn(204, 404);
                assertThat(fileCount(next)).isEqualTo(1);
                assertThat(fileCount(old)).isZero();
                assertThat(signatureOfHandover()).isEqualTo(next);
                previous = next;
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void uploadOnLockedHandoverIs409() throws Exception {
        lock("Khách không ký").andExpect(status().isOk());
        requestPhoto("Bếp", "image/jpeg", 100).andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("HANDOVER_LOCKED"));
        requestSignature("image/png", 100).andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("HANDOVER_LOCKED"));
        assertThat(data.count("select count(*) from stored_file")).isZero();
    }

    @Test void completeAfterLockIsRejectedAndObjectDeleted() throws Exception {
        byte[] bytes = randomBytes(200);
        String ticket = requestPhoto("Bếp", "image/jpeg", bytes.length).andExpect(status().isCreated()).andReturn()
                .getResponse().getContentAsString();
        assertThat(upload(ticket, bytes)).isEqualTo(200);
        String fileId = JsonPath.read(ticket, "$.fileId");
        String key = keyOf(fileId);
        assertThat(existsOnStorage(key)).isTrue();

        lock("Khách không ký").andExpect(status().isOk());
        complete(fileId).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("HANDOVER_LOCKED"));
        assertThat(existsOnStorage(key)).isFalse();
        assertThat(data.count("select count(*) from stored_file where id = ?::uuid and status = 'ATTACHED'", fileId))
                .isZero();
        mvc.perform(get("/v1/handovers/" + handoverId).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.photos.length()").value(0));
    }

    /**
     * Phán quyết R10: hủy báo trả bỏ lần đọc trả phòng của biên bản trả phòng nháp cùng ảnh đồng hồ của nó (bản ghi và
     * tệp trên kho); biên bản giữ nháp.
     */
    @Test void cancellingNoticeDeletesMoveOutReadingAndItsPhoto() throws Exception {
        UUID property = data.property("Tòa Hoàng Hôn", true);
        UUID unit = data.unit(property, "P.305");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.activeContract(unit, data.tenant("Đinh Quốc Bảo", "0903123458"), "2026-11-16");
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(post("/v1/contracts/" + contract + "/notice").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"moveOutDate\":\"2026-12-04\",\"version\":" + version + "}"))
           .andExpect(status().isOk());
        String checkOut = JsonPath.read(mvc.perform(post("/v1/contracts/" + contract + "/handovers")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"kind\":\"CHECK_OUT\",\"performedOn\":\"2026-12-04\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                "/v1/handovers/" + checkOut + "/readings").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"readings\":[{\"meterId\":\"" + meter + "\",\"value\":1200}],\"version\":0}"))
           .andExpect(status().isOk());
        UUID reading = jdbc.queryForObject("select id from meter_reading where contract_id = ? and kind = 'MOVE_OUT'",
                UUID.class, contract);
        byte[] bytes = randomBytes(128);
        String ticket = mvc.perform(post("/v1/meter-readings/" + reading + "/photo").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"contentType\":\"image/jpeg\",\"sizeBytes\":128}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(upload(ticket, bytes)).isEqualTo(200);
        String photo = JsonPath.read(ticket, "$.fileId");
        complete(photo).andExpect(status().isOk());
        String key = keyOf(photo);
        assertThat(existsOnStorage(key)).isTrue();

        version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        mvc.perform(post("/v1/contracts/" + contract + "/notice/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":" + version + "}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(data.count("select count(*) from meter_reading where contract_id = ? and kind = 'MOVE_OUT'",
                contract)).isZero();
        assertThat(fileCount(photo)).isZero();
        assertThat(existsOnStorage(key)).isFalse();
        assertThat(jdbc.queryForObject("select status from handover where id = ?::uuid", String.class, checkOut))
                .isEqualTo("DRAFT");
    }

    /**
     * Hủy hợp đồng nhập (kế hoạch 2e, việc 4): lần đọc mở đầu và ảnh đồng hồ của nó, biên bản nhận phòng bổ sung nháp
     * và ảnh, chữ ký của nó đều bị xóa, cả bản ghi lẫn tệp trên kho.
     */
    @Test void cancellingImportDeletesOpeningReadingPhotoAndDraftHandoverFiles() throws Exception {
        UUID property = data.property("Tòa Hoàng Hôn", true);
        UUID unit = data.unit(property, "P.306");
        UUID meter = data.meter(unit, "ELECTRICITY");
        UUID contract = data.importContract(unit, data.tenant("Phan Thị Diệu", "0903123460"), "2026-06-01", null,
                6_000_000, "2026-11-30", null, "[" + PeriodTestData.openingReading(meter, 3906, "2026-11-25") + "]",
                null);
        UUID reading = jdbc.queryForObject("select id from meter_reading where contract_id = ? and kind = 'MOVE_IN'",
                UUID.class, contract);
        byte[] bytes = randomBytes(128);
        String ticket = mvc.perform(post("/v1/meter-readings/" + reading + "/photo").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"contentType\":\"image/jpeg\",\"sizeBytes\":128}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(upload(ticket, bytes)).isEqualTo(200);
        String meterPhoto = JsonPath.read(ticket, "$.fileId");
        complete(meterPhoto).andExpect(status().isOk());

        String saved = handoverId;
        handoverId = JsonPath.read(mvc.perform(post("/v1/contracts/" + contract + "/handovers")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"kind\":\"CHECK_IN\",\"performedOn\":\"2026-12-04\",\"notes\":\"Lập bổ sung\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String photo = photo("Phòng khách");
        String signature = signature();
        String supplementary = handoverId;
        handoverId = saved;
        List<String> keys = List.of(keyOf(meterPhoto), keyOf(photo), keyOf(signature));
        keys.forEach(k -> assertThat(existsOnStorage(k)).isTrue());

        mvc.perform(post("/v1/contracts/" + contract + "/import/cancel").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}"))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(data.count("select count(*) from meter_reading where contract_id = ?", contract)).isZero();
        assertThat(data.count("select count(*) from handover where id = ?::uuid", supplementary)).isZero();
        for (String file : List.of(meterPhoto, photo, signature)) {
            assertThat(fileCount(file)).isZero();
        }
        keys.forEach(k -> assertThat(existsOnStorage(k)).as("tệp %s trên kho", k).isFalse());
        // Biên bản của hợp đồng khác không bị đụng.
        assertThat(data.count("select count(*) from handover where id = ?::uuid", handoverId)).isEqualTo(1);
    }

    @Test void appendixTakesPhotosAndSignatureToo() throws Exception {
        lock("Khách không ký").andExpect(status().isOk());
        String appendix = JsonPath.read(mvc.perform(post("/v1/handovers/" + handoverId + "/appendices")
                .with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON).content("{}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        String saved = handoverId;
        handoverId = appendix;
        String photo = photo("Bếp");
        handoverId = saved;
        mvc.perform(get("/v1/handovers/" + handoverId).with(TestJwt.withRoles("STAFF")))
           .andExpect(jsonPath("$.appendices[0].photos[0].area").value("Bếp"))
           .andExpect(jsonPath("$.appendices[0].photos[0].photos[0].fileId").value(photo))
           .andExpect(jsonPath("$.photos.length()").value(0));
    }
}
