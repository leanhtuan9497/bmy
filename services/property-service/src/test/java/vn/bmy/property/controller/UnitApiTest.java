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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

import com.jayway.jsonpath.JsonPath;

import tools.jackson.databind.JsonNode;
import vn.bmy.common.outbox.OutboxRelay;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.common.test.TestQueue;
import vn.bmy.events.EventJson;

@AutoConfigureMockMvc
class UnitApiTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired OutboxRelay relay;
    @Autowired TestQueue queue;
    @Autowired JdbcTemplate jdbc;

    static final String ROOM_101 = """
        {"code":"P.101","name":"Phòng 101","kind":"ROOM","floor":1,"listedRentVnd":5500000}""";
    static final String THREE_ITEMS = """
        [{"name":"Giường đôi","quantity":1,"condition":"Mới"},
         {"name":"Ghế gỗ","quantity":2,"condition":"Trầy nhẹ"},
         {"name":"Điều hòa","quantity":1}]""";

    UUID owner;

    @BeforeEach void clean() throws Exception {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
        String json = mvc.perform(post("/v1/owners").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("{\"name\":\"Chủ O\",\"kind\":\"SELF\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        owner = UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private UUID createProperty(String kind) throws Exception {
        String json = mvc.perform(post("/v1/properties").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"ownerId\":\"" + owner + "\",\"name\":\"Cơ sở " + kind + "\",\"kind\":\"" + kind + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private static String unitBody(String code, String kind) {
        return "{\"code\":\"" + code + "\",\"name\":\"Đơn vị " + code.strip() + "\",\"kind\":\"" + kind + "\","
                + "\"listedRentVnd\":5000000}";
    }

    private UUID createUnit(UUID propertyId, String body) throws Exception {
        String json = mvc.perform(post("/v1/properties/" + propertyId + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(json, "$.id"));
    }

    private long unitCount(UUID propertyId) {
        return jdbc.queryForObject("select count(*) from unit where property_id = ?", Long.class, propertyId);
    }

    private long unitVersion(UUID unitId) {
        return jdbc.queryForObject("select version from unit where id = ?", Long.class, unitId);
    }

    /** Đẩy bảng chờ gửi rồi đọc hết các tin đang có. */
    private List<JsonNode> drain() {
        relay.relayOnce();
        List<JsonNode> events = new ArrayList<>();
        TestQueue.ReceivedMessage msg;
        while ((msg = queue.receive(Duration.ofMillis(500))) != null) {
            events.add(EventJson.mapper().readTree(msg.body()));
        }
        return events;
    }

    /** Chạy {@code n} yêu cầu cùng lúc (cùng xuất phát) và trả các phản hồi. */
    private List<MockHttpServletResponse> concurrently(int n, IntFunction<RequestBuilder> request) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(n);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                RequestBuilder builder = request.apply(i);
                futures.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(builder).andReturn().getResponse();
                }));
            }
            start.countDown();
            List<MockHttpServletResponse> responses = new ArrayList<>();
            for (Future<MockHttpServletResponse> f : futures) {
                responses.add(f.get());
            }
            return responses;
        } finally {
            pool.shutdownNow();
        }
    }

    private static void assertOneCreatedRestConflict(List<MockHttpServletResponse> responses, String code)
            throws Exception {
        assertThat(responses).extracting(MockHttpServletResponse::getStatus).doesNotContain(500);
        assertThat(responses).filteredOn(r -> r.getStatus() == 201).hasSize(1);
        assertThat(responses).filteredOn(r -> r.getStatus() == 409).hasSize(7);
        for (MockHttpServletResponse r : responses) {
            if (r.getStatus() == 409) {
                assertThat((String) JsonPath.read(r.getContentAsString(), "$.code")).isEqualTo(code);
            }
        }
    }

    @Test void createRoomPublishesUnitUpsertedWithOwnerId() throws Exception {
        UUID property = createProperty("APARTMENT_BUILDING");
        drain();
        mvc.perform(post("/v1/properties/" + property + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(ROOM_101))
           .andExpect(status().isCreated())
           .andExpect(jsonPath("$.code").value("P.101"))
           .andExpect(jsonPath("$.ownerId").value(owner.toString()))
           .andExpect(jsonPath("$.propertyId").value(property.toString()))
           .andExpect(jsonPath("$.floor").value(1))
           .andExpect(jsonPath("$.active").value(true));
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.routingKey()).isEqualTo("property.unit.upserted.v1");
        JsonNode envelope = EventJson.mapper().readTree(msg.body());
        JsonNode payload = envelope.get("payload");
        assertThat(payload.get("code").asString()).isEqualTo("P.101");
        assertThat(payload.get("name").asString()).isEqualTo("Phòng 101");
        assertThat(payload.get("listedRentVnd").asLong()).isEqualTo(5500000L);
        assertThat(payload.get("ownerId").asString()).isEqualTo(owner.toString());
        assertThat(payload.get("propertyId").asString()).isEqualTo(property.toString());
        assertThat(envelope.get("aggregateId").asString()).isEqualTo(payload.get("unitId").asString());
        assertThat(envelope.get("aggregateVersion").asLong()).isZero();
    }
    @Test void duplicateCodeInSamePropertyIs409() throws Exception {
        UUID property = createProperty("APARTMENT_BUILDING");
        createUnit(property, ROOM_101);
        mvc.perform(post("/v1/properties/" + property + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(ROOM_101))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_CODE_DUPLICATE"));
        assertThat(unitCount(property)).isEqualTo(1);
    }
    @Test void duplicateCodeDiffersOnlyByCaseOrSpacesIs409() throws Exception {
        UUID property = createProperty("APARTMENT_BUILDING");
        createUnit(property, ROOM_101);
        mvc.perform(post("/v1/properties/" + property + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(unitBody("p.101 ", "ROOM")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_CODE_DUPLICATE"));
        assertThat(unitCount(property)).isEqualTo(1);
    }
    @Test void sameCodeInDifferentPropertiesIsAllowed() throws Exception {
        UUID first = createProperty("APARTMENT_BUILDING");
        UUID second = createProperty("APARTMENT_BUILDING");
        for (UUID property : List.of(first, second)) {
            mvc.perform(post("/v1/properties/" + property + "/units").with(TestJwt.withRoles("ADMIN"))
                    .contentType(APPLICATION_JSON).content(ROOM_101))
               .andExpect(status().isCreated());
        }
    }
    @Test void concurrentDuplicateCreatesYieldOneUnit() throws Exception {
        UUID property = createProperty("APARTMENT_BUILDING");
        var responses = concurrently(8, i -> post("/v1/properties/" + property + "/units")
                .with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON).content(unitBody("P.201", "ROOM")));
        assertOneCreatedRestConflict(responses, "UNIT_CODE_DUPLICATE");
        assertThat(unitCount(property)).isEqualTo(1);
    }
    @Test void villaAllowsOnlyOneActiveWholeVillaUnit() throws Exception {
        UUID villa = createProperty("VILLA");
        createUnit(villa, unitBody("V1", "WHOLE_VILLA"));
        mvc.perform(post("/v1/properties/" + villa + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(unitBody("V2", "WHOLE_VILLA")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("VILLA_ALREADY_HAS_UNIT"));
        assertThat(unitCount(villa)).isEqualTo(1);
    }
    @Test void concurrentVillaUnitCreatesYieldOneUnit() throws Exception {
        UUID villa = createProperty("VILLA");
        // Mã khác nhau, để chỉ quy tắc "một đơn vị đang dùng cho mỗi villa" chặn.
        var responses = concurrently(8, i -> post("/v1/properties/" + villa + "/units")
                .with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(unitBody("V" + i, "WHOLE_VILLA")));
        assertOneCreatedRestConflict(responses, "VILLA_ALREADY_HAS_UNIT");
        assertThat(unitCount(villa)).isEqualTo(1);
    }
    @Test void villaRejectsRoomKind() throws Exception {
        UUID villa = createProperty("VILLA");
        mvc.perform(post("/v1/properties/" + villa + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(unitBody("V1", "ROOM")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_KIND_MISMATCH"));
    }
    @Test void apartmentRejectsWholeVillaKind() throws Exception {
        UUID building = createProperty("APARTMENT_BUILDING");
        mvc.perform(post("/v1/properties/" + building + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(unitBody("P.101", "WHOLE_VILLA")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_KIND_MISMATCH"));
    }
    @Test void negativeRentIs400() throws Exception {
        UUID building = createProperty("APARTMENT_BUILDING");
        mvc.perform(post("/v1/properties/" + building + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\",\"listedRentVnd\":-1}"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
           .andExpect(jsonPath("$.errors[0].field").value("listedRentVnd"));
        assertThat(unitCount(building)).isZero();
    }
    @Test void createUnderInactivePropertyIs409() throws Exception {
        UUID building = createProperty("APARTMENT_BUILDING");
        mvc.perform(post("/v1/properties/" + building + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk());
        mvc.perform(post("/v1/properties/" + building + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(ROOM_101))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("PROPERTY_INACTIVE"));
    }
    @Test void replaceItemsThenRead() throws Exception {
        UUID unit = createUnit(createProperty("APARTMENT_BUILDING"), ROOM_101);
        mvc.perform(put("/v1/units/" + unit + "/items").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(THREE_ITEMS))
           .andExpect(status().isOk());
        mvc.perform(get("/v1/units/" + unit + "/items").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(3))
           .andExpect(jsonPath("$[0].name").value("Giường đôi"))
           .andExpect(jsonPath("$[1].name").value("Ghế gỗ"))
           .andExpect(jsonPath("$[1].quantity").value(2))
           .andExpect(jsonPath("$[1].condition").value("Trầy nhẹ"))
           .andExpect(jsonPath("$[2].name").value("Điều hòa"))
           .andExpect(jsonPath("$[2].condition").value((Object) null));
        mvc.perform(put("/v1/units/" + unit + "/items").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content("[]"))
           .andExpect(status().isOk());
        mvc.perform(get("/v1/units/" + unit + "/items").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(0));
    }
    @Test void staffCanReplaceItemsButCannotEditUnit() throws Exception {
        UUID unit = createUnit(createProperty("APARTMENT_BUILDING"), ROOM_101);
        mvc.perform(put("/v1/units/" + unit + "/items").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(THREE_ITEMS))
           .andExpect(status().isOk());
        mvc.perform(put("/v1/units/" + unit).with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(ROOM_101))
           .andExpect(status().isForbidden());
    }
    @Test void replaceItemsPublishesUnitItemsReplaced() throws Exception {
        UUID unit = createUnit(createProperty("APARTMENT_BUILDING"), ROOM_101);
        drain();
        mvc.perform(put("/v1/units/" + unit + "/items").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(THREE_ITEMS))
           .andExpect(status().isOk());
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        assertThat(msg.routingKey()).isEqualTo("property.unit-items.replaced.v1");
        JsonNode envelope = EventJson.mapper().readTree(msg.body());
        JsonNode items = envelope.get("payload").get("items");
        assertThat(items.size()).isEqualTo(3);
        assertThat(items.get(0).get("name").asString()).isEqualTo("Giường đôi");
        assertThat(items.get(1).get("quantity").asInt()).isEqualTo(2);
        assertThat(items.get(1).get("condition").asString()).isEqualTo("Trầy nhẹ");
        assertThat(items.get(2).get("name").asString()).isEqualTo("Điều hòa");
        assertThat(envelope.get("payload").get("unitId").asString()).isEqualTo(unit.toString());
        assertThat(envelope.get("aggregateId").asString()).isEqualTo(unit.toString());
        assertThat(envelope.get("aggregateVersion").asLong()).isEqualTo(1L);
    }
    @Test void deactivatedUnitPublishesActiveFalse() throws Exception {
        UUID unit = createUnit(createProperty("APARTMENT_BUILDING"), ROOM_101);
        drain();
        mvc.perform(post("/v1/units/" + unit + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
        relay.relayOnce();
        var msg = queue.receive(Duration.ofSeconds(5));
        JsonNode envelope = EventJson.mapper().readTree(msg.body());
        assertThat(msg.routingKey()).isEqualTo("property.unit.upserted.v1");
        assertThat(envelope.get("payload").get("active").asBoolean()).isFalse();
        assertThat(envelope.get("aggregateVersion").asLong()).isEqualTo(1L);
    }

    // --- Ngoài brief ---

    @Test void replacingItemsRaisesUnitVersionByExactlyOneAndIdenticalListDoesNothing() throws Exception {
        UUID unit = createUnit(createProperty("APARTMENT_BUILDING"), ROOM_101);
        drain();
        for (int i = 0; i < 2; i++) {
            mvc.perform(put("/v1/units/" + unit + "/items").with(TestJwt.withRoles("ADMIN"))
                    .contentType(APPLICATION_JSON).content(THREE_ITEMS))
               .andExpect(status().isOk());
        }
        assertThat(unitVersion(unit)).isEqualTo(1L);
        List<JsonNode> events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(1L);
        // Sửa phòng sau đó mang số liền sau, không nhảy cóc.
        mvc.perform(put("/v1/units/" + unit).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON)
                .content("{\"code\":\"P.101\",\"name\":\"Phòng 101 mới\",\"kind\":\"ROOM\",\"listedRentVnd\":6000000}"))
           .andExpect(status().isOk()).andExpect(jsonPath("$.listedRentVnd").value(6000000));
        events = drain();
        assertThat(events).hasSize(1);
        assertThat(events.get(0).get("type").asString()).isEqualTo("property.unit.upserted.v1");
        assertThat(events.get(0).get("aggregateVersion").asLong()).isEqualTo(2L);
        assertThat(unitVersion(unit)).isEqualTo(2L);
    }
    @Test void updateToExistingCodeIs409() throws Exception {
        UUID property = createProperty("APARTMENT_BUILDING");
        createUnit(property, ROOM_101);
        UUID other = createUnit(property, unitBody("P.102", "ROOM"));
        mvc.perform(put("/v1/units/" + other).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(unitBody(" p.101", "ROOM")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_CODE_DUPLICATE"));
        mvc.perform(put("/v1/units/" + other).with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(unitBody("P.101", "WHOLE_VILLA")))
           .andExpect(status().isConflict())
           .andExpect(jsonPath("$.code").value("UNIT_KIND_MISMATCH"));
    }
    @Test void codeIsStoredTrimmedAndListedByCode() throws Exception {
        UUID property = createProperty("APARTMENT_BUILDING");
        createUnit(property, unitBody(" P.102 ", "ROOM"));
        createUnit(property, unitBody("P.101", "ROOM"));
        mvc.perform(get("/v1/properties/" + property + "/units").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk())
           .andExpect(jsonPath("$.length()").value(2))
           .andExpect(jsonPath("$[0].code").value("P.101"))
           .andExpect(jsonPath("$[1].code").value("P.102"))
           .andExpect(jsonPath("$[1].ownerId").value(owner.toString()));
    }
    @Test void unknownUnitOrPropertyIs404() throws Exception {
        mvc.perform(get("/v1/units/" + UUID.randomUUID()).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("UNIT_NOT_FOUND"));
        mvc.perform(post("/v1/properties/" + UUID.randomUUID() + "/units").with(TestJwt.withRoles("ADMIN"))
                .contentType(APPLICATION_JSON).content(ROOM_101))
           .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PROPERTY_NOT_FOUND"));
    }
    @Test void staffCannotCreateOrDeactivateUnit() throws Exception {
        UUID property = createProperty("APARTMENT_BUILDING");
        UUID unit = createUnit(property, ROOM_101);
        mvc.perform(post("/v1/properties/" + property + "/units").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content(unitBody("P.102", "ROOM")))
           .andExpect(status().isForbidden());
        mvc.perform(post("/v1/units/" + unit + "/deactivate").with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isForbidden());
        mvc.perform(get("/v1/units/" + unit).with(TestJwt.withRoles("STAFF")))
           .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("P.101"));
    }
    @Test void invalidItemIs400() throws Exception {
        UUID unit = createUnit(createProperty("APARTMENT_BUILDING"), ROOM_101);
        mvc.perform(put("/v1/units/" + unit + "/items").with(TestJwt.withRoles("STAFF"))
                .contentType(APPLICATION_JSON).content("[{\"name\":\"Ghế\",\"quantity\":0}]"))
           .andExpect(status().isBadRequest())
           .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }
    @Test void villaCanGetANewUnitAfterTheOldOneIsDeactivated() throws Exception {
        UUID villa = createProperty("VILLA");
        UUID first = createUnit(villa, unitBody("V1", "WHOLE_VILLA"));
        mvc.perform(post("/v1/units/" + first + "/deactivate").with(TestJwt.withRoles("ADMIN")))
           .andExpect(status().isOk());
        createUnit(villa, unitBody("V2", "WHOLE_VILLA"));
        assertThat(unitCount(villa)).isEqualTo(2);
    }
}
