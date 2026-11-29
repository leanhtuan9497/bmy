package vn.bmy.property.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.outbox.OutboxPublisher;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.events.RoutingKeys;

/**
 * Ngừng dùng phòng chạy song song với đổi chủ cơ sở (đổi chủ ép tăng phiên bản mọi phòng và phát {@code UnitUpserted}
 * mang chủ mới). Sau khi cả hai xong: sự kiện {@code UnitUpserted} có phiên bản cao nhất của phòng phải mang chủ hiện
 * tại của cơ sở, và chủ trong phản hồi ngừng dùng phải khớp chủ trong sự kiện chính nó phát. Không bao giờ phát chủ cũ
 * ở phiên bản mới nhất (bên nhận giữ bản phiên bản cao hơn, nên chủ cũ nằm lại ở bản sao).
 */
@AutoConfigureMockMvc
class UnitDeactivateOwnerChangeRaceTest extends IntegrationTestBase {
    private static final Duration WAIT = Duration.ofSeconds(30);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean OutboxPublisher publisher;
    @MockitoSpyBean PropertyService properties;

    private String ownerA;
    private String ownerB;
    private String property;
    private String unit;

    @BeforeEach void setUp() throws Exception {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
        ownerA = createdId("/v1/owners", "{\"name\":\"Chủ A\",\"kind\":\"SELF\"}");
        ownerB = createdId("/v1/owners", "{\"name\":\"Chủ B\",\"kind\":\"SELF\"}");
        property = createdId("/v1/properties",
                "{\"ownerId\":\"" + ownerA + "\",\"name\":\"Tòa A\",\"kind\":\"APARTMENT_BUILDING\"}");
        unit = createdId("/v1/properties/" + property + "/units",
                "{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\",\"listedRentVnd\":5000000}");
        jdbc.update("delete from outbox_event");
    }

    /**
     * Ngừng dùng dừng ngay sau khi đọc cơ sở; trong lúc đó đổi chủ chạy (xong hẳn, hoặc đứng chờ khóa dòng phòng mà
     * ngừng dùng đang giữ). Nếu cơ sở được đọc trước khi khóa dòng phòng, đổi chủ xác nhận giữa hai bước và ngừng dùng
     * phát chủ A ở phiên bản cao nhất.
     */
    @Test void ownerChangeCommittedBetweenPropertyReadAndUnitLock() throws Exception {
        CountDownLatch propertyRead = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        PropertyService spy = AopTestUtils.getUltimateTargetObject(properties);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            if (first.getAndSet(false)) {
                propertyRead.countDown();
                assertThat(release.await(30, TimeUnit.SECONDS)).isTrue();
            }
            return result;
        }).when(spy).get(any(UUID.class));

        CompletableFuture<MockHttpServletResponse> deactivate =
                CompletableFuture.supplyAsync(() -> perform(post("/v1/units/" + unit + "/deactivate")));
        assertThat(propertyRead.await(30, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<MockHttpServletResponse> changeOwner = CompletableFuture.supplyAsync(this::changeOwner);
        await().atMost(WAIT).until(() -> changeOwner.isDone() || someoneWaitingForRowLock());
        release.countDown();

        assertConsistent(changeOwner.get(30, TimeUnit.SECONDS), deactivate.get(30, TimeUnit.SECONDS));
    }

    /**
     * Đổi chủ dừng ngay sau khi ép tăng phiên bản phòng (giữ khóa dòng phòng, chưa xác nhận); ngừng dùng tới và chờ
     * khóa dòng phòng; rồi đổi chủ xác nhận.
     */
    @Test void deactivateWaitingOnOwnerChangeUnitLock() throws Exception {
        CountDownLatch unitLocked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        // Gài lên đối tượng gốc bên trong proxy giao dịch (proxy đòi giao dịch đang mở: MANDATORY).
        OutboxPublisher spy = AopTestUtils.getUltimateTargetObject(publisher);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            if (first.getAndSet(false)) {
                unitLocked.countDown();
                assertThat(release.await(30, TimeUnit.SECONDS)).isTrue();
            }
            return result;
        }).when(spy).publish(eq(RoutingKeys.UNIT_UPSERTED), anyInt(), any(), anyLong(), any());

        CompletableFuture<MockHttpServletResponse> changeOwner = CompletableFuture.supplyAsync(this::changeOwner);
        assertThat(unitLocked.await(30, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<MockHttpServletResponse> deactivate =
                CompletableFuture.supplyAsync(() -> perform(post("/v1/units/" + unit + "/deactivate")));
        await().atMost(WAIT).until(this::someoneWaitingForRowLock);
        release.countDown();

        assertConsistent(changeOwner.get(30, TimeUnit.SECONDS), deactivate.get(30, TimeUnit.SECONDS));
    }

    /**
     * Phiên bản cao nhất của phòng mang chủ hiện tại của cơ sở. Bên thua cuộc đua khóa lạc quan nhận 409
     * {@code CONCURRENT_UPDATE} và không ghi gì (đổi chủ thua thì cơ sở vẫn của A). Ngừng dùng 200 thì phòng đã ngừng
     * và chủ trong phản hồi khớp sự kiện ngừng dùng của nó.
     */
    private void assertConsistent(MockHttpServletResponse ownerChange, MockHttpServletResponse response)
            throws Exception {
        assertThat(ownerChange.getStatus()).as(ownerChange.getContentAsString()).isIn(200, 409);
        assertThat(response.getStatus()).as(response.getContentAsString()).isIn(200, 409);
        assertThat(ownerChange.getStatus() == 409 && response.getStatus() == 409).as("cả hai cùng thua").isFalse();
        String currentOwner = jdbc.queryForObject("select owner_id::text from property where id = ?::uuid",
                String.class, property);
        assertThat(currentOwner).isEqualTo(ownerChange.getStatus() == 200 ? ownerB : ownerA);
        if (ownerChange.getStatus() == 409) {
            assertThat((String) JsonPath.read(ownerChange.getContentAsString(), "$.code"))
                    .isEqualTo("CONCURRENT_UPDATE");
        }
        List<Map<String, Object>> events = jdbc.queryForList("""
                select (payload ->> 'aggregateVersion')::bigint as version, payload -> 'payload' ->> 'ownerId' as owner,
                       (payload -> 'payload' ->> 'active')::boolean as active
                from outbox_event where routing_key = ? and payload ->> 'aggregateId' = ?
                order by (payload ->> 'aggregateVersion')::bigint""", RoutingKeys.UNIT_UPSERTED, unit);
        Map<String, Object> latest = events.get(events.size() - 1);
        assertThat(((Number) latest.get("version")).longValue())
                .isEqualTo(jdbc.queryForObject("select version from unit where id = ?::uuid", Long.class, unit));
        assertThat(latest.get("owner")).as("chủ nhà trong UnitUpserted phiên bản cao nhất").isEqualTo(currentOwner);

        if (response.getStatus() == 409) {
            assertThat((String) JsonPath.read(response.getContentAsString(), "$.code")).isEqualTo("CONCURRENT_UPDATE");
            assertThat(events).as("ngừng dùng thua thì không phát gì")
                    .noneMatch(e -> Boolean.FALSE.equals(e.get("active")));
            assertThat(jdbc.queryForObject("select active from unit where id = ?::uuid", Boolean.class, unit)).isTrue();
            return;
        }
        assertThat(latest.get("active")).isEqualTo(false);
        // Sự kiện của ngừng dùng là sự kiện đầu tiên có active=false (đổi chủ chỉ phát lại trạng thái đang có).
        Map<String, Object> deactivation = events.stream().filter(e -> Boolean.FALSE.equals(e.get("active")))
                .findFirst().orElseThrow();
        assertThat((String) JsonPath.read(response.getContentAsString(), "$.ownerId"))
                .as("chủ nhà trong phản hồi khớp sự kiện ngừng dùng").isEqualTo(deactivation.get("owner"));
    }

    private MockHttpServletResponse changeOwner() {
        return perform(put("/v1/properties/" + property).contentType(APPLICATION_JSON)
                .content("{\"ownerId\":\"" + ownerB + "\",\"name\":\"Tòa A\",\"kind\":\"APARTMENT_BUILDING\"}"));
    }

    private String createdId(String url, String body) throws Exception {
        String json = mvc.perform(post(url).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) {
        try {
            return mvc.perform(request.with(TestJwt.withRoles("ADMIN"))).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean someoneWaitingForRowLock() {
        Long waiting = jdbc.queryForObject("""
                select count(*) from pg_stat_activity
                where datname = current_database() and wait_event_type = 'Lock'""", Long.class);
        return waiting != null && waiting > 0;
    }
}
