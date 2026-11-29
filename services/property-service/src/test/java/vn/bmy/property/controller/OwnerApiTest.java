package vn.bmy.property.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;

import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;
import vn.bmy.property.entity.Owner;
import vn.bmy.property.repository.OwnerRepository;

@AutoConfigureMockMvc
class OwnerApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;
    @Autowired OwnerRepository owners;
    @Autowired JdbcTemplate jdbc;

    @BeforeEach void cleanOwners() {
        // Xóa theo thứ tự khóa ngoại: phòng, cơ sở rồi mới tới chủ nhà.
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
    }

    static final String BODY = """
        {"name":"Lê Anh Tuấn","kind":"SELF","phone":"0900000000",
         "bankName":"Ngân hàng X","bankAccountNumber":"123","bankAccountHolder":"LE ANH TUAN"}""";

    private UUID createAsAdmin(String body) throws Exception {
        String json = mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    @Test void adminCreatesOwnerAndEventIsPublished() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(BODY))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.id").isNotEmpty())
           .andExpect(jsonPath("$.name").value("Lê Anh Tuấn"))
           .andExpect(jsonPath("$.active").value(true));
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.routingKey()).isEqualTo("property.owner.upserted.v1");
        // Cột outbox là jsonb nên thân tin có khoảng trắng sau dấu hai chấm: so theo JSON, không theo chuỗi.
        assertThat(msg.body()).contains("Lê Anh Tuấn");
        assertThat(EventJson.mapper().readTree(msg.body()).get("payload").get("kind").asString()).isEqualTo("SELF");
    }
    @Test void staffCannotCreate() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
    }
    @Test void staffCanList() throws Exception {
        mvc.perform(get("/v1/owners").with(TestJwt.withRoles("STAFF"))).andExpect(status().isOk());
    }
    @Test void blankNameIs400WithFieldError() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\" \",\"kind\":\"SELF\"}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.errors[0].field").value("name"))
           .andExpect(jsonPath("$.errors[0].message").value("Tên không được để trống"));
    }
    @Test void unknownIdIs404() throws Exception {
        mvc.perform(get("/v1/owners/" + UUID.randomUUID()).with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("OWNER_NOT_FOUND"));
    }
    @Test void staffDoesNotSeeBankAccount() throws Exception {
        UUID id = createAsAdmin(BODY);
        mvc.perform(get("/v1/owners/" + id).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.name").value("Lê Anh Tuấn"))
           .andExpect(jsonPath("$.bankName").value((Object) null))
           .andExpect(jsonPath("$.bankAccountNumber").value((Object) null))
           .andExpect(jsonPath("$.bankAccountHolder").value((Object) null));
        mvc.perform(get("/v1/owners").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$[0].bankAccountNumber").value((Object) null));
        mvc.perform(get("/v1/owners/" + id).with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$.bankAccountNumber").value("123"))
           .andExpect(jsonPath("$.bankName").value("Ngân hàng X"))
           .andExpect(jsonPath("$.bankAccountHolder").value("LE ANH TUAN"));
    }
    @Test void eachUpdateIncreasesAggregateVersion() throws Exception {
        UUID id = createAsAdmin(BODY);
        for (String name : List.of("Tên mới 1", "Tên mới 2")) {
            mvc.perform(put("/v1/owners/" + id).with(TestJwt.withRoles("ADMIN"))
                    .contentType(APPLICATION_JSON)
                    .content("{\"name\":\"" + name + "\",\"kind\":\"SELF\"}"))
               .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(name));
        }
        // PUT lần ba không đổi nội dung nào: không sự kiện, không tăng phiên bản.
        mvc.perform(put("/v1/owners/" + id).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"Tên mới 2\",\"kind\":\"SELF\"}"))
           .andExpect(status().isOk());
        relay.relayOnce();
        List<Long> versions = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            var msg = queue.receive(Duration.ofSeconds(5));
            assertThat(msg).isNotNull();
            JsonNode envelope = EventJson.mapper().readTree(msg.body());
            assertThat(envelope.get("aggregateId").asString()).isEqualTo(id.toString());
            versions.add(envelope.get("aggregateVersion").asLong());
        }
        assertThat(versions).containsExactly(0L, 1L, 2L);
        assertThat(queue.receive(Duration.ofMillis(500))).isNull();
        assertThat(versions.get(0)).isZero();
    }
    @Test void failedValidationPublishesNoEvent() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"kind\":\"SELF\"}"));
        assertThat(relay.relayOnce()).isZero();
    }
    @Test void auditFieldsAreFilled() throws Exception {
        String json = mvc.perform(post("/v1/owners").with(TestJwt.withSubjectAndRoles("user-1", "ADMIN"))
                .contentType(APPLICATION_JSON).content(BODY)).andReturn().getResponse().getContentAsString();
        UUID id = UUID.fromString(JsonPath.read(json, "$.id"));
        Owner saved = owners.findById(id).orElseThrow();
        assertThat(saved.getCreatedBy()).isEqualTo("user-1");
        assertThat(saved.getUpdatedBy()).isEqualTo("user-1");
        assertThat(saved.getCreatedAt()).isNotNull();
        assertThat(saved.getUpdatedAt()).isAfterOrEqualTo(saved.getCreatedAt());
    }

    // --- Ngoài brief: các quyết định đã chốt ---

    @Test void deactivateIsIdempotentAndPublishesOnce() throws Exception {
        UUID id = createAsAdmin(BODY);
        relay.relayOnce();
        queue.receive(Duration.ofSeconds(5));
        Long versionAfterFirst = null;
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/v1/owners/" + id + "/deactivate").with(TestJwt.withRoles("ADMIN")))
               .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
            if (i == 0) {
                versionAfterFirst = owners.findById(id).orElseThrow().getVersion();
            }
        }
        // Lần ngừng dùng thứ hai không được đổi số phiên bản.
        assertThat(owners.findById(id).orElseThrow().getVersion()).isEqualTo(versionAfterFirst);
        assertThat(relay.relayOnce()).isEqualTo(1);
        var msg = queue.receive(Duration.ofSeconds(5));
        JsonNode deactivated = EventJson.mapper().readTree(msg.body());
        assertThat(deactivated.get("payload").get("active").asBoolean()).isFalse();
        assertThat(deactivated.get("aggregateVersion").asLong()).isEqualTo(versionAfterFirst);
        assertThat(queue.receive(Duration.ofMillis(500))).isNull();
        // Sự kiện thật kế tiếp mang số liền sau, không bị nhảy cóc.
        mvc.perform(put("/v1/owners/" + id).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"Sau khi ngừng\",\"kind\":\"SELF\"}"))
           .andExpect(status().isOk());
        relay.relayOnce();
        var next = queue.receive(Duration.ofSeconds(5));
        assertThat(EventJson.mapper().readTree(next.body()).get("aggregateVersion").asLong())
                .isEqualTo(versionAfterFirst + 1);
    }
    @Test void staffCannotDeactivateOrUpdate() throws Exception {
        UUID id = createAsAdmin(BODY);
        mvc.perform(post("/v1/owners/" + id + "/deactivate").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden());
        mvc.perform(put("/v1/owners/" + id).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(BODY)).andExpect(status().isForbidden());
    }
    @Test void updateOfInactiveOwnerIsAllowedAndDoesNotReactivate() throws Exception {
        UUID id = createAsAdmin(BODY);
        mvc.perform(post("/v1/owners/" + id + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk());
        mvc.perform(put("/v1/owners/" + id).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"Sửa khi đã ngừng\",\"kind\":\"EXTERNAL\"}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false))
           .andExpect(jsonPath("$.kind").value("EXTERNAL"));
    }
    @Test void listFiltersByActiveAndOrdersByName() throws Exception {
        createAsAdmin("{\"name\":\"B chủ\",\"kind\":\"SELF\"}");
        UUID a = createAsAdmin("{\"name\":\"A chủ\",\"kind\":\"SELF\"}");
        mvc.perform(post("/v1/owners/" + a + "/deactivate").with(TestJwt.withRoles("ADMIN")));
        mvc.perform(get("/v1/owners").with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$[0].name").value("A chủ")).andExpect(jsonPath("$[1].name").value("B chủ"));
        mvc.perform(get("/v1/owners?active=true").with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$[?(@.name=='A chủ')]").isEmpty())
           .andExpect(jsonPath("$[?(@.name=='B chủ')]").isNotEmpty());
        mvc.perform(get("/v1/owners?active=false").with(TestJwt.withRoles("ADMIN")))
           .andExpect(jsonPath("$[?(@.name=='A chủ')]").isNotEmpty())
           .andExpect(jsonPath("$[?(@.name=='B chủ')]").isEmpty());
    }
    @Test void invalidEmailIs400() throws Exception {
        mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"X\",\"kind\":\"SELF\",\"email\":\"khong-phai-email\"}"))
           .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("email"));
    }
}
