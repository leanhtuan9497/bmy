package vn.bmy.property.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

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

/** Dùng lại phòng chạy song song: với nhau (villa) và với việc ngừng dùng cơ sở của chúng. */
@AutoConfigureMockMvc
class UnitReactivateRaceTest extends IntegrationTestBase {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @MockitoSpyBean PropertyService properties;

    @BeforeEach void clean() {
        jdbc.update("delete from unit_item");
        jdbc.update("delete from unit");
        jdbc.update("delete from property");
        jdbc.update("delete from owner");
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) {
        try {
            return mvc.perform(request.with(TestJwt.withRoles("ADMIN"))).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private String created(MockHttpServletRequestBuilder request) throws Exception {
        String json = mvc.perform(request.with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private String createOwner() throws Exception {
        return created(post("/v1/owners").content("{\"name\":\"Chủ A\",\"kind\":\"SELF\"}"));
    }

    private String createProperty(String owner, String kind) throws Exception {
        return created(post("/v1/properties")
                .content("{\"ownerId\":\"" + owner + "\",\"name\":\"Cơ sở\",\"kind\":\"" + kind + "\"}"));
    }

    private String createUnit(String property, String code, String kind) throws Exception {
        return created(post("/v1/properties/" + property + "/units").content("{\"code\":\"" + code
                + "\",\"name\":\"Đơn vị " + code + "\",\"kind\":\"" + kind + "\",\"listedRentVnd\":5000000}"));
    }

    @Test void concurrentReactivationOfVillaUnitsLeavesOneActive() throws Exception {
        String villa = createProperty(createOwner(), "VILLA");
        List<String> units = new ArrayList<>();
        for (int i = 1; i <= 8; i++) {
            String id = createUnit(villa, "V" + i, "WHOLE_VILLA");
            assertThat(perform(post("/v1/units/" + id + "/deactivate")).getStatus()).isEqualTo(200);
            units.add(id);
        }
        CountDownLatch start = new CountDownLatch(1);
        List<CompletableFuture<MockHttpServletResponse>> calls = units.stream()
                .map(id -> CompletableFuture.supplyAsync(() -> {
                    try {
                        assertThat(start.await(30, TimeUnit.SECONDS)).isTrue();
                    } catch (InterruptedException e) {
                        throw new IllegalStateException(e);
                    }
                    return perform(post("/v1/units/" + id + "/reactivate"));
                })).toList();
        start.countDown();
        List<MockHttpServletResponse> responses = new ArrayList<>();
        for (var call : calls) {
            responses.add(call.get(60, TimeUnit.SECONDS));
        }
        assertThat(responses).extracting(MockHttpServletResponse::getStatus).allMatch(s -> s < 500);
        assertThat(responses).filteredOn(r -> r.getStatus() == 200).hasSize(1);
        assertThat(responses).filteredOn(r -> r.getStatus() == 409).hasSize(7)
                .allSatisfy(r -> assertThat((String) JsonPath.read(r.getContentAsString(), "$.code"))
                        .isEqualTo("VILLA_ALREADY_HAS_UNIT"));
        assertThat(jdbc.queryForObject("select count(*) from unit where active", Long.class)).isEqualTo(1L);
    }

    /**
     * Dùng lại một phòng giữ khóa chia sẻ trên dòng cơ sở rồi dừng; ngừng dùng cơ sở phải chờ; sau khi phòng được bật
     * lại và xác nhận, ngừng dùng cơ sở thấy phòng đang dùng và bị 409. Không bao giờ có phòng đang dùng dưới cơ sở
     * đã ngừng.
     */
    @Test void reactivateUnitRacingPropertyDeactivationNeverLeavesActiveUnitUnderInactiveProperty() throws Exception {
        String property = createProperty(createOwner(), "APARTMENT_BUILDING");
        String unit = createUnit(property, "P.101", "ROOM");
        assertThat(perform(post("/v1/units/" + unit + "/deactivate")).getStatus()).isEqualTo(200);

        CountDownLatch shareLockHeld = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        // Gài lên đối tượng gốc bên trong proxy giao dịch, để chính lời gài không mở giao dịch.
        PropertyService spy = AopTestUtils.getUltimateTargetObject(properties);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod(); // select ... for share đã chạy, khóa giữ tới hết giao dịch
            shareLockHeld.countDown();
            assertThat(release.await(30, TimeUnit.SECONDS)).isTrue();
            return result;
        }).when(spy).requireParentActive(any(UUID.class));

        CompletableFuture<MockHttpServletResponse> reactivate =
                CompletableFuture.supplyAsync(() -> perform(post("/v1/units/" + unit + "/reactivate")));
        assertThat(shareLockHeld.await(30, TimeUnit.SECONDS)).isTrue();
        CompletableFuture<MockHttpServletResponse> deactivate =
                CompletableFuture.supplyAsync(() -> perform(post("/v1/properties/" + property + "/deactivate")));
        awaitSomeoneWaitingForRowLock();
        release.countDown();

        assertThat(reactivate.get(30, TimeUnit.SECONDS).getStatus()).isEqualTo(200);
        MockHttpServletResponse refused = deactivate.get(30, TimeUnit.SECONDS);
        assertThat(refused.getStatus()).isEqualTo(409);
        assertThat((String) JsonPath.read(refused.getContentAsString(), "$.code")).isEqualTo("HAS_ACTIVE_CHILDREN");
        Long orphans = jdbc.queryForObject("""
                select count(*) from unit u join property p on p.id = u.property_id
                where u.active and not p.active""", Long.class);
        assertThat(orphans).isZero();
    }

    /**
     * Hai lần dùng lại cùng một phòng: lần đầu dừng sau khi giữ khóa chia sẻ trên cơ sở; lần sau chạy hết và xác nhận.
     * Lần đầu chạy tiếp, đọc lại phòng ({@code refresh} có khóa) sau khi lần sau đã xác nhận, nên thấy phòng đã dùng lại
     * và trả 200 không ghi, không sự kiện (như khi gọi lại lúc phòng đang dùng). Thứ tự này do test ép nên kết quả cố
     * định. Trong cuộc đua thật, Hibernate đọc phòng rồi mới khóa, nên bên thua cũng có thể nhận 409
     * {@code CONCURRENT_UPDATE} (lần kia xác nhận giữa hai câu); điều luôn đúng là không bao giờ có hai sự kiện.
     */
    @Test void concurrentReactivationOfSameUnitIsBoth200WithOneEvent() throws Exception {
        String property = createProperty(createOwner(), "APARTMENT_BUILDING");
        String unit = createUnit(property, "P.101", "ROOM");
        assertThat(perform(post("/v1/units/" + unit + "/deactivate")).getStatus()).isEqualTo(200);
        jdbc.update("delete from outbox_event");

        CountDownLatch firstPaused = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        PropertyService spy = AopTestUtils.getUltimateTargetObject(properties);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            if (calls.incrementAndGet() == 1) {
                firstPaused.countDown();
                assertThat(release.await(30, TimeUnit.SECONDS)).isTrue();
            }
            return result;
        }).when(spy).requireParentActive(any(UUID.class));

        CompletableFuture<MockHttpServletResponse> first =
                CompletableFuture.supplyAsync(() -> perform(post("/v1/units/" + unit + "/reactivate")));
        assertThat(firstPaused.await(30, TimeUnit.SECONDS)).isTrue();
        MockHttpServletResponse second = CompletableFuture
                .supplyAsync(() -> perform(post("/v1/units/" + unit + "/reactivate"))).get(30, TimeUnit.SECONDS);
        release.countDown();
        MockHttpServletResponse firstResponse = first.get(30, TimeUnit.SECONDS);

        assertThat(second.getStatus()).isEqualTo(200);
        assertThat(firstResponse.getStatus()).as(firstResponse.getContentAsString()).isEqualTo(200);
        assertThat((Boolean) JsonPath.read(firstResponse.getContentAsString(), "$.active")).isTrue();
        assertThat(jdbc.queryForObject("select version from unit where id = ?::uuid", Long.class, unit)).isEqualTo(2L);
        assertThat(jdbc.queryForObject("select count(*) from outbox_event where routing_key = 'property.unit.upserted.v1'",
                Long.class)).isEqualTo(1L);
    }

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
        throw new AssertionError("Yêu cầu ngừng dùng cơ sở không dừng lại chờ khóa");
    }
}
