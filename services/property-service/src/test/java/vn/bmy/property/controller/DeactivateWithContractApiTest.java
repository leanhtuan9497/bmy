package vn.bmy.property.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AmqpAdmin;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

import vn.bmy.common.test.IntegrationTestBase;
import vn.bmy.common.test.TestJwt;
import vn.bmy.property.EventSender;

/** Không ngừng dùng phòng hay cơ sở đang có hợp đồng (Q-47). */
@AutoConfigureMockMvc
class DeactivateWithContractApiTest extends IntegrationTestBase {

    private static final String QUEUE = "property.contract-copy";
    private static final Duration WAIT = Duration.ofSeconds(15);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EventSender sender;
    @Autowired AmqpAdmin amqpAdmin;

    private UUID property;
    private UUID unit;

    @BeforeEach
    void setUp() throws Exception {
        jdbc.update("delete from contract_copy");
        amqpAdmin.purgeQueue(QUEUE, false);
        amqpAdmin.purgeQueue(QUEUE + ".dlq", false);
        UUID owner = UUID.fromString(JsonPath.read(
                call("/v1/owners", "{\"name\":\"Chủ A\",\"kind\":\"SELF\"}").andExpect(status().isCreated())
                        .andReturn().getResponse().getContentAsString(), "$.id"));
        property = UUID.fromString(JsonPath.read(call("/v1/properties", "{\"ownerId\":\"" + owner
                + "\",\"name\":\"Tòa Bình Minh\",\"kind\":\"APARTMENT_BUILDING\"}").andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id"));
        unit = UUID.fromString(JsonPath.read(call("/v1/properties/" + property + "/units",
                "{\"code\":\"P.101\",\"name\":\"Phòng 101\",\"kind\":\"ROOM\",\"listedRentVnd\":5000000}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id"));
    }

    @Test
    void deactivateUnitWithActiveContractIs409() throws Exception {
        copied(UUID.randomUUID(), unit, "ACTIVE", 1);
        call("/v1/units/" + unit + "/deactivate", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HAS_ACTIVE_CONTRACT"))
                .andExpect(jsonPath("$.detail").value("Phòng đang có hợp đồng, chưa ngừng dùng được"));
        assertThat(unitActive()).isTrue();
        assertThat(unitVersion()).isZero();
    }

    @Test
    void deactivateUnitWithNoticeGivenIs409() throws Exception {
        copied(UUID.randomUUID(), unit, "NOTICE_GIVEN", 4);
        call("/v1/units/" + unit + "/deactivate", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HAS_ACTIVE_CONTRACT"));
        assertThat(unitActive()).isTrue();
    }

    @Test
    void deactivateUnitWithDraftOrEndedContractIs200() throws Exception {
        for (String status : new String[] {"DRAFT", "DEPOSIT_PENDING", "ENDED", "CANCELLED"}) {
            copied(UUID.randomUUID(), unit, status, 2);
        }
        call("/v1/units/" + unit + "/deactivate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        assertThat(unitActive()).isFalse();
    }

    @Test
    void deactivatePropertyWithContractOnAUnitIs409() throws Exception {
        UUID contract = UUID.randomUUID();
        copied(contract, unit, "ACTIVE", 1);
        call("/v1/properties/" + property + "/deactivate", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HAS_ACTIVE_CONTRACT"))
                .andExpect(jsonPath("$.detail").value("Cơ sở còn phòng đang có hợp đồng"));

        // Phòng đã ngừng dùng trước khi tin hợp đồng đến (Q-47: chỉ cảnh báo, không tự đảo): cơ sở vẫn bị chặn.
        jdbc.update("update unit set active = false where id = ?", unit);
        call("/v1/properties/" + property + "/deactivate", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HAS_ACTIVE_CONTRACT"));
        assertThat(jdbc.queryForObject("select active from property where id = ?", Boolean.class, property)).isTrue();
    }

    @Test
    void afterContractEndsDeactivateWorks() throws Exception {
        UUID contract = UUID.randomUUID();
        copied(contract, unit, "ACTIVE", 1);
        call("/v1/units/" + unit + "/deactivate", null).andExpect(status().isConflict());

        copied(contract, unit, "ENDED", 2);
        call("/v1/units/" + unit + "/deactivate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
        call("/v1/properties/" + property + "/deactivate", null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));
    }

    /** Gửi {@code ContractUpserted} rồi chờ bản sao mang đúng trạng thái và phiên bản. */
    private void copied(UUID contract, UUID unitId, String status, long version) {
        sender.send(sender.contract(contract, unitId, property, status, version));
        await().atMost(WAIT).until(() -> jdbc.queryForObject(
                "select count(*) from contract_copy where contract_id = ? and status = ? and version = ?",
                Long.class, contract, status, version) == 1);
    }

    private ResultActions call(String path, String body) throws Exception {
        var request = post(path).with(TestJwt.withRoles("ADMIN"));
        if (body != null) {
            request = request.contentType(APPLICATION_JSON).content(body);
        }
        return mvc.perform(request);
    }

    private boolean unitActive() {
        return jdbc.queryForObject("select active from unit where id = ?", Boolean.class, unit);
    }

    private long unitVersion() {
        return jdbc.queryForObject("select version from unit where id = ?", Long.class, unit);
    }
}
