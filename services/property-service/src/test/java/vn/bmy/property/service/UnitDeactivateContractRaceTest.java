package vn.bmy.property.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.AopTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.property.EventSender;
import vn.bmy.property.repository.ContractCopyRepository;

/**
 * Ngừng dùng phòng chạy song song với tin hợp đồng {@code ACTIVE} của chính phòng đó (Q-47). Không bao giờ được để lại
 * "phòng ngừng dùng + hợp đồng có hiệu lực + không cảnh báo, không đếm".
 */
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class UnitDeactivateContractRaceTest extends IntegrationTestBase {

    private static final String QUEUE = "property.contract-copy";
    private static final Duration WAIT = Duration.ofSeconds(30);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EventSender sender;
    @Autowired AmqpAdmin amqpAdmin;
    @Autowired MeterRegistry meters;
    @MockitoSpyBean ContractCopyRepository contracts;

    @BeforeEach void clean() {
        jdbc.update("delete from contract_copy");
        amqpAdmin.purgeQueue(QUEUE, false);
        amqpAdmin.purgeQueue(QUEUE + ".dlq", false);
    }

    /**
     * Ngừng dùng phòng dừng ngay sau phép kiểm hợp đồng (chưa thấy gì); trong lúc đó tin {@code ACTIVE} tới. Sau khi cả
     * hai xong: hoặc ngừng dùng bị 409 {@code HAS_ACTIVE_CONTRACT}, hoặc phòng ngừng dùng và bên nhận đã cảnh báo, đếm.
     */
    @Test void deactivateRacingActiveContractIsRefusedOrWarned(CapturedOutput output) throws Exception {
        UUID property = UUID.fromString(created(post("/v1/properties").content("{\"ownerId\":\""
                + created(post("/v1/owners").content("{\"name\":\"Chủ A\",\"kind\":\"SELF\"}"))
                + "\",\"name\":\"Tòa Bình Minh\",\"kind\":\"APARTMENT_BUILDING\"}")));
        UUID unit = UUID.fromString(created(post("/v1/properties/" + property + "/units")
                .content("{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\",\"listedRentVnd\":5000000}")));
        double before = counter();

        CountDownLatch checked = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean first = new AtomicBoolean(true);
        // Gài lên đối tượng gốc bên trong proxy, để lời gài không mở giao dịch riêng.
        ContractCopyRepository spy = AopTestUtils.getUltimateTargetObject(contracts);
        doAnswer(invocation -> {
            Object result = invocation.callRealMethod();
            if (first.getAndSet(false)) {
                checked.countDown();
                assertThat(release.await(30, TimeUnit.SECONDS)).isTrue();
            }
            return result;
        }).when(spy).existsRunningOnUnit(any(UUID.class));

        CompletableFuture<MockHttpServletResponse> deactivate =
                CompletableFuture.supplyAsync(() -> perform(post("/v1/units/" + unit + "/deactivate")));
        assertThat(checked.await(30, TimeUnit.SECONDS)).isTrue();

        UUID contract = UUID.randomUUID();
        sender.send(sender.contract(contract, unit, property, "ACTIVE", 1));
        // Bên nhận hoặc xong hẳn (bản sao thấy được), hoặc đứng chờ khóa dòng phòng mà ngừng dùng đang giữ.
        await().atMost(WAIT).until(() -> copyExists(contract) || someoneWaitingForLock());
        release.countDown();

        MockHttpServletResponse response = deactivate.get(30, TimeUnit.SECONDS);
        await().atMost(WAIT).until(() -> copyExists(contract));
        // Bên nhận đã xác nhận giao dịch; log và counter chạy trước đó trong cùng luồng.
        boolean unitActive = jdbc.queryForObject("select active from unit where id = ?", Boolean.class, unit);
        if (response.getStatus() == 409) {
            assertThat((String) JsonPath.read(response.getContentAsString(), "$.code")).isEqualTo("HAS_ACTIVE_CONTRACT");
            assertThat(unitActive).isTrue();
        } else {
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(unitActive).isFalse();
            assertThat(counter()).as("phòng ngừng dùng + hợp đồng ACTIVE mà không đếm").isEqualTo(before + 1);
            assertThat(output.getAll().lines().filter(l -> l.contains(contract.toString()) && l.contains("WARN")))
                    .as("phòng ngừng dùng + hợp đồng ACTIVE mà không cảnh báo").hasSize(1);
        }
    }

    private String created(MockHttpServletRequestBuilder request) throws Exception {
        String json = mvc.perform(request.with(TestJwt.withRoles("ADMIN")).contentType(APPLICATION_JSON))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(json, "$.id");
    }

    private MockHttpServletResponse perform(MockHttpServletRequestBuilder request) {
        try {
            return mvc.perform(request.with(TestJwt.withRoles("ADMIN"))).andReturn().getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean copyExists(UUID contract) {
        return jdbc.queryForObject("select count(*) from contract_copy where contract_id = ?", Long.class, contract) > 0;
    }

    private boolean someoneWaitingForLock() {
        Long waiting = jdbc.queryForObject("""
                select count(*) from pg_stat_activity
                where datname = current_database() and wait_event_type = 'Lock'""", Long.class);
        return waiting != null && waiting > 0;
    }

    private double counter() {
        Counter counter = meters.find("bmy.property.contract.on.inactive.unit").counter();
        return counter == null ? 0 : counter.count();
    }
}
