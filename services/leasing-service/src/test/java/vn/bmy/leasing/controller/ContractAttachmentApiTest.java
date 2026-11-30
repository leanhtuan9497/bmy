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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.TestJwt;

@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class ContractAttachmentApiTest extends LeasingFilesTestBase {

    static final HttpClient HTTP = HttpClient.newHttpClient();
    static final String PDF = "application/pdf";

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;

    UUID contractId;

    @BeforeEach void setUp() throws Exception {
        cleanUp();
        UUID ownerId = UUID.randomUUID();
        UUID propertyId = UUID.randomUUID();
        UUID unitId = UUID.randomUUID();
        jdbc.update("""
                insert into property_copy (id, owner_id, name, kind, address, active, version,
                                           created_at, created_by, updated_at, updated_by)
                values (?, ?, 'Tòa Bình Minh', 'APARTMENT_BUILDING', null, true, 0, now(), 't', now(), 't')""",
                propertyId, ownerId);
        jdbc.update("""
                insert into unit_copy (id, property_id, owner_id, code, name, kind, listed_rent_vnd, active, version,
                                       created_at, created_by, updated_at, updated_by)
                values (?, ?, ?, 'P.401', 'Phòng 401', 'ROOM', 7000000, true, 0, now(), 't', now(), 't')""",
                unitId, propertyId, ownerId);
        String tenant = mvc.perform(post("/v1/tenants").with(TestJwt.withRoles("STAFF")).contentType(APPLICATION_JSON)
                .content("{\"fullName\":\"Nguyễn Thị Ánh Tuyết\",\"phone\":\"0903123456\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        String json = mvc.perform(post("/v1/contracts").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"unitId\":\"" + unitId + "\",\"tenantId\":\""
                        + JsonPath.read(tenant, "$.id") + "\",\"startDate\":\"2027-01-01\",\"rentVnd\":7000000}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        contractId = UUID.fromString(JsonPath.read(json, "$.id"));
    }

    @AfterEach void cleanUp() {
        jdbc.update("delete from stored_file");
        jdbc.update("delete from receivable");
        jdbc.update("delete from occupancy");
        jdbc.update("delete from contract");
        jdbc.update("delete from tenant");
        jdbc.update("delete from property_settings");
    }

    private ResultActions attach(UUID contract, String label, String contentType, long size) throws Exception {
        String body = "{\"label\":\"" + label + "\",\"contentType\":\"" + contentType + "\",\"sizeBytes\":" + size
                + "}";
        return mvc.perform(post("/v1/contracts/" + contract + "/attachments").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(body));
    }

    private static int put(String ticketJson, byte[] data) throws Exception {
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

    @Test void attachSignedPdfAndListIt() throws Exception {
        byte[] data = new byte[4096];
        ThreadLocalRandom.current().nextBytes(data);
        String ticket = attach(contractId, "SIGNED_CONTRACT", PDF, data.length).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String fileId = JsonPath.read(ticket, "$.fileId");
        assertThat(put(ticket, data)).isEqualTo(200);
        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk());

        mvc.perform(get("/v1/contracts/" + contractId + "/attachments").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(1))
           .andExpect(jsonPath("$[0].fileId").value(fileId))
           .andExpect(jsonPath("$[0].label").value("SIGNED_CONTRACT"))
           .andExpect(jsonPath("$[0].contentType").value(PDF))
           .andExpect(jsonPath("$[0].sizeBytes").value(4096))
           .andExpect(jsonPath("$[0].attachedAt").isNotEmpty())
           .andExpect(jsonPath("$[0].attachedBy").isNotEmpty());

        String download = mvc.perform(get("/v1/files/" + fileId + "/download-url").with(TestJwt.withRoles("STAFF")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        HttpResponse<byte[]> got = HTTP.send(HttpRequest.newBuilder(URI.create(JsonPath.read(download, "$.url")))
                .GET().build(), HttpResponse.BodyHandlers.ofByteArray());
        assertThat(got.body()).isEqualTo(data);
    }

    /** Tệp PDF đã tải xong và gắn vào hợp đồng; trả mã tệp. */
    private String attachedFile() throws Exception {
        byte[] data = new byte[512];
        ThreadLocalRandom.current().nextBytes(data);
        String ticket = attach(contractId, "SIGNED_CONTRACT", PDF, data.length).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(put(ticket, data)).isEqualTo(200);
        String fileId = JsonPath.read(ticket, "$.fileId");
        mvc.perform(post("/v1/files/" + fileId + "/complete").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk());
        return fileId;
    }

    private void activateContract() throws Exception {
        mvc.perform(post("/v1/contracts/" + contractId + "/activate").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
    }

    private long fileCount() {
        return jdbc.queryForObject("select count(*) from stored_file", Long.class);
    }

    @Test void staffCannotDeleteAttachmentOfActiveContract() throws Exception {
        String fileId = attachedFile();
        activateContract();
        mvc.perform(delete("/v1/files/" + fileId).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(fileCount()).isEqualTo(1);
    }

    @Test void staffDeletesAttachmentOfDraftContract() throws Exception {
        String fileId = attachedFile();
        mvc.perform(delete("/v1/files/" + fileId).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNoContent());
        assertThat(fileCount()).isZero();
    }

    @Test void adminDeletesAttachmentOfActiveContract() throws Exception {
        String fileId = attachedFile();
        activateContract();
        mvc.perform(delete("/v1/files/" + fileId).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNoContent());
        assertThat(fileCount()).isZero();
    }

    @Test void deleteIsLoggedWithoutPersonalData(CapturedOutput output) throws Exception {
        String fileId = attachedFile();
        String key = jdbc.queryForObject("select object_key from stored_file where id = ?", String.class,
                UUID.fromString(fileId));
        mvc.perform(delete("/v1/files/" + fileId).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNoContent());
        assertThat(output.getAll())
                .contains("Xóa tệp " + fileId + " loại contract-file của CONTRACT " + contractId + " bởi test-user")
                .doesNotContain(key).doesNotContain("SIGNED_CONTRACT").doesNotContain("Nguyễn Thị Ánh Tuyết");
    }

    @Test void imageAsContractFileIs400() throws Exception {
        attach(contractId, "APPENDIX", "image/png", 1000)
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("FILE_TYPE_NOT_ALLOWED"));
        attach(contractId, "BOGUS", PDF, 1000)
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        attach(UUID.randomUUID(), "OTHER", PDF, 1000)
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CONTRACT_NOT_FOUND"));
        assertThat(jdbc.queryForObject("select count(*) from stored_file", Long.class)).isZero();
    }

    @Test void attachmentOnCancelledContractIs409() throws Exception {
        mvc.perform(post("/v1/contracts/" + contractId + "/cancel").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("{\"version\":0}")).andExpect(status().isOk());
        attach(contractId, "OTHER", PDF, 1000)
           .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CONTRACT_CANCELLED"));
    }

    @Test void pendingAttachmentIsNotListed() throws Exception {
        attach(contractId, "APPENDIX", PDF, 1000).andExpect(status().isCreated());
        mvc.perform(get("/v1/contracts/" + contractId + "/attachments").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }
}
