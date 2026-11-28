package vn.bmy.property.property;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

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

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;

/**
 * Đổi loại cơ sở chạy song song với tạo phòng: sau khi cả hai xong, không cơ sở nào có phòng khác loại.
 *
 * <p>Thứ tự được ép bằng chốt: yêu cầu tạo phòng giữ khóa chia sẻ trên dòng cơ sở rồi dừng; yêu cầu đổi loại chạy tới
 * chỗ phải chờ khóa (thấy qua {@code pg_stat_activity}); rồi mới thả yêu cầu tạo phòng cho nó ghi và xác nhận.
 */
@AutoConfigureMockMvc
class PropertyKindRaceTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean PropertyService properties;

    @BeforeEach void clean() {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
    }

    private String createdId(MockHttpServletRequestBuilder request) throws Exception {
        String json = mvc.perform(request.with(TestJwt.withRoles("ADMIN")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    @Test void kindChangeRacingUnitCreationNeverLeavesMismatchedUnit() throws Exception {
        String owner = createdId(post("/v1/owners").contentType(APPLICATION_JSON)
                .content("{\"name\":\"Chủ A\",\"kind\":\"SELF\"}"));
        String property = createdId(post("/v1/properties").contentType(APPLICATION_JSON)
                .content("{\"ownerId\":\"" + owner + "\",\"name\":\"Tòa A\",\"kind\":\"APARTMENT_BUILDING\"}"));

        CountDownLatch shareLockHeld = new CountDownLatch(1);
        CountDownLatch releaseCreate = new CountDownLatch(1);
        // Gài lên đối tượng gốc bên trong proxy giao dịch, để chính lời gài không mở giao dịch.
        PropertyService spy = AopTestUtils.getUltimateTargetObject(properties);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod(); // select ... for share đã chạy, khóa giữ tới hết giao dịch
            shareLockHeld.countDown();
            assertThat(releaseCreate.await(30, TimeUnit.SECONDS)).isTrue();
            return result;
        }).when(spy).requireActive(any(UUID.class));

        CompletableFuture<MockHttpServletResponse> createUnit = CompletableFuture.supplyAsync(() -> perform(
                post("/v1/properties/" + property + "/units").contentType(APPLICATION_JSON)
                        .content("{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\","
                                + "\"listedRentVnd\":5000000}")));
        assertThat(shareLockHeld.await(30, TimeUnit.SECONDS)).isTrue();

        CompletableFuture<MockHttpServletResponse> changeKind = CompletableFuture.supplyAsync(() -> perform(
                put("/v1/properties/" + property).contentType(APPLICATION_JSON)
                        .content("{\"ownerId\":\"" + owner + "\",\"name\":\"Tòa A\",\"kind\":\"VILLA\"}")));
        awaitSomeoneWaitingForRowLock();
        releaseCreate.countDown();

        MockHttpServletResponse created = createUnit.get(30, TimeUnit.SECONDS);
        MockHttpServletResponse changed = changeKind.get(30, TimeUnit.SECONDS);

        List<MockHttpServletResponse> responses = List.of(created, changed);
        assertThat(responses).extracting(MockHttpServletResponse::getStatus).allMatch(s -> s < 500);
        assertThat(responses).filteredOn(r -> r.getStatus() / 100 == 2).hasSize(1);
        MockHttpServletResponse refused = responses.stream().filter(r -> r.getStatus() / 100 != 2).findFirst()
                .orElseThrow();
        assertThat(refused.getStatus()).isEqualTo(409);
        assertThat((String) JsonPath.read(refused.getContentAsString(), "$.code")).isEqualTo("UNIT_KIND_MISMATCH");

        Long mismatched = jdbc.queryForObject("""
                select count(*) from unit u join property p on p.id = u.property_id
                where (p.kind = 'APARTMENT_BUILDING' and u.kind <> 'ROOM')
                   or (p.kind = 'VILLA' and u.kind <> 'WHOLE_VILLA')""", Long.class);
        assertThat(mismatched).isZero();
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) {
        try {
            return mvc.perform(request.with(TestJwt.withRoles("ADMIN"))).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /** Chờ tới khi có một phiên PostgreSQL đang đợi khóa dòng (yêu cầu đổi loại bị khóa chia sẻ chặn lại). */
    private void awaitSomeoneWaitingForRowLock() throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        while (System.nanoTime() < deadline) {
            Long waiting = jdbc.queryForObject("""
                    select count(*) from pg_stat_activity
                    where datname = current_database() and wait_event_type = 'Lock'""", Long.class);
            if (waiting != null && waiting > 0) {
                return;
            }
            Thread.sleep(50);
        }
        throw new AssertionError("Yêu cầu đổi loại cơ sở không dừng lại chờ khóa");
    }
}
