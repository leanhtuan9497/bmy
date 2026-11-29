package vn.bmy.property.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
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
 * Phát lại toàn bộ đọc chủ nhà, cơ sở, phòng bằng nhiều câu lệnh. Một lần đổi chủ xác nhận giữa lúc đọc cơ sở và lúc
 * đọc phòng không được làm phát lại ra {@code UnitUpserted} mang số phiên bản mới của phòng nhưng chủ cũ.
 */
@AutoConfigureMockMvc
class RepublishConsistencyTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired RepublishService republish;
    @MockitoSpyBean OutboxPublisher publisher;

    @BeforeEach void clean() {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
    }

    private String createdId(String url, String body) throws Exception {
        String json = mvc.perform(post(url).with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON)
                .content(body)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    @Test void ownerChangeCommittedMidRepublishDoesNotPairNewUnitVersionWithOldOwner() throws Exception {
        String ownerA = createdId("/v1/owners", "{\"name\":\"Chủ A\",\"kind\":\"SELF\"}");
        String ownerB = createdId("/v1/owners", "{\"name\":\"Chủ B\",\"kind\":\"SELF\"}");
        String property = createdId("/v1/properties",
                "{\"ownerId\":\"" + ownerA + "\",\"name\":\"Tòa A\",\"kind\":\"APARTMENT_BUILDING\"}");
        String unit = createdId("/v1/properties/" + property + "/units",
                "{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\",\"listedRentVnd\":5000000}");
        long unitVersionBefore = unitVersion(unit);
        jdbc.update("delete from outbox_event");

        // Ngay sau khi phát lại ghi xong sự kiện của cơ sở (đã đọc cơ sở, chưa đọc phòng), một yêu cầu khác đổi chủ
        // cơ sở sang B và xác nhận. Chỉ chạy một lần.
        // Gài lên đối tượng gốc bên trong proxy giao dịch: gài qua proxy thì proxy đòi giao dịch đang mở (MANDATORY).
        AtomicReference<Runnable> midway = new AtomicReference<>(() -> changeOwner(property, ownerB));
        OutboxPublisher spy = AopTestUtils.getUltimateTargetObject(publisher);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            Runnable change = midway.getAndSet(null);
            if (change != null) {
                CompletableFuture.runAsync(change).get(30, TimeUnit.SECONDS);
            }
            return result;
        }).when(spy).publish(eq(RoutingKeys.PROPERTY_UPSERTED), anyInt(), any(), anyLong(), any());

        republish.republishAll();

        assertThat(midway.get()).as("lần đổi chủ giữa chừng đã chạy").isNull();
        long unitVersionAfter = unitVersion(unit);
        assertThat(unitVersionAfter).isEqualTo(unitVersionBefore + 1);
        Map<Long, String> expectedOwner = Map.of(unitVersionBefore, ownerA, unitVersionAfter, ownerB);
        List<Map<String, Object>> unitEvents = jdbc.queryForList("""
                select (payload ->> 'aggregateVersion')::bigint as version, payload -> 'payload' ->> 'ownerId' as owner
                from outbox_event where routing_key = ?""", RoutingKeys.UNIT_UPSERTED);
        // Một sự kiện của lần đổi chủ, một của phát lại.
        assertThat(unitEvents).hasSize(2);
        for (Map<String, Object> e : unitEvents) {
            long version = ((Number) e.get("version")).longValue();
            assertThat(e.get("owner")).as("chủ nhà đi kèm phiên bản %d của phòng", version)
                    .isEqualTo(expectedOwner.get(version));
        }
    }

    private long unitVersion(String unit) {
        return jdbc.queryForObject("select version from unit where id = ?::uuid", Long.class, unit);
    }

    private void changeOwner(String property, String newOwner) {
        MockHttpServletRequestBuilder request = put("/v1/properties/" + property).contentType(APPLICATION_JSON)
                .content("{\"ownerId\":\"" + newOwner + "\",\"name\":\"Tòa A\",\"kind\":\"APARTMENT_BUILDING\"}");
        try {
            mvc.perform(request.with(TestJwt.withRoles("ADMIN"))).andExpect(status().isOk());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
