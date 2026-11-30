package vn.bmy.leasing.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.TestJwt;

/**
 * Thứ tự khóa tệp rồi lần đọc của ảnh đồng hồ (kế hoạch 2d, việc 4, vòng sửa 2). Mỗi test giữ khóa dòng tệp ở một kết
 * nối riêng rồi cho một yêu cầu chạy tới chỗ phải khóa tệp đó: yêu cầu phải chờ ở tệp <b>trước khi</b> đụng dòng lần
 * đọc, nên dòng lần đọc vẫn khóa được ({@code for update nowait}). Nếu yêu cầu đã giữ dòng lần đọc rồi mới chờ tệp (thứ
 * tự ngược, gây chết khóa với {@code DELETE /v1/files/{id}}) thì {@code nowait} lỗi.
 */
@AutoConfigureMockMvc
@Import(ActivationApiTest.FixedClock.class)
class MeterPhotoLockOrderApiTest extends LeasingFilesTestBase {

    static final HttpClient HTTP = HttpClient.newHttpClient();

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    PeriodTestData data;
    UUID contract;
    UUID reading;
    String photo;

    @BeforeEach void setUp() throws Exception {
        data = new PeriodTestData(mvc, jdbc);
        clean();
        UUID property = data.property("Tòa Bình Minh", true);
        UUID unit = data.unit(property, "P.304");
        UUID electricity = data.meter(unit, "ELECTRICITY");
        contract = data.activeContract(unit, data.tenant("Ngô Bảo Trân", "0903123457"), "2026-11-16");
        data.moveIn(contract, electricity, 100, "2026-11-16");
        reading = jdbc.queryForObject("select id from meter_reading", UUID.class);
        photo = photoFor();
    }

    @AfterEach void clean() {
        data.cleanUp();
        jdbc.update("delete from stored_file");
    }

    private static int upload(String ticketJson, byte[] bytes) throws Exception {
        Map<String, String> headers = JsonPath.read(ticketJson, "$.headers");
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(JsonPath.read(ticketJson, "$.url")))
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes));
        headers.forEach((name, value) -> {
            if (!name.equalsIgnoreCase("content-length")) {
                request.header(name, value);
            }
        });
        return HTTP.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    /** Xin đường, tải ảnh lên cho lần đọc; trả mã tệp (chưa báo xong) và vé. */
    private String[] uploaded() throws Exception {
        byte[] bytes = new byte[200];
        ThreadLocalRandom.current().nextBytes(bytes);
        String ticket = mvc.perform(post("/v1/meter-readings/" + reading + "/photo").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON)
                .content("{\"contentType\":\"image/jpeg\",\"sizeBytes\":" + bytes.length + "}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        assertThat(upload(ticket, bytes)).isEqualTo(200);
        return new String[] {JsonPath.read(ticket, "$.fileId"), ticket};
    }

    private String photoFor() throws Exception {
        String fileId = uploaded()[0];
        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk());
        return fileId;
    }

    /**
     * Giữ khóa dòng tệp {@code fileId} ở một kết nối riêng, chạy {@code request} ở luồng khác, đòi: yêu cầu chưa xong
     * (đang chờ tệp) mà dòng lần đọc vẫn khóa được; rồi nhả khóa và yêu cầu phải xong với mã {@code expected}.
     */
    private void assertWaitsForFileBeforeReading(String fileId, java.util.concurrent.Callable<Integer> request,
            int expected) throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try (Connection holder = jdbc.getDataSource().getConnection()) {
            holder.setAutoCommit(false);
            try (var lockFile = holder.createStatement()) {
                lockFile.execute("select id from stored_file where id = '" + fileId + "' for update");
            }
            Future<Integer> running = pool.submit(request);
            try {
                running.get(1500, TimeUnit.MILLISECONDS);
                throw new AssertionError("Yêu cầu phải chờ khóa của tệp, nhưng đã xong");
            } catch (TimeoutException waiting) {
                // đúng: đang chờ tệp
            }
            try (var lockReading = holder.createStatement()) {
                lockReading.execute("select id from meter_reading where id = '" + reading + "' for update nowait");
            }
            holder.commit();
            assertThat(running.get(30, TimeUnit.SECONDS)).isEqualTo(expected);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test void removingReadingLocksItsPhotoBeforeTheReading() throws Exception {
        long version = jdbc.queryForObject("select version from contract where id = ?", Long.class, contract);
        assertWaitsForFileBeforeReading(photo, () -> mvc.perform(put("/v1/contracts/" + contract
                + "/move-in-readings").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"readings\":[],\"version\":" + version + "}")).andReturn().getResponse().getStatus(), 200);
        assertThat(data.count("select count(*) from meter_reading")).isZero();
        assertThat(data.count("select count(*) from stored_file where id = ?::uuid", photo)).isZero();
    }

    @Test void replacingPhotoLocksPreviousPhotoBeforeTheReading() throws Exception {
        String[] next = uploaded();
        assertWaitsForFileBeforeReading(photo, () -> mvc.perform(post("/v1/files/" + next[0] + "/complete")
                .with(TestJwt.withRoles("STAFF"))).andReturn().getResponse().getStatus(), 200);
        assertThat(jdbc.queryForObject("select photo_file_id::text from meter_reading", String.class))
                .isEqualTo(next[0]);
        assertThat(data.count("select count(*) from stored_file where id = ?::uuid", photo)).isZero();
    }
}
